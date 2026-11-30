package com.mishkat.tajweed;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_OPEN_EXTRACTOR_SURAH = "open_extractor_surah";
    public static final String EXTRA_OPEN_EXTRACTOR_RULE = "open_extractor_rule";
    public static final String EXTRA_OPEN_MUSHAF_PAGE = "open_mushaf_page";
    public static final String EXTRA_HIGHLIGHT_SURAH_ID = "highlight_surah_id";
    public static final String EXTRA_HIGHLIGHT_AYAH_NUM = "highlight_ayah_num";

    private static final String TAG_HOME = "tab_home";
    private static final String TAG_MUSHAF = "tab_mushaf";
    private static final String TAG_EXTRACTOR = "tab_extractor";
    private static final String TAG_TRACKER = "tab_tracker";
    private static final String STATE_ACTIVE_TAB = "active_tab_id";

    private BottomNavigationView bottomNav;
    private MaterialToolbar toolbar;

    private HomeFragment homeFrag;
    private MushafFragment mushafFrag;
    private ExtractorFragment extractorFrag;
    private TrackerFragment trackerFrag;
    private Fragment activeFragment;

    private int pendingExtractorSurahId = -1;
    private String pendingExtractorRule = null;
    private int pendingMushafPage = -1;
    private int pendingHighlightSurahId = -1;
    private int pendingHighlightAyahNum = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_main);

        toolbar = findViewById(R.id.topToolbar);
        bottomNav = findViewById(R.id.bottomNav);

        // Restore cached fragments after configuration change (e.g. rotation / theme switch)
        FragmentManager fm = getSupportFragmentManager();
        homeFrag = (HomeFragment) fm.findFragmentByTag(TAG_HOME);
        mushafFrag = (MushafFragment) fm.findFragmentByTag(TAG_MUSHAF);
        extractorFrag = (ExtractorFragment) fm.findFragmentByTag(TAG_EXTRACTOR);
        trackerFrag = (TrackerFragment) fm.findFragmentByTag(TAG_TRACKER);

        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_settings) {
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
            }
            return false;
        });

        toolbar.setNavigationOnClickListener(v -> handleBackAction());

        bottomNav.setOnItemSelectedListener(item -> {
            setFullScreenChromeVisible(true);
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                toolbar.setTitle(getString(R.string.app_name));
                updateToolbarBackButton(false);
                switchToTab(TAG_HOME);
                return true;
            } else if (id == R.id.nav_mushaf) {
                toolbar.setTitle("المصحف المبين للتجويد");
                updateToolbarBackButton(true);
                switchToTab(TAG_MUSHAF);
                dispatchPendingMushafLink();
                return true;
            } else if (id == R.id.nav_extractor) {
                toolbar.setTitle("استخراج أحكام التجويد");
                updateToolbarBackButton(true);
                switchToTab(TAG_EXTRACTOR);
                dispatchPendingExtractorLink();
                return true;
            } else if (id == R.id.nav_tracker) {
                toolbar.setTitle("متابع الحفظ والتلاوة");
                updateToolbarBackButton(true);
                switchToTab(TAG_TRACKER);
                return true;
            }
            return false;
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackAction();
            }
        });

        CurriculumRepository.applyUiFontRecursively(this, toolbar);
        CurriculumRepository.applyUiFontRecursively(this, bottomNav);

        handleDeepLinkIntent(getIntent());

        if (savedInstanceState == null) {
            if (pendingMushafPage > 0) {
                bottomNav.setSelectedItemId(R.id.nav_mushaf);
            } else if (pendingExtractorSurahId > 0) {
                bottomNav.setSelectedItemId(R.id.nav_extractor);
            } else {
                bottomNav.setSelectedItemId(R.id.nav_home);
            }
        } else {
            int savedTab = savedInstanceState.getInt(STATE_ACTIVE_TAB, R.id.nav_home);
            bottomNav.setSelectedItemId(savedTab);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (bottomNav != null) {
            outState.putInt(STATE_ACTIVE_TAB, bottomNav.getSelectedItemId());
        }
    }

    private void switchToTab(String tag) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction ft = fm.beginTransaction();

        Fragment target = null;
        if (TAG_HOME.equals(tag)) {
            if (homeFrag == null) {
                homeFrag = new HomeFragment();
                ft.add(R.id.fragmentContainer, homeFrag, TAG_HOME);
            }
            target = homeFrag;
        } else if (TAG_MUSHAF.equals(tag)) {
            if (mushafFrag == null) {
                mushafFrag = new MushafFragment();
                if (pendingMushafPage > 0) {
                    Bundle args = new Bundle();
                    args.putInt(EXTRA_OPEN_MUSHAF_PAGE, pendingMushafPage);
                    if (pendingHighlightSurahId > 0 && pendingHighlightAyahNum > 0) {
                        args.putInt(EXTRA_HIGHLIGHT_SURAH_ID, pendingHighlightSurahId);
                        args.putInt(EXTRA_HIGHLIGHT_AYAH_NUM, pendingHighlightAyahNum);
                    }
                    mushafFrag.setArguments(args);
                    pendingMushafPage = -1;
                    pendingHighlightSurahId = -1;
                    pendingHighlightAyahNum = -1;
                }
                ft.add(R.id.fragmentContainer, mushafFrag, TAG_MUSHAF);
            }
            target = mushafFrag;
        } else if (TAG_EXTRACTOR.equals(tag)) {
            if (extractorFrag == null) {
                extractorFrag = new ExtractorFragment();
                if (pendingExtractorSurahId > 0) {
                    Bundle args = new Bundle();
                    args.putInt(EXTRA_OPEN_EXTRACTOR_SURAH, pendingExtractorSurahId);
                    if (pendingExtractorRule != null) {
                        args.putString(EXTRA_OPEN_EXTRACTOR_RULE, pendingExtractorRule);
                    }
                    extractorFrag.setArguments(args);
                    pendingExtractorSurahId = -1;
                    pendingExtractorRule = null;
                }
                ft.add(R.id.fragmentContainer, extractorFrag, TAG_EXTRACTOR);
            }
            target = extractorFrag;
        } else if (TAG_TRACKER.equals(tag)) {
            if (trackerFrag == null) {
                trackerFrag = new TrackerFragment();
                ft.add(R.id.fragmentContainer, trackerFrag, TAG_TRACKER);
            }
            target = trackerFrag;
        }

        if (homeFrag != null && homeFrag != target) ft.hide(homeFrag);
        if (mushafFrag != null && mushafFrag != target) ft.hide(mushafFrag);
        if (extractorFrag != null && extractorFrag != target) ft.hide(extractorFrag);
        if (trackerFrag != null && trackerFrag != target) ft.hide(trackerFrag);

        if (target != null) {
            ft.show(target);
            activeFragment = target;
        }
        ft.commitAllowingStateLoss();
    }

    private void dispatchPendingMushafLink() {
        if (pendingMushafPage > 0 && mushafFrag != null) {
            int p = pendingMushafPage;
            int sid = pendingHighlightSurahId;
            int anum = pendingHighlightAyahNum;
            pendingMushafPage = -1;
            pendingHighlightSurahId = -1;
            pendingHighlightAyahNum = -1;
            mushafFrag.navigateToPage(p, sid, anum);
        }
    }

    private void dispatchPendingExtractorLink() {
        if (pendingExtractorSurahId > 0 && extractorFrag != null) {
            int sid = pendingExtractorSurahId;
            String rule = pendingExtractorRule;
            pendingExtractorSurahId = -1;
            pendingExtractorRule = null;
            extractorFrag.applyDeepLink(sid, rule);
        }
    }

    private void updateToolbarBackButton(boolean showBack) {
        if (toolbar == null) return;
        if (showBack) {
            toolbar.setNavigationIcon(R.drawable.ic_back_rtl);
        } else {
            toolbar.setNavigationIcon(null);
        }
    }

    private void handleBackAction() {
        if (activeFragment instanceof MushafFragment && ((MushafFragment) activeFragment).exitFullScreenIfActive()) {
            return;
        }
        if (bottomNav != null && bottomNav.getSelectedItemId() != R.id.nav_home) {
            bottomNav.setSelectedItemId(R.id.nav_home);
            return;
        }
        finish();
    }

    public void setFullScreenChromeVisible(boolean visible) {
        if (toolbar != null) {
            toolbar.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        if (bottomNav != null) {
            bottomNav.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleDeepLinkIntent(intent);
        if (pendingMushafPage > 0) {
            if (bottomNav.getSelectedItemId() == R.id.nav_mushaf) {
                setFullScreenChromeVisible(true);
                toolbar.setTitle("المصحف المبين للتجويد");
                updateToolbarBackButton(true);
                dispatchPendingMushafLink();
            } else {
                bottomNav.setSelectedItemId(R.id.nav_mushaf);
            }
        } else if (pendingExtractorSurahId > 0) {
            if (bottomNav.getSelectedItemId() == R.id.nav_extractor) {
                setFullScreenChromeVisible(true);
                toolbar.setTitle("استخراج أحكام التجويد");
                updateToolbarBackButton(true);
                dispatchPendingExtractorLink();
            } else {
                bottomNav.setSelectedItemId(R.id.nav_extractor);
            }
        }
    }

    private void handleDeepLinkIntent(Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra(EXTRA_OPEN_EXTRACTOR_SURAH)) {
            pendingExtractorSurahId = intent.getIntExtra(EXTRA_OPEN_EXTRACTOR_SURAH, -1);
            pendingExtractorRule = intent.getStringExtra(EXTRA_OPEN_EXTRACTOR_RULE);
            intent.removeExtra(EXTRA_OPEN_EXTRACTOR_SURAH);
            intent.removeExtra(EXTRA_OPEN_EXTRACTOR_RULE);
        }
        if (intent.hasExtra(EXTRA_OPEN_MUSHAF_PAGE)) {
            pendingMushafPage = intent.getIntExtra(EXTRA_OPEN_MUSHAF_PAGE, -1);
            pendingHighlightSurahId = intent.getIntExtra(EXTRA_HIGHLIGHT_SURAH_ID, -1);
            pendingHighlightAyahNum = intent.getIntExtra(EXTRA_HIGHLIGHT_AYAH_NUM, -1);
            intent.removeExtra(EXTRA_OPEN_MUSHAF_PAGE);
            intent.removeExtra(EXTRA_HIGHLIGHT_SURAH_ID);
            intent.removeExtra(EXTRA_HIGHLIGHT_AYAH_NUM);
        }
    }

    public void openMushafTab() {
        bottomNav.setSelectedItemId(R.id.nav_mushaf);
    }

    public void openMushafAtPage(int page) {
        CurriculumRepository.saveLastMushafPage(this, page);
        pendingMushafPage = page;
        pendingHighlightSurahId = -1;
        pendingHighlightAyahNum = -1;
        if (bottomNav.getSelectedItemId() == R.id.nav_mushaf) {
            dispatchPendingMushafLink();
        } else {
            bottomNav.setSelectedItemId(R.id.nav_mushaf);
        }
    }
}
