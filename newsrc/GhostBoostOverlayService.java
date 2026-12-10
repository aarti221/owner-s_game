package com.ghostboost.ui;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;

public class GhostBoostOverlayService extends Service {

    private static final String PREFS = "ghostboost_overlay_prefs";
    private static final String[][] CATEGORIES = {
        {"Boost", "Auto-boost on launch", "Memory sweep before launch"},
        {"Display", "Show performance hint", "Reduce animations"},
        {"Audio", "Silence alert banners", "Launch sound effect"},
        {"Keymapper", "Enable for this game", "Mouse + keyboard mode"}
    };

    private WindowManager windowManager;
    private TextView handleView;
    private WindowManager.LayoutParams handleParams;
    private LinearLayout panelView;
    private LinearLayout subContainer;
    private WindowManager.LayoutParams panelParams;
    private boolean showing;
    private boolean showingPanel;
    private final String[] PROFILES = {"Whisper", "Flow", "Surge"};
    private Button[] profileButtons;
    private Button[] catButtons;
    private int selectedCategory;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable roundBg(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        if (stroke != 0) {
            g.setStroke(dp(1), stroke);
        }
        return g;
    }

    private void styleChip(Button b, boolean selected) {
        b.setBackground(roundBg(selected ? 0xFF5FE9C0 : 0x1AFFFFFF, selected ? 0 : 0x20FFFFFF, 14));
        b.setTextColor(selected ? 0xFF052E22 : 0xFFEDF4F2);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setPadding(dp(6), dp(8), dp(6), dp(8));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (showing) {
            return START_STICKY;
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        showHandle();
        return START_STICKY;
    }

    private void showHandle() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        handleView = new TextView(this);
        handleView.setText("GB");
        handleView.setTextColor(0xFF052E22);
        handleView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        handleView.setTextSize(14);
        handleView.setGravity(android.view.Gravity.CENTER);
        handleView.setBackground(roundBg(0xFF5FE9C0, 0, 16));
        handleView.setPadding(dp(14), dp(10), dp(14), dp(10));
        handleParams = newLayoutParams(WindowManager.LayoutParams.WRAP_CONTENT);
        applyOrientationPosition(handleParams);
        handleView.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int startX;
            private int startY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        startX = handleParams.x;
                        startY = handleParams.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        handleParams.x = startX + (int) (event.getRawX() - downX);
                        handleParams.y = startY + (int) (event.getRawY() - downY);
                        windowManager.updateViewLayout(handleView, handleParams);
                        return true;
                    case MotionEvent.ACTION_UP:
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;
                        if (dx * dx + dy * dy < 144) {
                            togglePanel();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        windowManager.addView(handleView, handleParams);
        showing = true;
    }

    private void togglePanel() {
        if (showingPanel) {
            windowManager.removeView(panelView);
            panelView = null;
            showingPanel = false;
            return;
        }
        panelView = buildPanel();
        float density = getResources().getDisplayMetrics().density;
        int width = (int) (340 * density);
        panelParams = newLayoutParams(width);
        panelParams.height = WindowManager.LayoutParams.WRAP_CONTENT;
        panelParams.gravity = Gravity.CENTER;
        windowManager.addView(panelView, panelParams);
        showingPanel = true;
    }

    private LinearLayout buildPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(roundBg(0xF20A1018, 0x33FFFFFF, 28));
        panel.setPadding(dp(20), dp(18), dp(20), dp(18));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView title = new TextView(this);
        title.setText("Ghost Boost");
        title.setTextSize(18);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("Close");
        close.setTextColor(0xFF5FE9C0);
        close.setTextSize(14);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePanel();
            }
        });
        header.addView(close);
        panel.addView(header);

        TextView sub = new TextView(this);
        sub.setText("Game panel");
        sub.setTextColor(0x8CEDF4F2);
        sub.setTextSize(13);
        panel.addView(sub);

        // Profile chips (Whisper / Flow / Surge), persisted
        final SharedPreferences profPrefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        LinearLayout profRow = new LinearLayout(this);
        profRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams profLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        profLp.topMargin = dp(14);
        profLp.bottomMargin = dp(10);
        profRow.setLayoutParams(profLp);
        profileButtons = new Button[PROFILES.length];
        for (int i = 0; i < PROFILES.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(PROFILES[i]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    profPrefs.edit().putString("profile_name", PROFILES[idx]).apply();
                    refreshProfileChips();
                }
            });
            profileButtons[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(8);
            b.setLayoutParams(lp);
            profRow.addView(b);
        }
        if (profileButtons.length > 0) {
            ((LinearLayout.LayoutParams) profileButtons[profileButtons.length - 1].getLayoutParams()).rightMargin = 0;
        }
        panel.addView(profRow);
        refreshProfileChips();

        LinearLayout cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.HORIZONTAL);
        catButtons = new Button[CATEGORIES.length];
        for (int i = 0; i < CATEGORIES.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(CATEGORIES[i][0]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectedCategory = idx;
                    showCategory(idx);
                }
            });
            catButtons[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(8);
            b.setLayoutParams(lp);
            cats.addView(b);
        }
        if (catButtons.length > 0) {
            ((LinearLayout.LayoutParams) catButtons[catButtons.length - 1].getLayoutParams()).rightMargin = 0;
        }
        panel.addView(cats);
        refreshCatChips();

        subContainer = new LinearLayout(this);
        subContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(8);
        subContainer.setLayoutParams(subLp);
        panel.addView(subContainer);
        showCategory(selectedCategory);
        return panel;
    }

    private void refreshProfileChips() {
        if (profileButtons == null) {
            return;
        }
        String cur = getSharedPreferences(PREFS, MODE_PRIVATE).getString("profile_name", "Flow");
        for (int i = 0; i < profileButtons.length; i++) {
            styleChip(profileButtons[i], PROFILES[i].equals(cur));
        }
    }

    private void refreshCatChips() {
        if (catButtons == null) {
            return;
        }
        for (int i = 0; i < catButtons.length; i++) {
            styleChip(catButtons[i], i == selectedCategory);
        }
    }

    private void showCategory(final int idx) {
        selectedCategory = idx;
        refreshCatChips();
        subContainer.removeAllViews();
        final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String[] opts = CATEGORIES[idx];
        for (int i = 1; i < opts.length; i++) {
            final String key = "cat" + idx + "_opt" + i;
            CheckBox cb = new CheckBox(this);
            cb.setText(opts[i]);
            cb.setTextSize(15);
            cb.setTextColor(Color.WHITE);
            cb.setChecked(sp.getBoolean(key, i == 1));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    sp.edit().putBoolean(key, isChecked).apply();
                }
            });
            subContainer.addView(cb);
        }
        if (idx == 3) {
            addKeymapperProfileUi();
        }
    }

    private void addKeymapperProfileUi() {
        SharedPreferences mainPrefs = getSharedPreferences("ghostboost_prefs", MODE_PRIVATE);
        final String pkg = mainPrefs.getString("last_game_pkg", "none");
        final SharedPreferences km = getSharedPreferences("ghostboost_keymapper_prefs", MODE_PRIVATE);
        final String[] modes = {"Keyboard+Mouse", "Keyboard only", "Mouse only"};

        TextView status = new TextView(this);
        String state = GhostBoostShizuku.currentState(this);
        status.setText("Shizuku: " + state + (GhostBoostShizuku.isActivated(this) ? " (profile applies)" : " (profile saved, applies when active)"));
        status.setTextColor(Color.WHITE);
        subContainer.addView(status);

        final TextView profileLabel = new TextView(this);
        profileLabel.setText("Profile for " + pkg + ": " + km.getString("mode_" + pkg, modes[0]));
        profileLabel.setTextColor(Color.WHITE);
        subContainer.addView(profileLabel);

        Button cycle = new Button(this);
        cycle.setText("Cycle mode");
        cycle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String cur = km.getString("mode_" + pkg, modes[0]);
                int next = 0;
                for (int i = 0; i < modes.length; i++) {
                    if (modes[i].equals(cur)) {
                        next = (i + 1) % modes.length;
                    }
                }
                km.edit().putString("mode_" + pkg, modes[next]).apply();
                profileLabel.setText("Profile for " + pkg + ": " + modes[next]);
            }
        });
        subContainer.addView(cycle);

        CheckBox enabled = new CheckBox(this);
        enabled.setText("Keymapper enabled for this game");
        enabled.setTextColor(Color.WHITE);
        enabled.setChecked(km.getBoolean("enabled_" + pkg, false));
        enabled.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                km.edit().putBoolean("enabled_" + pkg, isChecked).apply();
            }
        });
        subContainer.addView(enabled);
    }

    private WindowManager.LayoutParams newLayoutParams(int width) {
        int type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                width,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        return params;
    }

    private void applyOrientationPosition(WindowManager.LayoutParams params) {
        int orientation = getResources().getConfiguration().orientation;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            params.gravity = Gravity.TOP | Gravity.END;
        } else {
            params.gravity = Gravity.TOP | Gravity.START;
        }
        params.x = 16;
        params.y = 120;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (showing && handleView != null) {
            applyOrientationPosition(handleParams);
            windowManager.updateViewLayout(handleView, handleParams);
        }
    }

    @Override
    public void onDestroy() {
        if (showingPanel && panelView != null) {
            windowManager.removeView(panelView);
            panelView = null;
            showingPanel = false;
        }
        if (showing && handleView != null) {
            windowManager.removeView(handleView);
            showing = false;
        }
        super.onDestroy();
    }
}
