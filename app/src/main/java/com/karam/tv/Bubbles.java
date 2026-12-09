package com.karam.tv;

import android.graphics.drawable.GradientDrawable;

/** Fonds de bulles façon Apple Watch : dégradés vifs pour les chaînes sans logo. */
final class Bubbles {

    private static final int[][] PALETTE = {
            {0xFFFF375F, 0xFFFF9F0A},
            {0xFF0A84FF, 0xFF5E5CE6},
            {0xFF30D158, 0xFF0A84FF},
            {0xFFBF5AF2, 0xFFFF375F},
            {0xFFFFD60A, 0xFFFF9F0A},
            {0xFF64D2FF, 0xFF30D158},
            {0xFF5E5CE6, 0xFFBF5AF2},
            {0xFFFF9F0A, 0xFFFF375F},
    };

    private Bubbles() {}

    static GradientDrawable colorful(String seed) {
        int[] c = PALETTE[(seed.hashCode() & 0x7fffffff) % PALETTE.length];
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, c);
        d.setShape(GradientDrawable.OVAL);
        return d;
    }

    static GradientDrawable light() {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFFFFFF, 0xFFDCE2EC});
        d.setShape(GradientDrawable.OVAL);
        return d;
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
