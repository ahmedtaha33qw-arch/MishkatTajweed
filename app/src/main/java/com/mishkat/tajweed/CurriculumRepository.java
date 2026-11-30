package com.mishkat.tajweed;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class CurriculumRepository {
    private static final String PREFS_NAME = "mishkat_tajweed_prefs";
    private static JSONObject cachedRoot;
    private static Typeface cachedQuranFont;
    private static boolean quranFontChecked = false;
    private static Typeface cachedUiFont;
    private static boolean uiFontChecked = false;

    public static class BookmarkItem {
        public long id;
        public int page;
        public int surahId;
        public int ayahNumber;
        public String surahName;
        public String label;
    }

    public static JSONObject getRoot(Context context) {
        if (cachedRoot != null) {
            return cachedRoot;
        }
        try (InputStream is = context.getAssets().open("curriculum.json");
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            cachedRoot = new JSONObject(sb.toString());
            return cachedRoot;
        } catch (Exception e) {
            e.printStackTrace();
            return new JSONObject();
        }
    }

    public static Typeface getQuranTypeface(Context context) {
        if (!quranFontChecked) {
            quranFontChecked = true;
            try {
                cachedQuranFont = Typeface.createFromAsset(context.getAssets(), "fonts/uthmanic.ttf");
            } catch (Exception ignored) {
                cachedQuranFont = null;
            }
        }
        return cachedQuranFont;
    }

    public static boolean hasCustomQuranFont(Context context) {
        return getQuranTypeface(context) != null;
    }

    public static Typeface getUiArabicTypeface(Context context) {
        if (!uiFontChecked) {
            uiFontChecked = true;
            try {
                cachedUiFont = Typeface.createFromAsset(context.getAssets(), "fonts/ui_arabic.ttf");
            } catch (Exception ignored) {
                cachedUiFont = null;
            }
        }
        return cachedUiFont;
    }

    public static boolean hasCustomUiFont(Context context) {
        return getUiArabicTypeface(context) != null;
    }

    public static void applyUiFontRecursively(Context context, View root) {
        Typeface uiFont = getUiArabicTypeface(context);
        if (uiFont == null || root == null) return;
        applyFontInternal(root, uiFont);
    }

    private static void applyFontInternal(View v, Typeface uiFont) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            Typeface current = tv.getTypeface();
            if (current != cachedQuranFont) {
                int style = current != null ? current.getStyle() : Typeface.NORMAL;
                tv.setTypeface(uiFont, style);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyFontInternal(vg.getChildAt(i), uiFont);
            }
        }
    }

    public static boolean isNightModeActive(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void saveAppNightMode(Context context, String mode) {
        prefs(context).edit().putString("app_night_mode", mode).apply();
    }

    public static String getAppNightMode(Context context) {
        return prefs(context).getString("app_night_mode", "system");
    }

    public static void saveKeepScreenOn(Context context, boolean keepOn) {
        prefs(context).edit().putBoolean("keep_screen_on", keepOn).apply();
    }

    public static boolean isKeepScreenOn(Context context) {
        return prefs(context).getBoolean("keep_screen_on", true);
    }

    public static void saveLastMushafPage(Context context, int page) {
        prefs(context).edit().putInt("last_mushaf_page", Math.max(1, Math.min(604, page))).apply();
    }

    public static int getLastMushafPage(Context context) {
        return prefs(context).getInt("last_mushaf_page", 1);
    }

    public static void saveLastMushafSurahName(Context context, String surahName) {
        if (surahName != null && !surahName.isEmpty()) {
            prefs(context).edit().putString("last_mushaf_surah", surahName).apply();
        }
    }

    public static String getLastMushafSurahName(Context context) {
        return prefs(context).getString("last_mushaf_surah", "سورة الفاتحة");
    }

    public static void saveMushafFontSize(Context context, int sizePx) {
        int clamped = Math.max(18, Math.min(38, sizePx));
        prefs(context).edit().putInt("mushaf_font_size", clamped).apply();
    }

    public static int getMushafFontSize(Context context) {
        return prefs(context).getInt("mushaf_font_size", 25);
    }

    public static void saveMushafTheme(Context context, String theme) {
        prefs(context).edit().putString("mushaf_theme", theme).apply();
    }

    public static String getMushafTheme(Context context) {
        String saved = prefs(context).getString("mushaf_theme", "");
        if (!saved.isEmpty()) return saved;
        return isNightModeActive(context) ? "dark" : "paper";
    }

    public static void saveMushafColorsEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean("mushaf_colors_enabled", enabled).apply();
    }

    public static boolean isMushafColorsEnabled(Context context) {
        return prefs(context).getBoolean("mushaf_colors_enabled", true);
    }

    public static void saveMushafRuleStripVisible(Context context, boolean visible) {
        prefs(context).edit().putBoolean("mushaf_rule_strip_visible", visible).apply();
    }

    public static boolean isMushafRuleStripVisible(Context context) {
        return prefs(context).getBoolean("mushaf_rule_strip_visible", true);
    }

    // Bookmarks CRUD
    public static List<BookmarkItem> getBookmarks(Context context) {
        List<BookmarkItem> list = new ArrayList<>();
        String raw = prefs(context).getString("bookmarks_json", "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                BookmarkItem b = new BookmarkItem();
                b.id = o.optLong("id", System.currentTimeMillis() + i);
                b.page = o.optInt("page", 1);
                b.surahId = o.optInt("surahId", 0);
                b.ayahNumber = o.optInt("ayahNumber", 0);
                b.surahName = o.optString("surahName", "");
                b.label = o.optString("label", "علامة محفوظة");
                list.add(b);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static void saveBookmarks(Context context, List<BookmarkItem> list) {
        JSONArray arr = new JSONArray();
        try {
            for (BookmarkItem b : list) {
                JSONObject o = new JSONObject();
                o.put("id", b.id);
                o.put("page", b.page);
                o.put("surahId", b.surahId);
                o.put("ayahNumber", b.ayahNumber);
                o.put("surahName", b.surahName);
                o.put("label", b.label);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(context).edit().putString("bookmarks_json", arr.toString()).apply();
    }

    public static void addBookmark(Context context, int page, String surahName, String label) {
        addBookmark(context, page, 0, 0, surahName, label);
    }

    public static void addBookmark(Context context, int page, int surahId, int ayahNumber, String surahName, String label) {
        List<BookmarkItem> list = getBookmarks(context);
        BookmarkItem item = new BookmarkItem();
        item.id = System.currentTimeMillis();
        item.page = page;
        item.surahId = surahId;
        item.ayahNumber = ayahNumber;
        item.surahName = surahName != null ? surahName : "";
        item.label = (label != null && !label.trim().isEmpty()) ? label.trim() : "علامة مرجعية";
        list.add(0, item);
        saveBookmarks(context, list);
    }

    public static void removeBookmark(Context context, long id) {
        List<BookmarkItem> list = getBookmarks(context);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == id) {
                list.remove(i);
                break;
            }
        }
        saveBookmarks(context, list);
    }

    public static boolean isPageBookmarked(Context context, int page) {
        for (BookmarkItem b : getBookmarks(context)) {
            if (b.page == page) return true;
        }
        return false;
    }

    // Infinite Quiz Best Streak
    public static int getInfiniteQuizBestStreak(Context context) {
        return prefs(context).getInt("inf_quiz_best_streak", 0);
    }

    public static void updateInfiniteQuizBestStreak(Context context, int streak) {
        if (streak > getInfiniteQuizBestStreak(context)) {
            prefs(context).edit().putInt("inf_quiz_best_streak", streak).apply();
        }
    }

    public static void resetAllQuizProgress(Context context) {
        SharedPreferences sp = prefs(context);
        SharedPreferences.Editor ed = sp.edit();
        for (String key : sp.getAll().keySet()) {
            if (key.startsWith("quiz_score_") || key.startsWith("quiz_total_") || "inf_quiz_best_streak".equals(key)) {
                ed.remove(key);
            }
        }
        ed.apply();
    }

    public static String normalizeArabicForSearch(String input) {
        if (input == null) return "";
        String t = input.replaceAll("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]", "");
        t = t.replace('ٱ', 'ا')
             .replace('أ', 'ا')
             .replace('إ', 'ا')
             .replace('آ', 'ا')
             .replace('ى', 'ي')
             .replace('ٮ', 'ي')
             .replace('ة', 'ه');
        return t.replaceAll("\\s+", " ").trim();
    }

    public static void saveQuizBestScore(Context context, String unitId, int score, int total) {
        SharedPreferences sp = prefs(context);
        int prev = sp.getInt("quiz_score_" + unitId, -1);
        if (score > prev) {
            sp.edit()
                .putInt("quiz_score_" + unitId, score)
                .putInt("quiz_total_" + unitId, total)
                .apply();
        }
    }

    public static int getQuizBestScore(Context context, String unitId) {
        return prefs(context).getInt("quiz_score_" + unitId, -1);
    }

    public static boolean isTrackerItemDone(Context context, String itemId) {
        return prefs(context).getBoolean("tracker_" + itemId, false);
    }

    public static void setTrackerItemDone(Context context, String itemId, boolean done) {
        prefs(context).edit().putBoolean("tracker_" + itemId, done).apply();
    }

    public static int calculateOverallProgress(Context context) {
        JSONObject root = getRoot(context);
        int totalTasks = 0;
        int completedTasks = 0;

        JSONArray units = root.optJSONArray("units");
        if (units != null) {
            for (int i = 0; i < units.length(); i++) {
                JSONObject unit = units.optJSONObject(i);
                if (unit != null) {
                    totalTasks++;
                    int score = getQuizBestScore(context, unit.optString("id"));
                    JSONArray quiz = unit.optJSONArray("quiz");
                    int qLen = quiz != null ? quiz.length() : 0;
                    if (score > 0 && qLen > 0 && score >= (qLen + 1) / 2) {
                        completedTasks++;
                    }
                }
            }
        }

        JSONObject tracker = root.optJSONObject("tracker");
        if (tracker != null) {
            JSONArray mem = tracker.optJSONArray("memorization");
            JSONArray rec = tracker.optJSONArray("recitation");
            if (mem != null) {
                for (int i = 0; i < mem.length(); i++) {
                    totalTasks++;
                    if (isTrackerItemDone(context, mem.optJSONObject(i).optString("id"))) {
                        completedTasks++;
                    }
                }
            }
            if (rec != null) {
                for (int i = 0; i < rec.length(); i++) {
                    totalTasks++;
                    if (isTrackerItemDone(context, rec.optJSONObject(i).optString("id"))) {
                        completedTasks++;
                    }
                }
            }
        }

        if (totalTasks == 0) return 0;
        return Math.round((completedTasks * 100f) / totalTasks);
    }

    public static String toArabicDigits(int number) {
        char[] arabic = {'٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'};
        String s = String.valueOf(number);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                sb.append(arabic[c - '0']);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
