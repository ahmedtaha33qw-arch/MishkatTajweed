package com.mishkat.tajweed;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.progressindicator.LinearProgressIndicator;

import org.json.JSONArray;
import org.json.JSONObject;

public class TrackerFragment extends Fragment {

    private TextView tvTrackerPercent;
    private LinearProgressIndicator progressTracker;
    private JSONArray memArray;
    private JSONArray recArray;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_tracker, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvTrackerPercent = view.findViewById(R.id.tvTrackerPercent);
        progressTracker = view.findViewById(R.id.progressTracker);
        LinearLayout memContainer = view.findViewById(R.id.memorizationContainer);
        LinearLayout recContainer = view.findViewById(R.id.recitationContainer);
        TextView tvReciterName = view.findViewById(R.id.tvReciterName);
        TextView tvReciterReason = view.findViewById(R.id.tvReciterReason);

        view.findViewById(R.id.btnOpenMeaningsFromTracker).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SurahMeaningsActivity.class)));

        JSONObject root = CurriculumRepository.getRoot(requireContext());
        JSONObject tracker = root.optJSONObject("tracker");
        memArray = tracker != null ? tracker.optJSONArray("memorization") : new JSONArray();
        recArray = tracker != null ? tracker.optJSONArray("recitation") : new JSONArray();
        if (memArray == null) memArray = new JSONArray();
        if (recArray == null) recArray = new JSONArray();

        populateCheckboxes(memContainer, memArray);
        populateCheckboxes(recContainer, recArray);

        JSONObject meta = root.optJSONObject("meta");
        JSONObject reciter = meta != null ? meta.optJSONObject("recommended_reciter") : null;
        if (reciter != null) {
            tvReciterName.setText("توصية الاستماع: " + reciter.optString("name"));
            tvReciterReason.setText(reciter.optString("reason"));
        }

        CurriculumRepository.applyUiFontRecursively(requireContext(), view);
        updateTrackerProgress();
    }

    private void populateCheckboxes(LinearLayout container, JSONArray items) {
        container.removeAllViews();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("id");
            String title = item.optString("title");

            CheckBox cb = new CheckBox(requireContext());
            cb.setText(title);
            cb.setTextSize(15);
            cb.setPadding(8, 14, 8, 14);
            cb.setChecked(CurriculumRepository.isTrackerItemDone(requireContext(), id));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                CurriculumRepository.setTrackerItemDone(requireContext(), id, isChecked);
                updateTrackerProgress();
            });
            container.addView(cb);
        }
    }

    private void updateTrackerProgress() {
        int total = memArray.length() + recArray.length();
        int done = 0;
        for (int i = 0; i < memArray.length(); i++) {
            if (CurriculumRepository.isTrackerItemDone(requireContext(), memArray.optJSONObject(i).optString("id"))) {
                done++;
            }
        }
        for (int i = 0; i < recArray.length(); i++) {
            if (CurriculumRepository.isTrackerItemDone(requireContext(), recArray.optJSONObject(i).optString("id"))) {
                done++;
            }
        }
        int pct = total == 0 ? 0 : Math.round((done * 100f) / total);
        tvTrackerPercent.setText("إنجاز المقرر العملي: " + pct + "% (" + done + " من " + total + ")");
        progressTracker.setProgress(pct);
    }
}
