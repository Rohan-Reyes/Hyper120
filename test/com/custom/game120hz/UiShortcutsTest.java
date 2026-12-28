package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.view.View;
import android.view.ViewGroup;
import java.util.Collections;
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
import org.robolectric.shadows.ShadowPackageManager;

/** The shortcuts to things that used to be several taps, or a long press, away. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class UiShortcutsTest {
    private static final String GAME = "com.example.game";
    private Context x;
    private ActivityController<HomeActivity> c;
    private HomeActivity h;

    @Before public void setUp() {
        x = RuntimeEnvironment.getApplication();
        FpsApplier.setOnboarded(x);
        PackageInfo i = new PackageInfo();
        i.packageName = GAME;
        i.applicationInfo = new ApplicationInfo();
        i.applicationInfo.packageName = GAME;
        i.applicationInfo.nonLocalizedLabel = "Example Game";
        ShadowPackageManager pm = Shadows.shadowOf(x.getPackageManager());
        pm.installPackage(i);
        ComponentName main = new ComponentName(GAME, "Main");
        pm.addActivityIfNotPresent(main);
        IntentFilter f = new IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(main, f);
        FpsApplier.savePackages(x, Collections.singleton(GAME));
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        h = c.get();
        ScreensTest.settle();
    }

    @After public void tearDown() {
        GameWatcher.stop();
        if (c != null) c.pause().stop().destroy();
    }

    private View decor() { return h.getWindow().getDecorView(); }

    @Test public void aSelectedGameOpensItsSettingsFromGameProfiles() throws Exception {
        GamePages.profiles(h);
        View name = null;
        for (int t = 0; t < 40 && name == null; t++) {   // the app list loads on a background thread
            ScreensTest.settle();
            name = ScreensTest.find(h.getWindow().getDecorView().findViewById(android.R.id.content), "Example Game");
            if (name != null && ScreensTest.find(decor(), x.getString(R.string.auto_pick)) == null) name = null;
            if (name == null) Thread.sleep(50);
        }
        assertNotNull(name);
        assertNotNull(ScreensTest.find(decor(), x.getString(R.string.rate_default)));
        ScreensTest.shoot(h, "auto-games");
        View row = name;
        while (!row.hasOnClickListeners()) row = (View) row.getParent();
        row.performClick();
        ScreensTest.settle();
        assertNotNull(ScreensTest.find(decor(), x.getString(R.string.dlg_rate_title).toUpperCase()));
        FpsApplier.setGameFps(x, GAME, 90);
        h.subpageHost().back();
        ScreensTest.settle();
        assertNotNull("the list shows the new rate", ScreensTest.find(decor(), "90 Hz"));
    }

    @Test public void helpReplaysTheTourAndOffersTheTile() throws Exception {
        h.showTab(HomeActivity.TAB_ABOUT);
        ScreensTest.settle();
        assertNotNull(ScreensTest.find(decor(), x.getString(R.string.help_tile)));
        ScreensTest.shoot(h, "about-help");
        ScreensTest.tap(h, R.string.help_tour);
        ScreensTest.settle();
        assertTrue(Tour.showing());
        Tour.back();
    }

    @Test @Config(sdk = 27) public void olderPhonesHaveNoTileRow() {
        h.showTab(HomeActivity.TAB_ABOUT);
        ScreensTest.settle();
        assertNull(ScreensTest.find(decor(), x.getString(R.string.help_tile)));
    }

    @Test public void theDeviceDrawingSaysWhatItOpens() throws Exception {
        h.showTab(HomeActivity.TAB_DEVICE);
        ScreensTest.shoot(h, "device-hint");
        assertNotNull(ScreensTest.find(decor(), x.getString(R.string.phones_hint)));
    }

    @Test public void overlayStylesSitTwoToARow() throws Exception {
        h.showOverlaySheet();
        ScreensTest.shoot(h, "overlay-grid");
        View first = ScreensTest.find(decor(), x.getString(OverlayService.skins().get(0).nameRes));
        View second = ScreensTest.find(decor(), x.getString(OverlayService.skins().get(1).nameRes));
        assertNotNull(first);
        assertNotNull(second);
        assertSame(first.getParent(), second.getParent());
        assertTrue(((ViewGroup) first.getParent()).getChildCount() == 2);
    }

    /** 1.3x text: the pages with new controls, for a look. */
    @Test @Config(fontScale = 1.3f) public void largeText() throws Exception {
        String[] names = {"features", "device", "about"};
        int[] tabs = {HomeActivity.TAB_FEATURES, HomeActivity.TAB_DEVICE, HomeActivity.TAB_ABOUT};
        for (int i = 0; i < tabs.length; i++) {
            h.showTab(tabs[i]);
            ScreensTest.shoot(h, "large-" + names[i]);
        }
        h.showOverlaySheet();
        ScreensTest.shoot(h, "large-overlay");
    }
}
