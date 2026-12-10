package com.ghostboost.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GhostBoostMain extends Activity {

    private static final String PREFS = "ghostboost_prefs";
    private static final String KEY_LAST_LABEL = "last_game_label";
    private static final String KEY_LAST_PKG = "last_game_pkg";
    private static final String KEY_CHANNEL = "update_channel";

    private static final int C_BG = 0xFF05070C;
    private static final int C_GLASS = 0x10FFFFFF;
    private static final int C_GLASS2 = 0x1AFFFFFF;
    private static final int C_STROKE = 0x20FFFFFF;
    private static final int C_TEXT = 0xFFEDF4F2;
    private static final int C_DIM = 0x8CEDF4F2;
    private static final int C_MINT = 0xFF5FE9C0;
    private static final int C_ICE = 0xFF6FA8FF;
    private static final int C_DARK = 0xFF052E22;
    private static final int C_AMBER = 0xFFFFC46B;

    private final String[] NAV_NAMES = {"Space", "Games", "Tune", "You", "Settings"};

    private View[] tabs;
    private Button[] navButtons;
    private List<String> gamePkgs;
    private List<String> gameLabels;
    private List<Drawable> gameIcons;
    private GameAdapter gamesAdapter;

    private TextView lastGameView;
    private TextView heroScoreView;
    private TextView heroSubView;
    private TextView statRamView;
    private TextView statBatteryView;
    private TextView statStorageView;
    private TextView gamesCountView;
    private TextView youGamesView;
    private TextView youLastView;
    private TextView youChannelView;
    private TextView updateStatusView;
    private int rbReleaseId;
    private int rbBetaId;
    private int rbDebugId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        int pad = dp(18);
        root.setPadding(pad, dp(22), pad, dp(10));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView badge = new TextView(this);
        badge.setText("GB");
        badge.setTextColor(C_DARK);
        badge.setTextSize(16);
        badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable badgeBg = rounded(C_MINT, 0, 14);
        badge.setBackground(badgeBg);
        int badgeSz = dp(46);
        header.addView(badge, new LinearLayout.LayoutParams(badgeSz, badgeSz));
        LinearLayout headerTexts = new LinearLayout(this);
        headerTexts.setOrientation(LinearLayout.VERTICAL);
        headerTexts.setPadding(dp(12), 0, 0, 0);
        TextView title = textOf("Ghost Boost", 22, C_TEXT, true);
        TextView subtitle = textOf("Game Space", 13, C_DIM, false);
        headerTexts.addView(title);
        headerTexts.addView(subtitle);
        header.addView(headerTexts);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Content
        FrameLayout content = new FrameLayout(this);
        tabs = new View[5];
        tabs[0] = buildSpaceTab();
        tabs[1] = buildGamesTab();
        tabs[2] = buildTuneTab();
        tabs[3] = buildYouTab();
        tabs[4] = buildSettingsTab();
        for (int i = 0; i < tabs.length; i++) {
            content.addView(tabs[i], new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            tabs[i].setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        contentParams.topMargin = dp(14);
        root.addView(content, contentParams);

        // Bottom nav (prototype style, no Dock)
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackground(rounded(C_GLASS, C_STROKE, 24));
        nav.setPadding(dp(6), dp(6), dp(6), dp(6));
        navButtons = new Button[5];
        for (int i = 0; i < NAV_NAMES.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(NAV_NAMES[i]);
            b.setTextSize(13);
            b.setAllCaps(false);
            b.setPadding(0, dp(10), 0, dp(10));
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTab(idx);
                }
            });
            navButtons[i] = b;
            nav.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        styleNav();
        selectTab(0);

        setContentView(root);
        applyWindowInsets(root, pad, dp(22), pad, dp(10));
        animateWindow(this);
        updateLastGameLabel();
        updateStats();
        loadGames();
    }


    // Edge-to-edge: pad content by system bar / cutout insets so nothing
    // hides under status bar, gesture pill, or display cutout (any orientation).
    private void applyWindowInsets(final View root, final int baseL, final int baseT,
                                   final int baseR, final int baseB) {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars()
                                | WindowInsets.Type.displayCutout());
                v.setPadding(baseL + bars.left, baseT + bars.top,
                        baseR + bars.right, baseB + bars.bottom);
                return insets;
            }
        });
    }

    private void styleNav() {
        for (int i = 0; i < navButtons.length; i++) {
            boolean selected = tabs[i].getVisibility() == View.VISIBLE;
            navButtons[i].setBackground(rounded(selected ? C_MINT : 0x00000000, 0, 18));
            navButtons[i].setTextColor(selected ? C_DARK : C_DIM);
            navButtons[i].setTypeface(selected
                    ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        }
    }

    private void selectTab(int idx) {
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
        }
        styleNav();
        if (idx == 0) {
            updateStats();
            updateLastGameLabel();
        } else if (idx == 1) {
            loadGames();
        } else if (idx == 3) {
            updateYouStats();
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        if (stroke != 0) {
            g.setStroke(dp(1), stroke);
        }
        return g;
    }

    private TextView textOf(String text, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(C_GLASS, C_STROKE, 24));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView sectionTitle(String text) {
        TextView t = textOf(text.toUpperCase(), 12, C_DIM, true);
        try {
            t.setLetterSpacing(0.12f);
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private Button mintButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(C_DARK);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setBackground(rounded(C_MINT, 0, 18));
        b.setPadding(dp(20), dp(12), dp(20), dp(12));
        return b;
    }

    private Button ghostButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(C_TEXT);
        b.setBackground(rounded(C_GLASS2, C_STROKE, 18));
        b.setPadding(dp(20), dp(12), dp(20), dp(12));
        return b;
    }

    private LinearLayout columnInScroll() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    private View scrollOf(LinearLayout col) {
        return (View) col.getParent();
    }

    private LinearLayout statChip(String label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(C_GLASS, C_STROKE, 20));
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        TextView value = textOf("--", 20, C_MINT, true);
        TextView name = textOf(label, 12, C_DIM, false);
        c.addView(value);
        c.addView(name);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(8);
        c.setLayoutParams(lp);
        chipValues.put(label, value);
        return c;
    }

    private final java.util.Map<String, TextView> chipValues = new java.util.HashMap<String, TextView>();

    private View buildSpaceTab() {
        LinearLayout col = columnInScroll();
        col.addView(sectionTitle("Session mode"));
        LinearLayout hero = card();
        heroScoreView = textOf("--", 44, C_TEXT, true);
        hero.addView(heroScoreView);
        TextView heroLabel = textOf("System score", 13, C_DIM, false);
        hero.addView(heroLabel);
        heroSubView = textOf("Ready when you are", 14, C_MINT, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(6);
        heroSubView.setLayoutParams(subLp);
        hero.addView(heroSubView);
        col.addView(hero);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(statChip("RAM used"));
        row.addView(statChip("Battery"));
        LinearLayout storageChip = statChip("Storage free");
        ((LinearLayout.LayoutParams) storageChip.getLayoutParams()).rightMargin = 0;
        row.addView(storageChip);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(12);
        row.setLayoutParams(rowLp);
        col.addView(row);
        statRamView = chipValues.get("RAM used");
        statBatteryView = chipValues.get("Battery");
        statStorageView = chipValues.get("Storage free");

        col.addView(sectionTitle("Last launched"));
        LinearLayout lastCard = card();
        lastGameView = textOf("No game launched yet", 16, C_TEXT, true);
        lastCard.addView(lastGameView);
        TextView lastHint = textOf("Open Games and tap a title to play", 13, C_DIM, false);
        lastCard.addView(lastHint);
        col.addView(lastCard);

        col.addView(sectionTitle("Quick tools"));
        LinearLayout actions = card();
        actions.addView(mintButton("Browse games"));
        ((Button) actions.getChildAt(0)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(1);
            }
        });
        Button tuneBtn = ghostButton("Open Tune");
        LinearLayout.LayoutParams tuneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tuneLp.topMargin = dp(10);
        tuneBtn.setLayoutParams(tuneLp);
        tuneBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectTab(2);
            }
        });
        actions.addView(tuneBtn);
        col.addView(actions);
        return scrollOf(col);
    }

    private View buildGamesTab() {
        LinearLayout col = columnInScroll();
        col.addView(sectionTitle("Your games"));
        gamesCountView = textOf("Installed games", 13, C_DIM, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        gamesCountView.setLayoutParams(lp);
        col.addView(gamesCountView);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setCacheColorHint(Color.TRANSPARENT);
        gamesAdapter = new GameAdapter();
        list.setAdapter(gamesAdapter);
        col.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scrollOf(col);
    }

    private LinearLayout toggleRow(String title, String sub, final String key, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(textOf(title, 16, C_TEXT, true));
        texts.addView(textOf(sub, 13, C_DIM, false));
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(key, def));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(key, isChecked).apply();
            }
        });
        row.addView(sw);
        return row;
    }

    private View buildTuneTab() {
        LinearLayout col = columnInScroll();
        col.addView(sectionTitle("Performance"));
        LinearLayout perf = card();
        perf.addView(toggleRow("Auto-boost", "Sweep memory before the first frame", "tune_auto_boost", true));
        perf.addView(toggleRow("Memory sweep", "Clear background apps on launch", "tune_mem_sweep", true));
        col.addView(perf);

        col.addView(sectionTitle("Display"));
        LinearLayout disp = card();
        disp.addView(toggleRow("Show performance hint", "Frame hint inside the overlay", "tune_perf_hint", true));
        disp.addView(toggleRow("Reduce animations", "Calmer transitions in Ghost Boost", "tune_reduce_anim", false));
        col.addView(disp);

        col.addView(sectionTitle("Sound & haptics"));
        LinearLayout snd = card();
        snd.addView(toggleRow("Launch sound effect", "Woosh when a game starts", "tune_sound", true));
        snd.addView(toggleRow("Vibration on launch", "Short buzz as the game opens", "tune_vibration", false));
        col.addView(snd);

        col.addView(sectionTitle("Focus & protection"));
        LinearLayout focus = card();
        focus.addView(toggleRow("Silence alert banners", "Banners hidden, calls still ring", "tune_silence", false));
        col.addView(focus);
        return scrollOf(col);
    }

    private LinearLayout infoRow(String label, TextView value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(10));
        row.addView(textOf(label, 15, C_DIM, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        value.setTextSize(15);
        value.setTextColor(C_TEXT);
        row.addView(value);
        return row;
    }

    private View buildYouTab() {
        LinearLayout col = columnInScroll();
        col.addView(sectionTitle("Profile"));
        LinearLayout profile = card();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView avatar = textOf("GB", 18, C_DARK, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(rounded(C_MINT, 0, 24));
        int av = dp(52);
        top.addView(avatar, new LinearLayout.LayoutParams(av, av));
        LinearLayout who = new LinearLayout(this);
        who.setOrientation(LinearLayout.VERTICAL);
        who.setPadding(dp(14), 0, 0, 0);
        who.addView(textOf("Ghost Boost user", 17, C_TEXT, true));
        who.addView(textOf("Player profile", 13, C_DIM, false));
        top.addView(who);
        profile.addView(top);
        youGamesView = new TextView(this);
        youLastView = new TextView(this);
        youChannelView = new TextView(this);
        profile.addView(infoRow("Games installed", youGamesView));
        profile.addView(infoRow("Last launched", youLastView));
        profile.addView(infoRow("Update channel", youChannelView));
        col.addView(profile);
        return scrollOf(col);
    }

    private View buildSettingsTab() {
        LinearLayout col = columnInScroll();
        col.addView(sectionTitle("App update"));
        LinearLayout upd = card();
        TextView ver = textOf("App update channel", 13, C_DIM, false);
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            ver.setText("Version " + pi.versionName + " (" + pi.versionCode + ")");
        } catch (Exception ignored) {
        }
        upd.addView(ver);

        RadioGroup rg = new RadioGroup(this);
        rbReleaseId = View.generateViewId();
        rbBetaId = View.generateViewId();
        rbDebugId = View.generateViewId();
        RadioButton rbRelease = new RadioButton(this);
        rbRelease.setId(rbReleaseId);
        rbRelease.setText("Release");
        rbRelease.setTextColor(C_TEXT);
        RadioButton rbBeta = new RadioButton(this);
        rbBeta.setId(rbBetaId);
        rbBeta.setText("Beta");
        rbBeta.setTextColor(C_TEXT);
        RadioButton rbDebug = new RadioButton(this);
        rbDebug.setId(rbDebugId);
        rbDebug.setText("Debug");
        rbDebug.setTextColor(C_TEXT);
        rg.addView(rbRelease);
        rg.addView(rbBeta);
        rg.addView(rbDebug);
        String channel = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_CHANNEL, "release");
        if ("beta".equals(channel)) {
            rg.check(rbBetaId);
        } else if ("debug".equals(channel)) {
            rg.check(rbDebugId);
        } else {
            rg.check(rbReleaseId);
        }
        rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                String c = "release";
                if (checkedId == rbBetaId) {
                    c = "beta";
                } else if (checkedId == rbDebugId) {
                    c = "debug";
                }
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_CHANNEL, c).apply();
            }
        });
        upd.addView(rg);

        Button check = mintButton("Check for updates");
        LinearLayout.LayoutParams checkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checkLp.topMargin = dp(10);
        check.setLayoutParams(checkLp);
        check.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForUpdates(true);
            }
        });
        upd.addView(check);
        updateStatusView = textOf("", 13, C_DIM, false);
        upd.addView(updateStatusView);
        col.addView(upd);

        col.addView(sectionTitle("Keymapper"));
        LinearLayout km = card();
        final TextView shizukuStatus = textOf("Keymapper (Shizuku): unknown", 14, C_TEXT, false);
        km.addView(shizukuStatus);
        Button keymapperBtn = ghostButton("Activate keymapper");
        LinearLayout.LayoutParams kmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        kmLp.topMargin = dp(10);
        keymapperBtn.setLayoutParams(kmLp);
        final Button kmBtnRef = keymapperBtn;
        keymapperBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GhostBoostShizuku.toggle(GhostBoostMain.this, shizukuStatus, kmBtnRef);
            }
        });
        km.addView(keymapperBtn);
        TextView kmNote = textOf("Profiles and modes live in the in-game overlay panel.", 13, C_DIM, false);
        km.addView(kmNote);
        GhostBoostShizuku.refresh(this, shizukuStatus, keymapperBtn);
        col.addView(km);

        col.addView(sectionTitle("Overlay"));
        LinearLayout ov = card();
        ov.addView(textOf("The overlay attaches automatically when a game launches.", 14, C_TEXT, false));
        Button permBtn = ghostButton("Overlay permission");
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        permLp.topMargin = dp(10);
        permBtn.setLayoutParams(permLp);
        permBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent perm = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(perm);
            }
        });
        ov.addView(permBtn);
        col.addView(ov);

        checkForUpdates(false);
        return scrollOf(col);
    }

    private void updateStats() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            long usedPct = mi.totalMem > 0 ? (100 - (mi.availMem * 100 / mi.totalMem)) : 0;
            long freePct = 100 - usedPct;
            if (statRamView != null) {
                statRamView.setText(usedPct + "%");
            }
            if (heroScoreView != null) {
                heroScoreView.setText(String.valueOf(freePct));
            }
            if (heroSubView != null) {
                heroSubView.setText(freePct + "% free RAM");
            }
        } catch (Throwable ignored) {
        }
        try {
            BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
            int level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (statBatteryView != null && level >= 0) {
                statBatteryView.setText(level + "%");
            }
        } catch (Throwable ignored) {
        }
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            double freeGb = fs.getAvailableBytes() / (1024.0 * 1024.0 * 1024.0);
            if (statStorageView != null) {
                statStorageView.setText(String.format(java.util.Locale.US, "%.1f GB", freeGb));
            }
        } catch (Throwable ignored) {
        }
    }

    private void updateLastGameLabel() {
        if (lastGameView == null) {
            return;
        }
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String label = sp.getString(KEY_LAST_LABEL, "");
        lastGameView.setText(label != null && label.length() > 0 ? label : "No game launched yet");
    }

    private void updateYouStats() {
        if (youGamesView != null) {
            youGamesView.setText(gamePkgs == null ? "0" : String.valueOf(gamePkgs.size()));
        }
        if (youLastView != null) {
            String label = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_LAST_LABEL, "");
            youLastView.setText(label != null && label.length() > 0 ? label : "None yet");
        }
        if (youChannelView != null) {
            String c = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_CHANNEL, "release");
            youChannelView.setText(c.length() > 0 ? Character.toUpperCase(c.charAt(0)) + c.substring(1) : c);
        }
    }

    private class GameAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return gameLabels == null ? 0 : gameLabels.size();
        }

        @Override
        public Object getItem(int position) {
            return gameLabels.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(final int position, View convertView, ViewGroup parent) {
            LinearLayout row = new LinearLayout(GhostBoostMain.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rounded(C_GLASS, C_STROKE, 20));
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(10);
            row.setLayoutParams(rowLp);

            Drawable icon = gameIcons != null && position < gameIcons.size() ? gameIcons.get(position) : null;
            if (icon != null) {
                ImageView iv = new ImageView(GhostBoostMain.this);
                iv.setImageDrawable(icon);
                int sz = dp(52);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(sz, sz);
                ivLp.rightMargin = dp(14);
                iv.setLayoutParams(ivLp);
                row.addView(iv);
            }
            LinearLayout texts = new LinearLayout(GhostBoostMain.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(textOf(gameLabels.get(position), 16, C_TEXT, true));
            texts.addView(textOf(gamePkgs.get(position), 12, C_DIM, false));
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView play = textOf("Play", 14, C_DARK, true);
            play.setGravity(Gravity.CENTER);
            play.setBackground(rounded(C_MINT, 0, 14));
            play.setPadding(dp(16), dp(8), dp(16), dp(8));
            row.addView(play);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchGame(position);
                }
            });
            return row;
        }
    }

    private void loadGames() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(intent, 0);
        Set<String> seen = new HashSet<String>();
        List<String> pkgs = new ArrayList<String>();
        List<String> labels = new ArrayList<String>();
        List<Drawable> icons = new ArrayList<Drawable>();
        List<String> gameOnlyPkgs = new ArrayList<String>();
        List<String> gameOnlyLabels = new ArrayList<String>();
        List<Drawable> gameOnlyIcons = new ArrayList<Drawable>();
        for (ResolveInfo info : infos) {
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || seen.contains(pkg)) {
                continue;
            }
            seen.add(pkg);
            pkgs.add(pkg);
            labels.add(String.valueOf(info.loadLabel(pm)));
            Drawable icon = null;
            try {
                icon = pm.getApplicationIcon(pkg);
            } catch (Throwable ignored) {
            }
            icons.add(icon);
            try {
                if (info.activityInfo.applicationInfo.category
                        == android.content.pm.ApplicationInfo.CATEGORY_GAME) {
                    gameOnlyPkgs.add(pkg);
                    gameOnlyLabels.add(labels.get(labels.size() - 1));
                    gameOnlyIcons.add(icon);
                }
            } catch (Throwable ignored) {
            }
        }
        boolean filteredToGames = gameOnlyPkgs.size() > 0;
        if (filteredToGames) {
            pkgs = gameOnlyPkgs;
            labels = gameOnlyLabels;
            icons = gameOnlyIcons;
        }
        List<Integer> order = new ArrayList<Integer>();
        for (int i = 0; i < labels.size(); i++) {
            order.add(i);
        }
        final List<String> labelsCopy = labels;
        Collections.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return labelsCopy.get(a.intValue()).compareToIgnoreCase(labelsCopy.get(b.intValue()));
            }
        });
        gamePkgs = new ArrayList<String>();
        gameLabels = new ArrayList<String>();
        gameIcons = new ArrayList<Drawable>();
        for (int i = 0; i < order.size(); i++) {
            int src = order.get(i).intValue();
            gamePkgs.add(pkgs.get(src));
            gameLabels.add(labels.get(src));
            gameIcons.add(icons.get(src));
        }
        if (gamesCountView != null) {
            gamesCountView.setText(filteredToGames
                    ? gameLabels.size() + " games - tap to play"
                    : gameLabels.size() + " installed apps - tap to launch");
        }
        if (gamesAdapter != null) {
            gamesAdapter.notifyDataSetChanged();
        }
        updateYouStats();
    }

    private void launchGame(int position) {
        if (gamePkgs == null || position < 0 || position >= gamePkgs.size()) {
            return;
        }
        String pkg = gamePkgs.get(position);
        String label = gameLabels.get(position);
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            Toast.makeText(this, "Cannot launch " + label, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Intent perm = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(perm);
            Toast.makeText(this, "Grant overlay permission, then tap the game again", Toast.LENGTH_LONG).show();
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        sp.edit().putString(KEY_LAST_PKG, pkg).putString(KEY_LAST_LABEL, label).apply();
        updateLastGameLabel();
        if (sp.getBoolean("tune_sound", true)) {
            playLaunchWoosh();
        }
        if (sp.getBoolean("tune_vibration", false)) {
            try {
                Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (vib != null) {
                    vib.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } catch (Throwable ignored) {
            }
        }
        startActivity(launch);
        startService(new Intent(this, GhostBoostOverlayService.class));
    }

    private void checkForUpdates(final boolean manual) {
        String channel = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_CHANNEL, "release");
        final String file = "beta".equals(channel) ? "beta.json"
                : ("debug".equals(channel) ? "debug.json" : "stable.json");
        if (manual && updateStatusView != null) {
            updateStatusView.setText("Checking for updates...");
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String base = "https://raw.githubusercontent.com/aarti221/owner-s_game/main/docs/update-release/";
                    HttpURLConnection conn = (HttpURLConnection) new URL(base + file).openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestProperty("User-Agent", "GhostBoost");
                    int code = conn.getResponseCode();
                    if (code != 200) {
                        throw new Exception("HTTP " + code);
                    }
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                    reader.close();
                    String body = sb.toString();
                    final long remoteCode = parseLong(body, "versionCode");
                    final String remoteName = parseString(body, "versionName");
                    final String remoteUrl = parseString(body, "url");
                    PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                    final long currentCode = pi.versionCode;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (remoteCode > currentCode) {
                                showUpdatePopup(remoteName, remoteUrl);
                            } else if (manual && updateStatusView != null) {
                                updateStatusView.setText("Up to date (" + remoteName + ")");
                            }
                        }
                    });
                } catch (final Exception e) {
                    if (manual) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (updateStatusView != null) {
                                    updateStatusView.setText("Update check failed: " + e.getMessage());
                                }
                            }
                        });
                    }
                }
            }
        }).start();
    }

    private long parseLong(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(\\d+)").matcher(body);
        return m.find() ? Long.parseLong(m.group(1)) : 0;
    }

    private String parseString(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(body);
        return m.find() ? m.group(1) : "";
    }

    private void showUpdatePopup(String versionName, final String url) {
        new AlertDialog.Builder(this)
                .setTitle("Ghost Boost update available")
                .setMessage("Version " + versionName + " is ready.")
                .setPositiveButton("Update", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (url != null && url.length() > 0) {
                            downloadUpdate(url, versionName);
                        }
                    }
                })
                .setNegativeButton("Later", null)
                .show();
    }


    private void downloadUpdate(String url, String versionName) {
        String clean = url.split("\\?")[0];
        if (clean.endsWith(".apk")) {
            try {
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setTitle("Ghost Boost update");
                req.setDescription("Version " + versionName);
                req.setMimeType("application/vnd.android.package-archive");
                req.setDestinationInExternalPublicDir(
                        android.os.Environment.DIRECTORY_DOWNLOADS, "GhostBoost-update.apk");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                dm.enqueue(req);
                Toast.makeText(this, "Downloading update...", Toast.LENGTH_LONG).show();
                return;
            } catch (Throwable ignored) {
            }
        }
        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    public static void animateWindow(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        boolean landscape = activity.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        decor.setAlpha(0f);
        if (landscape) {
            decor.setTranslationX(60f);
        } else {
            decor.setTranslationY(80f);
        }
        decor.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(350).start();
    }

    private void playLaunchWoosh() {
        final boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    int sampleRate = 44100;
                    int frames = sampleRate * 35 / 100;
                    short[] samples = new short[frames * 2];
                    Random random = new Random(1234);
                    for (int i = 0; i < frames; i++) {
                        double progress = (double) i / frames;
                        double envelope = Math.sin(Math.PI * progress);
                        double noise = random.nextDouble() * 2 - 1;
                        double leftGain = landscape ? (1.0 - progress) * 0.9 + 0.1 : 0.85;
                        double rightGain = landscape ? progress * 0.9 + 0.1 : 0.85;
                        samples[i * 2] = (short) (32767 * 0.45 * envelope * noise * leftGain);
                        samples[i * 2 + 1] = (short) (32767 * 0.45 * envelope * noise * rightGain);
                    }
                    final AudioTrack track = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build())
                            .setAudioFormat(new AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(sampleRate)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                    .build())
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(samples.length * 2)
                            .build();
                    track.write(samples, 0, samples.length);
                    track.play();
                    Thread.sleep(450);
                    track.release();
                } catch (Throwable ignored) {
                }
            }
        }).start();
    }
}
