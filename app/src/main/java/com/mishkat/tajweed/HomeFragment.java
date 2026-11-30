package com.mishkat.tajweed;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.progressindicator.LinearProgressIndicator;

import org.json.JSONArray;
import org.json.JSONObject;

public class HomeFragment extends Fragment {

    private TextView tvProgressSummary, tvContinueReadingInfo, tvInfiniteQuizMeta;
    private LinearProgressIndicator progressOverall;
    private RecyclerView rvUnits;
    private JSONArray unitsArray;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        JSONObject root = CurriculumRepository.getRoot(requireContext());
        JSONObject meta = root.optJSONObject("meta");
        unitsArray = root.optJSONArray("units");
        if (unitsArray == null) unitsArray = new JSONArray();

        TextView tvHeroTitle = view.findViewById(R.id.tvHeroTitle);
        TextView tvNarration = view.findViewById(R.id.tvNarration);
        tvProgressSummary = view.findViewById(R.id.tvProgressSummary);
        tvContinueReadingInfo = view.findViewById(R.id.tvContinueReadingInfo);
        tvInfiniteQuizMeta = view.findViewById(R.id.tvInfiniteQuizMeta);
        progressOverall = view.findViewById(R.id.progressOverall);
        rvUnits = view.findViewById(R.id.rvUnits);

        if (meta != null) {
            tvHeroTitle.setText(meta.optString("app_title", getString(R.string.app_name)));
            tvNarration.setText(meta.optString("narration", ""));
        }

        view.findViewById(R.id.cardContinueReading).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openMushafTab();
            }
        });

        view.findViewById(R.id.cardInfiniteQuizShortcut).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), InfiniteQuizActivity.class)));

        view.findViewById(R.id.cardAdvExtractorShortcut).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AdvancedExtractorActivity.class)));

        view.findViewById(R.id.cardMushafShortcut).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openMushafTab();
            }
        });

        view.findViewById(R.id.cardMeaningsShortcut).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SurahMeaningsActivity.class)));

        view.findViewById(R.id.cardSearchShortcut).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), QuranSearchActivity.class)));

        view.findViewById(R.id.cardSignsShortcut).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), MushafSignsActivity.class)));

        view.findViewById(R.id.cardDevCreditHome).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));

        rvUnits.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvUnits.setAdapter(new UnitsAdapter());

        CurriculumRepository.applyUiFontRecursively(requireContext(), view);
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshProgress();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) {
            refreshProgress();
        }
    }

    private void refreshProgress() {
        if (!isAdded()) return;
        int pct = CurriculumRepository.calculateOverallProgress(requireContext());
        tvProgressSummary.setText("نسبة الإنجاز الكلية: " + pct + "%");
        progressOverall.setProgress(pct);

        int lastPage = CurriculumRepository.getLastMushafPage(requireContext());
        String lastSurah = CurriculumRepository.getLastMushafSurahName(requireContext());
        tvContinueReadingInfo.setText("الصفحة " + lastPage + " • " + lastSurah);

        int bestStreak = CurriculumRepository.getInfiniteQuizBestStreak(requireContext());
        tvInfiniteQuizMeta.setText("تدرّب على آيات حقيقية بتظليل الحكم • أفضل سلسلة: " + bestStreak);

        if (rvUnits != null && rvUnits.getAdapter() != null) {
            rvUnits.getAdapter().notifyDataSetChanged();
        }
    }

    private class UnitsAdapter extends RecyclerView.Adapter<UnitsAdapter.UnitVH> {

        @NonNull
        @Override
        public UnitVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_unit_card, parent, false);
            CurriculumRepository.applyUiFontRecursively(requireContext(), v);
            return new UnitVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull UnitVH holder, int position) {
            JSONObject unit = unitsArray.optJSONObject(position);
            if (unit == null) return;

            String unitId = unit.optString("id");
            int order = unit.optInt("order", position + 1);
            String title = unit.optString("title");
            String subtitle = unit.optString("subtitle");
            JSONArray lessons = unit.optJSONArray("lessons");
            JSONArray quiz = unit.optJSONArray("quiz");
            int lessonCount = lessons != null ? lessons.length() : 0;
            int quizCount = quiz != null ? quiz.length() : 0;

            holder.tvNumber.setText(String.valueOf(order));
            holder.tvTitle.setText(title);
            holder.tvSubtitle.setText(subtitle);

            int bestScore = CurriculumRepository.getQuizBestScore(requireContext(), unitId);
            String scoreText = bestScore >= 0
                    ? " • أفضل درجة: " + bestScore + "/" + quizCount
                    : " • اختبار من " + quizCount + " أسئلة";
            holder.tvMeta.setText(lessonCount + " دروس" + scoreText);

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), UnitLessonsActivity.class);
                intent.putExtra("unit_index", position);
                startActivity(intent);
            });
        }

        @Override
        public int getItemCount() {
            return unitsArray.length();
        }

        class UnitVH extends RecyclerView.ViewHolder {
            TextView tvNumber, tvTitle, tvSubtitle, tvMeta;

            UnitVH(@NonNull View itemView) {
                super(itemView);
                tvNumber = itemView.findViewById(R.id.tvUnitNumber);
                tvTitle = itemView.findViewById(R.id.tvUnitTitle);
                tvSubtitle = itemView.findViewById(R.id.tvUnitSubtitle);
                tvMeta = itemView.findViewById(R.id.tvUnitMeta);
            }
        }
    }
}
