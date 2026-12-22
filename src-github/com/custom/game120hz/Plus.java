package com.custom.game120hz;

import android.app.Activity;
import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Extension points the shared code calls. The open-source build adds nothing here. */
final class Plus {
    static final boolean STORE = false;
    static final int[] BANNER = {R.string.about_coffee, R.string.about_coffee_sub};   // support banner on Home
    private static final int[] ACCENT = {Theme.SKY, Theme.INDIGO};

    private Plus() {}

    static void init(Activity a) {}
    static void resume(Activity a) {}
    static void glassChanged(Activity a) {}
    static void pause(Activity a) {}
    static void celebrate(Activity a) {}
    static View banner(HomeActivity h) {
        LinearLayout c = new LinearLayout(h);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(h.buildCoffeeBanner());
        c.addView(teaserRow(h));
        return c;
    }

    static final String BETA_URL = "https://hyper120.aten-systems.site/beta/";

    /** One line on Home, so the app list still starts on the first screen; the full card is on Features. */
    private static View teaserRow(HomeActivity h) {
        LinearLayout c = new LinearLayout(h);
        c.setGravity(android.view.Gravity.CENTER_VERTICAL);
        c.setLayoutParams(UiHelper.matchWrap(h, 8));
        c.setPadding(h.dp(16), h.dp(11), h.dp(14), h.dp(11));
        c.setBackground(UiHelper.ripple(h, UiHelper.glassTint(h, 20, UiHelper.COL_TEAL), 20));
        c.setOnClickListener(v -> UiHelper.openUrl(h, BETA_URL));
        c.addView(UiHelper.text(h, h.getString(R.string.beta_title), 14, UiHelper.COL_TEXT, UiHelper.TF_BOLD), new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(UiHelper.text(h, h.getString(R.string.beta_join), 13, UiHelper.COL_TEAL, UiHelper.TF_BOLD));
        return c;
    }

    /** The Google Play version is coming: a page on our site takes the sign-up, the app itself sends nothing. */
    static View teaser(HomeActivity h) {
        LinearLayout c = UiHelper.card(h);
        c.setPadding(h.dp(16), h.dp(14), h.dp(16), h.dp(14));
        c.setBackground(UiHelper.glassTint(h, 22, UiHelper.COL_TEAL));
        c.addView(UiHelper.text(h, h.getString(R.string.beta_title), 16, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView s = UiHelper.text(h, h.getString(R.string.beta_body), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        s.setPadding(0, h.dp(5), 0, 0);
        c.addView(s);
        TextView b = UiHelper.button(h, h.getString(R.string.beta_join), 0, false, v -> UiHelper.openUrl(h, BETA_URL));
        ((LinearLayout.LayoutParams) b.getLayoutParams()).topMargin = h.dp(12);
        c.addView(b);
        return c;
    }
    static void verified(Activity a) {}
    static void booted(Context c) {}
    static void openStore(Activity a) { UiHelper.openUrl(a, UiHelper.BUY_ME_A_COFFEE_URL); }
    static void bindBadge(Activity a, TextView badge) { badge.setVisibility(View.GONE); }
    static View[] featureTiles(HomeActivity h, int group) { return new View[0]; }
    static void gameSheet(HomeActivity h, LinearLayout c, String pkg, String label, Drawable icon) {}
    static void onActivityResult(Activity a, int request, Uri uri) {}
    static View debloatRow(HomeActivity h, Subpages.Handle[] page) { return null; }

    static int iconPreview(Context c) { return R.mipmap.ic_launcher; }
    static void appearance(Activity a, LinearLayout card) {}
    static View supportRow(Activity a, View.OnClickListener open) { return null; }
    static View supportSection(Activity a) { return null; }
    static View backupSection(Activity a) { return null; }
    static boolean backupLocked(Context c) { return false; }
    static int[][] changelog(int[] current) { return new int[][]{current}; }
    static void refreshWall(Activity a, Runnable changed) {}
    static View setupWall(Activity a) { return null; }

    static String lookKey(Context c) { return ""; }
    static int[] accent(Context c) { return ACCENT; }
    static boolean amoled(Context c) { return false; }
    static void drawBackdrop(Canvas c, Rect b) {}
    static int widgetLayout(Context c) { return R.layout.widget_hyper120; }
    static boolean widgetIconToggle(Context c) { return false; }

    static OverlaySkin[] skins() { return new OverlaySkin[0]; }
    static void overlayPage(HomeActivity h, LinearLayout c, Subpages.Handle[] holder, Runnable redraw) {}
    static OverlayService.Look overlayLook(Context c) { return new OverlayService.Look(); }
    static java.util.List<String> overlayParts(Context c, FpsMonitor.Sample s) { return null; }
    static void overlayActions(Context c, Notification.Builder b) {}
    static void overlayAction(OverlayService s, String action) {}
    static void overlayStopped(Context c) {}
    static void onSample(OverlayService s, FpsMonitor.Sample sample) {}

    static int cap(Context c, int rate) { return rate; }
    static void watchTick(Context c) {}
    static boolean autoRecord(Context c) { return false; }
    static void gameOpened(Context c, String pkg, boolean profiles) {}
    static void gameClosed(Context c) {}
    static void profileRows(HomeActivity h, LinearLayout card) {}
    static void gameRows(HomeActivity h, LinearLayout card, String pkg) {}
    static void serviceTick(Service s) {}
    static void automation(Context c, Bundle extras) {}
}
