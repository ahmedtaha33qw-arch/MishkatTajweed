package com.mishkat.tajweed;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.ArrayList;
import java.util.List;

public class PickerBottomSheetHelper {

    public interface OnItemSelected {
        void onSelected(PickerEntry entry);
    }

    public static class PickerEntry {
        public String id;
        public int intValue;
        public String title;
        public String subtitle;
        public String trailing;
        public String badgeText;
        public String dotColorHex;
        public String searchable;
        public boolean selected;
    }

    public static void showSurahPicker(Context context,
                                       List<MushafDatabaseHelper.SurahInfo> surahs,
                                       boolean includeAllMushaf,
                                       int selectedSurahId,
                                       OnItemSelected callback) {
        List<PickerEntry> entries = new ArrayList<>();
        if (includeAllMushaf) {
            PickerEntry all = new PickerEntry();
            all.id = "0";
            all.intValue = 0;
            all.title = "المصحف كاملاً (114 سورة)";
            all.subtitle = "البحث في جميع سور وآيات القرآن الكريم";
            all.badgeText = "الكل";
            all.searchable = CurriculumRepository.normalizeArabicForSearch("المصحف كاملا الكل جميع السور 0");
            all.selected = (selectedSurahId == 0);
            entries.add(all);
        }
        if (surahs != null) {
            for (MushafDatabaseHelper.SurahInfo s : surahs) {
                PickerEntry e = new PickerEntry();
                e.id = String.valueOf(s.id);
                e.intValue = s.id;
                e.title = s.nameAr;
                e.subtitle = s.revelationType + " • " + s.ayahCount + " آية";
                e.trailing = "ص " + s.startPage;
                e.badgeText = String.valueOf(s.id);
                e.searchable = s.nameClean + " " + s.id + " " + s.revelationType;
                e.selected = (s.id == selectedSurahId);
                entries.add(e);
            }
        }
        showPickerSheet(
                context,
                "اختر السورة أو النطاق",
                "ابحث باسم السورة أو رقمها للاختيار السريع",
                "ابحث باسم السورة أو رقمها...",
                true,
                entries,
                callback
        );
    }

    public static void showRulePicker(Context context,
                                      List<MushafDatabaseHelper.RuleInfo> rules,
                                      String selectedRuleCode,
                                      OnItemSelected callback) {
        List<PickerEntry> entries = new ArrayList<>();

        PickerEntry all = new PickerEntry();
        all.id = "ALL";
        all.title = "جميع الأحكام";
        all.subtitle = "عرض كل أحكام التجويد في النطاق المحدد";
        all.dotColorHex = "#0F5C4A";
        all.searchable = CurriculumRepository.normalizeArabicForSearch("جميع الاحكام الكل");
        all.selected = "ALL".equals(selectedRuleCode);
        entries.add(all);

        PickerEntry maddGroup = new PickerEntry();
        maddGroup.id = MushafDatabaseHelper.FILTER_MADD_GROUP;
        maddGroup.title = "أحكام المدود (الكل — 10 أنواع)";
        maddGroup.subtitle = "اللازم، المتصل، المنفصل، الصلة، العارض، اللين، البدل، العوض، الطبيعي";
        maddGroup.dotColorHex = "#DC2626";
        maddGroup.searchable = CurriculumRepository.normalizeArabicForSearch("احكام المدود الكل مد لازم متصل منفصل صلة عارض لين بدل عوض طبيعي");
        maddGroup.selected = MushafDatabaseHelper.FILTER_MADD_GROUP.equals(selectedRuleCode);
        entries.add(maddGroup);

        PickerEntry qalqalahGroup = new PickerEntry();
        qalqalahGroup.id = MushafDatabaseHelper.FILTER_QALQALAH_GROUP;
        qalqalahGroup.title = "القلقلة (صغرى وكبرى ومشددة)";
        qalqalahGroup.subtitle = "قلقلة صغرى (وسط/وصل) وقلقلة كبرى (رأس آية / وقف / مشددة)";
        qalqalahGroup.dotColorHex = "#1D4ED8";
        qalqalahGroup.searchable = CurriculumRepository.normalizeArabicForSearch("القلقلة صغرى كبرى اكبر مشددة قطب جد");
        qalqalahGroup.selected = MushafDatabaseHelper.FILTER_QALQALAH_GROUP.equals(selectedRuleCode);
        entries.add(qalqalahGroup);

        PickerEntry tafkheemGroup = new PickerEntry();
        tafkheemGroup.id = MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP;
        tafkheemGroup.title = "التفخيم والترقيق (الألف والراء والجلالة)";
        tafkheemGroup.subtitle = "الألف المدية، حالات الراء التسع وذات الوجهين، ولام لفظ الجلالة";
        tafkheemGroup.dotColorHex = "#7C2D12";
        tafkheemGroup.searchable = CurriculumRepository.normalizeArabicForSearch("التفخيم والترقيق الالف الراء لفظ الجلالة");
        tafkheemGroup.selected = MushafDatabaseHelper.FILTER_TAFKHEEM_GROUP.equals(selectedRuleCode);
        entries.add(tafkheemGroup);

        if (rules != null) {
            for (MushafDatabaseHelper.RuleInfo r : rules) {
                PickerEntry e = new PickerEntry();
                e.id = r.code;
                e.title = r.nameAr;
                e.subtitle = r.category;
                e.dotColorHex = r.colorHex;
                e.searchable = CurriculumRepository.normalizeArabicForSearch(r.nameAr + " " + r.category);
                e.selected = r.code.equals(selectedRuleCode);
                entries.add(e);
            }
        }

        showPickerSheet(
                context,
                "اختر الحكم التجويدي",
                "مرتّبة ومُرمّزة بألوان المصحف المبين",
                "ابحث باسم الحكم أو الباب...",
                true,
                entries,
                callback
        );
    }

    public static void showTopicPicker(Context context,
                                       String selectedTopicCode,
                                       OnItemSelected callback) {
        String[][] specs = {
                {MushafDatabaseHelper.QUIZ_TOPIC_ALL, "جميع الأحكام (شامل)", "اختبار متنوع في كافة أبواب التجويد", "#0F5C4A"},
                {MushafDatabaseHelper.QUIZ_TOPIC_NOON, "أحكام النون الساكنة والتنوين", "الإظهار، الإدغام، الإقلاب، الإخفاء، المطلق", "#16A34A"},
                {MushafDatabaseHelper.QUIZ_TOPIC_MEEM, "أحكام الميم الساكنة", "الإدغام الشفوي، الإخفاء الشفوي، الإظهار الشفوي", "#0E7490"},
                {MushafDatabaseHelper.QUIZ_TOPIC_MADD, "أحكام المدود", "اللازم، المتصل، المنفصل، الصلة الكبرى/الصغرى، العارض، اللين، البدل، العوض، الطبيعي", "#DC2626"},
                {MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM, "التفخيم والترقيق (الألف والراء والجلالة)", "الألف المدية، حالات الراء التسع وذات الوجهين، ولام لفظ الجلالة", "#7C2D12"},
                {MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH, "القلقلة (صغرى وكبرى)", "تمييز القلقلة الصغرى من القلقلة الكبرى والكبرى المشددة", "#1D4ED8"},
                {MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH_GHUNNAH, "القلقلة والغنة والإدغام", "القلقلة الصغرى والكبرى، الغنة المشددة، المتجانسين، المتقاربين", "#0EA5E9"}
        };

        List<PickerEntry> entries = new ArrayList<>();
        for (String[] sp : specs) {
            PickerEntry e = new PickerEntry();
            e.id = sp[0];
            e.title = sp[1];
            e.subtitle = sp[2];
            e.dotColorHex = sp[3];
            e.searchable = CurriculumRepository.normalizeArabicForSearch(sp[1] + " " + sp[2]);
            e.selected = sp[0].equals(selectedTopicCode);
            entries.add(e);
        }

        showPickerSheet(
                context,
                "اختر باب التجويد للتدريب",
                "توليد أسئلة لا نهائية من آيات المصحف في الباب المختار",
                "",
                false,
                entries,
                callback
        );
    }


    public static void showAdvancedCategoryPicker(Context context,
                                                  String selectedCategoryCode,
                                                  OnItemSelected callback) {
        String[][] specs = {
                {MushafDatabaseHelper.QUIZ_TOPIC_ALL, "جميع الأبواب (شامل)", "استخراج جميع أحكام التجويد في النطاق", "#0F5C4A"},
                {MushafDatabaseHelper.QUIZ_TOPIC_NOON, "النون الساكنة والتنوين", "مع تصفية فرعية: النون الساكنة (كلمة / كلمتين) أو التنوين", "#16A34A"},
                {MushafDatabaseHelper.QUIZ_TOPIC_MEEM, "أحكام الميم الساكنة", "الإدغام الشفوي، الإخفاء الشفوي، الإظهار (وأشد إظهاراً)", "#0E7490"},
                {MushafDatabaseHelper.QUIZ_TOPIC_MADD, "أحكام المدود", "اللازم، المتصل، المنفصل، الصلة الكبرى/الصغرى، العارض، اللين، البدل، العوض، الطبيعي", "#DC2626"},
                {MushafDatabaseHelper.QUIZ_TOPIC_RAA, "أحكام الراء (الحالات التسع وذات الوجهين)", "التفخيم (5 حالات)، الترقيق (4 حالات + الإمالة)، ذات الوجهين", "#7C2D12"},
                {MushafDatabaseHelper.QUIZ_TOPIC_ALIF, "الألف المدية (تفخيماً وترقيقاً)", "تتبع ما قبلها: تفخيم بعد الاستعلاء والراء المفخمة، وترقيق بعد الاستفال", "#9A3412"},
                {MushafDatabaseHelper.QUIZ_TOPIC_JALALAH, "لام لفظ الجلالة (الله / اللهم)", "التفخيم (بعد فتح/ضم/ابتداء) والترقيق (بعد كسر/تنوين/لله)", "#1E3A8A"},
                {MushafDatabaseHelper.QUIZ_TOPIC_TAFKHEEM, "التفخيم والترقيق معاً (الألف والراء والجلالة)", "جمع أحكام الألف المدية والراء ولام لفظ الجلالة في جدول واحد", "#7E22CE"},
                {MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH, "أحكام القلقلة (صغرى وكبرى ومشددة)", "تصفية دقيقة لمراتب القلقلة: وسط الكلمة، وصلاً، رأس آية، وقف، ومشددة (أكبر)", "#1D4ED8"},
                {MushafDatabaseHelper.QUIZ_TOPIC_QALQALAH_GHUNNAH, "القلقلة والغنة والإدغام", "القلقلة الصغرى والكبرى، الغنة المشددة، المتجانسين، المتقاربين", "#0EA5E9"}
        };

        List<PickerEntry> entries = new ArrayList<>();
        for (String[] sp : specs) {
            PickerEntry e = new PickerEntry();
            e.id = sp[0];
            e.title = sp[1];
            e.subtitle = sp[2];
            e.dotColorHex = sp[3];
            e.searchable = CurriculumRepository.normalizeArabicForSearch(sp[1] + " " + sp[2]);
            e.selected = sp[0].equals(selectedCategoryCode);
            entries.add(e);
        }

        showPickerSheet(
                context,
                "اختر باب التجويد الرئيسي",
                "تتحدّث قائمة الأحكام والحالات الفرعية تلقائياً بحسب الباب",
                "",
                false,
                entries,
                callback
        );
    }

    public static void showScopedRulePicker(Context context,
                                            String categoryCode,
                                            List<MushafDatabaseHelper.RuleInfo> allRules,
                                            String selectedRuleCode,
                                            OnItemSelected callback) {
        List<String> allowed = MushafDatabaseHelper.QUIZ_TOPIC_ALL.equals(categoryCode)
                ? null
                : MushafDatabaseHelper.getRuleCodesForQuizTopic(categoryCode);

        List<PickerEntry> entries = new ArrayList<>();
        PickerEntry all = new PickerEntry();
        all.id = "ALL";
        all.title = "جميع أحكام الباب";
        all.subtitle = "عرض كل الأحكام التابعة للباب المختار";
        all.dotColorHex = "#0F5C4A";
        all.searchable = CurriculumRepository.normalizeArabicForSearch("جميع احكام الباب الكل");
        all.selected = "ALL".equals(selectedRuleCode);
        entries.add(all);

        if (allRules != null) {
            for (MushafDatabaseHelper.RuleInfo r : allRules) {
                if (allowed != null && !allowed.contains(r.code)) continue;
                PickerEntry e = new PickerEntry();
                e.id = r.code;
                e.title = r.nameAr;
                e.subtitle = r.category;
                e.dotColorHex = r.colorHex;
                e.searchable = CurriculumRepository.normalizeArabicForSearch(r.nameAr + " " + r.category);
                e.selected = r.code.equals(selectedRuleCode);
                entries.add(e);
            }
        }

        showPickerSheet(
                context,
                "اختر الحكم التفصيلي",
                "ابحث باسم الحكم أو اختر من القائمة",
                "ابحث باسم الحكم...",
                entries.size() > 7,
                entries,
                callback
        );
    }

    private static void showPickerSheet(Context context,
                                        String title,
                                        String subtitle,
                                        String searchHint,
                                        boolean showSearch,
                                        List<PickerEntry> allEntries,
                                        OnItemSelected callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View v = LayoutInflater.from(context).inflate(R.layout.bottom_sheet_picker_list, null);
        v.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        CurriculumRepository.applyUiFontRecursively(context, v);

        TextView tvTitle = v.findViewById(R.id.tvPickerTitle);
        TextView tvSub = v.findViewById(R.id.tvPickerSubtitle);
        TextView btnClose = v.findViewById(R.id.btnPickerClose);
        EditText etSearch = v.findViewById(R.id.etPickerSearch);
        RecyclerView rv = v.findViewById(R.id.rvPickerItems);

        tvTitle.setText(title);
        tvSub.setText(subtitle);
        btnClose.setOnClickListener(x -> dialog.dismiss());

        final List<PickerEntry> filtered = new ArrayList<>(allEntries);
        final PickerAdapter adapter = new PickerAdapter(context, filtered, entry -> {
            dialog.dismiss();
            if (callback != null) callback.onSelected(entry);
        });
        rv.setLayoutManager(new LinearLayoutManager(context));
        rv.setAdapter(adapter);

        if (showSearch) {
            etSearch.setVisibility(View.VISIBLE);
            etSearch.setHint(searchHint);
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void afterTextChanged(Editable s) {}
                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String q = CurriculumRepository.normalizeArabicForSearch(s.toString());
                    filtered.clear();
                    for (PickerEntry e : allEntries) {
                        if (q.isEmpty() || (e.searchable != null && e.searchable.contains(q))) {
                            filtered.add(e);
                        }
                    }
                    adapter.notifyDataSetChanged();
                }
            });
        } else {
            etSearch.setVisibility(View.GONE);
        }

        dialog.setContentView(v);
        dialog.show();
    }

    private static class PickerAdapter extends RecyclerView.Adapter<PickerAdapter.VH> {
        private final Context context;
        private final List<PickerEntry> items;
        private final OnItemSelected listener;

        PickerAdapter(Context context, List<PickerEntry> items, OnItemSelected listener) {
            this.context = context;
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_picker_row, parent, false);
            CurriculumRepository.applyUiFontRecursively(context, v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            PickerEntry item = items.get(position);
            holder.root.setBackgroundResource(item.selected ? R.drawable.bg_picker_selected : R.drawable.bg_example_box);
            holder.ivCheck.setVisibility(item.selected ? View.VISIBLE : View.GONE);

            if (item.badgeText != null && !item.badgeText.isEmpty()) {
                holder.tvBadge.setVisibility(View.VISIBLE);
                holder.tvBadge.setText(item.badgeText);
                holder.viewDot.setVisibility(View.GONE);
            } else if (item.dotColorHex != null && !item.dotColorHex.isEmpty()) {
                holder.tvBadge.setVisibility(View.GONE);
                holder.viewDot.setVisibility(View.VISIBLE);
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                try {
                    dot.setColor(Color.parseColor(item.dotColorHex));
                } catch (Exception e) {
                    dot.setColor(ContextCompat.getColor(context, R.color.primary));
                }
                holder.viewDot.setBackground(dot);
            } else {
                holder.tvBadge.setVisibility(View.GONE);
                holder.viewDot.setVisibility(View.GONE);
            }

            holder.tvTitle.setText(item.title);
            if (item.subtitle != null && !item.subtitle.isEmpty()) {
                holder.tvSub.setVisibility(View.VISIBLE);
                holder.tvSub.setText(item.subtitle);
            } else {
                holder.tvSub.setVisibility(View.GONE);
            }

            if (item.trailing != null && !item.trailing.isEmpty()) {
                holder.tvTrailing.setVisibility(View.VISIBLE);
                holder.tvTrailing.setText(item.trailing);
            } else {
                holder.tvTrailing.setVisibility(View.GONE);
            }

            holder.itemView.setOnClickListener(v -> listener.onSelected(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            View root, viewDot;
            TextView tvBadge, tvTitle, tvSub, tvTrailing;
            ImageView ivCheck;

            VH(@NonNull View itemView) {
                super(itemView);
                root = itemView.findViewById(R.id.pickerRowRoot);
                tvBadge = itemView.findViewById(R.id.tvPickerBadge);
                viewDot = itemView.findViewById(R.id.viewPickerDot);
                tvTitle = itemView.findViewById(R.id.tvPickerItemTitle);
                tvSub = itemView.findViewById(R.id.tvPickerItemSub);
                tvTrailing = itemView.findViewById(R.id.tvPickerTrailing);
                ivCheck = itemView.findViewById(R.id.ivPickerCheck);
            }
        }
    }
}
