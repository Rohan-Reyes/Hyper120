package com.custom.game120hz;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Hyper120 design system: colour tokens, type scale and small view builders. */
public final class UiHelper {
    public static final String GAME_URL = "https://www.roblox.com/games/132991523106224/Worst-Paramedic-Ever";   // opens the Roblox app if installed (/games/start?placeId= did not when Roblox was already open)
    public static final String GITHUB_REPO_URL = "https://github.com/Rohan-Reyes/Hyper120";

    // Colour tokens
    public static int COL_BG = Color.parseColor("#0A0D14");
    public static int COL_SURFACE = Color.parseColor("#11161F");
    public static int COL_SURFACE_2 = Color.parseColor("#181E2A");
    public static int COL_SURFACE_SEL = Color.parseColor("#0F2231");
    public static int COL_OUTLINE = Color.parseColor("#222A3A");
    public static int COL_DIVIDER = Color.parseColor("#1A202C");
    public static int COL_PRIMARY = Color.parseColor("#38BDF8");
    /** Second gradient stop next to COL_PRIMARY; both follow the accent theme. */
    public static int COL_ACCENT_2 = Color.parseColor("#818CF8");
    public static final int COL_INDIGO = Color.parseColor("#6366F1");
    public static int COL_TEAL = Color.parseColor("#2DD4BF");
    /** Filled buttons and badges. Brighter than COL_PRIMARY in the light theme, always under a COL_ON_PRIMARY label. */
    public static int COL_FILL = Color.parseColor("#63BDF3"), COL_FILL_2 = Color.parseColor("#8488F2"), COL_FILL_TEAL = Color.parseColor("#2DD4BF");
    public static int COL_ON_PRIMARY = Color.parseColor("#04121C");
    /** Material's secondary container: tonal buttons, icon badges and what is picked. Only read when MATERIAL. */
    static int COL_CONTAINER, COL_ON_CONTAINER;
    public static int COL_TEXT = Color.parseColor("#F1F5F9");
    public static int COL_MUTED = Color.parseColor("#8B97AC");
    public static int COL_DIM = Color.parseColor("#5A6478");
    public static int COL_WARN = Color.parseColor("#FBBF24");
    public static int COL_ERROR = Color.parseColor("#F87171");
    public static final int COL_GOOD = Color.parseColor("#4ADE80");
    /** True while the light theme is active (set by Theme.apply). */
    public static boolean LIGHT = false;
    /** True while Material design replaces the glass (set by Theme.apply). */
    public static boolean MATERIAL = false;
    /** Hero card gradient stops, log background: follow the theme. */
    public static int COL_HERO_A = Color.parseColor("#0E2233"), COL_HERO_B = Color.parseColor("#141530");
    public static int COL_LOG_BG = Color.parseColor("#070A10");
    public static final int COL_COFFEE_BG = Color.parseColor("#FFDD00");
    public static final int COL_COFFEE_FG = Color.parseColor("#101820");

    public static final Typeface TF_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface TF_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    public static final Typeface TF_DISPLAY = Typeface.create("sans-serif-black", Typeface.NORMAL);

    private UiHelper() {}

    static final int REQ_NOTIFICATIONS = 33;

    /**
     * Android 13+ hides the service and overlay notifications until the user allows them. Asked once,
     * ever, and only from something the user just did. Nothing depends on the answer.
     * True when the system dialog was requested.
     */
    static boolean askNotifications(Activity a) {
        if (android.os.Build.VERSION.SDK_INT < 33) return false;
        String permission = android.Manifest.permission.POST_NOTIFICATIONS;
        if (a.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
        android.content.SharedPreferences sp = a.getSharedPreferences("hyper120_tips", android.content.Context.MODE_PRIVATE);
        if (sp.getBoolean("asked_notifications", false)) return false;
        sp.edit().putBoolean("asked_notifications", true).apply();
        a.requestPermissions(new String[]{permission}, REQ_NOTIFICATIONS);
        return true;
    }

    /** Just allowed: notifications posted while blocked were dropped, so the running services post them again. */
    static void onNotificationResult(android.content.Context c, int[] results) {
        if (results.length == 0 || results[0] != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        if (FpsApplier.isAutoEnabled(c)) Auto120Service.start(c);
        OverlayService.sync(c);
    }

    public static int dp(Activity act, float v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }

    public static int alpha(int color, float a) {
        return (Math.round(a * 255) << 24) | (color & 0x00FFFFFF);
    }

    public static void setupDarkBars(Activity act) {
        Theme.apply(act);   // every screen calls this first, so the theme lands before any view is built
        Window w = act.getWindow();
        w.setStatusBarColor(COL_BG);
        w.setNavigationBarColor(COL_BG);
        View decor = w.getDecorView();
        if (Build.VERSION.SDK_INT >= 30 && w.getInsetsController() != null) {
            int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            w.getInsetsController().setSystemBarsAppearance(LIGHT ? mask : 0, mask);
        } else {
            int f = decor.getSystemUiVisibility();
            int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(LIGHT ? f | light : f & ~light);
        }
    }

    // ---------- Drawables ----------

    /** Edged, see-through fills are liquid glass; solid fills, plain badges and selection frames stay flat. */
    public static Drawable pillBg(Activity act, int fillColor, int strokeColor, int radiusDp) {
        if (strokeColor != 0 && (fillColor >>> 24) < 0xD0 && (fillColor != 0 || radiusDp == 99)) {
            return Glass.pill(act.getResources().getDisplayMetrics().density, radiusDp, fillColor, strokeColor);
        }
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(act, radiusDp));
        if (strokeColor != 0) {
            gd.setStroke(dp(act, 1), strokeColor);
        }
        return gd;
    }

    public static GradientDrawable gradientBg(Activity act, int radiusDp, int... colors) {
        if (MATERIAL) colors = new int[]{colors[0], colors[0]};   // Material fills are one colour
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        gd.setCornerRadius(dp(act, radiusDp));
        return gd;
    }

    /** Liquid Glass surface (see {@link Glass}). */
    public static Drawable glass(Activity act, int radiusDp) {
        return Glass.surface(act.getResources().getDisplayMetrics().density, radiusDp);
    }

    public static Drawable glassTint(Activity act, int radiusDp, int tint) {
        return Glass.tinted(act.getResources().getDisplayMetrics().density, radiusDp, tint);
    }

    /** Wraps a background in a ripple so taps get Material feedback. */
    public static Drawable ripple(Activity act, Drawable content, int radiusDp) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(act, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(alpha(COL_TEXT, LIGHT ? 0.10f : 0.13f)), content, mask);
    }

    // ---------- Text ----------

    public static TextView text(Activity act, CharSequence s, float sp, int color, Typeface tf) {
        TextView tv = new TextView(act);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(tf);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    /** Small all-caps section label. */
    public static TextView overline(Activity act, String s, int color) {
        if (MATERIAL) return text(act, s, 14, COL_PRIMARY, TF_MEDIUM);
        TextView tv = text(act, s.toUpperCase(java.util.Locale.ROOT), 11, color, TF_BOLD);
        tv.setLetterSpacing(0.12f);
        return tv;
    }

    // ---------- Icons ----------

    public static ImageView icon(Activity act, int resId, int color, int sizeDp) {
        ImageView iv = new ImageView(act);
        iv.setImageResource(resId);
        iv.setImageTintList(ColorStateList.valueOf(color));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(act, sizeDp), dp(act, sizeDp)));
        return iv;
    }

    /** Icon inside a tinted rounded square, used at the start of list rows. */
    public static FrameLayout iconBadge(Activity act, int resId, int color) {
        FrameLayout f = new FrameLayout(act);
        boolean signal = color == COL_WARN || color == COL_ERROR;   // these colours say something
        f.setBackground(MATERIAL ? pillBg(act, signal ? alpha(color, 0.16f) : COL_CONTAINER, 0, 99) : pillBg(act, alpha(color, 0.12f), 0, 12));
        ImageView iv = icon(act, resId, MATERIAL && !signal ? COL_ON_CONTAINER : color, 20);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(act, 20), dp(act, 20), Gravity.CENTER);
        f.addView(iv, lp);
        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(dp(act, 40), dp(act, 40));
        outer.rightMargin = dp(act, 14);
        f.setLayoutParams(outer);
        return f;
    }

    /** Circular 44dp icon button. */
    public static FrameLayout iconButton(Activity act, int resId, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(ripple(act, MATERIAL ? pillBg(act, COL_SURFACE_2, 0, 22) : glass(act, 22), 22));
        f.addView(icon(act, resId, COL_TEXT, 20),
            new FrameLayout.LayoutParams(dp(act, 20), dp(act, 20), Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(act, 44), dp(act, 44)));
        f.setOnClickListener(l);
        f.setClickable(true);
        return f;
    }

    // ---------- Layout pieces ----------

    public static LinearLayout card(Activity act) {
        LinearLayout c = new LinearLayout(act);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glass(act, 24));
        c.setPadding(dp(act, 18), dp(act, 18), dp(act, 18), dp(act, 18));
        c.setLayoutParams(matchWrap(act, 12));
        return c;
    }

    public static LinearLayout.LayoutParams matchWrap(Activity act, int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(act, topMarginDp);
        return lp;
    }

    public static View divider(Activity act, int insetStartDp) {
        View v = new View(act);
        v.setBackgroundColor(COL_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(act, 1)));
        lp.leftMargin = dp(act, insetStartDp);
        v.setLayoutParams(lp);
        return v;
    }

    /** Top bar for secondary screens: back button + title. */
    public static LinearLayout topBar(Activity act, String title) {
        LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, 0, dp(act, 8));
        FrameLayout back = iconButton(act, R.drawable.ui_back, v -> act.finish());
        back.setContentDescription(act.getString(R.string.back));
        bar.addView(back);
        TextView t = text(act, title, 20, COL_TEXT, TF_BOLD);
        t.setPadding(dp(act, 14), 0, 0, 0);
        bar.addView(t);
        return bar;
    }

    /**
     * A list row: icon badge, title, optional subtitle and an optional trailing view.
     * Returns the row; clickable when {@code l} is non-null.
     */
    public static LinearLayout row(Activity act, int iconRes, int iconColor, String title,
                                   String subtitle, View trailing, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(act, 4), dp(act, 12), dp(act, 4), dp(act, 12));
        row.setMinimumHeight(dp(act, 60));
        if (iconRes != 0) {
            row.addView(iconBadge(act, iconRes, iconColor));
        }
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = text(act, title, 15.5f, COL_TEXT, TF_MEDIUM);
        col.addView(t);
        if (subtitle != null) {
            TextView s = text(act, subtitle, 12.5f, COL_MUTED, TF_REGULAR);
            s.setPadding(0, dp(act, 5), 0, 0);
            s.setLineSpacing(dp(act, 2), 1f);
            s.setMaxLines(2);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setTag("subtitle");
            col.addView(s);
        }
        row.addView(col);
        if (trailing != null) {
            row.addView(trailing);
        } else if (l != null) {
            row.addView(icon(act, R.drawable.ui_chevron, COL_DIM, 18));
        }
        if (l != null) {
            row.setBackground(ripple(act, null, 14));
            row.setOnClickListener(l);
        }
        return row;
    }

    public static TextView subtitleOf(View row) {
        return (TextView) row.findViewWithTag("subtitle");
    }

    static View faqItem(Activity act, FaqData.Item item) {
        LinearLayout q = new LinearLayout(act);
        q.setOrientation(LinearLayout.VERTICAL);
        q.setPadding(0, dp(act, 13), 0, dp(act, 13));
        LinearLayout qrow = new LinearLayout(act);
        qrow.setGravity(Gravity.CENTER_VERTICAL);
        TextView qt = UiHelper.text(act, item.question, 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        qrow.addView(qt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView plus = UiHelper.text(act, "+", 18, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
        plus.setPadding(dp(act, 10), 0, 0, 0);
        qrow.addView(plus);
        q.addView(qrow);
        View answer = formatAnswer(act, item.answer);
        answer.setVisibility(View.GONE);
        q.addView(answer);
        q.setOnClickListener(v -> {
            boolean show = answer.getVisibility() != View.VISIBLE;
            answer.setVisibility(show ? View.VISIBLE : View.GONE);
            plus.setText(show ? "\u2212" : "+");
            qt.setTextColor(show ? UiHelper.COL_PRIMARY : UiHelper.COL_TEXT);
        });
        return q;
    }

    /** Renders an answer: paragraphs, "1. " numbered steps, "- " bullets, **bold**. */
    private static View formatAnswer(Activity act, String src) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(act, 4), dp(act, 8), dp(act, 2));
        for (String raw : src.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String marker = null;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+)\\.\\s+(.*)$").matcher(line);
            if (m.matches()) {
                marker = m.group(1);
                line = m.group(2);
            } else if (line.startsWith("- ")) {
                marker = "\u2022";
                line = line.substring(2);
            }
            TextView t = UiHelper.text(act, boldSpans(line), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            t.setLineSpacing(dp(act, 3), 1f);
            if (marker == null) {
                t.setPadding(0, dp(act, 6), 0, dp(act, 2));
                box.addView(t);
                continue;
            }
            LinearLayout row = new LinearLayout(act);
            row.setPadding(0, dp(act, 7), 0, 0);
            boolean num = !marker.equals("\u2022");
            TextView mk = UiHelper.text(act, marker, num ? 11 : 15, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
            mk.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams mp;
            if (num) {
                mk.setBackground(UiHelper.pillBg(act, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.15f), 0, 99));
                mp = new LinearLayout.LayoutParams(dp(act, 20), dp(act, 20));
            } else {
                mp = new LinearLayout.LayoutParams(dp(act, 20), ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            mp.rightMargin = dp(act, 10);
            row.addView(mk, mp);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            box.addView(row);
        }
        return box;
    }

    private static CharSequence boldSpans(String s) {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        String[] parts = s.split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            int st = b.length();
            b.append(parts[i]);
            if (i % 2 == 1) {
                b.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), st, b.length(), 0);
                b.setSpan(new android.text.style.ForegroundColorSpan(UiHelper.COL_TEXT), st, b.length(), 0);
            }
        }
        return b;
    }

    public static Switch styledSwitch(Activity act) {
        Switch sw = new Switch(act);
        if (MATERIAL) return materialSwitch(act, sw);
        int[][] states = {{android.R.attr.state_checked}, {}};
        sw.setThumbTintList(new ColorStateList(states, new int[]{COL_PRIMARY, Color.parseColor("#9AA5B8")}));
        sw.setTrackTintList(new ColorStateList(states, new int[]{alpha(COL_PRIMARY, 0.45f), alpha(COL_TEXT, LIGHT ? 0.18f : 0.22f)}));
        sw.setPadding(dp(act, 12), 0, 0, 0);
        return sw;
    }

    /** Material's switch: a tall track with an outline and a small thumb while it is off. */
    private static Switch materialSwitch(Activity act, Switch sw) {
        int[] on = {android.R.attr.state_checked, android.R.attr.state_enabled}, off = {-android.R.attr.state_checked, android.R.attr.state_enabled};
        android.graphics.drawable.StateListDrawable thumb = new android.graphics.drawable.StateListDrawable(), track = new android.graphics.drawable.StateListDrawable();
        thumb.addState(on, thumb(act, COL_ON_PRIMARY, 24));
        thumb.addState(off, thumb(act, COL_DIM, 16));
        thumb.addState(new int[]{android.R.attr.state_checked}, thumb(act, COL_SURFACE, 24));
        thumb.addState(new int[0], thumb(act, alpha(COL_DIM, 0.4f), 16));
        track.addState(on, track(act, COL_PRIMARY, 0));
        track.addState(off, track(act, COL_SURFACE_2, COL_DIM));
        track.addState(new int[]{android.R.attr.state_checked}, track(act, alpha(COL_TEXT, 0.12f), 0));
        track.addState(new int[0], track(act, 0, alpha(COL_TEXT, 0.12f)));
        sw.setThumbDrawable(thumb);
        sw.setTrackDrawable(track);
        sw.setThumbTintList(null);
        sw.setTrackTintList(null);
        sw.setSwitchMinWidth(dp(act, 52));
        sw.setPadding(dp(act, 12), 0, 0, 0);
        return sw;
    }

    private static Drawable thumb(Activity act, int color, int size) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setSize(dp(act, size), dp(act, size));
        // not an InsetDrawable: Switch would shrink the track by its insets
        android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new Drawable[]{g});
        int in = dp(act, (32 - size) / 2f);
        l.setLayerInset(0, in, in, in, in);
        return l;
    }

    private static Drawable track(Activity act, int fill, int edge) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(act, 16));
        g.setSize(dp(act, 52), dp(act, 32));
        if (edge != 0) g.setStroke(dp(act, 2), edge);
        return g;
    }

    /** Full-width button. Primary = sky→indigo gradient, otherwise outlined surface. */
    public static TextView button(Activity act, String label, int iconRes, boolean primary, View.OnClickListener l) {
        int ink = primary ? COL_ON_PRIMARY : MATERIAL ? COL_ON_CONTAINER : COL_TEXT;
        TextView b = text(act, label, 15, ink, MATERIAL ? TF_MEDIUM : TF_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(act, 16), 0, dp(act, 16), 0);
        styleButton(act, b, primary);
        if (iconRes != 0) {
            Drawable d = act.getDrawable(iconRes).mutate();
            d.setTint(ink);
            d.setBounds(0, 0, dp(act, 18), dp(act, 18));
            b.setCompoundDrawables(d, null, null, null);
            b.setCompoundDrawablePadding(dp(act, 8));
        }
        centerWithIcon(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 52));
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        Motion.pressable(b);
        b.setMinHeight(dp(act, 52));   // callers with an exact height still win
        return b;
    }

    /**
     * Centres icon + label as one group (a left compound drawable otherwise pushes the text right).
     * Re-runs when the size or the text changes.
     */
    public static void centerWithIcon(TextView b) {
        Runnable fit = () -> {
            android.graphics.drawable.Drawable[] d = b.getCompoundDrawables();
            int w = b.getWidth();
            if (w == 0) return;
            float text = b.getPaint().measureText(b.getText().toString());
            int icon = d[0] != null ? d[0].getBounds().width() + b.getCompoundDrawablePadding() : 0;
            int side = Math.max(0, Math.round((w - text - icon) / 2f) - 1);
            if (b.getPaddingLeft() != side || b.getPaddingRight() != side) b.setPadding(side, b.getPaddingTop(), side, b.getPaddingBottom());
        };
        b.addOnLayoutChangeListener((v, l, t, r, bo, ol, ot, or, ob) -> { if (r - l != or - ol) v.post(fit); });
        b.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int i, int j, int k) {}
            @Override public void onTextChanged(CharSequence x, int i, int j, int k) {}
            @Override public void afterTextChanged(android.text.Editable e) { b.post(fit); }
        });
    }

    public static void styleButton(Activity act, TextView b, boolean primary) {
        if (MATERIAL) {
            b.setBackground(ripple(act, pillBg(act, primary ? COL_PRIMARY : COL_CONTAINER, 0, 99), 99));
            return;
        }
        Drawable bg = primary
            ? gradientBg(act, 18, COL_FILL, COL_FILL_2)
            : glass(act, 18);
        b.setBackground(ripple(act, bg, 18));
    }

    /** Status chip with a leading dot. */
    public static TextView chip(Activity act, String label, int color) {
        if (LIGHT) color = Theme.mix(color, 0xFF000000, 0.32f);   // bright tier colours need contrast on white
        TextView c = text(act, label, 11.5f, color, TF_BOLD);
        c.setLetterSpacing(0.06f);
        c.setGravity(Gravity.CENTER);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setSize(dp(act, 7), dp(act, 7));
        c.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
        c.setCompoundDrawablePadding(dp(act, 7));
        c.setPadding(dp(act, 10), dp(act, 6), dp(act, 12), dp(act, 6));
        c.setBackground(pillBg(act, alpha(color, 0.12f), alpha(color, 0.28f), 99));
        return c;
    }

    public static void setChip(Activity act, TextView c, String label, int color) {
        if (LIGHT) color = Theme.mix(color, 0xFF000000, 0.32f);
        c.setText(label);
        c.setTextColor(color);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setSize(dp(act, 7), dp(act, 7));
        c.setCompoundDrawablesWithIntrinsicBounds(dot, null, null, null);
        c.setBackground(pillBg(act, alpha(color, 0.12f), alpha(color, 0.28f), 99));
    }

    // ---------- Insets ----------

    /** Applies padding that clears status bars, notches and the gesture bar. */
    public static void applyNotchSafePadding(Activity act, View root, int sideDp, int extraTopDp, int bottomDp) {
        int side = dp(act, sideDp);
        int extraTop = dp(act, extraTopDp);
        int bottom = dp(act, bottomDp);

        root.setPadding(side, dp(act, 40) + extraTop, side, bottom);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sys = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                topInset = sys.top;
                bottomInset = sys.bottom;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= 28) {
                    DisplayCutout cutout = insets.getDisplayCutout();
                    if (cutout != null) {
                        topInset = Math.max(topInset, cutout.getSafeInsetTop());
                    }
                }
            }
            v.setPadding(side, Math.max(topInset, dp(act, 24)) + extraTop, side, bottom + bottomInset);
            return insets;
        });
        // Views added to a window that is already up aren't sent the insets unless they ask.
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { v.requestApplyInsets(); }
            @Override public void onViewDetachedFromWindow(View v) {}
        });
        root.requestApplyInsets();
    }

    public static void openUrl(Activity act, String url) {
        if (!tryStart(act, new Intent(Intent.ACTION_VIEW, Uri.parse(url)))) {
            android.widget.Toast.makeText(act, R.string.hidden_blocked, android.widget.Toast.LENGTH_LONG).show();
        }
    }

    // ---------- Keep-alive helpers ----------

    public static boolean isBatteryUnrestricted(android.content.Context ctx) {
        android.os.PowerManager pm = (android.os.PowerManager) ctx.getSystemService(android.content.Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
    }

    /**
     * Opens App info, where HyperOS keeps "Battery saver → No restrictions". (We no longer use the
     * REQUEST_IGNORE_BATTERY_OPTIMIZATIONS prompt: that permission made security scanners flag the app.)
     */
    public static void requestBatteryExemption(Activity act) {
        openAppInfo(act);
    }

    /** HyperOS / MIUI Autostart manager; falls back to App info on other ROMs. */
    public static void openAutostart(Activity act) {
        openSettings(act, new Intent().setComponent(new android.content.ComponentName("com.miui.securitycenter",
            "com.miui.permcenter.autostart.AutoStartManagementActivity")));
    }

    /** Settings → Display, where HyperOS keeps "Refresh rate". */
    public static void openDisplaySettings(Activity act) {
        openSettings(act, new Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS),
            new Intent(android.provider.Settings.ACTION_SETTINGS));
    }

    public static void openAppInfo(Activity act) {
        openSettings(act);
    }

    /**
     * Opens the first of these screens the ROM allows, else App info, else says it can't.
     * ROMs remove settings activities or guard them, so this never throws.
     */
    static boolean openSettings(Activity act, Intent... screens) {
        for (Intent i : screens) if (tryStart(act, i)) return true;
        if (tryStart(act, new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", act.getPackageName(), null)))) return true;
        android.widget.Toast.makeText(act, R.string.hidden_blocked, android.widget.Toast.LENGTH_LONG).show();
        return false;
    }

    private static boolean tryStart(Activity act, Intent i) {
        try {
            act.startActivity(i);
            return true;
        } catch (RuntimeException e) {   // ActivityNotFoundException, SecurityException
            android.util.Log.w("Hyper120", "settings screen refused: " + e);
            return false;
        }
    }

    // ---------- Bottom sheet ----------

    /** Dark rounded sheet anchored to the bottom of the screen. */
    public static android.app.Dialog sheet(Activity act, View content) {
        android.app.Dialog d = new android.app.Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        android.widget.ScrollView sv = new android.widget.ScrollView(act);
        sv.setBackground(Glass.sheet(act.getResources().getDisplayMetrics().density, 30));
        sv.setPadding(dp(act, 20), dp(act, 22), dp(act, 20), dp(act, 20));
        sv.addView(content);
        d.setContentView(sv);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setGravity(android.view.Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            lp.y = dp(act, 12);
            w.setAttributes(lp);
            w.getDecorView().setPadding(dp(act, 10), 0, dp(act, 10), 0);
            w.setDimAmount(0.6f);
        }
        return d;
    }

    /** For something the user should not miss: in the middle of the screen, springing in. Pickers and forms stay a sheet. */
    static android.app.Dialog popup(Activity act, View content) {
        android.app.Dialog d = sheet(act, content);
        Window w = d.getWindow();
        View card = (View) content.getParent();
        if (w != null) {
            w.setGravity(android.view.Gravity.CENTER);
            android.view.WindowManager.LayoutParams lp = w.getAttributes();
            lp.y = 0;
            lp.width = Math.min(act.getResources().getDisplayMetrics().widthPixels, dp(act, 420));
            w.setAttributes(lp);
            w.getDecorView().setPadding(dp(act, 18), dp(act, 18), dp(act, 18), dp(act, 18));
            w.setWindowAnimations(android.R.style.Animation_Dialog);   // the way out; the way in is below
        }
        enter(card, 0.84f, 0, 420, Motion.SPRING_SOFT);
        return d;
    }

    /** Round icon on top of a popup, arriving just after it. */
    static View popupBadge(Activity act, int icon, int color) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(pillBg(act, alpha(color, 0.16f), 0, 99));
        f.addView(icon(act, icon, color, 28), new FrameLayout.LayoutParams(dp(act, 28), dp(act, 28), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(act, 60), dp(act, 60));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = dp(act, 14);
        f.setLayoutParams(lp);
        enter(f, 0.4f, 130, 560, Motion.SPRING_BOUNCY);
        return f;
    }

    /** Grows and fades in each time it is shown; nothing moves with "remove animations". */
    private static void enter(View v, float from, long delay, long ms, android.animation.TimeInterpolator curve) {
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) {
                if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
                x.setScaleX(from);
                x.setScaleY(from);
                x.setAlpha(0f);
                x.animate().scaleX(1f).scaleY(1f).setStartDelay(delay).setDuration(ms).setInterpolator(curve)
                    .setUpdateListener(a -> x.setAlpha(Math.min(1f, a.getAnimatedFraction() * 3f))).start();
            }
            @Override public void onViewDetachedFromWindow(View x) {}
        });
    }

    public static String appVersion(Activity act) {
        try {
            return act.getPackageManager().getPackageInfo(act.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
