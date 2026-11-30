package com.mishkat.tajweed;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SplashActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService prewarmExecutor = Executors.newSingleThreadExecutor();
    private boolean launched = false;
    private final Runnable autoLaunchRunnable = this::openMain;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_splash);

        // Pre-warm SQLite Mushaf DB in background during splash so Mushaf opens instantly
        prewarmExecutor.execute(() -> {
            try {
                MushafDatabaseHelper.getInstance(getApplicationContext()).ensureReady();
            } catch (Exception ignored) {
            }
        });

        TextView tvBasmalah = findViewById(R.id.tvSplashBasmalah);
        View centerBlock = findViewById(R.id.splashCenterBlock);
        View footerCard = findViewById(R.id.splashFooterCard);
        View btnEnter = findViewById(R.id.btnEnterApp);
        View root = findViewById(R.id.splashRoot);

        Typeface qFont = CurriculumRepository.getQuranTypeface(this);
        if (qFont != null) {
            tvBasmalah.setTypeface(qFont);
        }
        CurriculumRepository.applyUiFontRecursively(this, root);
        if (qFont != null) {
            tvBasmalah.setTypeface(qFont);
        }

        centerBlock.setAlpha(0f);
        centerBlock.setTranslationY(36f);
        centerBlock.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(700)
                .start();

        footerCard.setAlpha(0f);
        footerCard.animate()
                .alpha(1f)
                .setStartDelay(250)
                .setDuration(600)
                .start();

        btnEnter.setOnClickListener(v -> openMain());
        root.setOnClickListener(v -> openMain());

        handler.postDelayed(autoLaunchRunnable, 2000);
    }

    private void openMain() {
        if (launched || isFinishing()) return;
        launched = true;
        handler.removeCallbacks(autoLaunchRunnable);
        Intent intent = new Intent(SplashActivity.this, MainActivity.class);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(autoLaunchRunnable);
        prewarmExecutor.shutdown();
    }
}
