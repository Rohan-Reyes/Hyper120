package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import java.util.List;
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
import org.robolectric.shadows.ShadowBuild;

/** The debloater's screen: ticks, locks and the command behind the floating button. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class DebloatPageTest {
    private Application app;
    private ActivityController<HomeActivity> c;
    private DebloatPage page;
    private List<Debloat.Pkg> l;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        FpsApplier.setOnboarded(app);
    }

    @After public void close() { if (c != null) c.pause().stop().destroy(); }

    private static final String BUILT_IN = "package:com.miui.daemon\npackage:com.miui.cloudbackup\npackage:com.miui.home\n"
        + "package:com.miui.powerkeeper\npackage:com.miui.securitycenter\npackage:com.facebook.services\n";

    private void open(String brand, boolean known) {
        ShadowBuild.setManufacturer(brand);
        ShadowBuild.setBrand(brand);
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        c.get().showTab(HomeActivity.TAB_FEATURES);
        settle();
        l = Debloat.catalog(app);
        if (known) {
            String inst = BUILT_IN + "package:com.miui.notes\n";
            assertTrue(Debloat.applyStatus(l, "@ALL\n" + inst + "package:com.miui.bugreport\n@INST\n" + inst + "@DIS\n@SYS\n" + BUILT_IN
                + "package:com.miui.bugreport\n@USE\nHOME:com.miui.home\nIME:null\n@END"));
        }
        page = new DebloatPage(c.get(), c.get().tools());
        page.set(l, known);
        page.show();
        settle();
    }

    private void settle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2)); }
    private View find(String t) { return ScreensTest.find(c.get().getWindow().getDecorView(), t); }

    private void tap(String name) {
        View v = find(name);
        assertNotNull(name, v);
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        settle();
    }

    private void shoot(String n) throws Exception { ScreensTest.shoot(c.get(), n); }

    @Test public void ticksShowTheButtonAndLocksDoNot() throws Exception {
        open("Xiaomi", true);
        String one = app.getString(R.string.debloat_remove) + " (1)", two = app.getString(R.string.debloat_remove) + " (2)";
        assertNull(find("Compass"));       // not on this phone
        tap("System launcher");            // in use
        tap("Security");                   // bootloop
        assertNull(find(one));
        tap("System Daemon");
        assertNotNull(find(one));
        tap("Notes");
        assertNotNull(find(two));
        shoot("debloat-installed");
        tap("Notes");
        assertNotNull(find(one));
        tap(app.getString(R.string.debloat_removed));
        assertNull(find("System Daemon"));
        tap("Bug Report");
        assertNotNull(find(app.getString(R.string.debloat_restore) + " (1)"));
        shoot("debloat-removed");
    }

    /** Without Shizuku nobody knows what was removed, so "nothing removed yet" would be a guess. */
    @Test public void unknownStateOffersEveryRestoreCommand() {
        open("Xiaomi", false);
        tap(app.getString(R.string.debloat_removed));
        assertNull(find(app.getString(R.string.debloat_none_removed)));
        assertNotNull(find(app.getString(R.string.debloat_unknown_removed)));
        tap("System Daemon");
        tap(app.getString(R.string.debloat_restore) + " (1)");
        View sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertNotNull(ScreensTest.find(sheet, "install-existing --user 0 com.miui.daemon"));
    }

    @Test public void theButtonHidesUnderAnotherPage() {
        open("Xiaomi", true);
        tap("System Daemon");
        String one = app.getString(R.string.debloat_remove) + " (1)";
        assertNotNull(find(one));
        ToolsTab.showShizukuSetup(c.get());
        settle();
        assertNull(find(one));
        c.get().subpageHost().back();
        settle();
        assertNotNull(find(one));
    }

    @Test public void onlyBuiltInAppsAreRemoved() {
        open("Xiaomi", true);
        List<Debloat.Pkg> sel = new java.util.ArrayList<>();
        for (Debloat.Pkg p : l) if (p.pkg.equals("com.miui.daemon") || p.pkg.equals("com.miui.notes")) sel.add(p);
        assertEquals("pm uninstall -k --user 0 com.miui.daemon; pm disable-user --user 0 com.miui.notes", DebloatPage.command(sel, true));
        assertFalse(DebloatPage.command(sel, false).contains("uninstall"));
    }

    @Test public void otherBrands() throws Exception {
        open("samsung", true);
        assertNotNull(find("Facebook Services"));
        assertNull(find("System Daemon"));
        shoot("debloat-samsung");
        c.pause().stop().destroy();
        open("samsung", false);
        assertNull("nothing is guessed without Shizuku", find("Facebook Services"));
    }
}
