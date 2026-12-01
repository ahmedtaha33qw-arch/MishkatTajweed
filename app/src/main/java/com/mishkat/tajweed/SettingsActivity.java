package com.mishkat.tajweed;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends AppCompatActivity {

    private static final String DEV_PHONE = "777887799";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.toolbarSettings);
        toolbar.setNavigationOnClickListener(v -> finish());

        findViewById(R.id.btnCallDev).setOnClickListener(v -> {
            Intent dial = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + DEV_PHONE));
            startActivity(dial);
        });

        findViewById(R.id.btnCopyDevPhone).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("phone", DEV_PHONE));
                Toast.makeText(this, "تم نسخ الرقم: " + DEV_PHONE, Toast.LENGTH_SHORT).show();
            }
        });

        Chip chipLight = findViewById(R.id.chipAppLight);
        Chip chipDark = findViewById(R.id.chipAppDark);
        Chip chipSystem = findViewById(R.id.chipAppSystem);
        MaterialSwitch switchKeepOn = findViewById(R.id.switchSettingsKeepScreenOn);
        TextView tvAbout = findViewById(R.id.tvAboutMethodology);

        String currentMode = CurriculumRepository.getAppNightMode(this);
        if ("dark".equals(currentMode)) chipDark.setChecked(true);
        else if ("light".equals(currentMode)) chipLight.setChecked(true);
        else chipSystem.setChecked(true);

        View.OnClickListener modeListener = v -> {
            String newMode = "system";
            if (v == chipDark) newMode = "dark";
            else if (v == chipLight) newMode = "light";
            CurriculumRepository.saveAppNightMode(this, newMode);
            if ("dark".equals(newMode)) {
                CurriculumRepository.saveMushafTheme(this, "dark");
            } else if ("light".equals(newMode)) {
                CurriculumRepository.saveMushafTheme(this, "paper");
            } else {
                CurriculumRepository.saveMushafTheme(this, "");
            }
            MishkatApp.applySavedNightMode(this);
        };
        chipLight.setOnClickListener(modeListener);
        chipDark.setOnClickListener(modeListener);
        chipSystem.setOnClickListener(modeListener);

        switchKeepOn.setChecked(CurriculumRepository.isKeepScreenOn(this));
        switchKeepOn.setOnCheckedChangeListener((buttonView, isChecked) ->
                CurriculumRepository.saveKeepScreenOn(this, isChecked));

        findViewById(R.id.btnResetProgress).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("تأكيد تصفير التقدم")
                        .setMessage("هل تريد مسح جميع درجات اختبارات الوحدات وأفضل سلسلة في بنك الاختبارات اللانهائي؟")
                        .setPositiveButton("نعم، تصفير", (d, w) -> {
                            CurriculumRepository.resetAllQuizProgress(this);
                            Toast.makeText(this, "تم تصفير سجل الاختبارات بنجاح.", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("إلغاء", null)
                        .show());

        CurriculumRepository.applyUiFontRecursively(this, findViewById(android.R.id.content));

        executor.execute(() -> {
            MushafDatabaseHelper helper = MushafDatabaseHelper.getInstance(this);
            String source = helper.getMetaValue("source", "نص عثماني موثق برواية حفص عن عاصم");
            String matchCount = helper.getMetaValue("match_count", "—");
            String irabCount = helper.getMetaValue("irab_count", "6236");
            String aboutText = "تطبيق «مِشكاة التجويد» — الإصدار 1.1.0\n"
                    + "تصميم وبرمجة: طه الحبيشي  |  777887799\n\n"
                    + "• الرواية والطريق: رواية حفص عن عاصم من طريق الشاطبية.\n"
                    + "• المقرر الدراسي: مبني على كتاب «مقرر القرآن الكريم وأحكام التجويد — المستوى الثاني» شاملاً الفصلين الأول والثاني ومعاني كلمات سور الحفظ (الحديد، الصف، محمد).\n"
                    + "• مصدر النص القرآني: " + source + " (114 سورة • 6236 آية • 604 صفحات).\n"
                    + "• التغطية التجويدية في المصحف: 34 حكماً تشمل 10 أحكام مدّ دقيقة ومفصّلة، القلقلة (صغرى وكبرى ومشددة/أكبر)، النون الساكنة والتنوين (بما فيها الإظهار والمستثنيات)، الميم الساكنة، الغنة، أحكام الألف المدية (تفخيماً وترقيقاً)، ولام لفظ الجلالة، وحالات الراء التسع وذات الوجهين وإمالة حفص (إجمالي المواضع المفهرسة: " + matchCount + ").\n"
                    + "• إعراب القرآن الكريم: يضم كتاب «الإعراب الميسّر» مدمجاً بالكامل بدون إنترنت (إجمالي الآيات المعربة: " + irabCount + ") مع البحث النحوي والربط المباشر بكل آية في المصحف.\n"
                    + "• الخرائط الذهنية والمراجعة السريعة: 4 خرائط تشجير بصري تفاعلية مطابقة لمخططات المقرر مع 20 بطاقة مراجعة سريعة للاختبارات.\n"
                    + "• تنبيه علمي: التطبيق وسيلة مساعدة للتدريب والمراجعة، ولا يُغني عن التلقي المباشر والمشافهة على أيدي المشايخ المتقنين.";
            runOnUiThread(() -> tvAbout.setText(aboutText));
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
