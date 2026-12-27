package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.Switch;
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
import org.robolectric.util.ReflectionHelpers;

/** What changed while the app was in the background shows when it comes back, and is not overwritten. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class HomeStateTest {
    private Application app;
    private ActivityController<?> c;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        FpsApplier.setOnboarded(app);
        FpsApplier.setAutoAddGamesEnabled(app, false);
        FpsApplier.savePackages(app, Collections.emptySet());
        install("com.example.first", "First Game");
    }

    @After public void close() { if (c != null) c.pause().stop().destroy(); }

    private void install(String pkg, String label) {
        PackageInfo p = new PackageInfo();
        p.packageName = pkg;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = pkg;
        p.applicationInfo.name = label;
        p.applicationInfo.nonLocalizedLabel = label;
        p.applicationInfo.category = ApplicationInfo.CATEGORY_GAME;
        Shadows.shadowOf(app.getPackageManager()).installPackage(p);
        ResolveInfo r = new ResolveInfo();
        r.activityInfo = new ActivityInfo();
        r.activityInfo.packageName = pkg;
        r.activityInfo.name = pkg + ".Main";
        r.activityInfo.applicationInfo = p.applicationInfo;
        Shadows.shadowOf(app.getPackageManager()).addResolveInfoForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), r);
    }

    private HomeActivity home() throws Exception {
        ActivityController<HomeActivity> h = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        c = h;
        loaded();
        return h.get();
    }

    /** The app list is read on its own thread. */
    private void loaded() throws Exception {
        for (int i = 0; i < 40; i++) {
            Thread.sleep(25);
            ScreensTest.settle();
            if (!ReflectionHelpers.<Boolean>getField(c.get(), "appsLoading")) return;
        }
        fail("the app list never loaded");
    }

    private View find(String t) { return ScreensTest.find(((android.app.Activity) c.get()).getWindow().getDecorView(), t); }

    @Test public void tickingOneAppKeepsWhatTheBackgroundAdded() throws Exception {
        home();
        FpsApplier.savePackages(app, Collections.singleton("com.example.added"));
        View v = find("First Game");
        assertNotNull(v);
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        assertEquals(new java.util.HashSet<>(java.util.Arrays.asList("com.example.added", "com.example.first")), FpsApplier.loadPackages(app));
    }

    @Test public void anAppInstalledMeanwhileIsListed() throws Exception {
        home();
        c.pause();
        install("com.example.second", "Second Game");
        Shadows.shadowOf(app.getPackageManager()).addChangedPackage(0, "com.example.second");
        c.resume();
        loaded();
        assertNotNull(find("Second Game"));
    }

    @Test public void theSwitchFollowsTheTile() throws Exception {
        HomeActivity h = home();
        Switch sw = ReflectionHelpers.getField(h, "autoSwitch");
        assertTrue(sw.isChecked());
        c.pause();
        FpsApplier.setAutoEnabled(app, false);
        c.resume();
        assertFalse(sw.isChecked());
        assertFalse("showing it changes nothing", FpsApplier.isAutoEnabled(app));
        sw.toggle();
        assertTrue("one tap is enough", FpsApplier.isAutoEnabled(app));
    }

    @Test public void theGuideGoesBackOnePageAndSurvivesARotation() {
        ActivityController<OnboardingActivity> g = Robolectric.buildActivity(OnboardingActivity.class).setup();
        c = g;
        ReflectionHelpers.setField(g.get(), "page", 2);
        ReflectionHelpers.setField(g.get(), "understood", true);
        g.get().onBackPressed();
        assertEquals(1, (int) ReflectionHelpers.<Integer>getField(g.get(), "page"));
        Bundle b = new Bundle();
        g.saveInstanceState(b).pause().stop().destroy();
        ActivityController<OnboardingActivity> again = Robolectric.buildActivity(OnboardingActivity.class).setup(b);
        c = again;
        assertEquals(1, (int) ReflectionHelpers.<Integer>getField(again.get(), "page"));
        assertTrue(ReflectionHelpers.<Boolean>getField(again.get(), "understood"));
        again.get().onBackPressed();
        assertFalse(again.get().isFinishing());
        again.get().onBackPressed();
        assertTrue("replayed from About: back returns there", again.get().isFinishing());
    }

    @Test public void theReplayedGuideIsNotAnUpdateNotice() {
        FpsApplier.setTargetFps(app, 90);
        c = Robolectric.buildActivity(OnboardingActivity.class).setup();
        ScreensTest.settle();
        assertNull(find(app.getString(R.string.wn_kept)));
    }
}
