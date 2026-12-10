package com.ghostboost.ui;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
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
        handleView.setTextSize(14);
        handleView.setPadding(24, 16, 24, 16);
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
        int width = (int) (320 * density);
        panelParams = newLayoutParams(width);
        panelParams.height = WindowManager.LayoutParams.WRAP_CONTENT;
        panelParams.gravity = Gravity.CENTER;
        windowManager.addView(panelView, panelParams);
        showingPanel = true;
    }

    private LinearLayout buildPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xE6111418);
        panel.setPadding(32, 32, 32, 32);

        TextView title = new TextView(this);
        title.setText("Ghost Boost");
        title.setTextSize(18);
        title.setTextColor(Color.WHITE);
        panel.addView(title);

        LinearLayout cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < CATEGORIES.length; i++) {
            final int idx = i;
            Button b = new Button(this);
            b.setText(CATEGORIES[i][0]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showCategory(idx);
                }
            });
            cats.addView(b, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        panel.addView(cats);

        subContainer = new LinearLayout(this);
        subContainer.setOrientation(LinearLayout.VERTICAL);
        panel.addView(subContainer);
        showCategory(0);
        return panel;
    }

    private void showCategory(final int idx) {
        subContainer.removeAllViews();
        final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String[] opts = CATEGORIES[idx];
        for (int i = 1; i < opts.length; i++) {
            final String key = "cat" + idx + "_opt" + i;
            CheckBox cb = new CheckBox(this);
            cb.setText(opts[i]);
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
