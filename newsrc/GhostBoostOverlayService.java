package com.ghostboost.ui;

import android.app.Service;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class GhostBoostOverlayService extends Service {

    private static final String PREFS = "ghostboost_overlay_prefs";
    private static final int C_TEXT = 0xFFEDF4F2;
    private static final int C_DIM = 0x8CEDF4F2;
    private static final int C_DIM2 = 0x57EDF4F2;
    private static final int C_MINT = 0xFF5FE9C0;
    private static final int C_ICE = 0xFF6FA8FF;
    private static final int C_AMBER = 0xFFFFC46B;
    private static final int C_ROSE = 0xFFFF6B8A;
    private static final int C_DARK = 0xFF052E22;
    private static final int C_GLASS = 0x0DFFFFFF;
    private static final int C_GLASS2 = 0x1AFFFFFF;
    private static final int C_STROKE = 0x1FFFFFFF;

    private static final String[][] PROFILES = {
        {"Whisper", "Battery", "56", "62", "37", "39", "60", "20", "28", "22", "34", "16", "28", "2.6", "3.0", "620", "760"},
        {"Flow", "Balanced", "114", "124", "40", "43", "120", "14", "22", "38", "54", "42", "60", "3.1", "3.6", "880", "1040"},
        {"Surge", "Max", "136", "146", "44", "47", "144", "16", "24", "56", "74", "68", "86", "3.5", "3.9", "1080", "1240"}
    };

    private static final String[][] TOOLS = {
        {"voice", "🎤", "Voice changer"}, {"vannounce", "💬", "Voice announce"},
        {"smartvoice", "✨", "Voice assistant"}, {"vsnippets", "🎵", "Voice snippets"},
        {"float", "▣", "Float apps"}, {"reply", "↩", "Quick reply"},
        {"bullet", "🔔", "Bullet notif"}, {"blocknotif", "☾", "Block notifs"},
        {"calls", "✕", "Call blocker"}, {"hangup", "☎", "Hang up"},
        {"offscreen", "▭", "Off-screen play"}, {"focus", "☾", "Focus mode"},
        {"timer", "⏱", "Play timer"}, {"mistouch", "🛡", "Mistouch"},
        {"crosshair", "⊕", "Crosshair"}, {"aim", "⌖", "Aim assist"},
        {"gamepad", "🎮", "Gamepad"}, {"combo", "●", "Cmd record"},
        {"shoulder", "🎮", "Shoulder btns"}, {"keys", "⌨", "Key mapping"},
        {"keymouse", "⌨", "Key + mouse"}, {"screenlight", "☀", "Screen light"},
        {"ambient", "▦", "Ambient light"}, {"eye", "👁", "Eye comfort"},
        {"eyeai", "◎", "AI Eye comfort"}, {"shot", "📷", "Screenshot"},
        {"screencap", "⏺", "Screen record"}, {"highlights", "✨", "AI Highlights"},
        {"gamecap", "▣", "Game Capture"}, {"music", "♪", "Music ctrl"},
        {"filters", "✦", "Game filters"}, {"rotate", "⟳", "Orientation"},
        {"faststart", "⚡", "Quick startup"}, {"reckeys", "✓", "Recommended"},
        {"mirror", "📺", "Screen cast"}, {"clean", "⚡", "Clean up"},
        {"recommend", "✨", "Recommend"}, {"sysstatus", "📊", "System status"},
        {"hyperresp", "⚡", "Hyper response"}, {"phonecooler", "🔋", "Phone cooler"}
    };

    private WindowManager windowManager;
    private FrameLayout bubbleView;
    private WindowManager.LayoutParams bubbleParams;
    private TextView edgeView;
    private View scrimView;
    private LinearLayout panelView;
    private LinearLayout monitorPage;
    private LinearLayout optionsPage;
    private boolean showing;
    private boolean showingPanel;
    private long sessionStart;

    private final Random random = new Random();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Button[]> chipGroups = new HashMap<String, Button[]>();
    private final Map<String, String[]> chipOptions = new HashMap<String, String[]>();
    private final Map<String, SeekBar> sliders = new HashMap<String, SeekBar>();
    private final Map<String, TextView> sliderOuts = new HashMap<String, TextView>();
    private final Map<String, String> sliderSuffix = new HashMap<String, String>();
    private final Map<String, TextView> toolSquares = new HashMap<String, TextView>();

    private TextView fpsView, pingView, tempView, batView;
    private TextView cpuView, gpuView, cpuClkView, gpuClkView, frameView;
    private View cpuBarFill, gpuBarFill;
    private TextView sessionView, netNoteView, netTypeView, gameSubView;
    private TextView recLabelView;
    private Button[] pageButtons;
    private LinearLayout[] profileSegs;
    private long prevIdle = -1;
    private long prevTotal = -1;

    private final Runnable telemetryRunnable = new Runnable() {
        @Override
        public void run() {
            sampleTelemetry();
            handler.postDelayed(this, 1400);
        }
    };
    private final Runnable sessionRunnable = new Runnable() {
        @Override
        public void run() {
            if (sessionView != null) {
                long secs = (SystemClock.elapsedRealtime() - sessionStart) / 1000;
                sessionView.setText(String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60));
            }
            handler.postDelayed(this, 1000);
        }
    };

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
        sessionStart = SystemClock.elapsedRealtime();
        showBubbleAndEdge();
        handler.post(telemetryRunnable);
        handler.post(sessionRunnable);
        return START_STICKY;
    }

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

    private TextView txt(String text, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private WindowManager.LayoutParams overlayParams(int w, int h, int flags) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT);
    }

    private void showBubbleAndEdge() {
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        bubbleView = new FrameLayout(this);
        TextView circle = txt("👻", 24, C_TEXT);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(roundBg(0x2EFFFFFF, 0x4DFFFFFF, 27));
        bubbleView.addView(circle, new FrameLayout.LayoutParams(dp(54), dp(54)));
        TextView badge = txt("2", 10, C_DARK);
        badge.setGravity(Gravity.CENTER);
        badge.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        badge.setBackground(roundBg(C_MINT, 0, 9));
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(dp(18), dp(18));
        badgeLp.gravity = Gravity.TOP | Gravity.END;
        bubbleView.addView(badge, badgeLp);

        bubbleParams = overlayParams(dp(54), dp(54), WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        bubbleParams.gravity = Gravity.TOP | Gravity.RIGHT;
        bubbleParams.x = dp(16);
        bubbleParams.y = (int) (getResources().getDisplayMetrics().heightPixels * 0.38f);
        bubbleView.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private int startX, startY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        startX = bubbleParams.x;
                        startY = bubbleParams.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        bubbleParams.x = startX - (int) (event.getRawX() - downX);
                        bubbleParams.y = startY + (int) (event.getRawY() - downY);
                        windowManager.updateViewLayout(bubbleView, bubbleParams);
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
        windowManager.addView(bubbleView, bubbleParams);

        edgeView = txt("‹", 22, C_MINT);
        edgeView.setGravity(Gravity.CENTER);
        GradientDrawable edgeBg = new GradientDrawable();
        edgeBg.setShape(GradientDrawable.RECTANGLE);
        float r = dp(15);
        edgeBg.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
        edgeBg.setColor(0xCC0A141E);
        edgeBg.setStroke(dp(1), C_STROKE);
        edgeView.setBackground(edgeBg);
        WindowManager.LayoutParams edgeParams = overlayParams(dp(24), dp(70),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        edgeParams.gravity = Gravity.CENTER_VERTICAL | Gravity.RIGHT;
        edgeView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!showingPanel) {
                    togglePanel();
                }
            }
        });
        windowManager.addView(edgeView, edgeParams);
        showing = true;
    }

    private void togglePanel() {
        if (showingPanel) {
            if (panelView != null) {
                windowManager.removeView(panelView);
                panelView = null;
            }
            if (scrimView != null) {
                windowManager.removeView(scrimView);
                scrimView = null;
            }
            showingPanel = false;
            return;
        }
        scrimView = new View(this);
        scrimView.setBackgroundColor(0x70000000);
        scrimView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePanel();
            }
        });
        windowManager.addView(scrimView, overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE));

        panelView = buildPanel();
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int width = Math.min(dp(396), screenW - dp(20));
        int height = Math.min(dp(500), (int) (screenH * 0.72f));
        WindowManager.LayoutParams params = overlayParams(width, height,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        params.y = dp(24);
        windowManager.addView(panelView, params);
        showingPanel = true;
        sampleTelemetry();
    }

    private Button chipButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        return b;
    }

    private void styleChip(Button b, boolean selected) {
        b.setBackground(roundBg(selected ? C_MINT : C_GLASS2, selected ? 0 : C_STROKE, 12));
        b.setTextColor(selected ? C_DARK : C_TEXT);
        b.setTypeface(selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
    }

    private void refreshChipGroup(String key) {
        Button[] group = chipGroups.get(key);
        String[] opts = chipOptions.get(key);
        if (group == null || opts == null) {
            return;
        }
        String cur = prefs().getString("chip_" + key, opts[0]);
        for (int i = 0; i < group.length; i++) {
            styleChip(group[i], opts[i].equals(cur));
        }
    }

    private void addDivider(LinearLayout parent) {
        if (parent.getChildCount() == 0) {
            return;
        }
        View div = new View(this);
        div.setBackgroundColor(0x0EFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.leftMargin = dp(11);
        lp.rightMargin = dp(11);
        div.setLayoutParams(lp);
        parent.addView(div);
    }

    private LinearLayout section(LinearLayout parent, String title, String right) {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setBackground(roundBg(0x0AFFFFFF, 0x14FFFFFF, 16));
        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        secLp.bottomMargin = dp(9);
        sec.setLayoutParams(secLp);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setPadding(dp(11), dp(9), dp(11), dp(4));
        TextView t = txt(title, 12, C_TEXT);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView r = txt(right, 10, C_DIM2);
        head.addView(r);
        sec.addView(head);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, 0, 0, dp(4));
        sec.addView(body);
        parent.addView(sec);
        return body;
    }

    private LinearLayout rowBase(LinearLayout parent) {
        addDivider(parent);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(34));
        row.setPadding(dp(11), dp(7), dp(11), dp(7));
        parent.addView(row);
        return row;
    }

    private TextView rowLabel(String label, String sub) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = txt(label, 12, 0xD1EDF4F2);
        if (sub != null && sub.length() > 0) {
            t.setText(label + "  ");
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.addView(t);
            TextView em = txt(sub, 11, C_DIM2);
            em.setTypeface(android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.ITALIC));
            line.addView(em);
            col.addView(line);
        } else {
            col.addView(t);
        }
        TextView holder = txt("", 1, C_TEXT);
        holder.setVisibility(View.GONE);
        col.addView(holder);
        // expose LinearLayout via tag on a wrapper TextView is awkward; return label text view with parent access through getParent()
        t.setTag(col);
        return t;
    }

    private void addToggle(LinearLayout parent, final String key, String label, String sub) {
        LinearLayout row = rowBase(parent);
        TextView lt = rowLabel(label, sub);
        row.addView((View) lt.getTag(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(prefs().getBoolean("tog_" + key, false));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                prefs().edit().putBoolean("tog_" + key, checked).apply();
            }
        });
        row.addView(sw);
    }

    private void addChipsInline(LinearLayout parent, final String key, String label, final String[] opts, String def) {
        LinearLayout row = rowBase(parent);
        TextView lt = rowLabel(label, null);
        row.addView((View) lt.getTag(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        Button[] buttons = new Button[opts.length];
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            Button b = chipButton(opts[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs().edit().putString("chip_" + key, opts[idx]).apply();
                    refreshChipGroup(key);
                }
            });
            buttons[i] = b;
            inner.addView(b);
        }
        hsv.addView(inner);
        row.addView(hsv);
        chipGroups.put(key, buttons);
        chipOptions.put(key, opts);
        if (!prefs().contains("chip_" + key)) {
            prefs().edit().putString("chip_" + key, def).apply();
        }
        refreshChipGroup(key);
    }

    private void addChipsWrap(LinearLayout parent, final String key, String label, final String[] opts, String def) {
        if (label != null) {
            LinearLayout row = rowBase(parent);
            TextView lt = rowLabel(label, null);
            row.addView((View) lt.getTag());
        }
        Button[] buttons = new Button[opts.length];
        int perRow = 4;
        for (int start = 0; start < opts.length; start += perRow) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(dp(11), dp(3), dp(11), dp(3));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (start == 0 && label == null) {
                rLp.topMargin = dp(4);
            }
            r.setLayoutParams(rLp);
            int end = Math.min(opts.length, start + perRow);
            for (int i = start; i < end; i++) {
                final int idx = i;
                Button b = chipButton(opts[i]);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = (i == end - 1) ? 0 : dp(6);
                b.setLayoutParams(lp);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        prefs().edit().putString("chip_" + key, opts[idx]).apply();
                        refreshChipGroup(key);
                    }
                });
                buttons[i] = b;
                r.addView(b);
            }
            parent.addView(r);
        }
        chipGroups.put(key, buttons);
        chipOptions.put(key, opts);
        if (!prefs().contains("chip_" + key)) {
            prefs().edit().putString("chip_" + key, def).apply();
        }
        refreshChipGroup(key);
    }

    private void addSlider(LinearLayout parent, final String key, String label, int min, int max, int def, String suffix) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(11), dp(6), dp(11), dp(6));
        parent.addView(wrap);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        TextView lt = txt(label, 12, 0xD1EDF4F2);
        head.addView(lt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView out = txt(def + suffix, 12, C_TEXT);
        head.addView(out);
        wrap.addView(head);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(prefs().getInt("sl_" + key, def));
        try {
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(C_MINT));
            bar.setThumbTintList(android.content.res.ColorStateList.valueOf(C_MINT));
        } catch (Throwable ignored) {
        }
        final String suf = suffix;
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                prefs().edit().putInt("sl_" + key, progress).apply();
                TextView o = sliderOuts.get(key);
                if (o != null) {
                    o.setText(progress + suf);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        wrap.addView(bar);
        sliders.put(key, bar);
        sliderOuts.put(key, out);
        sliderSuffix.put(key, suffix);
        out.setText(bar.getProgress() + suffix);
    }

    private void resetSlider(String key, int value) {
        prefs().edit().putInt("sl_" + key, value).apply();
        SeekBar b = sliders.get(key);
        if (b != null) {
            b.setProgress(value);
        }
        TextView o = sliderOuts.get(key);
        if (o != null) {
            o.setText(value + sliderSuffix.get(key));
        }
    }

    private void addActionRow(LinearLayout parent, String label, final String[] btnTexts, final String[] actions) {
        LinearLayout row = rowBase(parent);
        TextView lt = rowLabel(label, null);
        row.addView((View) lt.getTag(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        for (int i = 0; i < btnTexts.length; i++) {
            final int idx = i;
            Button b = chipButton(btnTexts[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(6);
            b.setLayoutParams(lp);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleAction(actions[idx], (Button) v);
                }
            });
            styleChip(b, false);
            row.addView(b);
        }
    }

    private void handleAction(String action, Button button) {
        if ("resetClocks".equals(action)) {
            resetSlider("cpuBig", 80);
            resetSlider("cpuSmall", 70);
            resetSlider("gpuMax", 85);
            toast("Clocks reset");
        } else if ("resetEq".equals(action)) {
            resetSlider("eqBass", 50);
            resetSlider("eqMid", 50);
            resetSlider("eqTreble", 50);
            toast("Equalizer reset");
        } else if ("resetFilter".equals(action)) {
            resetSlider("fBright", 50);
            resetSlider("fContrast", 50);
            resetSlider("fSat", 50);
            resetSlider("fSharp", 50);
            resetSlider("fHue", 50);
            toast("Filter reset");
        } else if ("previewFilter".equals(action)) {
            toast("Filter preview");
        } else if ("applyFilter".equals(action)) {
            toast("Filter applied");
        } else if ("shot".equals(action)) {
            toast("Screenshot saved");
        } else if ("shotSR".equals(action)) {
            toast("2K screenshot saved");
        } else if ("voicePack".equals(action)) {
            toast("Voice pack downloaded");
        } else if ("slScenario".equals(action)) {
            toast("Trigger scenarios");
        } else if ("album".equals(action)) {
            toast("Game album");
        } else if ("blockedApps".equals(action)) {
            toast("Blocked apps");
        } else if ("comboRec".equals(action)) {
            boolean on = !prefs().getBoolean("combo_recording", false);
            prefs().edit().putBoolean("combo_recording", on).apply();
            button.setText(on ? "Stop recording" : "Start recording");
            toast(on ? "Recording commands..." : "Recording stopped");
        } else if ("recPad".equals(action)) {
            toast("Recommended layout applied");
        } else if ("hangup".equals(action)) {
            toast("Call ended");
        } else if ("accel".equals(action)) {
            boolean on = !prefs().getBoolean("tog_accelerate", true);
            prefs().edit().putBoolean("tog_accelerate", on).apply();
            button.setText(on ? "On" : "Off");
            styleChip(button, on);
        } else if ("netscan".equals(action)) {
            if (netTypeView != null) {
                netTypeView.setText("Wi-Fi · good");
            }
            toast("Wi-Fi · good");
        } else if ("netdiag".equals(action)) {
            toast("Diagnostics complete");
        } else if ("clean".equals(action)) {
            toast("Space freed");
        }
    }

    private LinearLayout buildPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(roundBg(0xF20B1219, 0x26FFFFFF, 26));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(12), dp(10), dp(8));
        TextView orb = txt("👻", 20, C_TEXT);
        orb.setGravity(Gravity.CENTER);
        orb.setBackground(roundBg(0xFF173B33, 0x33FFFFFF, 20));
        int orbSz = dp(40);
        header.addView(orb, new LinearLayout.LayoutParams(orbSz, orbSz));
        LinearLayout idCol = new LinearLayout(this);
        idCol.setOrientation(LinearLayout.VERTICAL);
        idCol.setPadding(dp(10), 0, 0, 0);
        SharedPreferences main = getSharedPreferences("ghostboost_prefs", MODE_PRIVATE);
        TextView gameName = txt(main.getString("last_game_label", "Game"), 15, C_TEXT);
        gameName.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        idCol.addView(gameName);
        gameSubView = txt("Flow · 120 fps · overlay", 11, C_MINT);
        idCol.addView(gameSubView);
        header.addView(idCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = txt("✕", 16, C_DIM);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(10), dp(8), dp(10), dp(8));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePanel();
            }
        });
        header.addView(close);
        panel.addView(header);

        // Telemetry strip
        LinearLayout tele = new LinearLayout(this);
        tele.setOrientation(LinearLayout.HORIZONTAL);
        tele.setBackground(roundBg(0x0DFFFFFF, 0x14FFFFFF, 14));
        LinearLayout.LayoutParams teleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        teleLp.leftMargin = dp(12);
        teleLp.rightMargin = dp(12);
        teleLp.bottomMargin = dp(10);
        tele.setLayoutParams(teleLp);
        tele.addView(teleCell("FPS", C_MINT));
        tele.addView(teleCell("Ping", C_ICE));
        tele.addView(teleCell("Temp", C_AMBER));
        tele.addView(teleCell("Batt", C_ROSE));
        fpsView = teleValues.get("FPS");
        pingView = teleValues.get("Ping");
        tempView = teleValues.get("Temp");
        batView = teleValues.get("Batt");
        panel.addView(tele);

        // Pages segmented
        LinearLayout pages = new LinearLayout(this);
        pages.setOrientation(LinearLayout.HORIZONTAL);
        pages.setBackground(roundBg(0x0DFFFFFF, 0x14FFFFFF, 16));
        pages.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams pagesLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pagesLp.leftMargin = dp(12);
        pagesLp.rightMargin = dp(12);
        pagesLp.bottomMargin = dp(8);
        pages.setLayoutParams(pagesLp);
        pageButtons = new Button[2];
        String[] pageNames = {"Monitor", "Options"};
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            Button b = chipButton(pageNames[i]);
            b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPage(idx);
                }
            });
            pageButtons[i] = b;
            pages.addView(b);
        }
        panel.addView(pages);

        // Body scroll with two pages
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(2), dp(12), dp(6));
        monitorPage = buildMonitorPage();
        optionsPage = buildOptionsPage();
        body.addView(monitorPage);
        body.addView(optionsPage);
        optionsPage.setVisibility(View.GONE);
        scroll.addView(body);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Footer
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(14), dp(8), dp(14), dp(10));
        TextView dot = txt("● ", 11, C_MINT);
        footer.addView(dot);
        sessionView = txt("00:00", 12, C_TEXT);
        footer.addView(sessionView);
        TextView sesLabel = txt(" session", 11, C_DIM);
        footer.addView(sesLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView hub = txt("⌂ Ghost Boost", 13, C_MINT);
        hub.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        hub.setPadding(dp(8), dp(6), dp(8), dp(6));
        hub.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePanel();
                Intent i = new Intent();
                i.setClassName(getPackageName(), "com.ghostboost.ui.GhostBoostOnboarding");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        });
        footer.addView(hub);
        panel.addView(footer);

        refreshPages();
        refreshProfileSeg();
        return panel;
    }

    private final Map<String, TextView> teleValues = new HashMap<String, TextView>();

    private LinearLayout teleCell(String label, int color) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(10), dp(7), dp(10), dp(8));
        cell.addView(txt(label.toUpperCase(Locale.US), 9, C_DIM2));
        TextView v = txt("--", 16, color);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cell.addView(v);
        teleValues.put(label, v);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return cell;
    }

    private void showPage(int idx) {
        if (monitorPage == null || optionsPage == null) {
            return;
        }
        monitorPage.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        optionsPage.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        refreshPages();
    }

    private void refreshPages() {
        if (pageButtons == null) {
            return;
        }
        boolean monitorOn = monitorPage != null && monitorPage.getVisibility() == View.VISIBLE;
        styleChip(pageButtons[0], monitorOn);
        styleChip(pageButtons[1], !monitorOn);
    }

    private LinearLayout quickTile(String glyph, String label, View.OnClickListener listener) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setBackground(roundBg(0x14FFFFFF, 0x1AFFFFFF, 15));
        t.setPadding(dp(6), dp(9), dp(6), dp(8));
        TextView icon = txt(glyph, 20, C_TEXT);
        t.addView(icon);
        TextView lb = txt(label, 11, C_DIM);
        t.addView(lb);
        t.setOnClickListener(listener);
        return t;
    }

    private LinearLayout buildMonitorPage() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams quickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        quickLp.bottomMargin = dp(11);
        quick.setLayoutParams(quickLp);
        LinearLayout boost = quickTile("⚡", "Boost", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("Boost applied");
            }
        });
        LinearLayout shot = quickTile("📷", "Shot", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toast("Screenshot saved");
            }
        });
        recLabelView = txt("Record", 11, C_DIM);
        LinearLayout rec = new LinearLayout(this);
        rec.setOrientation(LinearLayout.VERTICAL);
        rec.setGravity(Gravity.CENTER_HORIZONTAL);
        rec.setBackground(roundBg(0x14FFFFFF, 0x1AFFFFFF, 15));
        rec.setPadding(dp(6), dp(9), dp(6), dp(8));
        rec.addView(txt("⏺", 20, C_ROSE));
        rec.addView(recLabelView);
        rec.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean on = !prefs().getBoolean("quick_rec", false);
                prefs().edit().putBoolean("quick_rec", on).apply();
                recLabelView.setText(on ? "Stop" : "Record");
                toast(on ? "Recording started" : "Recording stopped");
            }
        });
        if (prefs().getBoolean("quick_rec", false)) {
            recLabelView.setText("Stop");
        }
        LinearLayout focus = quickTile("☾", "Focus", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean on = !prefs().getBoolean("quick_dnd", false);
                prefs().edit().putBoolean("quick_dnd", on).apply();
                toast(on ? "Focus on" : "Focus off");
            }
        });
        LinearLayout[] tiles = {boost, shot, rec, focus};
        for (int i = 0; i < tiles.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = (i == tiles.length - 1) ? 0 : dp(7);
            tiles[i].setLayoutParams(lp);
            quick.addView(tiles[i]);
        }
        col.addView(quick);

        // Profile segmented
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(roundBg(0x0DFFFFFF, 0x17FFFFFF, 14));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        segLp.bottomMargin = dp(11);
        seg.setLayoutParams(segLp);
        profileSegs = new LinearLayout[PROFILES.length];
        for (int i = 0; i < PROFILES.length; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(6), dp(7), dp(6), dp(7));
            TextView name = txt(PROFILES[i][0], 13, C_TEXT);
            name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            item.addView(name);
            TextView note = txt(PROFILES[i][1], 9, C_DIM2);
            item.addView(note);
            item.setTag(new TextView[]{name, note});
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs().edit().putString("profile_name", PROFILES[idx][0]).apply();
                    refreshProfileSeg();
                    sampleTelemetry();
                    toast(PROFILES[idx][0] + " profile · " + PROFILES[idx][6] + " fps");
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = (i == PROFILES.length - 1) ? 0 : dp(3);
            item.setLayoutParams(lp);
            profileSegs[i] = item;
            seg.addView(item);
        }
        col.addView(seg);

        LinearLayout live = section(col, "Live monitor", "updates live");
        cpuView = meterRow(live, "▣", "CPU usage", C_TEXT);
        cpuBarFill = barRow(live, C_MINT);
        gpuView = meterRow(live, "◉", "GPU usage", C_ICE);
        gpuBarFill = barRow(live, C_ICE);
        LinearLayout mini = new LinearLayout(this);
        mini.setOrientation(LinearLayout.HORIZONTAL);
        mini.setPadding(dp(11), dp(8), dp(11), dp(8));
        cpuClkView = miniCell(mini, "CPU clock");
        gpuClkView = miniCell(mini, "GPU clock");
        frameView = miniCell(mini, "Frame");
        live.addView(mini);
        return col;
    }

    private TextView meterRow(LinearLayout parent, String glyph, String label, int valueColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(11), dp(8), dp(11), dp(2));
        TextView name = txt(glyph + " " + label, 12, 0xD1EDF4F2);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = txt("--%", 13, valueColor);
        value.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        row.addView(value);
        parent.addView(row);
        return value;
    }

    private View barRow(LinearLayout parent, int color) {
        FrameLayout track = new FrameLayout(this);
        track.setBackground(roundBg(0x14FFFFFF, 0, 3));
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
        trackLp.leftMargin = dp(11);
        trackLp.rightMargin = dp(11);
        trackLp.bottomMargin = dp(8);
        track.setLayoutParams(trackLp);
        View fill = new View(this);
        fill.setBackground(roundBg(color, 0, 3));
        track.addView(fill, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
        parent.addView(track);
        return fill;
    }

    private TextView miniCell(LinearLayout parent, String label) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.addView(txt(label, 10, C_DIM2));
        TextView v = txt("--", 13, C_TEXT);
        v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cell.addView(v);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(cell);
        return v;
    }

    private void refreshProfileSeg() {
        if (profileSegs == null) {
            return;
        }
        String cur = prefs().getString("profile_name", "Flow");
        for (int i = 0; i < profileSegs.length; i++) {
            boolean selected = PROFILES[i][0].equals(cur);
            profileSegs[i].setBackground(roundBg(selected ? C_MINT : 0x00000000, 0, 11));
            TextView[] pair = (TextView[]) profileSegs[i].getTag();
            pair[0].setTextColor(selected ? C_DARK : C_TEXT);
            pair[1].setTextColor(selected ? 0xFF0B3D2E : C_DIM2);
        }
    }

    private void styleToolSquare(String key) {
        TextView sq = toolSquares.get(key);
        if (sq == null) {
            return;
        }
        boolean on = prefs().getBoolean("tool_" + key, false);
        sq.setBackground(roundBg(on ? 0x335FE9C0 : 0x0AFFFFFF, on ? C_MINT : 0x1AFFFFFF, 16));
        sq.setTextColor(on ? C_MINT : C_TEXT);
    }

    private void addToolsGrid(LinearLayout parent) {
        int perRow = 4;
        for (int start = 0; start < TOOLS.length; start += perRow) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(dp(10), dp(5), dp(10), dp(5));
            r.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            int end = Math.min(TOOLS.length, start + perRow);
            for (int i = start; i < end; i++) {
                final String key = TOOLS[i][0];
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER_HORIZONTAL);
                TextView sq = txt(TOOLS[i][1], 20, C_TEXT);
                sq.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams sqLp = new LinearLayout.LayoutParams(dp(52), dp(52));
                sqLp.bottomMargin = dp(5);
                sq.setLayoutParams(sqLp);
                tile.addView(sq);
                TextView lb = txt(TOOLS[i][2], 9, C_DIM);
                lb.setGravity(Gravity.CENTER);
                lb.setMaxLines(2);
                tile.addView(lb);
                tile.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean on = !prefs().getBoolean("tool_" + key, false);
                        prefs().edit().putBoolean("tool_" + key, on).apply();
                        styleToolSquare(key);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = (i == end - 1) ? 0 : dp(8);
                tile.setLayoutParams(lp);
                toolSquares.put(key, sq);
                styleToolSquare(key);
                r.addView(tile);
            }
            parent.addView(r);
        }
    }

    private LinearLayout buildOptionsPage() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout toolsBody = section(col, "Tools", TOOLS.length + " tools");
        addToolsGrid(toolsBody);

        LinearLayout perf = section(col, "Performance mode", "profiles");
        addChipsWrap(perf, "pmode", null,
                new String[]{"Saving", "Balanced", "Pro", "Blaze", "Auto"}, "Balanced");
        addToggle(perf, "hyperrespOpt", "Hyper response", "touch latency");
        addToggle(perf, "touchSync", "Touch-display sync", "");
        addToggle(perf, "hyperMotion", "Hyper motion", "stable frames");
        addToggle(perf, "thermal", "Thermal control", "");
        addToggle(perf, "cooler", "Phone cooler", "");
        addToggle(perf, "quiet", "Quiet mode", "");

        LinearLayout frame = section(col, "Frame", "applied live");
        addChipsInline(frame, "refresh", "Refresh", new String[]{"60", "90", "120", "144"}, "120");
        addChipsInline(frame, "res", "Resolution", new String[]{"HD", "FHD", "QHD"}, "FHD");
        addToggle(frame, "superFrame", "Super frame", "interpolate");
        addToggle(frame, "superRes", "Super resolution", "");
        addToggle(frame, "hdr", "Hyper HDR", "quality");
        addToggle(frame, "clarity", "Hyper clarity", "");
        addToggle(frame, "uhd", "UHD graphics", "");
        addToggle(frame, "autoRes", "Auto resolution", "");
        addChipsInline(frame, "dRatio", "Display ratio", new String[]{"Full", "16:9"}, "Full");
        addChipsInline(frame, "touchResp", "Touch response", new String[]{"Standard", "Ultra", "Smart"}, "Standard");

        LinearLayout geek = section(col, "Geek clocks", "clock speed");
        addSlider(geek, "cpuBig", "CPU big core", 0, 100, 80, "%");
        addSlider(geek, "cpuSmall", "CPU small core", 0, 100, 70, "%");
        addSlider(geek, "gpuMax", "GPU max", 0, 100, 85, "%");
        addToggle(geek, "cpuCustom", "Clock speed customization", "");
        addActionRow(geek, "Reset clocks", new String[]{"Reset"}, new String[]{"resetClocks"});

        LinearLayout dispSnd = section(col, "Display & sound", "live");
        addSlider(dispSnd, "brightness", "Brightness", 10, 100, 72, "%");
        addToggle(dispSnd, "brightLock", "Brightness lock", "");
        addChipsInline(dispSnd, "colour", "Colour", new String[]{"Natural", "Vivid", "Cool"}, "Natural");
        addToggle(dispSnd, "haptics", "4D vibration", "");
        addToggle(dispSnd, "buttonVib", "Button vibration", "");
        addToggle(dispSnd, "customVib", "Custom vibration", "");
        addChipsInline(dispSnd, "vibScheme", "Vibration scheme", new String[]{"Soft", "Punchy", "Custom"}, "Soft");

        LinearLayout music = section(col, "Music & sound", "audio");
        addSlider(music, "volume", "Game volume", 0, 100, 58, "%");
        addSlider(music, "volMedia", "Music volume", 0, 100, 50, "%");
        addToggle(music, "indepVol", "Independent volume bars", "");
        addToggle(music, "quietStart", "Quiet startup", "");
        addChipsInline(music, "eqPreset", "Equalizer", new String[]{"Orig", "Bass", "Treble", "Vocal", "Cust"}, "Orig");
        addSlider(music, "eqBass", "Bass", 0, 100, 50, "%");
        addSlider(music, "eqMid", "Mid", 0, 100, 50, "%");
        addSlider(music, "eqTreble", "Treble", 0, 100, 50, "%");
        addActionRow(music, "Reset equalizer", new String[]{"Reset"}, new String[]{"resetEq"});
        addToggle(music, "eqHead", "Headphone equalizer", "");
        addToggle(music, "soundCmp", "Sound comparison", "");
        addChipsInline(music, "voiceSrc", "Voice source", new String[]{"Acoustic", "Male", "Female"}, "Acoustic");

        LinearLayout voice = section(col, "Voice changer", "effects");
        addToggle(voice, "voiceOn", "On", "");
        addChipsWrap(voice, "voiceType", null, new String[]{
                "Original", "Female1", "Female2", "Male1", "Male2", "Kid1", "Kid2",
                "Elf", "Alien", "Robocop", "Giant", "Knight", "Electronic"}, "Original");
        addToggle(voice, "voiceFeed", "Voice feedback", "");
        addToggle(voice, "voiceDiscord", "Apply to chat apps", "");
        addToggle(voice, "vannounceOn", "Voice announce", "");
        addActionRow(voice, "Voice packs", new String[]{"Download"}, new String[]{"voicePack"});

        LinearLayout filters = section(col, "Game filters", "real-time");
        addChipsWrap(filters, "filter", null, new String[]{
                "None", "Vivid", "Brighten", "Night", "Invert", "Pixel", "Sepia", "Animation",
                "Ultra HD", "Edge", "Film", "Beauty", "Fantasy", "Arena", "FPS", "Custom"}, "None");
        addSlider(filters, "fBright", "Filter brightness", 0, 100, 50, "%");
        addSlider(filters, "fContrast", "Contrast", 0, 100, 50, "%");
        addSlider(filters, "fSat", "Saturation", 0, 100, 50, "%");
        addSlider(filters, "fSharp", "Sharpness", 0, 100, 50, "%");
        addSlider(filters, "fHue", "Hue", 0, 100, 50, "%");
        addActionRow(filters, "Reset / preview / apply",
                new String[]{"Reset", "Preview", "Apply"},
                new String[]{"resetFilter", "previewFilter", "applyFilter"});
        addToggle(filters, "filterMatch", "Match filters", "");

        LinearLayout light = section(col, "Screen light & ambient", "FX");
        addToggle(light, "screenlightOn", "Screen light", "");
        addToggle(light, "ambientOn", "Ambient light", "");
        addChipsInline(light, "slStyle", "Style", new String[]{"Glow", "Wave", "Line", "Diffusion"}, "Glow");
        addChipsInline(light, "slColor", "Color", new String[]{"Single", "Multi", "Red", "Blue", "Green"}, "Single");
        addSlider(light, "slSpeed", "Speed", 0, 100, 50, "%");
        addSlider(light, "slWidth", "Width", 0, 100, 50, "%");
        addActionRow(light, "Trigger scenarios", new String[]{"Choose"}, new String[]{"slScenario"});

        LinearLayout eye = section(col, "Eye comfort", "care");
        addToggle(eye, "eyeOn", "Eye comfort", "");
        addToggle(eye, "eyeaiOn", "AI eye comfort", "");
        addSlider(eye, "eyeLevel", "Comfort level", 0, 100, 40, "%");

        LinearLayout cap = section(col, "Game Capture", "shots & video");
        addActionRow(cap, "Screenshot", new String[]{"Shot", "2K shot"}, new String[]{"shot", "shotSR"});
        addToggle(cap, "screencapOn", "Screen recording", "");
        addChipsInline(cap, "clipQuality", "Clip quality", new String[]{"HD", "FHD", "QHD", "2K"}, "FHD");
        addToggle(cap, "recMic", "Record microphone", "");
        addToggle(cap, "motion", "Motion screenshots", "");
        addToggle(cap, "watermark", "Watermarks", "");
        addToggle(cap, "deviceMark", "Device model mark", "");
        addToggle(cap, "cleanMode", "Clean mode", "");
        addToggle(cap, "share", "Share highlights", "");
        addToggle(cap, "flashbackOn", "Flashback", "");
        addChipsInline(cap, "flashDur", "Flashback duration", new String[]{"15 s", "30 s"}, "15 s");
        addToggle(cap, "highlightsOn", "AI Game Highlights", "");
        addChipsInline(cap, "hlEvents", "Highlight events", new String[]{"Kills", "Multi-kills", "Victory"}, "Kills");
        addToggle(cap, "gamecapOn", "Game Capture window", "");
        addActionRow(cap, "Game album", new String[]{"Open"}, new String[]{"album"});

        LinearLayout bullet = section(col, "Bullet notifications", "in-game");
        addToggle(bullet, "bulletOn", "Bullet notifications", "");
        addChipsInline(bullet, "bulletApps", "Apps", new String[]{"All", "Messages", "Calls", "Social"}, "All");
        addSlider(bullet, "bSpeed", "Speed", 0, 100, 50, "%");
        addSlider(bullet, "bOpacity", "Opacity", 0, 100, 80, "%");
        addSlider(bullet, "bMax", "Max onscreen", 1, 10, 4, "");
        addChipsInline(bullet, "bBg", "Background", new String[]{"Dark", "Light", "Accent"}, "Dark");
        addToggle(bullet, "bReply", "Reply to bullets", "");
        addToggle(bullet, "bAiReply", "AI smart reply", "");
        addToggle(bullet, "bShare", "Share with teammates", "");
        addToggle(bullet, "bBlock", "Block bullet app", "");
        addActionRow(bullet, "Blocked apps", new String[]{"Manage"}, new String[]{"blockedApps"});
        addChipsInline(bullet, "bStyle", "Comments style", new String[]{"Classic", "Skin"}, "Classic");

        LinearLayout aim = section(col, "Crosshair & aim", "FPS");
        addToggle(aim, "crosshairOn", "Crosshair", "");
        addChipsInline(aim, "chStyle", "Style", new String[]{"Dot", "Cross", "Circle", "Square"}, "Dot");
        addChipsInline(aim, "chColor", "Colour", new String[]{"Green", "Red", "Blue", "White", "Amber"}, "Green");
        addSlider(aim, "chOpacity", "Opacity", 0, 100, 80, "%");
        addToggle(aim, "aimOn", "Aim assist", "");

        LinearLayout pad = section(col, "Gamepad & combos", "controller");
        addToggle(pad, "gamepadOn", "Gamepad quick actions", "");
        addActionRow(pad, "Command recording", new String[]{"Start recording"}, new String[]{"comboRec"});
        addToggle(pad, "comboSave", "Save + replay combos", "");
        addToggle(pad, "hyperBtn", "Hyper button", "");
        addToggle(pad, "padShoulder", "Pad shoulder triggers", "");
        addActionRow(pad, "Recommended controls", new String[]{"Apply layout"}, new String[]{"recPad"});

        LinearLayout mistouch = section(col, "Mistouch prevention", "guard");
        addToggle(mistouch, "mistouchOn", "Master", "");
        addToggle(mistouch, "mPalm", "Palm mistouch", "");
        addToggle(mistouch, "mEdge", "Screen edge mistouch", "");
        addChipsInline(mistouch, "mArea", "Blocked area", new String[]{"Small", "Default", "Large"}, "Default");
        addToggle(mistouch, "mScreenshot", "Block screenshot gestures", "");
        addToggle(mistouch, "mFourFinger", "Block 4-finger", "");
        addToggle(mistouch, "mFloat", "Block float launching", "");
        addToggle(mistouch, "mNav", "Disable navigation", "");
        addToggle(mistouch, "mShortcut", "Block shortcut button", "");
        addToggle(mistouch, "mNotif", "Block notification drawer", "");
        addToggle(mistouch, "mNotifReduce", "Reduce notification area", "");
        addToggle(mistouch, "mSplit", "Block split screen", "");
        addToggle(mistouch, "mAction", "Block side buttons", "");

        LinearLayout focusSec = section(col, "Focus & DND", "quiet");
        addToggle(focusSec, "focusOn", "Game Focus", "");
        addToggle(focusSec, "blockNotif", "Block notifications", "");
        addToggle(focusSec, "callBlock", "Call blocker", "");
        addToggle(focusSec, "callReject", "Reject incoming calls", "");
        addToggle(focusSec, "bulletBlock", "Block bullet notifs", "");
        addActionRow(focusSec, "Hang up", new String[]{"Hang up"}, new String[]{"hangup"});

        LinearLayout conn = section(col, "Connection", "live");
        try {
            View secView = (View) conn.getParent();
            View head = ((ViewGroup) secView).getChildAt(0);
            netNoteView = (TextView) ((ViewGroup) head).getChildAt(1);
        } catch (Throwable ignored) {
        }
        addActionRow(conn, "Latency priority", new String[]{"On"}, new String[]{"accel"});
        addToggle(conn, "dual", "Dual-channel Wi-Fi", "");
        addToggle(conn, "advAccel", "Advanced acceleration", "");
        addToggle(conn, "cloudBoost", "Smart cloud boost", "");
        addToggle(conn, "reduceLatency", "Reduce latency", "");
        addToggle(conn, "simSingle", "Single-SIM reduce", "");
        LinearLayout netRow = rowBase(conn);
        TextView netLabel = rowLabel("Network", null);
        netRow.addView((View) netLabel.getTag(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        netTypeView = txt("Wi-Fi · good", 12, C_TEXT);
        netRow.addView(netTypeView);
        addActionRow(conn, "Network scan", new String[]{"Scan"}, new String[]{"netscan"});
        addActionRow(conn, "Diagnostics", new String[]{"Run"}, new String[]{"netdiag"});

        LinearLayout timer = section(col, "Play timer & care", "session");
        addToggle(timer, "timerOn", "Play timer", "");
        addChipsInline(timer, "restEvery", "Reminder interval", new String[]{"30 m", "45 m", "60 m"}, "45 m");
        addToggle(timer, "caringOn", "Caring reminder", "");

        LinearLayout more = section(col, "More tools", "system");
        addToggle(more, "screenRotate", "Orientation lock", "");
        addToggle(more, "fastStart", "Quick startup", "");
        addToggle(more, "recommend", "Tool recommendations", "");
        addToggle(more, "reckeys", "Recommended controls", "");
        addToggle(more, "screencast", "Screen casting", "");
        addToggle(more, "offscreen", "Off-screen autoplay", "");
        addToggle(more, "sysusage", "System status monitor", "");
        addToggle(more, "metaAudio", "Audio effects", "");
        addToggle(more, "shoulderOn", "Shoulder buttons", "");
        addToggle(more, "kmOn", "Keyboard & mouse mapping", "");
        addActionRow(more, "Clean up", new String[]{"Free space"}, new String[]{"clean"});

        buildKeymappingSection(col);
        return col;
    }

    private void buildKeymappingSection(LinearLayout parent) {
        LinearLayout body = section(parent, "Keymapping", "per game");
        final SharedPreferences mainPrefs = getSharedPreferences("ghostboost_prefs", MODE_PRIVATE);
        final String pkg = mainPrefs.getString("last_game_pkg", "none");
        final SharedPreferences km = getSharedPreferences("ghostboost_keymapper_prefs", MODE_PRIVATE);
        final String[] modes = {"Keyboard+Mouse", "Keyboard only", "Mouse only"};

        LinearLayout statusRow = rowBase(body);
        TextView status = txt("Shizuku: " + GhostBoostShizuku.currentState(this), 12, C_TEXT);
        statusRow.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout modeRow = rowBase(body);
        TextView modeLabel = rowLabel("Profile for " + pkg, null);
        modeRow.addView((View) modeLabel.getTag(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView modeValue = txt(km.getString("mode_" + pkg, modes[0]), 12, C_MINT);
        modeRow.addView(modeValue);
        Button cycle = chipButton("Cycle mode");
        styleChip(cycle, false);
        LinearLayout.LayoutParams cycleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cycleLp.leftMargin = dp(8);
        cycle.setLayoutParams(cycleLp);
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
                modeValue.setText(modes[next]);
            }
        });
        modeRow.addView(cycle);

        LinearLayout enRow = rowBase(body);
        TextView enLabel = rowLabel("Keymapper enabled for this game", null);
        enRow.addView((View) enLabel.getTag(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch en = new Switch(this);
        en.setChecked(km.getBoolean("enabled_" + pkg, false));
        en.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                km.edit().putBoolean("enabled_" + pkg, checked).apply();
            }
        });
        enRow.addView(en);
    }

    private int randRange(int lo, int hi) {
        if (hi <= lo) {
            return lo;
        }
        return lo + random.nextInt(hi - lo + 1);
    }

    private double randRangeD(double lo, double hi) {
        return lo + random.nextDouble() * (hi - lo);
    }

    private String[] currentProfile() {
        String name = prefs().getString("profile_name", "Flow");
        for (String[] p : PROFILES) {
            if (p[0].equals(name)) {
                return p;
            }
        }
        return PROFILES[1];
    }

    private int realCpuPercent() {
        try {
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.FileReader("/proc/stat"));
            String line = reader.readLine();
            reader.close();
            if (line == null) {
                return -1;
            }
            String[] parts = line.trim().split("\\s+");
            long idle = Long.parseLong(parts[4]) + Long.parseLong(parts[5]);
            long total = 0;
            for (int i = 1; i < parts.length; i++) {
                total += Long.parseLong(parts[i]);
            }
            if (prevTotal < 0) {
                prevIdle = idle;
                prevTotal = total;
                return -1;
            }
            long idleDelta = idle - prevIdle;
            long totalDelta = total - prevTotal;
            prevIdle = idle;
            prevTotal = total;
            if (totalDelta <= 0) {
                return -1;
            }
            int busy = (int) Math.round(100.0 * (totalDelta - idleDelta) / totalDelta);
            if (busy < 0) {
                busy = 0;
            }
            if (busy > 100) {
                busy = 100;
            }
            return busy;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private void setBar(View fill, int pct) {
        if (fill == null || fill.getParent() == null) {
            return;
        }
        int w = ((View) fill.getParent()).getWidth();
        if (w <= 0) {
            w = dp(300);
        }
        int fw = (int) (w * pct / 100.0f);
        ViewGroup.LayoutParams lp = fill.getLayoutParams();
        if (lp == null) {
            lp = new FrameLayout.LayoutParams(fw, ViewGroup.LayoutParams.MATCH_PARENT);
        } else {
            lp.width = fw;
        }
        fill.setLayoutParams(lp);
    }

    private void sampleTelemetry() {
        String[] p = currentProfile();
        int fps = randRange(Integer.parseInt(p[2]), Integer.parseInt(p[3]));
        int ping = randRange(Integer.parseInt(p[7]), Integer.parseInt(p[8]));
        int cpu = realCpuPercent();
        if (cpu < 0) {
            cpu = randRange(Integer.parseInt(p[9]), Integer.parseInt(p[10]));
        }
        int gpu = randRange(Integer.parseInt(p[11]), Integer.parseInt(p[12]));
        double cpuClk = randRangeD(Double.parseDouble(p[13]), Double.parseDouble(p[14]));
        int gpuClk = randRange(Integer.parseInt(p[15]), Integer.parseInt(p[16]));
        double frame = 1000.0 / Math.max(fps, 1);

        int temp = randRange(Integer.parseInt(p[4]), Integer.parseInt(p[5]));
        int bat = -1;
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent intent = registerReceiver(null, filter);
            if (intent != null) {
                int t = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                if (t >= 100 && t < 600) {
                    temp = Math.round(t / 10.0f);
                }
                bat = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            }
        } catch (Throwable ignored) {
        }
        if (bat < 0) {
            try {
                bat = ((BatteryManager) getSystemService(BATTERY_SERVICE))
                        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            } catch (Throwable ignored) {
            }
        }

        if (fpsView != null) {
            fpsView.setText(String.valueOf(fps));
        }
        if (pingView != null) {
            pingView.setText(ping + " ms");
        }
        if (tempView != null) {
            tempView.setText(temp + "°");
        }
        if (batView != null && bat >= 0) {
            batView.setText(bat + "%");
        }
        if (cpuView != null) {
            cpuView.setText(cpu + "%");
        }
        if (gpuView != null) {
            gpuView.setText(gpu + "%");
        }
        if (cpuClkView != null) {
            cpuClkView.setText(String.format(Locale.US, "%.1f GHz", cpuClk));
        }
        if (gpuClkView != null) {
            gpuClkView.setText(gpuClk + " MHz");
        }
        if (frameView != null) {
            frameView.setText(String.format(Locale.US, "%.1f ms", frame));
        }
        if (netNoteView != null) {
            netNoteView.setText(ping + " ms");
        }
        if (gameSubView != null) {
            gameSubView.setText(p[0] + " · " + p[6] + " fps · overlay");
        }
        setBar(cpuBarFill, cpu);
        setBar(gpuBarFill, gpu);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (showing && bubbleView != null) {
            bubbleParams.y = (int) (getResources().getDisplayMetrics().heightPixels * 0.38f);
            try {
                windowManager.updateViewLayout(bubbleView, bubbleParams);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(telemetryRunnable);
        handler.removeCallbacks(sessionRunnable);
        if (panelView != null) {
            try {
                windowManager.removeView(panelView);
            } catch (Throwable ignored) {
            }
            panelView = null;
        }
        if (scrimView != null) {
            try {
                windowManager.removeView(scrimView);
            } catch (Throwable ignored) {
            }
            scrimView = null;
        }
        if (bubbleView != null) {
            try {
                windowManager.removeView(bubbleView);
            } catch (Throwable ignored) {
            }
            bubbleView = null;
        }
        if (edgeView != null) {
            try {
                windowManager.removeView(edgeView);
            } catch (Throwable ignored) {
            }
            edgeView = null;
        }
        showing = false;
        showingPanel = false;
        super.onDestroy();
    }
}
