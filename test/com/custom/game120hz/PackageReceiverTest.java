package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** A new install adds a game at once; an app update (EXTRA_REPLACING) does not trigger the full package scan. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PackageReceiverTest {
    private final Application app = RuntimeEnvironment.getApplication();

    private void installGame(String pkg) {
        PackageInfo pi = new PackageInfo();
        pi.packageName = pkg;
        pi.applicationInfo = new ApplicationInfo();
        pi.applicationInfo.packageName = pkg;
        pi.applicationInfo.category = ApplicationInfo.CATEGORY_GAME;
        pi.applicationInfo.flags = ApplicationInfo.FLAG_IS_GAME;
        Shadows.shadowOf(app.getPackageManager()).installPackage(pi);
        Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
        android.content.pm.ResolveInfo ri = new android.content.pm.ResolveInfo();
        ri.activityInfo = new android.content.pm.ActivityInfo();
        ri.activityInfo.packageName = pkg;
        ri.activityInfo.name = pkg + ".Main";
        ri.activityInfo.applicationInfo = pi.applicationInfo;
        Shadows.shadowOf(app.getPackageManager()).addResolveInfoForIntent(launch, ri);
    }

    private Intent added(String pkg, boolean replacing) {
        return new Intent(Intent.ACTION_PACKAGE_ADDED, Uri.parse("package:" + pkg))
            .putExtra(Intent.EXTRA_REPLACING, replacing);
    }

    @Test public void newInstallAddsTheGame() {
        installGame("com.example.newgame");
        new PackageReceiver().onReceive(app, added("com.example.newgame", false));
        assertTrue(FpsApplier.loadPackages(app).contains("com.example.newgame"));
    }

    @Test public void updateDoesNotScan() {
        installGame("com.example.updated");
        new PackageReceiver().onReceive(app, added("com.example.updated", true));
        assertFalse(FpsApplier.loadPackages(app).contains("com.example.updated"));
    }
}
