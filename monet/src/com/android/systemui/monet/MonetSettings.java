/*
 * Copyright (C) 2024-2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.monet;

import android.content.theming.ThemeStyle;
import android.graphics.Color;

import org.json.JSONException;
import org.json.JSONObject;

public final class MonetSettings {
    public static final String SOURCE = "android.theme.customization.color_source";
    public static final String STYLE = "android.theme.customization.theme_style";
    public static final String SYSTEM_PALETTE = "android.theme.customization.system_palette";
    public static final String ACCENT_COLOR = "android.theme.customization.accent_color";
    public static final String COLOR_INDEX = "android.theme.customization.color_index";
    public static final String COLOR_BOTH = "android.theme.customization.color_both";
    public static final String HOME = "home_wallpaper";
    public static final String LOCK = "lock_wallpaper";
    public static final String PRESET = "preset";
    public static final String VERSION = "_monet_version";
    public static final String PALETTE_INDEX = "_monet_palette_index";
    public static final String SEED_INDEX = "_monet_seed_index";
    public static final String BASE_SEED = "_base_seed_color";
    public static final String SECONDARY_SEED = "_secondary_seed_color";
    public static final String TERTIARY_SEED = "_tertiary_seed_color";
    public static final String NEUTRAL_TEXT = "_monet_neutral_text";
    public static final String MODE_SATURATION = "_monet_mode_saturation";
    public static final String ACCENT_SATURATION = "_monet_accent_saturation";
    public static final String BACKGROUND_SATURATION = "_monet_background_saturation";
    public static final String[] LIGHT_SATURATION = {
            "_monet_accent_saturation_light", "_monet_background_saturation_light"
    };
    public static final String[] DARK_SATURATION = {
            "_monet_accent_saturation_dark", "_monet_background_saturation_dark"
    };
    public static final String FIDELITY = "_fidelity_enabled";
    public static final String CONTRAST = "_contrast_level";
    public static final String CHROMA = "_chroma_boost";
    public static final String HUE = "_hue_shift";
    public static final String TONE_LIGHT = "_tone_shift_light";
    public static final String TONE_DARK = "_tone_shift_dark";
    public static final String[] PALETTE_CHROMA = {
            "_chroma_accent1", "_chroma_accent2", "_chroma_accent3",
            "_chroma_neutral1", "_chroma_neutral2"
    };
    public static final String[] CUSTOM_KEYS = {
            VERSION, PALETTE_INDEX, SEED_INDEX, BASE_SEED, SECONDARY_SEED, FIDELITY,
            CONTRAST, CHROMA, HUE, TONE_LIGHT, TONE_DARK,
            "_chroma_accent1", "_chroma_accent2", "_chroma_accent3",
            "_chroma_neutral1", "_chroma_neutral2", TERTIARY_SEED, NEUTRAL_TEXT,
            MODE_SATURATION, ACCENT_SATURATION, BACKGROUND_SATURATION,
            "_monet_accent_saturation_light", "_monet_background_saturation_light",
            "_monet_accent_saturation_dark", "_monet_background_saturation_dark"
    };

    public final String source;
    public final int style;
    public final Integer seedColor;
    public final Integer secondarySeed;
    public final Integer tertiarySeed;
    public final boolean neutralText;
    public final boolean modeSaturation;
    public final double accentSaturation;
    public final double backgroundSaturation;
    public final boolean fidelity;
    public final Double contrast;
    public final double chroma;
    public final double hue;
    public final double toneLight;
    public final double toneDark;
    public final int seedIndex;
    public final int paletteIndex;
    private final Double[] mPaletteChroma = new Double[5];
    private final double[] mLightSaturation = new double[2];
    private final double[] mDarkSaturation = new double[2];

    private MonetSettings(JSONObject json) {
        source = normalizeSource(json.optString(SOURCE, HOME));
        style = parseStyle(json.optString(STYLE, "TONAL_SPOT"));
        seedColor = parseColor(json.optString(SYSTEM_PALETTE, ""));
        secondarySeed = parseColor(json.optString(SECONDARY_SEED, ""));
        tertiarySeed = parseColor(json.optString(TERTIARY_SEED, ""));
        neutralText = json.optBoolean(NEUTRAL_TEXT, false);
        modeSaturation = json.optBoolean(MODE_SATURATION, false);
        accentSaturation = saturationNumber(json, ACCENT_SATURATION, 100);
        backgroundSaturation = saturationNumber(json, BACKGROUND_SATURATION, 100);
        for (int i = 0; i < 2; i++) {
            double fallback = i == 0 ? accentSaturation : backgroundSaturation;
            mLightSaturation[i] = saturationNumber(json, LIGHT_SATURATION[i], fallback);
            mDarkSaturation[i] = saturationNumber(json, DARK_SATURATION[i], fallback);
        }
        fidelity = json.optBoolean(FIDELITY, false);
        contrast = optionalNumber(json, CONTRAST, -1, 1);
        chroma = number(json, CHROMA, 0, 100);
        hue = number(json, HUE, -180, 180);
        toneLight = number(json, TONE_LIGHT, -50, 50);
        toneDark = number(json, TONE_DARK, -50, 50);
        seedIndex = Math.max(-1, Math.min(5, json.optInt(SEED_INDEX, -1)));
        paletteIndex = Math.max(-1, Math.min(5, json.optInt(PALETTE_INDEX, -1)));
        for (int i = 0; i < mPaletteChroma.length; i++) {
            Double value = optionalNumber(json, PALETTE_CHROMA[i], 0, 100);
            mPaletteChroma[i] = json.optInt(VERSION, 1) < 2 && value != null && value == 0
                    ? null : value;
        }
    }

    public static MonetSettings fromJson(String value) {
        try {
            return fromJson(new JSONObject(value == null || value.isEmpty() ? "{}" : value));
        } catch (JSONException e) {
            return fromJson(new JSONObject());
        }
    }

    public static MonetSettings fromJson(JSONObject json) {
        return new MonetSettings(json);
    }

    public double resolveContrast(double systemContrast) {
        return contrast != null ? contrast : clamp(systemContrast, -1, 1);
    }

    public Double paletteChromaOverride(int index) {
        return mPaletteChroma[index];
    }

    public double paletteChroma(int index) {
        return mPaletteChroma[index] == null ? chroma : mPaletteChroma[index];
    }

    public double saturation(boolean background, boolean dark) {
        if (!modeSaturation) return background ? backgroundSaturation : accentSaturation;
        return (dark ? mDarkSaturation : mLightSaturation)[background ? 1 : 0];
    }

    private static double saturationNumber(JSONObject json, String key, double fallback) {
        Double value = optionalNumber(json, key, 0, 200);
        return value == null ? fallback : value;
    }

    public static String normalizeSource(String source) {
        return switch (source) {
            case "lock", LOCK -> LOCK;
            case PRESET -> PRESET;
            default -> HOME;
        };
    }

    public static Integer parseColor(String value) {
        if (value == null || !value.matches("#?[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
            return null;
        }
        try {
            return Color.parseColor(value.startsWith("#") ? value : "#" + value) | 0xff000000;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static int parseStyle(String value) {
        try {
            int style = ThemeStyle.valueOf(value);
            return switch (style) {
                case ThemeStyle.TONAL_SPOT, ThemeStyle.VIBRANT, ThemeStyle.EXPRESSIVE,
                        ThemeStyle.SPRITZ, ThemeStyle.RAINBOW, ThemeStyle.FRUIT_SALAD,
                        ThemeStyle.MONOCHROMATIC -> style;
                default -> ThemeStyle.TONAL_SPOT;
            };
        } catch (IllegalArgumentException e) {
            return ThemeStyle.TONAL_SPOT;
        }
    }

    public static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : 0;
    }

    private static Double optionalNumber(JSONObject json, String key, double min, double max) {
        double value = json.optDouble(key, Double.NaN);
        return Double.isFinite(value) ? clamp(value, min, max) : null;
    }

    private static double number(JSONObject json, String key, double min, double max) {
        Double value = optionalNumber(json, key, min, max);
        return value == null ? 0 : value;
    }
}
