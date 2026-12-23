package com.custom.game120hz;

import static org.junit.Assert.*;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.widget.Switch;
import android.widget.TextView;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.util.ReflectionHelpers;

/** Android 13+: notifications are asked for once, when the user turns something on, never on app start. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class NotificationAskTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private ActivityController<? extends Activity> c;

    @After public void close() {
        if (c != null) c.pause().stop().destroy();
        GameWatcher.stop();
    }

    private HomeActivity home() {
        FpsApplier.setOnboarded(app);
        ActivityController<HomeActivity> home = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        c = home;
        return home.get();
    }

    private static ShadowActivity.PermissionsRequest asked(Activity a) {
        return Shadows.shadowOf(a).getLastRequestedPermission();
    }

    private static void refuse(Activity a) {
        a.onRequestPermissionsResult(asked(a).requestCode, asked(a).requestedPermissions,
            new int[]{PackageManager.PERMISSION_DENIED});
    }

    private static void turnOnBackground(HomeActivity h) {
        Switch s = ReflectionHelpers.getField(h, "autoSwitch");
        s.setChecked(false);
        s.setChecked(true);
    }

    @Test public void plainStartDoesNotAsk() {
        ShadowSettings.setCanDrawOverlays(true);
        OverlayService.sp(app).edit().putBoolean(OverlayService.K_ON, true).apply();
        assertNull(asked(home()));
    }

    @Test public void asksWhenBackgroundOverrideIsTurnedOnAndStaysOnAfterRefusal() {
        HomeActivity h = home();
        turnOnBackground(h);
        assertArrayEquals(new String[]{Manifest.permission.POST_NOTIFICATIONS}, asked(h).requestedPermissions);
        refuse(h);
        assertTrue(FpsApplier.isAutoEnabled(app));
    }

    @Test public void doesNotAskTwice() {
        ShadowSettings.setCanDrawOverlays(true);
        HomeActivity h = home();
        turnOnBackground(h);
        ShadowActivity.PermissionsRequest first = asked(h);
        refuse(h);
        turnOnBackground(h);
        h.overlaySwitch().setChecked(true);
        assertSame(first, asked(h));
    }

    @Test public void asksWhenOverlayIsTurnedOnAndStaysOnAfterRefusal() {
        ShadowSettings.setCanDrawOverlays(true);
        HomeActivity h = home();
        h.overlaySwitch().setChecked(true);
        assertNotNull(asked(h));
        refuse(h);
        assertTrue(OverlayService.isOn(app));
    }

    @Test public void overlayWithoutDrawPermissionAsksOnTheWayBack() {
        ShadowSettings.setCanDrawOverlays(false);
        HomeActivity h = home();
        h.overlaySwitch().setChecked(true);
        assertNull("dialog would be under the system screen", asked(h));
        ShadowSettings.setCanDrawOverlays(true);
        c.pause().resume();
        assertNotNull(asked(h));
    }

    @Test public void doesNotAskWhenGranted() {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        HomeActivity h = home();
        turnOnBackground(h);
        assertNull(asked(h));
    }

    @Test @Config(sdk = 27) public void doesNotAskBelow33() {
        HomeActivity h = home();
        turnOnBackground(h);
        assertNull(asked(h));
    }

    private OnboardingActivity finishGuide() {
        ActivityController<OnboardingActivity> guide = Robolectric.buildActivity(OnboardingActivity.class).setup();
        c = guide;
        OnboardingActivity a = guide.get();
        ReflectionHelpers.setField(a, "page", 3);
        ReflectionHelpers.setField(a, "supportSecondsLeft", 0);
        TextView next = ReflectionHelpers.getField(a, "nextBtn");
        next.performClick();
        return a;
    }

    @Test public void guideAsksThenClosesAfterRefusal() {
        OnboardingActivity a = finishGuide();
        assertNotNull(asked(a));
        assertFalse("closed under the dialog", a.isFinishing());
        refuse(a);
        assertTrue(a.isFinishing());
        assertTrue(FpsApplier.isOnboarded(app));
        assertTrue(FpsApplier.isAutoEnabled(app));
    }

    @Test public void guideDoesNotAskWithBackgroundOverrideOff() {
        FpsApplier.setAutoEnabled(app, false);
        OnboardingActivity a = finishGuide();
        assertNull(asked(a));
        assertTrue(a.isFinishing());
    }
}
