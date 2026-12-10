package com.karam.tv;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

/** Fonds de tuiles façon Apple TV : verre clair pour les logos, dégradé vif sinon. */
final class Bubbles {

    private static final int[][] PALETTE = {
            {0xFFFF375F, 0xFFFF9F0A},
            {0xFF0A84FF, 0xFF5E5CE6},
            {0xFF30D158, 0xFF0A84FF},
            {0xFFBF5AF2, 0xFFFF375F},
            {0xFFFFB340, 0xFFFF6B22},
            {0xFF64D2FF, 0xFF0A84FF},
            {0xFF5E5CE6, 0xFFBF5AF2},
            {0xFFFF9F0A, 0xFFFF375F},
    };

    private Bubbles() {}

    private static int[] pick(String seed) {
        return PALETTE[(seed.hashCode() & 0x7fffffff) % PALETTE.length];
    }

    static GradientDrawable colorful(String seed, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, pick(seed));
        d.setCornerRadius(radius);
        return d;
    }

    static GradientDrawable light(float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFBFCFE, 0xFFE3E7EF});
        d.setCornerRadius(radius);
        return d;
    }

    /** Couleur sombre et saturée, utilisée pour teinter le fond d'écran. */
    static int backdrop(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color | 0xFF000000, hsv);
        hsv[1] = Math.min(1f, Math.max(0.45f, hsv[1]));
        hsv[2] = 0.42f;
        return Color.HSVToColor(hsv);
    }

    static int accent(String seed) {
        return pick(seed)[0];
    }

    static String initials(String name) {
        String clean = name.replaceAll("\\(.*?\\)|\\[.*?\\]", "").trim();
        if (clean.isEmpty()) clean = name;
        String[] parts = clean.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            sb.appendCodePoint(p.codePointAt(0));
            if (sb.length() >= 2) break;
        }
        return sb.toString().toUpperCase();
    }
}
