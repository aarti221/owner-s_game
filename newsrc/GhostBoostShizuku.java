package com.ghostboost.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;

import java.lang.reflect.Method;

public class GhostBoostShizuku {

    public static final String PREFS = "ghostboost_prefs";
    public static final String KEY_ACTIVATED = "keymapper_activated";
    public static final String KEY_REQUESTED = "keymapper_requested";
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    public static void refresh(final Context ctx, final TextView statusView, final Button toggleButton) {
        String state = currentState(ctx);
        if (statusView != null) {
            statusView.setText("Keymapper (Shizuku): " + state);
        }
        if (toggleButton != null) {
            boolean activated = isActivated(ctx);
            toggleButton.setText(activated ? "Deactivate keymapper" : "Activate keymapper");
            toggleButton.setEnabled(!"not installed".equals(state));
        }
    }

    public static boolean isActivated(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ACTIVATED, false)
                && "active".equals(currentState(ctx));
    }

    public static void toggle(final Context ctx, final TextView statusView, final Button toggleButton) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.getBoolean(KEY_ACTIVATED, false)) {
            sp.edit().putBoolean(KEY_ACTIVATED, false).putBoolean(KEY_REQUESTED, false).apply();
            refresh(ctx, statusView, toggleButton);
            return;
        }
        sp.edit().putBoolean(KEY_REQUESTED, true).apply();
        requestPermissionReflective(ctx);
        refresh(ctx, statusView, toggleButton);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                refresh(ctx, statusView, toggleButton);
            }
        }, 2000);
    }

    // Real status only: not installed / needs activation / permission denied / active / failed.
    public static String currentState(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return "not installed";
        }
        try {
            Class<?> shizuku = Class.forName("rikka.shizuku.Shizuku");
            Method ping = shizuku.getMethod("pingBinder");
            Object alive = ping.invoke(null);
            if (alive == null || !((Boolean) alive).booleanValue()) {
                return "needs Shizuku activation";
            }
            Method check = shizuku.getMethod("checkSelfPermission");
            Object result = check.invoke(null);
            int grant = result instanceof Integer ? ((Integer) result).intValue() : -1;
            if (grant == PackageManager.PERMISSION_GRANTED) {
                SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                if (sp.getBoolean(KEY_REQUESTED, false)) {
                    sp.edit().putBoolean(KEY_ACTIVATED, true).apply();
                }
                return "active";
            }
            return "permission denied";
        } catch (Throwable t) {
            return "failed";
        }
    }

    private static void requestPermissionReflective(Context ctx) {
        try {
            Class<?> shizuku = Class.forName("rikka.shizuku.Shizuku");
            Method request = shizuku.getMethod("requestPermission", int.class);
            request.invoke(null, 1001);
        } catch (Throwable ignored) {
        }
    }
}
