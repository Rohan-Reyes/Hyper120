package com.custom.game120hz;

import android.content.Context;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * For brands where a rate can only be set for the whole screen: the rate is pinned while a selected
 * game is in front and given back when it is not.
 */
abstract class FollowBackend extends Backend {
    private static final long RETRY_MS = 15_000L;

    private Map<String, Integer> wanted = Collections.emptyMap();
    private boolean testing;
    private String pinnedFor = "";
    private volatile int pinned;
    private long lastRelease = -RETRY_MS;

    FollowBackend(String id, String label) { super(id, label); }

    /** On {@link #io}. Returns null when the phone took it, else the reason. */
    abstract String pin(Context c, String pkg, int hz);

    /** On {@link #io}. False keeps {@link #dirty} set, so it is tried again. */
    abstract boolean unpin(Context c);

    /** Something of ours is still set on the phone, also from before the app was restarted. */
    abstract boolean dirty(Context c);

    @Override int need(Context c) {
        if (!Foreground.available(c)) return NEED_FRONT_APP;
        return FpsApplier.isAutoEnabled(c) ? NEED_NONE : NEED_BACKGROUND;   // nobody would give the rate back
    }

    @Override void apply(Context c, Map<String, Integer> rates, boolean selfTest) {
        if (selfTest) {
            testing = true;
            Integer hz = rates.get(c.getPackageName());
            if (hz != null) send(c, c.getPackageName(), hz);
            return;
        }
        wanted = new HashMap<>(rates);
        if (testing) return;   // the background beat must not end a test; endTest does
        pinnedFor = "";   // the ROM may have dropped it, so send again
        tick(c);
    }

    @Override void endTest(Context c) {
        if (!testing) return;
        testing = false;
        tick(c);
    }

    @Override void tick(Context c) {
        follow(c, need(c) == NEED_NONE ? Foreground.get(c) : "");
    }

    void follow(Context c, String front) {
        if (testing) {
            if (front.isEmpty() || front.equals(c.getPackageName())) return;
            testing = false;
        }
        Integer hz = wanted.get(front);
        if (hz == null) giveBack(c);
        else if (pinned != hz || !front.equals(pinnedFor)) send(c, front, hz);
    }

    private void send(Context c, String pkg, int hz) {
        Context app = c.getApplicationContext();
        pinned = hz;
        pinnedFor = pkg;
        lastRelease = -RETRY_MS;
        io.execute(() -> {
            String err = pin(app, pkg, hz);
            FpsApplier.setSendRefusal(app, err);
            if (err != null) pinned = 0;   // not on the phone, so the next tick asks again
        });
    }

    private void giveBack(Context c) {
        boolean had = pinned != 0;
        pinned = 0;
        pinnedFor = "";
        long now = android.os.SystemClock.elapsedRealtime();
        if (!had && (!dirty(c) || now - lastRelease < RETRY_MS)) return;
        lastRelease = now;
        Context app = c.getApplicationContext();
        io.execute(() -> unpin(app));
    }

    @Override void release(Context c) {
        testing = false;
        wanted = Collections.emptyMap();
        lastRelease = -RETRY_MS;
        giveBack(c);
    }
}
