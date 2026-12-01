package com.mishkat.tajweed;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class QuranIrabActivity extends AppCompatActivity {

    public static final String EXTRA_SURAH_ID = "irab_surah_id";
    public static final String EXTRA_AYAH_NUMBER = "irab_ayah_number";

    private MaterialButton btnSurah, btnPrev, btnNext, btnShowSurah, btnSearchRun, btnFontMinus, btnFontPlus;
    private EditText etAyah, etSearch;
    private LinearLayout layoutQuickChips, layoutNavRow;
    private TextView tvStatus;
    private RecyclerView rvIrab;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private MushafDatabaseHelper dbHelper;
    private List<MushafDatabaseHelper.SurahInfo> surahs = new ArrayList<>();

    private int selectedSurahId = 1;
    private String selectedSurahName = "سورة الفاتحة";
    private int selectedSurahAyahCount = 7;
    private int selectedAyahNumber = 1; // 0 = show full surah
    private boolean searchInAllMushaf = true;
    private String activeSearchQuery = "";
    private float irabFontSizeSp = 15.5f;

    private IrabAdapter adapter;
    private final List<MushafDatabaseHelper.IrabItem> items = new ArrayList<>();

    private static final String[] GRAMMAR_QUICK_TERMS = {
            "حال", "تمييز", "مفعول لأجله", "مفعول مطلق", "خبر مقدم",
            "نعت", "بدل", "صلة الموصول", "جواب الشرط", "منادى"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_quran_irab);

        MaterialToolbar toolbar = findViewById(R.id.toolbarIrab);
        toolbar.setNavigationOnClickListener(v -> finish());

        btnSurah = findViewById(R.id.btnIrabSurah);
        btnPrev = findViewById(R.id.btnIrabPrev);
        btnNext = findViewById(R.id.btnIrabNext);
        btnShowSurah = findViewById(R.id.btnIrabShowSurah);
        btnSearchRun = findViewById(R.id.btnIrabSearchRun);
        btnFontMinus = findViewById(R.id.btnIrabFontMinus);
        btnFontPlus = findViewById(R.id.btnIrabFontPlus);
        etAyah = findViewById(R.id.etIrabAyah);
        etSearch = findViewById(R.id.etIrabSearch);
        layoutQuickChips = findViewById(R.id.layoutIrabQuickChips);
        layoutNavRow = findViewById(R.id.layoutIrabNavRow);
        tvStatus = findViewById(R.id.tvIrabStatus);
        rvIrab = findViewById(R.id.rvIrabList);

        selectedSurahId = getIntent().getIntExtra(EXTRA_SURAH_ID, 1);
        if (selectedSurahId < 1 || selectedSurahId > 114) selectedSurahId = 1;
        selectedAyahNumber = getIntent().getIntExtra(EXTRA_AYAH_NUMBER, 1);

        irabFontSizeSp = CurriculumRepository.prefs(this).getFloat("irab_font_size", 15.5f);

        rvIrab.setLayoutManager(new LinearLayoutManager(this));
        adapter = new IrabAdapter();
        rvIrab.setAdapter(adapter);

        buildQuickChips();

        btnSurah.setOnClickListener(v -> {
            if (surahs.isEmpty()) return;
            PickerBottomSheetHelper.showSurahPicker(this, surahs, false, selectedSurahId, entry -> {
                selectedSurahId = entry.intValue;
                updateSurahMeta(selectedSurahId);
                selectedAyahNumber = 1;
                activeSearchQuery = "";
                etSearch.setText("");
                etAyah.setText("1");
                loadCurrentView();
            });
        });

        etAyah.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                jumpToTypedAyah();
                return true;
            }
            return false;
        });

        btnPrev.setOnClickListener(v -> {
            activeSearchQuery = "";
            etSearch.setText("");
            if (selectedAyahNumber <= 1) {
                if (selectedSurahId > 1) {
                    selectedSurahId--;
                    updateSurahMeta(selectedSurahId);
                    selectedAyahNumber = selectedSurahAyahCount;
                } else {
                    selectedAyahNumber = 1;
                }
            } else {
                selectedAyahNumber--;
            }
            etAyah.setText(String.valueOf(selectedAyahNumber));
            loadCurrentView();
        });

        btnNext.setOnClickListener(v -> {
            activeSearchQuery = "";
            etSearch.setText("");
            if (selectedAyahNumber <= 0) {
                selectedAyahNumber = 1;
            } else if (selectedAyahNumber < selectedSurahAyahCount) {
                selectedAyahNumber++;
            } else if (selectedSurahId < 114) {
                selectedSurahId++;
                updateSurahMeta(selectedSurahId);
                selectedAyahNumber = 1;
            }
            etAyah.setText(String.valueOf(selectedAyahNumber));
            loadCurrentView();
        });

        btnShowSurah.setOnClickListener(v -> {
            activeSearchQuery = "";
            etSearch.setText("");
            if (selectedAyahNumber == 0) {
                selectedAyahNumber = 1;
                etAyah.setText("1");
            } else {
                selectedAyahNumber = 0;
                etAyah.setText("");
            }
            loadCurrentView();
        });

        btnSearchRun.setOnClickListener(v -> runGrammarSearch());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                runGrammarSearch();
                return true;
            }
            return false;
        });

        btnFontMinus.setOnClickListener(v -> {
            irabFontSizeSp = Math.max(12.5f, irabFontSizeSp - 1.5f);
            CurriculumRepository.prefs(this).edit().putFloat("irab_font_size", irabFontSizeSp).apply();
            adapter.notifyDataSetChanged();
        });
        btnFontPlus.setOnClickListener(v -> {
            irabFontSizeSp = Math.min(24.0f, irabFontSizeSp + 1.5f);
            CurriculumRepository.prefs(this).edit().putFloat("irab_font_size", irabFontSizeSp).apply();
            adapter.notifyDataSetChanged();
        });

        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));

        dbHelper = MushafDatabaseHelper.getInstance(this);
        executor.execute(() -> {
            boolean ready = dbHelper.ensureReady();
            if (ready) {
                surahs = dbHelper.getAllSurahs();
            }
            runOnUiThread(() -> {
                if (!ready || surahs.isEmpty()) {
                    tvStatus.setText("تعذّر تحميل قاعدة البيانات.");
                    return;
                }
                updateSurahMeta(selectedSurahId);
                if (selectedAyahNumber > selectedSurahAyahCount) selectedAyahNumber = 1;
                etAyah.setText(selectedAyahNumber > 0 ? String.valueOf(selectedAyahNumber) : "");
                loadCurrentView();
            });
        });
    }

    private void buildQuickChips() {
        layoutQuickChips.removeAllViews();

        Chip scopeChip = new Chip(this);
        scopeChip.setText("نطاق البحث: المصحف كاملاً");
        scopeChip.setCheckable(true);
        scopeChip.setChecked(searchInAllMushaf);
        scopeChip.setTextSize(11.5f);
        scopeChip.setOnCheckedChangeListener((b, isChecked) -> {
            searchInAllMushaf = isChecked;
            scopeChip.setText(isChecked ? "نطاق البحث: المصحف كاملاً" : "نطاق البحث: السورة الحالية");
            if (!activeSearchQuery.isEmpty()) runGrammarSearch();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.setMarginEnd(dp(6));
        scopeChip.setLayoutParams(slp);
        layoutQuickChips.addView(scopeChip);

        for (String term : GRAMMAR_QUICK_TERMS) {
            Chip c = new Chip(this);
            c.setText(term);
            c.setTextSize(11.5f);
            c.setOnClickListener(v -> {
                etSearch.setText(term);
                runGrammarSearch();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.setMarginEnd(dp(5));
            c.setLayoutParams(clp);
            layoutQuickChips.addView(c);
        }
    }

    private void updateSurahMeta(int surahId) {
        for (MushafDatabaseHelper.SurahInfo s : surahs) {
            if (s.id == surahId) {
                selectedSurahName = s.nameAr;
                selectedSurahAyahCount = s.ayahCount;
                btnSurah.setText(s.id + ". " + s.nameAr + " (" + s.ayahCount + ")");
                return;
            }
        }
    }

    private void jumpToTypedAyah() {
        String raw = etAyah.getText().toString().trim();
        activeSearchQuery = "";
        etSearch.setText("");
        if (raw.isEmpty()) {
            selectedAyahNumber = 0;
        } else {
            try {
                int num = Integer.parseInt(raw);
                if (num < 1) num = 1;
                if (num > selectedSurahAyahCount) num = selectedSurahAyahCount;
                selectedAyahNumber = num;
                etAyah.setText(String.valueOf(num));
            } catch (Exception e) {
                selectedAyahNumber = 1;
            }
        }
        loadCurrentView();
    }

    private void runGrammarSearch() {
        String q = etSearch.getText().toString().trim();
        if (q.isEmpty()) {
            activeSearchQuery = "";
            loadCurrentView();
            return;
        }
        activeSearchQuery = q;
        String norm = CurriculumRepository.normalizeArabicForSearch(q);
        int filterSurah = searchInAllMushaf ? 0 : selectedSurahId;
        tvStatus.setText("جاري البحث في الإعراب عن «" + q + "»...");
        layoutNavRow.setVisibility(View.GONE);

        executor.execute(() -> {
            int total = dbHelper.countSearchIrab(norm, filterSurah);
            List<MushafDatabaseHelper.IrabItem> found = dbHelper.searchIrab(norm, filterSurah, 120);
            runOnUiThread(() -> {
                items.clear();
                items.addAll(found);
                adapter.notifyDataSetChanged();
                rvIrab.scrollToPosition(0);
                String scopeLabel = searchInAllMushaf ? "في كامل المصحف" : ("في " + selectedSurahName);
                if (total == 0) {
                    tvStatus.setText("لا توجد نتائج لـ «" + q + "» " + scopeLabel + ".");
                } else if (total > found.size()) {
                    tvStatus.setText("وُجد " + total + " موضعاً لـ «" + q + "» " + scopeLabel + " (تُعرض أول " + found.size() + " نتيجة)");
                } else {
                    tvStatus.setText("وُجد " + total + " موضعاً لـ «" + q + "» " + scopeLabel);
                }
            });
        });
    }

    private void loadCurrentView() {
        layoutNavRow.setVisibility(View.VISIBLE);
        btnShowSurah.setText(selectedAyahNumber == 0 ? "العودة لآية واحدة" : "عرض السورة كاملة");

        final int sId = selectedSurahId;
        final int aNum = selectedAyahNumber;
        tvStatus.setText("جاري تحميل الإعراب...");

        executor.execute(() -> {
            List<MushafDatabaseHelper.IrabItem> loaded = new ArrayList<>();
            if (aNum > 0) {
                MushafDatabaseHelper.IrabItem one = dbHelper.getIrabForAyah(sId, aNum);
                if (one != null) loaded.add(one);
            } else {
                loaded = dbHelper.getIrabForSurah(sId, 0, 0);
            }
            List<MushafDatabaseHelper.IrabItem> finalLoaded = loaded;
            runOnUiThread(() -> {
                items.clear();
                items.addAll(finalLoaded);
                adapter.notifyDataSetChanged();
                if (!items.isEmpty()) rvIrab.scrollToPosition(0);

                if (aNum > 0) {
                    tvStatus.setText(selectedSurahName + " • الآية " + aNum + " من " + selectedSurahAyahCount + " (الإعراب الميسّر)");
                } else {
                    tvStatus.setText(selectedSurahName + " كاملة (" + finalLoaded.size() + " آية) — الإعراب الميسّر");
                }
            });
        });
    }

    public static CharSequence formatIrabSpannable(Context ctx, String rawIrab, String highlightQuery) {
        if (rawIrab == null || rawIrab.trim().isEmpty()) {
            return "لا يتوفر نص إعراب لهذه الآية في قاعدة البيانات الحالية.";
        }
        boolean night = CurriculumRepository.isNightModeActive(ctx);
        int wordHighlightColor = night ? Color.parseColor("#5EEAD4") : Color.parseColor("#0F5C4A");
        int searchBg = night ? Color.parseColor("#78350F") : Color.parseColor("#FEF08A");
        int searchFg = night ? Color.parseColor("#FEF3C7") : Color.parseColor("#713F12");

        SpannableStringBuilder sb = new SpannableStringBuilder(rawIrab);

        // Highlight quoted/parenthesized Quranic words like «...» or (...) or ﴿...﴾ or "..."
        Pattern pWord = Pattern.compile("(?:«[^»]{1,60}»|\\([^)]{1,60}\\)|﴿[^﴾]{1,60}﴾|\"[^\"]{1,60}\")");
        Matcher m = pWord.matcher(rawIrab);
        while (m.find()) {
            sb.setSpan(new StyleSpan(Typeface.BOLD), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new ForegroundColorSpan(wordHighlightColor), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        // Highlight search term if active
        if (highlightQuery != null && !highlightQuery.trim().isEmpty()) {
            String q = highlightQuery.trim();
            int idx = rawIrab.indexOf(q);
            while (idx >= 0) {
                sb.setSpan(new BackgroundColorSpan(searchBg), idx, idx + q.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new ForegroundColorSpan(searchFg), idx, idx + q.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new StyleSpan(Typeface.BOLD), idx, idx + q.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                idx = rawIrab.indexOf(q, idx + q.length());
            }
        }
        return sb;
    }

    private class IrabAdapter extends RecyclerView.Adapter<IrabAdapter.VH> {
        class VH extends RecyclerView.ViewHolder {
            TextView tvHeader, tvAyah, tvIrabBody;
            MaterialButton btnCopy, btnShare, btnMushaf, btnTajweed;

            VH(View itemView) {
                super(itemView);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(QuranIrabActivity.this);
            RecyclerView.LayoutParams clp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(12);
            card.setLayoutParams(clp);
            card.setRadius(dp(14));
            card.setCardElevation(dp(2));
            card.setCardBackgroundColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.card_surface));
            card.setStrokeWidth(dp(1));
            card.setStrokeColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.divider));

            LinearLayout box = new LinearLayout(QuranIrabActivity.this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(14), dp(14), dp(12));
            card.addView(box);

            VH vh = new VH(card);

            vh.tvHeader = new TextView(QuranIrabActivity.this);
            vh.tvHeader.setTextSize(12.5f);
            vh.tvHeader.setTypeface(null, Typeface.BOLD);
            vh.tvHeader.setTextColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.text_accent_primary));
            box.addView(vh.tvHeader);

            vh.tvAyah = new TextView(QuranIrabActivity.this);
            vh.tvAyah.setBackgroundResource(R.drawable.bg_example_box);
            vh.tvAyah.setPadding(dp(12), dp(10), dp(12), dp(10));
            vh.tvAyah.setTextSize(20f);
            vh.tvAyah.setLineSpacing(dp(4), 1.35f);
            vh.tvAyah.setTextColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.text_primary));
            Typeface qFont = CurriculumRepository.getQuranTypeface(QuranIrabActivity.this);
            if (qFont != null) vh.tvAyah.setTypeface(qFont);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(8);
            vh.tvAyah.setLayoutParams(alp);
            box.addView(vh.tvAyah);

            TextView tvIrabLabel = new TextView(QuranIrabActivity.this);
            tvIrabLabel.setText("الإعراب الميسّر:");
            tvIrabLabel.setTextSize(12.5f);
            tvIrabLabel.setTypeface(null, Typeface.BOLD);
            tvIrabLabel.setTextColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.text_secondary));
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = dp(10);
            tvIrabLabel.setLayoutParams(llp);
            box.addView(tvIrabLabel);

            vh.tvIrabBody = new TextView(QuranIrabActivity.this);
            vh.tvIrabBody.setLineSpacing(dp(4), 1.45f);
            vh.tvIrabBody.setTextColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.text_primary));
            vh.tvIrabBody.setTextIsSelectable(true);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(4);
            vh.tvIrabBody.setLayoutParams(blp);
            box.addView(vh.tvIrabBody);

            View divider = new View(QuranIrabActivity.this);
            divider.setBackgroundColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.divider));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
            dlp.topMargin = dp(12);
            dlp.bottomMargin = dp(8);
            divider.setLayoutParams(dlp);
            box.addView(divider);

            LinearLayout actions = new LinearLayout(QuranIrabActivity.this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            box.addView(actions);

            vh.btnCopy = makeMiniBtn("نسخ");
            vh.btnShare = makeMiniBtn("مشاركة");
            vh.btnMushaf = makeMiniBtn("المصحف");
            vh.btnTajweed = makeMiniBtn("التجويد");
            actions.addView(vh.btnCopy);
            actions.addView(vh.btnShare);
            actions.addView(vh.btnMushaf);
            actions.addView(vh.btnTajweed);

            CurriculumRepository.applyUiFontRecursively(QuranIrabActivity.this, card);
            if (qFont != null) vh.tvAyah.setTypeface(qFont);
            return vh;
        }

        private MaterialButton makeMiniBtn(String text) {
            MaterialButton b = new MaterialButton(QuranIrabActivity.this);
            b.setText(text);
            b.setTextSize(11.5f);
            b.setTypeface(null, Typeface.BOLD);
            b.setCornerRadius(dp(8));
            b.setInsetTop(0);
            b.setInsetBottom(0);
            b.setMinHeight(0);
            b.setMinimumHeight(0);
            b.setPadding(dp(6), dp(6), dp(6), dp(6));
            b.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(QuranIrabActivity.this, R.color.primary_light)));
            b.setTextColor(ContextCompat.getColor(QuranIrabActivity.this, R.color.text_accent_primary));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
            lp.setMarginEnd(dp(5));
            b.setLayoutParams(lp);
            return b;
        }

        @Override
        public void onBindViewHolder(@NonNull VH vh, int position) {
            MushafDatabaseHelper.IrabItem item = items.get(position);
            vh.tvHeader.setText(item.surahName + " • الآية " + item.ayahNumber + " • ص " + item.page + " • ج" + item.juz);
            vh.tvAyah.setText("﴿ " + item.textUthmani + " ﴾");
            vh.tvIrabBody.setTextSize(irabFontSizeSp);
            vh.tvIrabBody.setText(formatIrabSpannable(QuranIrabActivity.this, item.irabText, activeSearchQuery));

            String fullCopy = "﴿ " + item.textUthmani + " ﴾\n[" + item.surahName + ": " + item.ayahNumber
                    + "]\n\nالإعراب الميسّر:\n" + (item.irabText != null ? item.irabText : "");

            vh.btnCopy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("irab", fullCopy));
                    Toast.makeText(QuranIrabActivity.this, "تم نسخ الآية وإعرابها بنجاح.", Toast.LENGTH_SHORT).show();
                }
            });

            vh.btnShare.setOnClickListener(v -> {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_TEXT, fullCopy + "\n— تطبيق مِشكاة التجويد");
                startActivity(Intent.createChooser(share, "مشاركة إعراب الآية"));
            });

            vh.btnMushaf.setOnClickListener(v -> {
                Intent intent = new Intent(QuranIrabActivity.this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                intent.putExtra(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, item.page);
                intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_SURAH_ID, item.surahId);
                intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_AYAH_NUM, item.ayahNumber);
                startActivity(intent);
            });

            vh.btnTajweed.setOnClickListener(v -> {
                Intent intent = new Intent(QuranIrabActivity.this, AdvancedExtractorActivity.class);
                intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_SURAH_ID, item.surahId);
                intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_AYAH_FROM, item.ayahNumber);
                intent.putExtra(AdvancedExtractorActivity.EXTRA_INIT_AYAH_TO, item.ayahNumber);
                startActivity(intent);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
