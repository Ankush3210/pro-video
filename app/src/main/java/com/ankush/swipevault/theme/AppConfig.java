package com.ankush.swipevault.theme;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

public class AppConfig {

    public static final int THEME_AMOLED = 0;
    public static final int THEME_MIDNIGHT = 1;
    public static final int THEME_EMERALD = 2;
    public static final int THEME_CRIMSON = 3;
    public static final int THEME_LIGHT = 4;
    public static final int THEME_CUSTOM = 5;

    public static final int DECODER_HW = 0;
    public static final int DECODER_HW_PLUS = 1;
    public static final int DECODER_SW = 2;

    public static final int SORT_NEWEST = 0;
    public static final int SORT_OLDEST = 1;
    public static final int SORT_LARGEST = 2;
    public static final int SORT_LONGEST = 3;
    public static final int SORT_SHUFFLE = 4;

    private final SharedPreferences prefs;

    public AppConfig(Context context) {
        prefs = context.getSharedPreferences("swipevault_prefs", Context.MODE_PRIVATE);
    }

    public int getThemeId() {
        return prefs.getInt("theme_id", THEME_AMOLED);
    }

    public void setThemeId(int id) {
        prefs.edit().putInt("theme_id", id).apply();
    }

    public int getCustomBgColor() {
        return prefs.getInt("custom_bg", Color.BLACK);
    }

    public void setCustomBgColor(int color) {
        prefs.edit().putInt("custom_bg", color).apply();
    }

    public String getWallpaperUri() {
        return prefs.getString("wallpaper_uri", "");
    }

    public void setWallpaperUri(String uri) {
        prefs.edit().putString("wallpaper_uri", uri).apply();
    }

    public int getWallpaperDim() {
        return prefs.getInt("wallpaper_dim", 65);
    }

    public void setWallpaperDim(int dim) {
        prefs.edit().putInt("wallpaper_dim", dim).apply();
    }

    public int getDecoderMode() {
        return prefs.getInt("decoder_mode", DECODER_HW);
    }

    public void setDecoderMode(int mode) {
        prefs.edit().putInt("decoder_mode", mode).apply();
    }

    public int getSortMode() {
        return prefs.getInt("sort_mode", SORT_NEWEST);
    }

    public void setSortMode(int mode) {
        prefs.edit().putInt("sort_mode", mode).apply();
    }

    public boolean isLoopSingle() {
        return prefs.getBoolean("loop_single", true);
    }

    public void setLoopSingle(boolean loop) {
        prefs.edit().putBoolean("loop_single", loop).apply();
    }

    public boolean isAutoDimHud() {
        return prefs.getBoolean("auto_dim_hud", true);
    }

    public void setAutoDimHud(boolean dim) {
        prefs.edit().putBoolean("auto_dim_hud", dim).apply();
    }

    public boolean isFeatureEnabled(String key, boolean defVal) {
        return prefs.getBoolean("hud_" + key, defVal);
    }

    public void setFeatureEnabled(String key, boolean enabled) {
        prefs.edit().putBoolean("hud_" + key, enabled).apply();
    }

    public int resolveBgColor() {
        switch (getThemeId()) {
            case THEME_MIDNIGHT: return Color.parseColor("#090C10");
            case THEME_EMERALD: return Color.parseColor("#06120E");
            case THEME_CRIMSON: return Color.parseColor("#12070A");
            case THEME_LIGHT: return Color.parseColor("#F8FAFC");
            case THEME_CUSTOM: return getCustomBgColor();
            case THEME_AMOLED:
            default: return Color.BLACK;
        }
    }

    public int resolveCardColor() {
        switch (getThemeId()) {
            case THEME_MIDNIGHT: return Color.parseColor("#131720");
            case THEME_EMERALD: return Color.parseColor("#0D211A");
            case THEME_CRIMSON: return Color.parseColor("#210D13");
            case THEME_LIGHT: return Color.WHITE;
            case THEME_CUSTOM: return getCustomBgColor();
            case THEME_AMOLED:
            default: return Color.parseColor("#0B0D12");
        }
    }

    public int resolveTextColor() {
        return getThemeId() == THEME_LIGHT ? Color.parseColor("#0F172A") : Color.WHITE;
    }

    public int resolveMutedTextColor() {
        return getThemeId() == THEME_LIGHT ? Color.parseColor("#475569") : Color.parseColor("#94A3B8");
    }
}
