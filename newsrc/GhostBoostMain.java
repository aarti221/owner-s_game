package com.ghostboost.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class GhostBoostMain extends Activity {

    private static final String PREFS = "ghostboost_prefs";
    private static final String KEY_LAST_LABEL = "last_game_label";
    private static final String KEY_LAST_PKG = "last_game_pkg";

    private List<String> gamePkgs;
    private List<String> gameLabels;
    private TextView lastGameView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(getResources().getIdentifier("ghostboost_main", "layout", getPackageName()));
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
        startActivity(launch);
        // Phase 8: overlay auto-attaches on game launch (no overlay toggle).
        startService(new Intent(this, GhostBoostOverlayService.class));
    }

    private int id(String name) {
        return getResources().getIdentifier(name, "id", getPackageName());
    }
}
