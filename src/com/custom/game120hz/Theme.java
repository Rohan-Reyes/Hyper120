package com.custom.game120hz;

import android.content.Context;
import android.content.SharedPreferences;

/** Colour tokens: dark, light, and whatever palette this build's Plus supplies. */
final class Theme {
    private static final String PREFS = "hyper120_theme";
    private static final String K_LIGHT = "light", K_MATERIAL = "material";
    static final int SKY = 0xFF38BDF8, INDIGO = 0xFF818CF8;

    private Theme() {}

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Light theme is free for everyone. */
    static boolean light(Context c) { return sp(c).getBoolean(K_LIGHT, false); }
    static void setLight(Context c, boolean on) { sp(c).edit().putBoolean(K_LIGHT, on).apply(); }

    /** Material design instead of liquid glass. Free for everyone, off until picked. */
    static boolean material(Context c) { return sp(c).getBoolean(K_MATERIAL, false); }
    static void setMaterial(Context c, boolean on) { sp(c).edit().putBoolean(K_MATERIAL, on).apply(); }

    /** Android 12 and newer make a palette from the wallpaper. */
    static boolean dynamicColors() { return android.os.Build.VERSION.SDK_INT >= 31; }

    // Material roles, in the order material() reads them. For phones without wallpaper colours.
    private static final int[] BLUE_DARK = {0xFF8ECFF2, 0xFF003547, 0xFF364954, 0xFFD1E5F3, 0xFFC8C2EA, 0xFF0F1417, 0xFF1B2023,
        0xFF262B2E, 0xFFDEE3E7, 0xFFC0C7CD, 0xFFA4ABB1, 0xFF40484D};
    private static final int[] BLUE_LIGHT = {0xFF0B6780, 0xFFFFFFFF, 0xFFD1E5F3, 0xFF0A1E28, 0xFF5D5B7D, 0xFFF6FAFE, 0xFFEAEEF2,
        0xFFE0E4E8, 0xFF171C1F, 0xFF40484D, 0xFF566067, 0xFFC0C7CD};

    /** primary, on primary, secondary container, on it, tertiary, page, container, high container, text, muted, dim, outline. */
    @android.annotation.TargetApi(31)
    private static int[] wallpaper(Context c, boolean light) {
        int[] ids = light
            ? new int[]{android.R.color.system_accent1_600, android.R.color.system_accent1_0, android.R.color.system_accent2_100,
                android.R.color.system_accent2_900, android.R.color.system_accent3_600, android.R.color.system_neutral1_10,
                android.R.color.system_neutral1_50, android.R.color.system_neutral1_100, android.R.color.system_neutral1_900,
                android.R.color.system_neutral2_700, android.R.color.system_neutral2_600, android.R.color.system_neutral2_200}
            : new int[]{android.R.color.system_accent1_200, android.R.color.system_accent1_800, android.R.color.system_accent2_700,
                android.R.color.system_accent2_100, android.R.color.system_accent3_200, android.R.color.system_neutral1_900,
                android.R.color.system_neutral1_800, android.R.color.system_neutral1_800, android.R.color.system_neutral1_100,
                android.R.color.system_neutral2_200, android.R.color.system_neutral2_300, android.R.color.system_neutral2_700};
        int[] p = new int[ids.length];
        for (int i = 0; i < p.length; i++) p[i] = 0xFF000000 | c.getColor(ids[i]);
        if (!light) {   // Material's dark surfaces sit between the two tones Android offers
            int n900 = p[5], n800 = p[6];
            p[5] = mix(n900, 0xFF000000, 0.35f);
            p[6] = mix(n900, n800, 0.25f);
            p[7] = mix(n900, n800, 0.80f);
        }
        return p;
    }

    private static void material(Context c, boolean light) {
        int[] p = dynamicColors() ? wallpaper(c, light) : light ? BLUE_LIGHT : BLUE_DARK;
        boolean black = !light && Plus.amoled(c);
        UiHelper.COL_PRIMARY = UiHelper.COL_FILL = UiHelper.COL_FILL_2 = p[0];
        UiHelper.COL_ON_PRIMARY = p[1];
        UiHelper.COL_CONTAINER = p[2];
        UiHelper.COL_ON_CONTAINER = p[3];
        UiHelper.COL_ACCENT_2 = p[4];
        UiHelper.COL_BG = black ? 0xFF000000 : p[5];
        UiHelper.COL_SURFACE = black ? p[5] : p[6];
        UiHelper.COL_SURFACE_2 = black ? p[6] : p[7];
        UiHelper.COL_SURFACE_SEL = mix(UiHelper.COL_SURFACE, p[2], 0.55f);
        UiHelper.COL_TEXT = p[8];
        UiHelper.COL_MUTED = p[9];
        UiHelper.COL_DIM = p[10];
        UiHelper.COL_OUTLINE = p[11];
        UiHelper.COL_DIVIDER = mix(UiHelper.COL_SURFACE, p[11], 0.6f);
        UiHelper.COL_HERO_A = UiHelper.COL_HERO_B = UiHelper.COL_SURFACE;
        UiHelper.COL_LOG_BG = light ? 0xFF101722 : mix(UiHelper.COL_BG, 0xFF000000, 0.5f);
        UiHelper.COL_FILL_TEAL = light ? 0xFF006A60 : 0xFF2DD4BF;
        UiHelper.COL_TEAL = light ? 0xFF005B52 : 0xFF5EDBC9;
        UiHelper.COL_WARN = light ? 0xFF704400 : 0xFFFBBF24;
        UiHelper.COL_ERROR = light ? 0xFFA3161B : 0xFFFFB4AB;
    }

    /** Writes the current palette into the UiHelper colour tokens. */
    static void apply(Context c) {
        UiHelper.MATERIAL = material(c);
        if (UiHelper.MATERIAL) {
            UiHelper.LIGHT = light(c);
            material(c, UiHelper.LIGHT);
            return;
        }
        UiHelper.COL_ON_PRIMARY = 0xFF04121C;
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
