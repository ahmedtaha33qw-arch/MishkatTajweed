package com.mishkat.tajweed;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AdvancedExtractorActivity extends AppCompatActivity {

    public static final String EXTRA_INIT_SURAH_ID = "init_surah_id";
    public static final String EXTRA_INIT_RULE_CODE = "init_rule_code";
    public static final String EXTRA_INIT_AYAH_FROM = "init_ayah_from";
    public static final String EXTRA_INIT_AYAH_TO = "init_ayah_to";

    private MaterialButton btnSurah, btnCategory, btnRule, btnRun;
    private EditText etAyahFrom, etAyahTo;
    private LinearLayout advFilterBody, layoutSubTypeSection;
    private TextView tvFilterHeaderSummary, tvToggleFiltersLabel, tvSubTypeLabel, tvStatsBar;
    private ChipGroup chipGroupPresets, chipGroupSubTypes;
    private MaterialSwitch switchIncludeAyah;
    private WebView webViewTable;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private MushafDatabaseHelper dbHelper;
    private List<MushafDatabaseHelper.SurahInfo> surahs = new ArrayList<>();
    private List<MushafDatabaseHelper.RuleInfo> rulesList = new ArrayList<>();
    private Map<String, MushafDatabaseHelper.RuleInfo> rulesMap;

    private int selectedSurahId = 4; // Default: An-Nisa 131-133 (famous curriculum exercise)
    private String selectedSurahName = "سورة النساء";
    private String selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM;
    private String selectedCategoryLabel = "التفخيم والترقيق معاً";
    private String selectedRuleCode = "ALL";
    private String selectedRuleLabel = "جميع أحكام الباب";
    private String selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
    private String selectedSubTypeLabel = "الكل";
    private boolean filtersExpanded = true;

    private int currentTotalCount = 0;
    private String currentExportTitle = "جدول استخراج أحكام التجويد";
    private String currentExportSummary = "";

    private ActivityResultLauncher<String> saveXlsxLauncher;
    private ActivityResultLauncher<String> saveCsvLauncher;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_advanced_extractor);

        saveXlsxLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                uri -> {
                    if (uri != null) exportToUserUri(uri, true);
                });

        saveCsvLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"),
                uri -> {
                    if (uri != null) exportToUserUri(uri, false);
                });

        MaterialToolbar toolbar = findViewById(R.id.toolbarAdvExtract);
        toolbar.setNavigationOnClickListener(v -> finish());

        chipGroupPresets = findViewById(R.id.chipGroupPresets);
        advFilterBody = findViewById(R.id.advFilterBody);
        layoutSubTypeSection = findViewById(R.id.layoutSubTypeSection);
        tvFilterHeaderSummary = findViewById(R.id.tvFilterHeaderSummary);
        tvToggleFiltersLabel = findViewById(R.id.tvToggleFiltersLabel);
        tvSubTypeLabel = findViewById(R.id.tvSubTypeLabel);
        tvStatsBar = findViewById(R.id.tvAdvStatsBar);
        btnSurah = findViewById(R.id.btnAdvSurah);
        btnCategory = findViewById(R.id.btnAdvCategory);
        btnRule = findViewById(R.id.btnAdvRule);
        btnRun = findViewById(R.id.btnAdvRun);
        etAyahFrom = findViewById(R.id.etAdvAyahFrom);
        etAyahTo = findViewById(R.id.etAdvAyahTo);
        chipGroupSubTypes = findViewById(R.id.chipGroupSubTypes);
        switchIncludeAyah = findViewById(R.id.switchIncludeAyahExport);
        webViewTable = findViewById(R.id.webViewAdvTable);

        WebSettings ws = webViewTable.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDefaultTextEncodingName("utf-8");
        webViewTable.setBackgroundColor(Color.TRANSPARENT);
        webViewTable.addJavascriptInterface(new AdvTableJsBridge(), "AdvBridge");

        findViewById(R.id.btnToggleFilters).setOnClickListener(v -> setFiltersExpanded(!filtersExpanded));

        btnSurah.setOnClickListener(v -> {
            if (surahs.isEmpty()) return;
            PickerBottomSheetHelper.showSurahPicker(this, surahs, true, selectedSurahId, entry -> {
                selectedSurahId = entry.intValue;
                selectedSurahName = (selectedSurahId == 0) ? "المصحف كاملاً" : entry.title;
                etAyahFrom.setText("");
                etAyahTo.setText("");
                updateAyahInputsEnabled();
                updateFilterButtonLabels();
                runAdvancedExtraction();
            });
        });

        btnCategory.setOnClickListener(v ->
                PickerBottomSheetHelper.showAdvancedCategoryPicker(this, selectedCategoryCode, entry -> {
                    selectedCategoryCode = entry.id;
                    selectedCategoryLabel = entry.title;
                    selectedRuleCode = "ALL";
                    selectedRuleLabel = "جميع أحكام الباب";
                    selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
                    selectedSubTypeLabel = "الكل";
                    rebuildSubTypeChips();
                    updateFilterButtonLabels();
                    runAdvancedExtraction();
                }));

        btnRule.setOnClickListener(v -> {
            if (rulesList.isEmpty()) return;
            PickerBottomSheetHelper.showScopedRulePicker(this, selectedCategoryCode, rulesList, selectedRuleCode, entry -> {
                selectedRuleCode = entry.id;
                selectedRuleLabel = entry.title;
                selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
                selectedSubTypeLabel = "الكل";
                rebuildSubTypeChips();
                updateFilterButtonLabels();
                runAdvancedExtraction();
            });
        });

        btnRun.setOnClickListener(v -> runAdvancedExtraction());

        TextView.OnEditorActionListener ayahEnterListener = (tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO) {
                runAdvancedExtraction();
                return true;
            }
            return false;
        };
        etAyahFrom.setOnEditorActionListener(ayahEnterListener);
        etAyahTo.setOnEditorActionListener(ayahEnterListener);

        switchIncludeAyah.setOnCheckedChangeListener((b, isChecked) -> runAdvancedExtraction());

        findViewById(R.id.btnExportXlsx).setOnClickListener(v -> showExportChoiceSheet(true));
        findViewById(R.id.btnExportCsv).setOnClickListener(v -> showExportChoiceSheet(false));
        findViewById(R.id.btnExportMore).setOnClickListener(v -> showMoreExportOptions());
        findViewById(R.id.btnPracticeScopeQuiz).setOnClickListener(v -> launchScopedQuiz());

        setupCurriculumPresets();
        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));

        int initSurah = getIntent().getIntExtra(EXTRA_INIT_SURAH_ID, -1);
        String initRule = getIntent().getStringExtra(EXTRA_INIT_RULE_CODE);
        int initAyahFrom = getIntent().getIntExtra(EXTRA_INIT_AYAH_FROM, 0);
        int initAyahTo = getIntent().getIntExtra(EXTRA_INIT_AYAH_TO, 0);

        dbHelper = MushafDatabaseHelper.getInstance(this);
        executor.execute(() -> {
            boolean ready = dbHelper.ensureReady();
            if (ready) {
                surahs = dbHelper.getAllSurahs();
                rulesMap = dbHelper.getRulesMap();
                rulesList = new ArrayList<>(rulesMap.values());
            }
            runOnUiThread(() -> {
                if (!ready) {
                    tvStatsBar.setText("قاعدة بيانات المصحف غير مدمجة بعد.");
                    return;
                }
                if (initSurah >= 0) {
                    applyInitialSelection(initSurah, initRule, initAyahFrom, initAyahTo);
                } else {
                    // Default curriculum preset: An-Nisa 131-134 (Alif, Raa & Lafz al-Jalalah)
                    applyPreset(4, 131, 134, MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM, "التفخيم والترقيق معاً", "ALL", "جميع أحكام الباب");
                }
            });
        });
    }

    private void applyInitialSelection(int surahId, String ruleCode, int ayahFrom, int ayahTo) {
        selectedSurahId = surahId;
        selectedSurahName = findSurahName(surahId);
        etAyahFrom.setText(ayahFrom > 0 ? String.valueOf(ayahFrom) : "");
        etAyahTo.setText(ayahTo > 0 ? String.valueOf(ayahTo) : "");

        if (MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(ruleCode)) {
            selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM;
            selectedCategoryLabel = "التفخيم والترقيق معاً";
            selectedRuleCode = "ALL";
            selectedRuleLabel = "جميع أحكام الباب";
        } else if (MushafDatabaseHelper.FILTER_MADD_GROUP.equals(ruleCode)) {
            selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_MADD;
            selectedCategoryLabel = "أحكام المدود";
            selectedRuleCode = "ALL";
            selectedRuleLabel = "جميع أحكام الباب";
        } else if (MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(ruleCode)) {
            selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH;
            selectedCategoryLabel = "أحكام القلقلة";
            selectedRuleCode = "ALL";
            selectedRuleLabel = "جميع أحكام الباب";
        } else if (ruleCode != null && !"ALL".equals(ruleCode) && rulesMap != null && rulesMap.containsKey(ruleCode)) {
            if (MushafDatabaseHelper.isNoonTanweenRuleCode(ruleCode)) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_NOON;
                selectedCategoryLabel = "النون الساكنة والتنوين";
            } else if ("idgham_shafawi".equals(ruleCode) || "ikhfa_shafawi".equals(ruleCode) || "izhar_shafawi".equals(ruleCode)) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_MEEM;
                selectedCategoryLabel = "أحكام الميم الساكنة";
            } else if (ruleCode.startsWith("madd_")) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_MADD;
                selectedCategoryLabel = "أحكام المدود";
            } else if (ruleCode.startsWith("qalqalah_")) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH;
                selectedCategoryLabel = "أحكام القلقلة";
            } else if (ruleCode.startsWith("raa_")) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_RAA;
                selectedCategoryLabel = "أحكام الراء";
            } else if (ruleCode.startsWith("lafz_jalalah_")) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_JALALAH;
                selectedCategoryLabel = "لام لفظ الجلالة";
            } else if (ruleCode.startsWith("alif_")) {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_ALIF;
                selectedCategoryLabel = "الألف المدية";
            } else {
                selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_ALL;
                selectedCategoryLabel = "جميع الأبواب";
            }
            selectedRuleCode = ruleCode;
            selectedRuleLabel = rulesMap.get(ruleCode).nameAr;
        } else {
            selectedCategoryCode = MushafDatabaseHelper.QUIZ_TOPIC_ALL;
            selectedCategoryLabel = "جميع الأبواب";
            selectedRuleCode = "ALL";
            selectedRuleLabel = "جميع أحكام الباب";
        }
        selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
        selectedSubTypeLabel = "الكل";
        updateAyahInputsEnabled();
        rebuildSubTypeChips();
        updateFilterButtonLabels();
        runAdvancedExtraction();
    }

    private void setupCurriculumPresets() {
        chipGroupPresets.removeAllViews();
        addPresetChip("النساء 131–134 (الألف والراء والجلالة)", () ->
                applyPreset(4, 131, 134, MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM, "التفخيم والترقيق معاً", "ALL", "جميع أحكام الباب"));
        addPresetChip("الغاشية (النون والتنوين)", () ->
                applyPreset(88, 0, 0, MushafDatabaseHelper.QUIZ_TOPIC_NOON, "النون الساكنة والتنوين", "ALL", "جميع أحكام الباب"));
        addPresetChip("الفيل (الميم الساكنة)", () ->
                applyPreset(105, 0, 0, MushafDatabaseHelper.QUIZ_TOPIC_MEEM, "أحكام الميم الساكنة", "ALL", "جميع أحكام الباب"));
        addPresetChip("التكوير (الإخفاء الحقيقي)", () ->
                applyPreset(81, 0, 0, MushafDatabaseHelper.QUIZ_TOPIC_NOON, "النون الساكنة والتنوين", "ikhfa_haqiqi", "إخفاء حقيقي"));
        addPresetChip("النبأ (الإدغام)", () ->
                applyPreset(78, 0, 0, MushafDatabaseHelper.QUIZ_TOPIC_NOON, "النون الساكنة والتنوين", "idgham_ghunnah", "إدغام بغنة"));
        addPresetChip("الأنعام 80 (تمرين المدود)", () ->
                applyPreset(6, 80, 80, MushafDatabaseHelper.QUIZ_TOPIC_MADD, "أحكام المدود", "ALL", "جميع أحكام الباب"));
        addPresetChip("الشورى 1–10 (المدود)", () ->
                applyPreset(42, 1, 10, MushafDatabaseHelper.QUIZ_TOPIC_MADD, "أحكام المدود", "ALL", "جميع أحكام الباب"));
        addPresetChip("البروج (القلقلة صغرى وكبرى)", () ->
                applyPreset(85, 0, 0, MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH, "أحكام القلقلة", "ALL", "جميع أحكام الباب"));
        addPresetChip("الأنعام 106–110 (الألف والراء والجلالة)", () ->
                applyPreset(6, 106, 110, MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM, "التفخيم والترقيق معاً", "ALL", "جميع أحكام الباب"));
    }

    private void addPresetChip(String label, Runnable action) {
        Chip chip = new Chip(this);
        chip.setText(label);
        chip.setCheckable(false);
        Typeface uiFont = CurriculumRepository.getUiArabicTypeface(this);
        if (uiFont != null) chip.setTypeface(uiFont);
        chip.setOnClickListener(v -> action.run());
        chipGroupPresets.addView(chip);
    }

    private void applyPreset(int surahId, int fromAyah, int toAyah,
                             String catCode, String catLabel,
                             String ruleCode, String ruleLabel) {
        selectedSurahId = surahId;
        selectedSurahName = findSurahName(surahId);
        etAyahFrom.setText(fromAyah > 0 ? String.valueOf(fromAyah) : "");
        etAyahTo.setText(toAyah > 0 ? String.valueOf(toAyah) : "");
        selectedCategoryCode = catCode;
        selectedCategoryLabel = catLabel;
        selectedRuleCode = ruleCode;
        selectedRuleLabel = ruleLabel;
        selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
        selectedSubTypeLabel = "الكل";
        updateAyahInputsEnabled();
        rebuildSubTypeChips();
        updateFilterButtonLabels();
        runAdvancedExtraction();
    }

    private void setFiltersExpanded(boolean expanded) {
        filtersExpanded = expanded;
        advFilterBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
        tvToggleFiltersLabel.setText(expanded ? "إخفاء ▴" : "تعديل المرشحات ▾");
    }

    private void updateAyahInputsEnabled() {
        boolean en = selectedSurahId > 0;
        etAyahFrom.setEnabled(en);
        etAyahTo.setEnabled(en);
        etAyahFrom.setAlpha(en ? 1.0f : 0.45f);
        etAyahTo.setAlpha(en ? 1.0f : 0.45f);
        int maxAyah = findSurahAyahCount(selectedSurahId);
        etAyahTo.setHint(maxAyah > 0 ? ("إلى (" + maxAyah + ")") : "إلى آية");
    }

    private int findSurahAyahCount(int id) {
        if (id <= 0) return 0;
        for (MushafDatabaseHelper.SurahInfo s : surahs) {
            if (s.id == id) return s.ayahCount;
        }
        return 0;
    }

    private void updateFilterButtonLabels() {
        btnSurah.setText(selectedSurahName);
        btnCategory.setText("الباب: " + selectedCategoryLabel);
        btnRule.setText("الحكم: " + selectedRuleLabel);

        String rangeStr = buildAyahRangeLabel(parseIntOrZero(etAyahFrom), parseIntOrZero(etAyahTo));
        tvFilterHeaderSummary.setText(selectedSurahName + rangeStr + " • " + selectedRuleLabel);
    }

    private void rebuildSubTypeChips() {
        chipGroupSubTypes.removeAllViews();
        List<String[]> options = new ArrayList<>();

        boolean isNoonContext = MushafDatabaseHelper.QUIZ_TOPIC_NOON.equals(selectedCategoryCode)
                || MushafDatabaseHelper.isNoonTanweenRuleCode(selectedRuleCode);
        boolean isRaaContext = MushafDatabaseHelper.QUIZ_TOPIC_RAA.equals(selectedCategoryCode)
                || selectedRuleCode.startsWith("raa_");
        boolean isJalalahContext = MushafDatabaseHelper.QUIZ_TOPIC_JALALAH.equals(selectedCategoryCode)
                || selectedRuleCode.startsWith("lafz_jalalah_");
        boolean isAlifContext = MushafDatabaseHelper.QUIZ_TOPIC_ALIF.equals(selectedCategoryCode)
                || selectedRuleCode.startsWith("alif_");
        boolean isTafkheemCombined = MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM.equals(selectedCategoryCode)
                && "ALL".equals(selectedRuleCode);
        boolean isMeemContext = MushafDatabaseHelper.QUIZ_TOPIC_MEEM.equals(selectedCategoryCode)
                || "izhar_shafawi".equals(selectedRuleCode);
        boolean isMaddContext = MushafDatabaseHelper.QUIZ_TOPIC_MADD.equals(selectedCategoryCode)
                || selectedRuleCode.startsWith("madd_");
        boolean isQalqalahContext = MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH.equals(selectedCategoryCode)
                || selectedRuleCode.startsWith("qalqalah_");

        if (isNoonContext) {
            tvSubTypeLabel.setText("تصفية الصيغة (النون الساكنة / التنوين):");
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "الكل (نون + تنوين)"});
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_NOON_ALL, "النون الساكنة (الكل)"});
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_NOON_WORD, "نون ساكنة (في كلمة)"});
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_NOON_TWO_WORDS, "نون ساكنة (في كلمتين)"});
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_TANWEEN, "التنوين فقط"});
        } else if (isTafkheemCombined) {
            tvSubTypeLabel.setText("تصفية سريعة لحالات الألف والراء ولفظ الجلالة:");
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "الكل (الألف والراء ولفظ الجلالة)"});
            options.add(new String[]{"alif_taf_istila", "ألف مفخمة (بعد استعلاء)"});
            options.add(new String[]{"alif_taf_raa", "ألف مفخمة (بعد راء مفخمة)"});
            options.add(new String[]{"alif_tar_istifal", "ألف مرققة (بعد استفال)"});
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_RAA_WAQF_ALL, "حالات الوقف على الراء (الكل)"});
            options.add(new String[]{"raa_wajhan_waqf", "ذات الوجهين وقفاً (مصر/القطر/يسر/ونذر)"});
            options.add(new String[]{"raa_taf_3", "تفخيم الراء وقفاً (ح3 بعد مد/ساكن)"});
            options.add(new String[]{"raa_tar_3", "ترقيق الراء وقفاً (ح3 بعد ساكن/ياء مد)"});
            options.add(new String[]{"raa_tar_4", "ترقيق الراء وقفاً (ح4 بعد ياء لين)"});
            options.add(new String[]{"raa_taf_2_waqf", "تفخيم الراء وقفاً (ح2 بعد فتح/ضم)"});
            options.add(new String[]{"raa_tar_2_waqf", "ترقيق الراء وقفاً (ح2 بعد كسر)"});
        } else if (isRaaContext) {
            tvSubTypeLabel.setText("حالة الراء التفصيلية (وصلاً ووقفاً):");
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع حالات الراء"});
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_RAA_WAQF_ALL, "حالات الوقف على الراء (الكل)"});
            if (!"raa_tarqeeq".equals(selectedRuleCode) && !"raa_wajhan".equals(selectedRuleCode)) {
                options.add(new String[]{"raa_taf_1", "تفخيم ح1 (مفتوحة/مضمومة)"});
                options.add(new String[]{"raa_taf_2", "تفخيم ح2 (ساكنة بعد فتح/ضم)"});
                options.add(new String[]{"raa_taf_2_waqf", "تفخيم ح2 وقفاً فقط (بعد فتح/ضم)"});
                options.add(new String[]{"raa_taf_3", "تفخيم ح3 (وقفاً بعد ساكن/مد)"});
                options.add(new String[]{"raa_taf_4", "تفخيم ح4 (استعلاء مفتوح)"});
                options.add(new String[]{"raa_taf_5", "تفخيم ح5 (همزة وصل)"});
            }
            if (!"raa_tafkheem".equals(selectedRuleCode) && !"raa_wajhan".equals(selectedRuleCode)) {
                options.add(new String[]{"raa_tar_1", "ترقيق ح1 (مكسورة)"});
                options.add(new String[]{"raa_tar_2", "ترقيق ح2 (ساكنة بعد كسر)"});
                options.add(new String[]{"raa_tar_2_waqf", "ترقيق ح2 وقفاً فقط (بعد كسر)"});
                options.add(new String[]{"raa_tar_3", "ترقيق ح3 (وقفاً بعد ساكن/ياء مد)"});
                options.add(new String[]{"raa_tar_4", "ترقيق ح4 (بعد ياء لين)"});
                options.add(new String[]{"raa_tar_imalah", "إمالة حفص (مَجْر۪ىٰهَا)"});
            }
            if (!"raa_tafkheem".equals(selectedRuleCode) && !"raa_tarqeeq".equals(selectedRuleCode)) {
                options.add(new String[]{"raa_wajhan_wasl", "ذات الوجهين وصلاً (فِرْقٍ)"});
                options.add(new String[]{"raa_wajhan_waqf", "ذات الوجهين وقفاً (مصر/القطر/يسر/ونذر)"});
            }
        } else if (isAlifContext) {
            tvSubTypeLabel.setText("حالة الألف المدية (تفخيماً وترقيقاً):");
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع حالات الألف المدية"});
            if (!"alif_tarqeeq".equals(selectedRuleCode)) {
                options.add(new String[]{"alif_taf_istila", "تفخيم (بعد حرف استعلاء)"});
                options.add(new String[]{"alif_taf_raa", "تفخيم (بعد راء مفخمة)"});
                options.add(new String[]{"alif_taf_iwad", "تفخيم وقفاً (مد عوض بعد مفخم)"});
            }
            if (!"alif_tafkheem".equals(selectedRuleCode)) {
                options.add(new String[]{"alif_tar_istifal", "ترقيق (بعد حرف استفال)"});
                options.add(new String[]{"alif_tar_iwad", "ترقيق وقفاً (مد عوض بعد مرقق)"});
            }
        } else if (isJalalahContext) {
            tvSubTypeLabel.setText("حالة لام لفظ الجلالة:");
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع الحالات"});
            options.add(new String[]{"jalalah_fatha", "تفخيم (بعد فتح)"});
            options.add(new String[]{"jalalah_damma", "تفخيم (بعد ضم)"});
            options.add(new String[]{"jalalah_start", "تفخيم (ابتداءً)"});
            options.add(new String[]{"jalalah_kasra", "ترقيق (بعد كسر)"});
            options.add(new String[]{"jalalah_tanween", "ترقيق (بعد تنوين)"});
            options.add(new String[]{"jalalah_lillah", "ترقيق (لام الجر لِلَّهِ)"});
        } else if (isMeemContext) {
            tvSubTypeLabel.setText("حالة الإظهار الشفوي:");
            options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع حالات الميم"});
            options.add(new String[]{"shafawi_strong", "أشد إظهاراً (عند الواو والفاء)"});
            options.add(new String[]{"shafawi_normal", "الإظهار المشهور (باقي الحروف)"});
        } else if (isMaddContext) {
            tvSubTypeLabel.setText("التفصيل الدقيق لأحكام المدود:");
            if ("madd_lazim".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع أقسام اللازم"});
                options.add(new String[]{"madd_lazim_kalimi_muthaqqal", "كلمي مثقل (6 حركات)"});
                options.add(new String[]{"madd_lazim_kalimi_mukhaffaf", "كلمي مخفف (موضعا يونس)"});
                options.add(new String[]{"madd_lazim_farq", "مد الفرق (ءَآلذَّكَرَيْنِ / ءَآللَّهُ)"});
                options.add(new String[]{"madd_lazim_harfi_muthaqqal", "حرفي مثقل (6 حركات)"});
                options.add(new String[]{"madd_lazim_harfi_mukhaffaf", "حرفي مخفف (6 حركات)"});
                options.add(new String[]{"madd_lazim_ayn", "حرف العين (4 أو 6 حركات)"});
            } else if ("madd_muttasil".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع مواضع المتصل"});
                options.add(new String[]{"madd_muttasil_mid", "متوسط الهمز (4–5 حركات)"});
                options.add(new String[]{"madd_muttasil_end", "متطرف الهمز (4–5 / 6 وقفاً)"});
            } else if ("madd_munfasil".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع مواضع المنفصل"});
                options.add(new String[]{"madd_munfasil_haqiqi", "منفصل حقيقي (كلمتين)"});
                options.add(new String[]{"madd_munfasil_hukmi", "منفصل حكمي (يَٰٓأَيُّهَا / هَٰٓؤُلَآءِ)"});
            } else if ("madd_silah_sughra".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع مواضع الصلة الصغرى"});
                options.add(new String[]{"silah_sughra", "صلة صغرى (حركتان)"});
                options.add(new String[]{"silah_sughra_exception", "مستثنى حفص (فِيهِۦ مُهَانًا)"});
            } else if ("madd_tabii".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع أقسام الطبيعي"});
                options.add(new String[]{"tabii_kalimi", "طبيعي كلمي (حركتان)"});
                options.add(new String[]{"tabii_harfi", "طبيعي حرفي — حَيٌّ طَهُرَ"});
                options.add(new String[]{"tabii_tamkeen", "مد التمكين (حركتان)"});
                options.add(new String[]{"tabii_alifat_saba", "الألفات السبع (تُمد وقفاً)"});
            } else if ("ALL".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع المدود والتفصيلات"});
                options.add(new String[]{"madd_lazim_kalimi_muthaqqal", "لازم كلمي مثقل"});
                options.add(new String[]{"madd_lazim_kalimi_mukhaffaf", "لازم كلمي مخفف"});
                options.add(new String[]{"madd_lazim_harfi_muthaqqal", "لازم حرفي مثقل"});
                options.add(new String[]{"madd_lazim_harfi_mukhaffaf", "لازم حرفي مخفف"});
                options.add(new String[]{"madd_lazim_ayn", "حرف العين (4 أو 6)"});
                options.add(new String[]{"madd_munfasil_haqiqi", "منفصل حقيقي (كلمتين)"});
                options.add(new String[]{"madd_munfasil_hukmi", "منفصل حكمي (متصل رسماً)"});
                options.add(new String[]{"tabii_tamkeen", "مد التمكين"});
                options.add(new String[]{"tabii_harfi", "طبيعي حرفي (حي طهر)"});
                options.add(new String[]{"tabii_alifat_saba", "الألفات السبع"});
            }
        } else if (isQalqalahContext) {
            tvSubTypeLabel.setText("مرتبة وموضع القلقلة:");
            if ("qalqalah_sughra".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع مواضع الصغرى"});
                options.add(new String[]{"qalqalah_sughra_mid", "صغرى وسط الكلمة"});
                options.add(new String[]{"qalqalah_sughra_end_wasl", "صغرى آخر الكلمة وصلاً"});
            } else if ("qalqalah_kubra".equals(selectedRuleCode)) {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع مواضع الكبرى"});
                options.add(new String[]{"qalqalah_kubra_mukhaffaf", "كبرى مخففة (رأس آية)"});
                options.add(new String[]{"qalqalah_kubra_waqf", "كبرى عند علامة وقف"});
                options.add(new String[]{"qalqalah_kubra_akbar", "كبرى مشددة (أكبر)"});
            } else {
                options.add(new String[]{MushafDatabaseHelper.SUBTYPE_ALL, "جميع مراتب القلقلة"});
                options.add(new String[]{"qalqalah_sughra_mid", "صغرى وسط الكلمة"});
                options.add(new String[]{"qalqalah_sughra_end_wasl", "صغرى آخر الكلمة وصلاً"});
                options.add(new String[]{"qalqalah_kubra_mukhaffaf", "كبرى مخففة (رأس آية)"});
                options.add(new String[]{"qalqalah_kubra_waqf", "كبرى عند علامة وقف"});
                options.add(new String[]{"qalqalah_kubra_akbar", "كبرى مشددة (أكبر)"});
            }
        }

        if (options.isEmpty()) {
            layoutSubTypeSection.setVisibility(View.GONE);
            return;
        }

        layoutSubTypeSection.setVisibility(View.VISIBLE);
        Typeface uiFont = CurriculumRepository.getUiArabicTypeface(this);
        for (String[] opt : options) {
            Chip chip = new Chip(this);
            chip.setText(opt[1]);
            chip.setTag(opt[0]);
            chip.setCheckable(true);
            chip.setChecked(opt[0].equals(selectedSubType));
            if (uiFont != null) chip.setTypeface(uiFont);
            chip.setOnClickListener(v -> {
                selectedSubType = opt[0];
                selectedSubTypeLabel = opt[1];
                runAdvancedExtraction();
            });
            chipGroupSubTypes.addView(chip);
        }
    }

    private void runAdvancedExtraction() {
        int rawFrom = selectedSurahId > 0 ? parseIntOrZero(etAyahFrom) : 0;
        int rawTo = selectedSurahId > 0 ? parseIntOrZero(etAyahTo) : 0;
        if (rawFrom > 0 && rawTo > 0 && rawFrom > rawTo) {
            int tmp = rawFrom;
            rawFrom = rawTo;
            rawTo = tmp;
            etAyahFrom.setText(String.valueOf(rawFrom));
            etAyahTo.setText(String.valueOf(rawTo));
        }
        final int ayahFrom = rawFrom;
        final int ayahTo = rawTo;
        final boolean includeAyah = switchIncludeAyah.isChecked();

        updateFilterButtonLabels();
        tvStatsBar.setText("جاري بناء الجدول...");

        executor.execute(() -> {
            MushafDatabaseHelper.AdvancedStats stats = dbHelper.getAdvancedStats(
                    selectedSurahId, ayahFrom, ayahTo, selectedCategoryCode, selectedRuleCode, selectedSubType);
            // Display up to 600 rows inside WebView for instant rendering; exports fetch ALL rows with limit = 0!
            List<MushafDatabaseHelper.TajweedMatch> previewRows = dbHelper.queryAdvancedMatches(
                    selectedSurahId, ayahFrom, ayahTo, selectedCategoryCode, selectedRuleCode, selectedSubType, 600);

            String title = "جدول استخراج التجويد — " + selectedSurahName + buildAyahRangeLabel(ayahFrom, ayahTo);
            String summary = buildSummaryLine(stats, previewRows.size());
            String html = TableExportHelper.buildPrintableHtml(
                    title, summary, previewRows, includeAyah,
                    CurriculumRepository.hasCustomQuranFont(this),
                    CurriculumRepository.hasCustomUiFont(this),
                    CurriculumRepository.isNightModeActive(this));

            runOnUiThread(() -> {
                currentTotalCount = stats.totalMatches;
                currentExportTitle = title;
                currentExportSummary = summary;
                tvStatsBar.setText(summary);
                webViewTable.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "UTF-8", null);
            });
        });
    }

    private String buildSummaryLine(MushafDatabaseHelper.AdvancedStats stats, int shownCount) {
        StringBuilder sb = new StringBuilder();
        sb.append("الإجمالي: ").append(stats.totalMatches).append(" موضعاً");
        if (stats.totalMatches > shownCount) {
            sb.append(" (يُعرض ").append(shownCount).append(" ويُصدّر الكل)");
        }
        if (stats.noonCount > 0 || stats.tanweenCount > 0) {
            sb.append("  |  نون ساكنة: ").append(stats.noonCount)
              .append(" • تنوين: ").append(stats.tanweenCount);
        }
        if (!stats.ruleCounts.isEmpty()) {
            sb.append("  |  ");
            int added = 0;
            for (Map.Entry<String, Integer> e : stats.ruleCounts.entrySet()) {
                if (added >= 3) break;
                if (added > 0) sb.append(" • ");
                sb.append(e.getKey()).append(": ").append(e.getValue());
                added++;
            }
        }
        return sb.toString();
    }

    private String buildAyahRangeLabel(int from, int to) {
        if (selectedSurahId <= 0) return "";
        if (from > 0 && to > 0) return " (الآيات " + from + "–" + to + ")";
        if (from > 0) return " (من آية " + from + ")";
        if (to > 0) return " (حتى آية " + to + ")";
        return "";
    }

    private String buildExportFileName(String ext) {
        String surahPart = selectedSurahId > 0 ? ("Surah_" + selectedSurahId) : "Full_Mushaf";
        int f = parseIntOrZero(etAyahFrom);
        int t = parseIntOrZero(etAyahTo);
        String rangePart = (f > 0 || t > 0) ? ("_Ayah_" + f + "_" + t) : "";
        return "Mishkat_Tajweed_" + surahPart + rangePart + "." + ext;
    }

    private void showExportChoiceSheet(boolean isXlsx) {
        if (currentTotalCount == 0) {
            Toast.makeText(this, "لا توجد نتائج لتصديرها حالياً.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentTotalCount > 3000) {
            new AlertDialog.Builder(this)
                    .setTitle("تنبيه حجم الجدول")
                    .setMessage("عدد المواضع كبير جداً (" + currentTotalCount + " موضعاً)، وقد يستغرق إنشاء الملف بضع ثوانٍ. يُفضّل تحديد سورة أو نطاق آيات إذا أردت ملفاً أخف. هل تريد المتابعة؟")
                    .setPositiveButton("متابعة التصدير", (d, w) -> openExportBottomSheetInternal(isXlsx))
                    .setNegativeButton("إلغاء", null)
                    .show();
            return;
        }
        openExportBottomSheetInternal(isXlsx);
    }

    private void openExportBottomSheetInternal(boolean isXlsx) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_export_options, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(this, v);

        TextView tvTitle = v.findViewById(R.id.tvExportSheetTitle);
        TextView tvDesc = v.findViewById(R.id.tvExportSheetDesc);
        tvTitle.setText(isXlsx ? "تصدير ملف إكسل (Excel .xlsx)" : "تصدير جدول CSV (.csv)");
        tvDesc.setText("سيتم تصدير جميع المواضع (" + currentTotalCount + " موضعاً) بتنسيق عربي كامل من اليمين إلى اليسار.");

        v.findViewById(R.id.btnExportActionShare).setOnClickListener(x -> {
            dialog.dismiss();
            exportAndShareFile(isXlsx);
        });
        v.findViewById(R.id.btnExportActionSave).setOnClickListener(x -> {
            dialog.dismiss();
            if (isXlsx) {
                saveXlsxLauncher.launch(buildExportFileName("xlsx"));
            } else {
                saveCsvLauncher.launch(buildExportFileName("csv"));
            }
        });

        dialog.setContentView(v);
        dialog.show();
    }

    private void showMoreExportOptions() {
        if (currentTotalCount == 0) {
            Toast.makeText(this, "لا توجد نتائج حالياً.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] items = {
                "طباعة أو حفظ كملف PDF منسّق بالخط العثماني",
                "نسخ الجدول كنص منسّق (لصق في واتساب أو Word)"
        };
        new AlertDialog.Builder(this)
                .setTitle("خيارات تصدير إضافية")
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        printTableToPdf();
                    } else {
                        copyTableAsText();
                    }
                })
                .show();
    }

    private void exportAndShareFile(boolean isXlsx) {
        final int ayahFrom = selectedSurahId > 0 ? parseIntOrZero(etAyahFrom) : 0;
        final int ayahTo = selectedSurahId > 0 ? parseIntOrZero(etAyahTo) : 0;
        final boolean includeAyah = switchIncludeAyah.isChecked();
        Toast.makeText(this, "جاري تجهيز الملف...", Toast.LENGTH_SHORT).show();

        executor.execute(() -> {
            try {
                List<MushafDatabaseHelper.TajweedMatch> allRows = dbHelper.queryAdvancedMatches(
                        selectedSurahId, ayahFrom, ayahTo, selectedCategoryCode, selectedRuleCode, selectedSubType, 0);

                File dir = new File(getCacheDir(), "exports");
                if (!dir.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                String fileName = buildExportFileName(isXlsx ? "xlsx" : "csv");
                File outFile = new File(dir, fileName);
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    if (isXlsx) {
                        TableExportHelper.writeXlsx(fos, currentExportTitle, currentExportSummary, allRows, includeAyah);
                    } else {
                        TableExportHelper.writeCsv(fos, currentExportTitle, currentExportSummary, allRows, includeAyah);
                    }
                }

                Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", outFile);
                String mime = isXlsx
                        ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                        : "text/csv";

                runOnUiThread(() -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType(mime);
                    share.putExtra(Intent.EXTRA_STREAM, uri);
                    share.putExtra(Intent.EXTRA_SUBJECT, currentExportTitle);
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(share, "مشاركة جدول التجويد"));
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(this, "تعذر إنشاء الملف: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void exportToUserUri(Uri uri, boolean isXlsx) {
        final int ayahFrom = selectedSurahId > 0 ? parseIntOrZero(etAyahFrom) : 0;
        final int ayahTo = selectedSurahId > 0 ? parseIntOrZero(etAyahTo) : 0;
        final boolean includeAyah = switchIncludeAyah.isChecked();

        executor.execute(() -> {
            try {
                List<MushafDatabaseHelper.TajweedMatch> allRows = dbHelper.queryAdvancedMatches(
                        selectedSurahId, ayahFrom, ayahTo, selectedCategoryCode, selectedRuleCode, selectedSubType, 0);
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os == null) throw new IllegalStateException("OutputStream is null");
                    if (isXlsx) {
                        TableExportHelper.writeXlsx(os, currentExportTitle, currentExportSummary, allRows, includeAyah);
                    } else {
                        TableExportHelper.writeCsv(os, currentExportTitle, currentExportSummary, allRows, includeAyah);
                    }
                }
                runOnUiThread(() -> Toast.makeText(this, "تم حفظ الملف بنجاح (" + allRows.size() + " موضعاً).", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(this, "تعذر حفظ الملف: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void printTableToPdf() {
        PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
        if (pm == null) {
            Toast.makeText(this, "خدمة الطباعة غير متوفرة على هذا الجهاز.", Toast.LENGTH_SHORT).show();
            return;
        }
        PrintDocumentAdapter adapter = webViewTable.createPrintDocumentAdapter(currentExportTitle);
        pm.print(currentExportTitle, adapter, new PrintAttributes.Builder().build());
    }

    private void copyTableAsText() {
        final int ayahFrom = selectedSurahId > 0 ? parseIntOrZero(etAyahFrom) : 0;
        final int ayahTo = selectedSurahId > 0 ? parseIntOrZero(etAyahTo) : 0;
        final boolean includeAyah = switchIncludeAyah.isChecked();

        executor.execute(() -> {
            List<MushafDatabaseHelper.TajweedMatch> allRows = dbHelper.queryAdvancedMatches(
                    selectedSurahId, ayahFrom, ayahTo, selectedCategoryCode, selectedRuleCode, selectedSubType, 0);
            String txt = TableExportHelper.buildShareableText(currentExportTitle, currentExportSummary, allRows, includeAyah);
            runOnUiThread(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("tajweed_table", txt));
                    Toast.makeText(this, "تم نسخ الجدول بنجاح! يمكنك لصقه الآن.", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void launchScopedQuiz() {
        Intent intent = new Intent(this, InfiniteQuizActivity.class);
        intent.putExtra(InfiniteQuizActivity.EXTRA_QUIZ_SURAH_ID, selectedSurahId);
        intent.putExtra(InfiniteQuizActivity.EXTRA_QUIZ_AYAH_FROM, selectedSurahId > 0 ? parseIntOrZero(etAyahFrom) : 0);
        intent.putExtra(InfiniteQuizActivity.EXTRA_QUIZ_AYAH_TO, selectedSurahId > 0 ? parseIntOrZero(etAyahTo) : 0);
        String topic = selectedCategoryCode;
        if (MushafDatabaseHelper.QUIZ_TOPIC_RAA.equals(topic)
                || MushafDatabaseHelper.QUIZ_TOPIC_JALALAH.equals(topic)
                || MushafDatabaseHelper.QUIZ_TOPIC_ALIF.equals(topic)) {
            topic = MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM;
        }
        intent.putExtra(InfiniteQuizActivity.EXTRA_QUIZ_TOPIC, topic);
        intent.putExtra(InfiniteQuizActivity.EXTRA_QUIZ_SUBTYPE, selectedSubType);
        startActivity(intent);
    }

    private void showMatchDetailSheet(MushafDatabaseHelper.TajweedMatch m) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_rule_detail, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(this, v);

        TextView tvRule = v.findViewById(R.id.tvSheetRuleName);
        TextView tvSegment = v.findViewById(R.id.tvSheetSegment);
        TextView tvReason = v.findViewById(R.id.tvSheetReason);
        TextView tvSource = v.findViewById(R.id.tvSheetSource);

        int color;
        try { color = Color.parseColor(m.colorHex); } catch (Exception e) { color = Color.parseColor("#0F5C4A"); }

        GradientDrawable badge = new GradientDrawable();
        badge.setCornerRadius(20f);
        badge.setColor(color);
        tvRule.setBackground(badge);
        String titleBadge = MushafDatabaseHelper.formatRuleBadge(m.ruleName, m.subLabel);
        tvRule.setText(titleBadge);

        tvSegment.setText(m.matchedText);
        tvSegment.setTextColor(color);
        Typeface qFont = CurriculumRepository.getQuranTypeface(this);
        if (qFont != null) tvSegment.setTypeface(qFont);

        StringBuilder reasonSb = new StringBuilder(m.explanation);
        if (m.ayahText != null && !m.ayahText.isEmpty()) {
            reasonSb.append("\n\nالآية الكاملة:\n﴿ ").append(m.ayahText).append(" ﴾");
        }
        tvReason.setText(reasonSb.toString());
        tvSource.setText(m.surahName + " — الآية " + m.ayahNumber + " (الصفحة " + m.page + ")  •  اضغط هنا للفتح في المصحف ⟵");
        tvSource.setTextColor(color);
        tvSource.setOnClickListener(x -> {
            dialog.dismiss();
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, m.page);
            intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_SURAH_ID, m.surahId);
            intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_AYAH_NUM, m.ayahNumber);
            startActivity(intent);
            finish();
        });

        dialog.setContentView(v);
        dialog.show();
    }

    public class AdvTableJsBridge {
        @JavascriptInterface
        public void onRowClick(int matchId) {
            executor.execute(() -> {
                MushafDatabaseHelper.TajweedMatch match = dbHelper.getMatchById(matchId);
                if (match == null) return;
                runOnUiThread(() -> showMatchDetailSheet(match));
            });
        }
    }

    private String findSurahName(int id) {
        if (id <= 0) return "المصحف كاملاً";
        for (MushafDatabaseHelper.SurahInfo s : surahs) {
            if (s.id == id) return s.nameAr;
        }
        return "سورة رقم " + id;
    }

    private int parseIntOrZero(EditText et) {
        if (et == null) return 0;
        String s = et.getText().toString().trim();
        if (s.isEmpty()) return 0;
        try {
            return Math.max(0, Integer.parseInt(s));
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (webViewTable != null) {
            webViewTable.removeJavascriptInterface("AdvBridge");
            webViewTable.stopLoading();
            webViewTable.loadUrl("about:blank");
            webViewTable.destroy();
            webViewTable = null;
        }
        executor.shutdownNow();
    }
}
