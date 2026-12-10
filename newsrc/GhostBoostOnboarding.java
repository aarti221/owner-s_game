package com.ghostboost.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;

public class GhostBoostOnboarding extends Activity {

    private static final String PREFS = "ghostboost_prefs";
    private static final String KEY_DONE = "onboarding_done";
    private static final String[] ALL_PERMISSIONS = {
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
        Manifest.permission.MODIFY_AUDIO_SETTINGS,
        Manifest.permission.SYSTEM_ALERT_WINDOW
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (sp.getBoolean(KEY_DONE, false)) {
            startActivity(new Intent(this, GhostBoostMain.class));
            finish();
            return;
        }
        setContentView(getResources().getIdentifier("ghostboost_onboarding", "layout", getPackageName()));
        GhostBoostMain.animateWindow(this);
        applyWindowInsets();
        Button grant = (Button) findViewById(getResources().getIdentifier("btn_grant_all", "id", getPackageName()));
        grant.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestPermissions(ALL_PERMISSIONS, 1);
            }
        });
    }


    private void applyWindowInsets() {
        try {
            View title = findViewById(getResources().getIdentifier("tv_title", "id", getPackageName()));
            final View root = (View) title.getParent();
            final int baseLeft = root.getPaddingLeft();
            final int baseTop = root.getPaddingTop();
            final int baseRight = root.getPaddingRight();
            final int baseBottom = root.getPaddingBottom();
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars()
                                    | WindowInsets.Type.displayCutout());
                    v.setPadding(baseLeft + bars.left, baseTop + bars.top,
                            baseRight + bars.right, baseBottom + bars.bottom);
                    return insets;
                }
            });
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == 1) {
            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            sp.edit().putBoolean(KEY_DONE, true).apply();
            startActivity(new Intent(this, GhostBoostMain.class));
            finish();
        }
    }
}
