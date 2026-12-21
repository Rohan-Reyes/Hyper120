package com.custom.game120hz;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** How one overlay style looks. Mini and Compact ship in every build; Plus.skins() can add more. */
class OverlaySkin {
    static final int MINI = 0, PILL = 1, COMPACT = 2, SCENE = 3, NEON = 4, DIAMOND = 5;

    /** A live chart view a skin may add under the readings. */
    interface Chart { void set(float[] fps, int count, int displayHz); }

    final int id, nameRes;
    boolean horizontal, numberOnly, mono, bracket;
    float mainSp = 16, radiusDp = 14;
    int padX = 9, padY = 6;
    int mainColor = 0xFFF1F5F9, extraColor = 0xFFCBD5E1, glowColor = 0;

    OverlaySkin(int id, int nameRes) {
        this.id = id;
        this.nameRes = nameRes;
    }

    static OverlaySkin mini() {
        OverlaySkin s = new OverlaySkin(MINI, R.string.overlay_style_mini);
        s.numberOnly = true;
        s.mainSp = 13;
        s.radiusDp = 99;
        s.padX = 8;
        s.padY = 4;
        return s;
    }

    static OverlaySkin compact() { return new OverlaySkin(COMPACT, R.string.overlay_style_compact); }

    boolean allowed(Context c) { return true; }

    /** Frosted translucent gradient with a light rim, or a flat fill with an accent rim. */
    Drawable background(Context c, int alpha, int accent, boolean glass) {
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable bg;
        if (glass) {
            bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{(alpha << 24) | 0x1E2533, (alpha << 24) | 0x0A0D14});
            bg.setStroke(Math.round(d), 0x40FFFFFF);
        } else {
            bg = new GradientDrawable();
            bg.setColor((alpha << 24) | 0x0A0D14);
            bg.setStroke(Math.round(d), (accent & 0x00FFFFFF) | 0x55000000);
        }
        bg.setCornerRadius(radiusDp * d);
        return bg;
    }

    /** A chart view implementing {@link Chart}, or null. */
    View chart(Context c, int accent, float scale) { return null; }
}
