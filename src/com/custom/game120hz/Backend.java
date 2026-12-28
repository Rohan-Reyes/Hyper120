package com.custom.game120hz;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.IBinder;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * How a phone brand is asked for a higher refresh rate. Xiaomi, Redmi and POCO use PowerKeeper and are
 * handled by {@link FpsApplier} itself; every other brand has a subclass. None of them needs root.
 */
abstract class Backend {
    static final int NEED_NONE = 0, NEED_BACKGROUND = 1, NEED_FRONT_APP = 2, NEED_SHIZUKU = 3, NEED_OVERLAY = 4;

    /**
     * Brands that are built but must not ship yet: they work in debug builds only, and
     * tools/export_public.py stops while this list has entries. Remove one after its developer agreed.
     */
    static final Set<String> HELD = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList()));

    static final String PREFS = "hyper120_brand";
    /** Binder and shell calls, one at a time, so a restore can never overtake a write. */
    static Executor io = Executors.newSingleThreadExecutor();

    static final Backend POWERKEEPER = new Backend("powerkeeper", "PowerKeeper") {
        @Override void apply(Context c, Map<String, Integer> rates, boolean selfTest) {}
        @Override void tick(Context c) {}
        @Override void release(Context c) {}
    };
    static final Backend OPLUS = new OplusBackend();
    static final Backend VIVO = new VivoBackend();
    static final Backend SAMSUNG = new SettingsBackend("samsung", "One UI", true);
    static final Backend ANDROID = new SettingsBackend("android", "Android", false);

    static final OverlayBackend OVERLAY = new OverlayBackend();

    /** Brands without a known service of their own: Android's refresh-rate settings when Shizuku runs, else {@link OverlayBackend}. */
    private static final Set<String> SETTINGS_BRANDS = new HashSet<>(Arrays.asList("google", "nothing", "motorola",
        "honor", "huawei", "tecno", "infinix", "vivo", "iqoo"));

    final String id, label;

    Backend(String id, String label) {
        this.id = id;
        this.label = label;
    }

    /** The backend for this phone, or null when there is none. */
    static Backend get(Context c) {
        boolean debug = (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (debug && OVERLAY.id.equals(sp(c).getString("force", ""))) return OVERLAY;   // lets any phone try it
        if (FpsApplier.isPowerKeeperInstalled(c)) return POWERKEEPER;
        String maker = lower(Build.MANUFACTURER), brand = lower(Build.BRAND);
        Backend b = pick(maker, brand, service(OplusBackend.SERVICE) != null, service(VivoBackend.SERVICE) != null);
        if (b == ANDROID && !Shell.ready(c)) return OVERLAY;
        if (OVERLAY.shown()) OVERLAY.release(c);   // Shizuku was started meanwhile
        return b != null && allowed(b, debug) ? b : null;
    }

    static Backend pick(String maker, String brand, boolean oplusService, boolean vivoService) {
        if (oplusService) return OPLUS;
        boolean vivo = maker.equals("vivo") || brand.equals("vivo") || brand.equals("iqoo");
        if (vivo && vivoService) return VIVO;
        if (maker.equals("samsung")) return SAMSUNG;
        return SETTINGS_BRANDS.contains(maker) || SETTINGS_BRANDS.contains(brand) ? ANDROID : null;
    }

    static boolean allowed(Backend b, boolean debuggable) { return debuggable || !HELD.contains(b.id); }

    /** The backend when it is not PowerKeeper, else null. */
    static Backend other(Context c) {
        Backend b = get(c);
        return b == POWERKEEPER ? null : b;
    }

    /**
     * The rate Hyper120's own window asks for during a check. With the overlay it asks for 60, like a capped
     * game would, so a pass means the overlay really won; other brands get no help from the window at all.
     */
    static int windowRate(Context c, int fps) {
        Backend b = other(c);
        return b == null || fps <= 0 ? fps : b == OVERLAY ? 60 : 0;
    }

    /** Not even a test can be sent yet. Always false with PowerKeeper. */
    static boolean blocked(Context c) {
        Backend b = other(c);
        int need = b == null ? NEED_NONE : b.need(c);
        return need == NEED_OVERLAY || need == NEED_SHIZUKU;
    }

    /** The last request never reached the phone, so a high rate on screen is not ours and must not count as a pass. */
    static boolean refused(Context c) { return other(c) != null && (blocked(c) || FpsApplier.sendRefusal(c) != null); }

    /** PowerKeeper only: the request was refused, so a high rate on screen is not ours either. */
    static boolean sendFailed(Context c) { return other(c) == null && FpsApplier.sendRefusal(c) != null; }

    /**
     * The screen runs faster than a check asked for: the phone did that by itself and our request changed nothing.
     * Not with PowerKeeper, where Hyper120's own window asks for the rate too.
     * shortcut: a phone that already runs at exactly the asked rate still passes; only testing a second rate could tell.
     */
    static boolean ignored(Context c, int asked, float displayHz) { return other(c) != null && displayHz > asked + 1; }

    /** What the user still has to turn on before a request can work. */
    int need(Context c) { return NEED_NONE; }

    /**
     * Main thread. {@code rates} is the whole selection (package to Hz), or only Hyper120 itself when
     * {@code selfTest} is set: then other games keep what they had.
     */
    abstract void apply(Context c, Map<String, Integer> rates, boolean selfTest);

    /** Main thread, about every 1.5 s while the screen is on and the background service runs. */
    abstract void tick(Context c);

    /** Main thread. A self test is over: its rate must not stay on the screen. */
    void endTest(Context c) {}

    /** Takes every request back and puts the phone's own settings back. */
    abstract void release(Context c);

    static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static IBinder service(String name) {
        try {
            return (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, name);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String lower(String s) { return s == null ? "" : s.trim().toLowerCase(Locale.ROOT); }
}
