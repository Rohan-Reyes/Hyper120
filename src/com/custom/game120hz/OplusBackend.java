package com.custom.game120hz;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.IBinder;
import android.os.Parcel;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OnePlus, Oppo and Realme: the display service takes a rate per app, and the game service decides which
 * apps count as games. Written for Hyper120 from the interface alone.
 */
final class OplusBackend extends Backend {
    static final String SERVICE = "oplusscreenmode", GAMES = "oplusoiface";
    private static final String IFACE = "com.oplus.screenmode.IOplusScreenMode", GAMES_IFACE = "com.oplus.oiface.IOIfaceService";
    private static final String METHOD = "requestGameRefreshRate";
    private static final int TX_FALLBACK = 12;
    private static final int TX_GAME_MODE = 1007, TX_FRONT_GAME = 1009, TX_SET_GAMES = 1010, TX_GET_GAMES = 1011;
    private static final String K_ARMED = "oplus_armed", K_ADDED = "oplus_added";

    private Map<String, Integer> wanted = new LinkedHashMap<>();
    private volatile boolean fallbackOk;
    private boolean testing;

    OplusBackend() { super("oplus", "ColorOS"); }

    /** The service numbers its rates; 0 takes a request back. */
    static int rateId(int hz) {
        switch (hz) {
            case 60: return 2;
            case 90: return 1;
            case 120: return 3;
            case 144: return 4;
            case 165: return 7;
            case 185: return 8;
            default: return -1;
        }
    }

    @Override void apply(Context c, Map<String, Integer> rates, boolean selfTest) {
        Context app = c.getApplicationContext();
        Map<String, Integer> now = new LinkedHashMap<>(rates);
        if (selfTest) testing = true;
        else wanted = now;
        Set<String> keep = new HashSet<>(now.keySet());
        if (testing) keep.add(c.getPackageName());   // the background beat must not end a test; endTest does
        String front = front(c);
        Integer hz = now.remove(front);
        if (hz != null) now.put(front, hz);   // the last request wins, so the game on screen goes last
        io.execute(() -> {
            if (!selfTest) dropOthers(app, keep);
            String err = null;
            for (Map.Entry<String, Integer> e : now.entrySet()) {
                if (!selfTest) addGame(app, e.getKey());
                err = arm(app, e.getKey(), e.getValue());
                if (err != null) break;   // the others would fail the same way
            }
            FpsApplier.setSendRefusal(app, err);
        });
    }

    @Override void endTest(Context c) {
        if (!testing) return;
        testing = false;
        Context app = c.getApplicationContext();
        String self = app.getPackageName();
        io.execute(() -> { if (saved(app, K_ARMED).contains(self) && vote(app, self, 0) == null) remember(app, K_ARMED, self, false); });
    }

    /** Games can set their own rate after they open, so the one in front is asked for again. */
    @Override void tick(Context c) {
        String front = front(c);
        Integer hz = wanted.get(front);
        if (hz == null) return;
        Context app = c.getApplicationContext();
        io.execute(() -> arm(app, front, hz));
    }

    @Override void release(Context c) {
        testing = false;
        wanted = new LinkedHashMap<>();
        Context app = c.getApplicationContext();
        io.execute(() -> dropOthers(app, new HashSet<>()));
    }

    private static String front(Context c) {
        if (Foreground.usageAccess(c)) return Foreground.get(c);
        Parcel r = call(GAMES, GAMES_IFACE, TX_FRONT_GAME, d -> {});
        if (r == null) return "";
        try {
            String s = r.readString();
            return s == null ? "" : s;
        } finally {
            r.recycle();
        }
    }

    // ---------------------------------------------------------------- rate

    private String arm(Context c, String pkg, int hz) {
        int id = rateId(hz);
        if (id < 0) return hz + " Hz has no number on this phone";
        String err = vote(c, pkg, id);
        if (err == null) remember(c, K_ARMED, pkg, true);
        return err;
    }

    private void dropOthers(Context c, Set<String> keep) {
        for (String pkg : saved(c, K_ARMED)) {
            if (!keep.contains(pkg) && vote(c, pkg, 0) == null) remember(c, K_ARMED, pkg, false);
        }
        Set<String> added = saved(c, K_ADDED);
        added.removeAll(keep);
        if (!added.isEmpty()) removeGames(c, added);
    }

    /** Asks the phone's own copy of the interface, because the call number differs between builds. */
    private String vote(Context c, String pkg, int id) {
        IBinder b = service(SERVICE);
        if (b == null) return SERVICE + " missing";
        try {
            Object proxy = Class.forName(IFACE + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Method m = proxy.getClass().getMethod(METHOD, String.class, int.class);
            m.setAccessible(true);   // the proxy class is private
            return Boolean.FALSE.equals(m.invoke(proxy, pkg, id)) ? "the phone said no to rate " + id : null;
        } catch (InvocationTargetException e) {
            return String.valueOf(e.getCause());
        } catch (ReflectiveOperationException | RuntimeException hidden) {
            // The interface can't be read here. Only use the usual number after a harmless take-back got a clean answer.
            if (!fallbackOk && direct(c.getPackageName(), 0) == null) return "unknown interface on this phone";
            fallbackOk = true;
            Boolean ok = direct(pkg, id);
            return Boolean.TRUE.equals(ok) ? null : "the phone said no to rate " + id;
        }
    }

    private static Boolean direct(String pkg, int id) {
        Parcel r = call(SERVICE, IFACE, TX_FALLBACK, d -> { d.writeString(pkg); d.writeInt(id); });
        if (r == null) return null;
        try {
            return r.dataAvail() == 4 ? r.readInt() == 1 : null;
        } finally {
            r.recycle();
        }
    }

    // ---------------------------------------------------------------- game list

    /** The list belongs to the phone: it is only written back when it could be read, and only our own entries are removed. */
    private static void addGame(Context c, String pkg) {
        if (saved(c, K_ADDED).contains(pkg)) return;
        List<String> games = games();
        if (games == null || games.contains(pkg)) return;
        remember(c, K_ADDED, pkg, true);
        games.add(pkg);
        if (setGames(games)) gameMode(pkg, true);
        else remember(c, K_ADDED, pkg, false);
    }

    private static void removeGames(Context c, Set<String> ours) {
        List<String> games = games();
        if (games == null) return;
        games.removeAll(ours);
        if (!setGames(games)) return;
        for (String pkg : ours) {
            gameMode(pkg, false);
            remember(c, K_ADDED, pkg, false);
        }
    }

    /** Null when unreadable or empty: writing that back could wipe the phone's list. */
    private static List<String> games() {
        Parcel r = call(GAMES, GAMES_IFACE, TX_GET_GAMES, d -> {});
        if (r == null) return null;
        try {
            String[] a = r.createStringArray();
            return a == null || a.length == 0 ? null : new ArrayList<>(Arrays.asList(a));
        } catch (RuntimeException e) {
            return null;
        } finally {
            r.recycle();
        }
    }

    private static boolean setGames(List<String> games) {
        return done(call(GAMES, GAMES_IFACE, TX_SET_GAMES, d -> d.writeStringArray(games.toArray(new String[0]))));
    }

    private static void gameMode(String pkg, boolean on) {
        done(call(GAMES, GAMES_IFACE, TX_GAME_MODE, d -> { d.writeInt(on ? 1 : 0); d.writeString(pkg); }));
    }

    // ---------------------------------------------------------------- helpers

    private interface Args { void write(Parcel d); }

    private static boolean done(Parcel r) {
        if (r != null) r.recycle();
        return r != null;
    }

    /** The reply, positioned after the exception header, or null. The caller recycles it. */
    private static Parcel call(String service, String iface, int code, Args args) {
        IBinder b = service(service);
        if (b == null) return null;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(iface);
            args.write(d);
            if (b.transact(code, d, r, 0)) {
                r.readException();
                return r;
            }
        } catch (Exception ignored) {
        } finally {
            d.recycle();
        }
        r.recycle();
        return null;
    }

    private static Set<String> saved(Context c, String key) { return new HashSet<>(sp(c).getStringSet(key, new HashSet<>())); }

    private static void remember(Context c, String key, String pkg, boolean on) {
        Set<String> s = saved(c, key);
        if (!(on ? s.add(pkg) : s.remove(pkg))) return;
        SharedPreferences.Editor e = sp(c).edit();
        e.putStringSet(key, s).commit();
    }
}
