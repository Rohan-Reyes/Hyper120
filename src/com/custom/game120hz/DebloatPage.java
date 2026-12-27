package com.custom.game120hz;

import android.app.Dialog;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The debloater's screen: search, installed / removed, a badge per app, tick several, one floating button.
 * What may be ticked and what happens to it is decided by {@link Debloat}, never here.
 */
final class DebloatPage {
    private final HomeActivity a;
    private final ToolsTab tools;
    private final Set<String> picked = new LinkedHashSet<>();
    private final Map<String, Drawable> icons = new HashMap<>();
    private List<Debloat.Pkg> pkgs;
    private boolean known, removedTab, loading;
    private Subpages.Handle page;
    private final Runnable onShell = this::shellChanged;
    private String filter = "", query = "";
    private LinearLayout list, seg, chips;
    private TextView info, fab;
    private FrameLayout fabHolder;

    DebloatPage(HomeActivity a, ToolsTab tools) {
        this.a = a;
        this.tools = tools;
    }

    private String s(int id, Object... f) { return a.getString(id, f); }
    private int dp(float v) { return UiHelper.dp(a, v); }

    private void shellChanged() { if (known != Shell.ready(a)) load(ok -> fill()); }

    void open() {
        if (list == null) {   // the page first: an answer that comes later must not open over another tab
            set(Debloat.catalog(a), false);
            loading = Shell.ready(a);
            show();
        }
        load(ok -> { fill(); addBackupRow(); });
    }

    /** Reads what the phone has; without Shizuku, or on a broken answer, everything stays "unknown". */
    private void load(Runnable1 then) {
        List<Debloat.Pkg> fresh = Debloat.catalog(a);
        if (!Shell.ready(a)) {
            set(fresh, false);
            then.run(false);
            return;
        }
        Shell.exec(a, Debloat.STATUS_CMD, r -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            loading = false;
            set(fresh, r.ok() && Debloat.applyStatus(fresh, r.out));
            then.run(known);
        });
    }

    interface Runnable1 { void run(boolean known); }

    void set(List<Debloat.Pkg> list, boolean known) {
        pkgs = list;
        this.known = known;
        tools.lastDebloat = known ? list : null;
        for (Debloat.Pkg p : list) if (p.lock != 0 && !gone(p) && !removedTab) picked.remove(p.pkg);
    }

    private LinearLayout content;
    private boolean backupAdded;

    private void addBackupRow() {
        if (!known || backupAdded || content == null) return;
        backupAdded = true;
        View backup = Plus.debloatRow(a, new Subpages.Handle[]{page});
        if (backup != null) content.addView(backup);
    }

    void show() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, s(R.string.debloat_title), 26, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        info = UiHelper.text(a, "", 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        info.setLineSpacing(dp(3), 1f);
        info.setPadding(0, dp(6), 0, 0);
        c.addView(info);
        c.addView(search());

        seg = new LinearLayout(a);
        seg.setBackground(UiHelper.pillBg(a, UiHelper.alpha(0xFF000000, UiHelper.LIGHT ? 0.05f : 0.28f), UiHelper.COL_OUTLINE, 18));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        c.addView(seg, UiHelper.matchWrap(a, 12));
        chips = new LinearLayout(a);
        c.addView(chips, UiHelper.matchWrap(a, 12));
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        c.addView(list, UiHelper.matchWrap(a, 4));

        c.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { addFab(); Shell.addListener(onShell); }
            @Override public void onViewDetachedFromWindow(View v) { removeFab(); Shell.removeListener(onShell); }
        });
        content = c;
        fill();
        c.setPadding(0, 0, 0, dp(72));   // the last row can scroll clear of the floating button
        page = Subpages.page(a, c);
        page.onStack = this::updateFab;   // the button floats over everything, so a page above this one hides it
        page.show();
        addBackupRow();
        loadIcons();
    }

    private View search() {
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(UiHelper.glass(a, 26));
        box.setPadding(dp(18), 0, dp(12), 0);
        box.setLayoutParams(UiHelper.matchWrap(a, 14));
        box.addView(UiHelper.icon(a, R.drawable.ui_search, UiHelper.COL_DIM, 18));
        EditText e = new EditText(a);
        e.setHint(s(R.string.debloat_search));
        e.setHintTextColor(UiHelper.COL_DIM);
        e.setTextColor(UiHelper.COL_TEXT);
        e.setTextSize(14.5f);
        e.setSingleLine(true);
        e.setBackground(null);
        e.setPadding(dp(12), dp(14), 0, dp(14));
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                fill();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        box.addView(e, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return box;
    }

    // ---------------------------------------------------------------- list

    private static boolean gone(Debloat.Pkg p) { return p.state == Debloat.DISABLED || p.state == Debloat.REMOVED; }

    private boolean listed(Debloat.Pkg p) {
        if (known ? p.state == Debloat.ABSENT : !Debloat.madeFor(a)) return false;   // never guess what another brand has
        return !known || gone(p) == removedTab;   // unknown: either could be true, so both tabs offer it
    }

    /** Restoring is always allowed; locks only guard against switching an app off. */
    private boolean locked(Debloat.Pkg p) { return p.lock != 0 && !removedTab; }

    private void fill() {
        boolean own = Debloat.madeFor(a);
        info.setText(loading ? s(R.string.loading_apps) : !own ? s(R.string.debloat_other_phone)
            : s(known ? R.string.debloat_body : removedTab ? R.string.debloat_unknown_removed : R.string.debloat_body_noadb));
        info.setTextColor(loading || own && known ? UiHelper.COL_MUTED : UiHelper.COL_WARN);

        seg.removeAllViews();
        for (boolean removed : new boolean[]{false, true}) {
            boolean on = removed == removedTab;
            TextView t = UiHelper.text(a, s(removed ? R.string.debloat_removed : R.string.debloat_installed), 13,
                on ? UiHelper.COL_ON_PRIMARY : UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setBackground(on ? UiHelper.gradientBg(a, 14, UiHelper.COL_FILL, UiHelper.COL_FILL_2) : UiHelper.ripple(a, null, 14));
            t.setOnClickListener(v -> { removedTab = removed; picked.clear(); fill(); });
            seg.addView(t, new LinearLayout.LayoutParams(0, dp(40), 1f));
        }
        chips.removeAllViews();
        for (String f : new String[]{"", Debloat.SAFE, Debloat.ADVANCED, Debloat.PROTECTED}) {
            boolean on = f.equals(filter);
            int col = f.isEmpty() ? UiHelper.COL_PRIMARY : tierColor(f);
            chips.addView(Tabs.smallButton(a, f.isEmpty() ? s(R.string.debloat_all) : s(tierName(f)), on ? col : UiHelper.COL_MUTED, false,
                v -> { filter = f; fill(); }));
        }

        list.removeAllViews();
        if (loading) { updateFab(); return; }
        int shown = 0;
        for (Debloat.Pkg p : pkgs) {
            if (!listed(p) || !filter.isEmpty() && !p.tier.equals(filter)) continue;
            if (!query.isEmpty() && !(p.name + " " + p.pkg).toLowerCase(Locale.ROOT).contains(query)) continue;
            list.addView(row(p));
            shown++;
        }
        if (shown == 0) {
            TextView e = UiHelper.text(a, s(!known && !own ? R.string.adb_title_off
                : removedTab ? R.string.debloat_none_removed : R.string.debloat_none_here), 13.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
            e.setGravity(Gravity.CENTER);
            e.setPadding(dp(8), dp(36), dp(8), dp(36));
            list.addView(e);
        }
        updateFab();
    }

    static int tierColor(String tier) {
        return Debloat.SAFE.equals(tier) ? UiHelper.COL_TEAL : Debloat.ADVANCED.equals(tier) ? UiHelper.COL_WARN : UiHelper.COL_ERROR;
    }

    private static int tierName(String tier) {
        return Debloat.SAFE.equals(tier) ? R.string.debloat_safe : Debloat.ADVANCED.equals(tier) ? R.string.debloat_advanced : R.string.debloat_protected;
    }

    private View row(Debloat.Pkg p) {
        boolean on = picked.contains(p.pkg), locked = locked(p);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), dp(12), dp(12), dp(12));
        r.setBackground(UiHelper.ripple(a, on ? UiHelper.glassTint(a, 20, UiHelper.COL_PRIMARY) : UiHelper.glass(a, 20), 20));
        r.setLayoutParams(UiHelper.matchWrap(a, 8));

        ImageView ic = new ImageView(a);
        ic.setTag(p.pkg);
        setIcon(ic, icons.get(p.pkg));
        if (gone(p)) ic.setAlpha(0.5f);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(44), dp(44));
        ip.rightMargin = dp(12);
        r.addView(ic, ip);

        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView n = UiHelper.text(a, p.name, 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(n);
        TextView id = UiHelper.text(a, p.pkg, 11, UiHelper.COL_DIM, Typeface.MONOSPACE);
        id.setSingleLine(true);
        id.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        mid.addView(id);
        TextView note = UiHelper.text(a, locked ? s(p.lock) : p.note, 12.5f, locked ? UiHelper.COL_WARN : UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        note.setPadding(0, dp(4), 0, dp(6));
        mid.addView(note);
        LinearLayout badges = new LinearLayout(a);
        badges.addView(badge(s(tierName(p.tier)), tierColor(p.tier)));
        if (gone(p)) badges.addView(badge(s(p.state == Debloat.REMOVED ? R.string.debloat_state_removed : R.string.debloat_state_disabled), UiHelper.COL_MUTED));
        else if (known && !p.system) badges.addView(badge(s(R.string.debloat_only_off), UiHelper.COL_MUTED));
        mid.addView(badges);
        r.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout tick = new FrameLayout(a);
        if (locked) {
            tick.addView(UiHelper.icon(a, R.drawable.ui_lock, UiHelper.COL_WARN, 18), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        } else {
            tick.setBackground(on ? UiHelper.gradientBg(a, 8, UiHelper.COL_FILL, UiHelper.COL_FILL_2) : UiHelper.pillBg(a, 0, UiHelper.COL_DIM, 8));
            if (on) tick.addView(UiHelper.icon(a, R.drawable.ui_check, UiHelper.COL_ON_PRIMARY, 16), new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(dp(26), dp(26));
        tp.leftMargin = dp(10);
        r.addView(tick, tp);
        r.setSelected(on);
        r.setOnClickListener(v -> tap(p));
        return r;
    }

    private View badge(String label, int color) {
        TextView t = Tabs.chip(a, label, color);
        t.setTextSize(10.5f);
        t.setPadding(dp(8), dp(3), dp(8), dp(3));
        return t;
    }

    private void tap(Debloat.Pkg p) {
        if (locked(p)) {
            Toast.makeText(a, s(p.lock), Toast.LENGTH_SHORT).show();
        } else if (!removedTab && Debloat.isProtected(p)) {
            recheck(() -> {   // one at a time, with its own warning
                for (Debloat.Pkg now : pkgs) if (now.pkg.equals(p.pkg) && Debloat.canDisable(now)) tools.confirmProtected(now, this::open);
            });
        } else {
            if (!picked.remove(p.pkg)) picked.add(p.pkg);
            fill();
        }
    }

    private void setIcon(ImageView v, Drawable d) {
        if (d != null) {
            v.setPadding(0, 0, 0, 0);
            v.setBackground(null);
            v.setImageDrawable(d);
            return;
        }
        Drawable grid = a.getDrawable(R.drawable.ui_grid).mutate();
        grid.setTint(UiHelper.COL_DIM);
        v.setBackground(UiHelper.pillBg(a, UiHelper.alpha(UiHelper.COL_MUTED, 0.12f), 0, 14));
        v.setPadding(dp(12), dp(12), dp(12), dp(12));
        v.setImageDrawable(grid);
    }

    private void loadIcons() {
        List<Debloat.Pkg> todo = new ArrayList<>(pkgs);
        PackageManager pm = a.getPackageManager();
        new Thread(() -> {
            Map<String, Drawable> got = new HashMap<>();
            for (Debloat.Pkg p : todo) {
                try {
                    got.put(p.pkg, pm.getApplicationInfo(p.pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).loadIcon(pm));
                } catch (Exception | OutOfMemoryError notHere) {
                    // keeps the plain icon
                }
            }
            a.runOnUiThread(() -> {
                icons.putAll(got);
                for (Map.Entry<String, Drawable> e : got.entrySet()) {
                    ImageView v = list.findViewWithTag(e.getKey());
                    if (v != null) setIcon(v, e.getValue());
                }
            });
        }, "debloat-icons").start();
    }

    // ---------------------------------------------------------------- floating button

    private void addFab() {
        if (fabHolder != null) return;
        fab = UiHelper.text(a, "", 15, 0xFFFFFFFF, UiHelper.TF_BOLD);
        fab.setGravity(Gravity.CENTER);
        fab.setPadding(dp(22), 0, dp(24), 0);
        fab.setCompoundDrawablePadding(dp(8));
        fab.setElevation(dp(8));
        fab.setOnClickListener(v -> recheck(this::confirm));
        Motion.pressable(fab);
        fabHolder = new FrameLayout(a);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(54), Gravity.BOTTOM | Gravity.END);
        android.view.WindowInsets in = a.getWindow().getDecorView().getRootWindowInsets();
        lp.setMargins(0, 0, dp(18), dp(66 + 12 + 24) + (in == null ? 0 : in.getStableInsetBottom()));   // above the glass bar
        fabHolder.addView(fab, lp);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(fabHolder, new FrameLayout.LayoutParams(-1, -1));
        updateFab();
    }

    private void removeFab() {
        View old = fabHolder;
        if (old != null) {   // not now: the window may be going away, and its views are being walked
            old.setVisibility(View.GONE);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (old.getParent() != null) ((ViewGroup) old.getParent()).removeView(old);
            });
        }
        fabHolder = null;
        fab = null;
    }

    private void updateFab() {
        if (fab == null) return;
        fab.setVisibility(picked.isEmpty() || page != null && !page.isTop() ? View.GONE : View.VISIBLE);
        fab.setText(s(removedTab ? R.string.debloat_restore : known ? R.string.debloat_remove : R.string.debloat_disable) + " (" + picked.size() + ")");
        fab.setBackground(UiHelper.ripple(a, removedTab ? UiHelper.gradientBg(a, 20, 0xFF0F766E, 0xFF0D9488) : UiHelper.gradientBg(a, 20, 0xFFB91C1C, 0xFFDC2626), 20));
        Drawable d = a.getDrawable(removedTab ? R.drawable.ui_refresh : R.drawable.ui_trash).mutate();
        d.setTint(0xFFFFFFFF);
        d.setBounds(0, 0, dp(18), dp(18));
        fab.setCompoundDrawablesRelative(d, null, null, null);
    }

    private List<Debloat.Pkg> selection() {
        List<Debloat.Pkg> out = new ArrayList<>();
        for (Debloat.Pkg p : pkgs) if (picked.contains(p.pkg) && (removedTab || Debloat.canDisable(p) && !Debloat.isProtected(p))) out.add(p);
        return out;
    }

    /** What is in use can change while the page is open, so the phone is read again before anything is switched off. */
    private void recheck(Runnable then) {
        load(ok -> {
            fill();
            if (ok || !Shell.ready(a)) then.run();
            else Toast.makeText(a, s(R.string.adb_failed, "pm list packages"), Toast.LENGTH_LONG).show();   // locks unknown: don't guess
        });
    }

    /** One command for everything ticked. Apps that couldn't be brought back are only ever disabled. */
    static String command(List<Debloat.Pkg> sel, boolean remove) {
        StringBuilder sb = new StringBuilder();
        for (Debloat.Pkg p : sel) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(gone(p) ? Debloat.restoreCmd(p.pkg) : remove && Debloat.canUninstall(p) ? Debloat.uninstallCmd(p.pkg) : Debloat.disableCmd(p.pkg));
        }
        return sb.toString();
    }

    static String restoreCommand(List<Debloat.Pkg> sel) {
        List<String> out = new ArrayList<>();
        for (Debloat.Pkg p : sel) out.add(Debloat.restoreCmd(p.pkg));
        return TextUtils.join("; ", out);
    }

    private void confirm() {
        List<Debloat.Pkg> sel = selection();
        if (sel.isEmpty()) return;
        if (removedTab) { run(sel, true, s(R.string.debloat_restore)); return; }
        final Dialog[] h = new Dialog[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, s(known ? R.string.debloat_remove : R.string.debloat_disable) + " (" + sel.size() + ")", 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        LinearLayout names = new LinearLayout(a);
        names.setOrientation(LinearLayout.VERTICAL);
        boolean any = false;
        for (Debloat.Pkg p : sel) {
            boolean un = Debloat.canUninstall(p);
            any |= un;
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(7), 0, dp(7));
            LinearLayout t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.addView(UiHelper.text(a, p.name, 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM));
            t.addView(UiHelper.text(a, p.note, 12, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.addView(badge(s(un ? R.string.debloat_remove : R.string.debloat_disable), un ? UiHelper.COL_ERROR : UiHelper.COL_WARN));
            names.addView(r);
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.addView(names);
        int max = dp(300);
        names.measure(View.MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().widthPixels - dp(48), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        LinearLayout.LayoutParams sp = UiHelper.matchWrap(a, 10);
        if (names.getMeasuredHeight() > max) sp.height = max;
        c.addView(sv, sp);
        TextView back = UiHelper.text(a, s(R.string.debloat_reversible), 12.5f, UiHelper.COL_TEAL, UiHelper.TF_REGULAR);
        back.setPadding(0, dp(10), 0, dp(4));
        c.addView(back);
        if (any) {
            TextView go = UiHelper.button(a, s(R.string.debloat_remove), R.drawable.ui_trash, true, v -> { h[0].dismiss(); run(sel, true, s(R.string.debloat_remove)); });
            ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = dp(12);
            c.addView(go);
        }
        TextView off = UiHelper.button(a, s(any ? R.string.debloat_disable_only : R.string.debloat_disable), 0, !any, v -> { h[0].dismiss(); run(sel, false, s(R.string.debloat_disable)); });
        ((LinearLayout.LayoutParams) off.getLayoutParams()).topMargin = dp(8);
        c.addView(off);
        TextView cancel = UiHelper.button(a, s(R.string.dlg_cancel), 0, false, v -> h[0].dismiss());
        ((LinearLayout.LayoutParams) cancel.getLayoutParams()).topMargin = dp(8);
        c.addView(cancel);
        h[0] = UiHelper.sheet(a, c);
        h[0].show();
    }

    /** Runs it, reads the phone again, and names whatever didn't change: the exit code only covers the last app. */
    private void run(List<Debloat.Pkg> sel, boolean remove, String title) {
        boolean live = Shell.ready(a), restoring = removedTab;
        if (live && !known) { recheck(this::confirm); return; }   // Shizuku connected while the question was open
        tools.runOrCopy(title + " (" + sel.size() + ")", restoring ? restoreCommand(sel) : command(sel, remove), false, r -> {
            picked.clear();
            load(ok -> {
                fill();
                if (!live || !ok) return;
                List<String> same = new ArrayList<>();
                for (Debloat.Pkg was : sel) for (Debloat.Pkg p : pkgs) if (p.pkg.equals(was.pkg) && gone(p) == restoring) same.add(p.name);
                if (!same.isEmpty()) Toast.makeText(a, s(R.string.debloat_unchanged, TextUtils.join(", ", same)), Toast.LENGTH_LONG).show();
            });
        });
    }
}
