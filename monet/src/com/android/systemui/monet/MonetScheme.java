/*
 * Copyright (C) 2024-2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.monet;

import android.content.theming.ThemeStyle;

import com.google.ux.material.libmonet.dynamiccolor.DynamicColor;
import com.google.ux.material.libmonet.dynamiccolor.DynamicScheme;
import com.google.ux.material.libmonet.dynamiccolor.ToneDeltaPair;
import com.google.ux.material.libmonet.hct.Hct;
import com.google.ux.material.libmonet.palettes.TonalPalette;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class MonetScheme {
    private final DynamicScheme mScheme;
    private final double mToneShift;
    private final Map<String, DynamicColor> mColors = new HashMap<>();

    public MonetScheme(int seed, boolean dark, int style, double systemContrast,
            MonetSettings settings) {
        int effectiveStyle = settings.fidelity ? ThemeStyle.CONTENT : style;
        double contrast = settings.resolveContrast(systemContrast);
        DynamicScheme primary = new ColorScheme(rotateHue(seed, settings.hue), dark,
                effectiveStyle, contrast).getMaterialScheme();
        DynamicScheme secondary = settings.secondarySeed == null ? primary
                : new ColorScheme(rotateHue(settings.secondarySeed, settings.hue), dark,
                        effectiveStyle, contrast).getMaterialScheme();
        mScheme = new DynamicScheme(primary.sourceColorHct, primary.variant, dark, contrast,
                primary.platform, primary.specVersion,
                boost(primary.primaryPalette, settings.paletteChroma(0)),
                boost(secondary.secondaryPalette, settings.paletteChroma(1)),
                boost(secondary.tertiaryPalette, settings.paletteChroma(2)),
                boost(primary.neutralPalette, settings.paletteChroma(3)),
                boost(primary.neutralVariantPalette, settings.paletteChroma(4)),
                Optional.of(primary.errorPalette));
        mToneShift = dark ? settings.toneDark : settings.toneLight;
    }

    public DynamicScheme getMaterialScheme() {
        return mScheme;
    }

    public int getArgb(DynamicColor color) {
        return adjusted(color).getArgb(mScheme);
    }

    public static int rotateHue(int argb, double shift) {
        if (shift == 0) return argb;
        Hct hct = Hct.fromInt(argb);
        return Hct.from((hct.getHue() + shift + 360) % 360,
                hct.getChroma(), hct.getTone()).toInt();
    }

    private static TonalPalette boost(TonalPalette palette, double amount) {
        return amount == 0 ? palette : TonalPalette.fromHueAndChroma(palette.getHue(),
                Math.min(150, palette.getChroma() * (1 + amount / 100)));
    }

    private DynamicColor adjusted(DynamicColor original) {
        if (original == null || mToneShift == 0) return original;
        DynamicColor cached = mColors.get(original.name);
        if (cached != null) return cached;
        DynamicColor background = original.background == null
                ? null : original.background.apply(mScheme);
        DynamicColor secondBackground = original.secondBackground == null
                ? null : original.secondBackground.apply(mScheme);
        DynamicColor.Builder builder = original.toBuilder()
                .setTone(s -> MonetSettings.clamp(original.tone.apply(s) + mToneShift, 0, 100))
                .setBackground(background == null ? null : s -> adjusted(background))
                .setSecondBackground(secondBackground == null
                        ? null : s -> adjusted(secondBackground))
                .setContrastCurve(original.contrastCurve == null
                        || original.contrastCurve.apply(mScheme) == null
                        ? null : original.contrastCurve);
        if (original.toneDeltaPair != null) {
            builder.setToneDeltaPair(s -> {
                ToneDeltaPair pair = original.toneDeltaPair.apply(s);
                if (pair == null) return null;
                return pair.getConstraint() == ToneDeltaPair.DeltaConstraint.EXACT
                        ? new ToneDeltaPair(adjusted(pair.getRoleA()), adjusted(pair.getRoleB()),
                                pair.getDelta(), pair.getPolarity(), pair.getStayTogether())
                        : new ToneDeltaPair(adjusted(pair.getRoleA()), adjusted(pair.getRoleB()),
                                pair.getDelta(), pair.getPolarity(), pair.getConstraint());
            });
        }
        DynamicColor color = builder.build();
        mColors.put(original.name, color);
        return color;
    }
}
