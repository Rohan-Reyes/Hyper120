package com.custom.game120hz;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.InsetDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Checkable;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Hidden HyperOS settings, arranged by what you want to get done: the three switches that matter for
 * the override up top, then search, goal chips and one glass panel per goal. Views are built once per
 * page open; filtering and favourites only change what is visible.
 */
final class HiddenPage {
    /** Display order. Every entry in res/raw/hidden_settings.json names one of these. */
    static final String[] GOALS = {"smooth", "screen", "battery", "network", "privacy", "hardware", "system"};
    private static final int[] GOAL_NAMES = {R.string.goal_smooth, R.string.goal_screen, R.string.goal_battery,
        R.string.goal_network, R.string.goal_privacy, R.string.goal_hardware, R.string.goal_system};
    private static final String PREFS = "hyper120_hidden", KEY_FAVS = "favs";
    private static final String ALL = "all", FAVS = "fav";

    private static final class Row {
        Catalog.Setting setting;
        View view, divider;
        String text;   // folded title and description
    }

    private static final class Group {
        String goal;
        View section, heading;
        final List<Row> rows = new ArrayList<>();
    }

    private final Activity a;
    private final SharedPreferences prefs;
    private final Set<String> favs;
    private final List<Group> groups = new ArrayList<>();
    private final List<TextView> chips = new ArrayList<>();
    private EditText search;
    private LinearLayout body;
    private TextView empty, favChip;
    private String selected = ALL;

    private HiddenPage(Activity a) {
        this.a = a;
        prefs = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        favs = new HashSet<>(prefs.getStringSet(KEY_FAVS, new HashSet<>()));
    }

    static void open(Activity a) {
        Tabs.sheet(a, a.getString(R.string.tools_sec_hidden), new HiddenPage(a).build());
    }

    private int dp(float v) { return UiHelper.dp(a, v); }

    private View build() {
        LinearLayout box = column();
        box.setFocusableInTouchMode(true);   // so the search field doesn't grab the keyboard on open
        List<Catalog.Setting> usable = new ArrayList<>();
        int missing = 0;
        for (Catalog.Setting s : Catalog.hiddenSettings(a)) {   // resolves every intent: once per open
            if (s.available()) usable.add(s); else missing++;
        }

        View top = topPanel(usable);
        if (top != null) box.addView(top, UiHelper.matchWrap(a, 8));
        search = searchField();
        box.addView(search, UiHelper.matchWrap(a, 12));

        body = column();
        for (int i = 0; i < GOALS.length; i++) {
            Group g = group(GOALS[i], GOAL_NAMES[i], usable);
            if (g == null) continue;
            groups.add(g);
            body.addView(g.section);
        }
        empty = UiHelper.text(a, a.getString(R.string.hidden_empty), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(6), dp(28), dp(6), dp(14));
        body.addView(empty);
        if (missing > 0) {
            TextView n = UiHelper.text(a, a.getString(R.string.hidden_unsupported, missing), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
            n.setPadding(dp(6), dp(14), dp(6), 0);
            body.addView(n);
        }

        box.addView(chipStrip(), UiHelper.matchWrap(a, 6));
        box.addView(body);
        filter();
        return box;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    // ---------------------------------------------------------------- top panel

    /** Tinted glass with up to three shortcuts that help the override; null when the ROM has none. */
    private View topPanel(List<Catalog.Setting> usable) {
        String[] keys = {"refresh", "pkhidden", "autostart"};
        int[] labels = {R.string.hidden_top_refresh, R.string.hidden_top_saver, R.string.hidden_top_autostart};
        int[] icons = {R.drawable.ui_gauge, R.drawable.ui_battery, R.drawable.ui_zap};
        LinearLayout cols = new LinearLayout(a);
        for (int i = 0; i < keys.length; i++) {
            for (Catalog.Setting s : usable) {
                if (!keys[i].equals(s.key)) continue;
                if (cols.getChildCount() > 0) {
                    View line = new View(a);
                    line.setBackgroundColor(UiHelper.alpha(UiHelper.COL_PRIMARY, 0.22f));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, dp(1)), -1);
                    lp.topMargin = lp.bottomMargin = dp(14);
                    cols.addView(line, lp);
                }
                cols.addView(topEntry(s, icons[i], labels[i]), new LinearLayout.LayoutParams(0, -1, 1f));
            }
        }
        if (cols.getChildCount() == 0) return null;
        LinearLayout panel = column();
        panel.setTag("hidden_top");
        panel.setPadding(dp(6), dp(14), dp(6), dp(6));
        panel.setBackground(UiHelper.glassTint(a, 26, UiHelper.COL_PRIMARY));
        TextView t = UiHelper.text(a, a.getString(R.string.hidden_top_title), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), 0, dp(8), dp(4));
        panel.addView(t);
        panel.addView(cols);
        return panel;
    }

    private View topEntry(Catalog.Setting s, int icon, int label) {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(4), dp(10), dp(4), dp(10));
        c.setBackground(UiHelper.ripple(a, null, 18));
        android.widget.FrameLayout badge = new android.widget.FrameLayout(a);
        badge.setBackground(UiHelper.gradientBg(a, 99, UiHelper.COL_PRIMARY, UiHelper.COL_ACCENT_2));
        badge.addView(UiHelper.icon(a, icon, UiHelper.LIGHT ? 0xFFFFFFFF : UiHelper.COL_ON_PRIMARY, 22),
            new android.widget.FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        c.addView(badge, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView t = UiHelper.text(a, a.getString(label), 12.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(9), 0, 0);
        c.addView(t);
        c.setOnClickListener(v -> openSetting(s));
        Motion.pressable(c, 0.94f);
        return c;
    }

    // ---------------------------------------------------------------- search and chips

    private EditText searchField() {
        EditText q = new EditText(a);
        q.setTag("hidden_search");
        q.setHint(a.getString(R.string.hidden_search));
        q.setHintTextColor(UiHelper.COL_MUTED);
        q.setTextColor(UiHelper.COL_TEXT);
        q.setTextSize(15);
        q.setSingleLine(true);
        q.setInputType(InputType.TYPE_CLASS_TEXT);
        q.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        q.setMinHeight(dp(48));
        q.setBackground(UiHelper.glass(a, 24));
        q.setPadding(dp(16), 0, dp(16), 0);
        android.graphics.drawable.Drawable d = a.getDrawable(R.drawable.ui_search).mutate();
        d.setTint(UiHelper.COL_MUTED);
        d.setBounds(0, 0, dp(18), dp(18));
        q.setCompoundDrawablesRelative(d, null, null, null);
        q.setCompoundDrawablePadding(dp(10));
        q.setOnEditorActionListener((v, action, e) -> { hideKeyboard(); return true; });
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int i, int j, int k) {}
            @Override public void onTextChanged(CharSequence x, int i, int j, int k) {}
            @Override public void afterTextChanged(Editable e) { if (body != null) filter(); }
        });
        return q;
    }

    private void hideKeyboard() {
        InputMethodManager m = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (m != null) m.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
    }

    private View chipStrip() {
        LinearLayout row = new LinearLayout(a);
        chip(row, ALL, R.string.goal_all);
        favChip = chip(row, FAVS, R.string.hidden_favs);
        for (Group g : groups) chip(row, g.goal, GOAL_NAMES[java.util.Arrays.asList(GOALS).indexOf(g.goal)]);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(true);
        hs.setFadingEdgeLength(dp(28));
        hs.addView(row);
        return hs;
    }

    private TextView chip(LinearLayout row, String id, int label) {
        TextView c = UiHelper.text(a, a.getString(label), 13, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
        c.setTag("goal:" + id);
        c.setSingleLine(true);
        c.setGravity(Gravity.CENTER);
        c.setOnClickListener(v -> {
            selected = id;
            c.requestRectangleOnScreen(new android.graphics.Rect(0, 0, c.getWidth(), c.getHeight()));   // half-hidden chips slide in
            hideKeyboard();
            if (search.length() > 0) search.setText("");   // filters
            else filter();
        });
        Motion.pressable(c, 0.95f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(44));
        lp.rightMargin = dp(8);
        row.addView(c, lp);
        chips.add(c);
        return c;
    }

    private void styleChip(TextView c, boolean on) {
        int color = UiHelper.COL_PRIMARY;
        c.setSelected(on);
        c.setTextColor(on ? (UiHelper.LIGHT ? 0xFFFFFFFF : UiHelper.COL_ON_PRIMARY) : UiHelper.COL_MUTED);
        c.setBackground(new InsetDrawable(UiHelper.ripple(a, on ? UiHelper.pillBg(a, color, 0, 99)
            : UiHelper.pillBg(a, UiHelper.alpha(color, 0.06f), UiHelper.alpha(UiHelper.COL_MUTED, 0.28f), 99), 99),
            0, dp(4), 0, dp(4)));
        c.setPadding(dp(15), 0, dp(15), 0);   // after the background: InsetDrawable brings its own
    }

    // ---------------------------------------------------------------- panels

    private Group group(String goal, int name, List<Catalog.Setting> usable) {
        Group g = new Group();
        g.goal = goal;
        LinearLayout section = column();
        TextView heading = Tabs.section(a, a.getString(name));
        heading.setTextColor(UiHelper.COL_MUTED);
        heading.setPadding(dp(6), dp(14), 0, 0);
        section.addView(heading);
        LinearLayout panel = column();
        panel.setBackground(UiHelper.glass(a, 24));
        panel.setPadding(dp(4), dp(4), dp(4), dp(4));
        section.addView(panel, UiHelper.matchWrap(a, 8));
        int color = tint(goal);
        for (Catalog.Setting s : usable) {
            if (!goal.equals(s.goal)) continue;
            Row r = new Row();
            r.setting = s;
            r.text = fold(s.title + "\n" + s.desc);
            r.divider = UiHelper.divider(a, 62);
            r.view = row(s, color);
            panel.addView(r.divider);
            panel.addView(r.view);
            g.rows.add(r);
        }
        g.section = section;
        g.heading = heading;
        return g.rows.isEmpty() ? null : g;
    }

    private static int tint(String goal) {
        int c;
        switch (goal) {
            case "smooth": return UiHelper.COL_PRIMARY;
            case "screen": c = 0xFFA78BFA; break;
            case "battery": c = UiHelper.COL_GOOD; break;
            case "network": return UiHelper.COL_TEAL;
            case "privacy": c = 0xFFF472B6; break;
            case "hardware": return UiHelper.COL_WARN;
            default: return UiHelper.COL_MUTED;
        }
        return UiHelper.LIGHT ? Theme.mix(c, 0xFF000000, 0.32f) : c;   // bright tints need contrast on white
    }

    private static int iconFor(String name) {
        switch (name) {
            case "activity": return R.drawable.ui_activity;
            case "battery": return R.drawable.ui_battery;
            case "bell": return R.drawable.ui_bell;
            case "bluetooth": return R.drawable.ui_bluetooth;
            case "cast": return R.drawable.ui_cast;
            case "check": return R.drawable.ui_check;
            case "code": return R.drawable.ui_code;
            case "copy": return R.drawable.ui_copy;
            case "cpu": return R.drawable.ui_cpu;
            case "display": return R.drawable.ui_display;
            case "eye": return R.drawable.ui_eye;
            case "flag": return R.drawable.ui_flag;
            case "gamepad": return R.drawable.ui_gamepad;
            case "gauge": return R.drawable.ui_gauge;
            case "globe": return R.drawable.ui_globe;
            case "grid": return R.drawable.ui_grid;
            case "info": return R.drawable.ui_info;
            case "layers": return R.drawable.ui_layers;
            case "lock": return R.drawable.ui_lock;
            case "moon": return R.drawable.ui_moon;
            case "phone": return R.drawable.ui_phone;
            case "plug": return R.drawable.ui_plug;
            case "shield": return R.drawable.ui_shield;
            case "signal": return R.drawable.ui_signal;
            case "sun": return R.drawable.ui_sun;
            case "terminal": return R.drawable.ui_terminal;
            case "trash": return R.drawable.ui_trash;
            case "wifi": return R.drawable.ui_wifi;
            case "wrench": return R.drawable.ui_wrench;
            case "zap": return R.drawable.ui_zap;
            default: return R.drawable.ui_settings;
        }
    }

    private View row(Catalog.Setting s, int color) {
        LinearLayout row = new LinearLayout(a);
        row.setTag(s.key);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(12), dp(2), dp(12));
        row.setMinimumHeight(dp(68));
        row.setBackground(UiHelper.ripple(a, null, 20));
        android.widget.FrameLayout badge = UiHelper.iconBadge(a, iconFor(s.icon), color);
        ((LinearLayout.LayoutParams) badge.getLayoutParams()).rightMargin = dp(12);
        row.addView(badge);
        LinearLayout col = column();
        col.addView(UiHelper.text(a, s.title, 15, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM));
        TextView d = UiHelper.text(a, s.desc, 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        d.setPadding(0, dp(4), 0, 0);
        d.setLineSpacing(dp(2), 1f);
        d.setMaxLines(2);
        d.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(d);
        if (s.intent == null && s.dial != null) {
            TextView tag = UiHelper.text(a, a.getString(R.string.hidden_dialer), 10.5f, color, UiHelper.TF_BOLD);
            tag.setTag("dialer");
            tag.setPadding(dp(8), dp(3), dp(8), dp(3));
            tag.setBackground(UiHelper.pillBg(a, UiHelper.alpha(color, 0.08f), UiHelper.alpha(color, 0.35f), 99));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = dp(6);
            col.addView(tag, lp);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Star star = new Star(a);
        star.setContentDescription(a.getString(R.string.hidden_fav_cd, s.title));
        star.setChecked(favs.contains(s.key));
        star.setOnClickListener(v -> toggle(s.key, star));
        row.addView(star, new LinearLayout.LayoutParams(dp(46), dp(46)));
        row.setOnClickListener(v -> openSetting(s));
        Motion.pressable(row, 0.98f);
        return row;
    }

    private void openSetting(Catalog.Setting s) {
        if (!Catalog.open(a, s)) Toast.makeText(a, a.getString(R.string.hidden_blocked), Toast.LENGTH_LONG).show();
    }

    /** Favourite toggle that reports itself as checkable to screen readers. */
    static final class Star extends ImageView implements Checkable {
        private boolean checked;

        Star(Context c) {
            super(c);
            int p = Math.round(13 * c.getResources().getDisplayMetrics().density);
            setPadding(p, p, p, p);
            setBackground(UiHelper.ripple((Activity) c, null, 99));
            setClickable(true);
            setFocusable(true);
            setChecked(false);
        }

        @Override public boolean isChecked() { return checked; }
        @Override public void toggle() { setChecked(!checked); }

        @Override public void setChecked(boolean on) {
            checked = on;
            setImageResource(on ? R.drawable.ui_star_fill : R.drawable.ui_star);
            setImageTintList(ColorStateList.valueOf(on ? UiHelper.COL_WARN : UiHelper.COL_DIM));
        }

        @Override public CharSequence getAccessibilityClassName() { return "android.widget.ToggleButton"; }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            info.setChecked(checked);
        }
    }

    // ---------------------------------------------------------------- state

    private void toggle(String key, Star star) {
        if (!favs.remove(key)) favs.add(key);
        prefs.edit().putStringSet(KEY_FAVS, new HashSet<>(favs)).apply();
        star.toggle();
        Motion.tick(star);
        filter();
    }

    /** Lower case without accents, so "bateria" finds "Batería". */
    static String fold(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private void filter() {
        holdScroll();
        boolean anyFav = false;
        for (Group g : groups) for (Row r : g.rows) anyFav |= favs.contains(r.setting.key);
        if (!anyFav && FAVS.equals(selected)) selected = ALL;
        favChip.setVisibility(anyFav ? View.VISIBLE : View.GONE);
        String q = fold(search.getText().toString().trim());
        String view = q.isEmpty() ? selected : ALL;   // typing looks through everything
        int total = 0;
        for (Group g : groups) {
            int shown = 0;
            for (Row r : g.rows) {
                boolean on = !q.isEmpty() ? r.text.contains(q)
                    : view.equals(ALL) || view.equals(g.goal) || view.equals(FAVS) && favs.contains(r.setting.key);
                r.view.setVisibility(on ? View.VISIBLE : View.GONE);
                r.divider.setVisibility(on && shown > 0 ? View.VISIBLE : View.GONE);
                if (on) shown++;
            }
            g.section.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
            g.heading.setVisibility(view.equals(g.goal) ? View.GONE : View.VISIBLE);
            total += shown;
        }
        empty.setVisibility(total == 0 ? View.VISIBLE : View.GONE);
        for (TextView c : chips) styleChip(c, ("goal:" + view).equals(c.getTag()));
    }

    /** Keeps the page tall enough for where it is scrolled to, so a shorter result list can't yank it. */
    private void holdScroll() {
        int top = 0;
        View v = body;
        while (v != null && !(v instanceof ScrollView)) {
            top += v.getTop();
            ViewParent p = v.getParent();
            v = p instanceof View ? (View) p : null;
        }
        if (v == null || v.getHeight() == 0) return;
        body.setMinimumHeight(Math.max(0, v.getScrollY() + v.getHeight() - v.getPaddingBottom() - top));
    }
}
