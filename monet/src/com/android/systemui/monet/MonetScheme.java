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
    private final boolean mNeutralText;
    private final TonalPalette mTextPalette = TonalPalette.fromHueAndChroma(0, 0);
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
        TonalPalette tertiary = settings.tertiarySeed == null ? secondary.tertiaryPalette
                : new ColorScheme(rotateHue(settings.tertiarySeed, settings.hue), dark,
                        effectiveStyle, contrast).getMaterialScheme().primaryPalette;
        double accentSaturation = settings.saturation(false, dark);
        double backgroundSaturation = settings.saturation(true, dark);
        mScheme = new DynamicScheme(primary.sourceColorHct, primary.variant, dark, contrast,
                primary.platform, primary.specVersion,
                tune(primary.primaryPalette, settings.paletteChroma(0), accentSaturation),
                tune(secondary.secondaryPalette, settings.paletteChroma(1), accentSaturation),
                tune(tertiary, settings.paletteChroma(2), accentSaturation),
                tune(primary.neutralPalette, settings.paletteChroma(3), backgroundSaturation),
                tune(primary.neutralVariantPalette, settings.paletteChroma(4), backgroundSaturation),
                Optional.of(primary.errorPalette));
        mToneShift = dark ? settings.toneDark : settings.toneLight;
        mNeutralText = settings.neutralText;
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

    private static TonalPalette tune(TonalPalette palette, double amount, double saturation) {
        return amount == 0 && saturation == 100 ? palette
                : TonalPalette.fromHueAndChroma(palette.getHue(),
                        Math.min(150, palette.getChroma() * (1 + amount / 100) * saturation / 100));
    }

    private DynamicColor adjusted(DynamicColor original) {
        if (original == null || (mToneShift == 0 && !mNeutralText)) return original;
        DynamicColor cached = mColors.get(original.name);
        if (cached != null) return cached;
        DynamicColor background = original.background == null
                ? null : original.background.apply(mScheme);
        DynamicColor secondBackground = original.secondBackground == null
                ? null : original.secondBackground.apply(mScheme);
        boolean hasContrast = background != null && original.contrastCurve != null
                && original.contrastCurve.apply(mScheme) != null;
        DynamicColor.Builder builder = original.toBuilder()
                .setTone(s -> MonetSettings.clamp(original.tone.apply(s) + mToneShift, 0, 100))
                .setBackground(hasContrast ? s -> adjusted(background) : null)
                .setSecondBackground(hasContrast && secondBackground != null
                        ? s -> adjusted(secondBackground) : null)
                .setContrastCurve(hasContrast ? original.contrastCurve : null);
        if (mNeutralText && (original.name.startsWith("on_")
                || original.name.startsWith("text_")
                || original.name.equals("inverse_on_surface")
                || original.name.equals("control_normal"))) {
            builder.setPalette(s -> mTextPalette);
        }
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
