package com.custom.game120hz;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The game profiles page, a game's "When this game opens" block, and the pieces they share with other settings pages. */
final class GamePages {
    private GamePages() {}

    static AlertDialog.Builder dialog(HomeActivity h) {
        return new AlertDialog.Builder(h, UiHelper.LIGHT ? android.R.style.Theme_Material_Light_Dialog_Alert
            : android.R.style.Theme_Material_Dialog_Alert);
    }

    static LinearLayout page(HomeActivity h, int title, int sub) {
        LinearLayout c = new LinearLayout(h);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(h, h.getString(title), 28, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView t = UiHelper.text(h, h.getString(sub), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        t.setLineSpacing(UiHelper.dp(h, 3), 1f);
        t.setPadding(0, UiHelper.dp(h, 6), 0, UiHelper.dp(h, 4));
        c.addView(t);
        return c;
    }

    static LinearLayout listCard(HomeActivity h) {
        LinearLayout card = UiHelper.card(h);
        card.setPadding(UiHelper.dp(h, 14), UiHelper.dp(h, 2), UiHelper.dp(h, 14), UiHelper.dp(h, 2));
        return card;
    }

    /** change returns false to refuse the new state; the switch then goes back. */
    static LinearLayout switchRow(HomeActivity h, int icon, int color, String title, String sub, boolean on, Predicate<Boolean> change) {
        Switch sw = UiHelper.styledSwitch(h);
        sw.setChecked(on);
        boolean[] reverting = {false};
        sw.setOnCheckedChangeListener((b, v) -> {
            if (reverting[0] || change.test(v)) return;
            reverting[0] = true;
            b.setChecked(!v);
            reverting[0] = false;
        });
        LinearLayout r = UiHelper.row(h, icon, color, title, sub, sw, null);
        r.setOnClickListener(v -> sw.toggle());
        return r;
    }

    static void note(HomeActivity h, LinearLayout c, int text, int color) {
        TextView t = UiHelper.text(h, h.getString(text), 12.5f, color, UiHelper.TF_REGULAR);
        t.setLineSpacing(UiHelper.dp(h, 3), 1f);
        t.setPadding(UiHelper.dp(h, 6), UiHelper.dp(h, 12), UiHelper.dp(h, 6), 0);
        c.addView(t);
    }

    // ---------------------------------------------------------------- game profiles

    static void profiles(HomeActivity h) {
        LinearLayout c = page(h, R.string.auto_title, R.string.auto_sub);
        LinearLayout card = listCard(h);
        card.addView(switchRow(h, R.drawable.ui_gamepad, UiHelper.COL_PRIMARY, h.getString(R.string.auto_switch),
            h.getString(R.string.auto_switch_sub, GameWatcher.profileCount(h)), GameWatcher.profilesOn(h), v -> {
                if (v && !needsForeground(h)) return false;
                GameWatcher.setProfilesOn(h, v);
                return true;
            }));
        Plus.profileRows(h, card);
        card.addView(UiHelper.divider(h, 58));
        card.addView(accessRow(h));
        c.addView(card);
        if (!FpsApplier.isAutoEnabled(h)) note(h, c, R.string.auto_needs_bg, UiHelper.COL_WARN);
        LinearLayout games = new LinearLayout(h);
        games.setOrientation(LinearLayout.VERTICAL);
        c.addView(games);
        note(h, c, R.string.auto_how, UiHelper.COL_DIM);
        TextView go = UiHelper.button(h, h.getString(R.string.auto_pick), R.drawable.ui_grid, false, v -> h.openApps());
        ((LinearLayout.LayoutParams) go.getLayoutParams()).topMargin = UiHelper.dp(h, 14);
        c.addView(go);
        h.fillSelectedGames(games);
        Subpages.Handle page = Subpages.open(h, c);
        Runnable refill = () -> { if (page.isTop()) h.fillSelectedGames(games); };   // back from a game's page: its rate may differ
        page.onStack = refill;
        h.appsListener = refill;
        page.setOnDismissListener(d -> { if (h.appsListener == refill) h.appsListener = null; });
    }

    private static final String ACCESS = "access_row";

    private static LinearLayout accessRow(HomeActivity h) {
        boolean usage = Foreground.usageAccess(h), shell = Shell.ready(h);
        LinearLayout r = UiHelper.row(h, R.drawable.ui_eye, usage || shell ? UiHelper.COL_TEAL : UiHelper.COL_WARN, h.getString(R.string.auto_access),
            h.getString(usage ? R.string.auto_access_on : shell ? R.string.auto_access_shizuku : R.string.auto_access_off), null, v -> askUsage(h));
        r.setTag(ACCESS);
        return r;
    }

    /** Back from the system screen: show whether usage access was allowed. */
    static void refreshAccess(HomeActivity h) {
        View old = h.getWindow().getDecorView().findViewWithTag(ACCESS);
        if (old == null) return;
        ViewGroup card = (ViewGroup) old.getParent();
        int at = card.indexOfChild(old);
        card.removeViewAt(at);
        card.addView(accessRow(h), at, old.getLayoutParams());
    }

    static boolean needsForeground(HomeActivity h) {
        if (Foreground.available(h)) return true;
        askUsage(h);
        return false;
    }

    /** Says what usage access is used for before opening the system screen (Play's prominent-disclosure rule). */
    private static void askUsage(HomeActivity h) {
        dialog(h).setTitle(R.string.auto_access)
            .setMessage(R.string.auto_disclosure)
            .setPositiveButton(R.string.auto_disclosure_ok, (d, w) -> {
                UiHelper.openSettings(h, new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + h.getPackageName())),
                    new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            })
            .setNegativeButton(R.string.dlg_cancel, null).show();
    }

    /** "When this game opens" block on the game's own page. */
    static void gameSection(HomeActivity h, LinearLayout c, String pkg) {
        TextView l = UiHelper.overline(h, h.getString(R.string.auto_when_opens), UiHelper.COL_DIM);
        l.setPadding(UiHelper.dp(h, 2), UiHelper.dp(h, 20), 0, 0);
        c.addView(l);
        LinearLayout card = listCard(h);
        LinearLayout[] row = new LinearLayout[1];
        row[0] = UiHelper.row(h, R.drawable.ui_layers, UiHelper.COL_ACCENT_2, h.getString(R.string.auto_overlay),
            overlayName(h, GameWatcher.overlayFor(h, pkg)), null, v -> {
                List<Integer> ids = new ArrayList<>();
                ids.add(GameWatcher.OVERLAY_KEEP);
                ids.add(GameWatcher.OVERLAY_HIDE);
                for (OverlaySkin k : OverlayService.skins()) if (k.allowed(h)) ids.add(k.id);
                String[] names = new String[ids.size()];
                for (int i = 0; i < names.length; i++) names[i] = overlayName(h, ids.get(i));
                dialog(h).setTitle(R.string.auto_overlay).setItems(names, (d, w) -> {
                    GameWatcher.setGame(h, pkg, ids.get(w), GameWatcher.recordFor(h, pkg));
                    UiHelper.subtitleOf(row[0]).setText(names[w]);
                    hint(h);
                }).show();
            });
        card.addView(row[0]);
        Plus.gameRows(h, card, pkg);
        c.addView(card);
    }

    static void hint(HomeActivity h) {
        if (!GameWatcher.profilesOn(h)) Toast.makeText(h, h.getString(R.string.auto_turn_on), Toast.LENGTH_LONG).show();
    }

    private static String overlayName(HomeActivity h, int id) {
        if (id == GameWatcher.OVERLAY_HIDE) return h.getString(R.string.auto_overlay_hide);
        for (OverlaySkin k : OverlayService.skins()) if (k.id == id) return h.getString(k.nameRes);
        return h.getString(R.string.auto_overlay_keep);
    }
}
