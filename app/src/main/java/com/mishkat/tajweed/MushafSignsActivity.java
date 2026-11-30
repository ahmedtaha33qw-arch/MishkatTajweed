package com.mishkat.tajweed;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.json.JSONArray;
import org.json.JSONObject;

public class MushafSignsActivity extends AppCompatActivity {

    private JSONArray signsArray;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_mushaf_signs);

        MaterialToolbar toolbar = findViewById(R.id.toolbarSigns);
        toolbar.setNavigationOnClickListener(v -> finish());

        JSONObject root = CurriculumRepository.getRoot(this);
        signsArray = root.optJSONArray("mushaf_signs");
        if (signsArray == null) signsArray = new JSONArray();

        RecyclerView rv = findViewById(R.id.rvSigns);
        rv.setLayoutManager(new LinearLayoutManager(this));
        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));
        rv.setAdapter(new SignsAdapter());
    }

    private void showSignSheet(JSONObject sign) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View v = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_rule_detail, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(this, v);

        TextView tvRule = v.findViewById(R.id.tvSheetRuleName);
        TextView tvSegment = v.findViewById(R.id.tvSheetSegment);
        TextView tvReason = v.findViewById(R.id.tvSheetReason);
        TextView tvSource = v.findViewById(R.id.tvSheetSource);

        GradientDrawable badge = new GradientDrawable();
        badge.setCornerRadius(20f);
        badge.setColor(ContextCompat.getColor(this, R.color.primary));
        tvRule.setBackground(badge);
        tvRule.setText(sign.optString("rule_name"));

        tvSegment.setText(sign.optString("symbol"));
        Typeface qFont = CurriculumRepository.getQuranTypeface(this);
        if (qFont != null) {
            tvSegment.setTypeface(qFont);
            tvSource.setTypeface(qFont);
        }
        tvReason.setText(sign.optString("description"));

        JSONArray examples = sign.optJSONArray("examples");
        StringBuilder sb = new StringBuilder("أمثلة من المصحف: ");
        if (examples != null) {
            for (int i = 0; i < examples.length(); i++) {
                if (i > 0) sb.append("  •  ");
                sb.append(examples.optString(i));
            }
        }
        tvSource.setText(sb.toString());

        dialog.setContentView(v);
        dialog.show();
    }

    private class SignsAdapter extends RecyclerView.Adapter<SignsAdapter.SignVH> {

        @NonNull
        @Override
        public SignVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_sign_card, parent, false);
            CurriculumRepository.applyUiFontRecursively(MushafSignsActivity.this, v);
            return new SignVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull SignVH holder, int position) {
            JSONObject sign = signsArray.optJSONObject(position);
            if (sign == null) return;
            holder.tvSymbol.setText(sign.optString("symbol"));
            Typeface qf = CurriculumRepository.getQuranTypeface(MushafSignsActivity.this);
            if (qf != null) holder.tvSymbol.setTypeface(qf);
            holder.tvRule.setText(sign.optString("rule_name"));
            holder.tvTitle.setText(sign.optString("title"));
            holder.tvDesc.setText(sign.optString("description"));
            holder.itemView.setOnClickListener(v -> showSignSheet(sign));
        }

        @Override
        public int getItemCount() {
            return signsArray.length();
        }

        class SignVH extends RecyclerView.ViewHolder {
            TextView tvSymbol, tvRule, tvTitle, tvDesc;

            SignVH(@NonNull View itemView) {
                super(itemView);
                tvSymbol = itemView.findViewById(R.id.tvSignSymbol);
                tvRule = itemView.findViewById(R.id.tvSignRule);
                tvTitle = itemView.findViewById(R.id.tvSignTitle);
                tvDesc = itemView.findViewById(R.id.tvSignDesc);
            }
        }
    }
}
