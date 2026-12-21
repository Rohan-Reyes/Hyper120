package com.custom.game120hz;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tools tab: hidden HyperOS settings, the Canta-style debloater, one-tap ADB tweaks and feature
 * flags, and the full Device Check. Shell actions run through Shizuku; without it every action
 * shows the exact "adb shell" command to copy instead of failing silently.
 */
final class ToolsTab {
    static final int REQ_DEBLOAT_EXPORT = 51, REQ_DEBLOAT_IMPORT = 52;

    private final Activity a;
    private LinearLayout root;
    private LinearLayout shellCard;
    private LinearLayout checkSlot;
    private List<Debloat.Pkg> lastDebloat;
    private final Runnable onShell = this::bindShellCard;

    ToolsTab(Activity a) { this.a = a; }

    private int dp(float v) { return UiHelper.dp(a, v); }
    private String s(int id, Object... args) { return args.length == 0 ? a.getString(id) : a.getString(id, args); }

    View build() {
        Shell.init(a);
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(Tabs.pageTitle(a, s(R.string.tab_tools), null));

        shellCard = UiHelper.card(a);
        root.addView(shellCard);
        bindShellCard();
        Shell.addListener(onShell);

        int hiddenCount = 0;
        for (Catalog.Setting st : Catalog.hiddenSettings(a)) if (st.available()) hiddenCount++;
        View hidden = Tabs.tile(a, R.drawable.ui_eye, UiHelper.COL_PRIMARY, s(R.string.tools_hidden_short),
            s(R.string.tools_n_shortcuts, hiddenCount), v -> showHidden());
        View debloat = Tabs.tile(a, R.drawable.ui_trash, UiHelper.COL_ERROR, s(R.string.debloat_title),
            s(R.string.tools_debloat_value), v -> showDebloater(Debloat.SAFE));
        View tweaks = Tabs.tile(a, R.drawable.ui_terminal, UiHelper.COL_TEAL, s(R.string.tools_adb_short),
            s(R.string.tools_tweaks_value), v -> {
                LinearLayout box = new LinearLayout(a);
                box.setOrientation(LinearLayout.VERTICAL);
                buildTweaks(box);
                Tabs.sheet(a, s(R.string.tools_sec_adb), box);
            });
        View flags = Tabs.tile(a, R.drawable.ui_layers, 0xFFA78BFA, s(R.string.flags_title),
            s(R.string.tools_flags_value), v -> showFlags());
        View explorer = Tabs.tile(a, R.drawable.ui_search, UiHelper.COL_ACCENT_2, s(R.string.explorer_title_short),
            s(R.string.tools_explorer_value), v -> showExplorer());
        View check = Tabs.tile(a, R.drawable.ui_activity, UiHelper.COL_WARN, s(R.string.tools_sec_check),
            s(R.string.tools_check_value), v -> showCheckSheet());
        root.addView(Tabs.grid(a, 2, hidden, debloat, tweaks, flags, explorer, check));
        return root;
    }

    void showHidden() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        buildHidden(box);
        Tabs.sheet(a, s(R.string.tools_sec_hidden), box);
    }

    void destroy() { Shell.removeListener(onShell); }

    // ---------------------------------------------------------------- Shizuku status

    private void bindShellCard() {
        if (shellCard == null) return;
        shellCard.removeAllViews();
        int st = Shell.state(a);
        boolean ok = st == Shell.READY;
        int color = ok ? UiHelper.COL_TEAL : UiHelper.COL_WARN;
        shellCard.setBackground(UiHelper.glassTint(a, 24, color));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(UiHelper.iconBadge(a, R.drawable.ui_plug, color));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(a, ok ? s(R.string.adb_connected_mode, Shell.mode()) : s(R.string.adb_title_off), 15.5f,
            UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView sub = UiHelper.text(a, s(ok ? R.string.adb_sub_on : st == Shell.NO_PERMISSION ? R.string.adb_sub_perm
            : st == Shell.NOT_RUNNING ? R.string.adb_sub_start : R.string.adb_sub_install), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        sub.setPadding(0, dp(4), 0, 0);
        sub.setLineSpacing(dp(2), 1f);
        col.addView(sub);
        head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        shellCard.addView(head);
        if (ok) return;
        LinearLayout actions = new LinearLayout(a);
        actions.setPadding(dp(54), dp(12), 0, 0);
        if (st == Shell.NO_PERMISSION) {
            actions.addView(Tabs.smallButton(a, s(R.string.adb_grant), UiHelper.COL_PRIMARY, true, v -> Shell.requestPermission()));
        } else if (st == Shell.NOT_RUNNING) {
            actions.addView(Tabs.smallButton(a, s(R.string.adb_open_shizuku), UiHelper.COL_PRIMARY, true, v -> openShizuku(a)));
        } else {
            actions.addView(Tabs.smallButton(a, s(R.string.adb_get_shizuku), UiHelper.COL_PRIMARY, true,
                v -> UiHelper.openUrl(a, Shell.SHIZUKU_URL)));
        }
        actions.addView(Tabs.smallButton(a, s(R.string.adb_how), UiHelper.COL_MUTED, false, v -> showShizukuSetup(a)));
        shellCard.addView(actions);
    }

    static void openShizuku(Activity a) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(Shell.SHIZUKU_PKG);
        if (i != null) a.startActivity(i);
        else UiHelper.openUrl(a, Shell.SHIZUKU_URL);
    }

    /** Step-by-step: install Shizuku, start it with Wireless debugging, allow Hyper120. */
    static void showShizukuSetup(Activity a) {
        final Subpages.Handle[] h = new Subpages.Handle[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, a.getString(R.string.adb_setup_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(a, a.getString(R.string.adb_setup_body), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        b.setLineSpacing(UiHelper.dp(a, 3), 1f);
        b.setPadding(0, UiHelper.dp(a, 8), 0, UiHelper.dp(a, 6));
        c.addView(b);
        int[] steps = {R.string.adb_step1, R.string.adb_step2, R.string.adb_step3, R.string.adb_step4, R.string.adb_step5};
        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = new LinearLayout(a);
            row.setPadding(0, UiHelper.dp(a, 10), 0, 0);
            TextView n = UiHelper.text(a, String.valueOf(i + 1), 11, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
            n.setGravity(Gravity.CENTER);
            n.setBackground(UiHelper.pillBg(a, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.15f), 0, 99));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(UiHelper.dp(a, 22), UiHelper.dp(a, 22));
            np.rightMargin = UiHelper.dp(a, 10);
            row.addView(n, np);
            TextView t = UiHelper.text(a, a.getString(steps[i]), 13.5f, UiHelper.COL_TEXT, UiHelper.TF_REGULAR);
            t.setLineSpacing(UiHelper.dp(a, 3), 1f);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            c.addView(row);
        }
        TextView pc = UiHelper.text(a, a.getString(R.string.adb_pc_cmd), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        pc.setPadding(0, UiHelper.dp(a, 14), 0, UiHelper.dp(a, 6));
        c.addView(pc);
        String startCmd = "adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh";
        c.addView(codeBlock(a, startCmd));
        TextView get = UiHelper.button(a, a.getString(Shell.installed(a) ? R.string.adb_open_shizuku : R.string.adb_get_shizuku),
            R.drawable.ui_plug, true, v -> { h[0].dismiss(); openShizuku(a); });
        ((LinearLayout.LayoutParams) get.getLayoutParams()).topMargin = UiHelper.dp(a, 16);
        c.addView(get);
        TextView dev = UiHelper.button(a, a.getString(R.string.adb_open_dev), R.drawable.ui_code, false, v -> {
            try { a.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
            catch (Exception e) { a.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
        });
        ((LinearLayout.LayoutParams) dev.getLayoutParams()).topMargin = UiHelper.dp(a, 8);
        c.addView(dev);
        TextView guide = UiHelper.button(a, a.getString(R.string.adb_full_guide), 0, false,
            v -> UiHelper.openUrl(a, Shell.SHIZUKU_GUIDE_URL));
        ((LinearLayout.LayoutParams) guide.getLayoutParams()).topMargin = UiHelper.dp(a, 8);
        c.addView(guide);
        h[0] = Subpages.page(a, c);
        h[0].show();
    }

    static View codeBlock(Activity a, String cmd) {
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(UiHelper.pillBg(a, UiHelper.COL_LOG_BG, UiHelper.COL_OUTLINE, 14));
        box.setPadding(UiHelper.dp(a, 12), UiHelper.dp(a, 10), UiHelper.dp(a, 6), UiHelper.dp(a, 10));
        TextView t = UiHelper.text(a, cmd, 11.5f, 0xFF9FE7C8, Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setLineSpacing(UiHelper.dp(a, 2), 1f);
        box.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView copy = UiHelper.icon(a, R.drawable.ui_copy, 0xFFB6C2D4, 18);
        copy.setLayoutParams(new LinearLayout.LayoutParams(UiHelper.dp(a, 40), UiHelper.dp(a, 40)));
        copy.setPadding(UiHelper.dp(a, 11), UiHelper.dp(a, 11), UiHelper.dp(a, 11), UiHelper.dp(a, 11));
        copy.setBackground(UiHelper.ripple(a, null, 99));
        copy.setContentDescription(a.getString(R.string.adb_copy));
        copy.setOnClickListener(v -> Tabs.copy(a, cmd));
        box.addView(copy);
        return box;
    }

    /** Runs through Shizuku, or shows the command to copy (and how to connect) when it isn't ready. */
    void runOrCopy(String title, String cmd, boolean showOutput, Shell.Callback done) {
        if (!Shell.ready(a)) {
            showCopySheet(a, title, cmd);
            return;
        }
        Subpages.Handle[] progress = new Subpages.Handle[1];
        TextView out = null;
        if (showOutput) {
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            c.addView(UiHelper.text(a, title, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
            TextView o = UiHelper.text(a, s(R.string.adb_running), 11.5f, 0xFF9FB3C8, Typeface.MONOSPACE);
            o.setTextIsSelectable(true);
            o.setLineSpacing(dp(3), 1f);
            o.setBackground(UiHelper.pillBg(a, UiHelper.COL_LOG_BG, UiHelper.COL_OUTLINE, 14));
            o.setPadding(dp(12), dp(12), dp(12), dp(12));
            c.addView(o, UiHelper.matchWrap(a, 12));
            TextView close = UiHelper.button(a, s(R.string.dlg_close), 0, false, v -> progress[0].dismiss());
            ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(14);
            c.addView(close);
            progress[0] = Subpages.page(a, c);
            progress[0].show();
            out = o;
        }
        TextView outView = out;
        Shell.exec(a, cmd, r -> {
            if (outView != null) {
                String text = r.out.trim();
                outView.setText((text.isEmpty() ? (r.ok() ? s(R.string.adb_done_empty) : "") : text)
                    + (r.ok() ? "" : "\n\nexit " + r.code));
            } else {
                Toast.makeText(a, r.ok() ? s(R.string.adb_done, title) : s(R.string.adb_failed, r.out.trim()),
                    Toast.LENGTH_LONG).show();
            }
            if (done != null) done.done(r);
        });
    }

    static void showCopySheet(Activity a, String title, String cmd) {
        final Dialog[] h = new Dialog[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, title, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(a, a.getString(R.string.adb_copy_body), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        b.setLineSpacing(UiHelper.dp(a, 3), 1f);
        b.setPadding(0, UiHelper.dp(a, 8), 0, UiHelper.dp(a, 12));
        c.addView(b);
        c.addView(codeBlock(a, Shell.adb(cmd)));
        TextView copy = UiHelper.button(a, a.getString(R.string.adb_copy), R.drawable.ui_copy, true, v -> Tabs.copy(a, Shell.adb(cmd)));
        ((LinearLayout.LayoutParams) copy.getLayoutParams()).topMargin = UiHelper.dp(a, 14);
        c.addView(copy);
        TextView setup = UiHelper.button(a, a.getString(R.string.adb_how), R.drawable.ui_plug, false, v -> {
            h[0].dismiss();
            showShizukuSetup(a);
        });
        ((LinearLayout.LayoutParams) setup.getLayoutParams()).topMargin = UiHelper.dp(a, 8);
        c.addView(setup);
        h[0] = UiHelper.sheet(a, c);
        h[0].show();
    }

    // ---------------------------------------------------------------- hidden settings

    private static int iconFor(String name) {
        switch (name) {
            case "battery": return R.drawable.ui_battery;
            case "zap": return R.drawable.ui_zap;
            case "gamepad": return R.drawable.ui_gamepad;
            case "display": return R.drawable.ui_display;
            case "code": return R.drawable.ui_code;
            case "cpu": return R.drawable.ui_cpu;
            case "sun": return R.drawable.ui_sun;
            case "activity": return R.drawable.ui_activity;
            case "shield": return R.drawable.ui_shield;
            case "info": return R.drawable.ui_info;
            case "grid": return R.drawable.ui_grid;
            case "layers": return R.drawable.ui_layers;
            case "lock": return R.drawable.ui_lock;
            case "terminal": return R.drawable.ui_terminal;
            default: return R.drawable.ui_settings;
        }
    }

    /** Hidden settings as a 2-column grid of cards with the target app's real icon and a heart to favourite. */
    private void buildHidden(LinearLayout root) {
        List<Catalog.Setting> all = Catalog.hiddenSettings(a);
        android.content.SharedPreferences fp = a.getSharedPreferences("hyper120_hidden", Activity.MODE_PRIVATE);
        java.util.Set<String> favs = fp.getStringSet("favs", new java.util.HashSet<>());
        Map<String, List<Catalog.Setting>> groups = new LinkedHashMap<>();
        groups.put("fav", new ArrayList<>());
        int hidden = 0;
        for (Catalog.Setting st : all) {
            if (!st.available()) { hidden++; continue; }
            if (favs.contains(st.key)) groups.get("fav").add(st);
            List<Catalog.Setting> g = groups.get(st.section);
            if (g == null) groups.put(st.section, g = new ArrayList<>());
            g.add(st);
        }
        String[] keys = {"fav", "display", "gaming", "system", "radio", "hardware"};
        int[] names = {R.string.hidden_favs, R.string.hidden_display, R.string.hidden_gaming, R.string.hidden_system,
            R.string.hidden_radio, R.string.hidden_hardware};
        Runnable rebuild = () -> { root.removeAllViews(); buildHidden(root); };
        for (int i = 0; i < keys.length; i++) {
            List<Catalog.Setting> g = groups.get(keys[i]);
            if (g == null || g.isEmpty()) continue;
            TextView sec = Tabs.section(a, s(names[i]));
            if (root.getChildCount() == 0) sec.setPadding(sec.getPaddingLeft(), dp(4), 0, 0);
            root.addView(sec);
            View[] cards = new View[g.size()];
            for (int k = 0; k < g.size(); k++) cards[k] = settingCard(g.get(k), favs.contains(g.get(k).key), fp, rebuild);
            root.addView(Tabs.grid(a, 2, cards));
        }
        if (hidden > 0) {
            TextView n = UiHelper.text(a, s(R.string.hidden_unsupported, hidden), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
            n.setPadding(dp(6), dp(14), dp(6), 0);
            root.addView(n);
        }
    }

    private View settingCard(Catalog.Setting st, boolean fav, android.content.SharedPreferences fp, Runnable rebuild) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(8), dp(14));
        c.setBackground(UiHelper.ripple(a, UiHelper.glass(a, 22), 22));
        c.setMinimumHeight(dp(112));
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(a);
        android.graphics.drawable.Drawable d = null;
        try {
            android.content.pm.PackageManager pm = a.getPackageManager();
            Intent probe = st.intent != null ? st.intent : new Intent(Intent.ACTION_DIAL);
            android.content.pm.ResolveInfo ri = pm.resolveActivity(probe, 0);
            if (ri != null) d = ri.loadIcon(pm);
        } catch (Exception ignored) {
        }
        if (d != null) ic.setImageDrawable(d);
        else { ic.setImageResource(iconFor(st.icon)); ic.setImageTintList(android.content.res.ColorStateList.valueOf(UiHelper.COL_PRIMARY)); }
        top.addView(ic, new LinearLayout.LayoutParams(dp(34), dp(34)));
        top.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView heart = UiHelper.text(a, fav ? "\u2665" : "\u2661", 20, fav ? 0xFFF472B6 : UiHelper.COL_DIM, UiHelper.TF_BOLD);
        heart.setGravity(Gravity.CENTER);
        heart.setContentDescription(s(R.string.explorer_fav));
        heart.setOnClickListener(v -> {
            java.util.Set<String> n = new java.util.HashSet<>(fp.getStringSet("favs", new java.util.HashSet<>()));
            if (!n.remove(st.key)) n.add(st.key);
            fp.edit().putStringSet("favs", n).apply();
            Motion.tick(v);
            rebuild.run();
        });
        top.addView(heart, new LinearLayout.LayoutParams(dp(40), dp(40)));
        c.addView(top);
        TextView t = UiHelper.text(a, st.title, 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, dp(10), 0, 0);
        c.addView(t);
        if (st.intent == null && st.dial != null) {
            TextView tag = UiHelper.text(a, s(R.string.hidden_dialer), 11, UiHelper.COL_DIM, UiHelper.TF_MEDIUM);
            tag.setPadding(0, dp(4), 0, 0);
            c.addView(tag);
        }
        c.setOnClickListener(v -> { if (!Catalog.open(a, st)) Toast.makeText(a, s(R.string.hidden_blocked), Toast.LENGTH_LONG).show(); });
        c.setOnLongClickListener(v -> { Toast.makeText(a, st.desc, Toast.LENGTH_LONG).show(); return true; });
        Motion.pressable(c, 0.96f);
        return c;
    }

    private void showExplorer() {
        final Subpages.Handle[] h = new Subpages.Handle[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, s(R.string.explorer_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(a, s(R.string.explorer_body), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        b.setPadding(0, dp(6), 0, dp(10));
        b.setLineSpacing(dp(2), 1f);
        c.addView(b);
        EditText q = new EditText(a);
        q.setHint(s(R.string.search_hint));
        q.setHintTextColor(UiHelper.COL_DIM);
        q.setTextColor(UiHelper.COL_TEXT);
        q.setSingleLine(true);
        q.setBackground(UiHelper.glass(a, 16));
        q.setPadding(dp(14), dp(10), dp(14), dp(10));
        c.addView(q, UiHelper.matchWrap(a, 0));
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        c.addView(list, UiHelper.matchWrap(a, 8));
        List<ActivityInfo> acts = Catalog.exportedActivities(a);
        android.content.SharedPreferences fp = a.getSharedPreferences("hyper120_explorer", Activity.MODE_PRIVATE);
        final Runnable[] fillRef = new Runnable[1];
        Runnable fill = () -> {
            list.removeAllViews();
            java.util.Set<String> favs = fp.getStringSet("favs", new java.util.HashSet<>());
            String f = q.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<ActivityInfo> sorted = new ArrayList<>(acts);
            java.util.Collections.sort(sorted, (x, y) -> {   // favourites first
                boolean fx = favs.contains(x.packageName + "/" + x.name), fy = favs.contains(y.packageName + "/" + y.name);
                return fx == fy ? 0 : fx ? -1 : 1;
            });
            int shown = 0;
            for (ActivityInfo ai : sorted) {
                String comp = ai.packageName + "/" + ai.name;
                String name = ai.name.startsWith(ai.packageName) ? ai.name.substring(ai.packageName.length()) : ai.name;
                if (!f.isEmpty() && !ai.name.toLowerCase(Locale.ROOT).contains(f)) continue;
                if (shown++ >= 80) break;
                boolean fav = favs.contains(comp);
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(8), 0, dp(8));
                row.setBackground(UiHelper.ripple(a, null, 10));
                LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView t = UiHelper.text(a, name, 13.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
                col.addView(t);
                TextView p = UiHelper.text(a, ai.packageName, 11.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
                p.setPadding(0, dp(3), 0, 0);
                col.addView(p);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                ImageView star = UiHelper.icon(a, R.drawable.ui_star, fav ? UiHelper.COL_WARN : UiHelper.COL_DIM, 18);
                star.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
                star.setPadding(dp(12), dp(12), dp(12), dp(12));
                star.setBackground(UiHelper.ripple(a, null, 99));
                star.setContentDescription(s(R.string.explorer_fav));
                star.setOnClickListener(v -> {
                    java.util.Set<String> n = new java.util.HashSet<>(fp.getStringSet("favs", new java.util.HashSet<>()));
                    if (!n.remove(comp)) n.add(comp);
                    fp.edit().putStringSet("favs", n).apply();
                    Motion.tick(v);
                    fillRef[0].run();
                });
                row.addView(star);
                row.setOnClickListener(v -> {
                    if (!Catalog.launch(a, ai)) Toast.makeText(a, s(R.string.hidden_blocked), Toast.LENGTH_SHORT).show();
                });
                row.setOnLongClickListener(v -> {
                    new android.app.AlertDialog.Builder(a, UiHelper.LIGHT ? android.R.style.Theme_Material_Light_Dialog_Alert
                        : android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle(name)
                        .setItems(new String[]{s(R.string.explorer_pin), s(R.string.adb_copy)}, (d, which) -> {
                            if (which == 0) pinActivity(ai, name);
                            else Tabs.copy(a, comp);
                        }).show();
                    return true;
                });
                list.addView(row);
            }
            if (shown == 0) {
                TextView e = UiHelper.text(a, s(R.string.no_match), 13, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
                e.setPadding(dp(4), dp(14), 0, dp(14));
                list.addView(e);
            }
        };
        fillRef[0] = fill;
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int i, int j, int k) {}
            @Override public void onTextChanged(CharSequence x, int i, int j, int k) { fill.run(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        fill.run();
        h[0] = Subpages.page(a, c);
        h[0].show();
    }

    /** Pins an exported system screen to the home screen (HyperOS asks for "Home screen shortcuts" first). */
    private void pinActivity(ActivityInfo ai, String name) {
        if (!Hyper120Widget.isMiuiShortcutAllowed(a)) {
            Hyper120Widget.openMiuiPermissions(a);
            Toast.makeText(a, s(R.string.widget_perm_title), Toast.LENGTH_LONG).show();
            return;
        }
        android.content.pm.ShortcutManager sm = a.getSystemService(android.content.pm.ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(a, s(R.string.widget_pin_manual), Toast.LENGTH_LONG).show();
            return;
        }
        String label = name.replaceFirst("^[.]", "");
        int dot = label.lastIndexOf('.');
        if (dot >= 0) label = label.substring(dot + 1);
        label = label.replace("Activity", "").replace("$", " ");
        if (label.isEmpty()) label = name;
        Intent in = new Intent(Intent.ACTION_MAIN).setComponent(new android.content.ComponentName(ai.packageName, ai.name))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.content.pm.ShortcutInfo info = new android.content.pm.ShortcutInfo.Builder(a, "x_" + Integer.toHexString((ai.packageName + ai.name).hashCode()))
            .setShortLabel(label.length() > 24 ? label.substring(0, 24) : label)
            .setLongLabel(ai.packageName + "/" + name)
            .setIcon(android.graphics.drawable.Icon.createWithResource(a, R.mipmap.ic_launcher))
            .setIntent(in)
            .build();
        try {
            sm.requestPinShortcut(info, null);
        } catch (Exception e) {
            Toast.makeText(a, s(R.string.widget_pin_manual), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- debloater

    private void showDebloater(String tab) {
        List<Debloat.Pkg> pkgs = Debloat.catalog(a);
        if (!Shell.ready(a)) {
            renderDebloater(pkgs, tab, false);
            return;
        }
        Shell.exec(a, Debloat.STATUS_CMD, r -> {
            if (r.ok()) Debloat.applyStatus(pkgs, r.out);
            lastDebloat = pkgs;
            renderDebloater(pkgs, tab, r.ok());
        });
    }

    private void renderDebloater(List<Debloat.Pkg> pkgs, String tab, boolean haveStatus) {
        final Subpages.Handle[] h = new Subpages.Handle[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, s(R.string.debloat_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(a, s(haveStatus ? R.string.debloat_body : R.string.debloat_body_noadb), 12.5f,
            haveStatus ? UiHelper.COL_MUTED : UiHelper.COL_WARN, UiHelper.TF_REGULAR);
        b.setLineSpacing(dp(3), 1f);
        b.setPadding(0, dp(6), 0, dp(12));
        c.addView(b);

        String[] tabs = {Debloat.SAFE, Debloat.ADVANCED, Debloat.PROTECTED, "removed"};
        int[] names = {R.string.debloat_safe, R.string.debloat_advanced, R.string.debloat_protected, R.string.debloat_removed};
        LinearLayout seg = new LinearLayout(a);
        seg.setBackground(UiHelper.pillBg(a, UiHelper.alpha(0xFF000000, UiHelper.LIGHT ? 0.05f : 0.28f), UiHelper.COL_OUTLINE, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < tabs.length; i++) {
            final String t = tabs[i];
            boolean on = t.equals(tab);
            TextView o = UiHelper.text(a, s(names[i]), 12, on ? UiHelper.COL_ON_PRIMARY : UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            o.setGravity(Gravity.CENTER);
            o.setSingleLine(true);
            o.setBackground(on ? UiHelper.gradientBg(a, 12, UiHelper.COL_PRIMARY, UiHelper.COL_ACCENT_2) : UiHelper.ripple(a, null, 12));
            o.setOnClickListener(v -> { h[0].dismiss(); renderDebloater(pkgs, t, haveStatus); });
            seg.addView(o, new LinearLayout.LayoutParams(0, dp(36), 1f));
        }
        c.addView(seg, UiHelper.matchWrap(a, 0));

        LinearLayout list = UiHelper.card(a);
        list.setPadding(dp(12), dp(2), dp(12), dp(2));
        int shown = 0;
        for (Debloat.Pkg p : pkgs) {
            boolean removedTab = "removed".equals(tab);
            if (removedTab ? (p.state != Debloat.DISABLED && p.state != Debloat.REMOVED) : !p.tier.equals(tab)) continue;
            if (haveStatus && p.state == Debloat.ABSENT) continue;
            if (shown++ > 0) list.addView(UiHelper.divider(a, 0));
            list.addView(debloatRow(p, h));
        }
        if (shown == 0) {
            TextView e = UiHelper.text(a, s("removed".equals(tab) ? R.string.debloat_none_removed : R.string.debloat_none_here),
                13, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
            e.setPadding(dp(6), dp(16), dp(6), dp(16));
            list.addView(e);
        }
        c.addView(list);

        if (haveStatus) {
            LinearLayout io = new LinearLayout(a);
            io.setPadding(0, dp(12), 0, 0);
            boolean open = !Plus.STORE || Perks.hasGold(a);   // free in the open-source build
            String lock = open ? "" : "\uD83D\uDD12 ";
            io.addView(Tabs.smallButton(a, lock + s(R.string.debloat_export), UiHelper.COL_PRIMARY, false, v -> {
                if (!open) { Plus.openStore(a); return; }
                h[0].dismiss();
                a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(Debloat.MIME).putExtra(Intent.EXTRA_TITLE, Debloat.fileName()), REQ_DEBLOAT_EXPORT);
            }));
            io.addView(Tabs.smallButton(a, lock + s(R.string.debloat_import), UiHelper.COL_PRIMARY, false, v -> {
                if (!open) { Plus.openStore(a); return; }
                h[0].dismiss();
                a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"), REQ_DEBLOAT_IMPORT);
            }));
            c.addView(io);
        }
        TextView close = UiHelper.button(a, s(R.string.dlg_close), 0, false, v -> h[0].dismiss());
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(14);
        c.addView(close);
        h[0] = Subpages.page(a, c);
        h[0].show();
    }

    private View debloatRow(Debloat.Pkg p, Subpages.Handle[] h) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(4), dp(12), dp(4), dp(12));
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView n = UiHelper.text(a, p.name, 15, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        top.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int[] st = stateLabel(p.state);
        if (st != null) top.addView(Tabs.chip(a, s(st[0]), st[1]));
        row.addView(top);
        TextView pk = UiHelper.text(a, p.pkg, 11.5f, UiHelper.COL_DIM, Typeface.MONOSPACE);
        pk.setPadding(0, dp(3), 0, 0);
        row.addView(pk);
        TextView note = UiHelper.text(a, p.note, 12.5f, Debloat.isProtected(p) ? UiHelper.COL_ERROR : UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        note.setPadding(0, dp(5), 0, 0);
        row.addView(note);
        LinearLayout act = new LinearLayout(a);
        act.setPadding(0, dp(10), 0, 0);
        Runnable refresh = () -> { h[0].dismiss(); showDebloater(p.state == Debloat.REMOVED || p.state == Debloat.DISABLED ? "removed" : p.tier); };
        if (p.state == Debloat.DISABLED || p.state == Debloat.REMOVED) {
            act.addView(Tabs.smallButton(a, s(R.string.debloat_restore), UiHelper.COL_TEAL, true,
                v -> runOrCopy(p.name, Debloat.restoreCmd(p.pkg), false, r -> refresh.run())));
        } else if (Debloat.isProtected(p)) {
            act.addView(Tabs.smallButton(a, s(R.string.debloat_disable), UiHelper.COL_ERROR, false, v -> confirmProtected(p, refresh)));
        } else {
            act.addView(Tabs.smallButton(a, s(R.string.debloat_disable), UiHelper.COL_WARN, false, v -> confirm(p, false, refresh)));
            act.addView(Tabs.smallButton(a, s(R.string.debloat_uninstall), UiHelper.COL_ERROR, false, v -> confirm(p, true, refresh)));
        }
        row.addView(act);
        return row;
    }

    private static int[] stateLabel(int state) {
        switch (state) {
            case Debloat.ENABLED: return new int[]{R.string.debloat_state_on, UiHelper.COL_MUTED};
            case Debloat.DISABLED: return new int[]{R.string.debloat_state_disabled, UiHelper.COL_WARN};
            case Debloat.REMOVED: return new int[]{R.string.debloat_state_removed, UiHelper.COL_ERROR};
            default: return null;
        }
    }

    private void confirm(Debloat.Pkg p, boolean uninstall, Runnable after) {
        final Dialog[] h = new Dialog[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, s(uninstall ? R.string.debloat_confirm_uninstall : R.string.debloat_confirm_disable, p.name),
            18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(a, p.note + "\n\n" + s(R.string.debloat_reversible), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        b.setLineSpacing(dp(3), 1f);
        b.setPadding(0, dp(10), 0, dp(12));
        c.addView(b);
        String cmd = uninstall ? Debloat.uninstallCmd(p.pkg) : Debloat.disableCmd(p.pkg);
        c.addView(codeBlock(a, cmd));
        TextView go = UiHelper.button(a, s(uninstall ? R.string.debloat_uninstall : R.string.debloat_disable),
            R.drawable.ui_trash, true, v -> { h[0].dismiss(); runOrCopy(p.name, cmd, false, r -> after.run()); });
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = dp(16);
        c.addView(go);
        TextView cancel = UiHelper.button(a, s(R.string.dlg_cancel), 0, false, v -> h[0].dismiss());
        ((LinearLayout.LayoutParams) cancel.getLayoutParams()).topMargin = dp(8);
        c.addView(cancel);
        h[0] = UiHelper.sheet(a, c);
        h[0].show();
    }

    /** Protected packages: explain the exact impact, require a tick, and only ever disable (never uninstall). */
    private void confirmProtected(Debloat.Pkg p, Runnable after) {
        final Dialog[] h = new Dialog[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(UiHelper.pillBg(a, UiHelper.alpha(UiHelper.COL_ERROR, 0.06f), 0, 20));
        TextView t = UiHelper.text(a, s(R.string.debloat_danger_title), 19, UiHelper.COL_ERROR, UiHelper.TF_BOLD);
        c.addView(t);
        TextView b = UiHelper.text(a, s(R.string.debloat_danger_body, p.name, p.note), 13.5f, UiHelper.COL_TEXT, UiHelper.TF_REGULAR);
        b.setLineSpacing(dp(3), 1f);
        b.setPadding(0, dp(10), 0, dp(12));
        c.addView(b);
        android.widget.CheckBox ok = new android.widget.CheckBox(a);
        ok.setText(s(R.string.debloat_danger_ack));
        ok.setTextColor(UiHelper.COL_TEXT);
        c.addView(ok);
        TextView go = UiHelper.button(a, s(R.string.debloat_disable_anyway), R.drawable.ui_trash, false, null);
        go.setTextColor(UiHelper.COL_ERROR);
        go.setEnabled(false);
        go.setAlpha(0.4f);
        ok.setOnCheckedChangeListener((x, on) -> { go.setEnabled(on); go.setAlpha(on ? 1f : 0.4f); });
        go.setOnClickListener(v -> { h[0].dismiss(); runOrCopy(p.name, Debloat.disableCmd(p.pkg), false, r -> after.run()); });
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = dp(12);
        c.addView(go);
        TextView cancel = UiHelper.button(a, s(R.string.debloat_keep), 0, true, v -> h[0].dismiss());
        ((LinearLayout.LayoutParams) cancel.getLayoutParams()).topMargin = dp(8);
        c.addView(cancel);
        h[0] = UiHelper.sheet(a, c);
        h[0].show();
    }

    /** SAF results from the debloater (forwarded by HomeActivity). */
    void onActivityResult(int req, Uri uri) {
        try {
            if (req == REQ_DEBLOAT_EXPORT) {
                if (lastDebloat == null) return;
                Debloat.write(a, uri, lastDebloat);
                Toast.makeText(a, s(R.string.backup_saved), Toast.LENGTH_SHORT).show();
            } else if (req == REQ_DEBLOAT_IMPORT) {
                String script = Debloat.readScript(a, uri, Debloat.catalog(a));
                if (script.isEmpty()) { Toast.makeText(a, s(R.string.debloat_none_here), Toast.LENGTH_SHORT).show(); return; }
                runOrCopy(s(R.string.debloat_import), script, true, null);
            }
        } catch (Exception e) {
            Toast.makeText(a, s(R.string.backup_failed), Toast.LENGTH_LONG).show();
        }
    }

    // ---------------------------------------------------------------- tweaks + flags

    private void buildTweaks(LinearLayout root) {
        LinearLayout card = UiHelper.card(a);
        card.setPadding(dp(14), dp(4), dp(14), dp(4));
        List<Catalog.Tweak> list = Catalog.tweaks(a);
        boolean first = true;
        LinearLayout animRow = null;
        for (Catalog.Tweak t : list) {
            if ("anim".equals(t.kind)) {   // three presets share one row of chips
                if (animRow == null) {
                    if (!first) card.addView(UiHelper.divider(a, 58));
                    first = false;
                    LinearLayout r = UiHelper.row(a, R.drawable.ui_activity, UiHelper.COL_PRIMARY, s(R.string.tweak_anim),
                        s(R.string.tweak_anim_sub), null, null);
                    card.addView(r);
                    animRow = new LinearLayout(a);
                    animRow.setPadding(dp(58), 0, 0, dp(12));
                    card.addView(animRow);
                }
                String scale = t.key.equals("anim05") ? "0.5x" : t.key.equals("anim075") ? "0.75x" : "1.0x";
                animRow.addView(Tabs.smallButton(a, scale, UiHelper.COL_PRIMARY, false,
                    v -> runOrCopy(t.title, t.apply, false, null)));
                continue;
            }
            if (!first) card.addView(UiHelper.divider(a, 58));
            first = false;
            card.addView(tweakRow(t));
        }
        card.addView(UiHelper.divider(a, 58));
        card.addView(UiHelper.row(a, R.drawable.ui_layers, 0xFFA78BFA, s(R.string.flags_title), s(R.string.flags_sub), null,
            v -> showFlags()));
        root.addView(card);
    }

    private View tweakRow(Catalog.Tweak t) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int icon = t.kind.equals("read") ? R.drawable.ui_terminal : t.danger ? R.drawable.ui_info : R.drawable.ui_zap;
        int color = t.danger ? UiHelper.COL_WARN : t.kind.equals("read") ? UiHelper.COL_MUTED : UiHelper.COL_TEAL;
        box.addView(UiHelper.row(a, icon, color, t.title, t.desc, null, null));
        LinearLayout act = new LinearLayout(a);
        act.setPadding(dp(58), 0, 0, dp(12));
        boolean output = t.kind.equals("read") || t.kind.equals("long");
        if (t.kind.equals("pick")) {
            act.addView(Tabs.smallButton(a, s(R.string.tweak_pick_game), UiHelper.COL_PRIMARY, true, v -> pickGame(t)));
        } else {
            act.addView(Tabs.smallButton(a, s(output ? R.string.tweak_run : R.string.tweak_apply), UiHelper.COL_PRIMARY, true,
                v -> runOrCopy(t.title, t.apply, output, null)));
        }
        if (t.restore != null) {
            act.addView(Tabs.smallButton(a, s(R.string.tweak_reset), UiHelper.COL_MUTED, false,
                v -> runOrCopy(t.title, t.restore, false, null)));
        }
        if (t.check != null) {
            act.addView(Tabs.smallButton(a, s(R.string.tweak_status), UiHelper.COL_MUTED, false,
                v -> runOrCopy(t.title, t.check, true, null)));
        }
        box.addView(act);
        return box;
    }

    private void pickGame(Catalog.Tweak t) {
        List<String> pkgs = new ArrayList<>(FpsApplier.loadPackages(a));
        if (pkgs.isEmpty()) { Toast.makeText(a, s(R.string.tweak_no_games), Toast.LENGTH_LONG).show(); return; }
        java.util.Collections.sort(pkgs);
        String[] labels = new String[pkgs.size()];
        for (int i = 0; i < labels.length; i++) {
            try {
                labels[i] = a.getPackageManager().getApplicationLabel(a.getPackageManager().getApplicationInfo(pkgs.get(i), 0)) + "";
            } catch (Exception e) { labels[i] = pkgs.get(i); }
        }
        new android.app.AlertDialog.Builder(a, UiHelper.LIGHT ? android.R.style.Theme_Material_Light_Dialog_Alert
            : android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(t.title)
            .setItems(labels, (d, i) -> runOrCopy(labels[i], t.apply.replace("{pkg}", pkgs.get(i)), true, null))
            .show();
    }

    private void showFlags() {
        List<Catalog.Flag> flags = Catalog.flags(a);
        if (!Shell.ready(a)) { renderFlags(flags, false); return; }
        Shell.exec(a, Catalog.flagsReadCmd(flags), r -> {
            Catalog.applyFlagValues(flags, r.out);
            renderFlags(flags, true);
        });
    }

    private void renderFlags(List<Catalog.Flag> flags, boolean live) {
        final Subpages.Handle[] h = new Subpages.Handle[1];
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(a, s(R.string.flags_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView b = UiHelper.text(a, s(live ? R.string.flags_body : R.string.flags_body_noadb), 12.5f,
            live ? UiHelper.COL_MUTED : UiHelper.COL_WARN, UiHelper.TF_REGULAR);
        b.setLineSpacing(dp(3), 1f);
        b.setPadding(0, dp(6), 0, dp(12));
        c.addView(b);
        LinearLayout card = UiHelper.card(a);
        card.setPadding(dp(12), dp(2), dp(12), dp(2));
        for (int i = 0; i < flags.size(); i++) {
            Catalog.Flag f = flags.get(i);
            if (i > 0) card.addView(UiHelper.divider(a, 0));
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(2), dp(10), dp(2), dp(10));
            LinearLayout top = new LinearLayout(a);
            top.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(UiHelper.text(a, f.title, 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM));
            TextView k = UiHelper.text(a, f.flag + (f.current == null ? "  · " + s(R.string.flags_default) : ""), 10.5f,
                UiHelper.COL_DIM, Typeface.MONOSPACE);
            k.setPadding(0, dp(3), 0, 0);
            col.addView(k);
            top.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Switch sw = UiHelper.styledSwitch(a);
            sw.setChecked(f.effective());
            sw.setOnCheckedChangeListener((x, on) -> {
                if (!Shell.ready(a)) { x.setChecked(!on); showCopySheet(a, f.title, f.setCmd(on)); return; }
                Shell.exec(a, f.setCmd(on), r -> Toast.makeText(a, r.ok() ? s(R.string.flags_set, f.flag, String.valueOf(on))
                    : s(R.string.adb_failed, r.out.trim()), Toast.LENGTH_SHORT).show());
            });
            top.addView(sw);
            box.addView(top);
            TextView d = UiHelper.text(a, f.desc, 12, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            d.setLineSpacing(dp(2), 1f);
            d.setPadding(0, dp(5), 0, 0);
            box.addView(d);
            if (f.current != null) {
                TextView reset = Tabs.smallButton(a, s(R.string.tweak_reset), UiHelper.COL_MUTED, false,
                    v -> runOrCopy(f.title, f.resetCmd(), false, r -> { h[0].dismiss(); showFlags(); }));
                ((LinearLayout.LayoutParams) reset.getLayoutParams()).topMargin = dp(8);
                box.addView(reset);
            }
            card.addView(box);
        }
        c.addView(card);
        TextView note = UiHelper.text(a, s(R.string.flags_note), 11.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        note.setPadding(dp(4), dp(10), dp(4), 0);
        note.setLineSpacing(dp(2), 1f);
        c.addView(note);
        TextView close = UiHelper.button(a, s(R.string.dlg_close), 0, false, v -> h[0].dismiss());
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(14);
        c.addView(close);
        h[0] = Subpages.page(a, c);
        h[0].show();
    }

    // ---------------------------------------------------------------- device check

    private static final class Item {
        final boolean ok, warnOnly;
        final String title, detail;
        final int group;
        Item(int group, boolean ok, boolean warnOnly, String title, String detail) {
            this.group = group; this.ok = ok; this.warnOnly = warnOnly; this.title = title; this.detail = detail;
        }
    }

    private static final int G_SETUP = 0, G_SWEEP = 1, G_SYSTEM = 2, G_SECURITY = 3;
    private final List<Item> results = new ArrayList<>();
    private final StringBuilder sweepLog = new StringBuilder();

    /** Device Check subpage: runs straight away; Run again re-tests. */
    void showCheckSheet() {
        LinearLayout chk = new LinearLayout(a);
        chk.setOrientation(LinearLayout.VERTICAL);
        LinearLayout slot = new LinearLayout(a);
        slot.setOrientation(LinearLayout.VERTICAL);
        checkSlot = slot;
        chk.addView(slot);
        TextView run = UiHelper.button(a, s(R.string.check_run_again), R.drawable.ui_refresh, false, v -> runDeviceCheck());
        ((LinearLayout.LayoutParams) run.getLayoutParams()).topMargin = dp(14);
        chk.addView(run);
        Tabs.sheet(a, s(R.string.check_full_title), chk);
        runDeviceCheck();
    }

    private void runDeviceCheck() {
        results.clear();
        sweepLog.setLength(0);
        checkSlot.removeAllViews();
        TextView prog = UiHelper.text(a, s(R.string.check_full_running), 13.5f, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        prog.setPadding(dp(4), dp(14), 0, 0);
        checkSlot.addView(prog);

        // Hyper120 setup
        int sys = FpsApplier.getSystemRefreshSetting(a), max = FpsApplier.getMaxSupportedFps(a);
        results.add(new Item(G_SETUP, sys <= 0 || sys >= max, false, s(R.string.chk_display),
            sys > 0 ? s(R.string.chk_display_val, sys, max) : s(R.string.dev_unknown)));
        boolean pk = FpsApplier.isPowerKeeperInstalled(a);
        results.add(new Item(G_SETUP, pk, false, "PowerKeeper", s(pk ? R.string.dev_found : R.string.chk_pk_missing)));
        boolean unr = UiHelper.isBatteryUnrestricted(a);
        results.add(new Item(G_SETUP, unr, true, s(R.string.chk_battery_restrict), s(unr ? R.string.chk_unrestricted : R.string.chk_restricted)));
        boolean saver = FpsApplier.isBatterySaverOn(a);
        results.add(new Item(G_SETUP, !saver, false, s(R.string.chk_saver), s(saver ? R.string.chk_on : R.string.chk_off)));
        long beat = FpsApplier.lastServiceBeat(a);
        boolean auto = FpsApplier.isAutoEnabled(a);
        boolean alive = !auto || (beat > 0 && System.currentTimeMillis() - beat < 60_000L);
        results.add(new Item(G_SETUP, alive, true, s(R.string.chk_service), s(!auto ? R.string.chk_off : alive ? R.string.chk_running : R.string.chk_killed)));
        int sh = Shell.state(a);
        results.add(new Item(G_SETUP, sh == Shell.READY, true, "Shizuku", sh == Shell.READY ? Shell.mode() : s(R.string.adb_title_off_short)));

        // System
        int ts = DeviceInfo.thermalStatus(a);
        results.add(new Item(G_SYSTEM, ts < 2, ts < 3, s(R.string.chk_thermal), s(DeviceInfo.thermalRes(ts))));
        long[] stg = DeviceInfo.storage();
        int used = stg[1] > 0 ? Math.round(100f * stg[0] / stg[1]) : 0;
        results.add(new Item(G_SYSTEM, used < 90, true, s(R.string.dev_storage), used + "%"));
        DeviceInfo.Battery bat = DeviceInfo.battery(a);
        results.add(new Item(G_SYSTEM, bat.health == android.os.BatteryManager.BATTERY_HEALTH_GOOD, true, s(R.string.dev_sec_battery),
            s(DeviceInfo.healthRes(bat.health))));

        // Security
        int patchDays = DeviceInfo.patchAgeDays();
        results.add(new Item(G_SECURITY, patchDays >= 0 && patchDays <= 120, true, s(R.string.dev_patch),
            DeviceInfo.securityPatch() + (patchDays >= 0 ? " · " + s(R.string.chk_days_old, patchDays) : "")));
        boolean rooted = DeviceInfo.looksRooted();
        results.add(new Item(G_SECURITY, !rooted, true, s(R.string.chk_root), s(rooted ? R.string.chk_root_yes : R.string.chk_root_no)));
        String boot = DeviceInfo.verifiedBoot();
        results.add(new Item(G_SECURITY, "green".equals(boot), true, s(R.string.chk_boot),
            "green".equals(boot) ? s(R.string.chk_boot_locked) : boot.isEmpty() ? s(R.string.dev_unknown) : s(R.string.chk_boot_unlocked)));
        boolean secure = DeviceInfo.screenLock(a);
        results.add(new Item(G_SECURITY, secure, true, s(R.string.chk_lock), s(secure ? R.string.chk_on : R.string.chk_off)));
        boolean adb = DeviceInfo.usbDebugging(a);
        results.add(new Item(G_SECURITY, !adb, true, s(R.string.chk_usb_debug), s(adb ? R.string.chk_on : R.string.chk_off)));

        if (!pk) { finishCheck(prog); return; }
        sweep(FpsApplier.selectableRates(a), 0, prog);
    }

    /** 60 → 90 → 120/144: asks PowerKeeper for each rate on Hyper120's own window and measures frames. */
    private void sweep(int[] rates, int i, TextView prog) {
        if (i >= rates.length || a.isFinishing()) {
            setWindowRate(0);
            FpsApplier.apply120Hz(a, FpsApplier.loadPackages(a));   // put the user's real selection back
            finishCheck(prog);
            return;
        }
        int fps = rates[i];
        prog.setText(s(R.string.check_full_sweep, fps));
        FpsApplier.applyTargetFps(a, java.util.Collections.singleton(a.getPackageName()), fps);
        setWindowRate(fps);
        // keep something animating so HyperOS doesn't idle the panel down
        prog.animate().alpha(0.4f).setDuration(600).withEndAction(() -> prog.animate().alpha(1f).setDuration(600).start()).start();
        final long[] st = {0, 0};
        final long[] dts = new long[400];
        final int[] n = {0};
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            @Override public void doFrame(long t) {
                if (st[0] == 0) st[0] = t;
                if (t - st[0] > 500_000_000L && st[1] != 0 && n[0] < dts.length) {
                    long dt = t - st[1];
                    if (dt > 0 && dt < 250_000_000L) dts[n[0]++] = dt;
                }
                st[1] = t;
                if (t - st[0] < 1_600_000_000L) { Choreographer.getInstance().postFrameCallback(this); return; }
                int hz = Math.round(DeviceInfo.activeHz(a));
                float measured = 0;
                if (n[0] >= 10) {
                    long[] sorted = java.util.Arrays.copyOf(dts, n[0]);
                    java.util.Arrays.sort(sorted);
                    measured = 1e9f / sorted[n[0] / 2];
                }
                boolean ok = hz >= fps - 1 && measured >= fps * 0.93f;
                results.add(new Item(G_SWEEP, ok, fps > 120, s(R.string.chk_sweep, fps),
                    String.format(Locale.US, "%d Hz · %.1f FPS", hz, measured)));
                sweepLog.append(String.format(Locale.US, "%dHz → display %dHz, measured %.1f FPS%n", fps, hz, measured));
                sweep(rates, i + 1, prog);
            }
        });
    }

    private void setWindowRate(int fps) {
        try {
            android.view.WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.preferredDisplayModeId = 0;
            lp.preferredRefreshRate = 0;
            if (fps > 0) {
                android.view.Display d = a.getWindowManager().getDefaultDisplay();
                android.view.Display.Mode cur = d.getMode();
                for (android.view.Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && Math.round(m.getRefreshRate()) == fps) lp.preferredDisplayModeId = m.getModeId();
                }
                lp.preferredRefreshRate = fps;
            }
            a.getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    private void finishCheck(TextView prog) {
        checkSlot.removeView(prog);
        int bad = 0, warn = 0, ok = 0;
        for (Item it : results) { if (it.ok) ok++; else if (it.warnOnly) warn++; else bad++; }
        int score = Math.round(100f * (ok + warn * 0.5f) / Math.max(1, results.size()));
        int color = score >= 90 ? UiHelper.COL_TEAL : score >= 70 ? UiHelper.COL_WARN : UiHelper.COL_ERROR;

        LinearLayout sum = new LinearLayout(a);
        sum.setOrientation(LinearLayout.VERTICAL);
        sum.setGravity(Gravity.CENTER_HORIZONTAL);
        sum.setBackground(UiHelper.glassTint(a, 28, color));
        sum.setPadding(dp(16), dp(18), dp(16), dp(16));
        ScoreRing ring = new ScoreRing(a, score, color, s(score >= 90 ? R.string.chk_excellent : score >= 70 ? R.string.chk_good : R.string.chk_fair));
        sum.addView(ring, new LinearLayout.LayoutParams(dp(190), dp(190)));
        TextView passed = UiHelper.text(a, s(R.string.chk_passed, ok, results.size()), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        passed.setPadding(0, dp(10), 0, dp(12));
        sum.addView(passed);
        LinearLayout chips = new LinearLayout(a);
        chips.setGravity(Gravity.CENTER);
        chips.addView(Tabs.chip(a, "\u2713 " + s(R.string.chk_healthy_n, ok), UiHelper.COL_TEAL));
        if (warn + bad > 0) chips.addView(Tabs.chip(a, "! " + s(R.string.chk_attention_n, warn + bad), bad > 0 ? UiHelper.COL_ERROR : UiHelper.COL_WARN));
        sum.addView(chips);
        checkSlot.addView(sum, UiHelper.matchWrap(a, 14));
        Motion.enter(sum, 0);

        int[] gNames = {R.string.chk_g_setup, R.string.chk_g_sweep, R.string.chk_g_system, R.string.chk_g_security};
        for (int g = 0; g < gNames.length; g++) {
            LinearLayout card = null;
            for (Item it : results) {
                if (it.group != g) continue;
                if (card == null) {
                    checkSlot.addView(Tabs.section(a, s(gNames[g])));
                    card = Tabs.kvCard(a);
                    checkSlot.addView(card);
                } else {
                    card.addView(UiHelper.divider(a, 0));
                }
                LinearLayout r = new LinearLayout(a);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(0, dp(12), 0, dp(12));
                LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                col.addView(UiHelper.text(a, it.title, 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM));
                TextView d = UiHelper.text(a, it.detail, 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
                d.setPadding(0, dp(3), 0, 0);
                col.addView(d);
                r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
                int c = it.ok ? UiHelper.COL_TEAL : it.warnOnly ? UiHelper.COL_WARN : UiHelper.COL_ERROR;
                TextView badge = Tabs.chip(a, (it.ok ? "\u2713 " : "! ") + s(it.ok ? R.string.chk_ok : R.string.chk_attention), c);
                ((LinearLayout.LayoutParams) badge.getLayoutParams()).rightMargin = 0;
                r.addView(badge);
                card.addView(r);
            }
        }

        LinearLayout act = new LinearLayout(a);
        act.setPadding(0, dp(16), 0, dp(4));
        act.addView(Tabs.smallButton(a, s(R.string.check_share), UiHelper.COL_PRIMARY, true, v -> {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report());
            a.startActivity(Intent.createChooser(send, s(R.string.check_share)));
        }));
        act.addView(Tabs.smallButton(a, s(R.string.check_github), UiHelper.COL_PRIMARY, false, v -> {
            String title = "[Device Check] " + DeviceInfo.marketName(a) + " · " + DeviceInfo.buildString();
            UiHelper.openUrl(a, UiHelper.GITHUB_REPO_URL + "/issues/new?title=" + Uri.encode(title) + "&body=" + Uri.encode(
                "### Device Check\n```\n" + report() + "\n```\n\n### Notes\n- Games tested:\n- What you see:\n"));
        }));
        checkSlot.addView(act);
    }

    /** Device score ring: segmented arc filled to the score, big number in the middle. */
    private static final class ScoreRing extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG), lbl = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private final int score;
        private final String label;
        private float shown;

        ScoreRing(android.content.Context c, int score, int color, String label) {
            super(c);
            this.score = score;
            this.label = label;
            float d = c.getResources().getDisplayMetrics().density;
            for (Paint p : new Paint[]{track, arc}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(12 * d);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            track.setColor(UiHelper.alpha(UiHelper.COL_TEXT, 0.08f));
            arc.setColor(color);
            arc.setShadowLayer(8 * d, 0, 0, UiHelper.alpha(color, 0.6f));
            big.setTextSize(52 * d); big.setTypeface(UiHelper.TF_DISPLAY); big.setColor(UiHelper.COL_TEXT); big.setTextAlign(Paint.Align.CENTER);
            small.setTextSize(14 * d); small.setTypeface(UiHelper.TF_BOLD); small.setColor(UiHelper.COL_MUTED); small.setTextAlign(Paint.Align.LEFT);
            lbl.setTextSize(13 * d); lbl.setTypeface(UiHelper.TF_BOLD); lbl.setColor(color); lbl.setTextAlign(Paint.Align.CENTER);
            android.animation.ValueAnimator an = android.animation.ValueAnimator.ofFloat(0, score);
            an.setDuration(1100);
            an.setInterpolator(Motion.EASE_OUT);
            an.addUpdateListener(x -> { shown = (Float) x.getAnimatedValue(); invalidate(); });
            an.start();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), pad = track.getStrokeWidth() + 6 * getResources().getDisplayMetrics().density;
            oval.set(pad, pad, w - pad, h - pad);
            int segs = 12;
            float gap = 9f, each = 360f / segs;
            for (int i = 0; i < segs; i++) {
                float start = -90 + i * each + gap / 2;
                float frac = Math.max(0, Math.min(1, shown / 100f * segs - i));
                c.drawArc(oval, start, each - gap, false, track);
                if (frac > 0) c.drawArc(oval, start, (each - gap) * frac, false, arc);
            }
            String n = String.valueOf(Math.round(shown));
            float tw = big.measureText(n);
            c.drawText(n, w / 2f - small.measureText("/100") / 2f, h / 2f + 8 * getResources().getDisplayMetrics().density, big);
            c.drawText("/100", w / 2f + tw / 2f - small.measureText("/100") / 2f + 2, h / 2f + 8 * getResources().getDisplayMetrics().density, small);
            c.drawText(label, w / 2f, h / 2f + 34 * getResources().getDisplayMetrics().density, lbl);
        }
    }

    private String report() {
        StringBuilder b = new StringBuilder();
        b.append("Hyper120 ").append(FpsApplier.appVersion(a)).append(" (" + (Plus.STORE ? "Play" : "GitHub") + ") Device Check\n");
        b.append(DeviceInfo.marketName(a)).append(" (").append(DeviceInfo.codename()).append(")\n");
        b.append(DeviceInfo.romName()).append(" ").append(DeviceInfo.buildString()).append(" · ").append(DeviceInfo.regionLabel()).append("\n");
        b.append("Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ").append(android.os.Build.VERSION.SDK_INT)
            .append(") · patch ").append(DeviceInfo.securityPatch()).append("\n");
        b.append("SoC: ").append(DeviceInfo.socFriendly()).append("\n\n");
        for (Item it : results) b.append(it.ok ? "[OK]   " : it.warnOnly ? "[WARN] " : "[FAIL] ").append(it.title).append(": ").append(it.detail).append("\n");
        if (sweepLog.length() > 0) b.append("\nSweep:\n").append(sweepLog);
        return b.toString();
    }
}
