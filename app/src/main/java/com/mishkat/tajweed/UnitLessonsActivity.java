package com.mishkat.tajweed;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONObject;

public class UnitLessonsActivity extends AppCompatActivity {

    private int unitIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_unit_lessons);

        unitIndex = getIntent().getIntExtra("unit_index", 0);

        MaterialToolbar toolbar = findViewById(R.id.toolbarLessons);
        toolbar.setNavigationOnClickListener(v -> finish());

        JSONObject root = CurriculumRepository.getRoot(this);
        JSONArray units = root.optJSONArray("units");
        if (units == null || unitIndex >= units.length()) {
            finish();
            return;
        }

        JSONObject unit = units.optJSONObject(unitIndex);
        if (unit == null) {
            finish();
            return;
        }

        toolbar.setTitle(unit.optString("title"));

        LinearLayout container = findViewById(R.id.lessonsContainer);
        container.addView(buildMindMapShortcutCard(unitIndex));
        JSONArray lessons = unit.optJSONArray("lessons");
        if (lessons != null) {
            for (int i = 0; i < lessons.length(); i++) {
                JSONObject lesson = lessons.optJSONObject(i);
                if (lesson != null) {
                    container.addView(buildLessonCard(lesson));
                }
            }
        }

        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
        findViewById(R.id.btnStartQuiz).setOnClickListener(v -> {
            Intent intent = new Intent(this, QuizActivity.class);
            intent.putExtra("unit_index", unitIndex);
            startActivity(intent);
        });
    }

    private View buildMindMapShortcutCard(int uIndex) {
        final int targetTab;
        final String mapSubtitle;
        if (uIndex == 1) {
            targetTab = MindMapsActivity.TAB_NOON;
            mapSubtitle = "تشجير بصري كامل لأحكام النون الساكنة والتنوين (ص 31) + بطاقات اختبار";
        } else if (uIndex == 2) {
            targetTab = MindMapsActivity.TAB_MEEM;
            mapSubtitle = "تشجير بصري لأحكام الميم الساكنة (ص 33) + بطاقات اختبار";
        } else if (uIndex == 3) {
            targetTab = MindMapsActivity.TAB_MADD;
            mapSubtitle = "تشجير بصري للمدود العشرة واللازم والملحقات (ص 46) + بطاقات اختبار";
        } else if (uIndex == 4) {
            targetTab = MindMapsActivity.TAB_TAFKHEEM;
            mapSubtitle = "تشجير بصري للألف المدية ولفظ الجلالة وحالات الراء التسع + بطاقات اختبار";
        } else {
            targetTab = MindMapsActivity.TAB_FLASHCARDS;
            mapSubtitle = "20 بطاقة مراجعة سريعة (سؤال وجواب) لأهم مسائل ومستثنيات المقرر";
        }

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        card.setRadius(dp(14));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.primary_light));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(this, R.color.primary));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.addView(row);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("الخريطة الذهنية والمراجعة السريعة لهذه الوحدة");
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_accent_primary));
        row.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(mapSubtitle);
        tvSub.setTextSize(12.2f);
        tvSub.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        tvSub.setLayoutParams(slp);
        row.addView(tvSub);

        card.setOnClickListener(v -> {
            Intent intent = new Intent(this, MindMapsActivity.class);
            intent.putExtra(MindMapsActivity.EXTRA_INITIAL_TAB, targetTab);
            startActivity(intent);
        });
        return card;
    }

    private View buildLessonCard(JSONObject lesson) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dp(14);
        card.setLayoutParams(cardParams);
        card.setRadius(dp(14));
        card.setCardElevation(dp(2));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_surface));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(this, R.color.divider));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.addView(body);

        int accentColor = ContextCompat.getColor(this, R.color.primary);
        String colorHex = lesson.optString("color_hex", "");
        if (!colorHex.isEmpty()) {
            try {
                accentColor = adaptAccentColorForNight(Color.parseColor(colorHex));
            } catch (Exception ignored) {
            }
        }

        TextView tvTitle = new TextView(this);
        tvTitle.setText(lesson.optString("title"));
        tvTitle.setTextSize(17);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(accentColor);
        body.addView(tvTitle);

        String summary = lesson.optString("summary", "");
        String definition = lesson.optString("definition", "");
        String mainText = !definition.isEmpty() ? definition : summary;
        if (!mainText.isEmpty()) {
            body.addView(makeBodyText(mainText, 8));
        }

        String reason = lesson.optString("reason", "");
        if (!reason.isEmpty()) {
            body.addView(makeLabeledParagraph("سبب التسمية: ", reason));
        }

        JSONArray letters = lesson.optJSONArray("letters");
        if (letters != null && letters.length() > 0) {
            body.addView(makeSectionLabel("الحروف المختصة (" + letters.length() + "):"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < letters.length(); i++) {
                if (i > 0) sb.append("  •  ");
                sb.append(letters.optString(i));
            }
            TextView tvLetters = new TextView(this);
            tvLetters.setText(sb.toString());
            tvLetters.setTextSize(16);
            tvLetters.setTypeface(null, Typeface.BOLD);
            tvLetters.setTextColor(accentColor);
            tvLetters.setPadding(dp(12), dp(10), dp(12), dp(10));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(10));
            bg.setColor(Color.argb(24, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            tvLetters.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            tvLetters.setLayoutParams(lp);
            body.addView(tvLetters);
        }

        String mnemonic = lesson.optString("mnemonic", "");
        if (!mnemonic.isEmpty()) {
            body.addView(makeLabeledParagraph("ضابط الحفظ: ", mnemonic));
        }

        String sign = lesson.optString("mushaf_sign", "");
        if (!sign.isEmpty()) {
            body.addView(makeLabeledParagraph("علامته في المصحف: ", sign));
        }

        JSONArray subRules = lesson.optJSONArray("sub_rules");
        if (subRules != null && subRules.length() > 0) {
            body.addView(makeSectionLabel("التفصيل والأقسام:"));
            for (int i = 0; i < subRules.length(); i++) {
                JSONObject sr = subRules.optJSONObject(i);
                if (sr != null) {
                    body.addView(makeLabeledParagraph("• " + sr.optString("name") + ": ", sr.optString("details")));
                }
            }
        }

        // Generic Multi-Column Table (Full Textbook Tables)
        JSONObject genericTable = lesson.optJSONObject("generic_table");
        if (genericTable != null) {
            String tTitle = genericTable.optString("title", "");
            if (!tTitle.isEmpty()) {
                body.addView(makeSectionLabel(tTitle));
            }
            body.addView(buildGenericTable(genericTable, accentColor));
        }

        // Benefits & Notes
        JSONArray benefits = lesson.optJSONArray("benefits");
        if (benefits != null && benefits.length() > 0) {
            body.addView(makeSectionLabel("فوائد وملاحظات هامة:"));
            for (int i = 0; i < benefits.length(); i++) {
                body.addView(makeBenefitBox("• " + benefits.optString(i)));
            }
        }

        // Exceptions
        JSONArray exceptions = lesson.optJSONArray("exceptions");
        if (exceptions != null && exceptions.length() > 0) {
            body.addView(makeSectionLabel("المستثنيات الهامة:"));
            for (int i = 0; i < exceptions.length(); i++) {
                JSONObject ex = exceptions.optJSONObject(i);
                if (ex != null) {
                    body.addView(makeTipBox(ex.optString("title") + ":\n" + ex.optString("details")));
                }
            }
        }

        // Performance tip
        String tip = lesson.optString("tip", "");
        if (!tip.isEmpty()) {
            body.addView(makeTipBox(tip));
        }

        // Examples
        JSONArray examples = lesson.optJSONArray("examples");
        if (examples != null && examples.length() > 0) {
            body.addView(makeSectionLabel("أمثلة تطبيقية:"));
            Typeface quranFont = CurriculumRepository.getQuranTypeface(this);
            for (int i = 0; i < examples.length(); i++) {
                JSONObject ex = examples.optJSONObject(i);
                if (ex != null) {
                    LinearLayout exBox = new LinearLayout(this);
                    exBox.setOrientation(LinearLayout.VERTICAL);
                    exBox.setBackgroundResource(R.drawable.bg_example_box);
                    exBox.setPadding(dp(12), dp(10), dp(12), dp(10));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = dp(8);
                    exBox.setLayoutParams(lp);

                    TextView tvEx = new TextView(this);
                    tvEx.setText(ex.optString("text"));
                    tvEx.setTextSize(20);
                    tvEx.setTextColor(accentColor);
                    tvEx.setTypeface(quranFont != null ? quranFont : Typeface.DEFAULT_BOLD);
                    exBox.addView(tvEx);

                    TextView tvNote = new TextView(this);
                    tvNote.setText(ex.optString("note"));
                    tvNote.setTextSize(13);
                    tvNote.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
                    LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    nlp.topMargin = dp(4);
                    tvNote.setLayoutParams(nlp);
                    exBox.addView(tvNote);

                    body.addView(exBox);
                }
            }
        }

        // Interactive Textbook Exercises with Revealable Model Answers
        JSONArray exercises = lesson.optJSONArray("exercises");
        if (exercises != null && exercises.length() > 0) {
            body.addView(makeSectionLabel("تمارين المقرر التطبيقية:"));
            for (int i = 0; i < exercises.length(); i++) {
                JSONObject ex = exercises.optJSONObject(i);
                if (ex != null) {
                    body.addView(buildExerciseBox(ex, accentColor));
                }
            }
        }

        // Direct Practice Button to Open Surah in Extractor
        JSONObject practiceAction = lesson.optJSONObject("practice_action");
        if (practiceAction != null) {
            int surahId = practiceAction.optInt("surah_id", -1);
            int ayahFrom = practiceAction.optInt("ayah_from", 0);
            int ayahTo = practiceAction.optInt("ayah_to", 0);
            String ruleCode = practiceAction.optString("rule_code", "ALL");
            String label = practiceAction.optString("label", "تطبيق عملي في المصحف");
            if (surahId > 0) {
                MaterialButton btnPractice = new MaterialButton(this);
                btnPractice.setText(label);
                btnPractice.setTextSize(13.5f);
                btnPractice.setTypeface(null, Typeface.BOLD);
                btnPractice.setTextColor(Color.WHITE);
                btnPractice.setCornerRadius(dp(10));
                btnPractice.setBackgroundColor(accentColor);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                blp.topMargin = dp(12);
                btnPractice.setLayoutParams(blp);
                btnPractice.setOnClickListener(v -> {
                    if (ayahFrom > 0 || ayahTo > 0) {
                        Intent intent = new Intent(this, AdvancedExtractorActivity.class);
                        intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_SURAH_ID, surahId);
                        intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_AYAH_FROM, ayahFrom);
                        intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_AYAH_TO, ayahTo);
                        intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_RULE_CODE, ruleCode);
                        startActivity(intent);
                    } else {
                        Intent intent = new Intent(this, MainActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        intent.putExtra(MainActivity.EXTRA_OPEN_EXTRACTOR_SURAH, surahId);
                        intent.putExtra(MainActivity.EXTRA_OPEN_EXTRACTOR_RULE, ruleCode);
                        startActivity(intent);
                        finish();
                    }
                });
                body.addView(btnPractice);
            }
        }

        return card;
    }

    private TableLayout buildGenericTable(JSONObject tableObj, int headerColor) {
        TableLayout table = new TableLayout(this);
        table.setStretchAllColumns(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        table.setLayoutParams(tlp);

        JSONArray headers = tableObj.optJSONArray("headers");
        if (headers != null && headers.length() > 0) {
            TableRow hRow = new TableRow(this);
            hRow.setBackgroundColor(headerColor);
            for (int c = 0; c < headers.length(); c++) {
                float weight = (c == 0 && headers.length() >= 3) ? 0.55f : 1f;
                hRow.addView(makeCell(headers.optString(c), true, Color.WHITE, weight));
            }
            table.addView(hRow);
        }

        JSONArray rows = tableObj.optJSONArray("rows");
        if (rows != null) {
            for (int r = 0; r < rows.length(); r++) {
                JSONArray rowArr = rows.optJSONArray(r);
                if (rowArr == null) continue;
                TableRow tr = new TableRow(this);
                tr.setBackgroundColor(ContextCompat.getColor(this, r % 2 == 0 ? R.color.surface_subtle : R.color.card_surface));
                for (int c = 0; c < rowArr.length(); c++) {
                    float weight = (c == 0 && rowArr.length() >= 3) ? 0.55f : 1f;
                    tr.addView(makeCell(rowArr.optString(c), c == 0, ContextCompat.getColor(this, R.color.text_primary), weight));
                }
                table.addView(tr);
            }
        }
        return table;
    }

    private View buildExerciseBox(JSONObject ex, int accentColor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_example_box);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        box.setLayoutParams(lp);

        TextView tvPrompt = new TextView(this);
        tvPrompt.setText(ex.optString("prompt"));
        tvPrompt.setTextSize(14);
        tvPrompt.setLineSpacing(dp(4), 1f);
        tvPrompt.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        box.addView(tvPrompt);

        TextView tvAnswer = new TextView(this);
        tvAnswer.setText("الإجابة النموذجية:\n" + ex.optString("answer"));
        tvAnswer.setTextSize(13.5f);
        tvAnswer.setLineSpacing(dp(4), 1f);
        tvAnswer.setTextColor(ContextCompat.getColor(this, R.color.text_accent_primary));
        tvAnswer.setBackgroundColor(ContextCompat.getColor(this, R.color.primary_light));
        tvAnswer.setPadding(dp(10), dp(8), dp(10), dp(8));
        tvAnswer.setVisibility(View.GONE);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(8);
        tvAnswer.setLayoutParams(alp);

        TextView btnToggle = new TextView(this);
        btnToggle.setText("إظهار الإجابة النموذجية ▾");
        btnToggle.setTextSize(13);
        btnToggle.setTypeface(null, Typeface.BOLD);
        btnToggle.setTextColor(accentColor);
        btnToggle.setPadding(0, dp(8), 0, dp(2));
        btnToggle.setOnClickListener(v -> {
            if (tvAnswer.getVisibility() == View.GONE) {
                tvAnswer.setVisibility(View.VISIBLE);
                btnToggle.setText("إخفاء الإجابة النموذجية ▴");
            } else {
                tvAnswer.setVisibility(View.GONE);
                btnToggle.setText("إظهار الإجابة النموذجية ▾");
            }
        });

        box.addView(btnToggle);
        box.addView(tvAnswer);
        return box;
    }

    private TextView makeCell(String text, boolean bold, int color, float weight) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(7), dp(8), dp(7), dp(8));
        tv.setGravity(Gravity.START);
        TableRow.LayoutParams lp = new TableRow.LayoutParams(0, TableRow.LayoutParams.WRAP_CONTENT, weight);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeBodyText(String text, int topDp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setLineSpacing(dp(4), 1f);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeLabeledParagraph(String label, String content) {
        TextView tv = new TextView(this);
        android.text.SpannableStringBuilder ssb = new android.text.SpannableStringBuilder(label + content);
        ssb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, label.length(), 0);
        tv.setText(ssb);
        tv.setTextSize(14);
        tv.setLineSpacing(dp(4), 1f);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeBenefitBox(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13.5f);
        tv.setLineSpacing(dp(4), 1f);
        tv.setTextColor(ContextCompat.getColor(this, R.color.text_accent_primary));
        tv.setBackgroundResource(R.drawable.bg_badge_round);
        tv.setPadding(dp(12), dp(9), dp(12), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeTipBox(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(13.5f);
        tv.setLineSpacing(dp(4), 1f);
        tv.setTextColor(ContextCompat.getColor(this, R.color.warning_text));
        tv.setBackgroundResource(R.drawable.bg_tip_box);
        tv.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        tv.setLayoutParams(lp);
        return tv;
    }

    private int adaptAccentColorForNight(int color) {
        if (!CurriculumRepository.isNightModeActive(this)) return color;
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (hsv[2] < 0.78f) hsv[2] = 0.86f;
        if (hsv[1] > 0.75f) hsv[1] = 0.62f;
        return Color.HSVToColor(hsv);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
