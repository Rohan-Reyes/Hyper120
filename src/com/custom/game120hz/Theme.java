package com.custom.game120hz;

import android.content.Context;
import android.content.SharedPreferences;

/** Colour tokens: dark, light, and whatever palette this build's Plus supplies. */
final class Theme {
    private static final String PREFS = "hyper120_theme";
    private static final String K_LIGHT = "light";
    static final int SKY = 0xFF38BDF8, INDIGO = 0xFF818CF8;

    private Theme() {}

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Light theme is free for everyone. */
    static boolean light(Context c) { return sp(c).getBoolean(K_LIGHT, false); }
    static void setLight(Context c, boolean on) { sp(c).edit().putBoolean(K_LIGHT, on).apply(); }

    /** Writes the current palette into the UiHelper colour tokens. */
    static void apply(Context c) {
        int[] a = Plus.accent(c);   // {primary, second gradient stop}
        boolean light = light(c);
        UiHelper.LIGHT = light;
        if (light) {
            // Accents are tuned for dark backgrounds; darken them so text and icons keep contrast on white.
            UiHelper.COL_PRIMARY = mix(a[0], 0xFF000000, 0.44f);
            UiHelper.COL_ACCENT_2 = mix(a[1], 0xFF000000, 0.34f);
            UiHelper.COL_FILL = mix(a[0], 0xFF000000, 0.12f);
            UiHelper.COL_FILL_2 = mix(a[1], 0xFF000000, 0.08f);
            UiHelper.COL_FILL_TEAL = 0xFF0D9488;
            UiHelper.COL_BG = 0xFFF2F4F8;
            UiHelper.COL_SURFACE = 0xFFFFFFFF;
            UiHelper.COL_SURFACE_2 = 0xFFEEF1F6;
            UiHelper.COL_SURFACE_SEL = mix(0xFFFFFFFF, a[0], 0.12f);
            UiHelper.COL_OUTLINE = 0xFFDCE1EA;
            UiHelper.COL_DIVIDER = 0xFFE7EBF1;
            UiHelper.COL_TEXT = 0xFF0F172A;
            UiHelper.COL_MUTED = 0xFF526071;
            UiHelper.COL_DIM = 0xFF5C6370;
            UiHelper.COL_TEAL = 0xFF0A6F66;
            UiHelper.COL_WARN = 0xFF8C5602;
            UiHelper.COL_ERROR = 0xFFD32424;
            UiHelper.COL_HERO_A = mix(0xFFFFFFFF, a[0], 0.16f);
            UiHelper.COL_HERO_B = mix(0xFFFFFFFF, a[1], 0.14f);
            UiHelper.COL_LOG_BG = 0xFF101722;
            return;
        }
        UiHelper.COL_PRIMARY = a[0];
        UiHelper.COL_ACCENT_2 = a[1];
        UiHelper.COL_TEXT = 0xFFF1F5F9;
        UiHelper.COL_MUTED = 0xFF8B97AC;
        UiHelper.COL_FILL = a[0];
        UiHelper.COL_FILL_2 = a[1];
        UiHelper.COL_FILL_TEAL = 0xFF2DD4BF;
        UiHelper.COL_DIM = 0xFF7E8696;
        UiHelper.COL_TEAL = 0xFF2DD4BF;
        UiHelper.COL_WARN = 0xFFFBBF24;
        UiHelper.COL_ERROR = 0xFFF87171;
        if (Plus.amoled(c)) {
            UiHelper.COL_BG = 0xFF000000;
            UiHelper.COL_SURFACE = 0xFF0A0A0D;
            UiHelper.COL_SURFACE_2 = 0xFF121217;
            UiHelper.COL_SURFACE_SEL = mix(0xFF000000, a[0], 0.12f);
            UiHelper.COL_OUTLINE = 0xFF1C1C24;
            UiHelper.COL_DIVIDER = 0xFF141419;
            UiHelper.COL_HERO_A = mix(0xFF000000, a[0], 0.10f);
            UiHelper.COL_HERO_B = mix(0xFF000000, a[1], 0.08f);
            UiHelper.COL_LOG_BG = 0xFF000000;
        } else {
            UiHelper.COL_BG = 0xFF0A0D14;
            UiHelper.COL_SURFACE = 0xFF11161F;
            UiHelper.COL_SURFACE_2 = 0xFF181E2A;
            UiHelper.COL_SURFACE_SEL = mix(0xFF0A0D14, a[0], 0.10f);
            UiHelper.COL_OUTLINE = 0xFF222A3A;
            UiHelper.COL_DIVIDER = 0xFF1A202C;
            UiHelper.COL_HERO_A = mix(0xFF11161F, a[0], 0.14f);
            UiHelper.COL_HERO_B = mix(0xFF11161F, a[1], 0.12f);
            UiHelper.COL_LOG_BG = 0xFF070A10;
        }
    }

    /** Opaque blend of two colours (t = share of b). */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
