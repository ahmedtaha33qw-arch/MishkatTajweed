package com.mishkat.tajweed;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MindMapsActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_TAB = "mind_map_initial_tab";
    public static final int TAB_NOON = 0;
    public static final int TAB_MEEM = 1;
    public static final int TAB_MADD = 2;
    public static final int TAB_TAFKHEEM = 3;
    public static final int TAB_FLASHCARDS = 4;

    private LinearLayout container;
    private ScrollView scrollContent;
    private TextView tvHint;
    private MaterialButton btnExpandAll, btnCollapseAll;

    private int activeTab = TAB_NOON;
    private final List<Runnable> expandCallbacks = new ArrayList<>();
    private final List<Runnable> collapseCallbacks = new ArrayList<>();

    private static class LeafNode {
        final String title;
        final String badge;
        final String detail;
        final String examples;

        LeafNode(String title, String badge, String detail, String examples) {
            this.title = title;
            this.badge = badge;
            this.detail = detail;
            this.examples = examples;
        }
    }

    private static class BranchNode {
        final String title;
        final String subtitle;
        final String colorHex;
        final List<LeafNode> leaves;

        BranchNode(String title, String subtitle, String colorHex, LeafNode... leaves) {
            this.title = title;
            this.subtitle = subtitle;
            this.colorHex = colorHex;
            this.leaves = Arrays.asList(leaves);
        }
    }

    private static class FlashCardItem {
        final String category;
        final String colorHex;
        final String question;
        final String answer;

        FlashCardItem(String category, String colorHex, String question, String answer) {
            this.category = category;
            this.colorHex = colorHex;
            this.question = question;
            this.answer = answer;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_mind_maps);

        MaterialToolbar toolbar = findViewById(R.id.toolbarMindMaps);
        toolbar.setNavigationOnClickListener(v -> finish());

        container = findViewById(R.id.mindMapContainer);
        scrollContent = findViewById(R.id.scrollMindMapContent);
        tvHint = findViewById(R.id.tvMindMapHint);
        btnExpandAll = findViewById(R.id.btnMindMapExpandAll);
        btnCollapseAll = findViewById(R.id.btnMindMapCollapseAll);

        Chip chipNoon = findViewById(R.id.chipMapNoon);
        Chip chipMeem = findViewById(R.id.chipMapMeem);
        Chip chipMadd = findViewById(R.id.chipMapMadd);
        Chip chipTafkheem = findViewById(R.id.chipMapTafkheem);
        Chip chipFlashcards = findViewById(R.id.chipMapFlashcards);

        activeTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, TAB_NOON);
        if (activeTab == TAB_MEEM) chipMeem.setChecked(true);
        else if (activeTab == TAB_MADD) chipMadd.setChecked(true);
        else if (activeTab == TAB_TAFKHEEM) chipTafkheem.setChecked(true);
        else if (activeTab == TAB_FLASHCARDS) chipFlashcards.setChecked(true);
        else chipNoon.setChecked(true);

        chipNoon.setOnClickListener(v -> selectTab(TAB_NOON));
        chipMeem.setOnClickListener(v -> selectTab(TAB_MEEM));
        chipMadd.setOnClickListener(v -> selectTab(TAB_MADD));
        chipTafkheem.setOnClickListener(v -> selectTab(TAB_TAFKHEEM));
        chipFlashcards.setOnClickListener(v -> selectTab(TAB_FLASHCARDS));

        btnExpandAll.setOnClickListener(v -> {
            for (Runnable r : expandCallbacks) r.run();
        });
        btnCollapseAll.setOnClickListener(v -> {
            for (Runnable r : collapseCallbacks) r.run();
        });

        renderActiveTab();
        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
    }

    private void selectTab(int tab) {
        activeTab = tab;
        renderActiveTab();
        scrollContent.smoothScrollTo(0, 0);
    }

    private void renderActiveTab() {
        container.removeAllViews();
        expandCallbacks.clear();
        collapseCallbacks.clear();

        if (activeTab == TAB_FLASHCARDS) {
            tvHint.setText("اضغط على أي بطاقة لإظهار الإجابة النموذجية أو إخفائها");
            btnExpandAll.setText("إظهار كل الإجابات");
            btnCollapseAll.setText("إخفاء الكل");
            renderFlashcards();
        } else {
            tvHint.setText("اضغط على أي فرع لتوسيعه أو طيّه — مطابقة لمخططات المقرر");
            btnExpandAll.setText("توسيع الكل");
            btnCollapseAll.setText("طيّ الكل");
            if (activeTab == TAB_NOON) renderNoonMap();
            else if (activeTab == TAB_MEEM) renderMeemMap();
            else if (activeTab == TAB_MADD) renderMaddMap();
            else renderTafkheemMap();
        }
        CurriculumRepository.applyUiFontRecursively(this, container);
        applyQuranFontsToMarkedViews(container);
    }

    private void renderNoonMap() {
        addRootBanner(
                "الخريطة الذهنية: أحكام النون الساكنة والتنوين",
                "مراجعة شاملة (ص 31 من المقرر) — 4 أحكام أساسية + الإظهار المطلق",
                "#0F5C4A",
                MushafDatabaseHelper.QUIZ_TOPIC_NOON
        );
        List<BranchNode> branches = Arrays.asList(
                new BranchNode("1. الإظهار الحلقي", "6 حروف: ء هـ ع ح غ خ • (أهوى هوى عبدٍ حكى غدير خم)", "#047857",
                        new LeafNode("التعريف والضبط", "بلا غنة زائدة", "إخراج النون الساكنة أو التنوين من مخرجهما بوضوح؛ وعلامته في المصحف رأس حاء صغيرة (نْ) أو تركيب الحركتين.", ""),
                        new LeafNode("الهمزة والهاء (ء، هـ)", "أقصى الحلق", "تأتي في كلمة أو كلمتين مع النون الساكنة، ومع التنوين في كلمتين.", "مَنْ ءَامَنَ • وَيَنْـَٔوْنَ • رَسُولٌ أَمِينٌ • مِنْ هَادٍ • مُّنْهَمِرٍ • جُرُفٍ هَارٍ"),
                        new LeafNode("العين والحاء (ع، ح)", "وسط الحلق", "إظهار تام من وسط الحلق دون سكت ولا تشديد.", "مِنْ عِلْمٍ • أَنْعَمْتَ • سَمِيعٌ عَلِيمٌ • فَمَنْ حَآجَّكَ • يَنْحِتُونَ • عَلِيمٌ حَكِيمٌ"),
                        new LeafNode("الغين والخاء (غ، خ)", "أدنى الحلق", "إظهار تام من أدنى الحلق.", "مِنْ غِلٍّ • فَسَيُنْغِضُونَ • عَفُوًّا غَفُورًا • مِنْ خَيْرٍ • وَٱلْمُنْخَنِقَةُ • عَلِيمٌ خَبِيرٌ")
                ),
                new BranchNode("2. الإدغام (بقسميه) + المستثنى", "6 حروف: (يَرْمُلُونَ) • لا يكون إلا في كلمتين", "#0D9488",
                        new LeafNode("إدغام بغنة (يَنْمُو)", "4 حروف • حركتان", "إدخال النون الساكنة أو التنوين في أحد حروف (ي ن م و) مع غنة ظاهرة بمقدار حركتين.", "مَن يَعْمَلْ • فِئَةٌ يَنصُرُونَهُ • مِّن نِّعْمَةٍ • مَلِكًا نُّقَـٰتِلْ • مِن مَّآءٍ • عَذَابٌ مُّهِينٌ • مِن وَالٍ • شَقِىٌّ وَسَعِيدٌ"),
                        new LeafNode("إدغام بلا غنة (ل، ر)", "حرفان • إدغام كامل", "إدخال النون الساكنة أو التنوين في اللام أو الراء إدغاماً كاملاً بلا غنة.", "مِن لَّدُنْهُ • قَوْلًا لَّيِّنًا • عَن رَّبِّهِمْ • غَفُورٌ رَّحِيمٌ"),
                        new LeafNode("مستثنى: الإظهار المطلق", "4 كلمات في القرآن", "إذا اجتمعت النون الساكنة وحرف الإدغام في كلمة واحدة وجب الإظهار.", "ٱلدُّنْيَا • بُنْيَـٰنٌ • صِنْوَانٌ • قِنْوَانٌ")
                ),
                new BranchNode("3. الإقلاب (القلب)", "حرف واحد: الباء (ب) • علامته ميم صغيرة (مۢ)", "#0284C7",
                        new LeafNode("القاعدة والتطبيق", "غنة حركتين", "قلب النون الساكنة أو التنوين ميماً خالصة لفظاً لا خطاً وإخفاؤها عند الباء بغنة حركتين (في كلمة أو كلمتين).", "مِنۢ بَعْدِ • لَيُنۢبَذَنَّ • سَمِيعٌۢ بَصِيرٌ • عَلِيمٌۢ بِذَاتِ ٱلصُّدُورِ")
                ),
                new BranchNode("4. الإخفاء الحقيقي", "15 حرفاً: صِفْ ذَا ثَنَا كَمْ جَادَ شَخْصٌ قَدْ سَمَا...", "#16A34A",
                        new LeafNode("حروف البيت كاملًا", "15 حرفاً • غنة حركتين", "صِفْ ذَا ثَنَا كَمْ جَادَ شَخْصٌ قَدْ سَمَا — دُمْ طَيِّبًا زِدْ فِى تُقًى ضَعْ ظَالِمَا (وتُفخّم الغنة قبل حروف الاستعلاء الخمسة: ص ض ط ظ ق).", ""),
                        new LeafNode("أمثلة من كلمة وكلمتين والتنوين", "تطبيق المقرر", "حالة بين الإظهار والإدغام عارية عن التشديد مع بقاء الغنة في الحرف الأول.", "عَن صَلَاتِهِمْ • مَنصُورًا • قَوْمًا صَـٰلِحِينَ • مِن قَبْلُ • ٱلْإِنسَـٰنَ • كُنتُمْ • مَن ظَلَمَ • ظِلًّا ظَلِيلًا")
                )
        );
        for (BranchNode b : branches) addBranchCard(b, true);
    }

    private void renderMeemMap() {
        addRootBanner(
                "الخريطة الذهنية: أحكام الميم الساكنة",
                "مراجعة شاملة (ص 33 من المقرر) — 3 أحكام (وينقسم الإظهار في المقرر إلى قسمين)",
                "#0F766E",
                MushafDatabaseHelper.QUIZ_TOPIC_MEEM
        );
        List<BranchNode> branches = Arrays.asList(
                new BranchNode("1. الإدغام الشفوي (المتماثلان)", "حرف واحد: الميم (م) • غنة حركتين", "#0F766E",
                        new LeafNode("القاعدة والأمثلة", "إدغام مثلين صغير", "إذا وقعت ميم متحركة بعد الميم الساكنة أُدغمتا فصارتا ميماً واحدة مشددة بغنة حركتين.", "إِنَّهَا عَلَيْهِم مُّؤْصَدَةٌ • لَهُم مَّغْفِرَةٌ • أَطْعَمَهُم مِّن جُوعٍ")
                ),
                new BranchNode("2. الإخفاء الشفوي", "حرف واحد: الباء (ب) • غنة حركتين", "#059669",
                        new LeafNode("القاعدة والأمثلة", "إخفاء بغنة", "إذا وقع حرف الباء بعد الميم الساكنة أُخفيت الميم عند الباء بغنة حركتين بتلامس خفيف للشفتين.", "تَرْمِيهِم بِحِجَارَةٍ • رَبُّهُم بِذَنۢبِهِمْ • وَمَا صَاحِبُكُم بِمَجْنُونٍ")
                ),
                new BranchNode("3. الإظهار (قسمَا المقرر)", "26 حرفاً (باقي الحروف الهجائية)", "#0E7490",
                        new LeafNode("أ- الإظهار الشفوي (أشدّ إظهاراً)", "حرفان: الواو والفاء (و، ف)", "يجب الحذر وإظهار الميم الساكنة بوضوح تام عند الواو والفاء لاتحاد المخرج مع الواو وقربه من الفاء.", "هُمْ فِيهَا • إِنَّكُمْ وَمَا تَعْبُدُونَ • عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ"),
                        new LeafNode("ب- الإظهار المشهور (عند باقي الحروف)", "24 حرفاً • تنبيه علمي", "عند باقي الحروف غير (م، ب، و، ف). تنبيه: عند جمهور علماء التجويد يُسمى الكل إظهاراً شفوياً ويكون أشدّ عند الواو والفاء.", "أَنْعَمْتَ عَلَيْهِمْ غَيْرِ • لَهُمْ جَنَّـٰتٌ • لَهُمْ أَجْرُهُمْ عِندَ رَبِّهِمْ • لَهُمْ دَارُ ٱلسَّلَـٰمِ")
                )
        );
        for (BranchNode b : branches) addBranchCard(b, true);
    }

    private void renderMaddMap() {
        addRootBanner(
                "الخريطة الذهنية: أحكام المدود الكاملة",
                "مراجعة شاملة (ص 46 من المقرر) — المد الأصلي وملحقاته الـ 4 + الفرعي بسبب الهمز والسكون",
                "#B45309",
                MushafDatabaseHelper.QUIZ_TOPIC_MADD
        );
        List<BranchNode> branches = Arrays.asList(
                new BranchNode("أولاً: المد الأصلي (الطبيعي) وملحقاته الأربعة", "بدون سبب (همز أو سكون) • حركتان", "#CA8A04",
                        new LeafNode("المد الطبيعي الأصلي", "حركتان", "حروفه ثلاثة ساكنة: الألف بعد فتح، الواو بعد ضم، الياء بعد كسر؛ ويشمل فواتح السور (حَىٌّ طَهُرَ).", "طَهَ • سِيمَاهُمْ • يُولِجُ • نُوحِيهَا"),
                        new LeafNode("1. مد العوض (ملحق)", "حركتان وقفاً", "الوقف على التنوين المنصوب بالألف (ويُستثنى التاء المربوطة نحو رَحْمَةً فتُبدل هاءً).", "أَفْوَاجًا • جَمًّا • بِنَآءً • عِلْمًا"),
                        new LeafNode("2. مد البدل (ملحق)", "حركتان عند حفص", "تقدّم الهمز على حرف المد؛ أصله همزتان أُبدلت الثانية حرف مد (أَأْدَمَ، إِئْمَانًا، أُؤْتُوا).", "ءَادَمَ • إِيمَـٰنًا • أُوتُواْ"),
                        new LeafNode("3. مد التمكين (ملحق)", "حركتان", "ياءان أولاهما مشددة مكسورة والثانية ساكنة (ويمتد في المحرك للالتقاء نحو ءَامَنُواْ وَعَمِلُواْ).", "حُيِّيتُم • ٱلنَّبِيِّـۧنَ"),
                        new LeafNode("4. مد الصلة الصغرى + المستثنيان", "حركتان وصلاً", "مد هاء الضمير المتحركة بين متحركين دون همزة قطع بعدها. المستثنيان: ﴿وَيَخْلُدْ فِيهِۦ مُهَانًا﴾ [الفرقان: 69] تُمد استثناءً، و﴿يَرْضَهُ لَكُمْ﴾ [الزمر: 7] لا تُمد استثناءً.", "يَـُٔودُهُۥ حِفْظُهُمَا • وَأُمِّهِۦ وَأَبِيهِ")
                ),
                new BranchNode("ثانياً: المد الفرعي بسبب الهمز (3 مدود)", "تُمد 4 أو 5 حركات (طريق الشاطبية)", "#DC2626",
                        new LeafNode("1. المد المتصل", "واجب • 4–5 حركات", "اجتماع حرف المد والهمزة في كلمة واحدة (ويجوز 6 حركات وقفاً إذا تطرفت الهمزة).", "أُوْلَـٰٓئِكَ • سِيٓـَٔتْ • سُوٓءَ • جَآءَتْ • ٱلسَّمَآءِ"),
                        new LeafNode("2. المد المنفصل", "جائز • 4–5 حركات", "حرف المد آخر كلمة والهمزة أول الكلمة التالية (حقيقياً أو حكمياً نحو يَـٰٓأَيُّهَا).", "تَأْتِينَآ ءَايَةٌ • إِنِّىٓ أَخَافُ • قَالُوٓاْ إِنَّا"),
                        new LeafNode("3. مد الصلة الكبرى", "جائز • 4–5 حركات", "مجيء همزة قطع بعد هاء الضمير الموصولة؛ يُلحق بالمد المنفصل.", "مَالَهُۥٓ أَخْلَدَهُ • بِهِۦٓ إِلَّا • بِهِۦٓ أَحَدًا")
                ),
                new BranchNode("ثالثاً: المد الفرعي بسبب السكون (3 مدود)", "العارض، اللين، واللازم بأقسامه الـ 4", "#1D4ED8",
                        new LeafNode("1. المد العارض للسكون", "جائز • 2 / 4 / 6 وقفاً", "مجيء سكون عارض للوقف بعد حرف المد (يثبت وقفاً لا وصلاً).", "ٱلرَّحْمَـٰنِ • ٱلْمُفْلِحُونَ • ٱلْعَـٰلَمِينَ • مُّنِيبٌ"),
                        new LeafNode("2. مد اللين", "جائز • 2 / 4 / 6 وقفاً", "الواو أو الياء الساكنتان المفتوح ما قبلهما عند الوقف على الحرف الذي بعدهما.", "ٱلْبَيْتِ • خَوْفٍ • قُرَيْشٍ"),
                        new LeafNode("3. المد اللازم الكلمي (مثقل / مخفف)", "لازم • 6 حركات", "مثقل: بعده حرف مشدد. مخفف: بعده سكون أصلي غير مشدد (موضعان فقط في يونس 51 و91).", "ٱلضَّآلِّينَ • ٱلْحَآقَّةُ • ءَآلْـَٔـٰنَ [يونس: 51، 91]"),
                        new LeafNode("4. المد اللازم الحرفي (مثقل / مخفف)", "8 حروف: (كَمْ عَسَلَ نَقَصَ)", "مثقل: مدغم فيما بعده (اللام في الٓمٓ). مخفف: غير مدغم (نٓ، قٓ). تنبيه: حرف العين (ع) في مريم والشورى يُمد 4 أو 6 لأن وسطه ياء لين.", "الٓمٓ • نٓ • قٓ • كٓهيعٓصٓ • حٓمٓ عٓسٓقٓ")
                )
        );
        for (BranchNode b : branches) addBranchCard(b, true);
    }

    private void renderTafkheemMap() {
        addRootBanner(
                "الخريطة الذهنية: التفخيم والترقيق وأحكام الراء",
                "ملخص الدرس الرابع (ص 49–51 من المقرر) — أقسام الحروف + الألف + لفظ الجلالة + الراء",
                "#7C2D12",
                MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM
        );
        List<BranchNode> branches = Arrays.asList(
                new BranchNode("1. أقسام الحروف + الألف المدية ولفظ الجلالة", "الاستعلاء (خُصَّ ضَغْطٍ قِظْ) مقابل الاستفال", "#9A3412",
                        new LeafNode("أقسام الحروف الهجائية الثلاثة", "قاعدة تأسيسية", "1) مفخّمة دائماً: حروف الاستعلاء السبعة (خ ص ض غ ط ق ظ). 2) مرقّقة دائماً: باقي الحروف (الاستفال). 3) دائرة بينهما: (الألف، اللام، الراء).", ""),
                        new LeafNode("أحكام الألف المدية", "تتبع ما قبلها", "تُفخّم بعد الاستعلاء والراء المفخّمة ولام الجلالة المفخّمة، وتُرقّق بعد الاستفال (ويشمل مد العوض وقفاً مثل قَدِيرًا).", "تفخيم: خَـٰلِدِينَ • ٱلْقَآئِمِينَ • أَبْصَـٰرَهُمْ • قَدِيرًا | ترقيق: عَـٰلِمًا • ٱلسَّمَـٰوَٰتِ"),
                        new LeafNode("أحكام لام لفظ الجلالة (الله / اللهم)", "حالتان", "تُفخّم بعد فتح أو ضم أو ابتداءً بها، وتُرقّق بعد كسر أصلي أو عارض (كالتنوين).", "تفخيم: صَدَقَ ٱللَّهُ • يُبَيِّنُ ٱللَّهُ • ٱللَّهُ نُورُ | ترقيق: بِسْمِ ٱللَّهِ • وَلِلَّهِ")
                ),
                new BranchNode("2. حالات تفخيم الراء (5 حالات)", "صفحة 50 من المقرر", "#7C2D12",
                        new LeafNode("الحالة 1: مفتوحة أو مضمومة", "متحركة", "تُفخّم الراء إذا كانت مفتوحة أو مضمومة في نفسها.", "رَبَّنَا • وَرُوحٌ • ٱلْغَفُورُ (وصلاً)"),
                        new LeafNode("الحالة 2: ساكنة بعد فتح أو ضم", "سكون أصلي أو وقفي", "راء ساكنة وقبلها حرف مفتوح أو مضموم.", "مَرْيَمَ • قُرْءَانًا • وَٱلْقَمَرُ (وقفاً)"),
                        new LeafNode("الحالة 3: ساكنة للوقف بعد ساكن بعد فتح/ضم", "عند الوقف", "تشمل الساكن الصحيح وحرف المد (الألف والواو) بعد فتح أو ضم.", "وَٱلْفَجْرِ • ٱلنَّارُ • خُسْرٍ • غَفُورٌ (وقفاً)"),
                        new LeafNode("الحالة 4: ساكنة بعد كسر وبعدها استعلاء مفتوح", "في كلمة واحدة", "وقوع حرف استعلاء غير مكسور بعدها في الكلمة نفسها (5 كلمات في القرآن).", "قِرْطَاسٍ • مِرْصَادًا • فِرْقَةٍ • إِرْصَادًا • لَبِٱلْمِرْصَادِ"),
                        new LeafNode("الحالة 5: ساكنة وقبلها همزة وصل", "مكسورة عارضاً", "سواء بُدئ بها أم وُصلت بما قبلها لأن الكسر عارض.", "ٱرْجِعِى • أَمِ ٱرْتَابُوٓاْ • لِمَنِ ٱرْتَضَىٰ")
                ),
                new BranchNode("3. حالات ترقيق الراء (4 حالات + الإمالة)", "صفحة 50 من المقرر", "#0891B2",
                        new LeafNode("الحالة 1: مكسورة في نفسها", "متحركة", "تُرقّق الراء إذا كانت مكسورة (وصلاً).", "رِيحٌ • كَرِيمٍ • يُرِيدُ"),
                        new LeafNode("الحالة 2: ساكنة وقبلها كسر أصلي", "وليس بعدها استعلاء مفتوح", "راء ساكنة سكوناً أصلياً أو عارضاً للوقف بعد كسر.", "فِرْعَوْنَ • شِرْعَةً • وَٱصْبِرْ"),
                        new LeafNode("الحالة 3: ساكنة للوقف بعد ساكن بعد كسر", "أو بعد ياء مدية", "قبلها حرف ساكن غير مستعلٍ مسبوق بكسر، أو ياء مدية.", "حِجْرٍ • قَدِيرٌ • بَصِيرٌ (وقفاً)"),
                        new LeafNode("الحالة 4: ساكنة للوقف بعد ياء لين + الإمالة", "ياء ساكنة بعد فتح", "بعد ياء لين وقفاً نحو خَيْرٍ، كما تُرقّق وجوباً بسبب الإمالة في ﴿مَجْر۪ىٰهَا﴾ [هود: 41].", "خَيْرٍ • طَيْرٍ • لَا ضَيْرَ • مَجْر۪ىٰهَا")
                ),
                new BranchNode("4. ما يجوز فيه الوجهان (التفخيم والترقيق)", "صفحة 51 من المقرر + الإثرائي", "#7E22CE",
                        new LeafNode("1. كلمة ﴿فِرْقٍ﴾ [الشعراء: 63]", "وصلاً ووقفاً", "ساكنة بعد كسر وبعدها حرف استعلاء مكسور (القاف) — والترقيق أولى وصلاً.", "كُلُّ فِرْقٍ كَٱلطَّوْدِ"),
                        new LeafNode("2. كلمتا ﴿مِصْرَ﴾ و﴿ٱلْقِطْرِ﴾ عند الوقف", "ساكنة بعد استعلاء ساكن بعد كسر", "في ﴿مِصْرَ﴾ التفخيم أولى، وفي ﴿ٱلْقِطْرِ﴾ الترقيق أولى (ومثلهما في الوقف للياء المحذوفة: يَسْرِ، وَنُذُرِ، فَأَسْرِ).", "ٱدْخُلُواْ مِصْرَ • عَيْنَ ٱلْقِطْرِ • وَٱلَّيْلِ إِذَا يَسْرِ")
                )
        );
        for (BranchNode b : branches) addBranchCard(b, true);
    }

    private void renderFlashcards() {
        List<FlashCardItem> cards = Arrays.asList(
                new FlashCardItem("النون الساكنة", "#047857",
                        "ما حروف الإظهار الحلقي وما الجملة الجامعة لها في المقرر؟",
                        "ستة حروف: (ء، هـ، ع، ح، غ، خ) — يجمعها أوائل: «أهوى هوى عبدٍ حكى غدير خم»."),
                new FlashCardItem("النون الساكنة", "#0D9488",
                        "ما الكلمات الأربع المستثناة من الإدغام بغنة (الإظهار المطلق)؟",
                        "﴿ٱلدُّنْيَا﴾، ﴿بُنْيَـٰنٌ﴾، ﴿صِنْوَانٌ﴾، ﴿قِنْوَانٌ﴾ — لأن النون وحرف الإدغام اجتمعا في كلمة واحدة."),
                new FlashCardItem("النون الساكنة", "#0284C7",
                        "كيف يُعرف سكون النون المُظهَرة مقارنة بالنون المُدغَمة أو المُخفاة في ضبط المصحف؟",
                        "المُظهَرة يوضع فوقها رأس حاء صغيرة (نْ)، بينما المُدغَمة والمُخفاة تُجرَّد من علامة السكون، وفي الإقلاب توضع ميم صغيرة (مۢ)."),
                new FlashCardItem("النون الساكنة", "#16A34A",
                        "كم عدد حروف الإخفاء الحقيقي وما بيت التحفة الجامع لها؟",
                        "15 حرفاً في أوائل: «صِفْ ذَا ثَنَا كَمْ جَادَ شَخْصٌ قَدْ سَمَا — دُمْ طَيِّبًا زِدْ فِى تُقًى ضَعْ ظَالِمَا»."),
                new FlashCardItem("الميم الساكنة", "#0F766E",
                        "ما الفرق في المقرر بين «الإظهار الشفوي» و«الإظهار المشهور» للميم الساكنة؟",
                        "خصّ المقرر «الإظهار الشفوي» بحرفي الواو والفاء (لشدة التحذير من الإخفاء عندهما)، وسمّى الباقي (24 حرفاً) «إظهاراً مشهوراً»؛ والمعتمد عند الجمهور تسمية الكل إظهاراً شفوياً وهو أشدّ عند (و، ف)."),
                new FlashCardItem("الميم الساكنة", "#059669",
                        "ما حكم الميم الساكنة في ﴿تَرْمِيهِم بِحِجَارَةٍ﴾ و﴿إِنَّهَا عَلَيْهِم مُّؤْصَدَةٌ﴾؟",
                        "في ﴿تَرْمِيهِم بِحِجَارَةٍ﴾: إخفاء شفوي بغنة (بعدها باء). وفي ﴿عَلَيْهِم مُّؤْصَدَةٌ﴾: إدغام متماثلين/شفوي بغنة (بعدها ميم)."),
                new FlashCardItem("المدود", "#CA8A04",
                        "ما المدود الأربعة الملحقة بالمد الطبيعي ومقدار مدّ كل منها؟",
                        "1) مد العوض (وقفاً)، 2) مد البدل، 3) مد التمكين، 4) مد الصلة الصغرى — وتُمد جميعها حركتين."),
                new FlashCardItem("المدود", "#B45309",
                        "ما الموضعان المستثنيان من قاعدة مد الصلة الصغرى عند حفص؟",
                        "1) ﴿وَيَخْلُدْ فِيهِۦ مُهَانًا﴾ [الفرقان: 69]: تُمد حركتين استثناءً رغم سكون ما قبلها.\n2) ﴿وَإِن تَشْكُرُواْ يَرْضَهُ لَكُمْ﴾ [الزمر: 7]: لا تُمد استثناءً رغم وقوعها بين متحركين."),
                new FlashCardItem("المدود", "#9333EA",
                        "لماذا سُمّي «مد البدل» بهذا الاسم وما أصل ﴿ءَادَمَ، إِيمَـٰنًا، أُوتُواْ﴾؟",
                        "لأن أصله همزتان الأولى متحركة والثانية ساكنة فأُبدلت الثانية حرف مد يناسب الأولى: (أَأْدَمَ ← ءَادَمَ)، (إِئْمَانًا ← إِيمَانًا)، (أُؤْتُوا ← أُوتُوا)."),
                new FlashCardItem("المدود", "#A16207",
                        "متى لا يتحقق مد العوض عند الوقف على التنوين المنصوب؟",
                        "إذا كان التنوين المنصوب على التاء المربوطة نحو ﴿رَحْمَةً، جَنَّةً﴾؛ إذ يُوقف عليها بهاء ساكنة لا بألف."),
                new FlashCardItem("المدود", "#DC2626",
                        "ما الفرق في الحكم والمقدار بين المد المتصل والمد المنفصل من طريق الشاطبية؟",
                        "كلاهما يُمد 4 أو 5 حركات من طريق الشاطبية، لكن المتصل حكمه «واجب» (في كلمة واحدة)، والمنفصل حكمه «جائز» (في كلمتين)."),
                new FlashCardItem("المدود", "#991B1B",
                        "ما الموضعان الوحيدان في القرآن للمد اللازم الكلمي المخفف؟",
                        "كلمة ﴿ءَآلْـَٔـٰنَ﴾ في سورة يونس في موضعين فقط: الآية 51 ﴿ءَآلْـَٔـٰنَ وَقَدْ كُنتُم﴾ والآية 91 ﴿ءَآلْـَٔـٰنَ وَقَدْ عَصَيْتَ﴾ — وتُمد 6 حركات."),
                new FlashCardItem("المدود", "#1D4ED8",
                        "ما حروف المد اللازم الحرفي وحروف الطبيعي الحرفي في فواتح السور؟ وما حكم حرف العين؟",
                        "اللازم الحرفي (8 حروف): «كَمْ عَسَلَ نَقَصَ» تُمد 6 حركات — إلا العين (ع) في مريم والشورى فتُمد 4 أو 6 لأن وسطها ياء لين. الطبيعي الحرفي (5 حروف): «حَىٌّ طَهُرَ» تُمد حركتين. والألف لا مدّ فيها."),
                new FlashCardItem("التفخيم والترقيق", "#9A3412",
                        "ما قاعدة الألف المدية؟ وما حكم الألف عند الوقف على ﴿قَدِيرًا﴾ و﴿بَصِيرًا﴾؟",
                        "الألف تتبع ما قبلها تفخيماً وترقيقاً؛ وعند الوقف على ﴿قَدِيرًا، بَصِيرًا﴾ تُثبت ألف مد عوض بعد راء مفتوحة مفخمة فتُفخّم الألف."),
                new FlashCardItem("التفخيم والترقيق", "#1E3A8A",
                        "متى تُفخّم لام لفظ الجلالة ومتى تُرقّق؟",
                        "تُفخّم بعد فتح أو ضم أو ابتداءً بها (قُلْ صَدَقَ ٱللَّهُ، يُبَيِّنُ ٱللَّهُ)، وتُرقّق بعد كسر أصلي أو عارض (بِسْمِ ٱللَّهِ، وَلِلَّهِ، قَوْمًا ٱللَّهُ)."),
                new FlashCardItem("التفخيم والترقيق", "#7C2D12",
                        "لماذا تُفخّم الراء في ﴿قِرْطَاسٍ﴾ و﴿ٱرْجِعِى﴾ رغم سبقها بكسر؟",
                        "في ﴿قِرْطَاسٍ﴾: لوقوع حرف استعلاء مفتوح بعدها في نفس الكلمة (ح4). وفي ﴿ٱرْجِعِى﴾: لأن قبلها همزة وصل مكسورة كسراً عارضاً (ح5)."),
                new FlashCardItem("التفخيم والترقيق", "#0891B2",
                        "ما حكم الراء في ﴿ٱلْغَفُورُ﴾ [الشورى: 5] وصلاً ووقفاً؟",
                        "وصلاً: تفخيم الحالة 1 (مضمومة في نفسها). وعند الوقف عليها اختباراً: تفخيم الحالة 3 (ساكنة للوقف بعد واو مدية قبلها ضم)."),
                new FlashCardItem("التفخيم والترقيق", "#0891B2",
                        "ما حكم الراء عند الوقف على ﴿وَالْفَجْرِ﴾، ﴿حِجْرٍ﴾، و﴿خَيْرٍ﴾؟",
                        "﴿وَالْفَجْرِ﴾: تفخيم ح3 (بعد ساكن بعد فتح). ﴿حِجْرٍ﴾: ترقيق ح3 (بعد ساكن بعد كسر). ﴿خَيْرٍ﴾: ترقيق ح4 (بعد ياء لين)."),
                new FlashCardItem("التفخيم والترقيق", "#7E22CE",
                        "ما الكلمات التي يجوز فيها الوجهان في الراء عند حفص؟",
                        "﴿فِرْقٍ﴾ [الشعراء: 63] وصلاً ووقفاً، و﴿مِصْرَ﴾ و﴿ٱلْقِطْرِ﴾ وقفاً (وكذلك ﴿يَسْرِ، وَنُذُرِ، فَأَسْرِ﴾ وقفاً لمراعاة الياء المحذوفة)."),
                new FlashCardItem("سور الحفظ", "#0F5C4A",
                        "ما معنى ﴿قَفَّيْنَا﴾ و﴿كِفْلَيْنِ﴾ في الحديد، و﴿مَقْتًا﴾ في الصف، و﴿أَضْغَانَهُمْ﴾ و﴿لَحْنِ الْقَوْلِ﴾ في محمد؟",
                        "قَفَّيْنَا: أتبعنا • كِفْلَيْنِ: نصيبين • مَقْتًا: أشدّ البغض • أَضْغَانَهُمْ: أحقادهم • لَحْنِ الْقَوْلِ: فلتات اللسان الدالة على نفاقهم.")
        );

        for (int i = 0; i < cards.size(); i++) {
            addFlashcardView(i + 1, cards.get(i));
        }
    }

    private void addRootBanner(String title, String subtitle, String colorHex, String quizTopic) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        card.setRadius(dp(16));
        card.setCardElevation(dp(3));
        card.setCardBackgroundColor(Color.parseColor(colorHex));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.addView(box);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(16.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.WHITE);
        box.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextSize(12.5f);
        tvSub.setTextColor(Color.parseColor("#E2E8F0"));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(4);
        tvSub.setLayoutParams(slp);
        box.addView(tvSub);

        MaterialButton btnDrill = new MaterialButton(this);
        btnDrill.setText("تدرّب الآن على هذا الباب في بنك الاختبارات");
        btnDrill.setTextSize(12.5f);
        btnDrill.setTypeface(null, Typeface.BOLD);
        btnDrill.setCornerRadius(dp(10));
        btnDrill.setBackgroundColor(Color.parseColor("#26FFFFFF"));
        btnDrill.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        blp.topMargin = dp(10);
        btnDrill.setLayoutParams(blp);
        btnDrill.setOnClickListener(v -> {
            Intent intent = new Intent(this, InfiniteQuizActivity.class);
            intent.putExtra("init_topic", quizTopic);
            startActivity(intent);
        });
        box.addView(btnDrill);

        container.addView(card);
    }

    private void addBranchCard(BranchNode branch, boolean initiallyExpanded) {
        int rawColor = Color.parseColor(branch.colorHex);
        int accent = adaptColorForNight(rawColor);

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(11);
        card.setLayoutParams(lp);
        card.setRadius(dp(14));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_surface));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(accent);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        card.addView(root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(12), dp(14), dp(12));
        header.setBackgroundColor(Color.argb(CurriculumRepository.isNightModeActive(this) ? 45 : 22,
                Color.red(rawColor), Color.green(rawColor), Color.blue(rawColor)));
        root.addView(header);

        View colorBar = new View(this);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(accent);
        barBg.setCornerRadius(dp(4));
        colorBar.setBackground(barBg);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(5), dp(36));
        barLp.setMarginEnd(dp(10));
        colorBar.setLayoutParams(barLp);
        header.addView(colorBar);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(titleCol);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(branch.title);
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(accent);
        titleCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(branch.subtitle);
        tvSub.setTextSize(12f);
        tvSub.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        titleCol.addView(tvSub);

        TextView tvChevron = new TextView(this);
        tvChevron.setText(initiallyExpanded ? "▼" : "◀");
        tvChevron.setTextSize(13f);
        tvChevron.setTextColor(accent);
        tvChevron.setPadding(dp(8), dp(4), dp(4), dp(4));
        header.addView(tvChevron);

        LinearLayout treeWrap = new LinearLayout(this);
        treeWrap.setOrientation(LinearLayout.HORIZONTAL);
        treeWrap.setPadding(dp(12), dp(10), dp(14), dp(12));
        treeWrap.setVisibility(initiallyExpanded ? View.VISIBLE : View.GONE);
        root.addView(treeWrap);

        View stem = new View(this);
        stem.setBackgroundColor(Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent)));
        LinearLayout.LayoutParams stemLp = new LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT);
        stemLp.setMarginEnd(dp(10));
        stem.setLayoutParams(stemLp);
        treeWrap.addView(stem);

        LinearLayout leavesCol = new LinearLayout(this);
        leavesCol.setOrientation(LinearLayout.VERTICAL);
        leavesCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        treeWrap.addView(leavesCol);

        for (int i = 0; i < branch.leaves.size(); i++) {
            LeafNode leaf = branch.leaves.get(i);
            LinearLayout leafBox = new LinearLayout(this);
            leafBox.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable leafBg = new GradientDrawable();
            leafBg.setColor(ContextCompat.getColor(this, R.color.surface_subtle));
            leafBg.setCornerRadius(dp(10));
            leafBg.setStroke(dp(1), ContextCompat.getColor(this, R.color.divider));
            leafBox.setBackground(leafBg);
            leafBox.setPadding(dp(10), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) flp.topMargin = dp(8);
            leafBox.setLayoutParams(flp);

            LinearLayout leafHead = new LinearLayout(this);
            leafHead.setOrientation(LinearLayout.HORIZONTAL);
            leafHead.setGravity(Gravity.CENTER_VERTICAL);
            leafBox.addView(leafHead);

            TextView tvLeafTitle = new TextView(this);
            tvLeafTitle.setText("● " + leaf.title);
            tvLeafTitle.setTextSize(13.5f);
            tvLeafTitle.setTypeface(null, Typeface.BOLD);
            tvLeafTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvLeafTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            leafHead.addView(tvLeafTitle);

            if (!leaf.badge.isEmpty()) {
                TextView tvBadge = new TextView(this);
                tvBadge.setText(leaf.badge);
                tvBadge.setTextSize(11f);
                tvBadge.setTypeface(null, Typeface.BOLD);
                tvBadge.setTextColor(Color.WHITE);
                GradientDrawable bgBadge = new GradientDrawable();
                bgBadge.setColor(rawColor);
                bgBadge.setCornerRadius(dp(20));
                tvBadge.setBackground(bgBadge);
                tvBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
                leafHead.addView(tvBadge);
            }

            if (!leaf.detail.isEmpty()) {
                TextView tvDetail = new TextView(this);
                tvDetail.setText(leaf.detail);
                tvDetail.setTextSize(12.8f);
                tvDetail.setLineSpacing(dp(2), 1.3f);
                tvDetail.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                dlp.topMargin = dp(4);
                tvDetail.setLayoutParams(dlp);
                leafBox.addView(tvDetail);
            }

            if (!leaf.examples.isEmpty()) {
                TextView tvEx = new TextView(this);
                tvEx.setTag("QURAN_FONT");
                tvEx.setText(leaf.examples);
                tvEx.setTextSize(16f);
                tvEx.setLineSpacing(dp(3), 1.35f);
                tvEx.setTextColor(accent);
                tvEx.setBackgroundResource(R.drawable.bg_example_box);
                tvEx.setPadding(dp(10), dp(6), dp(10), dp(6));
                LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                elp.topMargin = dp(6);
                tvEx.setLayoutParams(elp);
                leafBox.addView(tvEx);
            }

            leavesCol.addView(leafBox);
        }

        header.setOnClickListener(v -> {
            boolean show = treeWrap.getVisibility() != View.VISIBLE;
            treeWrap.setVisibility(show ? View.VISIBLE : View.GONE);
            tvChevron.setText(show ? "▼" : "◀");
        });

        expandCallbacks.add(() -> {
            treeWrap.setVisibility(View.VISIBLE);
            tvChevron.setText("▼");
        });
        collapseCallbacks.add(() -> {
            treeWrap.setVisibility(View.GONE);
            tvChevron.setText("◀");
        });

        container.addView(card);
    }

    private void addFlashcardView(int num, FlashCardItem item) {
        int rawColor = Color.parseColor(item.colorHex);
        int accent = adaptColorForNight(rawColor);

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setRadius(dp(14));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_surface));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(this, R.color.divider));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(box);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(topRow);

        TextView tvCat = new TextView(this);
        tvCat.setText("س" + num + " • " + item.category);
        tvCat.setTextSize(11.5f);
        tvCat.setTypeface(null, Typeface.BOLD);
        tvCat.setTextColor(Color.WHITE);
        GradientDrawable catBg = new GradientDrawable();
        catBg.setColor(rawColor);
        catBg.setCornerRadius(dp(16));
        tvCat.setBackground(catBg);
        tvCat.setPadding(dp(9), dp(3), dp(9), dp(3));
        topRow.addView(tvCat);

        TextView tvTapHint = new TextView(this);
        tvTapHint.setText("اضغط لإظهار الإجابة ▼");
        tvTapHint.setTextSize(11.5f);
        tvTapHint.setTextColor(accent);
        tvTapHint.setGravity(Gravity.END);
        tvTapHint.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(tvTapHint);

        TextView tvQ = new TextView(this);
        tvQ.setText(item.question);
        tvQ.setTextSize(14.5f);
        tvQ.setTypeface(null, Typeface.BOLD);
        tvQ.setLineSpacing(dp(2), 1.3f);
        tvQ.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = dp(8);
        tvQ.setLayoutParams(qlp);
        box.addView(tvQ);

        TextView tvA = new TextView(this);
        tvA.setText(item.answer);
        tvA.setTextSize(13.8f);
        tvA.setLineSpacing(dp(3), 1.4f);
        tvA.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        tvA.setBackgroundResource(R.drawable.bg_tip_box);
        tvA.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(10);
        tvA.setLayoutParams(alp);
        tvA.setVisibility(View.GONE);
        box.addView(tvA);

        card.setOnClickListener(v -> {
            boolean show = tvA.getVisibility() != View.VISIBLE;
            tvA.setVisibility(show ? View.VISIBLE : View.GONE);
            tvTapHint.setText(show ? "إخفاء الإجابة ▲" : "اضغط لإظهار الإجابة ▼");
        });

        expandCallbacks.add(() -> {
            tvA.setVisibility(View.VISIBLE);
            tvTapHint.setText("إخفاء الإجابة ▲");
        });
        collapseCallbacks.add(() -> {
            tvA.setVisibility(View.GONE);
            tvTapHint.setText("اضغط لإظهار الإجابة ▼");
        });

        container.addView(card);
    }

    private void applyQuranFontsToMarkedViews(View v) {
        Typeface qFont = CurriculumRepository.getQuranTypeface(this);
        if (qFont == null) return;
        if ("QURAN_FONT".equals(v.getTag()) && v instanceof TextView) {
            ((TextView) v).setTypeface(qFont);
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyQuranFontsToMarkedViews(vg.getChildAt(i));
            }
        }
    }

    private int adaptColorForNight(int color) {
        if (!CurriculumRepository.isNightModeActive(this)) return color;
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (hsv[2] < 0.72f) hsv[2] = 0.85f;
        if (hsv[1] > 0.60f) hsv[1] = 0.55f;
        return Color.HSVToColor(hsv);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
