/*
 * Copyright (C) 2024-2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.monet;

import android.app.WallpaperColors;
import android.content.theming.ThemeStyle;

import java.util.ArrayList;
import java.util.List;

public final class WallpaperPalette {
    private static final int[] STYLES = {ThemeStyle.TONAL_SPOT, ThemeStyle.MONOCHROMATIC,
            ThemeStyle.VIBRANT, ThemeStyle.EXPRESSIVE, ThemeStyle.RAINBOW, ThemeStyle.FRUIT_SALAD};

    public final int index;
    public final int seedIndex;
    public final int seed;
    public final int style;

    private WallpaperPalette(int index, int seedIndex, int seed, int style) {
        this.index = index;
        this.seedIndex = seedIndex;
        this.seed = seed;
        this.style = style;
    }

    public static List<WallpaperPalette> fromWallpaper(WallpaperColors colors) {
        if (colors == null) return List.of();
        List<Integer> seeds = ColorScheme.getSeedColors(colors, false);
        List<WallpaperPalette> palettes = new ArrayList<>(6);
        for (int i = 0; i < 6; i++) {
            int seedIndex = (i / 2) % Math.min(3, seeds.size());
            palettes.add(new WallpaperPalette(i, seedIndex, seeds.get(seedIndex), STYLES[i]));
        }
        return palettes;
    }

    public static int seedFromWallpaper(WallpaperColors colors, int index) {
        if (colors == null) return ColorScheme.GOOGLE_BLUE;
        List<Integer> seeds = ColorScheme.getSeedColors(colors, false);
        return seeds.get(Math.max(0, Math.min(index, seeds.size() - 1)));
    }

    public static int seedFromWallpaper(WallpaperColors colors, MonetSettings settings) {
        if (colors == null) return ColorScheme.GOOGLE_BLUE;
        int preset = settings.paletteIndex;
        if (preset >= 0 && preset < STYLES.length && STYLES[preset] == settings.style
                && !settings.fidelity) {
            List<Integer> seeds = ColorScheme.getSeedColors(colors, false);
            return seeds.get((preset / 2) % Math.min(3, seeds.size()));
        }
        return settings.seedIndex < 0 ? ColorScheme.getSeedColor(colors)
                : seedFromWallpaper(colors, settings.seedIndex);
    }
}
