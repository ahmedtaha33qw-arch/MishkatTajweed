package com.mishkat.tajweed;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class QuizActivity extends AppCompatActivity {

    private JSONArray quizArray;
    private String unitId;
    private int currentIndex = 0;
    private int score = 0;
    private boolean answeredCurrent = false;

    private TextView tvCounter, tvQuestion, tvExplanation;
    private LinearLayout optionsContainer;
    private MaterialCardView cardExplanation;
    private MaterialButton btnNext;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_quiz);

        MaterialToolbar toolbar = findViewById(R.id.toolbarQuiz);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvCounter = findViewById(R.id.tvQuizCounter);
        tvQuestion = findViewById(R.id.tvQuestionText);
        tvExplanation = findViewById(R.id.tvExplanation);
        optionsContainer = findViewById(R.id.optionsContainer);
        cardExplanation = findViewById(R.id.cardExplanation);
        btnNext = findViewById(R.id.btnNextQuestion);

        int unitIndex = getIntent().getIntExtra("unit_index", 0);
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
        unitId = unit.optString("id");
        toolbar.setTitle("اختبار: " + unit.optString("title"));
        quizArray = unit.optJSONArray("quiz");
        if (quizArray == null || quizArray.length() == 0) {
            finish();
            return;
        }

        btnNext.setOnClickListener(v -> {
            if (currentIndex + 1 < quizArray.length()) {
                currentIndex++;
                renderQuestion();
            } else {
                showResultDialog();
            }
        });

        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
        renderQuestion();
    }

    private void renderQuestion() {
        answeredCurrent = false;
        btnNext.setEnabled(false);
        cardExplanation.setVisibility(View.GONE);
        optionsContainer.removeAllViews();

        JSONObject q = quizArray.optJSONObject(currentIndex);
        if (q == null) return;

        tvCounter.setText("السؤال " + (currentIndex + 1) + " من " + quizArray.length());
        tvQuestion.setText(q.optString("question"));
        btnNext.setText(currentIndex + 1 == quizArray.length() ? getString(R.string.finish_quiz) : getString(R.string.next_question));

        JSONArray options = q.optJSONArray("options");
        int correctIdx = q.optInt("correct_index", 0);
        String explanation = q.optString("explanation", "");

        if (options == null) return;

        List<MaterialCardView> cards = new ArrayList<>();
        for (int i = 0; i < options.length(); i++) {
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
            tv.setText(options.optString(i));
            tv.setTextSize(15);
            tv.setPadding(dp(16), dp(14), dp(16), dp(14));
            tv.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            card.addView(tv);

            final int chosen = i;
            card.setOnClickListener(v -> {
                if (answeredCurrent) return;
                answeredCurrent = true;
                btnNext.setEnabled(true);

                if (chosen == correctIdx) {
                    score++;
                    styleCard(card, R.color.success_bg, R.color.success);
                } else {
                    styleCard(card, R.color.error_bg, R.color.error);
                    if (correctIdx >= 0 && correctIdx < cards.size()) {
                        styleCard(cards.get(correctIdx), R.color.success_bg, R.color.success);
                    }
                }

                if (!explanation.isEmpty()) {
                    tvExplanation.setText("التوضيح: " + explanation);
                    cardExplanation.setVisibility(View.VISIBLE);
                }
            });

            CurriculumRepository.applyUiFontRecursively(this, card);
            cards.add(card);
            optionsContainer.addView(card);
        }
    }

    private void styleCard(MaterialCardView card, int bgRes, int strokeRes) {
        card.setCardBackgroundColor(ContextCompat.getColor(this, bgRes));
        card.setStrokeWidth(dp(2));
        card.setStrokeColor(ContextCompat.getColor(this, strokeRes));
    }

    private void showResultDialog() {
        CurriculumRepository.saveQuizBestScore(this, unitId, score, quizArray.length());
        String msg = "نتيجتك: " + score + " من " + quizArray.length();
        new AlertDialog.Builder(this)
                .setTitle("انتهى الاختبار")
                .setMessage(msg)
                .setCancelable(false)
                .setPositiveButton("العودة للدروس", (d, w) -> finish())
                .setNegativeButton(getString(R.string.retry_quiz), (d, w) -> {
                    currentIndex = 0;
                    score = 0;
                    renderQuestion();
                })
                .show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
