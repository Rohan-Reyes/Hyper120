package com.custom.game120hz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import java.util.concurrent.TimeUnit;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** #1596: how often the request is sent again. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w360dp-h800dp-xhdpi")
public class ResendTest {
    private final Context x = RuntimeEnvironment.getApplication();

    @Before public void screenOn() { Shadows.shadowOf(x.getSystemService(PowerManager.class)).turnScreenOn(true); }

    @Test public void onlyOfferedTimesCount() {
        assertEquals(15, Auto120Service.resendSeconds(x));
        for (int s : Auto120Service.RESEND_S) { Auto120Service.setResendSeconds(x, s); assertEquals(s, Auto120Service.resendSeconds(x)); }
        Auto120Service.setResendSeconds(x, 0);   // damaged: never a busy loop
        assertEquals(15, Auto120Service.resendSeconds(x));
    }

    /** The first request must not wait for the search for new games, which can fail. */
    @Test public void aNewServiceSendsAtOnce() {
        Auto120Service.setResendSeconds(x, 60);
        org.robolectric.shadows.ShadowLog.clear();
        ServiceController<Auto120Service> c = Robolectric.buildService(Auto120Service.class, new Intent());
        c.create().startCommand(0, 1);
        ShadowLooper.idleMainLooper();
        assertTrue(sends() >= 1);
        c.destroy();
    }

    /** Every send writes one log line. */
    private static int sends() {
        return (int) org.robolectric.shadows.ShadowLog.getLogsForTag("Hyper120").stream().filter(i -> i.msg.startsWith("applyTargetFps")).count();
    }

    private int sentInAMinute(int seconds) throws InterruptedException {
        org.robolectric.shadows.ShadowLog.clear();
        Auto120Service.setResendSeconds(x, seconds);
        ServiceController<Auto120Service> c = Robolectric.buildService(Auto120Service.class, new Intent()).create().startCommand(0, 1);
        // A start sends at once, and again when another thread has looked for new games: those are not counted.
        for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10); sends() < 2 && System.nanoTime() < end; ) {
            Thread.sleep(5);
            ShadowLooper.idleMainLooper();
        }
        assertEquals("the sends at the start", 2, sends());
        org.robolectric.shadows.ShadowLog.clear();
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS);
        int n = sends();
        c.destroy();
        org.robolectric.shadows.ShadowLog.clear();
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS);
        assertEquals("nothing is sent after the service stopped", 0, sends());
        return n;
    }

    @Test public void sendsAsOftenAsChosen() throws Exception {
        for (int seconds : Auto120Service.RESEND_S) assertEquals(seconds + " s", 60 / seconds, sentInAMinute(seconds));
    }

    @Test public void thePageKeepsTheChoice() throws Exception {
        FpsApplier.setOnboarded(x);
        org.robolectric.android.controller.ActivityController<HomeActivity> c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
        ((android.view.View) org.robolectric.util.ReflectionHelpers.getField(c.get(), "bgRow")).performClick();
        ShadowLooper.idleMainLooper(1500, TimeUnit.MILLISECONDS);
        ScreensTest.shoot(c.get(), "resend");
        assertTrue(!c.get().subpageHost().isEmpty());
        c.pause().stop().destroy();
    }
}
