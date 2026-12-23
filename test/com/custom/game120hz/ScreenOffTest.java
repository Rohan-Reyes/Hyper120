package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.os.PowerManager;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.shadows.ShadowLooper;

/** With the screen off nothing may keep waking the phone: no watcher tick, no apply beat, no sampling. */
@RunWith(RobolectricTestRunner.class)
public class ScreenOffTest {
    private final Application app = RuntimeEnvironment.getApplication();
    private final List<String> log = new CopyOnWriteArrayList<>();
    private FpsMonitor monitor;
    private ServiceController<Auto120Service> service;

    private void screen(boolean on) {
        PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        Shadows.shadowOf(pm).turnScreenOn(on);
        app.sendBroadcast(new Intent(on ? Intent.ACTION_SCREEN_ON : Intent.ACTION_SCREEN_OFF));
        ShadowLooper.idleMainLooper();
    }

    private static boolean nothingScheduled() {
        return ShadowLooper.shadowMainLooper().getNextScheduledTaskTime().equals(Duration.ZERO);
    }

    @After public void cleanUp() {
        if (monitor != null) monitor.stop();
        if (service != null) service.destroy();
        GameWatcher.stop();
    }

    @Test public void watcherDoesNotRepostWhileScreenIsOff() {
        screen(false);
        GameWatcher.start(app);
        ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue("watcher still scheduled", nothingScheduled());
        screen(true);
        GameWatcher.resume();
        assertFalse("watcher did not resume", nothingScheduled());
        GameWatcher.pause();
        assertTrue(nothingScheduled());
    }

    @Test public void serviceStopsBeatAndWatcherThenResumes() {
        service = Robolectric.buildService(Auto120Service.class).create();
        ShadowLooper.idleMainLooper();
        assertFalse("beat not running while on", nothingScheduled());
        screen(false);
        ShadowLooper.idleMainLooper(60, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue("beat or watcher still scheduled with screen off", nothingScheduled());
        screen(true);
        assertFalse("beat did not resume on SCREEN_ON", nothingScheduled());
    }

    @Test public void monitorStopsSamplingWhileScreenIsOff() throws Exception {
        monitor = new FpsMonitor(app, s -> {}) {
            @Override boolean canLive() { return true; }
            @Override Shell.Result exec(String cmd) {
                log.add(cmd.contains("-enable") ? "enable" : cmd.contains("-disable") ? "disable" : "dump");
                return new Shell.Result(0, "");
            }
        };
        screen(true);
        monitor.start(250, true);
        waitFor("enable");
        screen(false);
        waitFor("disable");   // sampling halted
        Thread.sleep(300);
        log.clear();
        Thread.sleep(500);
        assertTrue("shell used with screen off: " + log, log.isEmpty());
        screen(true);
        waitFor("enable");   // resumed
        log.clear();
        monitor.stop();
        waitFor("disable");   // stop's own shell call, not a sample
        log.clear();
        screen(false);
        monitor.start(250, true);   // already off: waits for SCREEN_ON
        Thread.sleep(500);
        assertTrue("started with screen off: " + log, log.isEmpty());
        screen(true);
        waitFor("enable");
    }

    private void waitFor(String entry) throws Exception {
        for (int i = 0; i < 150 && !log.contains(entry); i++) Thread.sleep(20);
        assertTrue(entry + " missing in " + log, log.contains(entry));
    }
}
