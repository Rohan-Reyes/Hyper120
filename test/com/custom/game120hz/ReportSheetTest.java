package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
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
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

/** The report sheet never offers "stuck at 60" when nothing above 60 was asked for. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class ReportSheetTest {
    private ActivityController<HomeActivity> c;
    private HomeActivity h;

    private void install(String pkg) {
        PackageInfo i = new PackageInfo();
        i.packageName = pkg;
        i.applicationInfo = new ApplicationInfo();
        i.applicationInfo.packageName = pkg;
        Shadows.shadowOf(h.getPackageManager()).installPackage(i);
    }

    @Before public void open() {
        FpsApplier.setOnboarded(RuntimeEnvironment.getApplication());
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        h = c.get();
        ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
        install("com.miui.powerkeeper");
    }

    @After public void close() { if (c != null) c.pause().stop().destroy(); }

    private static boolean shows(View v, String text) {
        if (v instanceof TextView && v.isShown() && ((TextView) v).getText().toString().contains(text)) return true;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            if (shows(((ViewGroup) v).getChildAt(i), text)) return true;
        }
        return false;
    }

    private static View sheet() {
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("no dialog", d);
        return d.getWindow().getDecorView();
    }

    /** Opens the sheet for a game and says whether "No, stuck at 60" is on it. */
    private boolean stuckOffered(String pkg, boolean ticked, int rate, boolean sentOne) throws Exception {
        install(pkg);
        FpsApplier.savePackages(h, ticked ? Collections.singleton(pkg) : Collections.<String>emptySet());
        FpsApplier.setGameFps(h, pkg, rate);
        if (sentOne) FpsApplier.applyTargetFps(h, Collections.singleton(pkg), rate);
        ReflectionHelpers.setField(h, "selectedPackages",
            new java.util.LinkedHashSet<String>(ticked ? Collections.singleton(pkg) : Collections.<String>emptySet()));
        return opened(pkg);
    }

    private boolean opened(String pkg) throws Exception {
        Class<?> entry = Class.forName("com.custom.game120hz.HomeActivity$AppEntry");
        java.lang.reflect.Constructor<?> make = entry.getDeclaredConstructors()[0];
        make.setAccessible(true);
        Object e = make.newInstance("Game", pkg, new android.graphics.drawable.ColorDrawable(0), true, false);
        ReflectionHelpers.callInstanceMethod(h, "showReportSheet", ReflectionHelpers.ClassParameter.from((Class) entry, e));
        ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS);
        View decor = sheet();
        assertTrue("sheet is open", shows(decor, h.getString(R.string.report_unsure)));
        return shows(decor, h.getString(R.string.report_no));
    }

    @Test public void offeredWhenAskedAbove60AndSent() throws Exception {
        assertTrue(stuckOffered("com.example.good", true, 120, true));
        assertTrue(shows(sheet(), h.getString(R.string.report_yes)));
    }

    @Test public void hiddenWhenTargetIs60() throws Exception {
        assertFalse(stuckOffered("com.example.at60", true, 60, true));
        assertTrue(shows(sheet(), h.getString(R.string.report_next_pick_rate)));
        assertFalse("works above 60", shows(sheet(), h.getString(R.string.report_yes)));
    }

    @Test public void hiddenWhenGameUnticked() throws Exception {
        assertFalse(stuckOffered("com.example.unticked", false, 120, true));
        assertFalse("works above 60", shows(sheet(), h.getString(R.string.report_yes)));
    }

    @Test public void hiddenWhenNothingWasSent() throws Exception {
        assertFalse(stuckOffered("com.example.unsent", true, 120, false));
        assertTrue(shows(sheet(), h.getString(R.string.game_check_apply_guide)));
        assertTrue(shows(sheet(), h.getString(R.string.report_yes)));
    }

    @Test public void hiddenForRoblox() throws Exception {
        assertFalse(stuckOffered("com.roblox.client", true, 120, true));
        assertTrue(shows(sheet(), h.getString(R.string.game_check_capped60_guide)));
        assertFalse("works above 60", shows(sheet(), h.getString(R.string.report_yes)));
    }

    @Test public void rule() {
        FpsApplier.SentRequest s120 = new FpsApplier.SentRequest(120), s60 = new FpsApplier.SentRequest(60);
        assertTrue(HomeActivity.canReportStuck(true, false, 120, s120));
        assertFalse(HomeActivity.canReportStuck(false, false, 120, s120));
        assertFalse(HomeActivity.canReportStuck(true, true, 120, s120));
        assertFalse(HomeActivity.canReportStuck(true, false, 60, s120));
        assertFalse(HomeActivity.canReportStuck(true, false, 120, null));
        assertFalse(HomeActivity.canReportStuck(true, false, 120, s60));
    }

    @Test public void worksNeedsARateAbove60() {
        assertTrue(HomeActivity.canReportWorks(true, false, 120, 0, 0));
        assertTrue(HomeActivity.canReportWorks(true, false, 120, 120, 120));
        assertFalse("60 Hz screen or target", HomeActivity.canReportWorks(true, false, 60, 0, 0));
        assertFalse("the check saw 60", HomeActivity.canReportWorks(true, false, 120, 120, 60));
        assertFalse(HomeActivity.canReportWorks(false, false, 120, 0, 0));
        assertFalse(HomeActivity.canReportWorks(true, true, 120, 0, 0));
    }
}
