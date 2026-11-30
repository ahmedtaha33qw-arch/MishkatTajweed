package com.mishkat.tajweed;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class InfiniteQuizActivity extends AppCompatActivity {

    public static final String EXTRA_QUIZ_SURAH_ID = "quiz_surah_id";
    public static final String EXTRA_QUIZ_AYAH_FROM = "quiz_ayah_from";
    public static final String EXTRA_QUIZ_AYAH_TO = "quiz_ayah_to";
    public static final String EXTRA_QUIZ_TOPIC = "quiz_topic";
    public static final String EXTRA_QUIZ_SUBTYPE = "quiz_subtype";

    private MaterialButton btnTopicFilter, btnSurahFilter, btnNext, btnOpenInMushaf;
    private TextView tvScore, tvStreak, tvSource, tvExplanation;
    private WebView webViewAyah;
    private LinearLayout optionsContainer;
    private MaterialCardView cardExplanation;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private MushafDatabaseHelper dbHelper;
    private List<MushafDatabaseHelper.SurahInfo> surahs = new ArrayList<>();
    private Map<String, MushafDatabaseHelper.RuleInfo> rulesMap;
    private final Set<Integer> recentMatchIds = new HashSet<>();

    private String selectedTopic = MushafDatabaseHelper.QUIZ_TOPIC_ALL;
    private String selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
    private String selectedTopicLabel = "جميع الأحكام";
    private int selectedSurahId = 0; // 0 = entire Mushaf
    private int selectedAyahFrom = 0;
    private int selectedAyahTo = 0;
    private String selectedSurahLabel = "المصحف كاملاً";

    private MushafDatabaseHelper.QuizQuestionBundle currentBundle;
    private boolean answeredCurrent = false;
    private int totalAnswered = 0;
    private int totalCorrect = 0;
    private int currentStreak = 0;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_infinite_quiz);

        MaterialToolbar toolbar = findViewById(R.id.toolbarInfiniteQuiz);
        toolbar.setNavigationOnClickListener(v -> finish());

        btnTopicFilter = findViewById(R.id.btnQuizTopicFilter);
        btnSurahFilter = findViewById(R.id.btnQuizSurahFilter);
        btnNext = findViewById(R.id.btnInfNext);
        btnOpenInMushaf = findViewById(R.id.btnInfOpenInMushaf);
        tvScore = findViewById(R.id.tvInfQuizScore);
        tvStreak = findViewById(R.id.tvInfQuizStreak);
        tvSource = findViewById(R.id.tvInfSource);
        tvExplanation = findViewById(R.id.tvInfExplanation);
        webViewAyah = findViewById(R.id.webViewInfAyah);
        optionsContainer = findViewById(R.id.infOptionsContainer);
        cardExplanation = findViewById(R.id.cardInfExplanation);

        WebSettings ws = webViewAyah.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDefaultTextEncodingName("utf-8");
        webViewAyah.setBackgroundColor(Color.TRANSPARENT);

        dbHelper = MushafDatabaseHelper.getInstance(this);

        btnTopicFilter.setOnClickListener(v -> showTopicPicker());
        btnSurahFilter.setOnClickListener(v -> showSurahPicker());
        btnNext.setOnClickListener(v -> loadNextQuestion());
        btnOpenInMushaf.setOnClickListener(v -> {
            if (currentBundle == null || currentBundle.match == null) return;
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            intent.putExtra(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, currentBundle.match.page);
            intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_SURAH_ID, currentBundle.match.surahId);
            intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_AYAH_NUM, currentBundle.match.ayahNumber);
            startActivity(intent);
            finish();
        });

        selectedSurahId = getIntent().getIntExtra(EXTRA_QUIZ_SURAH_ID, 0);
        selectedAyahFrom = getIntent().getIntExtra(EXTRA_QUIZ_AYAH_FROM, 0);
        selectedAyahTo = getIntent().getIntExtra(EXTRA_QUIZ_AYAH_TO, 0);
        String initTopic = getIntent().getStringExtra(EXTRA_QUIZ_TOPIC);
        String initSub = getIntent().getStringExtra(EXTRA_QUIZ_SUBTYPE);
        if (initSub != null && !initSub.isEmpty()) selectedSubType = initSub;
        if (initTopic != null && !initTopic.isEmpty()) {
            selectedTopic = initTopic;
            if (MushafDatabaseHelper.QUIZ_TOPIC_NOON.equals(initTopic)) selectedTopicLabel = "النون الساكنة والتنوين";
            else if (MushafDatabaseHelper.QUIZ_TOPIC_MEEM.equals(initTopic)) selectedTopicLabel = "الميم الساكنة";
            else if (MushafDatabaseHelper.QUIZ_TOPIC_MADD.equals(initTopic)) selectedTopicLabel = "المدود";
            else if (MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM.equals(initTopic)) selectedTopicLabel = "التفخيم والترقيق";
            else if (MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH.equals(initTopic)) selectedTopicLabel = "القلقلة (صغرى وكبرى)";
            else if (MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH_GHUNNAH.equals(initTopic)) selectedTopicLabel = "القلقلة والغنة";
            btnTopicFilter.setText("الباب: " + selectedTopicLabel);
        }

        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
        updateStatsHeader();

        tvSource.setText("جاري تهيئة بنك الاختبارات...");
        executor.execute(() -> {
            boolean ready = dbHelper.ensureReady();
            if (ready) {
                surahs = dbHelper.getAllSurahs();
                rulesMap = dbHelper.getRulesMap();
            }
            runOnUiThread(() -> {
                if (!ready) {
                    tvSource.setText("قاعدة بيانات المصحف غير مدمجة بعد.");
                    return;
                }
                if (selectedSurahId > 0) {
                    for (MushafDatabaseHelper.SurahInfo s : surahs) {
                        if (s.id == selectedSurahId) {
                            selectedSurahLabel = s.nameAr;
                            if (selectedAyahFrom > 0 || selectedAyahTo > 0) {
                                selectedSurahLabel += " (" + selectedAyahFrom + "–" + selectedAyahTo + ")";
                            }
                            btnSurahFilter.setText("النطاق: " + selectedSurahLabel);
                            break;
                        }
                    }
                }
                loadNextQuestion();
            });
        });
    }

    private void showTopicPicker() {
        PickerBottomSheetHelper.showTopicPicker(this, selectedTopic, entry -> {
            selectedTopic = entry.id;
            selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
            selectedTopicLabel = entry.title;
            btnTopicFilter.setText("الباب: " + selectedTopicLabel);
            recentMatchIds.clear();
            loadNextQuestion();
        });
    }

    private void showSurahPicker() {
        if (surahs.isEmpty()) return;
        PickerBottomSheetHelper.showSurahPicker(this, surahs, true, selectedSurahId, entry -> {
            selectedSurahId = entry.intValue;
            selectedAyahFrom = 0;
            selectedAyahTo = 0;
            selectedSurahLabel = (selectedSurahId == 0) ? "المصحف كاملاً" : entry.title;
            btnSurahFilter.setText("النطاق: " + selectedSurahLabel);
            recentMatchIds.clear();
            loadNextQuestion();
        });
    }

    private void loadNextQuestion() {
        answeredCurrent = false;
        btnNext.setEnabled(false);
        cardExplanation.setVisibility(View.GONE);
        optionsContainer.removeAllViews();
        tvSource.setText("جاري توليد سؤال جديد...");

        executor.execute(() -> {
            MushafDatabaseHelper.QuizQuestionBundle bundle =
                    dbHelper.getRandomQuizQuestion(selectedTopic, selectedSurahId, selectedAyahFrom, selectedAyahTo, selectedSubType, recentMatchIds);
            runOnUiThread(() -> {
                if (bundle == null || bundle.match == null) {
                    tvSource.setText("لا توجد مواضع مطابقة لهذا الباب في السورة المختارة؛ اختر نطاقاً أوسع.");
                    webViewAyah.loadDataWithBaseURL("file:///android_asset/", "<html><body></body></html>", "text/html", "UTF-8", null);
                    return;
                }
                currentBundle = bundle;
                if (recentMatchIds.size() > 60) recentMatchIds.clear();
                recentMatchIds.add(bundle.match.id);
                renderQuestion(bundle);
            });
        });
    }

    private void renderQuestion(MushafDatabaseHelper.QuizQuestionBundle bundle) {
        MushafDatabaseHelper.TajweedMatch m = bundle.match;
        tvSource.setText(m.surahName + " • الآية " + m.ayahNumber + " (ص " + m.page + ")  |  الموضع: " + m.matchedText);

        // Render Ayah HTML with ONLY #m_{id} highlighted in neutral amber (do NOT color other rules to avoid spoiling!)
        boolean dark = CurriculumRepository.isNightModeActive(this);
        String bg = dark ? "#17221E" : "#FFFFFF";
        String fg = dark ? "#E6F1ED" : "#162621";
        String hlBg = dark ? "rgba(250,204,21,0.40)" : "rgba(250,204,21,0.62)";
        String hlFg = dark ? "#FEF08A" : "#7C2D12";

        String fontCss = CurriculumRepository.hasCustomQuranFont(this)
                ? "@font-face { font-family: 'Uthmanic'; src: url('file:///android_asset/fonts/uthmanic.ttf'); }"
                : "";

        String html = "<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1.0'><style>"
                + fontCss
                + "body{background:" + bg + ";color:" + fg + ";margin:0;padding:12px 14px;}"
                + ".q{font-family:'Uthmanic',serif;font-size:24px;line-height:2.2;text-align:center;}"
                + "#m_" + m.id + "{background-color:" + hlBg + ";color:" + hlFg + ";text-decoration:underline;text-underline-offset:4px;}"
                + "</style><script>"
                + "window.onload=function(){var el=document.getElementById('m_" + m.id + "');if(el){el.scrollIntoView({behavior:'smooth',block:'center'});}};"
                + "</script></head><body><div class='q'>" + bundle.ayahHtml + "</div></body></html>";

        webViewAyah.loadDataWithBaseURL("file:///android_asset/", html, "text/html", "UTF-8", null);

        // Build 4 smart choices: 1 correct + 3 distractors (prefer same topic/category!)
        List<MushafDatabaseHelper.RuleInfo> choices = buildSmartChoices(m.ruleCode);
        Typeface uiFont = CurriculumRepository.getUiArabicTypeface(this);
        List<MaterialCardView> cards = new ArrayList<>();
        int correctPos = 0;

        for (int i = 0; i < choices.size(); i++) {
            MushafDatabaseHelper.RuleInfo choice = choices.get(i);
            if (choice.code.equals(m.ruleCode)) correctPos = i;

            MaterialCardView card = new MaterialCardView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);
            card.setRadius(dp(12));
            card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_surface));
            card.setStrokeWidth(dp(1));
            card.setStrokeColor(ContextCompat.getColor(this, R.color.divider));

            TextView tv = new TextView(this);
            tv.setText(choice.nameAr);
            tv.setTextSize(15);
            tv.setPadding(dp(16), dp(14), dp(16), dp(14));
            tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            if (uiFont != null) tv.setTypeface(uiFont, Typeface.BOLD);
            else tv.setTypeface(null, Typeface.BOLD);
            card.addView(tv);

            cards.add(card);
            optionsContainer.addView(card);
        }

        final int finalCorrectPos = correctPos;
        for (int i = 0; i < cards.size(); i++) {
            final int chosenIdx = i;
            MaterialCardView card = cards.get(i);
            card.setOnClickListener(v -> {
                if (answeredCurrent) return;
                answeredCurrent = true;
                btnNext.setEnabled(true);
                totalAnswered++;

                if (chosenIdx == finalCorrectPos) {
                    totalCorrect++;
                    currentStreak++;
                    CurriculumRepository.updateInfiniteQuizBestStreak(this, currentStreak);
                    styleCard(card, R.color.success_bg, R.color.success);
                } else {
                    currentStreak = 0;
                    styleCard(card, R.color.error_bg, R.color.error);
                    if (finalCorrectPos >= 0 && finalCorrectPos < cards.size()) {
                        styleCard(cards.get(finalCorrectPos), R.color.success_bg, R.color.success);
                    }
                }
                updateStatsHeader();

                tvExplanation.setText("الحكم الصحيح: " + m.ruleName + "\n" + m.explanation);
                cardExplanation.setVisibility(View.VISIBLE);
            });
        }
    }

    private List<MushafDatabaseHelper.RuleInfo> buildSmartChoices(String correctCode) {
        List<MushafDatabaseHelper.RuleInfo> result = new ArrayList<>();
        if (rulesMap == null || !rulesMap.containsKey(correctCode)) return result;

        MushafDatabaseHelper.RuleInfo correct = rulesMap.get(correctCode);
        result.add(correct);

        // Pool 1: rules from the same topic / category (harder, educational distractors)
        List<MushafDatabaseHelper.RuleInfo> sameCat = new ArrayList<>();
        List<MushafDatabaseHelper.RuleInfo> others = new ArrayList<>();
        List<String> validAll = MushafDatabaseHelper.getRuleCodesForQuizTopic(MushafDatabaseHelper.QUIZ_TOPIC_ALL);

        for (String code : validAll) {
            if (code.equals(correctCode)) continue;
            MushafDatabaseHelper.RuleInfo r = rulesMap.get(code);
            if (r == null) continue;
            if (correct.category != null && correct.category.equals(r.category)) {
                sameCat.add(r);
            } else {
                others.add(r);
            }
        }

        Collections.shuffle(sameCat);
        Collections.shuffle(others);

        for (MushafDatabaseHelper.RuleInfo r : sameCat) {
            if (result.size() >= 4) break;
            result.add(r);
        }
        for (MushafDatabaseHelper.RuleInfo r : others) {
            if (result.size() >= 4) break;
            result.add(r);
        }

        Collections.shuffle(result);
        return result;
    }

    private void updateStatsHeader() {
        int best = CurriculumRepository.getInfiniteQuizBestStreak(this);
        tvScore.setText("النتيجة: " + totalCorrect + " / " + totalAnswered);
        tvStreak.setText("السلسلة: " + currentStreak + " (الأفضل: " + best + ")");
    }

    private void styleCard(MaterialCardView card, int bgRes, int strokeRes) {
        card.setCardBackgroundColor(ContextCompat.getColor(this, bgRes));
        card.setStrokeWidth(dp(2));
        card.setStrokeColor(ContextCompat.getColor(this, strokeRes));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (webViewAyah != null) {
            webViewAyah.stopLoading();
            webViewAyah.loadUrl("about:blank");
            webViewAyah.destroy();
            webViewAyah = null;
        }
        executor.shutdownNow();
    }
}
