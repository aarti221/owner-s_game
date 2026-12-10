package com.ghostboost.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Random;
import java.util.List;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GhostBoostMain extends Activity {

    private static final String PREFS = "ghostboost_prefs";
    private static final String KEY_LAST_LABEL = "last_game_label";
    private static final String KEY_LAST_PKG = "last_game_pkg";
    private static final String KEY_CHANNEL = "update_channel";

    private List<String> gamePkgs;
    private List<String> gameLabels;
    private TextView lastGameView;
    private TextView updateStatusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(getResources().getIdentifier("ghostboost_main", "layout", getPackageName()));
        animateWindow(this);
        int[] navIds = {
            id("nav_space"), id("nav_games"), id("nav_tune"),
            id("nav_you"), id("nav_settings")
        };
        int[] tabIds = {
            id("tab_space"), id("tab_games"), id("tab_tune"),
            id("tab_you"), id("tab_settings")
        };
        final View[] tabs = new View[tabIds.length];
        for (int i = 0; i < tabIds.length; i++) {
            tabs[i] = findViewById(tabIds[i]);
            tabs[i].setVisibility(View.GONE);
        }
        lastGameView = (TextView) findViewById(id("tv_last_game"));
        updateLastGameLabel();
        setupSettings();

        for (int i = 0; i < navIds.length; i++) {
            final int idx = i;
            Button b = (Button) findViewById(navIds[i]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (int j = 0; j < tabs.length; j++) {
                        tabs[j].setVisibility(j == idx ? View.VISIBLE : View.GONE);
                    }
                    if (idx == 1) {
                        loadGames();
                    }
                }
            });
        }
        tabs[0].setVisibility(View.VISIBLE);
        loadGames();
    }


    private void setupSettings() {
        updateStatusView = (TextView) findViewById(id("tv_update_status"));
        TextView ver = (TextView) findViewById(id("tv_app_version"));
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            ver.setText("Version " + pi.versionName + " (" + pi.versionCode + ") - App update channel");
        } catch (Exception ignored) {
        }
        final RadioGroup rg = (RadioGroup) findViewById(id("rg_channel"));
        String channel = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_CHANNEL, "release");
        if ("beta".equals(channel)) {
            rg.check(id("rb_beta"));
        } else if ("debug".equals(channel)) {
            rg.check(id("rb_debug"));
        } else {
            rg.check(id("rb_release"));
        }
        rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                String c = "release";
                if (checkedId == id("rb_beta")) {
                    c = "beta";
                } else if (checkedId == id("rb_debug")) {
                    c = "debug";
                }
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_CHANNEL, c).apply();
            }
        });
        Button check = (Button) findViewById(id("btn_check_update"));
        check.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForUpdates(true);
            }
        });
        final TextView shizukuStatus = (TextView) findViewById(id("tv_shizuku_status"));
        final Button keymapperBtn = (Button) findViewById(id("btn_keymapper_toggle"));
        keymapperBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GhostBoostShizuku.toggle(GhostBoostMain.this, shizukuStatus, keymapperBtn);
            }
        });
        // Auto-reactivate attempt: if previously activated, refresh re-checks Shizuku.
        GhostBoostShizuku.refresh(this, shizukuStatus, keymapperBtn);
        // Ghost-style update popup on app open when an update is available.
        checkForUpdates(false);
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
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                        }
                    }
                })
                .setNegativeButton("Later", null)
                .show();
    }

    private void updateLastGameLabel() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        String label = sp.getString(KEY_LAST_LABEL, "");
        if (label != null && label.length() > 0) {
            lastGameView.setText("Last launched: " + label);
        }
    }

    private void loadGames() {
        PackageManager pm = getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(intent, 0);
        Set<String> seen = new HashSet<String>();
        gamePkgs = new ArrayList<String>();
        gameLabels = new ArrayList<String>();
        for (ResolveInfo info : infos) {
            String pkg = info.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || seen.contains(pkg)) {
                continue;
            }
            seen.add(pkg);
            gamePkgs.add(pkg);
            gameLabels.add(String.valueOf(info.loadLabel(pm)));
        }
        List<Integer> order = new ArrayList<Integer>();
        for (int i = 0; i < gameLabels.size(); i++) {
            order.add(i);
        }
        final List<String> labelsCopy = gameLabels;
        Collections.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return labelsCopy.get(a.intValue()).compareToIgnoreCase(labelsCopy.get(b.intValue()));
            }
        });
        List<String> sortedPkgs = new ArrayList<String>();
        List<String> sortedLabels = new ArrayList<String>();
        for (int i = 0; i < order.size(); i++) {
            sortedPkgs.add(gamePkgs.get(order.get(i).intValue()));
            sortedLabels.add(gameLabels.get(order.get(i).intValue()));
        }
        gamePkgs = sortedPkgs;
        gameLabels = sortedLabels;

        ListView list = (ListView) findViewById(id("tab_games"));
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_1, gameLabels);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long itemId) {
                launchGame(position);
            }
        });
    }

    private void launchGame(int position) {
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
        playLaunchWoosh();
        startActivity(launch);
        // Phase 8: overlay auto-attaches on game launch (no overlay toggle).
        startService(new Intent(this, GhostBoostOverlayService.class));
    }


    // Phase 13: app-open animation, adaptive to orientation.
    public static void animateWindow(android.app.Activity activity) {
        View decor = activity.getWindow().getDecorView();
        boolean landscape = activity.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        decor.setAlpha(0f);
        if (landscape) {
            decor.setTranslationX(decor.getWidth() > 0 ? 60f : 60f);
        } else {
            decor.setTranslationY(80f);
        }
        decor.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(350).start();
    }

    // Phase 13: synthesized woosh (no audio asset needed).
    // Portrait: centered sweep. Landscape: pans left -> right.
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

    private int id(String name) {
        return getResources().getIdentifier(name, "id", getPackageName());
    }
}
