package com.custom.game120hz;

import static org.junit.Assert.*;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Opening the app restarts the overlay's monitor, often while Shizuku is still connecting. */
@RunWith(RobolectricTestRunner.class)
public class FpsMonitorRestartTest {
    private final List<String> log = new CopyOnWriteArrayList<>();
    private final CountDownLatch connecting = new CountDownLatch(1), connected = new CountDownLatch(1);
    private FpsMonitor a, b;

    private FpsMonitor monitor(String name, boolean slow) {
        return new FpsMonitor(RuntimeEnvironment.getApplication(), s -> {}) {
            @Override boolean canLive() { return true; }
            @Override Shell.Result exec(String cmd) {
                log.add(name + (cmd.contains("-enable") ? " enable" : cmd.contains("-disable") ? " disable" : " dump"));
                if (slow && cmd.contains("-enable")) {
                    connecting.countDown();
                    try { connected.await(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
                }
                return new Shell.Result(0, "");
            }
        };
    }

    private void waitFor(String entry) throws Exception {
        for (int i = 0; i < 100 && !log.contains(entry); i++) Thread.sleep(20);
        assertTrue(entry + " missing in " + log, log.contains(entry));
    }

    @After public void stop() {
        connected.countDown();
        if (a != null) a.stop();
        if (b != null) b.stop();
    }

    @Test public void restartWhileConnecting() throws Exception {
        a = monitor("a", true);
        a.start(250, true);
        assertTrue(connecting.await(2, TimeUnit.SECONDS));
        a.stop();   // used to crash the app once the connection finished
        b = monitor("b", false);
        b.start(250, true);
        connected.countDown();
        waitFor("b enable");
        assertEquals(List.of("a enable", "a disable", "b enable"), log.subList(0, 3));
        assertFalse("stopped monitor kept measuring: " + log, log.contains("a dump"));
    }

    @Test public void sameMonitorRestartedMeasuresOnce() throws Exception {
        a = monitor("a", true);
        a.start(250, true);
        assertTrue(connecting.await(2, TimeUnit.SECONDS));
        a.start(250, true);
        connected.countDown();
        for (int i = 0; i < 100 && java.util.Collections.frequency(log, "a enable") < 2; i++) Thread.sleep(20);
        assertEquals(List.of("a enable", "a disable", "a enable"), log.subList(0, 3));
    }
}
