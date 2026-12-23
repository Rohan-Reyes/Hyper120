package com.custom.game120hz;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Looper;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;

/** The installed-app scan costs one binder call per app, so it must not run on the main thread. */
@RunWith(RobolectricTestRunner.class)
public class SyncOffMainTest {
    private final Application app = RuntimeEnvironment.getApplication();

    private void install(String pkg, int category, boolean launchable) {
        ApplicationInfo ai = new ApplicationInfo();
        ai.packageName = pkg;
        ai.category = category;
        PackageInfo pi = new PackageInfo();
        pi.packageName = pkg;
        pi.applicationInfo = ai;
        shadowOf(app.getPackageManager()).installPackage(pi);
        if (!launchable) return;
        ResolveInfo ri = new ResolveInfo();
        ri.activityInfo = new ActivityInfo();
        ri.activityInfo.packageName = pkg;
        ri.activityInfo.name = pkg + ".Main";
        ri.activityInfo.applicationInfo = ai;
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        shadowOf(app.getPackageManager()).addResolveInfoForIntent(launch, ri);
    }

    @Before public void setUp() {
        FpsApplier.setAutoAddGamesEnabled(app, true);
        install("g.one", ApplicationInfo.CATEGORY_GAME, true);
        install("g.two", ApplicationInfo.CATEGORY_GAME, true);
        install("g.nolaunch", ApplicationInfo.CATEGORY_GAME, false);
        install("tool.one", ApplicationInfo.CATEGORY_PRODUCTIVITY, true);
    }

    @Test public void scanRunsOffMainAndKeepsTheSameResult() throws Exception {
        Set<String> sync = FpsApplier.syncInstalledGames(app);
        assertTrue(sync.contains("g.one") && sync.contains("g.two"));
        assertFalse(sync.contains("g.nolaunch"));
        assertFalse(sync.contains("tool.one"));
        // reset the saved list so the async run has the same work to do
        FpsApplier.savePackages(app, FpsApplier.loadPackages(app).stream()
            .filter(p -> !p.startsWith("g.")).collect(java.util.stream.Collectors.toSet()));

        AtomicReference<Set<String>> got = new AtomicReference<>();
        AtomicReference<Thread> deliveredOn = new AtomicReference<>();
        FpsApplier.lastScanThread = null;
        FpsApplier.syncInstalledGamesAsync(app, r -> {
            deliveredOn.set(Thread.currentThread());
            got.set(r);
        });
        for (int i = 0; i < 300 && got.get() == null; i++) {
            Thread.sleep(10);
            ShadowLooper.idleMainLooper(10, TimeUnit.MILLISECONDS);
        }
        assertNotNull("scan result never delivered", got.get());
        assertNotNull(FpsApplier.lastScanThread);
        assertNotSame("scan ran on the main thread", Looper.getMainLooper().getThread(), FpsApplier.lastScanThread);
        assertSame("result must come back on the main thread", Looper.getMainLooper().getThread(), deliveredOn.get());
        assertEquals(sync, got.get());
        assertEquals(sync, FpsApplier.loadPackages(app));
    }
}
