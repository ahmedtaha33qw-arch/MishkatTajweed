package com.mishkat.tajweed;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ExtractorFragment extends Fragment {

    private MaterialButton btnExtractSurah, btnExtractRule, btnRunExtract, btnOpenAdvanced;
    private EditText etAyahNumber;
    private TextView tvExtractSummary;
    private HorizontalScrollView scrollNoonTanweenFilter;
    private Chip chipNtAll, chipNtNoonAll, chipNtNoonWord, chipNtNoonTwo, chipNtTanween;
    private WebView webViewExtractor;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private MushafDatabaseHelper dbHelper;
    private List<MushafDatabaseHelper.SurahInfo> surahs = new ArrayList<>();
    private List<MushafDatabaseHelper.RuleInfo> rulesList = new ArrayList<>();
    private Map<String, MushafDatabaseHelper.RuleInfo> rulesMap;

    private int selectedSurahId = 1;
    private String selectedSurahName = "سورة الفاتحة";
    private String selectedRuleCode = "ALL";
    private String selectedRuleLabel = "جميع الأحكام";
    private String selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_extractor, container, false);
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        btnOpenAdvanced = view.findViewById(R.id.btnOpenAdvancedExtractor);
        btnExtractSurah = view.findViewById(R.id.btnExtractSurah);
        btnExtractRule = view.findViewById(R.id.btnExtractRule);
        btnRunExtract = view.findViewById(R.id.btnRunExtract);
        etAyahNumber = view.findViewById(R.id.etAyahNumber);
        tvExtractSummary = view.findViewById(R.id.tvExtractSummary);
        scrollNoonTanweenFilter = view.findViewById(R.id.scrollNoonTanweenFilter);
        chipNtAll = view.findViewById(R.id.chipNtAll);
        chipNtNoonAll = view.findViewById(R.id.chipNtNoonAll);
        chipNtNoonWord = view.findViewById(R.id.chipNtNoonWord);
        chipNtNoonTwo = view.findViewById(R.id.chipNtNoonTwo);
        chipNtTanween = view.findViewById(R.id.chipNtTanween);
        webViewExtractor = view.findViewById(R.id.webViewExtractor);

        WebSettings ws = webViewExtractor.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDefaultTextEncodingName("utf-8");
        webViewExtractor.setBackgroundColor(Color.TRANSPARENT);
        webViewExtractor.addJavascriptInterface(new ExtractorJsBridge(), "MushafBridge");

        btnOpenAdvanced.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), AdvancedExtractorActivity.class);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_SURAH_ID, selectedSurahId);
            intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_RULE_CODE, selectedRuleCode);
            startActivity(intent);
        });

        // Quick-access strip for Quran Irab & Mind Maps right below btnOpenAdvanced
        if (btnOpenAdvanced != null && btnOpenAdvanced.getParent() instanceof LinearLayout) {
            LinearLayout parent = (LinearLayout) btnOpenAdvanced.getParent();
            float d = getResources().getDisplayMetrics().density;
            LinearLayout quickRow = new LinearLayout(requireContext());
            quickRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = Math.round(6 * d);
            rowLp.bottomMargin = Math.round(6 * d);
            quickRow.setLayoutParams(rowLp);

            MaterialButton btnQuickIrab = new MaterialButton(requireContext());
            btnQuickIrab.setText("إعراب القرآن");
            btnQuickIrab.setTextSize(12.5f);
            btnQuickIrab.setTypeface(null, Typeface.BOLD);
            btnQuickIrab.setCornerRadius(Math.round(10 * d));
            btnQuickIrab.setIconResource(R.drawable.ic_irab_book);
            btnQuickIrab.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            btnQuickIrab.setIconPadding(Math.round(6 * d));
            btnQuickIrab.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.primary_light)));
            btnQuickIrab.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_accent_primary));
            btnQuickIrab.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text_accent_primary)));
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, Math.round(42 * d), 1f);
            lp1.setMarginEnd(Math.round(6 * d));
            btnQuickIrab.setLayoutParams(lp1);
            btnQuickIrab.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), QuranIrabActivity.class);
                intent.putExtra(QuranIrabActivity.EXTRA_SURAH_ID, selectedSurahId > 0 ? selectedSurahId : 1);
                intent.putExtra(QuranIrabActivity.EXTRA_AYAH_NUMBER, 1);
                startActivity(intent);
            });

            MaterialButton btnQuickMaps = new MaterialButton(requireContext());
            btnQuickMaps.setText("الخرائط الذهنية");
            btnQuickMaps.setTextSize(12.5f);
            btnQuickMaps.setTypeface(null, Typeface.BOLD);
            btnQuickMaps.setCornerRadius(Math.round(10 * d));
            btnQuickMaps.setIconResource(R.drawable.ic_mind_map);
            btnQuickMaps.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            btnQuickMaps.setIconPadding(Math.round(6 * d));
            btnQuickMaps.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.primary_light)));
            btnQuickMaps.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_accent_primary));
            btnQuickMaps.setIconTint(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.text_accent_primary)));
            btnQuickMaps.setLayoutParams(new LinearLayout.LayoutParams(0, Math.round(42 * d), 1f));
            btnQuickMaps.setOnClickListener(v -> startActivity(new Intent(requireContext(), MindMapsActivity.class)));

            quickRow.addView(btnQuickIrab);
            quickRow.addView(btnQuickMaps);
            int idxAdv = parent.indexOfChild(btnOpenAdvanced);
            parent.addView(quickRow, idxAdv >= 0 ? idxAdv + 1 : 0);
        }

        View.OnClickListener ntListener = v -> {
            if (v == chipNtNoonAll) selectedSubType = MushafDatabaseHelper.SUBTYPE_NOON_ALL;
            else if (v == chipNtNoonWord) selectedSubType = MushafDatabaseHelper.SUBTYPE_NOON_WORD;
            else if (v == chipNtNoonTwo) selectedSubType = MushafDatabaseHelper.SUBTYPE_NOON_TWO_WORDS;
            else if (v == chipNtTanween) selectedSubType = MushafDatabaseHelper.SUBTYPE_TANWEEN;
            else selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
            runExtraction();
        };
        chipNtAll.setOnClickListener(ntListener);
        chipNtNoonAll.setOnClickListener(ntListener);
        chipNtNoonWord.setOnClickListener(ntListener);
        chipNtNoonTwo.setOnClickListener(ntListener);
        chipNtTanween.setOnClickListener(ntListener);

        int argSurahId = -1;
        String argRuleCode = null;
        if (getArguments() != null) {
            argSurahId = getArguments().getInt(MainActivity.EXTRA_OPEN_EXTRACTOR_SURAH, -1);
            argRuleCode = getArguments().getString(MainActivity.EXTRA_OPEN_EXTRACTOR_RULE, null);
        }
        final int initSurahId = argSurahId;
        final String initRuleCode = argRuleCode;

        dbHelper = MushafDatabaseHelper.getInstance(requireContext());

        btnExtractSurah.setOnClickListener(v -> showSurahDialog());
        btnExtractRule.setOnClickListener(v -> showRuleDialog());
        btnRunExtract.setOnClickListener(v -> runExtraction());

        CurriculumRepository.applyUiFontRecursively(requireContext(), view);

        tvExtractSummary.setText("جاري تهيئة محرك استخراج الأحكام...");
        executor.execute(() -> {
            boolean ready = dbHelper.ensureReady();
            if (ready) {
                surahs = dbHelper.getAllSurahs();
                rulesMap = dbHelper.getRulesMap();
                rulesList = new ArrayList<>(rulesMap.values());
                if (!surahs.isEmpty()) {
                    selectedSurahId = surahs.get(0).id;
                    selectedSurahName = surahs.get(0).nameAr;
                    if (initSurahId > 0) {
                        for (MushafDatabaseHelper.SurahInfo s : surahs) {
                            if (s.id == initSurahId) {
                                selectedSurahId = s.id;
                                selectedSurahName = s.nameAr;
                                break;
                            }
                        }
                    }
                }
                if (MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(initRuleCode)) {
                    selectedRuleCode = MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP;
                    selectedRuleLabel = "التفخيم والترقيق (الألف والراء والجلالة)";
                } else if (MushafDatabaseHelper.FILTER_MADD_GROUP.equals(initRuleCode)) {
                    selectedRuleCode = MushafDatabaseHelper.FILTER_MADD_GROUP;
                    selectedRuleLabel = "أحكام المدود (الكل)";
                } else if (MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(initRuleCode)) {
                    selectedRuleCode = MushafDatabaseHelper.FILTER_QALQALAH_GROUP;
                    selectedRuleLabel = "القلقلة (صغرى وكبرى)";
                } else if (initRuleCode != null && !"ALL".equals(initRuleCode) && rulesMap != null && rulesMap.containsKey(initRuleCode)) {
                    selectedRuleCode = initRuleCode;
                    selectedRuleLabel = rulesMap.get(initRuleCode).nameAr;
                }
            }
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!ready) {
                    tvExtractSummary.setText("قاعدة بيانات المصحف غير مدمجة بعد (تُبنى تلقائياً عبر GitHub Actions).");
                    return;
                }
                btnExtractSurah.setText("السورة: " + selectedSurahName);
                btnExtractRule.setText("الحكم: " + selectedRuleLabel);
                updateNoonTanweenStripVisibility();
                runExtraction();
            });
        });
    }

    public void applyDeepLink(int surahId, String ruleCode) {
        if (!isAdded()) return;
        if (surahs != null && !surahs.isEmpty() && surahId > 0) {
            for (MushafDatabaseHelper.SurahInfo s : surahs) {
                if (s.id == surahId) {
                    selectedSurahId = s.id;
                    selectedSurahName = s.nameAr;
                    break;
                }
            }
        }
        if (MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(ruleCode)) {
            selectedRuleCode = MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP;
            selectedRuleLabel = "التفخيم والترقيق (الألف والراء والجلالة)";
        } else if (MushafDatabaseHelper.FILTER_MADD_GROUP.equals(ruleCode)) {
            selectedRuleCode = MushafDatabaseHelper.FILTER_MADD_GROUP;
            selectedRuleLabel = "أحكام المدود (الكل)";
        } else if (MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(ruleCode)) {
            selectedRuleCode = MushafDatabaseHelper.FILTER_QALQALAH_GROUP;
            selectedRuleLabel = "القلقلة (صغرى وكبرى)";
        } else if (ruleCode != null && !"ALL".equals(ruleCode) && rulesMap != null && rulesMap.containsKey(ruleCode)) {
            selectedRuleCode = ruleCode;
            selectedRuleLabel = rulesMap.get(ruleCode).nameAr;
        } else {
            selectedRuleCode = "ALL";
            selectedRuleLabel = "جميع الأحكام";
        }
        selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
        if (chipNtAll != null) chipNtAll.setChecked(true);
        if (etAyahNumber != null) etAyahNumber.setText("");
        if (btnExtractSurah != null) btnExtractSurah.setText("السورة: " + selectedSurahName);
        if (btnExtractRule != null) btnExtractRule.setText("الحكم: " + selectedRuleLabel);
        updateNoonTanweenStripVisibility();
        runExtraction();
    }

    private void updateNoonTanweenStripVisibility() {
        boolean show = MushafDatabaseHelper.isNoonTanweenRuleCode(selectedRuleCode);
        scrollNoonTanweenFilter.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) {
            selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
            chipNtAll.setChecked(true);
        }
    }

    private void showSurahDialog() {
        if (surahs.isEmpty()) return;
        PickerBottomSheetHelper.showSurahPicker(requireContext(), surahs, true, selectedSurahId, entry -> {
            selectedSurahId = entry.intValue;
            selectedSurahName = (selectedSurahId == 0) ? "المصحف كاملاً" : entry.title;
            btnExtractSurah.setText("النطاق: " + selectedSurahName);
            etAyahNumber.setText("");
            etAyahNumber.setEnabled(selectedSurahId > 0);
            etAyahNumber.setAlpha(selectedSurahId > 0 ? 1.0f : 0.45f);
            runExtraction();
        });
    }

    private void showRuleDialog() {
        if (rulesList.isEmpty()) return;
        PickerBottomSheetHelper.showRulePicker(requireContext(), rulesList, selectedRuleCode, entry -> {
            selectedRuleCode = entry.id;
            selectedRuleLabel = entry.title;
            selectedSubType = MushafDatabaseHelper.SUBTYPE_ALL;
            chipNtAll.setChecked(true);
            btnExtractRule.setText("الحكم: " + selectedRuleLabel);
            updateNoonTanweenStripVisibility();
            runExtraction();
        });
    }

    private void runExtraction() {
        int ayahNum = 0;
        String rawAyah = etAyahNumber.getText().toString().trim();
        if (!rawAyah.isEmpty() && selectedSurahId > 0) {
            try {
                ayahNum = Integer.parseInt(rawAyah);
            } catch (Exception ignored) {
                ayahNum = 0;
            }
        }
        final int targetAyah = ayahNum;
        tvExtractSummary.setText("جاري الاستخراج...");

        executor.execute(() -> {
            int totalMatches = dbHelper.countMatchesForExtraction(selectedSurahId, targetAyah, selectedRuleCode, selectedSubType);
            List<MushafDatabaseHelper.AyahItem> ayahs = dbHelper.getAyahsForExtraction(selectedSurahId, targetAyah, selectedRuleCode, selectedSubType);
            List<List<MushafDatabaseHelper.TajweedMatch>> ayahMatches = new ArrayList<>();
            for (MushafDatabaseHelper.AyahItem a : ayahs) {
                ayahMatches.add(dbHelper.getMatchesForAyah(a.id, selectedRuleCode, selectedSubType));
            }
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                String scope = targetAyah > 0 ? (selectedSurahName + " — الآية " + targetAyah) : selectedSurahName;
                tvExtractSummary.setText("وُجد " + totalMatches + " موضعاً في " + scope + " (" + selectedRuleLabel + ")");
                renderResultsHtml(ayahs, ayahMatches);
            });
        });
    }

    private void renderResultsHtml(List<MushafDatabaseHelper.AyahItem> ayahs,
                                   List<List<MushafDatabaseHelper.TajweedMatch>> ayahMatches) {
        boolean dark = CurriculumRepository.isNightModeActive(requireContext());
        String bgBody = dark ? "#0E1513" : "#F7F9F8";
        String bgCard = dark ? "#17221E" : "#FFFFFF";
        String bdCard = dark ? "#283A34" : "#E2EAE7";
        String fgText = dark ? "#E6F1ED" : "#162621";
        String bgBadge = dark ? "#17332B" : "#E6F4F0";
        String fgBadge = dark ? "#5EEAD4" : "#0F5C4A";
        String bgOpen = dark ? "#2B2314" : "#FDF6E7";
        String fgOpen = dark ? "#FCD34D" : "#92400E";
        String bdTags = dark ? "#283A34" : "#EEF3F1";

        String fontCss = CurriculumRepository.hasCustomQuranFont(requireContext())
                ? "@font-face { font-family: 'Uthmanic'; src: url('file:///android_asset/fonts/uthmanic.ttf'); }"
                : "";
        String uiFontCss = CurriculumRepository.hasCustomUiFont(requireContext())
                ? "@font-face { font-family: 'ArabicUI'; src: url('file:///android_asset/fonts/ui_arabic.ttf'); }"
                : "";

        StringBuilder ruleCss = new StringBuilder();
        if (rulesMap != null) {
            for (MushafDatabaseHelper.RuleInfo r : rulesMap.values()) {
                if ("ALL".equals(selectedRuleCode)) {
                    if (r.defaultVisible) {
                        ruleCss.append(".r_").append(r.code).append("{color:").append(r.colorHex).append(";}");
                    }
                } else if (MushafDatabaseHelper.FILTER_MADD_GROUP.equals(selectedRuleCode)
                        && MushafDatabaseHelper.isMaddRuleCode(r.code)) {
                    ruleCss.append(".r_").append(r.code)
                           .append("{color:").append(r.colorHex)
                           .append(";background-color:rgba(217,119,6,0.16);}");
                } else if (MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(selectedRuleCode)
                        && MushafDatabaseHelper.isQalqalahRuleCode(r.code)) {
                    ruleCss.append(".r_").append(r.code)
                           .append("{color:").append(r.colorHex)
                           .append(";background-color:rgba(14,165,233,0.16);}");
                } else if (MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(selectedRuleCode)
                        && MushafDatabaseHelper.isTafkheemRuleCode(r.code)) {
                    ruleCss.append(".r_").append(r.code)
                           .append("{color:").append(r.colorHex)
                           .append(";text-decoration:underline;text-underline-offset:4px;}");
                } else if (selectedRuleCode.equals(r.code)) {
                    ruleCss.append(".r_").append(r.code)
                           .append("{color:").append(r.colorHex)
                           .append(";text-decoration:underline;text-underline-offset:4px;}");
                }
            }
        }

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='utf-8'>")
            .append("<meta name='viewport' content='width=device-width, initial-scale=1.0'>")
            .append("<style>")
            .append(fontCss).append(uiFontCss)
            .append("body{font-family:'ArabicUI',sans-serif;background:").append(bgBody).append(";margin:0;padding:12px;color:").append(fgText).append(";}")
            .append(".card{background:").append(bgCard).append(";border:1px solid ").append(bdCard).append(";border-radius:14px;padding:14px;margin-bottom:12px;}")
            .append(".head{display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;}")
            .append(".badge{background:").append(bgBadge).append(";color:").append(fgBadge).append(";font-size:12px;font-weight:bold;padding:3px 10px;border-radius:10px;}")
            .append(".open-btn{background:").append(bgOpen).append(";color:").append(fgOpen).append(";border:1px solid #C6922E;font-size:12px;font-weight:bold;padding:3px 10px;border-radius:10px;cursor:pointer;}")
            .append(".quran{font-family:'Uthmanic',serif;font-size:23px;line-height:2.15;margin:4px 0 10px 0;}")
            .append(".tags{display:flex;flex-wrap:wrap;gap:6px;border-top:1px solid ").append(bdTags).append(";padding-top:10px;}")
            .append(".tag{font-size:12px;padding:5px 10px;border-radius:10px;color:#fff;font-weight:bold;cursor:pointer;}")
            .append(".empty{text-align:center;color:#9DB4AC;padding:40px 16px;font-size:15px;}")
            .append(ruleCss)
            .append("</style></head><body>");

        if (ayahs.isEmpty()) {
            html.append("<div class='empty'>لا توجد مواضع مطابقة لهذا البحث في النطاق المحدد.</div>");
        } else {
            for (int i = 0; i < ayahs.size(); i++) {
                MushafDatabaseHelper.AyahItem a = ayahs.get(i);
                List<MushafDatabaseHelper.TajweedMatch> matches = ayahMatches.get(i);
                html.append("<div class='card'>")
                    .append("<div class='head'>")
                    .append("<span class='badge'>").append(escapeHtml(a.surahName))
                    .append(" • الآية ").append(a.ayahNumber).append("</span>")
                    .append("<span class='open-btn' onclick='MushafBridge.openPage(").append(a.page)
                    .append(")'>المصحف ص ").append(a.page).append("</span>")
                    .append("</div>")
                    .append("<div class='quran'>").append(a.textHtml).append("</div>")
                    .append("<div class='tags'>");

                for (MushafDatabaseHelper.TajweedMatch m : matches) {
                    String cleanBadge = MushafDatabaseHelper.formatRuleBadge(m.ruleName, m.subLabel);
                    html.append("<span class='tag' style='background:").append(m.colorHex)
                        .append(";' onclick='MushafBridge.onRuleClick(").append(m.id).append(")'>")
                        .append(escapeHtml(m.matchedText)).append(" — ").append(escapeHtml(cleanBadge))
                        .append("</span>");
                }
                html.append("</div></div>");
            }
        }

        html.append("</body></html>");
        webViewExtractor.loadDataWithBaseURL("file:///android_asset/", html.toString(), "text/html", "UTF-8", null);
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
        try { color = Color.parseColor(item.colorHex); } catch (Exception e) { color = Color.parseColor("#0F5C4A"); }

        GradientDrawable badge = new GradientDrawable();
        badge.setCornerRadius(20f);
        badge.setColor(color);
        tvRule.setBackground(badge);
        String bLabel = MushafDatabaseHelper.formatRuleBadge(item.ruleName, item.subLabel);
        tvRule.setText(bLabel);

        tvSegment.setText(item.matchedText);
        tvSegment.setTextColor(color);
        Typeface qFont = CurriculumRepository.getQuranTypeface(requireContext());
        if (qFont != null) tvSegment.setTypeface(qFont);

        tvReason.setText(item.explanation);
        tvSource.setText(item.surahName + " — الآية " + item.ayahNumber + " (الصفحة " + item.page + ")");

        dialog.setContentView(v);
        dialog.show();
    }

    public class ExtractorJsBridge {
        @JavascriptInterface
        public void onRuleClick(int matchId) {
            executor.execute(() -> {
                MushafDatabaseHelper.TajweedMatch match = dbHelper.getMatchById(matchId);
                if (match == null || !isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> showSingleMatchDialog(match));
            });
        }

        @JavascriptInterface
        public void openPage(int page) {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openMushafAtPage(page);
                }
            });
        }
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (webViewExtractor != null) {
            webViewExtractor.removeJavascriptInterface("MushafBridge");
            webViewExtractor.stopLoading();
            webViewExtractor.loadUrl("about:blank");
            webViewExtractor.destroy();
            webViewExtractor = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
