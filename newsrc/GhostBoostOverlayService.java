package com.ghostboost.ui;

import android.app.Service;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

public class GhostBoostOverlayService extends Service {

    private WindowManager windowManager;
    private TextView handleView;
    private WindowManager.LayoutParams handleParams;
    private boolean showing;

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
        handleParams = newLayoutParams();
        applyOrientationPosition(handleParams);
        handleView.setOnTouchListener(new View.OnTouchListener() {
            private float lastX;
            private float lastY;
            private int startX;
            private int startY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        lastX = event.getRawX();
                        lastY = event.getRawY();
                        startX = handleParams.x;
                        startY = handleParams.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        handleParams.x = startX + (int) (event.getRawX() - lastX);
                        handleParams.y = startY + (int) (event.getRawY() - lastY);
                        windowManager.updateViewLayout(handleView, handleParams);
                        return true;
                    default:
                        return false;
                }
            }
        });
        windowManager.addView(handleView, handleParams);
        showing = true;
    }

    private WindowManager.LayoutParams newLayoutParams() {
        int type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        return new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
    }

    private void applyOrientationPosition(WindowManager.LayoutParams params) {
        int orientation = getResources().getConfiguration().orientation;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            params.gravity = Gravity.TOP | Gravity.END;
            params.x = 16;
        } else {
            params.gravity = Gravity.TOP | Gravity.START;
            params.x = 16;
        }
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
        if (showing && handleView != null) {
            windowManager.removeView(handleView);
            showing = false;
        }
        super.onDestroy();
    }
}
