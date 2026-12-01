package com.mishkat.tajweed;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MushafDatabaseHelper {

    private static final String DB_NAME = "quran_tajweed.db";
    private static final int DB_SCHEMA_VERSION = 13;

    public static final String FILTER_TAFKHEEM_GROUP = "TAFKHEEM_GROUP";
    public static final String FILTER_MADD_GROUP = "MADD_GROUP";
    public static final String FILTER_QALQALAH_GROUP = "QALQALAH_GROUP";
    private static final String TAFKHEEM_SQL_IN =
            "('alif_tafkheem','alif_tarqeeq','lafz_jalalah_tafkheem','lafz_jalalah_tarqeeq','raa_tafkheem','raa_tarqeeq','raa_wajhan')";
    private static final String MADD_SQL_IN =
            "('madd_lazim','madd_muttasil','madd_munfasil','madd_silah_kubra','madd_arid','madd_leen','madd_silah_sughra','madd_badal','madd_iwad','madd_tabii')";
    private static final String QALQALAH_SQL_IN =
            "('qalqalah_sughra','qalqalah_kubra')";

    // Category / Quiz Topic Groups
    public static final String QUIZ_TOPIC_ALL = "ALL";
    public static final String QUIZ_TOPIC_NOON = "NOON";
    public static final String QUIZ_TOPIC_MEEM = "MEEM";
    public static final String QUIZ_TOPIC_MADD = "MADD";
    public static final String QUIZ_TOPIC_TAFKHEEM = "TAFKHEEM";
    public static final String QUIZ_TOPIC_RAA = "RAA";
    public static final String QUIZ_TOPIC_JALALAH = "JALALAH";
    public static final String QUIZ_TOPIC_ALIF = "ALIF";
    public static final String QUIZ_TOPIC_QALQALAH = "QALQALAH";
    public static final String QUIZ_TOPIC_QALQALAH_GHUNNAH = "QALQALAH_GHUNNAH";

    // Sub-type filter constants
    public static final String SUBTYPE_ALL = "ALL";
    public static final String SUBTYPE_NOON_ALL = "NOON_ALL";
    public static final String SUBTYPE_NOON_WORD = "noon_word";
    public static final String SUBTYPE_NOON_TWO_WORDS = "noon_two_words";
    public static final String SUBTYPE_TANWEEN = "tanween";
    public static final String SUBTYPE_RAA_WAQF_ALL = "RAA_WAQF_ALL";

    private static MushafDatabaseHelper instance;
    private final Context appContext;
    private SQLiteDatabase db;

    public static String formatSubLabelForDisplay(String ruleName, String subLabel) {
        if (subLabel == null) return "";
        String sub = subLabel.trim();
        if (sub.isEmpty()) return "";
        String rule = ruleName != null ? ruleName.trim() : "";

        // Hide subLabel when it merely repeats the rule name (e.g. مد عارض للسكون / مد لين / مد بدل / مد عوض / صلة كبرى / صلة صغرى)
        if (rule.contains(sub)) return "";
        if (sub.startsWith("عارض للسكون") && rule.contains("عارض للسكون")) return "";
        if (sub.startsWith("مد لين") && rule.contains("اللين")) return "";
        if (sub.startsWith("مد بدل") && rule.contains("البدل")) return "";
        if (sub.startsWith("مد عوض") && rule.contains("العوض")) return "";
        if (sub.startsWith("صلة كبرى") && rule.contains("الصلة الكبرى")) return "";
        if ("صلة صغرى (حركتان)".equals(sub) && rule.contains("الصلة الصغرى")) return "";

        // Strip redundant leading prefixes already stated in ruleName
        if (rule.startsWith("تفخيم الراء") && sub.startsWith("تفخيم — ")) {
            sub = sub.substring("تفخيم — ".length()).trim();
        } else if (rule.startsWith("ترقيق الراء") && sub.startsWith("ترقيق — ")) {
            sub = sub.substring("ترقيق — ".length()).trim();
        } else if (rule.contains("ذات الوجهين") && sub.startsWith("ذات الوجهين ")) {
            sub = sub.substring("ذات الوجهين ".length()).trim();
        } else if (rule.contains("الصلة الصغرى") && sub.startsWith("صلة صغرى ")) {
            sub = sub.substring("صلة صغرى ".length()).trim();
        }

        // Strip repeated count suffix if already shown in ruleName (e.g. (حركتان) / (6 حركات))
        if (rule.contains("(حركتان)") && sub.endsWith("(حركتان)")) {
            sub = sub.substring(0, sub.length() - "(حركتان)".length()).trim();
        } else if (rule.contains("(6 حركات)") && sub.endsWith("(6 حركات)")) {
            sub = sub.substring(0, sub.length() - "(6 حركات)".length()).trim();
        } else if (rule.contains("(4–5 حركات)") && sub.endsWith("(4–5 حركات)")) {
            sub = sub.substring(0, sub.length() - "(4–5 حركات)".length()).trim();
        }
        return sub;
    }

    public static String formatRuleBadge(String ruleName, String subLabel) {
        String rule = ruleName != null ? ruleName.trim() : "";
        String cleanSub = formatSubLabelForDisplay(rule, subLabel);
        if (cleanSub.isEmpty()) return rule;
        return rule + " • " + cleanSub;
    }

    public static boolean isTafkheemRuleCode(String code) {
        return "alif_tafkheem".equals(code)
                || "alif_tarqeeq".equals(code)
                || "lafz_jalalah_tafkheem".equals(code)
                || "lafz_jalalah_tarqeeq".equals(code)
                || "raa_tafkheem".equals(code)
                || "raa_tarqeeq".equals(code)
                || "raa_wajhan".equals(code);
    }

    public static boolean isMaddRuleCode(String code) {
        return code != null && code.startsWith("madd_");
    }

    public static boolean isQalqalahRuleCode(String code) {
        return "qalqalah_sughra".equals(code) || "qalqalah_kubra".equals(code);
    }

    public static boolean isNoonTanweenRuleCode(String code) {
        return "izhar_halqi".equals(code)
                || "izhar_mutlaq".equals(code)
                || "idgham_ghunnah".equals(code)
                || "idgham_no_ghunnah".equals(code)
                || "iqlab".equals(code)
                || "ikhfa_haqiqi".equals(code);
    }

    public static List<String> getRuleCodesForQuizTopic(String topic) {
        if (QUIZ_TOPIC_NOON.equals(topic)) {
            return Arrays.asList("izhar_halqi", "izhar_mutlaq", "idgham_ghunnah", "idgham_no_ghunnah", "iqlab", "ikhfa_haqiqi");
        }
        if (QUIZ_TOPIC_MEEM.equals(topic)) {
            return Arrays.asList("idgham_shafawi", "ikhfa_shafawi", "izhar_shafawi");
        }
        if (QUIZ_TOPIC_MADD.equals(topic)) {
            return Arrays.asList(
                    "madd_lazim", "madd_muttasil", "madd_munfasil", "madd_silah_kubra",
                    "madd_arid", "madd_leen", "madd_silah_sughra", "madd_badal", "madd_iwad", "madd_tabii"
            );
        }
        if (QUIZ_TOPIC_RAA.equals(topic)) {
            return Arrays.asList("raa_tafkheem", "raa_tarqeeq", "raa_wajhan");
        }
        if (QUIZ_TOPIC_JALALAH.equals(topic)) {
            return Arrays.asList("lafz_jalalah_tafkheem", "lafz_jalalah_tarqeeq");
        }
        if (QUIZ_TOPIC_ALIF.equals(topic)) {
            return Arrays.asList("alif_tafkheem", "alif_tarqeeq");
        }
        if (QUIZ_TOPIC_TAFKHEEM.equals(topic)) {
            return Arrays.asList("alif_tafkheem", "alif_tarqeeq", "lafz_jalalah_tafkheem", "lafz_jalalah_tarqeeq", "raa_tafkheem", "raa_tarqeeq", "raa_wajhan");
        }
        if (QUIZ_TOPIC_QALQALAH.equals(topic)) {
            return Arrays.asList("qalqalah_sughra", "qalqalah_kubra");
        }
        if (QUIZ_TOPIC_QALQALAH_GHUNNAH.equals(topic)) {
            return Arrays.asList("qalqalah_sughra", "qalqalah_kubra", "ghunnah", "idgham_mutajanisayn", "idgham_mutaqaribayn");
        }
        return Arrays.asList(
                "izhar_halqi", "izhar_mutlaq", "idgham_ghunnah", "idgham_no_ghunnah", "iqlab", "ikhfa_haqiqi",
                "idgham_shafawi", "ikhfa_shafawi", "izhar_shafawi",
                "madd_lazim", "madd_muttasil", "madd_munfasil", "madd_silah_kubra",
                "madd_arid", "madd_leen", "madd_silah_sughra", "madd_badal", "madd_iwad", "madd_tabii",
                "qalqalah_sughra", "qalqalah_kubra", "ghunnah",
                "alif_tafkheem", "alif_tarqeeq", "lafz_jalalah_tafkheem", "lafz_jalalah_tarqeeq", "raa_tafkheem", "raa_tarqeeq", "raa_wajhan"
        );
    }

    public static class SurahInfo {
        public int id;
        public String nameAr;
        public String nameClean;
        public String revelationType;
        public int ayahCount;
        public int startPage;
    }

    public static class JuzInfo {
        public int juzNumber;
        public int startPage;
        public String firstSurahName;
        public int firstAyahNumber;
    }

    public static class RuleInfo {
        public String code;
        public String nameAr;
        public String category;
        public String colorHex;
        public String description;
        public boolean defaultVisible;
    }

    public static class AyahItem {
        public int id;
        public int surahId;
        public String surahName;
        public int ayahNumber;
        public int page;
        public int juz;
        public int hizbQuarter;
        public String textUthmani;
        public String textHtml;
    }

    public static class TajweedMatch {
        public int id;
        public int surahId;
        public String surahName;
        public int ayahNumber;
        public int page;
        public String ruleCode;
        public String ruleName;
        public String colorHex;
        public String subType;
        public String subLabel;
        public String matchedText;
        public String targetLetters;
        public String explanation;
        public String ayahText;
    }

    public static class IrabItem {
        public int surahId;
        public String surahName;
        public int ayahNumber;
        public int page;
        public int juz;
        public String textUthmani;
        public String irabText;
    }

    public static class QuizQuestionBundle {
        public TajweedMatch match;
        public String ayahHtml;
    }

    public static class AdvancedStats {
        public int totalMatches;
        public int noonCount;
        public int tanweenCount;
        public Map<String, Integer> ruleCounts = new LinkedHashMap<>();
    }

    private MushafDatabaseHelper(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static synchronized MushafDatabaseHelper getInstance(Context context) {
        if (instance == null) {
            instance = new MushafDatabaseHelper(context);
        }
        return instance;
    }

    public synchronized boolean ensureReady() {
        if (db != null && db.isOpen()) {
            return true;
        }
        try {
            File dbFile = appContext.getDatabasePath(DB_NAME);
            int installedVersion = CurriculumRepository.prefs(appContext).getInt("mushaf_db_ver", 0);
            if (!dbFile.exists() || installedVersion < DB_SCHEMA_VERSION || dbFile.length() < 100_000) {
                if (!copyDatabaseFromAssets(dbFile)) {
                    return false;
                }
                CurriculumRepository.prefs(appContext).edit().putInt("mushaf_db_ver", DB_SCHEMA_VERSION).apply();
            }
            db = SQLiteDatabase.openDatabase(dbFile.getPath(), null, SQLiteDatabase.OPEN_READONLY);
            return db.isOpen();
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private boolean copyDatabaseFromAssets(File targetFile) {
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        File tempFile = new File(targetFile.getPath() + ".tmp");
        try (InputStream is = appContext.getAssets().open(DB_NAME);
             FileOutputStream fos = new FileOutputStream(tempFile)) {
            byte[] buffer = new byte[16 * 1024];
            int len;
            while ((len = is.read(buffer)) > 0) {
                fos.write(buffer, 0, len);
            }
            fos.flush();
        } catch (Exception e) {
            if (tempFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }
            return false;
        }
        if (targetFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            targetFile.delete();
        }
        return tempFile.renameTo(targetFile);
    }

    public String getMetaValue(String key, String fallback) {
        if (!ensureReady()) return fallback;
        try (Cursor c = db.rawQuery("SELECT value FROM meta WHERE key = ? LIMIT 1", new String[]{key})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return fallback;
    }

    public List<JuzInfo> getJuzIndex() {
        List<JuzInfo> list = new ArrayList<>();
        if (!ensureReady()) return list;
        String sql = "SELECT a.juz, a.page, s.name_ar, a.ayah_number " +
                     "FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                     "WHERE a.id IN (SELECT MIN(id) FROM ayahs GROUP BY juz) " +
                     "ORDER BY a.juz ASC";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) {
                JuzInfo j = new JuzInfo();
                j.juzNumber = c.getInt(0);
                j.startPage = c.getInt(1);
                j.firstSurahName = c.getString(2);
                j.firstAyahNumber = c.getInt(3);
                list.add(j);
            }
        }
        return list;
    }

    public QuizQuestionBundle getRandomQuizQuestion(String topicGroup, int surahId, Set<Integer> recentIds) {
        return getRandomQuizQuestion(topicGroup, surahId, 0, 0, SUBTYPE_ALL, recentIds);
    }

    public QuizQuestionBundle getRandomQuizQuestion(String topicGroup, int surahId, int ayahFrom, int ayahTo, Set<Integer> recentIds) {
        return getRandomQuizQuestion(topicGroup, surahId, ayahFrom, ayahTo, SUBTYPE_ALL, recentIds);
    }

    public QuizQuestionBundle getRandomQuizQuestion(String topicGroup, int surahId, int ayahFrom, int ayahTo, String subTypeFilter, Set<Integer> recentIds) {
        if (!ensureReady()) return null;
        List<String> allowed = getRuleCodesForQuizTopic(topicGroup);
        if (allowed.isEmpty()) return null;

        StringBuilder inClause = new StringBuilder("(");
        List<String> args = new ArrayList<>();
        for (int i = 0; i < allowed.size(); i++) {
            if (i > 0) inClause.append(",");
            inClause.append("?");
            args.add(allowed.get(i));
        }
        inClause.append(")");

        StringBuilder sql = new StringBuilder(
                "SELECT m.id, m.surah_id, s.name_ar, m.ayah_number, m.page, m.rule_code, " +
                "r.name_ar, r.color_hex, m.sub_type, m.sub_label, m.matched_text, m.target_letters, " +
                "CASE WHEN m.note != '' THEN m.note ELSE r.description END, a.text_uthmani, a.text_html " +
                "FROM tajweed_matches m " +
                "JOIN ayahs a ON a.id = m.ayah_id " +
                "JOIN surahs s ON s.id = m.surah_id " +
                "JOIN rules r ON r.code = m.rule_code " +
                "WHERE m.rule_code IN ").append(inClause).append(" ");

        if (surahId > 0) {
            sql.append("AND m.surah_id = ? ");
            args.add(String.valueOf(surahId));
            if (ayahFrom > 0) {
                sql.append("AND m.ayah_number >= ? ");
                args.add(String.valueOf(ayahFrom));
            }
            if (ayahTo > 0) {
                sql.append("AND m.ayah_number <= ? ");
                args.add(String.valueOf(ayahTo));
            }
        }
        appendSubTypeFilter(sql, args, "m.sub_type", subTypeFilter);
        sql.append("ORDER BY RANDOM() LIMIT 12");

        QuizQuestionBundle fallback = null;
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                QuizQuestionBundle bundle = new QuizQuestionBundle();
                bundle.match = readMatchWithAyah(c);
                bundle.ayahHtml = c.getString(14);
                if (fallback == null) fallback = bundle;
                if (recentIds == null || !recentIds.contains(bundle.match.id)) {
                    return bundle;
                }
            }
        }
        return fallback;
    }

    public int getPageForAyah(int surahId, int ayahNumber, int fallbackPage) {
        if (!ensureReady()) return fallbackPage;
        try (Cursor c = db.rawQuery(
                "SELECT page FROM ayahs WHERE surah_id = ? AND ayah_number = ? LIMIT 1",
                new String[]{String.valueOf(surahId), String.valueOf(ayahNumber)})) {
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        }
        return fallbackPage;
    }

    public int countSearchAyahs(String normalizedQuery) {
        if (!ensureReady() || normalizedQuery == null || normalizedQuery.isEmpty()) return 0;
        String likeArg = "%" + normalizedQuery + "%";
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM ayahs WHERE text_plain LIKE ?",
                new String[]{likeArg})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public List<AyahItem> searchAyahs(String normalizedQuery, int limit) {
        List<AyahItem> list = new ArrayList<>();
        if (!ensureReady() || normalizedQuery == null || normalizedQuery.isEmpty()) return list;
        String likeArg = "%" + normalizedQuery + "%";
        String sql = "SELECT a.id, a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.text_uthmani, a.text_html " +
                     "FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                     "WHERE a.text_plain LIKE ? ORDER BY a.id ASC LIMIT ?";
        try (Cursor c = db.rawQuery(sql, new String[]{likeArg, String.valueOf(limit)})) {
            while (c.moveToNext()) {
                AyahItem item = new AyahItem();
                item.id = c.getInt(0);
                item.surahId = c.getInt(1);
                item.surahName = c.getString(2);
                item.ayahNumber = c.getInt(3);
                item.page = c.getInt(4);
                item.juz = c.getInt(5);
                item.textUthmani = c.getString(6);
                item.textHtml = c.getString(7);
                list.add(item);
            }
        }
        return list;
    }

    public List<SurahInfo> getAllSurahs() {
        List<SurahInfo> list = new ArrayList<>();
        if (!ensureReady()) return list;
        try (Cursor c = db.rawQuery(
                "SELECT id, name_ar, name_clean, revelation_type, ayah_count, start_page FROM surahs ORDER BY id ASC", null)) {
            while (c.moveToNext()) {
                SurahInfo s = new SurahInfo();
                s.id = c.getInt(0);
                s.nameAr = c.getString(1);
                s.nameClean = c.getString(2);
                s.revelationType = c.getString(3);
                s.ayahCount = c.getInt(4);
                s.startPage = c.getInt(5);
                list.add(s);
            }
        }
        return list;
    }

    public Map<String, RuleInfo> getRulesMap() {
        Map<String, RuleInfo> map = new LinkedHashMap<>();
        if (!ensureReady()) return map;
        try (Cursor c = db.rawQuery(
                "SELECT code, name_ar, category, color_hex, description, default_visible FROM rules ORDER BY sort_order ASC", null)) {
            while (c.moveToNext()) {
                RuleInfo r = new RuleInfo();
                r.code = c.getString(0);
                r.nameAr = c.getString(1);
                r.category = c.getString(2);
                r.colorHex = c.getString(3);
                r.description = c.getString(4);
                r.defaultVisible = c.getInt(5) == 1;
                map.put(r.code, r);
            }
        }
        return map;
    }

    public List<AyahItem> getAyahsByPage(int page) {
        List<AyahItem> list = new ArrayList<>();
        if (!ensureReady()) return list;
        String sql = "SELECT a.id, a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.hizb_quarter, a.text_uthmani, a.text_html " +
                     "FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                     "WHERE a.page = ? ORDER BY a.id ASC";
        try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(page)})) {
            while (c.moveToNext()) {
                AyahItem item = new AyahItem();
                item.id = c.getInt(0);
                item.surahId = c.getInt(1);
                item.surahName = c.getString(2);
                item.ayahNumber = c.getInt(3);
                item.page = c.getInt(4);
                item.juz = c.getInt(5);
                item.hizbQuarter = c.getInt(6);
                item.textUthmani = c.getString(7);
                item.textHtml = c.getString(8);
                list.add(item);
            }
        }
        return list;
    }

    public IrabItem getIrabForAyah(int surahId, int ayahNumber) {
        if (!ensureReady()) return null;
        String sql = "SELECT a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.text_uthmani, COALESCE(i.irab_text, '') " +
                     "FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                     "LEFT JOIN ayah_irab i ON i.surah_id = a.surah_id AND i.ayah_number = a.ayah_number " +
                     "WHERE a.surah_id = ? AND a.ayah_number = ? LIMIT 1";
        try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(surahId), String.valueOf(ayahNumber)})) {
            if (c.moveToFirst()) {
                IrabItem item = new IrabItem();
                item.surahId = c.getInt(0);
                item.surahName = c.getString(1);
                item.ayahNumber = c.getInt(2);
                item.page = c.getInt(3);
                item.juz = c.getInt(4);
                item.textUthmani = c.getString(5);
                item.irabText = c.getString(6);
                return item;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public List<IrabItem> getIrabForSurah(int surahId, int ayahFrom, int ayahTo) {
        List<IrabItem> list = new ArrayList<>();
        if (!ensureReady()) return list;
        StringBuilder sql = new StringBuilder();
        List<String> args = new ArrayList<>();
        sql.append("SELECT a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.text_uthmani, COALESCE(i.irab_text, '') ")
           .append("FROM ayahs a JOIN surahs s ON s.id = a.surah_id ")
           .append("LEFT JOIN ayah_irab i ON i.surah_id = a.surah_id AND i.ayah_number = a.ayah_number ")
           .append("WHERE a.surah_id = ? ");
        args.add(String.valueOf(surahId));
        if (ayahFrom > 0) {
            sql.append("AND a.ayah_number >= ? ");
            args.add(String.valueOf(ayahFrom));
        }
        if (ayahTo > 0) {
            sql.append("AND a.ayah_number <= ? ");
            args.add(String.valueOf(ayahTo));
        }
        sql.append("ORDER BY a.ayah_number ASC");
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                IrabItem item = new IrabItem();
                item.surahId = c.getInt(0);
                item.surahName = c.getString(1);
                item.ayahNumber = c.getInt(2);
                item.page = c.getInt(3);
                item.juz = c.getInt(4);
                item.textUthmani = c.getString(5);
                item.irabText = c.getString(6);
                list.add(item);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public int countSearchIrab(String normalizedQuery, int surahId) {
        if (!ensureReady() || normalizedQuery == null || normalizedQuery.isEmpty()) return 0;
        String likeArg = "%" + normalizedQuery + "%";
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ayah_irab i WHERE i.irab_plain LIKE ? ");
        List<String> args = new ArrayList<>();
        args.add(likeArg);
        if (surahId > 0) {
            sql.append("AND i.surah_id = ? ");
            args.add(String.valueOf(surahId));
        }
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            if (c.moveToFirst()) return c.getInt(0);
        } catch (Exception ignored) {
        }
        return 0;
    }

    public List<IrabItem> searchIrab(String normalizedQuery, int surahId, int limit) {
        List<IrabItem> list = new ArrayList<>();
        if (!ensureReady() || normalizedQuery == null || normalizedQuery.isEmpty()) return list;
        String likeArg = "%" + normalizedQuery + "%";
        StringBuilder sql = new StringBuilder();
        List<String> args = new ArrayList<>();
        sql.append("SELECT a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.text_uthmani, i.irab_text ")
           .append("FROM ayah_irab i ")
           .append("JOIN ayahs a ON a.surah_id = i.surah_id AND a.ayah_number = i.ayah_number ")
           .append("JOIN surahs s ON s.id = a.surah_id ")
           .append("WHERE i.irab_plain LIKE ? ");
        args.add(likeArg);
        if (surahId > 0) {
            sql.append("AND i.surah_id = ? ");
            args.add(String.valueOf(surahId));
        }
        sql.append("ORDER BY a.id ASC LIMIT ?");
        args.add(String.valueOf(limit));
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                IrabItem item = new IrabItem();
                item.surahId = c.getInt(0);
                item.surahName = c.getString(1);
                item.ayahNumber = c.getInt(2);
                item.page = c.getInt(3);
                item.juz = c.getInt(4);
                item.textUthmani = c.getString(5);
                item.irabText = c.getString(6);
                list.add(item);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public AyahItem getAyahBySurahAndNumber(int surahId, int ayahNumber) {
        if (!ensureReady()) return null;
        String sql = "SELECT a.id, a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.hizb_quarter, a.text_uthmani, a.text_html " +
                     "FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                     "WHERE a.surah_id = ? AND a.ayah_number = ? LIMIT 1";
        try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(surahId), String.valueOf(ayahNumber)})) {
            if (c.moveToFirst()) {
                AyahItem item = new AyahItem();
                item.id = c.getInt(0);
                item.surahId = c.getInt(1);
                item.surahName = c.getString(2);
                item.ayahNumber = c.getInt(3);
                item.page = c.getInt(4);
                item.juz = c.getInt(5);
                item.hizbQuarter = c.getInt(6);
                item.textUthmani = c.getString(7);
                item.textHtml = c.getString(8);
                return item;
            }
        }
        return null;
    }

    private void appendRuleFilter(StringBuilder sql, List<String> args, String colName, String ruleFilter) {
        if (ruleFilter == null || "ALL".equals(ruleFilter)) {
            return;
        }
        if (FILTER_TAFKHEEM_GROUP.equals(ruleFilter)) {
            sql.append("AND ").append(colName).append(" IN ").append(TAFKHEEM_SQL_IN).append(" ");
        } else if (FILTER_MADD_GROUP.equals(ruleFilter)) {
            sql.append("AND ").append(colName).append(" IN ").append(MADD_SQL_IN).append(" ");
        } else if (FILTER_QALQALAH_GROUP.equals(ruleFilter)) {
            sql.append("AND ").append(colName).append(" IN ").append(QALQALAH_SQL_IN).append(" ");
        } else {
            sql.append("AND ").append(colName).append(" = ? ");
            args.add(ruleFilter);
        }
    }

    private void appendSubTypeFilter(StringBuilder sql, List<String> args, String colName, String subTypeFilter) {
        if (subTypeFilter == null || SUBTYPE_ALL.equals(subTypeFilter) || subTypeFilter.isEmpty()) {
            return;
        }
        if (SUBTYPE_NOON_ALL.equals(subTypeFilter)) {
            sql.append("AND ").append(colName).append(" IN ('noon_word','noon_two_words') ");
        } else if (SUBTYPE_RAA_WAQF_ALL.equals(subTypeFilter)) {
            sql.append("AND ").append(colName).append(" IN ('raa_taf_2_waqf','raa_taf_3','raa_tar_2_waqf','raa_tar_3','raa_tar_4','raa_wajhan_waqf') ");
        } else if ("raa_taf_2".equals(subTypeFilter)) {
            sql.append("AND ").append(colName).append(" IN ('raa_taf_2','raa_taf_2_waqf') ");
        } else if ("raa_tar_2".equals(subTypeFilter)) {
            sql.append("AND ").append(colName).append(" IN ('raa_tar_2','raa_tar_2_waqf') ");
        } else {
            sql.append("AND ").append(colName).append(" = ? ");
            args.add(subTypeFilter);
        }
    }

    private void appendAdvancedWhere(StringBuilder sql, List<String> args,
                                     int surahId, int ayahFrom, int ayahTo,
                                     String categoryCode, String ruleCode, String subTypeFilter) {
        if (surahId > 0) {
            sql.append("AND m.surah_id = ? ");
            args.add(String.valueOf(surahId));
            if (ayahFrom > 0) {
                sql.append("AND m.ayah_number >= ? ");
                args.add(String.valueOf(ayahFrom));
            }
            if (ayahTo > 0) {
                sql.append("AND m.ayah_number <= ? ");
                args.add(String.valueOf(ayahTo));
            }
        }

        if (ruleCode != null && !"ALL".equals(ruleCode)) {
            appendRuleFilter(sql, args, "m.rule_code", ruleCode);
        } else if (categoryCode != null && !QUIZ_TOPIC_ALL.equals(categoryCode)) {
            List<String> catRules = getRuleCodesForQuizTopic(categoryCode);
            if (!catRules.isEmpty()) {
                sql.append("AND m.rule_code IN (");
                for (int i = 0; i < catRules.size(); i++) {
                    if (i > 0) sql.append(",");
                    sql.append("?");
                    args.add(catRules.get(i));
                }
                sql.append(") ");
            }
        }

        appendSubTypeFilter(sql, args, "m.sub_type", subTypeFilter);
    }

    public List<TajweedMatch> queryAdvancedMatches(int surahId, int ayahFrom, int ayahTo,
                                                   String categoryCode, String ruleCode,
                                                   String subTypeFilter, int limit) {
        List<TajweedMatch> list = new ArrayList<>();
        if (!ensureReady()) return list;

        StringBuilder sql = new StringBuilder(
                "SELECT m.id, m.surah_id, s.name_ar, m.ayah_number, m.page, m.rule_code, " +
                "r.name_ar, r.color_hex, m.sub_type, m.sub_label, m.matched_text, m.target_letters, " +
                "CASE WHEN m.note != '' THEN m.note ELSE r.description END, a.text_uthmani " +
                "FROM tajweed_matches m " +
                "JOIN ayahs a ON a.id = m.ayah_id " +
                "JOIN surahs s ON s.id = m.surah_id " +
                "JOIN rules r ON r.code = m.rule_code " +
                "WHERE 1=1 ");
        List<String> args = new ArrayList<>();
        appendAdvancedWhere(sql, args, surahId, ayahFrom, ayahTo, categoryCode, ruleCode, subTypeFilter);
        sql.append("ORDER BY m.surah_id ASC, m.ayah_number ASC, m.id ASC ");
        if (limit > 0) {
            sql.append("LIMIT ").append(limit);
        }

        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                list.add(readMatchWithAyah(c));
            }
        }
        return list;
    }

    public AdvancedStats getAdvancedStats(int surahId, int ayahFrom, int ayahTo,
                                          String categoryCode, String ruleCode,
                                          String subTypeFilter) {
        AdvancedStats stats = new AdvancedStats();
        if (!ensureReady()) return stats;

        StringBuilder sql = new StringBuilder(
                "SELECT r.name_ar, COUNT(*) " +
                "FROM tajweed_matches m JOIN rules r ON r.code = m.rule_code WHERE 1=1 ");
        List<String> args = new ArrayList<>();
        appendAdvancedWhere(sql, args, surahId, ayahFrom, ayahTo, categoryCode, ruleCode, subTypeFilter);
        sql.append("GROUP BY m.rule_code ORDER BY COUNT(*) DESC");

        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                String rName = c.getString(0);
                int cnt = c.getInt(1);
                stats.ruleCounts.put(rName, cnt);
                stats.totalMatches += cnt;
            }
        }

        StringBuilder ntSql = new StringBuilder(
                "SELECT m.sub_type, COUNT(*) FROM tajweed_matches m WHERE m.sub_type IN ('noon_word','noon_two_words','tanween') ");
        List<String> ntArgs = new ArrayList<>();
        appendAdvancedWhere(ntSql, ntArgs, surahId, ayahFrom, ayahTo, categoryCode, ruleCode, subTypeFilter);
        ntSql.append("GROUP BY m.sub_type");

        try (Cursor c = db.rawQuery(ntSql.toString(), ntArgs.toArray(new String[0]))) {
            while (c.moveToNext()) {
                String st = c.getString(0);
                int cnt = c.getInt(1);
                if ("tanween".equals(st)) stats.tanweenCount += cnt;
                else stats.noonCount += cnt;
            }
        }
        return stats;
    }

    public List<TajweedMatch> getMatchesByPage(int page, String ruleFilter) {
        List<TajweedMatch> list = new ArrayList<>();
        if (!ensureReady()) return list;

        StringBuilder sql = new StringBuilder(
                "SELECT m.id, m.surah_id, s.name_ar, m.ayah_number, m.page, m.rule_code, " +
                "r.name_ar, r.color_hex, m.sub_type, m.sub_label, m.matched_text, m.target_letters, " +
                "CASE WHEN m.note != '' THEN m.note ELSE r.description END " +
                "FROM tajweed_matches m " +
                "JOIN surahs s ON s.id = m.surah_id " +
                "JOIN rules r ON r.code = m.rule_code " +
                "WHERE m.page = ? ");
        List<String> args = new ArrayList<>();
        args.add(String.valueOf(page));

        if ("ALL".equals(ruleFilter)) {
            sql.append("AND r.default_visible = 1 ");
        } else {
            appendRuleFilter(sql, args, "m.rule_code", ruleFilter);
        }
        sql.append("ORDER BY m.id ASC");

        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                list.add(readMatch(c));
            }
        }
        return list;
    }

    public TajweedMatch getMatchById(int matchId) {
        if (!ensureReady()) return null;
        String sql = "SELECT m.id, m.surah_id, s.name_ar, m.ayah_number, m.page, m.rule_code, " +
                     "r.name_ar, r.color_hex, m.sub_type, m.sub_label, m.matched_text, m.target_letters, " +
                     "CASE WHEN m.note != '' THEN m.note ELSE r.description END, a.text_uthmani " +
                     "FROM tajweed_matches m " +
                     "JOIN ayahs a ON a.id = m.ayah_id " +
                     "JOIN surahs s ON s.id = m.surah_id " +
                     "JOIN rules r ON r.code = m.rule_code " +
                     "WHERE m.id = ? LIMIT 1";
        try (Cursor c = db.rawQuery(sql, new String[]{String.valueOf(matchId)})) {
            if (c.moveToFirst()) {
                return readMatchWithAyah(c);
            }
        }
        return null;
    }

    public List<AyahItem> getAyahsForExtraction(int surahId, int ayahNumber, String ruleCode) {
        return getAyahsForExtraction(surahId, ayahNumber, ruleCode, SUBTYPE_ALL);
    }

    public List<AyahItem> getAyahsForExtraction(int surahId, int ayahNumber, String ruleCode, String subTypeFilter) {
        List<AyahItem> list = new ArrayList<>();
        if (!ensureReady()) return list;

        StringBuilder sql = new StringBuilder(
                "SELECT DISTINCT a.id, a.surah_id, s.name_ar, a.ayah_number, a.page, a.juz, a.text_uthmani, a.text_html " +
                "FROM ayahs a JOIN surahs s ON s.id = a.surah_id " +
                "JOIN tajweed_matches m ON m.ayah_id = a.id WHERE 1=1 ");
        List<String> args = new ArrayList<>();
        if (surahId > 0) {
            sql.append("AND a.surah_id = ? ");
            args.add(String.valueOf(surahId));
        }
        if (ayahNumber > 0) {
            sql.append("AND a.ayah_number = ? ");
            args.add(String.valueOf(ayahNumber));
        }
        appendRuleFilter(sql, args, "m.rule_code", ruleCode);
        appendSubTypeFilter(sql, args, "m.sub_type", subTypeFilter);
        sql.append("ORDER BY a.id ASC LIMIT 120");

        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                AyahItem item = new AyahItem();
                item.id = c.getInt(0);
                item.surahId = c.getInt(1);
                item.surahName = c.getString(2);
                item.ayahNumber = c.getInt(3);
                item.page = c.getInt(4);
                item.juz = c.getInt(5);
                item.textUthmani = c.getString(6);
                item.textHtml = c.getString(7);
                list.add(item);
            }
        }
        return list;
    }

    public List<TajweedMatch> getMatchesForAyah(int ayahId, String ruleCode) {
        return getMatchesForAyah(ayahId, ruleCode, SUBTYPE_ALL);
    }

    public List<TajweedMatch> getMatchesForAyah(int ayahId, String ruleCode, String subTypeFilter) {
        List<TajweedMatch> list = new ArrayList<>();
        if (!ensureReady()) return list;
        StringBuilder sql = new StringBuilder(
                "SELECT m.id, m.surah_id, s.name_ar, m.ayah_number, m.page, m.rule_code, " +
                "r.name_ar, r.color_hex, m.sub_type, m.sub_label, m.matched_text, m.target_letters, " +
                "CASE WHEN m.note != '' THEN m.note ELSE r.description END " +
                "FROM tajweed_matches m " +
                "JOIN surahs s ON s.id = m.surah_id " +
                "JOIN rules r ON r.code = m.rule_code " +
                "WHERE m.ayah_id = ? ");
        List<String> args = new ArrayList<>();
        args.add(String.valueOf(ayahId));
        appendRuleFilter(sql, args, "m.rule_code", ruleCode);
        appendSubTypeFilter(sql, args, "m.sub_type", subTypeFilter);
        sql.append("ORDER BY m.id ASC");

        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                list.add(readMatch(c));
            }
        }
        return list;
    }

    public int countMatchesForExtraction(int surahId, int ayahNumber, String ruleCode) {
        return countMatchesForExtraction(surahId, ayahNumber, ruleCode, SUBTYPE_ALL);
    }

    public int countMatchesForExtraction(int surahId, int ayahNumber, String ruleCode, String subTypeFilter) {
        if (!ensureReady()) return 0;
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM tajweed_matches WHERE 1=1 ");
        List<String> args = new ArrayList<>();
        if (surahId > 0) {
            sql.append("AND surah_id = ? ");
            args.add(String.valueOf(surahId));
        }
        if (ayahNumber > 0) {
            sql.append("AND ayah_number = ? ");
            args.add(String.valueOf(ayahNumber));
        }
        appendRuleFilter(sql, args, "rule_code", ruleCode);
        appendSubTypeFilter(sql, args, "sub_type", subTypeFilter);
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    private TajweedMatch readMatch(Cursor c) {
        TajweedMatch m = new TajweedMatch();
        m.id = c.getInt(0);
        m.surahId = c.getInt(1);
        m.surahName = c.getString(2);
        m.ayahNumber = c.getInt(3);
        m.page = c.getInt(4);
        m.ruleCode = c.getString(5);
        m.ruleName = c.getString(6);
        m.colorHex = c.getString(7);
        m.subType = c.getString(8);
        m.subLabel = c.getString(9);
        m.matchedText = c.getString(10);
        m.targetLetters = c.getString(11);
        m.explanation = c.getString(12);
        return m;
    }

    private TajweedMatch readMatchWithAyah(Cursor c) {
        TajweedMatch m = readMatch(c);
        m.ayahText = c.getString(13);
        return m;
    }
}
