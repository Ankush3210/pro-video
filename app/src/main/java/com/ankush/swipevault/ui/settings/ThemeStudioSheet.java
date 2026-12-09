package com.ankush.swipevault.ui.settings;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.ankush.swipevault.theme.AppConfig;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

public class ThemeStudioSheet {

    public interface ThemeChangedCallback {
        void onThemeUpdated();
        void onRequestWallpaperPick();
    }

    public static void show(Context context, AppConfig config, ThemeChangedCallback callback) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(44, 38, 44, 48);
        root.setBackgroundColor(config.resolveCardColor());

        int txtColor = config.resolveTextColor();
        TextView title = new TextView(context);
        title.setText("Eco AMOLED Themes & Wallpaper");
        title.setTextSize(18f);
        title.setTextColor(txtColor);
        title.getPaint().setFakeBoldText(true);
        root.addView(title);

        String[] names = {
                "1. Pure AMOLED Black (Max Battery Save)",
                "2. Midnight Obsidian",
                "3. Emerald Eco",
                "4. Crimson Cinema",
                "5. Daylight Crisp (Light)",
                "6. Custom RGB Color Theme"
        };

        for (int i = 0; i < names.length; i++) {
            final int id = i;
            MaterialButton btn = new MaterialButton(context);
            btn.setText(names[i] + (config.getThemeId() == id ? "  ✓" : ""));
            btn.setOnClickListener(v -> {
                if (id == AppConfig.THEME_CUSTOM) {
                    dialog.dismiss();
                    showRgbPicker(context, config, callback);
                } else {
                    config.setThemeId(id);
                    callback.onThemeUpdated();
                    dialog.dismiss();
                }
            });
            root.addView(btn);
        }

        MaterialButton btnWp = new MaterialButton(context);
        btnWp.setText("Select Custom Background Wallpaper");
        btnWp.setOnClickListener(v -> {
            dialog.dismiss();
            callback.onRequestWallpaperPick();
        });
        root.addView(btnWp);

        if (!config.getWallpaperUri().isEmpty()) {
            TextView tvDim = new TextView(context);
            tvDim.setText("Wallpaper Dimming: " + config.getWallpaperDim() + "%");
            tvDim.setTextColor(txtColor);
            root.addView(tvDim);

            SeekBar sb = new SeekBar(context);
            sb.setMax(95);
            sb.setProgress(config.getWallpaperDim());
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    config.setWallpaperDim(progress);
                    tvDim.setText("Wallpaper Dimming: " + progress + "%");
                    callback.onThemeUpdated();
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            root.addView(sb);

            MaterialButton btnClear = new MaterialButton(context);
            btnClear.setText("Remove Wallpaper");
            btnClear.setOnClickListener(v -> {
                config.setWallpaperUri("");
                callback.onThemeUpdated();
                dialog.dismiss();
            });
            root.addView(btnClear);
        }

        scroll.addView(root);
        dialog.setContentView(scroll);
        dialog.show();
    }

    private static void showRgbPicker(Context context, AppConfig config, ThemeChangedCallback callback) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 32, 48, 24);

        View preview = new View(context);
        preview.setMinimumHeight(80);
        int init = config.getCustomBgColor();
        preview.setBackgroundColor(init);
        box.addView(preview);

        SeekBar r = new SeekBar(context); r.setMax(255); r.setProgress(Color.red(init));
        SeekBar g = new SeekBar(context); g.setMax(255); g.setProgress(Color.green(init));
        SeekBar b = new SeekBar(context); b.setMax(255); b.setProgress(Color.blue(init));

        SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                preview.setBackgroundColor(Color.rgb(r.getProgress(), g.getProgress(), b.getProgress()));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        r.setOnSeekBarChangeListener(l);
        g.setOnSeekBarChangeListener(l);
        b.setOnSeekBarChangeListener(l);

        TextView tr = new TextView(context); tr.setText("Red"); box.addView(tr); box.addView(r);
        TextView tg = new TextView(context); tg.setText("Green"); box.addView(tg); box.addView(g);
        TextView tb = new TextView(context); tb.setText("Blue"); box.addView(tb); box.addView(b);

        new AlertDialog.Builder(context)
                .setTitle("Custom RGB Background")
                .setView(box)
                .setPositiveButton("Apply", (d, w) -> {
                    config.setCustomBgColor(Color.rgb(r.getProgress(), g.getProgress(), b.getProgress()));
                    config.setThemeId(AppConfig.THEME_CUSTOM);
                    callback.onThemeUpdated();
                    Toast.makeText(context, "Custom theme applied", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
