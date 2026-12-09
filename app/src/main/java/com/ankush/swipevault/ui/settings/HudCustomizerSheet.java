package com.ankush.swipevault.ui.settings;

import android.content.Context;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ankush.swipevault.theme.AppConfig;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

public class HudCustomizerSheet {

    public interface SettingsChangedCallback {
        void onHudToggled();
        void onSortChanged();
    }

    public static void show(Context context, AppConfig config, SettingsChangedCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 36, 44, 48);
        root.setBackgroundColor(config.resolveCardColor());

        int txtColor = config.resolveTextColor();
        TextView sortTitle = new TextView(context);
        sortTitle.setText("Sort Videos Order");
        sortTitle.setTextSize(16f);
        sortTitle.setTextColor(txtColor);
        sortTitle.getPaint().setFakeBoldText(true);
        root.addView(sortTitle);

        String[] sortLabels = {"Newest First", "Oldest First", "Largest Size First", "Longest Duration", "Shuffle Random"};
        for (int i = 0; i < sortLabels.length; i++) {
            final int sMode = i;
            MaterialButton b = new MaterialButton(context);
            b.setText(sortLabels[i] + (config.getSortMode() == sMode ? "  ✓" : ""));
            b.setOnClickListener(v -> {
                config.setSortMode(sMode);
                dialog.dismiss();
                callback.onSortChanged();
            });
            root.addView(b);
        }

        TextView hudTitle = new TextView(context);
        hudTitle.setText("Customize On-Screen Controls & Eco Mode");
        hudTitle.setTextSize(16f);
        hudTitle.setTextColor(txtColor);
        hudTitle.setPadding(0, 24, 0, 8);
        hudTitle.getPaint().setFakeBoldText(true);
        root.addView(hudTitle);

        CheckBox cbEcoDim = new CheckBox(context);
        cbEcoDim.setText("Eco Auto-Dim HUD Icons After 3.5s");
        cbEcoDim.setTextColor(txtColor);
        cbEcoDim.setChecked(config.isAutoDimHud());
        cbEcoDim.setOnCheckedChangeListener((btn, checked) -> {
            config.setAutoDimHud(checked);
            callback.onHudToggled();
        });
        root.addView(cbEcoDim);

        String[][] toggles = {
                {"move", "1-Click Move Button", "true"},
                {"delete", "1-Click Delete Button", "true"},
                {"quick_pins", "1-Tap Quick-Move Pinned Folders Bar", "true"},
                {"favorite", "Favorite Star Button", "true"},
                {"loop", "Loop / Auto-Next Toggle", "true"},
                {"speed", "Playback Speed Button", "true"},
                {"decoder", "Eco Decoder Badge (HW / HW+ / SW)", "true"},
                {"aspect", "Fit / Fill / Stretch Button", "true"},
                {"more", "More Pro Tools Menu", "true"},
                {"info_overlay", "Bottom File Name & Size Badge", "true"},
                {"seekbar", "Bottom Progress Seekbar", "true"},
                {"top_folder", "Top Folder Filter Pill", "true"},
                {"top_counter", "Top Position Counter", "true"}
        };

        for (String[] item : toggles) {
            final String key = item[0];
            final String label = item[1];
            final boolean def = Boolean.parseBoolean(item[2]);

            CheckBox cb = new CheckBox(context);
            cb.setText(label);
            cb.setTextColor(txtColor);
            cb.setChecked(config.isFeatureEnabled(key, def));
            cb.setOnCheckedChangeListener((btn, checked) -> {
                config.setFeatureEnabled(key, checked);
                callback.onHudToggled();
            });
            root.addView(cb);
        }

        scroll.addView(root);
        dialog.setContentView(scroll);
        dialog.show();
    }
}
