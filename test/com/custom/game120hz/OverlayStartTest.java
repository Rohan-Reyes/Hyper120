package com.custom.game120hz;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.util.ReflectionHelpers;

/** The overlay service must not run without its notification when Android refuses startForeground. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class OverlayStartTest {
    private Application app;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        ShadowSettings.setCanDrawOverlays(true);
        OverlayService.sp(app).edit().putBoolean(OverlayService.K_ON, true).commit();
    }

    @Test public void refusedForegroundStopsTheServiceAndAddsNoOverlay() {
        ServiceController<OverlayService> c = Robolectric.buildService(OverlayService.class);
        shadowOf(c.get()).setThrowInStartForeground(new SecurityException("no"));
        c.create();
        int result = c.get().onStartCommand(new Intent(app, OverlayService.class), 0, 1);
        assertTrue(shadowOf(c.get()).isStoppedBySelf());
        assertEquals(android.app.Service.START_NOT_STICKY, result);
        assertNull(ReflectionHelpers.getField(c.get(), "root"));
        c.destroy();
    }

    @Test public void plainStartFallbackStillShowsTheOverlayWithoutForeground() {
        ServiceController<OverlayService> c = Robolectric.buildService(OverlayService.class);
        shadowOf(c.get()).setThrowInStartForeground(new SecurityException("no"));
        c.create();
        Intent plain = new Intent(app, OverlayService.class).putExtra(OverlayService.EXTRA_PLAIN, true);
        int result = c.get().onStartCommand(plain, 0, 1);
        assertFalse(shadowOf(c.get()).isStoppedBySelf());
        assertEquals(android.app.Service.START_STICKY, result);
        assertNotNull(ReflectionHelpers.getField(c.get(), "root"));
        c.destroy();
    }

    @Test public void workingForegroundStillShowsTheOverlay() {
        ServiceController<OverlayService> c = Robolectric.buildService(OverlayService.class);
        c.create();
        int result = c.get().onStartCommand(new Intent(app, OverlayService.class), 0, 1);
        assertEquals(android.app.Service.START_STICKY, result);
        assertFalse(shadowOf(c.get()).isStoppedBySelf());
        assertNotNull(ReflectionHelpers.getField(c.get(), "root"));
        c.destroy();
    }
}
