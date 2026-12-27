package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.widget.LinearLayout;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** Automatic game profiles are free: these run in both builds, with nothing bought. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class GameProfilesTest {
    private static final String GAME = "com.mobile.legends", OTHER = "com.example.chat";
    private Context x;
    private ActivityController<HomeActivity> c;

    @Before public void setUp() {
        x = RuntimeEnvironment.getApplication();
        FpsApplier.setOnboarded(x);
        for (String p : new String[]{GAME, OTHER}) {
            PackageInfo i = new PackageInfo();
            i.packageName = p;
            i.applicationInfo = new ApplicationInfo();
            i.applicationInfo.packageName = p;
            Shadows.shadowOf(x.getPackageManager()).installPackage(i);
        }
        FpsApplier.savePackages(x, Collections.singleton(GAME));
        GameCaps.init(x);
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    }

    @After public void tearDown() {
        GameWatcher.stop();
        if (c != null) c.pause().stop().destroy();
    }

    private void usageAccess() { usageAccess(AppOpsManager.MODE_ALLOWED); }

    private void usageAccess(int mode) {
        Shadows.shadowOf((AppOpsManager) x.getSystemService(Context.APP_OPS_SERVICE))
            .setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), x.getPackageName(), mode);
    }

    private void front(String pkg) {
        UsageStatsManager m = (UsageStatsManager) x.getSystemService(Context.USAGE_STATS_SERVICE);
        Shadows.shadowOf(m).addEvent(pkg, System.currentTimeMillis(), UsageEvents.Event.MOVE_TO_FOREGROUND);
        android.os.SystemClock.sleep(1);
        try { Thread.sleep(20); } catch (InterruptedException ignored) {}   // usage events use the real clock, not the looper's
    }

    private static void idle(long s) { ShadowLooper.idleMainLooper(s, TimeUnit.SECONDS); }

    @Test public void overlayChoiceIsAppliedAndRestored() {
        usageAccess();
        OverlayService.setStyle(x, OverlaySkin.MINI);
        GameWatcher.setGame(x, GAME, OverlaySkin.COMPACT, false);
        GameWatcher.setProfilesOn(x, true);
        front(OTHER);
        GameWatcher.start(x);
        idle(10);
        assertFalse(OverlayService.isOn(x));
        front(GAME);
        idle(7);
        assertTrue(OverlayService.isOn(x));
        assertEquals(OverlaySkin.COMPACT, OverlayService.style(x));
        front(OTHER);
        idle(4);
        assertTrue("a pop-up over the game doesn't end it", OverlayService.isOn(x));
        idle(12);
        assertFalse(OverlayService.isOn(x));
        assertEquals(OverlaySkin.MINI, OverlayService.style(x));
    }

    @Test public void hideComesBackAfterTheGame() {
        usageAccess();
        OverlayService.setOn(x, true);
        GameWatcher.setGame(x, GAME, GameWatcher.OVERLAY_HIDE, false);
        GameWatcher.setProfilesOn(x, true);
        front(GAME);
        GameWatcher.start(x);
        idle(7);
        assertFalse(OverlayService.isOn(x));
        GameWatcher.setProfilesOn(x, false);   // switching profiles off puts it back at once
        assertTrue(OverlayService.isOn(x));
    }

    /** Starting the overlay and stopping it at once makes Android kill the app. */
    @Test public void hiddenGameToHiddenGameNeverStartsTheOverlay() {
        usageAccess();
        FpsApplier.savePackages(x, new java.util.HashSet<>(java.util.Arrays.asList(GAME, OTHER)));
        OverlayService.setOn(x, true);
        GameWatcher.setGame(x, GAME, GameWatcher.OVERLAY_HIDE, false);
        GameWatcher.setGame(x, OTHER, GameWatcher.OVERLAY_HIDE, false);   // not a known game: its profile is enough
        GameWatcher.setProfilesOn(x, true);
        front(GAME);
        GameWatcher.start(x);
        idle(7);
        assertFalse(OverlayService.isOn(x));
        Shadows.shadowOf((android.app.Application) x).clearStartedServices();
        front(OTHER);
        idle(15);
        assertFalse(OverlayService.isOn(x));
        for (Intent i; (i = Shadows.shadowOf((android.app.Application) x).getNextStartedService()) != null; ) {
            assertNotEquals(OverlayService.class.getName(), i.getComponent().getClassName());
        }
        front("com.example.launcher");
        idle(15);
        assertTrue("back as it was before the first game", OverlayService.isOn(x));
    }

    @Test public void aSwitchMadeDuringTheGameStays() {
        usageAccess();
        OverlayService.setOn(x, true);
        GameWatcher.setGame(x, GAME, OverlaySkin.COMPACT, false);
        GameWatcher.setProfilesOn(x, true);
        front(GAME);
        GameWatcher.start(x);
        idle(7);
        OverlayService o = Robolectric.buildService(OverlayService.class).create().get();
        o.onStartCommand(new Intent(x, OverlayService.class).setAction(OverlayService.ACTION_STOP), 0, 1);
        front(OTHER);
        idle(15);
        assertFalse(OverlayService.isOn(x));
    }

    @Test public void theSwitchAsksForDetectionFirst() {
        usageAccess(AppOpsManager.MODE_IGNORED);
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        HomeActivity h = c.get();
        ScreensTest.settle();
        h.showTab(HomeActivity.TAB_FEATURES);
        ScreensTest.tap(h, R.string.mini_auto);
        assertFalse(h.subpageHost().isEmpty());
        ScreensTest.tap(h, R.string.auto_switch);
        assertFalse(GameWatcher.profilesOn(h));
        assertTrue("the disclosure comes before the system screen", ShadowDialog.getLatestDialog().isShowing());
        ShadowDialog.getLatestDialog().dismiss();
        usageAccess();
        ScreensTest.tap(h, R.string.auto_switch);
        assertTrue(GameWatcher.profilesOn(h));
    }

    @Test public void aGamesOwnPageOffersTheFreeChoices() {
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        HomeActivity h = c.get();
        LinearLayout box = new LinearLayout(h);
        box.setOrientation(LinearLayout.VERTICAL);
        GamePages.gameSection(h, box, GAME);
        h.setContentView(box);
        ScreensTest.settle();
        ScreensTest.tap(h, R.string.auto_overlay);
        android.app.AlertDialog d = (android.app.AlertDialog) ShadowDialog.getLatestDialog();
        assertEquals(4, d.getListView().getAdapter().getCount());   // keep, hide, Mini, Compact
        Shadows.shadowOf(d).clickOnItem(3);
        ScreensTest.settle();
        assertEquals(OverlaySkin.COMPACT, GameWatcher.overlayFor(h, GAME));
    }
}
