package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import java.util.Collections;
import java.util.Map;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

/** The last request sent for a game survives the process dying. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LastRequestTest {
    private static void install(Application app, String pkg) {
        PackageInfo i = new PackageInfo();
        i.packageName = pkg;
        i.applicationInfo = new ApplicationInfo();
        i.applicationInfo.packageName = pkg;
        Shadows.shadowOf(app.getPackageManager()).installPackage(i);
    }

    @Test public void requestSurvivesProcessDeath() {
        Application app = RuntimeEnvironment.getApplication();
        String game = "com.example.persist";
        install(app, "com.miui.powerkeeper");
        install(app, game);
        assertNull(FpsApplier.lastRequest(app, game));
        FpsApplier.applyTargetFps(app, Collections.singleton(game), 90);
        assertEquals(90, FpsApplier.lastRequest(game).rate);
        // the process dies: the in-memory map is gone, the preferences are not
        Map<String, ?> map = ReflectionHelpers.getStaticField(FpsApplier.class, "lastRequests");
        map.clear();
        assertNull(FpsApplier.lastRequest(game));
        FpsApplier.SentRequest back = FpsApplier.lastRequest(app, game);
        assertNotNull(back);
        assertEquals(90, back.rate);
        assertTrue(android.os.SystemClock.elapsedRealtime() - back.sentAt < 60_000L);
        assertNull(FpsApplier.lastRequest(app, null));
        assertNull(FpsApplier.lastRequest(app, "com.example.never"));
    }
}
