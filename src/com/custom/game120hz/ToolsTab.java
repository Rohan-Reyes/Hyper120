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
import java.util.List;
import java.util.Locale;

/**
 * Tools tab: hidden HyperOS settings, the Canta-style debloater, one-tap ADB tweaks and feature
 * flags, and the full Device Check. Shell actions run through Shizuku; without it every action
 * shows the exact "adb shell" command to copy instead of failing silently.
 */
final class ToolsTab {
    /** Feature groups that Plus adds tiles to. */
    static final int GROUP_PLAY = 0, GROUP_PERSONALISE = 1;

    private final HomeActivity a;
    private LinearLayout root;
    private LinearLayout shellCard;
    private LinearLayout overlayCard;
    List<Debloat.Pkg> lastDebloat;   // as last read from the phone
    private final Runnable onShell = () -> { bindShellCard(); bindOverlayCard(); };

    ToolsTab(HomeActivity a) { this.a = a; }

    private int dp(float v) { return UiHelper.dp(a, v); }
    private String s(int id, Object... args) { return args.length == 0 ? a.getString(id) : a.getString(id, args); }

    View build() {
        Shell.init(a);
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(Tabs.pageTitle(a, s(R.string.tab_features), null));

        shellCard = new LinearLayout(a);
        shellCard.setGravity(Gravity.CENTER_VERTICAL);
        shellCard.setMinimumHeight(dp(52));
        shellCard.setPadding(dp(14), dp(8), dp(10), dp(8));
        root.addView(shellCard, UiHelper.matchWrap(a, 6));
        bindShellCard();
        Shell.addListener(onShell);

        section(R.string.features_play);
        overlayCard = new LinearLayout(a);
        overlayCard.setGravity(Gravity.CENTER_VERTICAL);
        overlayCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        root.addView(overlayCard, UiHelper.matchWrap(a, 10));
        bindOverlayCard();
        View[] paid = Plus.featureTiles(a, GROUP_PLAY);
        View.OnClickListener games = v -> GamePages.profiles(a);
        if (paid.length == 0) {   // alone, it takes the whole row
            root.addView(link(R.drawable.ui_gamepad, UiHelper.COL_ACCENT_2, R.string.mini_auto, games), UiHelper.matchWrap(a, 10));
        } else {
            List<View> tiles = new ArrayList<>(java.util.Arrays.asList(paid));
            tiles.add(1, a.miniTile(R.drawable.ui_gamepad, UiHelper.COL_ACCENT_2, s(R.string.mini_auto), games));
            root.addView(Tabs.grid(a, 3, tiles.toArray(new View[0])));
        }

        section(R.string.features_hyperos);
        root.addView(Tabs.grid(a, 2,
            link(R.drawable.ui_eye, UiHelper.COL_PRIMARY, R.string.tools_hidden_short, v -> showHidden()),
            link(R.drawable.ui_trash, UiHelper.COL_ERROR, R.string.debloat_title, v -> showDebloater(Debloat.SAFE)),
            link(R.drawable.ui_terminal, UiHelper.COL_TEAL, R.string.tools_adb_short, v -> {
                LinearLayout box = new LinearLayout(a);
                box.setOrientation(LinearLayout.VERTICAL);
                buildTweaks(box);
                Tabs.sheet(a, s(R.string.tools_sec_adb), box);
            }),
            link(R.drawable.ui_layers, 0xFFA78BFA, R.string.flags_title, v -> showFlags()),
            link(R.drawable.ui_search, UiHelper.COL_ACCENT_2, R.string.explorer_title_short, v -> showExplorer()),
            link(R.drawable.ui_activity, UiHelper.COL_WARN, R.string.tools_sec_check, v -> showCheckSheet())));

        View[] personal = Plus.featureTiles(a, GROUP_PERSONALISE);
        if (personal.length > 0) {
            section(R.string.features_personalise);
            root.addView(Tabs.grid(a, 3, personal));
        }
        return root;
    }

    private void section(int title) {
        TextView t = Tabs.section(a, s(title));
        t.setPadding(dp(6), dp(18), 0, 0);
        root.addView(t);
    }

    /** Compact glass tile with the icon beside the label. */
    private View link(int icon, int color, int label, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(a);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinimumHeight(dp(58));
        t.setPadding(dp(12), dp(10), dp(10), dp(10));
        t.setBackground(UiHelper.ripple(a, UiHelper.glass(a, 20), 20));
        android.widget.FrameLayout badge = UiHelper.iconBadge(a, icon, color);
        ((LinearLayout.LayoutParams) badge.getLayoutParams()).rightMargin = dp(10);
        ((LinearLayout.LayoutParams) badge.getLayoutParams()).width = dp(34);
        ((LinearLayout.LayoutParams) badge.getLayoutParams()).height = dp(34);
        t.addView(badge);
        TextView tv = UiHelper.text(a, s(label), 13.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        tv.setMaxLines(2);
        t.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        t.setOnClickListener(l);
        Motion.pressable(t, 0.96f);
        return t;
    }

    /** Full-width FPS overlay card with its own switch; rebuilt whenever the overlay state may have changed. */
    void bindOverlayCard() {
        if (overlayCard == null) return;
        overlayCard.removeAllViews();
        boolean on = OverlayService.isOn(a) && OverlayService.canDraw(a);
        int color = on ? UiHelper.COL_TEAL : UiHelper.COL_PRIMARY;
        overlayCard.setBackground(UiHelper.ripple(a, UiHelper.glassTint(a, 24, color), 24));
        overlayCard.addView(UiHelper.iconBadge(a, R.drawable.ui_gauge, color));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(a, s(R.string.overlay_title_short), 16, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView sub = UiHelper.text(a, s(!on ? R.string.quick_off : OverlayService.liveAvailable(a)
            ? R.string.ov_badge_live : R.string.ov_badge_std), 11.5f, on ? UiHelper.COL_TEAL : UiHelper.COL_MUTED, UiHelper.TF_BOLD);
        sub.setPadding(0, dp(4), 0, 0);
        col.addView(sub);
        overlayCard.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        overlayCard.addView(a.overlaySwitch());
        overlayCard.setOnClickListener(v -> a.showOverlaySheet());
    }

    void showHidden() { HiddenPage.open(a); }

    void destroy() {
        Shell.removeListener(onShell);
        cancelCheck();
    }

    // ---------------------------------------------------------------- Shizuku status

    /** One-row Shizuku status; tapping it while disconnected opens the setup guide. */
    private void bindShellCard() {
        if (shellCard == null) return;
        shellCard.removeAllViews();
        int st = Shell.state(a);
        boolean ok = st == Shell.READY;
        int color = ok ? UiHelper.COL_TEAL : UiHelper.COL_WARN;
        shellCard.setBackground(UiHelper.ripple(a, UiHelper.glassTint(a, 18, color), 18));
        ImageView ic = UiHelper.icon(a, R.drawable.ui_plug, color, 18);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(10);
        shellCard.addView(ic);
        shellCard.addView(UiHelper.text(a, ok ? s(R.string.adb_connected_mode, Shell.mode()) : s(R.string.adb_title_off), 13.5f,
            UiHelper.COL_TEXT, UiHelper.TF_MEDIUM), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        shellCard.setOnClickListener(ok ? null : v -> showShizukuSetup(a));
        shellCard.setClickable(!ok);
        if (ok) return;
        TextView action = st == Shell.NO_PERMISSION
            ? Tabs.smallButton(a, s(R.string.adb_grant), UiHelper.COL_PRIMARY, true, v -> Shell.requestPermission())
            : st == Shell.NOT_RUNNING
            ? Tabs.smallButton(a, s(R.string.adb_open_shizuku), UiHelper.COL_PRIMARY, true, v -> openShizuku(a))
            : Tabs.smallButton(a, s(R.string.adb_get_shizuku), UiHelper.COL_PRIMARY, true,
                v -> UiHelper.openUrl(a, Shell.SHIZUKU_URL));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) action.getLayoutParams();
        lp.leftMargin = dp(10);
        lp.rightMargin = 0;
        shellCard.addView(action);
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

    // ---------------------------------------------------------------- activity explorer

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
            View backup = Plus.debloatRow(a, h);
            if (backup != null) c.addView(backup);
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
    private static final long WARMUP_NS = 500_000_000L, RATE_NS = 1_600_000_000L;
    /** The run whose sweep is measuring; null when none is. Only this one may touch the window rate. */
    private CheckRun checkRun;

    /** Device Check subpage: runs straight away; Run again re-tests. Leaving it cancels the run. */
    void showCheckSheet() {
        LinearLayout chk = new LinearLayout(a);
        chk.setOrientation(LinearLayout.VERTICAL);
        LinearLayout slot = new LinearLayout(a);
        slot.setOrientation(LinearLayout.VERTICAL);
        chk.addView(slot);
        TextView again = UiHelper.button(a, s(R.string.check_run_again), R.drawable.ui_refresh, false, null);
        again.setOnClickListener(v -> runDeviceCheck(slot, again));
        ((LinearLayout.LayoutParams) again.getLayoutParams()).topMargin = dp(14);
        chk.addView(again);
        Tabs.sheet(a, s(R.string.check_full_title), chk).setOnDismissListener(x -> {
            if (checkRun != null && checkRun.slot == slot) cancelCheck();
        });
        runDeviceCheck(slot, again);
    }

    private void runDeviceCheck(LinearLayout slot, View again) {
        cancelCheck();   // one run at a time
        again.setVisibility(View.GONE);
        CheckRun run = new CheckRun(slot, again);
        List<Item> results = run.results;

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

        if (!pk) { run.finish(); return; }
        checkRun = run;
        run.sweep(FpsApplier.selectableRates(a));
    }

    /** Stops the sweep that is measuring, if any, and puts the rates back. */
    private void cancelCheck() {
        CheckRun run = checkRun;
        if (run == null) return;
        checkRun = null;
        Choreographer.getInstance().removeFrameCallback(run);
        restoreRate();
    }

    private void restoreRate() {
        setWindowRate(0);
        FpsApplier.apply120Hz(a, FpsApplier.loadPackages(a));   // put the user's real selection back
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

    /**
     * One run of the check, with its own card, results and sweep state, so a cancelled run can't
     * touch a newer one. The summary card is there from the start: the ring spins while the rates
     * are measured and then counts up to the score, without anything moving.
     */
    private final class CheckRun implements Choreographer.FrameCallback {
        final LinearLayout slot;
        private final View again;
        final List<Item> results = new ArrayList<>();
        private final StringBuilder sweepLog = new StringBuilder();
        private final LinearLayout card, summary, steps, counts;
        private final TextView passed;
        private final ScoreRing ring;

        private int[] rates;
        private int i, n;
        private long start, last;
        private final long[] dts = new long[400];

        CheckRun(LinearLayout slot, View again) {
            this.slot = slot;
            this.again = again;
            slot.removeAllViews();
            card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setBackground(UiHelper.glassTint(a, 28, UiHelper.COL_PRIMARY));
            card.setPadding(dp(16), dp(18), dp(16), dp(16));
            ring = new ScoreRing(a, s(R.string.check_full_running));
            card.addView(ring, new LinearLayout.LayoutParams(dp(190), dp(190)));

            // The result text holds its place (unseen) under the step chips, so the card never changes size.
            android.widget.FrameLayout foot = new android.widget.FrameLayout(a);
            summary = new LinearLayout(a);
            summary.setOrientation(LinearLayout.VERTICAL);
            summary.setVisibility(View.INVISIBLE);
            passed = UiHelper.text(a, s(R.string.chk_passed, 0, 0), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
            passed.setGravity(Gravity.CENTER);
            passed.setPadding(0, dp(10), 0, dp(12));
            summary.addView(passed, new LinearLayout.LayoutParams(-1, -2));
            counts = new LinearLayout(a);
            counts.setGravity(Gravity.CENTER);
            counts.addView(Tabs.chip(a, s(R.string.chk_healthy_n, 0), UiHelper.COL_TEAL));
            summary.addView(counts, new LinearLayout.LayoutParams(-1, -2));
            foot.addView(summary, new android.widget.FrameLayout.LayoutParams(-1, -2));
            steps = new LinearLayout(a);
            foot.addView(steps, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            card.addView(foot, new LinearLayout.LayoutParams(-1, -2));
            slot.addView(card, UiHelper.matchWrap(a, 14));
            Motion.enter(card, 0);
        }

        /** 60 → 90 → 120/144: asks PowerKeeper for each rate on Hyper120's own window and measures frames. */
        void sweep(int[] r) {
            rates = r;
            for (int fps : rates) {
                TextView c = Tabs.chip(a, fps + " Hz", UiHelper.COL_DIM);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) c.getLayoutParams();
                lp.setMargins(dp(3), 0, dp(3), 0);
                lp.height = dp(28);
                c.setGravity(Gravity.CENTER);
                steps.addView(c);
            }
            measure();
        }

        private void measure() {
            int fps = rates[i];
            FpsApplier.applyTargetFps(a, java.util.Collections.singleton(a.getPackageName()), fps);
            setWindowRate(fps);
            step(i, "", UiHelper.COL_PRIMARY, 0.22f);
            ring.testing(fps, s(R.string.check_full_sweep, fps));
            start = last = 0;
            n = 0;
            Choreographer.getInstance().postFrameCallback(this);
        }

        @Override public void doFrame(long t) {
            if (checkRun != this) return;
            if (a.isFinishing() || a.isDestroyed() || !slot.isAttachedToWindow()) { cancelCheck(); return; }
            if (start == 0) start = t;
            if (t - start > WARMUP_NS && last != 0 && n < dts.length) {
                long dt = t - last;
                if (dt > 0 && dt < 250_000_000L) dts[n++] = dt;
            }
            last = t;
            ring.frame(t, i, Math.min(1f, (t - start) / (float) RATE_NS), rates.length);
            if (t - start < RATE_NS) { Choreographer.getInstance().postFrameCallback(this); return; }

            int fps = rates[i];
            int hz = Math.round(DeviceInfo.activeHz(a));
            float measured = 0;
            if (n >= 10) {
                long[] sorted = java.util.Arrays.copyOf(dts, n);
                java.util.Arrays.sort(sorted);
                measured = 1e9f / sorted[n / 2];
            }
            boolean ok = hz >= fps - 1 && measured >= fps * 0.93f;
            results.add(new Item(G_SWEEP, ok, fps > 120, s(R.string.chk_sweep, fps),
                String.format(Locale.US, "%d Hz · %.1f FPS", hz, measured)));
            sweepLog.append(String.format(Locale.US, "%dHz → display %dHz, measured %.1f FPS%n", fps, hz, measured));
            step(i, ok ? "\u2713 " : "! ", ok ? UiHelper.COL_TEAL : fps > 120 ? UiHelper.COL_WARN : UiHelper.COL_ERROR, 0.12f);
            if (++i < rates.length) { measure(); return; }
            checkRun = null;
            restoreRate();
            finish();
        }

        /** Recolours one step chip: pending, being measured, or done with a mark. */
        private void step(int at, String mark, int color, float fill) {
            TextView c = (TextView) steps.getChildAt(at);
            c.setText(mark + rates[at] + " Hz");
            c.setTextColor(color);
            c.setBackground(UiHelper.pillBg(a, UiHelper.alpha(color, fill), UiHelper.alpha(color, fill * 2.5f), 99));
        }

        void finish() {
            int bad = 0, warn = 0, ok = 0;
            for (Item it : results) { if (it.ok) ok++; else if (it.warnOnly) warn++; else bad++; }
            int score = Math.round(100f * (ok + warn * 0.5f) / Math.max(1, results.size()));
            int color = score >= 90 ? UiHelper.COL_TEAL : score >= 70 ? UiHelper.COL_WARN : UiHelper.COL_ERROR;

            android.graphics.drawable.TransitionDrawable tint = new android.graphics.drawable.TransitionDrawable(
                new android.graphics.drawable.Drawable[]{card.getBackground(), UiHelper.glassTint(a, 28, color)});
            tint.setCrossFadeEnabled(true);
            card.setBackground(tint);
            card.setPadding(dp(16), dp(18), dp(16), dp(16));
            tint.startTransition(android.animation.ValueAnimator.areAnimatorsEnabled() ? 500 : 0);
            ring.finish(score, color, s(score >= 90 ? R.string.chk_excellent : score >= 70 ? R.string.chk_good : R.string.chk_fair));
            steps.setVisibility(View.GONE);
            passed.setText(s(R.string.chk_passed, ok, results.size()));
            counts.removeAllViews();
            counts.addView(Tabs.chip(a, "\u2713 " + s(R.string.chk_healthy_n, ok), UiHelper.COL_TEAL));
            if (warn + bad > 0) counts.addView(Tabs.chip(a, "! " + s(R.string.chk_attention_n, warn + bad), bad > 0 ? UiHelper.COL_ERROR : UiHelper.COL_WARN));
            summary.setVisibility(View.VISIBLE);
            Motion.enter(summary, 0);

            int[] gNames = {R.string.chk_g_setup, R.string.chk_g_sweep, R.string.chk_g_system, R.string.chk_g_security};
            for (int g = 0; g < gNames.length; g++) {
                LinearLayout group = null;
                for (Item it : results) {
                    if (it.group != g) continue;
                    if (group == null) {
                        slot.addView(Tabs.section(a, s(gNames[g])));
                        group = Tabs.kvCard(a);
                        slot.addView(group);
                    } else {
                        group.addView(UiHelper.divider(a, 0));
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
                    group.addView(r);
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
            slot.addView(act);
            again.setVisibility(View.VISIBLE);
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

    /**
     * Device score ring: twelve segments round a big number. While the sweep runs the segments fill as
     * rates finish, a comet circles them and the rate being measured sits in the middle; then it counts
     * up to the score. The sweep drives the redraws, one per frame, and onDraw allocates nothing.
     */
    private static final class ScoreRing extends View {
        private static final int SEGS = 12;
        private static final float GAP = 9f, EACH = 360f / SEGS, TAIL = 110f;
        /** How much of the ring the sweep fills; the score counts on from there. */
        private static final float SWEEP_FILL = 200f / 3f;
        private static final long LAP_NS = 1_300_000_000L, POP_NS = 280_000_000L;

        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG), lbl = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint comet = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private final float d;
        private final boolean moves = android.animation.ValueAnimator.areAnimatorsEnabled();   // "Remove animations"
        private String number = "", label;
        private float shown, angle, pop = 1f, headX, headY;
        private long popFrom;
        private boolean finished;
        private android.animation.ValueAnimator count;

        ScoreRing(android.content.Context c, String checking) {
            super(c);
            label = checking;
            d = c.getResources().getDisplayMetrics().density;
            for (Paint p : new Paint[]{track, arc, comet, halo}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(12 * d);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            comet.setStrokeCap(Paint.Cap.BUTT);
            halo.setStrokeCap(Paint.Cap.BUTT);
            halo.setStrokeWidth(22 * d);
            track.setColor(UiHelper.alpha(UiHelper.COL_TEXT, 0.08f));
            arc.setColor(UiHelper.alpha(UiHelper.COL_PRIMARY, 0.55f));
            dot.setColor(Theme.mix(UiHelper.COL_PRIMARY, 0xFFFFFFFF, 0.55f));
            big.setTextSize(52 * d); big.setTypeface(UiHelper.TF_DISPLAY); big.setColor(UiHelper.COL_TEXT); big.setTextAlign(Paint.Align.CENTER);
            small.setTextSize(14 * d); small.setTypeface(UiHelper.TF_BOLD); small.setColor(UiHelper.COL_MUTED); small.setTextAlign(Paint.Align.LEFT);
            lbl.setTextSize(13 * d); lbl.setTypeface(UiHelper.TF_BOLD); lbl.setColor(UiHelper.COL_PRIMARY); lbl.setTextAlign(Paint.Align.CENTER);
        }

        /** A new rate is being measured. */
        void testing(int rate, CharSequence description) {
            number = String.valueOf(rate);
            setContentDescription(description);
            popFrom = 0;
            pop = moves ? 0f : 1f;
            invalidate();
        }

        /** One sweep frame: {@code done} rates of {@code total} are finished, plus {@code part} of this one. */
        void frame(long t, int done, float part, int total) {
            shown = SWEEP_FILL * (done + (moves ? part : 0f)) / total;
            if (moves) {
                angle = (t % LAP_NS) * 360f / LAP_NS;
                if (popFrom == 0) popFrom = t;
                pop = Math.min(1f, (t - popFrom) / (float) POP_NS);
            }
            invalidate();   // a frame every vsync also keeps HyperOS from idling the panel
        }

        void finish(int score, int color, String result) {
            finished = true;
            label = result;
            setContentDescription(score + "/100, " + result);
            arc.setColor(color);
            arc.setShadowLayer(8 * d, 0, 0, UiHelper.alpha(color, 0.6f));
            lbl.setColor(color);
            number = String.valueOf(Math.round(shown));
            count = android.animation.ValueAnimator.ofFloat(shown, score);
            count.setDuration(1100);
            count.setInterpolator(Motion.EASE_OUT);
            count.addUpdateListener(x -> {
                shown = (Float) x.getAnimatedValue();
                number = String.valueOf(Math.round(shown));
                invalidate();
            });
            count.start();
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (count != null) count.end();
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            float pad = track.getStrokeWidth() + 6 * d;
            oval.set(pad, pad, w - pad, h - pad);
            int c = UiHelper.COL_PRIMARY, clear = UiHelper.alpha(c, 0f);
            android.graphics.SweepGradient tail = new android.graphics.SweepGradient(w / 2f, h / 2f,
                new int[]{clear, c, clear}, new float[]{0f, TAIL / 360f, 1f});
            comet.setShader(tail);
            halo.setShader(tail);
            halo.setAlpha(70);
            headX = w / 2f + oval.width() / 2f * (float) Math.cos(Math.toRadians(TAIL));
            headY = h / 2f + oval.height() / 2f * (float) Math.sin(Math.toRadians(TAIL));
            head.setShader(new android.graphics.RadialGradient(0, 0, 17 * d, UiHelper.alpha(c, 0.7f), clear,
                android.graphics.Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            for (int i = 0; i < SEGS; i++) {
                float start = -90 + i * EACH + GAP / 2;
                float frac = Math.max(0, Math.min(1, shown / 100f * SEGS - i));
                c.drawArc(oval, start, EACH - GAP, false, track);
                if (frac > 0) c.drawArc(oval, start, (EACH - GAP) * frac, false, arc);
            }
            if (!finished && moves) {
                c.save();
                c.rotate(angle - 90, cx, cy);
                c.drawArc(oval, 0, TAIL, false, halo);
                c.drawArc(oval, 0, TAIL, false, comet);
                c.translate(headX, headY);
                c.drawCircle(0, 0, 17 * d, head);
                c.drawCircle(0, 0, 6 * d, dot);
                c.restore();
            }
            String unit = finished ? "/100" : " Hz";
            float half = small.measureText(unit) / 2f;
            c.save();
            if (!finished) {   // a new rate pops in
                float scale = 1f + 0.22f * (1f - pop) * (1f - pop);
                c.scale(scale, scale, cx, cy - 10 * d);
            }
            c.drawText(number, cx - half, cy + 8 * d, big);
            c.drawText(unit, cx + big.measureText(number) / 2f - half + 2, cy + 8 * d, small);
            c.restore();
            c.drawText(label, cx, cy + 34 * d, lbl);
        }
    }
}
