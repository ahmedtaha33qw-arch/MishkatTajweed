package com.mishkat.tajweed;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class QuranSearchActivity extends AppCompatActivity {

    private EditText etSearch;
    private TextView tvStatus;
    private RecyclerView rvResults;
    private final List<MushafDatabaseHelper.AyahItem> results = new ArrayList<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SearchAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_quran_search);

        MaterialToolbar toolbar = findViewById(R.id.toolbarSearch);
        toolbar.setNavigationOnClickListener(v -> finish());

        etSearch = findViewById(R.id.etQuranSearch);
        tvStatus = findViewById(R.id.tvSearchStatus);
        rvResults = findViewById(R.id.rvSearchResults);

        adapter = new SearchAdapter();
        rvResults.setLayoutManager(new LinearLayoutManager(this));
        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
        rvResults.setAdapter(adapter);

        findViewById(R.id.btnDoQuranSearch).setOnClickListener(v -> runSearch());
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch();
                return true;
            }
            return false;
        });
    }

    private void runSearch() {
        String raw = etSearch.getText().toString().trim();
        String normalized = CurriculumRepository.normalizeArabicForSearch(raw);
        if (normalized.length() < 2) {
            tvStatus.setText("أدخل حرفين على الأقل للبحث في آيات القرآن الكريم.");
            return;
        }
        tvStatus.setText("جاري البحث...");

        executor.execute(() -> {
            MushafDatabaseHelper helper = MushafDatabaseHelper.getInstance(this);
            boolean ready = helper.ensureReady();
            int totalCount = ready ? helper.countSearchAyahs(normalized) : 0;
            List<MushafDatabaseHelper.AyahItem> hits = ready ? helper.searchAyahs(normalized, 120) : new ArrayList<>();

            runOnUiThread(() -> {
                if (!ready) {
                    tvStatus.setText("قاعدة بيانات المصحف غير مدمجة بعد.");
                    return;
                }
                results.clear();
                results.addAll(hits);
                adapter.notifyDataSetChanged();
                if (totalCount == 0) {
                    tvStatus.setText("لم يُعثر على آيات مطابقة لعبارة «" + raw + "».");
                } else if (totalCount > hits.size()) {
                    tvStatus.setText("وُجد " + totalCount + " آية مطابقة (يُعرض أول " + hits.size() + " نتيجة) — اضغط للفتح في المصحف:");
                } else {
                    tvStatus.setText("وُجد " + totalCount + " آية مطابقة — اضغط على أي آية لفتحها وتظليلها في المصحف:");
                }
            });
        });
    }

    private class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.VH> {
        private final Typeface qFont = CurriculumRepository.getQuranTypeface(QuranSearchActivity.this);

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_search_result, parent, false);
            CurriculumRepository.applyUiFontRecursively(QuranSearchActivity.this, v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            MushafDatabaseHelper.AyahItem a = results.get(position);
            holder.tvSurahAyah.setText(a.surahName + " • آية " + a.ayahNumber);
            holder.tvPageInfo.setText("صفحة " + a.page + " • الجزء " + a.juz);
            holder.tvAyahText.setText(a.textUthmani);
            if (qFont != null) holder.tvAyahText.setTypeface(qFont);

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(QuranSearchActivity.this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                intent.putExtra(MainActivity.EXTRA_OPEN_MUSHAF_PAGE, a.page);
                intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_SURAH_ID, a.surahId);
                intent.putExtra(MainActivity.EXTRA_HIGHLIGHT_AYAH_NUM, a.ayahNumber);
                startActivity(intent);
                finish();
            });
        }

        @Override
        public int getItemCount() {
            return results.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvSurahAyah, tvPageInfo, tvAyahText;

            VH(@NonNull View itemView) {
                super(itemView);
                tvSurahAyah = itemView.findViewById(R.id.tvSearchSurahAyah);
                tvPageInfo = itemView.findViewById(R.id.tvSearchPageInfo);
                tvAyahText = itemView.findViewById(R.id.tvSearchAyahText);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
