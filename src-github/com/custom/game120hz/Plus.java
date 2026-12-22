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
    static void pause(Activity a) {}
    static void celebrate(Activity a) {}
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
