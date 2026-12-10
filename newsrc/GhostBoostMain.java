package com.ghostboost.ui;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public class GhostBoostMain extends Activity {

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
        final TextView[] tabs = new TextView[tabIds.length];
        for (int i = 0; i < tabIds.length; i++) {
            tabs[i] = (TextView) findViewById(tabIds[i]);
            tabs[i].setVisibility(View.GONE);
        }
        for (int i = 0; i < navIds.length; i++) {
            final int idx = i;
            Button b = (Button) findViewById(navIds[i]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (int j = 0; j < tabIds.length; j++) {
                        tabs[j].setVisibility(j == idx ? View.VISIBLE : View.GONE);
                    }
                }
            });
        }
        tabs[0].setVisibility(View.VISIBLE);
    }

    private int id(String name) {
        return getResources().getIdentifier(name, "id", getPackageName());
    }
}
