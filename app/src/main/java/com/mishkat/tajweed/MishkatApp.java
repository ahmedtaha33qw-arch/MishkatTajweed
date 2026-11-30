package com.mishkat.tajweed;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

public class MishkatApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        applySavedNightMode(this);
    }

    public static void applySavedNightMode(android.content.Context context) {
        String mode = CurriculumRepository.getAppNightMode(context);
        if ("dark".equals(mode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else if ("light".equals(mode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }
}
