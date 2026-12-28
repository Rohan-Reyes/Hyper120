package com.custom.game120hz;

import android.app.Activity;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared building blocks for the v5 tab pages (titles, sections, key/value cards, bars). */
final class Tabs {
    private Tabs() {}

    static View pageTitle(Activity a, String title, String sub) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(UiHelper.dp(a, 4), UiHelper.dp(a, 4), 0, UiHelper.dp(a, 6));
        TextView t = UiHelper.text(a, title, 30, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setLetterSpacing(-0.01f);
        c.addView(t);
        if (sub != null) {
            TextView s = UiHelper.text(a, sub, 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            s.setPadding(0, UiHelper.dp(a, 6), 0, 0);
            s.setLineSpacing(UiHelper.dp(a, 2), 1f);
            c.addView(s);
        }
        return c;
    }

    static TextView section(Activity a, String s) {
        TextView t = UiHelper.overline(a, s, UiHelper.COL_DIM);
        t.setPadding(UiHelper.dp(a, 6), UiHelper.dp(a, 22), 0, 0);
        return t;
    }

    static TextView chip(Activity a, String label, int color) {
        TextView c = UiHelper.text(a, label, 12, color, UiHelper.TF_BOLD);
        c.setSingleLine(true);
        c.setPadding(UiHelper.dp(a, 10), UiHelper.dp(a, 6), UiHelper.dp(a, 10), UiHelper.dp(a, 6));
        c.setBackground(UiHelper.pillBg(a, UiHelper.alpha(color, 0.12f), UiHelper.alpha(color, 0.3f), 99));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = UiHelper.dp(a, 6);
        c.setLayoutParams(lp);
        return c;
    }

    static LinearLayout kvCard(Activity a) {
        LinearLayout c = UiHelper.card(a);
        c.setPadding(UiHelper.dp(a, 16), UiHelper.dp(a, 4), UiHelper.dp(a, 16), UiHelper.dp(a, 4));
        return c;
    }

    /** Adds "label ........ value" and returns the value view. */
    static TextView kv(Activity a, LinearLayout card, String label, String value, boolean first) {
        if (!first && card.getChildCount() > 0) card.addView(UiHelper.divider(a, 0));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiHelper.dp(a, 13), 0, UiHelper.dp(a, 13));
        TextView l = UiHelper.text(a, label, 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        TextView v = UiHelper.text(a, value, 14, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        v.setGravity(Gravity.END);
        v.setTextIsSelectable(true);
        v.setMaxLines(3);
        v.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        card.addView(row);
        return v;
    }

    static View bar(Activity a, LinearLayout parent) {
        View v = new View(a);
        GradientDrawable track = new GradientDrawable();
        track.setColor(UiHelper.COL_SURFACE_2);
        track.setCornerRadius(UiHelper.dp(a, 99));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(UiHelper.COL_PRIMARY);
        fill.setCornerRadius(UiHelper.dp(a, 99));
        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable ld = new LayerDrawable(new android.graphics.drawable.Drawable[]{track, clip});
        v.setBackground(ld);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(a, 8));
        lp.topMargin = UiHelper.dp(a, 4);
        lp.bottomMargin = UiHelper.dp(a, 10);
        parent.addView(v, lp);
        return v;
    }

    /** Animates a bar from bar() to {@code frac} (0..1). */
    static void setBar(View bar, float frac, int color) {
        LayerDrawable ld = (LayerDrawable) bar.getBackground();
        ClipDrawable clip = (ClipDrawable) ld.getDrawable(1);
        ((GradientDrawable) clip.getDrawable()).setColor(color);
        int to = Math.round(Math.max(0, Math.min(1, frac)) * 10000);
        android.animation.ValueAnimator an = android.animation.ValueAnimator.ofInt(clip.getLevel(), to);
        an.setDuration(700);
        an.setInterpolator(Motion.EASE_OUT);
        an.addUpdateListener(x -> clip.setLevel((Integer) x.getAnimatedValue()));
        an.start();
    }

    /** Copies text to the clipboard with a toast. */
    static void copy(Activity a, String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Activity.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Hyper120", text));
        android.widget.Toast.makeText(a, a.getString(R.string.copied), android.widget.Toast.LENGTH_SHORT).show();
    }

    static TextView smallButton(Activity a, String label, int color, boolean filled, View.OnClickListener l) {
        TextView b = UiHelper.text(a, label, 12.5f, filled ? UiHelper.COL_ON_PRIMARY : color, UiHelper.TF_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setPadding(UiHelper.dp(a, 12), 0, UiHelper.dp(a, 12), 0);
        b.setBackground(UiHelper.ripple(a, filled ? UiHelper.gradientBg(a, 99, color == UiHelper.COL_PRIMARY ? UiHelper.COL_FILL : color, UiHelper.COL_FILL_2)
            : UiHelper.pillBg(a, UiHelper.alpha(color, 0.08f), UiHelper.alpha(color, 0.4f), 99), 99));
        b.setOnClickListener(l);
        Motion.pressable(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiHelper.dp(a, 34));
        lp.rightMargin = UiHelper.dp(a, 8);
        b.setLayoutParams(lp);
        return b;
    }

    // ---------------------------------------------------------------- v5 dashboard tiles

    /** Glass tile: icon badge, small label, big value line. The value view is tagged "value". */
    static LinearLayout tile(Activity a, int icon, int color, String label, String value, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(UiHelper.dp(a, 14), UiHelper.dp(a, 13), UiHelper.dp(a, 12), UiHelper.dp(a, 13));
        t.setBackground(l != null ? UiHelper.ripple(a, UiHelper.glass(a, 22), 22) : UiHelper.glass(a, 22));
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.FrameLayout badge = new android.widget.FrameLayout(a);
        badge.setBackground(UiHelper.pillBg(a, UiHelper.alpha(color, 0.16f), 0, UiHelper.MATERIAL ? 99 : 11));
        badge.addView(UiHelper.icon(a, icon, color, 17),
            new android.widget.FrameLayout.LayoutParams(UiHelper.dp(a, 17), UiHelper.dp(a, 17), Gravity.CENTER));
        top.addView(badge, new LinearLayout.LayoutParams(UiHelper.dp(a, 32), UiHelper.dp(a, 32)));
        TextView lb = UiHelper.text(a, label, 12, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
        lb.setSingleLine(true);
        lb.setEllipsize(TextUtils.TruncateAt.END);
        lb.setPadding(UiHelper.dp(a, 9), 0, 0, 0);
        top.addView(lb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        t.addView(top);
        TextView v = UiHelper.text(a, value, 17, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        v.setTag("value");
        v.setMaxLines(2);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setPadding(0, UiHelper.dp(a, 10), 0, 0);
        t.addView(v);
        if (l != null) {
            t.setOnClickListener(l);
            Motion.pressable(t, 0.96f);
        }
        return t;
    }

    static TextView valueOf(View tile) { return (TextView) tile.findViewWithTag("value"); }

    /** Lays views out in rows of {@code cols} equal columns. */
    static LinearLayout grid(Activity a, int cols, View... items) {
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setLayoutParams(UiHelper.matchWrap(a, 10));
        LinearLayout row = null;
        for (int i = 0; i < items.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                g.addView(row, UiHelper.matchWrap(a, i == 0 ? 0 : 10));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i % cols > 0) lp.leftMargin = UiHelper.dp(a, 10);
            row.addView(items[i], lp);
        }
        int rem = items.length % cols;
        if (rem > 0) for (int k = rem; k < cols; k++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.leftMargin = UiHelper.dp(a, 10);
            row.addView(new View(a), lp);
        }
        return g;
    }

    /** Opens a glass sheet with a title and the given content. */
    static Subpages.Handle sheet(Activity a, String title, View content) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView t = UiHelper.text(a, title, 21, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setPadding(UiHelper.dp(a, 2), 0, 0, UiHelper.dp(a, 6));
        c.addView(t);
        c.addView(content);
        return Subpages.open(a, c);
    }
}
