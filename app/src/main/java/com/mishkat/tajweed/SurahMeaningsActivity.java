package com.mishkat.tajweed;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SurahMeaningsActivity extends AppCompatActivity {

    private ChipGroup chipGroupSurahs;
    private EditText etSearch;
    private MaterialButton btnSelfTest;
    private TextView tvCount;
    private RecyclerView rvMeanings;

    private final List<MeaningItem> allItems = new ArrayList<>();
    private final List<MeaningItem> filteredItems = new ArrayList<>();
    private final Set<String> revealedKeys = new HashSet<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private int selectedSurahId = 0; // 0 = all
    private boolean selfTestMode = false;
    private MeaningsAdapter adapter;

    private static class MeaningItem {
        int surahId;
        String surahName;
        String term;
        int fallbackPage;
        int ayah;
        String word;
        String meaning;
        String searchable;
        String key;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_surah_meanings);

        MaterialToolbar toolbar = findViewById(R.id.toolbarMeanings);
        toolbar.setNavigationOnClickListener(v -> finish());

        chipGroupSurahs = findViewById(R.id.chipGroupMeaningsSurahs);
        etSearch = findViewById(R.id.etSearchMeanings);
        btnSelfTest = findViewById(R.id.btnSelfTestMode);
        tvCount = findViewById(R.id.tvMeaningsCount);
        rvMeanings = findViewById(R.id.rvMeanings);

        loadMeaningsData();

        adapter = new MeaningsAdapter();
        rvMeanings.setLayoutManager(new LinearLayoutManager(this));
        rvMeanings.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnSelfTest.setOnClickListener(v -> {
            selfTestMode = !selfTestMode;
            revealedKeys.clear();
            btnSelfTest.setText(selfTestMode ? "إظهار المعاني" : "وضع الاختبار");
            adapter.notifyDataSetChanged();
        });

        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
        applyFilter();
    }

    private void loadMeaningsData() {
        JSONObject root = CurriculumRepository.getRoot(this);
        JSONArray surahs = root.optJSONArray("surah_meanings");
        if (surahs == null) return;

        addSurahChip(0, "جميع سور الحفظ");

        for (int i = 0; i < surahs.length(); i++) {
            JSONObject s = surahs.optJSONObject(i);
            if (s == null) continue;
            int sId = s.optInt("surah_id");
            String sName = s.optString("surah_name");
            String term = s.optString("term");
            int startPage = s.optInt("start_page", 1);

            addSurahChip(sId, sName);

            JSONArray entries = s.optJSONArray("entries");
            if (entries == null) continue;
            for (int j = 0; j < entries.length(); j++) {
                JSONObject e = entries.optJSONObject(j);
                if (e == null) continue;
                MeaningItem item = new MeaningItem();
                item.surahId = sId;
                item.surahName = sName;
                item.term = term;
                item.fallbackPage = startPage;
                item.ayah = e.optInt("ayah");
                item.word = e.optString("word");
                item.meaning = e.optString("meaning");
                item.key = sId + "_" + item.ayah + "_" + j;
                item.searchable = CurriculumRepository.normalizeArabicForSearch(item.word + " " + item.meaning + " " + sName);
                allItems.add(item);
            }
        }
    }

    private void addSurahChip(int surahId, String label) {
        Chip chip = new Chip(this);
        chip.setText(label);
        chip.setCheckable(true);
        chip.setChecked(surahId == selectedSurahId);
        chip.setOnClickListener(v -> {
            selectedSurahId = surahId;
            applyFilter();
        });
        chipGroupSurahs.addView(chip);
    }

    private void applyFilter() {
        String q = CurriculumRepository.normalizeArabicForSearch(etSearch.getText().toString());
        filteredItems.clear();
        for (MeaningItem item : allItems) {
            if (selectedSurahId != 0 && item.surahId != selectedSurahId) continue;
            if (!q.isEmpty() && !item.searchable.contains(q)) continue;
            filteredItems.add(item);
        }
        tvCount.setText("عدد المفردات المعروضة: " + filteredItems.size() + " مفردة");
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void openItemInMushaf(MeaningItem item) {
        executor.execute(() -> {
            int page = MushafDatabaseHelper.getInstance(this)
                    .getPageForAyah(item.surahId, item.ayah, item.fallbackPage);
            runOnUiThread(() -> {
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                intent.putExtra(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, page);
                intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_SURAH_ID, item.surahId);
                intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_AYAH_NUM, item.ayah);
                startActivity(intent);
                finish();
            });
        });
    }

    private class MeaningsAdapter extends RecyclerView.Adapter<MeaningsAdapter.VH> {
        private final Typeface qFont = CurriculumRepository.getQuranTypeface(SurahMeaningsActivity.this);

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_meaning_card, parent, false);
            CurriculumRepository.applyUiFontRecursively(SurahMeaningsActivity.this, v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            MeaningItem item = filteredItems.get(position);
            holder.tvBadge.setText(item.surahName + " • آية " + item.ayah);
            holder.tvWord.setText("﴿ " + item.word + " ﴾");
            if (qFont != null) holder.tvWord.setTypeface(qFont);
            holder.tvMeaning.setText(item.meaning);

            boolean hideMeaning = selfTestMode && !revealedKeys.contains(item.key);
            holder.tvMeaning.setVisibility(hideMeaning ? View.GONE : View.VISIBLE);
            holder.tvHiddenHint.setVisibility(hideMeaning ? View.VISIBLE : View.GONE);

            holder.itemView.setOnClickListener(v -> {
                if (!selfTestMode) return;
                if (revealedKeys.contains(item.key)) {
                    revealedKeys.remove(item.key);
                } else {
                    revealedKeys.add(item.key);
                }
                notifyItemChanged(position);
            });

            holder.btnOpenMushaf.setOnClickListener(v -> openItemInMushaf(item));
        }

        @Override
        public int getItemCount() {
            return filteredItems.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvBadge, tvWord, tvMeaning, tvHiddenHint, btnOpenMushaf;

            VH(@NonNull View itemView) {
                super(itemView);
                tvBadge = itemView.findViewById(R.id.tvMeaningSurahBadge);
                tvWord = itemView.findViewById(R.id.tvMeaningWord);
                tvMeaning = itemView.findViewById(R.id.tvMeaningText);
                tvHiddenHint = itemView.findViewById(R.id.tvMeaningHiddenHint);
                btnOpenMushaf = itemView.findViewById(R.id.btnOpenMeaningInMushaf);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
