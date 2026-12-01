package com.mishkat.tajweed;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class MushafFragment extends Fragment {

    private FrameLayout rootContainer;
    private MaterialButton btnSurahPicker, btnPageJump, btnPrevPage, btnNextPage, btnPageTajweedSheet;
    private MaterialButton btnRulePrevMatch, btnRuleNextMatch, btnExitFullscreen;
    private ImageButton btnSearchQuran, btnDisplaySettings, btnMushafTools;
    private LinearLayout mushafTopControls, mushafBottomControls, ruleNavBar, loadingBox;
    private HorizontalScrollView scrollRuleChips;
    private TextView tvRuleNavStatus, tvStatus;
    private ChipGroup chipGroupRules;
    private WebView webViewMushaf;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicInteger pageRequestSeq = new AtomicInteger(0);
    private MushafDatabaseHelper dbHelper;
    private List<MushafDatabaseHelper.SurahInfo> surahs = new ArrayList<>();
    private List<MushafDatabaseHelper.JuzInfo> juzList = new ArrayList<>();
    private Map<String, MushafDatabaseHelper.RuleInfo> rulesMap;
    private List<MushafDatabaseHelper.TajweedMatch> currentPageMatches = new ArrayList<>();
    private boolean dbInitialized = false;

    private int currentPage = 1;
    private int currentSurahId = 1;
    private String currentSurahName = "سورة الفاتحة";
    private String currentPageSurahsSummary = "سورة الفاتحة";
    private int currentJuz = 1;
    private int currentHizb = 1;
    private int fontSizePx = 25;
    private String currentTheme = "paper";
    private boolean colorsEnabled = true;
    private boolean keepScreenOn = true;
    private boolean ruleStripVisible = true;
    private boolean isFullScreen = false;
    private String selectedRuleFilter = "ALL";
    private int activeRuleMatchCursor = 0;
    private int lastPageDirection = 0; // +1 next, -1 prev, 0 direct

    private int pendingHighlightSurahId = -1;
    private int pendingHighlightAyahNum = -1;
    private int pendingHighlightMatchId = -1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_mushaf, container, false);
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        rootContainer = view.findViewById(R.id.mushafRootContainer);
        mushafTopControls = view.findViewById(R.id.mushafTopControls);
        mushafBottomControls = view.findViewById(R.id.mushafBottomControls);
        btnSurahPicker = view.findViewById(R.id.btnSurahPicker);
        btnPageJump = view.findViewById(R.id.btnPageJump);
        btnSearchQuran = view.findViewById(R.id.btnSearchQuran);
        btnDisplaySettings = view.findViewById(R.id.btnDisplaySettings);
        btnMushafTools = view.findViewById(R.id.btnMushafTools);
        btnExitFullscreen = view.findViewById(R.id.btnExitFullscreen);
        btnPrevPage = view.findViewById(R.id.btnPrevPage);
        btnNextPage = view.findViewById(R.id.btnNextPage);
        btnPageTajweedSheet = view.findViewById(R.id.btnPageTajweedSheet);
        scrollRuleChips = view.findViewById(R.id.scrollMushafRuleChips);
        ruleNavBar = view.findViewById(R.id.ruleNavBar);
        tvRuleNavStatus = view.findViewById(R.id.tvRuleNavStatus);
        btnRulePrevMatch = view.findViewById(R.id.btnRulePrevMatch);
        btnRuleNextMatch = view.findViewById(R.id.btnRuleNextMatch);
        chipGroupRules = view.findViewById(R.id.chipGroupMushafRules);
        loadingBox = view.findViewById(R.id.mushafLoadingBox);
        tvStatus = view.findViewById(R.id.tvMushafStatus);
        webViewMushaf = view.findViewById(R.id.webViewMushaf);

        fontSizePx = CurriculumRepository.getMushafFontSize(requireContext());
        currentTheme = CurriculumRepository.getMushafTheme(requireContext());
        colorsEnabled = CurriculumRepository.isMushafColorsEnabled(requireContext());
        keepScreenOn = CurriculumRepository.isKeepScreenOn(requireContext());
        ruleStripVisible = CurriculumRepository.isMushafRuleStripVisible(requireContext());
        currentPage = CurriculumRepository.getLastMushafPage(requireContext());

        scrollRuleChips.setVisibility(ruleStripVisible ? View.VISIBLE : View.GONE);

        if (getArguments() != null) {
            int argPage = getArguments().getInt(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, -1);
            if (argPage > 0) {
                currentPage = argPage;
            }
            pendingHighlightSurahId = getArguments().getInt(MainActivity.EXTRA_HIGHLIGHT_SURAH_ID, -1);
            pendingHighlightAyahNum = getArguments().getInt(MainActivity.EXTRA_HIGHLIGHT_AYAH_NUM, -1);
        }

        WebSettings ws = webViewMushaf.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDefaultTextEncodingName("utf-8");
        webViewMushaf.addJavascriptInterface(new MushafJsBridge(), "MushafBridge");
        webViewMushaf.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (pendingHighlightSurahId > 0 && pendingHighlightAyahNum > 0) {
                    int s = pendingHighlightSurahId;
                    int a = pendingHighlightAyahNum;
                    pendingHighlightSurahId = -1;
                    pendingHighlightAyahNum = -1;
                    view.evaluateJavascript("if(window.highlightAyah){highlightAyah(" + s + "," + a + ");}", null);
                } else if (pendingHighlightMatchId > 0) {
                    int mid = pendingHighlightMatchId;
                    pendingHighlightMatchId = -1;
                    view.evaluateJavascript("if(window.highlightMatch){highlightMatch(" + mid + ");}", null);
                } else if (!"ALL".equals(selectedRuleFilter) && !currentPageMatches.isEmpty()) {
                    activeRuleMatchCursor = 0;
                    spotlightCurrentRuleCursor();
                }
            }
        });

        dbHelper = MushafDatabaseHelper.getInstance(requireContext());

        btnSurahPicker.setOnClickListener(v -> showSearchableIndexSheet());
        btnPageJump.setOnClickListener(v -> showPageJumpSheet());
        btnSearchQuran.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), QuranSearchActivity.class)));
        btnDisplaySettings.setOnClickListener(v -> showDisplaySettingsSheet());
        btnMushafTools.setOnClickListener(v -> showMushafToolsSheet());
        btnExitFullscreen.setOnClickListener(v -> setFullScreenMode(false));

        btnPrevPage.setOnClickListener(v -> {
            if (currentPage > 1) {
                lastPageDirection = -1;
                loadPage(currentPage - 1);
            }
        });
        btnNextPage.setOnClickListener(v -> {
            if (currentPage < 604) {
                lastPageDirection = 1;
                loadPage(currentPage + 1);
            }
        });
        btnPageTajweedSheet.setOnClickListener(v -> showPageTajweedBottomSheet());

        btnRulePrevMatch.setOnClickListener(v -> {
            if (currentPageMatches.isEmpty()) return;
            activeRuleMatchCursor = (activeRuleMatchCursor - 1 + currentPageMatches.size()) % currentPageMatches.size();
            spotlightCurrentRuleCursor();
        });
        btnRuleNextMatch.setOnClickListener(v -> {
            if (currentPageMatches.isEmpty()) return;
            activeRuleMatchCursor = (activeRuleMatchCursor + 1) % currentPageMatches.size();
            spotlightCurrentRuleCursor();
        });

        CurriculumRepository.applyUiFontRecursively(requireContext(), view);
        applyMushafChromeTheme();
        applyKeepScreenOnFlag();
        initializeDatabase();
    }

    public void navigateToPage(int page, int highlightSurahId, int highlightAyahNum) {
        this.pendingHighlightSurahId = highlightSurahId;
        this.pendingHighlightAyahNum = highlightAyahNum;
        this.lastPageDirection = 0;
        if (dbInitialized && isAdded()) {
            loadPage(page);
        } else {
            this.currentPage = Math.max(1, Math.min(604, page));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        syncExternalPreferences();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            clearKeepScreenOnFlag();
            if (isFullScreen) setFullScreenMode(false);
        } else {
            syncExternalPreferences();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        clearKeepScreenOnFlag();
    }

    private void syncExternalPreferences() {
        if (!isAdded()) return;
        keepScreenOn = CurriculumRepository.isKeepScreenOn(requireContext());
        applyKeepScreenOnFlag();
        String latestTheme = CurriculumRepository.getMushafTheme(requireContext());
        if (!latestTheme.equals(currentTheme)) {
            currentTheme = latestTheme;
            applyMushafChromeTheme();
            if (webViewMushaf != null) {
                webViewMushaf.evaluateJavascript("if(window.setTheme){setTheme('" + currentTheme + "');}", null);
            }
        }
    }

    private void applyKeepScreenOnFlag() {
        if (getActivity() == null) return;
        if (keepScreenOn && !isHidden()) {
            getActivity().getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void clearKeepScreenOnFlag() {
        if (getActivity() != null) {
            getActivity().getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    public boolean exitFullScreenIfActive() {
        if (isFullScreen) {
            setFullScreenMode(false);
            return true;
        }
        return false;
    }

    private void setFullScreenMode(boolean fullScreen) {
        isFullScreen = fullScreen;
        if (mushafTopControls != null) mushafTopControls.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
        if (mushafBottomControls != null) mushafBottomControls.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
        if (btnExitFullscreen != null) {
            btnExitFullscreen.setText("ص " + currentPage + " • " + shortSurahName(currentSurahName) + " • إظهار القوائم");
            btnExitFullscreen.setVisibility(fullScreen ? View.VISIBLE : View.GONE);
        }
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).setFullScreenChromeVisible(!fullScreen);
        }
        if (getActivity() != null) {
            Window window = getActivity().getWindow();
            WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (fullScreen) {
                    controller.hide(WindowInsetsCompat.Type.systemBars());
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars());
                }
            }
        }
    }

    private void applyMushafChromeTheme() {
        int bgRoot, bgBar, tintIcon, btnText, strokeColor;
        if ("dark".equals(currentTheme)) {
            bgRoot = Color.parseColor("#121816");
            bgBar = Color.parseColor("#17221E");
            tintIcon = Color.parseColor("#5EEAD4");
            btnText = Color.parseColor("#E6F1ED");
            strokeColor = Color.parseColor("#2A3C36");
        } else if ("light".equals(currentTheme)) {
            bgRoot = Color.WHITE;
            bgBar = Color.WHITE;
            tintIcon = Color.parseColor("#0F5C4A");
            btnText = Color.parseColor("#111827");
            strokeColor = Color.parseColor("#D1D5DB");
        } else {
            bgRoot = Color.parseColor("#FFFDF7");
            bgBar = Color.parseColor("#FAF4E6");
            tintIcon = Color.parseColor("#0F5C4A");
            btnText = Color.parseColor("#0A4134");
            strokeColor = Color.parseColor("#DFD3B8");
        }

        if (rootContainer != null) rootContainer.setBackgroundColor(bgRoot);
        if (webViewMushaf != null) webViewMushaf.setBackgroundColor(bgRoot);
        if (mushafTopControls != null) mushafTopControls.setBackgroundColor(bgBar);
        if (mushafBottomControls != null) mushafBottomControls.setBackgroundColor(bgBar);

        ColorStateList iconTintList = ColorStateList.valueOf(tintIcon);
        if (btnSearchQuran != null) btnSearchQuran.setImageTintList(iconTintList);
        if (btnDisplaySettings != null) btnDisplaySettings.setImageTintList(iconTintList);
        if (btnMushafTools != null) btnMushafTools.setImageTintList(iconTintList);

        ColorStateList strokeList = ColorStateList.valueOf(strokeColor);
        if (btnPageJump != null) {
            btnPageJump.setTextColor(btnText);
            btnPageJump.setStrokeColor(strokeList);
        }
        if (btnPrevPage != null) {
            btnPrevPage.setTextColor(btnText);
            btnPrevPage.setStrokeColor(strokeList);
        }
        if (btnNextPage != null) {
            btnNextPage.setTextColor(btnText);
            btnNextPage.setStrokeColor(strokeList);
        }
        if (btnSurahPicker != null) {
            btnSurahPicker.setTextColor(btnText);
            btnSurahPicker.setIconTint(iconTintList);
            int pillBg = "dark".equals(currentTheme) ? Color.parseColor("#1F352E") : Color.parseColor("#E6F4F0");
            btnSurahPicker.setBackgroundTintList(ColorStateList.valueOf(pillBg));
        }
    }

    private void initializeDatabase() {
        loadingBox.setVisibility(View.VISIBLE);
        webViewMushaf.setVisibility(View.GONE);
        tvStatus.setText("جاري تهيئة المصحف المبين (604 صفحات)...");

        executor.execute(() -> {
            boolean ready = dbHelper.ensureReady();
            if (ready) {
                surahs = dbHelper.getAllSurahs();
                juzList = dbHelper.getJuzIndex();
                rulesMap = dbHelper.getRulesMap();
            }
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!ready) {
                    tvStatus.setText("ملف قاعدة بيانات المصحف (quran_tajweed.db) غير مدمج بعد.\nارفع المشروع إلى GitHub ليقوم سير العمل build-apk.yml ببنائه تلقائياً.");
                    return;
                }
                dbInitialized = true;
                loadingBox.setVisibility(View.GONE);
                webViewMushaf.setVisibility(View.VISIBLE);
                setupRuleChips();
                loadPage(currentPage);
            });
        });
    }

    private void setupRuleChips() {
        chipGroupRules.removeAllViews();
        if (rulesMap == null) return;

        addFilterChip("ALL", "المصحف المبين (الكل)");
        addFilterChip(MushafDatabaseHelper.FILTER_MADD_GROUP, "أحكام المدود (الكل)");
        addFilterChip(MushafDatabaseHelper.FILTER_QALQALAH_GROUP, "القلقلة (صغرى وكبرى)");
        addFilterChip(MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP, "التفخيم والترقيق (الألف والراء والجلالة)");
        for (MushafDatabaseHelper.RuleInfo r : rulesMap.values()) {
            addFilterChip(r.code, r.nameAr);
        }
    }

    private void addFilterChip(String code, String label) {
        Chip chip = new Chip(requireContext());
        chip.setText(label);
        chip.setTag(code);
        chip.setCheckable(true);
        chip.setChecked(code.equals(selectedRuleFilter));
        Typeface uiFont = CurriculumRepository.getUiArabicTypeface(requireContext());
        if (uiFont != null) chip.setTypeface(uiFont);
        chip.setOnClickListener(v -> {
            selectedRuleFilter = code;
            lastPageDirection = 0;
            if (!colorsEnabled) {
                colorsEnabled = true;
                CurriculumRepository.saveMushafColorsEnabled(requireContext(), true);
            }
            loadPage(currentPage);
        });
        chipGroupRules.addView(chip);
    }

    private void selectRuleFilterProgrammatically(String code) {
        selectedRuleFilter = code;
        lastPageDirection = 0;
        if (!colorsEnabled) {
            colorsEnabled = true;
            CurriculumRepository.saveMushafColorsEnabled(requireContext(), true);
        }
        if (!ruleStripVisible) {
            ruleStripVisible = true;
            CurriculumRepository.saveMushafRuleStripVisible(requireContext(), true);
            scrollRuleChips.setVisibility(View.VISIBLE);
        }
        for (int i = 0; i < chipGroupRules.getChildCount(); i++) {
            View child = chipGroupRules.getChildAt(i);
            if (child instanceof Chip && code.equals(child.getTag())) {
                ((Chip) child).setChecked(true);
                break;
            }
        }
        loadPage(currentPage);
    }

    private void loadPage(int page) {
        currentPage = Math.max(1, Math.min(604, page));
        final int requestSeq = pageRequestSeq.incrementAndGet();
        final int animDir = lastPageDirection;
        lastPageDirection = 0;

        CurriculumRepository.saveLastMushafPage(requireContext(), currentPage);
        btnPageJump.setText("ص " + currentPage);
        btnPrevPage.setEnabled(currentPage > 1);
        btnNextPage.setEnabled(currentPage < 604);

        executor.execute(() -> {
            List<MushafDatabaseHelper.AyahItem> ayahs = dbHelper.getAyahsByPage(currentPage);
            List<MushafDatabaseHelper.TajweedMatch> matches = dbHelper.getMatchesByPage(currentPage, selectedRuleFilter);

            if (requestSeq != pageRequestSeq.get()) return; // Stale request discarded
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (requestSeq != pageRequestSeq.get() || !isAdded()) return;
                currentPageMatches = matches;
                activeRuleMatchCursor = 0;
                if (!ayahs.isEmpty()) {
                    MushafDatabaseHelper.AyahItem first = ayahs.get(0);
                    currentSurahId = first.surahId;
                    currentSurahName = first.surahName;
                    currentJuz = first.juz;
                    currentHizb = Math.max(1, ((Math.max(1, first.hizbQuarter) - 1) / 4) + 1);
                    currentPageSurahsSummary = buildUniqueSurahsLabel(ayahs);
                    CurriculumRepository.saveLastMushafSurahName(requireContext(), currentSurahName);
                    btnSurahPicker.setText(currentPageSurahsSummary + " • ج" + CurriculumRepository.toArabicDigits(currentJuz));
                    if (isFullScreen && btnExitFullscreen != null) {
                        btnExitFullscreen.setText("ص " + currentPage + " • " + shortSurahName(currentSurahName) + " • إظهار القوائم");
                    }
                }
                btnPageTajweedSheet.setText("بيان التجويد (" + matches.size() + ")");
                updateRuleNavigatorBar();
                renderMushafPageHtml(ayahs, animDir);
            });
        });
    }

    private String buildUniqueSurahsLabel(List<MushafDatabaseHelper.AyahItem> ayahs) {
        Set<String> names = new LinkedHashSet<>();
        for (MushafDatabaseHelper.AyahItem a : ayahs) {
            if (a.surahName != null && !a.surahName.isEmpty()) {
                names.add(a.surahName);
            }
        }
        if (names.size() <= 1) {
            return names.isEmpty() ? currentSurahName : names.iterator().next();
        }
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (String n : names) {
            if (count >= 2) {
                sb.append(" +").append(names.size() - 2);
                break;
            }
            if (count > 0) sb.append(" • ");
            sb.append(shortSurahName(n));
            count++;
        }
        return sb.toString();
    }

    private String shortSurahName(String s) {
        if (s == null) return "";
        return s.replace("سورة ", "").replace("سُورَةُ ", "").trim();
    }

    private void updateRuleNavigatorBar() {
        if ("ALL".equals(selectedRuleFilter) || currentPageMatches.isEmpty()) {
            ruleNavBar.setVisibility(View.GONE);
            return;
        }
        ruleNavBar.setVisibility(View.VISIBLE);
        String rName;
        if (MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(selectedRuleFilter)) {
            rName = "الألف والراء ولفظ الجلالة";
        } else if (MushafDatabaseHelper.FILTER_MADD_GROUP.equals(selectedRuleFilter)) {
            rName = "أحكام المدود";
        } else if (MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(selectedRuleFilter)) {
            rName = "القلقلة (صغرى وكبرى)";
        } else {
            MushafDatabaseHelper.RuleInfo r = rulesMap != null ? rulesMap.get(selectedRuleFilter) : null;
            rName = r != null ? r.nameAr : selectedRuleFilter;
        }
        tvRuleNavStatus.setText(rName + ": موضع " + (activeRuleMatchCursor + 1) + " من " + currentPageMatches.size());
    }

    private void spotlightCurrentRuleCursor() {
        if (currentPageMatches.isEmpty() || webViewMushaf == null) return;
        if (activeRuleMatchCursor < 0 || activeRuleMatchCursor >= currentPageMatches.size()) {
            activeRuleMatchCursor = 0;
        }
        updateRuleNavigatorBar();
        int mid = currentPageMatches.get(activeRuleMatchCursor).id;
        webViewMushaf.evaluateJavascript("if(window.highlightMatch){highlightMatch(" + mid + ");}", null);
    }

    private String darkFriendlyColor(String hex) {
        if ("#991B1B".equalsIgnoreCase(hex)) return "#F87171";
        if ("#DC2626".equalsIgnoreCase(hex)) return "#FB7185";
        if ("#EA580C".equalsIgnoreCase(hex)) return "#FB923C";
        if ("#E11D48".equalsIgnoreCase(hex)) return "#FB7185";
        if ("#F59E0B".equalsIgnoreCase(hex) || "#D97706".equalsIgnoreCase(hex)) return "#FBBF24";
        if ("#B45309".equalsIgnoreCase(hex) || "#A16207".equalsIgnoreCase(hex) || "#CA8A04".equalsIgnoreCase(hex)) return "#FCD34D";
        if ("#9333EA".equalsIgnoreCase(hex)) return "#C084FC";
        if ("#15803D".equalsIgnoreCase(hex) || "#047857".equalsIgnoreCase(hex)) return "#4ADE80";
        if ("#16A34A".equalsIgnoreCase(hex) || "#059669".equalsIgnoreCase(hex)) return "#34D399";
        if ("#0D9488".equalsIgnoreCase(hex) || "#0F766E".equalsIgnoreCase(hex) || "#0E7490".equalsIgnoreCase(hex)) return "#2DD4BF";
        if ("#0EA5E9".equalsIgnoreCase(hex)) return "#38BDF8";
        if ("#1D4ED8".equalsIgnoreCase(hex)) return "#818CF8";
        if ("#0284C7".equalsIgnoreCase(hex) || "#2563EB".equalsIgnoreCase(hex)) return "#60A5FA";
        if ("#1E3A8A".equalsIgnoreCase(hex)) return "#93C5FD";
        if ("#0369A1".equalsIgnoreCase(hex)) return "#38BDF8";
        if ("#7C2D12".equalsIgnoreCase(hex) || "#9A3412".equalsIgnoreCase(hex)) return "#FDBA74";
        if ("#0891B2".equalsIgnoreCase(hex)) return "#22D3EE";
        if ("#7E22CE".equalsIgnoreCase(hex)) return "#D8B4FE";
        if ("#7C3AED".equalsIgnoreCase(hex)) return "#C084FC";
        if ("#64748B".equalsIgnoreCase(hex) || "#475569".equalsIgnoreCase(hex) || "#6B7280".equalsIgnoreCase(hex)) return "#94A3B8";
        return hex;
    }

    private void renderMushafPageHtml(List<MushafDatabaseHelper.AyahItem> ayahs, int animDir) {
        applyMushafChromeTheme();
        String fontCss = CurriculumRepository.hasCustomQuranFont(requireContext())
                ? "@font-face { font-family: 'Uthmanic'; src: url('file:///android_asset/fonts/uthmanic.ttf'); }"
                : "";
        String uiFontCss = CurriculumRepository.hasCustomUiFont(requireContext())
                ? "@font-face { font-family: 'ArabicUI'; src: url('file:///android_asset/fonts/ui_arabic.ttf'); }"
                : "";

        // Note: Avoid text-decoration:underline on single Arabic letters so cursive ligatures never break!
        StringBuilder ruleCssLight = new StringBuilder();
        StringBuilder ruleCssDark = new StringBuilder();
        if (rulesMap != null) {
            for (MushafDatabaseHelper.RuleInfo r : rulesMap.values()) {
                String dHex = darkFriendlyColor(r.colorHex);
                if ("ALL".equals(selectedRuleFilter)) {
                    if (r.defaultVisible) {
                        ruleCssLight.append("body:not(.colors-off) .r_").append(r.code).append("{color:").append(r.colorHex).append(";}");
                        ruleCssDark.append("body.theme-dark:not(.colors-off) .r_").append(r.code).append("{color:").append(dHex).append(";}");
                    }
                } else if (MushafDatabaseHelper.FILTER_MADD_GROUP.equals(selectedRuleFilter)
                        && MushafDatabaseHelper.isMaddRuleCode(r.code)) {
                    ruleCssLight.append("body:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(r.colorHex)
                            .append(";background-color:rgba(217,119,6,0.16);}");
                    ruleCssDark.append("body.theme-dark:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(dHex)
                            .append(";background-color:rgba(251,191,36,0.20);}");
                } else if (MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(selectedRuleFilter)
                        && MushafDatabaseHelper.isQalqalahRuleCode(r.code)) {
                    String qBgL = "qalqalah_kubra".equals(r.code) ? "rgba(29,78,216,0.16)" : "rgba(14,165,233,0.16)";
                    String qBgD = "qalqalah_kubra".equals(r.code) ? "rgba(129,140,248,0.22)" : "rgba(56,189,248,0.20)";
                    ruleCssLight.append("body:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(r.colorHex)
                            .append(";background-color:").append(qBgL).append(";}");
                    ruleCssDark.append("body.theme-dark:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(dHex)
                            .append(";background-color:").append(qBgD).append(";}");
                } else if (MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(selectedRuleFilter)
                        && MushafDatabaseHelper.isTafkheemRuleCode(r.code)) {
                    String bgLight = r.code.contains("tarqeeq") ? "rgba(8,145,178,0.16)"
                            : (r.code.contains("wajhan") ? "rgba(126,34,206,0.18)" : "rgba(180,83,9,0.16)");
                    String bgDark = r.code.contains("tarqeeq") ? "rgba(34,211,238,0.20)"
                            : (r.code.contains("wajhan") ? "rgba(216,180,254,0.24)" : "rgba(253,186,116,0.20)");
                    ruleCssLight.append("body:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(r.colorHex)
                            .append(";background-color:").append(bgLight).append(";}");
                    ruleCssDark.append("body.theme-dark:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(dHex)
                            .append(";background-color:").append(bgDark).append(";}");
                } else if (selectedRuleFilter.equals(r.code)) {
                    ruleCssLight.append("body:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(r.colorHex)
                            .append(";background-color:rgba(217,119,6,0.20);text-shadow:0 0 1px ").append(r.colorHex).append(";}");
                    ruleCssDark.append("body.theme-dark:not(.colors-off) .r_").append(r.code)
                            .append("{pointer-events:auto;cursor:pointer;color:").append(dHex)
                            .append(";background-color:rgba(251,191,36,0.24);text-shadow:0 0 2px rgba(251,191,36,0.45);}");
                }
            }
        }

        boolean isSpecialOrnamentalPage = (currentPage == 1 || currentPage == 2);
        String bodyClasses = "theme-" + currentTheme
                + (colorsEnabled ? "" : " colors-off")
                + (!"ALL".equals(selectedRuleFilter) ? " filtered-mode" : "")
                + (isSpecialOrnamentalPage ? " special-page" : "");
        String animClass = animDir > 0 ? " anim-next" : (animDir < 0 ? " anim-prev" : "");

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='utf-8'>")
            .append("<meta name='viewport' content='width=device-width, initial-scale=1.0'>")
            .append("<style>")
            .append(fontCss).append(uiFontCss)
            .append("@keyframes slideNext{from{opacity:0.35;transform:translateX(-18px);}to{opacity:1;transform:translateX(0);}}")
            .append("@keyframes slidePrev{from{opacity:0.35;transform:translateX(18px);}to{opacity:1;transform:translateX(0);}}")
            .append(".anim-next{animation:slideNext .22s ease-out;}")
            .append(".anim-prev{animation:slidePrev .22s ease-out;}")
            .append("body{margin:0;padding:10px 12px 34px 12px;transition:background-color .2s,color .2s;-webkit-tap-highlight-color:transparent;}")
            .append("body.theme-paper{background:#FFFDF7;color:#162621;}")
            .append("body.theme-paper .frame{border:1.5px solid #D9C9A3;background:#FFFEFA;box-shadow:inset 0 0 0 3px #F7F1E1;}")
            .append("body.theme-paper .surah-banner{background:#E6F4F0;border:1px solid #0F5C4A;color:#0A4134;}")
            .append("body.theme-paper .basmalah,body.theme-paper .ayah-end{color:#0F5C4A;}")
            .append("body.theme-paper .footer-meta{border-top:1px solid #E8DFC8;color:#526660;}")

            .append("body.theme-light{background:#FFFFFF;color:#111827;}")
            .append("body.theme-light .frame{border:1px solid #E5E7EB;background:#FFFFFF;box-shadow:none;}")
            .append("body.theme-light .surah-banner{background:#F3F4F6;border:1px solid #0F5C4A;color:#0F5C4A;}")
            .append("body.theme-light .basmalah,body.theme-light .ayah-end{color:#0F5C4A;}")
            .append("body.theme-light .footer-meta{border-top:1px solid #E5E7EB;color:#6B7280;}")

            .append("body.theme-dark{background:#121816;color:#E8F1EE;}")
            .append("body.theme-dark .frame{border:1px solid #2A3C36;background:#18221F;box-shadow:none;}")
            .append("body.theme-dark .surah-banner{background:#1F352E;border:1px solid #3B7A68;color:#A7F3D0;}")
            .append("body.theme-dark .basmalah,body.theme-dark .ayah-end{color:#5EEAD4;}")
            .append("body.theme-dark .footer-meta{border-top:1px solid #2A3C36;color:#9CA3AF;}")

            .append(".frame{border-radius:14px;padding:14px 14px 18px 14px;}")
            .append("body.special-page .frame{border:2px solid #C6922E;padding:24px 18px 26px 18px;box-shadow:inset 0 0 0 4px rgba(198,146,46,0.16);}")
            .append("body.special-page .mushaf-text{text-align:center;line-height:2.45;}")
            .append(".surah-banner{text-align:center;border-radius:10px;padding:7px 10px;margin:8px 0 8px 0;font-family:'Uthmanic',serif;font-size:20px;font-weight:bold;}")
            .append(".basmalah{text-align:center;font-family:'Uthmanic',serif;font-size:21px;margin:4px 0 10px 0;}")
            .append(".mushaf-text{font-family:'Uthmanic',serif;font-size:").append(fontSizePx).append("px;line-height:2.25;text-align:justify;word-spacing:2px;}")
            .append(".ayah-end{font-size:0.8em;margin:0 4px;cursor:pointer;padding:0 2px;}")
            .append(".tj{cursor:pointer;}")
            .append("body.filtered-mode .tj{pointer-events:none;cursor:default;}")
            .append("body.colors-off .tj{cursor:default;}")
            .append(".active-hl{background-color:rgba(250,204,21,0.58) !important;text-shadow:0 0 8px rgba(217,119,6,0.55);}")
            .append("body.theme-dark .active-hl{background-color:rgba(250,204,21,0.42) !important;color:#FEF08A !important;}")
            .append(".ayah-hl{background-color:rgba(16,185,129,0.20);}")
            .append("body.theme-dark .ayah-hl{background-color:rgba(52,211,153,0.22);}")
            .append(ruleCssLight)
            .append(ruleCssDark)
            .append(".footer-meta{text-align:center;margin-top:14px;padding-top:10px;font-family:'ArabicUI',sans-serif;font-size:11.5px;line-height:1.6;}")
            .append("</style>")
            .append("<script>")
            .append("function clearHighlights(){var els=document.querySelectorAll('.active-hl,.ayah-hl');for(var i=0;i<els.length;i++){els[i].classList.remove('active-hl');els[i].classList.remove('ayah-hl');}}")
            .append("function highlightMatch(mid){clearHighlights();var el=document.getElementById('m_'+mid);if(el){el.classList.add('active-hl');el.scrollIntoView({behavior:'smooth',block:'center'});}}")
            .append("function highlightAyah(sid,anum){clearHighlights();var el=document.getElementById('ayah_'+sid+'_'+anum);if(el){el.classList.add('ayah-hl');el.scrollIntoView({behavior:'smooth',block:'center'});}}")
            .append("function setFontSize(px){var els=document.querySelectorAll('.mushaf-text');for(var i=0;i<els.length;i++){els[i].style.fontSize=px+'px';}}")
            .append("function setTheme(t){document.body.classList.remove('theme-paper','theme-light','theme-dark');document.body.classList.add('theme-'+t);}")
            .append("function setColorsEnabled(en){if(en){document.body.classList.remove('colors-off');}else{document.body.classList.add('colors-off');}}")
            // Refined swipe (ignores active text selection & vertical scrolls) + double-tap fullscreen
            .append("var _sx=0,_sy=0,_lastTap=0;")
            .append("document.addEventListener('touchstart',function(e){if(e.touches.length===1){_sx=e.touches[0].clientX;_sy=e.touches[0].clientY;}},{passive:true});")
            .append("document.addEventListener('touchend',function(e){if(e.changedTouches.length===1){var sel=window.getSelection?window.getSelection().toString():'';if(sel&&sel.length>0)return;var dx=e.changedTouches[0].clientX-_sx;var dy=e.changedTouches[0].clientY-_sy;if(Math.abs(dx)>70&&Math.abs(dx)>Math.abs(dy)*2.0){if(dx>0){MushafBridge.onSwipe('NEXT');}else{MushafBridge.onSwipe('PREV');}return;}}},{passive:true});")
            .append("document.addEventListener('click',function(e){if(e.target&&e.target.classList&&(e.target.classList.contains('tj')||e.target.classList.contains('ayah-end'))){return;}var now=Date.now();if(now-_lastTap<310){MushafBridge.onToggleFullscreen();_lastTap=0;}else{_lastTap=now;}});")
            .append("</script></head><body class='").append(bodyClasses).append("'><div class='frame").append(animClass).append("'>");

        int lastSurahId = -1;
        boolean inParagraph = false;

        for (MushafDatabaseHelper.AyahItem a : ayahs) {
            if (a.ayahNumber == 1) {
                if (inParagraph) {
                    html.append("</div>");
                    inParagraph = false;
                }
                html.append("<div class='surah-banner'>").append(escapeHtml(a.surahName)).append("</div>");
                if (a.surahId != 1 && a.surahId != 9) {
                    html.append("<div class='basmalah'>بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ</div>");
                }
            }
            if (!inParagraph) {
                html.append("<div class='mushaf-text'>");
                inParagraph = true;
            } else if (lastSurahId != -1 && lastSurahId != a.surahId) {
                html.append("</div><div class='mushaf-text'>");
            }
            lastSurahId = a.surahId;

            html.append("<span id='ayah_").append(a.surahId).append("_").append(a.ayahNumber).append("' class='ayah-wrap'>")
                .append(a.textHtml)
                .append("<span class='ayah-end' onclick='MushafBridge.onAyahClick(")
                .append(a.surahId).append(",").append(a.ayahNumber).append(")'>﴿")
                .append(CurriculumRepository.toArabicDigits(a.ayahNumber))
                .append("﴾</span>")
                .append("</span> ");
        }
        if (inParagraph) {
            html.append("</div>");
        }

        html.append("<div class='footer-meta'>الصفحة ")
            .append(CurriculumRepository.toArabicDigits(currentPage))
            .append(" من ٦٠٤  •  الجزء ")
            .append(CurriculumRepository.toArabicDigits(currentJuz))
            .append("  •  الحزب ")
            .append(CurriculumRepository.toArabicDigits(currentHizb))
            .append("<br>اضغط رقم الآية للخيارات • اسحب للتقليب • نقرتان لملء الشاشة</div>")
            .append("</div></body></html>");

        webViewMushaf.loadDataWithBaseURL("file:///android_asset/", html.toString(), "text/html", "UTF-8", null);
    }

    // Consolidated Mushaf Tools BottomSheet
    private void showMushafToolsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_mushaf_tools, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        TextView tvSub = v.findViewById(R.id.tvMushafToolsSub);
        MaterialButton btnToggleStrip = v.findViewById(R.id.btnToolToggleRuleStrip);
        tvSub.setText(currentPageSurahsSummary + " • الصفحة " + currentPage + " • الجزء " + currentJuz + " • الحزب " + currentHizb);
        btnToggleStrip.setText(ruleStripVisible ? "إخفاء شريط تصفية الأحكام (توسيع القراءة)" : "إظهار شريط تصفية الأحكام");

        v.findViewById(R.id.btnToolBookmarks).setOnClickListener(x -> {
            dialog.dismiss();
            showBookmarksSheet();
        });
        v.findViewById(R.id.btnToolColorLegend).setOnClickListener(x -> {
            dialog.dismiss();
            showColorLegendSheet();
        });
        btnToggleStrip.setOnClickListener(x -> {
            dialog.dismiss();
            ruleStripVisible = !ruleStripVisible;
            CurriculumRepository.saveMushafRuleStripVisible(requireContext(), ruleStripVisible);
            scrollRuleChips.setVisibility(ruleStripVisible ? View.VISIBLE : View.GONE);
        });
        v.findViewById(R.id.btnToolFullscreen).setOnClickListener(x -> {
            dialog.dismiss();
            setFullScreenMode(true);
        });
        View btnIrabTool = v.findViewById(R.id.btnToolQuranIrab);
        if (btnIrabTool != null) {
            btnIrabTool.setOnClickListener(x -> {
                dialog.dismiss();
                Intent intent = new Intent(requireContext(), QuranIrabActivity.class);
                intent.putExtra(QuranIrabActivity.EXTRA_SURAH_ID, currentSurahId);
                intent.putExtra(QuranIrabActivity.EXTRA_AYAH_NUMBER, 1);
                startActivity(intent);
            });
        }
        View btnMindMapsTool = v.findViewById(R.id.btnToolMindMaps);
        if (btnMindMapsTool != null) {
            btnMindMapsTool.setOnClickListener(x -> {
                dialog.dismiss();
                startActivity(new Intent(requireContext(), MindMapsActivity.class));
            });
        }
        v.findViewById(R.id.btnToolExtractPage).setOnClickListener(x -> {
            dialog.dismiss();
            Intent intent = new Intent(requireContext(), AdvancedExtractorActivity.class);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_SURAH_ID, currentSurahId);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_RULE_CODE, selectedRuleFilter);
            startActivity(intent);
        });

        dialog.setContentView(v);
        dialog.show();
    }

    // Ayah-Level Interaction BottomSheet (Copy, Share, Bookmark, Extract Rules)
    private void showAyahActionsSheet(MushafDatabaseHelper.AyahItem ayah) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_ayah_actions, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        TextView tvHeader = v.findViewById(R.id.tvAyahActionHeader);
        TextView tvText = v.findViewById(R.id.tvAyahActionText);

        int hizb = Math.max(1, ((Math.max(1, ayah.hizbQuarter) - 1) / 4) + 1);
        tvHeader.setText(ayah.surahName + " • الآية " + ayah.ayahNumber + " • ص " + ayah.page + " • ج" + ayah.juz + " ح" + hizb);
        tvText.setText("﴿ " + ayah.textUthmani + " ﴾");
        Typeface qFont = CurriculumRepository.getQuranTypeface(requireContext());
        if (qFont != null) tvText.setTypeface(qFont);

        String sharePayload = "﴿ " + ayah.textUthmani + " ﴾\n[" + ayah.surahName + ": " + ayah.ayahNumber + "]";

        v.findViewById(R.id.btnAyahCopy).setOnClickListener(x -> {
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ayah", sharePayload));
                Toast.makeText(requireContext(), "تم نسخ الآية بنجاح.", Toast.LENGTH_SHORT).show();
            }
            dialog.dismiss();
        });

        v.findViewById(R.id.btnAyahShare).setOnClickListener(x -> {
            dialog.dismiss();
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, sharePayload + "\n— تطبيق مِشكاة التجويد");
            startActivity(Intent.createChooser(share, "مشاركة الآية الكريمة"));
        });

        v.findViewById(R.id.btnAyahBookmark).setOnClickListener(x -> {
            dialog.dismiss();
            showAddBookmarkSheet(ayah.page, ayah.surahId, ayah.ayahNumber, ayah.surahName, null);
        });

        View btnExtractRules = v.findViewById(R.id.btnAyahExtractRules);
        btnExtractRules.setOnClickListener(x -> {
            dialog.dismiss();
            Intent intent = new Intent(requireContext(), AdvancedExtractorActivity.class);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_SURAH_ID, ayah.surahId);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_AYAH_FROM, ayah.ayahNumber);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_AYAH_TO, ayah.ayahNumber);
            startActivity(intent);
        });

        // Dynamically add inline Al-Irab Al-Muyassar button inside Ayah Actions sheet
        if (btnExtractRules.getParent() instanceof LinearLayout) {
            LinearLayout parentBox = (LinearLayout) btnExtractRules.getParent();
            float density = getResources().getDisplayMetrics().density;
            MaterialButton btnAyahIrab = new MaterialButton(requireContext());
            btnAyahIrab.setText("إعراب هذه الآية (الإعراب الميسّر)");
            btnAyahIrab.setTextSize(13.5f);
            btnAyahIrab.setTypeface(null, Typeface.BOLD);
            btnAyahIrab.setCornerRadius(Math.round(12 * density));
            btnAyahIrab.setIconResource(R.drawable.ic_irab_book);
            btnAyahIrab.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            btnAyahIrab.setIconPadding(Math.round(8 * density));
            btnAyahIrab.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.primary_light)));
            btnAyahIrab.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_accent_primary));
            btnAyahIrab.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text_accent_primary)));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Math.round(46 * density));
            ilp.topMargin = Math.round(8 * density);
            btnAyahIrab.setLayoutParams(ilp);
            btnAyahIrab.setOnClickListener(x -> {
                dialog.dismiss();
                showAyahIrabSheet(ayah);
            });
            int idxExtract = parentBox.indexOfChild(btnExtractRules);
            parentBox.addView(btnAyahIrab, idxExtract >= 0 ? idxExtract + 1 : parentBox.getChildCount());
            CurriculumRepository.applyUiFontRecursively(requireContext(), btnAyahIrab);
        }

        dialog.setContentView(v);
        dialog.show();
    }

    // Inline Al-Irab Al-Muyassar BottomSheet directly over the Mushaf
    private void showAyahIrabSheet(MushafDatabaseHelper.AyahItem ayah) {
        if (!isAdded()) return;
        Context ctx = requireContext();
        float d = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);

        BottomSheetDialog dialog = new BottomSheetDialog(ctx);
        android.widget.ScrollView scroll = new android.widget.ScrollView(ctx);
        scroll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.setBackgroundColor(ContextCompat.getColor(ctx, R.color.card_surface));

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, Math.round(12 * d), pad, Math.round(20 * d));
        scroll.addView(box);

        View handle = new View(ctx);
        handle.setBackgroundColor(ContextCompat.getColor(ctx, R.color.divider));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(4 * d));
        hlp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Math.round(12 * d);
        handle.setLayoutParams(hlp);
        box.addView(handle);

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText("الإعراب الميسّر • " + ayah.surahName + " (الآية " + ayah.ayahNumber + ")");
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(ContextCompat.getColor(ctx, R.color.primary));
        box.addView(tvTitle);

        TextView tvAyah = new TextView(ctx);
        tvAyah.setText("﴿ " + ayah.textUthmani + " ﴾");
        tvAyah.setTextSize(19.5f);
        tvAyah.setLineSpacing(Math.round(4 * d), 1.35f);
        tvAyah.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        tvAyah.setBackgroundResource(R.drawable.bg_example_box);
        tvAyah.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Math.round(10 * d);
        tvAyah.setLayoutParams(alp);
        box.addView(tvAyah);

        TextView tvBody = new TextView(ctx);
        tvBody.setText("جاري تحميل الإعراب الميسّر...");
        tvBody.setTextSize(15f);
        tvBody.setLineSpacing(Math.round(4 * d), 1.45f);
        tvBody.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        tvBody.setTextIsSelectable(true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Math.round(12 * d);
        tvBody.setLayoutParams(blp);
        box.addView(tvBody);

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Math.round(14 * d);
        btnRow.setLayoutParams(rlp);
        box.addView(btnRow);

        MaterialButton btnCopy = new MaterialButton(ctx);
        btnCopy.setText("نسخ الإعراب");
        btnCopy.setTextSize(12.5f);
        btnCopy.setTypeface(null, Typeface.BOLD);
        btnCopy.setCornerRadius(Math.round(10 * d));
        btnCopy.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary_light)));
        btnCopy.setTextColor(ContextCompat.getColor(ctx, R.color.text_accent_primary));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Math.round(42 * d), 1f);
        clp.setMarginEnd(Math.round(6 * d));
        btnCopy.setLayoutParams(clp);
        btnRow.addView(btnCopy);

        MaterialButton btnFull = new MaterialButton(ctx);
        btnFull.setText("فتح في قسم الإعراب");
        btnFull.setTextSize(12.5f);
        btnFull.setTypeface(null, Typeface.BOLD);
        btnFull.setCornerRadius(Math.round(10 * d));
        btnFull.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.primary)));
        btnFull.setTextColor(Color.WHITE);
        btnFull.setLayoutParams(new LinearLayout.LayoutParams(0, Math.round(42 * d), 1.2f));
        btnRow.addView(btnFull);

        final String[] loadedIrabHolder = {""};
        btnCopy.setOnClickListener(x -> {
            String payload = "﴿ " + ayah.textUthmani + " ﴾\n[" + ayah.surahName + ": " + ayah.ayahNumber
                    + "]\n\nالإعراب الميسّر:\n" + loadedIrabHolder[0];
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("ayah_irab", payload));
                Toast.makeText(ctx, "تم نسخ الآية وإعرابها بنجاح.", Toast.LENGTH_SHORT).show();
            }
        });

        btnFull.setOnClickListener(x -> {
            dialog.dismiss();
            Intent intent = new Intent(ctx, QuranIrabActivity.class);
            intent.putExtra(QuranIrabActivity.EXTRA_SURAH_ID, ayah.surahId);
            intent.putExtra(QuranIrabActivity.EXTRA_AYAH_NUMBER, ayah.ayahNumber);
            startActivity(intent);
        });

        CurriculumRepository.applyUiFontRecursively(ctx, scroll);
        Typeface qFont = CurriculumRepository.getQuranTypeface(ctx);
        if (qFont != null) tvAyah.setTypeface(qFont);

        dialog.setContentView(scroll);
        dialog.show();

        executor.execute(() -> {
            MushafDatabaseHelper.IrabItem irab = dbHelper.getIrabForAyah(ayah.surahId, ayah.ayahNumber);
            String txt = (irab != null && irab.irabText != null) ? irab.irabText : "";
            loadedIrabHolder[0] = txt;
            if (isAdded()) {
                requireActivity().runOnUiThread(() ->
                        tvBody.setText(QuranIrabActivity.formatIrabSpannable(ctx, txt, null)));
            }
        });
    }

    // Searchable Surah (114) & Juz (30) Index BottomSheet
    private void showSearchableIndexSheet() {
        if (surahs.isEmpty()) return;
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_mushaf_index, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        Chip chipSurahs = v.findViewById(R.id.chipTabSurahs);
        Chip chipJuz = v.findViewById(R.id.chipTabJuz);
        EditText etSearch = v.findViewById(R.id.etIndexSearch);
        RecyclerView rv = v.findViewById(R.id.rvMushafIndex);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));

        final List<MushafDatabaseHelper.SurahInfo> filteredSurahs = new ArrayList<>(surahs);
        final IndexAdapter[] adapterRef = new IndexAdapter[1];
        adapterRef[0] = new IndexAdapter(filteredSurahs, juzList, true, page -> {
            dialog.dismiss();
            lastPageDirection = 0;
            loadPage(page);
        });
        rv.setAdapter(adapterRef[0]);

        chipSurahs.setOnClickListener(c -> {
            etSearch.setVisibility(View.VISIBLE);
            adapterRef[0].setSurahMode(true);
        });
        chipJuz.setOnClickListener(c -> {
            etSearch.setVisibility(View.GONE);
            adapterRef[0].setSurahMode(false);
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = CurriculumRepository.normalizeArabicForSearch(s.toString());
                filteredSurahs.clear();
                for (MushafDatabaseHelper.SurahInfo si : surahs) {
                    if (q.isEmpty() || si.nameClean.contains(q) || String.valueOf(si.id).equals(q)) {
                        filteredSurahs.add(si);
                    }
                }
                adapterRef[0].notifyDataSetChanged();
            }
        });

        dialog.setContentView(v);
        dialog.show();
    }

    // Multiple Bookmarks BottomSheet
    private void showBookmarksSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_bookmarks, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        MaterialButton btnAdd = v.findViewById(R.id.btnAddCurrentBookmark);
        TextView tvEmpty = v.findViewById(R.id.tvNoBookmarks);
        RecyclerView rv = v.findViewById(R.id.rvBookmarks);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));

        final List<CurriculumRepository.BookmarkItem> items = new ArrayList<>(CurriculumRepository.getBookmarks(requireContext()));
        tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);

        final BookmarksAdapter[] adapterRef = new BookmarksAdapter[1];
        adapterRef[0] = new BookmarksAdapter(items,
                b -> {
                    dialog.dismiss();
                    if (b.surahId > 0 && b.ayahNumber > 0) {
                        navigateToPage(b.page, b.surahId, b.ayahNumber);
                    } else {
                        lastPageDirection = 0;
                        loadPage(b.page);
                    }
                },
                b -> {
                    CurriculumRepository.removeBookmark(requireContext(), b.id);
                    items.clear();
                    items.addAll(CurriculumRepository.getBookmarks(requireContext()));
                    tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                    adapterRef[0].notifyDataSetChanged();
                });
        rv.setAdapter(adapterRef[0]);

        btnAdd.setText("حفظ الصفحة الحالية (ص " + currentPage + " • " + currentSurahName + ")");
        btnAdd.setOnClickListener(x -> showAddBookmarkSheet(currentPage, currentSurahId, 0, currentSurahName, () -> {
            items.clear();
            items.addAll(CurriculumRepository.getBookmarks(requireContext()));
            tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
            adapterRef[0].notifyDataSetChanged();
        }));

        dialog.setContentView(v);
        dialog.show();
    }

    // Unified Material BottomSheet for Adding Bookmark (Custom Label + Presets)
    private void showAddBookmarkSheet(int page, int surahId, int ayahNum, String surahName, @Nullable Runnable onSaved) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_add_bookmark, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        TextView tvLoc = v.findViewById(R.id.tvAddBookmarkLocation);
        EditText etLabel = v.findViewById(R.id.etBookmarkLabel);
        String locText = ayahNum > 0
                ? (surahName + " • الآية " + ayahNum + " • الصفحة " + page)
                : (surahName + " • الصفحة " + page);
        tvLoc.setText(locText);

        View.OnClickListener presetClick = chip -> {
            if (chip instanceof Chip) {
                etLabel.setText(((Chip) chip).getText().toString());
                etLabel.setSelection(etLabel.getText().length());
            }
        };
        v.findViewById(R.id.chipBmWird).setOnClickListener(presetClick);
        v.findViewById(R.id.chipBmHifz).setOnClickListener(presetClick);
        v.findViewById(R.id.chipBmTajweed).setOnClickListener(presetClick);
        v.findViewById(R.id.chipBmGeneral).setOnClickListener(presetClick);

        v.findViewById(R.id.btnSaveBookmarkConfirm).setOnClickListener(x -> {
            String label = etLabel.getText().toString().trim();
            if (label.isEmpty()) label = "ورد التلاوة اليومي";
            CurriculumRepository.addBookmark(requireContext(), page, surahId, ayahNum, surahName, label);
            Toast.makeText(requireContext(), "تم حفظ العلامة المرجعية (" + label + ").", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
            if (onSaved != null) onSaved.run();
        });

        dialog.setContentView(v);
        dialog.show();
    }

    private void showDisplaySettingsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_mushaf_display, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        TextView tvFontSize = v.findViewById(R.id.tvFontSizeValue);
        MaterialButton btnDec = v.findViewById(R.id.btnFontDecrease);
        MaterialButton btnInc = v.findViewById(R.id.btnFontIncrease);
        Chip chipPaper = v.findViewById(R.id.chipThemePaper);
        Chip chipLight = v.findViewById(R.id.chipThemeLight);
        Chip chipDark = v.findViewById(R.id.chipThemeDark);
        MaterialSwitch switchColors = v.findViewById(R.id.switchTajweedColors);
        MaterialSwitch switchKeepOn = v.findViewById(R.id.switchKeepScreenOn);

        tvFontSize.setText(String.valueOf(fontSizePx));
        if ("dark".equals(currentTheme)) chipDark.setChecked(true);
        else if ("light".equals(currentTheme)) chipLight.setChecked(true);
        else chipPaper.setChecked(true);
        switchColors.setChecked(colorsEnabled);
        switchKeepOn.setChecked(keepScreenOn);

        btnDec.setOnClickListener(x -> {
            if (fontSizePx > 18) {
                fontSizePx -= 2;
                CurriculumRepository.saveMushafFontSize(requireContext(), fontSizePx);
                tvFontSize.setText(String.valueOf(fontSizePx));
                webViewMushaf.evaluateJavascript("if(window.setFontSize){setFontSize(" + fontSizePx + ");}", null);
            }
        });

        btnInc.setOnClickListener(x -> {
            if (fontSizePx < 38) {
                fontSizePx += 2;
                CurriculumRepository.saveMushafFontSize(requireContext(), fontSizePx);
                tvFontSize.setText(String.valueOf(fontSizePx));
                webViewMushaf.evaluateJavascript("if(window.setFontSize){setFontSize(" + fontSizePx + ");}", null);
            }
        });

        View.OnClickListener themeListener = clicked -> {
            if (clicked == chipDark) currentTheme = "dark";
            else if (clicked == chipLight) currentTheme = "light";
            else currentTheme = "paper";
            CurriculumRepository.saveMushafTheme(requireContext(), currentTheme);
            applyMushafChromeTheme();
            webViewMushaf.evaluateJavascript("if(window.setTheme){setTheme('" + currentTheme + "');}", null);
        };
        chipPaper.setOnClickListener(themeListener);
        chipLight.setOnClickListener(themeListener);
        chipDark.setOnClickListener(themeListener);

        switchColors.setOnCheckedChangeListener((buttonView, isChecked) -> {
            colorsEnabled = isChecked;
            CurriculumRepository.saveMushafColorsEnabled(requireContext(), colorsEnabled);
            webViewMushaf.evaluateJavascript("if(window.setColorsEnabled){setColorsEnabled(" + colorsEnabled + ");}", null);
        });

        switchKeepOn.setOnCheckedChangeListener((buttonView, isChecked) -> {
            keepScreenOn = isChecked;
            CurriculumRepository.saveKeepScreenOn(requireContext(), keepScreenOn);
            applyKeepScreenOnFlag();
        });

        dialog.setContentView(v);
        dialog.show();
    }

    private void showColorLegendSheet() {
        if (rulesMap == null || rulesMap.isEmpty()) return;
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_color_legend, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        RecyclerView rv = v.findViewById(R.id.rvColorLegend);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        List<MushafDatabaseHelper.RuleInfo> rulesList = new ArrayList<>(rulesMap.values());
        rv.setAdapter(new LegendAdapter(rulesList, ruleCode -> {
            dialog.dismiss();
            selectRuleFilterProgrammatically(ruleCode);
        }));

        dialog.setContentView(v);
        dialog.show();
    }

    // Unified Material BottomSheet for Page Jump (replaces AlertDialog)
    private void showPageJumpSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_page_jump, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        EditText etInput = v.findViewById(R.id.etJumpPageInput);
        etInput.setText(String.valueOf(currentPage));
        etInput.selectAll();

        Runnable doJump = () -> {
            try {
                int p = Integer.parseInt(etInput.getText().toString().trim());
                if (p < 1 || p > 604) {
                    Toast.makeText(requireContext(), "يرجى إدخال رقم صفحة بين 1 و 604.", Toast.LENGTH_SHORT).show();
                    return;
                }
                dialog.dismiss();
                lastPageDirection = 0;
                loadPage(p);
            } catch (Exception e) {
                Toast.makeText(requireContext(), "يرجى إدخال رقم صفحة صحيح.", Toast.LENGTH_SHORT).show();
            }
        };

        v.findViewById(R.id.btnJumpPageConfirm).setOnClickListener(x -> doJump.run());
        etInput.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                doJump.run();
                return true;
            }
            return false;
        });

        v.findViewById(R.id.chipJumpFatiha).setOnClickListener(x -> { dialog.dismiss(); loadPage(1); });
        v.findViewById(R.id.chipJumpKahf).setOnClickListener(x -> { dialog.dismiss(); loadPage(293); });
        v.findViewById(R.id.chipJumpMuhammad).setOnClickListener(x -> { dialog.dismiss(); loadPage(507); });
        v.findViewById(R.id.chipJumpHadid).setOnClickListener(x -> { dialog.dismiss(); loadPage(537); });
        v.findViewById(R.id.chipJumpSaff).setOnClickListener(x -> { dialog.dismiss(); loadPage(551); });
        v.findViewById(R.id.chipJumpAmma).setOnClickListener(x -> { dialog.dismiss(); loadPage(582); });

        dialog.setContentView(v);
        dialog.show();
    }

    private void showPageTajweedBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_page_tajweed, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        TextView tvTitle = v.findViewById(R.id.tvPageTajweedTitle);
        TextView tvSub = v.findViewById(R.id.tvPageTajweedSubtitle);
        RecyclerView rv = v.findViewById(R.id.rvPageTajweed);

        tvTitle.setText("بيان التجويد في الصفحة " + currentPage);
        tvSub.setText("إجمالي المواضع الظاهرة: " + currentPageMatches.size() + " — اضغط على أي موضع لتظليله داخل الصفحة");

        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(new PageTajweedAdapter(currentPageMatches, match -> {
            dialog.dismiss();
            webViewMushaf.evaluateJavascript("if(window.highlightMatch){highlightMatch(" + match.id + ");}", null);
        }));

        dialog.setContentView(v);
        dialog.show();
    }

    private void showSingleMatchDialog(MushafDatabaseHelper.TajweedMatch item) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_rule_detail, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(requireContext(), v);

        TextView tvRule = v.findViewById(R.id.tvSheetRuleName);
        TextView tvSegment = v.findViewById(R.id.tvSheetSegment);
        TextView tvReason = v.findViewById(R.id.tvSheetReason);
        TextView tvSource = v.findViewById(R.id.tvSheetSource);

        int color;
        try {
            color = Color.parseColor(item.colorHex);
        } catch (Exception e) {
            color = Color.parseColor("#0F5C4A");
        }

        GradientDrawable badge = new GradientDrawable();
        badge.setCornerRadius(20f);
        badge.setColor(color);
        tvRule.setBackground(badge);
        String badgeTitle = MushafDatabaseHelper.formatRuleBadge(item.ruleName, item.subLabel);
        tvRule.setText(badgeTitle);

        tvSegment.setText(item.matchedText);
        tvSegment.setTextColor(color);
        Typeface qFont = CurriculumRepository.getQuranTypeface(requireContext());
        if (qFont != null) tvSegment.setTypeface(qFont);

        tvReason.setText(item.explanation);
        tvSource.setText(item.surahName + " — الآية " + item.ayahNumber + " (الصفحة " + item.page + ")");

        dialog.setContentView(v);
        dialog.show();
    }

    public class MushafJsBridge {
        @JavascriptInterface
        public void onRuleClick(int matchId) {
            if (!colorsEnabled) return; // Plain Mushaf reading mode: no accidental Tajweed popups
            executor.execute(() -> {
                MushafDatabaseHelper.TajweedMatch match = dbHelper.getMatchById(matchId);
                if (match == null || !isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (webViewMushaf != null) {
                        webViewMushaf.evaluateJavascript("if(window.highlightMatch){highlightMatch(" + matchId + ");}", null);
                    }
                    showSingleMatchDialog(match);
                });
            });
        }

        @JavascriptInterface
        public void onAyahClick(int surahId, int ayahNumber) {
            executor.execute(() -> {
                MushafDatabaseHelper.AyahItem ayah = dbHelper.getAyahBySurahAndNumber(surahId, ayahNumber);
                if (ayah == null || !isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (webViewMushaf != null) {
                        webViewMushaf.evaluateJavascript("if(window.highlightAyah){highlightAyah(" + surahId + "," + ayahNumber + ");}", null);
                    }
                    showAyahActionsSheet(ayah);
                });
            });
        }

        @JavascriptInterface
        public void onSwipe(String dir) {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if ("NEXT".equals(dir) && currentPage < 604) {
                    lastPageDirection = 1;
                    loadPage(currentPage + 1);
                } else if ("PREV".equals(dir) && currentPage > 1) {
                    lastPageDirection = -1;
                    loadPage(currentPage - 1);
                }
            });
        }

        @JavascriptInterface
        public void onToggleFullscreen() {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> setFullScreenMode(!isFullScreen));
        }
    }

    private interface OnPageSelectedListener { void onPageSelected(int page); }
    private interface OnMatchSelectedListener { void onMatchSelected(MushafDatabaseHelper.TajweedMatch match); }
    private interface OnLegendRuleSelectedListener { void onRuleSelected(String ruleCode); }
    private interface OnBookmarkAction { void onAction(CurriculumRepository.BookmarkItem item); }

    private class IndexAdapter extends RecyclerView.Adapter<IndexAdapter.VH> {
        private final List<MushafDatabaseHelper.SurahInfo> sItems;
        private final List<MushafDatabaseHelper.JuzInfo> jItems;
        private boolean surahMode;
        private final OnPageSelectedListener listener;

        IndexAdapter(List<MushafDatabaseHelper.SurahInfo> sItems, List<MushafDatabaseHelper.JuzInfo> jItems,
                     boolean surahMode, OnPageSelectedListener listener) {
            this.sItems = sItems;
            this.jItems = jItems;
            this.surahMode = surahMode;
            this.listener = listener;
        }

        void setSurahMode(boolean mode) {
            this.surahMode = mode;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_index_row, parent, false);
            CurriculumRepository.applyUiFontRecursively(requireContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            if (surahMode) {
                MushafDatabaseHelper.SurahInfo s = sItems.get(position);
                holder.tvNum.setText(String.valueOf(s.id));
                holder.tvTitle.setText(s.nameAr);
                holder.tvSub.setText(s.revelationType + " • " + s.ayahCount + " آية");
                holder.tvPage.setText("ص " + s.startPage);
                holder.itemView.setOnClickListener(v -> listener.onPageSelected(s.startPage));
            } else {
                MushafDatabaseHelper.JuzInfo j = jItems.get(position);
                holder.tvNum.setText(String.valueOf(j.juzNumber));
                holder.tvTitle.setText("الجزء " + j.juzNumber);
                holder.tvSub.setText("يبدأ من " + j.firstSurahName + " • آية " + j.firstAyahNumber);
                holder.tvPage.setText("ص " + j.startPage);
                holder.itemView.setOnClickListener(v -> listener.onPageSelected(j.startPage));
            }
        }

        @Override
        public int getItemCount() {
            return surahMode ? sItems.size() : jItems.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvNum, tvTitle, tvSub, tvPage;
            VH(@NonNull View itemView) {
                super(itemView);
                tvNum = itemView.findViewById(R.id.tvIndexNum);
                tvTitle = itemView.findViewById(R.id.tvIndexTitle);
                tvSub = itemView.findViewById(R.id.tvIndexSubtitle);
                tvPage = itemView.findViewById(R.id.tvIndexPage);
            }
        }
    }

    private class BookmarksAdapter extends RecyclerView.Adapter<BookmarksAdapter.VH> {
        private final List<CurriculumRepository.BookmarkItem> items;
        private final OnBookmarkAction onOpen, onDelete;

        BookmarksAdapter(List<CurriculumRepository.BookmarkItem> items, OnBookmarkAction onOpen, OnBookmarkAction onDelete) {
            this.items = items;
            this.onOpen = onOpen;
            this.onDelete = onDelete;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_bookmark_row, parent, false);
            CurriculumRepository.applyUiFontRecursively(requireContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            CurriculumRepository.BookmarkItem b = items.get(position);
            holder.tvLabel.setText(b.label);
            String loc = b.ayahNumber > 0
                    ? (b.surahName + " • الآية " + b.ayahNumber + " • الصفحة " + b.page)
                    : (b.surahName + " • الصفحة " + b.page);
            holder.tvLoc.setText(loc);
            holder.itemView.setOnClickListener(v -> onOpen.onAction(b));
            holder.btnDel.setOnClickListener(v -> onDelete.onAction(b));
        }

        @Override
        public int getItemCount() { return items.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvLabel, tvLoc;
            ImageButton btnDel;
            VH(@NonNull View itemView) {
                super(itemView);
                tvLabel = itemView.findViewById(R.id.tvBookmarkLabel);
                tvLoc = itemView.findViewById(R.id.tvBookmarkLocation);
                btnDel = itemView.findViewById(R.id.btnDeleteBookmark);
            }
        }
    }

    private class PageTajweedAdapter extends RecyclerView.Adapter<PageTajweedAdapter.EntryVH> {
        private final List<MushafDatabaseHelper.TajweedMatch> items;
        private final Typeface qFont;
        private final OnMatchSelectedListener listener;

        PageTajweedAdapter(List<MushafDatabaseHelper.TajweedMatch> items, OnMatchSelectedListener listener) {
            this.items = items;
            this.listener = listener;
            this.qFont = CurriculumRepository.getQuranTypeface(requireContext());
        }

        @NonNull
        @Override
        public EntryVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tajweed_entry, parent, false);
            CurriculumRepository.applyUiFontRecursively(requireContext(), v);
            return new EntryVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull EntryVH holder, int position) {
            MushafDatabaseHelper.TajweedMatch m = items.get(position);
            int color;
            try { color = Color.parseColor(m.colorHex); } catch (Exception e) { color = Color.parseColor("#0F5C4A"); }
            GradientDrawable badge = new GradientDrawable();
            badge.setCornerRadius(16f);
            badge.setColor(color);
            holder.tvBadge.setBackground(badge);
            String bText = MushafDatabaseHelper.formatRuleBadge(m.ruleName, m.subLabel);
            holder.tvBadge.setText(bText);

            holder.tvLocation.setText(m.surahName + " • آية " + m.ayahNumber);
            holder.tvWord.setText(m.matchedText);
            holder.tvWord.setTextColor(color);
            if (qFont != null) holder.tvWord.setTypeface(qFont);
            holder.tvDesc.setText(m.explanation);
            holder.itemView.setOnClickListener(v -> listener.onMatchSelected(m));
        }

        @Override
        public int getItemCount() { return items.size(); }

        class EntryVH extends RecyclerView.ViewHolder {
            TextView tvBadge, tvLocation, tvWord, tvDesc;
            EntryVH(@NonNull View itemView) {
                super(itemView);
                tvBadge = itemView.findViewById(R.id.tvEntryRuleBadge);
                tvLocation = itemView.findViewById(R.id.tvEntryLocation);
                tvWord = itemView.findViewById(R.id.tvEntryWord);
                tvDesc = itemView.findViewById(R.id.tvEntryDesc);
            }
        }
    }

    private class LegendAdapter extends RecyclerView.Adapter<LegendAdapter.LegendVH> {
        private final List<MushafDatabaseHelper.RuleInfo> items;
        private final OnLegendRuleSelectedListener listener;

        LegendAdapter(List<MushafDatabaseHelper.RuleInfo> items, OnLegendRuleSelectedListener listener) {
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public LegendVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_legend_row, parent, false);
            CurriculumRepository.applyUiFontRecursively(requireContext(), v);
            return new LegendVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull LegendVH holder, int position) {
            MushafDatabaseHelper.RuleInfo r = items.get(position);
            int color;
            try { color = Color.parseColor(r.colorHex); } catch (Exception e) { color = Color.parseColor("#0F5C4A"); }
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(color);
            holder.viewDot.setBackground(dot);

            holder.tvName.setText(r.nameAr);
            holder.tvName.setTextColor(color);
            holder.tvCat.setText(r.category);
            holder.tvDesc.setText(r.description);
            holder.itemView.setOnClickListener(v -> listener.onRuleSelected(r.code));
        }

        @Override
        public int getItemCount() { return items.size(); }

        class LegendVH extends RecyclerView.ViewHolder {
            View viewDot;
            TextView tvName, tvCat, tvDesc;
            LegendVH(@NonNull View itemView) {
                super(itemView);
                viewDot = itemView.findViewById(R.id.viewLegendDot);
                tvName = itemView.findViewById(R.id.tvLegendName);
                tvCat = itemView.findViewById(R.id.tvLegendCat);
                tvDesc = itemView.findViewById(R.id.tvLegendDesc);
            }
        }
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (isFullScreen) setFullScreenMode(false);
        if (webViewMushaf != null) {
            webViewMushaf.removeJavascriptInterface("MushafBridge");
            webViewMushaf.stopLoading();
            webViewMushaf.loadUrl("about:blank");
            webViewMushaf.destroy();
            webViewMushaf = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).setFullScreenChromeVisible(true);
        }
        executor.shutdownNow();
    }
}
