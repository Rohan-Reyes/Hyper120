package com.custom.game120hz;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.Log;
import android.view.Display;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** Sends Joyose-compatible refresh-rate override broadcasts to PowerKeeper and auto-detects games. */
public final class FpsApplier {
    private static final String TAG = "Hyper120";
    private static final String PREFS = "game_120hz_prefs";
    private static final String KEY_PACKAGES = "packages";
    private static final String KEY_IGNORED = "ignored_games";
    private static final String KEY_AUTO_ENABLED = "auto_enabled";
    private static final String KEY_AUTO_ADD_GAMES = "auto_add_games";
    private static final String KEY_AUTO_ADD_APPS = "auto_add_apps";
    private static final String KEY_TARGET_FPS = "target_fps";
    private static final String KEY_SHARE_USAGE = "share_usage";
    private static final Object PING_LOCK = new Object();
    private static final java.util.Map<String, SentRequest> lastRequests = new java.util.HashMap<>();
    private static final String KEY_LAST_REQ_RATE = "last_req_rate_";
    private static final String KEY_LAST_REQ_AT = "last_req_at_";
    private static final String KEY_ANON_ID = "anon_id";
    private static final String KEY_LAST_PING = "last_ping_ms";
    private static final String KEY_GAME_FPS_PREFIX = "game_fps_";
    private static final String KEY_SERVICE_BEAT = "service_heartbeat_ms";
    private static final String KEY_SERVICE_SENT = "service_last_sent_ms";
    private static final String KEY_ONBOARDED = "onboarded_v441_usage";
    private static final String KEY_VERIFIED_COUNT = "coffee_verified_count";
    private static final String KEY_ACTIVE_DAYS = "coffee_active_days";
    private static final String KEY_LAST_ACTIVE_DAY = "coffee_last_active_day";
    // the saved names stay, so people who said "Don't ask" to the old coffee pop-up are not asked again
    private static final String KEY_COFFEE_DISMISSED = "coffee_dismissed";
    private static final String KEY_COFFEE_SNOOZE_UNTIL = "coffee_snooze_until";
    private static final long COFFEE_SNOOZE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final String PING_URL = "https://hyper120.aten-systems.site/api/ping";
    private static final long PING_INTERVAL_MS = 12L * 60L * 60L * 1000L;
    private static final String ACTION_OVERRIDE = "com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE";
    private static final String POWERKEEPER_PKG = "com.miui.powerkeeper";

    public static final int[] SUPPORTED_FPS = {60, 90, 120, 144};

    public static final String[] DEFAULT_PACKAGES = {
        "com.mobile.legends",
        "com.roblox.client",
        "com.mojang.minecraftpe"
    };

    private FpsApplier() {}

    public static Set<String> loadPackages(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> saved = sp.getStringSet(KEY_PACKAGES, null);
        if (saved == null) {
            return new LinkedHashSet<>(Arrays.asList(DEFAULT_PACKAGES));
        }
        return new LinkedHashSet<>(saved);
    }

    public static void savePackages(Context ctx, Set<String> pkgs) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_PACKAGES, new LinkedHashSet<>(pkgs))
            .apply();
    }

    public static Set<String> loadIgnoredPackages(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> ignored = sp.getStringSet(KEY_IGNORED, null);
        return ignored == null ? new LinkedHashSet<>() : new LinkedHashSet<>(ignored);
    }

    public static void setPackageIgnored(Context ctx, String pkg, boolean ignored) {
        Set<String> set = loadIgnoredPackages(ctx);
        if (ignored) {
            set.add(pkg);
        } else {
            set.remove(pkg);
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_IGNORED, set)
            .apply();
    }

    public static boolean isAutoEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_ENABLED, true);
    }

    public static void setAutoEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_ENABLED, enabled)
            .apply();
    }

    public static boolean isAutoAddGamesEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_ADD_GAMES, true);
    }

    public static void setAutoAddGamesEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_ADD_GAMES, enabled)
            .apply();
    }

    public static boolean isAutoAddAppsEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_ADD_APPS, false);
    }

    public static void setAutoAddAppsEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_ADD_APPS, enabled)
            .apply();
    }

    private static final Set<String> EXCLUDED_SMART_PKGS = new java.util.HashSet<>(Arrays.asList(
        POWERKEEPER_PKG,
        "com.miui.securitycenter",
        "com.miui.securityadd",
        "com.miui.home",
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.contacts",
        "com.android.mms",
        "com.android.camera",
        "com.android.calculator2",
        "com.android.deskclock",
        "com.android.calendar",
        "com.google.android.gms"
    ));

    private static final String[] SMART_APP_KEYWORDS = {
        "chrome", "brave", "firefox", "mozilla", "opera", "emmx", "vivaldi", "duckduckgo",
        "mark.via", "spotify", "youtube", "musically", "trill", "tiktok", "instagram",
        "twitter", "reddit", "discord", "telegram", "whatsapp", "facebook", "orca",
        "snapchat", "threads", "pinterest", "netflix", "twitch", "bilibili", "bstar",
        "maps", "waze", "kindle", "tachiyomi", "mihon"
    };

    /**
     * Heuristic for general (non-game) apps that benefit from 120Hz scrolling/playback
     * when the system otherwise clamps them to 60Hz. Excludes games and core system utilities.
     */
    public static boolean isSmartAppCandidate(ApplicationInfo ai) {
        if (ai == null || ai.packageName == null || isGameApp(ai)) return false;
        String pkg = ai.packageName;
        if (EXCLUDED_SMART_PKGS.contains(pkg)) return false;
        if (pkg.startsWith("com.android.") || pkg.startsWith("com.miui.power") || pkg.startsWith("com.miui.security")) {
            return false;
        }
        int cat = ai.category;
        if (cat == ApplicationInfo.CATEGORY_SOCIAL
            || cat == ApplicationInfo.CATEGORY_VIDEO
            || cat == ApplicationInfo.CATEGORY_NEWS
            || cat == ApplicationInfo.CATEGORY_IMAGE
            || cat == ApplicationInfo.CATEGORY_AUDIO) {
            return true;
        }
        String lower = pkg.toLowerCase(java.util.Locale.ROOT);
        for (String kw : SMART_APP_KEYWORDS) {
            if (lower.contains(kw)) return true;
        }
        return false;
    }

    public static int[] detectSupportedFps(Context ctx) {
        TreeSet<Integer> rates = new TreeSet<>();
        try {
            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm != null ? dm.getDisplay(Display.DEFAULT_DISPLAY) : null;
            if (d != null) {
                for (Display.Mode m : d.getSupportedModes()) {
                    int r = Math.round(m.getRefreshRate());
                    if (r == 58 || r == 59) r = 60;   // a 59.4 Hz screen is a 60 Hz one
                    if (r >= 60) {
                        rates.add(r);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (rates.isEmpty()) {
            return new int[]{60, 90, 120};
        }
        int[] out = new int[rates.size()];
        int i = 0;
        for (int r : rates) {
            out[i++] = r;
        }
        return out;
    }

    /** Standard rates we offer. Above 120 only appears when the screen really supports it. */
    private static final int[] STANDARD_RATES = {60, 90, 120, 144, 165, 185};

    /** Rates for the selector: standard rates this screen supports (60/90/120, plus 144/165/185 if available). */
    public static int[] selectableRates(Context ctx) {
        int[] supported = detectSupportedFps(ctx);
        java.util.List<Integer> out = new ArrayList<>();
        for (int r : STANDARD_RATES) {
            for (int s : supported) {
                if (Math.abs(s - r) <= 1) {
                    out.add(r);
                    break;
                }
            }
        }
        if (out.isEmpty()) {
            for (int s : supported) out.add(s);
        }
        int[] arr = new int[out.size()];
        for (int i = 0; i < arr.length; i++) arr[i] = out.get(i);
        return arr;
    }

    /**
     * The rate the user can actually get right now: their chosen target, capped by the phone's own
     * refresh setting (e.g. 60 while Settings → Display → Refresh rate is on 60Hz). The saved choice
     * is kept, so it comes back when the phone is set to 120Hz again.
     */
    public static int getEffectiveTargetFps(Context ctx) {
        return effectiveRate(ctx, getTargetFps(ctx));
    }

    /** For loops over many games: the phone's setting is read once, not once per game. */
    private static int effectiveRate(boolean systemLow, int target) { return target > 60 && systemLow ? 60 : target; }

    private static int effectiveRate(Context ctx, int target) {
        return isRateLocked(ctx, target) ? 60 : target;
    }

    /** Standard (60 Hz) gets a setup prompt. Higher settings are advisory because vendor
     * settings can report a base rate while a higher display mode is available. */
    public static boolean isRateLocked(Context ctx, int rate) {
        return rate > 60 && isSystemRefreshTooLow(ctx);
    }

    public static int getMaxSupportedFps(Context ctx) {
        int[] supported = detectSupportedFps(ctx);
        return supported[supported.length - 1];
    }

    /** Marketing name ("Xiaomi 14") when the ROM exposes it, else brand + model code. */
    public static String getDeviceName(Context ctx) {
        try {
            String n = android.provider.Settings.Global.getString(ctx.getContentResolver(), "device_name");
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (Exception ignored) {
        }
        String brand = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        return model.toLowerCase().startsWith(brand.toLowerCase()) ? model : (brand + " " + model).trim();
    }

    /** For reports, which are public: never the name the user gave the phone. */
    static String modelName() {
        String market = prop("ro.product.marketname");
        if (!market.isEmpty()) return market;
        String brand = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        return model.toLowerCase(java.util.Locale.ROOT).startsWith(brand.toLowerCase(java.util.Locale.ROOT)) ? model : (brand + " " + model).trim();
    }

    public static String getDeviceSummary(Context ctx) {
        String name = getDeviceName(ctx);
        return name + " (" + Build.DEVICE + ") \u2022 Android " + Build.VERSION.RELEASE
            + " \u2022 Max " + getMaxSupportedFps(ctx) + "Hz";
    }

    public static int getTargetFps(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int saved = sp.getInt(KEY_TARGET_FPS, -1);
        if (saved > 0) {
            return saved;
        }
        return getMaxSupportedFps(ctx);
    }

    public static void setTargetFps(Context ctx, int fps) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_TARGET_FPS, fps)
            .apply();
    }

    public static boolean isGameApp(ApplicationInfo ai) {
        return (ai.category == ApplicationInfo.CATEGORY_GAME)
            || ((ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0);
    }

    /** A game by Android's own category, or one from our list. */
    static boolean isGame(Context ctx, String pkg) {
        if (GameCaps.get(pkg) != null) return true;
        try {
            return isGameApp(ctx.getPackageManager().getApplicationInfo(pkg, 0));
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Auto-adds installed games and (when enabled) qualifying general apps unless manually unchecked. */
    public static Set<String> syncInstalledGames(Context ctx) {
        Set<String> pkgs = loadPackages(ctx);
        boolean addGames = isAutoAddGamesEnabled(ctx);
        boolean addApps = isAutoAddAppsEnabled(ctx);
        if (!addGames && !addApps) {
            return pkgs;
        }
        GameCaps.init(ctx);
        Set<String> ignored = loadIgnoredPackages(ctx);
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        Set<String> found = new LinkedHashSet<>();
        String selfPkg = ctx.getPackageName();
        for (ApplicationInfo ai : apps) {
            if (selfPkg.equals(ai.packageName)) continue;
            if (pkgs.contains(ai.packageName)) continue;   // already selected: skip the binder call
            if (ignored.contains(ai.packageName)) continue;
            boolean qualify = (addGames && (isGameApp(ai) || GameCaps.get(ai.packageName) != null)) || (addApps && isSmartAppCandidate(ai));
            if (qualify && pm.getLaunchIntentForPackage(ai.packageName) != null) {
                found.add(ai.packageName);
            }
        }
        if (found.isEmpty()) return pkgs;
        // Merge into the freshest saved list, so a toggle made while the scan ran is not overwritten.
        synchronized (SYNC_LOCK) {
            Set<String> fresh = loadPackages(ctx);
            found.removeAll(loadIgnoredPackages(ctx));   // unticked while the scan ran
            if (fresh.addAll(found)) {
                savePackages(ctx, fresh);
                Hyper120Widget.updateAll(ctx);
            }
            return fresh;
        }
    }

    /** Ticked apps that are really on this phone, as the app list counts them. */
    static int installedCount(Context ctx) {
        int n = 0;
        for (String p : loadPackages(ctx)) {
            try {
                ctx.getPackageManager().getApplicationInfo(p, 0);
                n++;
            } catch (PackageManager.NameNotFoundException notInstalled) {
                // e.g. from the default list
            }
        }
        return n;
    }

    /** Ticks or unticks one app on top of the saved list, which the background may have added games to meanwhile. */
    static Set<String> setSelected(Context ctx, String pkg, boolean on) {
        synchronized (SYNC_LOCK) {
            Set<String> fresh = loadPackages(ctx);
            if (on) fresh.add(pkg);
            else fresh.remove(pkg);
            savePackages(ctx, fresh);
            return fresh;
        }
    }

    private static final Object SYNC_LOCK = new Object();
    private static final java.util.concurrent.ExecutorService SCANNER =
        java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "hyper120-scan");
            t.setDaemon(true);
            return t;
        });
    /** The thread the last scan ran on; read by tests. */
    static volatile Thread lastScanThread;

    /**
     * Runs {@link #syncInstalledGames} off the main thread (one binder call per installed app is
     * slow on phones with hundreds of apps) and hands the result to {@code onDone} on the main thread.
     */
    public static void syncInstalledGamesAsync(Context ctx, java.util.function.Consumer<Set<String>> onDone) {
        Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        SCANNER.execute(() -> {
            lastScanThread = Thread.currentThread();
            Set<String> result;
            try {
                result = syncInstalledGames(app);
            } catch (RuntimeException e) {
                Log.w(TAG, "Installed-app scan failed", e);
                return;
            }
            if (onDone != null) main.post(() -> onDone.accept(result));
        });
    }

    /** Adds qualifying general apps now and returns how many new apps were added. */
    public static int syncSmartAppsCount(Context ctx) {
        Set<String> before = loadPackages(ctx);
        Set<String> after = syncInstalledGames(ctx);
        int added = 0;
        for (String p : after) {
            if (!before.contains(p)) added++;
        }
        return added;
    }

    public static final class ApplyResult {
        public final int count;
        public final int fps;
        public final boolean powerKeeperFound;
        public final List<String> packages;
        /** The ROM threw on the broadcast; see {@link #sendRefusal}. */
        public boolean refused;

        ApplyResult(int count, int fps, boolean powerKeeperFound, List<String> packages) {
            this.count = count;
            this.fps = fps;
            this.powerKeeperFound = powerKeeperFound;
            this.packages = packages;
        }
    }

    static final class SentRequest {
        final int rate;
        final long sentAt;

        SentRequest(int rate) {
            this(rate, android.os.SystemClock.elapsedRealtime());
        }

        SentRequest(int rate, long sentAt) {
            this.rate = rate;
            this.sentAt = sentAt;
        }
    }

    static SentRequest lastRequest(String pkg) {
        synchronized (lastRequests) {
            return lastRequests.get(pkg);
        }
    }

    /** The last request for a game, also from an earlier run of the app (the map dies with the process). */
    static SentRequest lastRequest(Context ctx, String pkg) {
        if (pkg == null) return null;
        SentRequest mem = lastRequest(pkg);
        if (mem != null || ctx == null) return mem;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            int rate = sp.getInt(KEY_LAST_REQ_RATE + pkg, 0);
            long at = sp.getLong(KEY_LAST_REQ_AT + pkg, 0L);
            if (rate <= 0 || at <= 0) return null;
            long age = Math.max(0L, System.currentTimeMillis() - at);
            return new SentRequest(rate, android.os.SystemClock.elapsedRealtime() - age);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static boolean isPowerKeeperInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(POWERKEEPER_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** This phone has a way to ask for a rate: PowerKeeper, or another brand's {@link Backend}. */
    static boolean isSupported(Context ctx) { return Backend.get(ctx) != null; }

    public static ApplyResult apply120Hz(Context ctx, Set<String> pkgs) {
        return applyTargetFps(ctx, pkgs, getEffectiveTargetFps(ctx));
    }

    public static ApplyResult applyTargetFps(Context ctx, Set<String> pkgs, int fps) {
        Backend other = Backend.other(ctx);
        if (other != null) return applyOther(ctx, other, pkgs, fps);
        boolean pkFound = isPowerKeeperInstalled(ctx);
        List<String> sent = new ArrayList<>();
        String refusal = null;
        SharedPreferences.Editor remember = null;
        PackageManager pm = ctx.getPackageManager();
        boolean systemLow = isSystemRefreshTooLow(ctx);
        for (String pkg : pkgs) {
            String trimmed = pkg.trim();
            if (trimmed.isEmpty()) continue;
            // Selected but not installed (e.g. from the default list): skip, so counts match the app list.
            // PackageReceiver re-applies when a game is installed later.
            try {
                pm.getApplicationInfo(trimmed, 0);
            } catch (PackageManager.NameNotFoundException notInstalled) {
                continue;
            }
            int own = getGameFps(ctx, trimmed);
            Intent intent = new Intent(ACTION_OVERRIDE);
            intent.putExtra("override_pkg_name", trimmed);
            int rate = trimmed.equals(ctx.getPackageName()) ? fps : Plus.cap(ctx, effectiveRate(systemLow, own > 0 ? own : fps));
            intent.putExtra("override_freshrate", rate);
            intent.setPackage(POWERKEEPER_PKG);
            try {
                ctx.sendBroadcast(intent);
            } catch (RuntimeException e) {   // some ROM builds guard PowerKeeper; the rest would fail the same way
                refusal = e.toString();
                Log.w(TAG, "override refused: " + refusal);
                break;
            }
            if (pkFound) {
                synchronized (lastRequests) {
                    lastRequests.put(trimmed, new SentRequest(rate));
                }
                if (remember == null) remember = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
                remember.putInt(KEY_LAST_REQ_RATE + trimmed, rate)
                    .putLong(KEY_LAST_REQ_AT + trimmed, System.currentTimeMillis());
            }
            sent.add(trimmed);
        }
        if (remember != null) remember.apply();
        Log.i(TAG, "applyTargetFps: fps=" + fps + " sent=" + sent.size() + " powerKeeperFound=" + pkFound + " pkgs=" + sent);
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (refusal != null) sp.edit().putString(KEY_SEND_REFUSED, refusal).apply();
        else if (!sent.isEmpty() && sp.contains(KEY_SEND_REFUSED)) sp.edit().remove(KEY_SEND_REFUSED).apply();
        ApplyResult result = new ApplyResult(sent.size(), fps, pkFound, sent);
        result.refused = refusal != null;
        return result;
    }

    /** Ends a self test started with {@link #applyTargetFps}. */
    static void endTest(Context ctx) {
        // all of them: Shizuku may have started or stopped during the test, and with it the method changes
        for (Backend b : new Backend[]{Backend.ANDROID, Backend.OVERLAY, Backend.SAMSUNG, Backend.VIVO, Backend.OPLUS}) b.endTest(ctx);
        // PowerKeeper keeps the last rate it was sent, so a 90 Hz test would stay on Hyper120's own screens
        if (Backend.other(ctx) == null) applyTargetFps(ctx, java.util.Collections.singleton(ctx.getPackageName()), getEffectiveTargetFps(ctx));
    }

    /** Brands without PowerKeeper. Their requests run in the background; a refusal shows up in {@link #sendRefusal}. */
    private static ApplyResult applyOther(Context ctx, Backend b, Set<String> pkgs, int fps) {
        String self = ctx.getPackageName();
        boolean selfTest = pkgs.size() == 1 && pkgs.contains(self);
        Set<String> all = new LinkedHashSet<>(pkgs);
        Set<String> chosen = loadPackages(ctx);
        if (!selfTest && chosen.containsAll(pkgs)) all = chosen;   // one game re-sent: the others stay asked for
        java.util.Map<String, Integer> rates = new java.util.LinkedHashMap<>();
        List<String> sent = new ArrayList<>();
        SharedPreferences.Editor remember = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        for (String p : all) {
            String pkg = p.trim();
            if (pkg.isEmpty()) continue;
            try {
                ctx.getPackageManager().getApplicationInfo(pkg, 0);
            } catch (PackageManager.NameNotFoundException notInstalled) {
                continue;
            }
            int own = getGameFps(ctx, pkg);
            int rate = pkg.equals(self) ? fps : Plus.cap(ctx, effectiveRate(ctx, own > 0 ? own : fps));
            rates.put(pkg, rate);
            if (!pkgs.contains(p)) continue;
            sent.add(pkg);
            if (b.need(ctx) != Backend.NEED_NONE) continue;
            synchronized (lastRequests) {
                lastRequests.put(pkg, new SentRequest(rate));
            }
            remember.putInt(KEY_LAST_REQ_RATE + pkg, rate).putLong(KEY_LAST_REQ_AT + pkg, System.currentTimeMillis());
        }
        remember.apply();
        if (selfTest) setSendRefusal(ctx, null);   // a new test gets a new answer
        b.apply(ctx, rates, selfTest);
        ApplyResult result = new ApplyResult(sent.size(), fps, true, sent);
        result.refused = b.need(ctx) != Backend.NEED_NONE;
        return result;
    }

    // ---------------------------------------------------------------- ROM refusals

    private static final String KEY_SEND_REFUSED = "rom_send_refused";
    private static final String KEY_SERVICE_BLOCKED = "rom_service_blocked";

    static void setSendRefusal(Context ctx, String why) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (why != null) {
            Log.w(TAG, "request refused: " + why);
            sp.edit().putString(KEY_SEND_REFUSED, why).apply();
        } else if (sp.contains(KEY_SEND_REFUSED)) {
            sp.edit().remove(KEY_SEND_REFUSED).apply();
        }
    }

    /** Why the last override broadcast was refused, or null once one has gone through again. */
    static String sendRefusal(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SEND_REFUSED, null);
    }

    /** The background service was not allowed to start, so the next app open has to start it. */
    static boolean isServiceBlocked(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SERVICE_BLOCKED, false);
    }

    static void setServiceBlocked(Context ctx, boolean blocked) {
        if (blocked == isServiceBlocked(ctx)) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SERVICE_BLOCKED, blocked).apply();
    }

    // ---------------------------------------------------------------- per-game rate

    /** Rate chosen for one game, or 0 to follow the global target. */
    public static int getGameFps(Context ctx, String pkg) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_GAME_FPS_PREFIX + pkg, 0);
    }

    /** Every per-game rate that differs from the global target (package -> Hz). */
    public static java.util.Map<String, Integer> gameRates(Context ctx) {
        java.util.Map<String, Integer> out = new java.util.TreeMap<>();
        for (java.util.Map.Entry<String, ?> e : ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getAll().entrySet()) {
            if (e.getKey().startsWith(KEY_GAME_FPS_PREFIX) && e.getValue() instanceof Integer) {
                out.put(e.getKey().substring(KEY_GAME_FPS_PREFIX.length()), (Integer) e.getValue());
            }
        }
        return out;
    }

    /** Replaces all per-game rates (profiles and backup import). */
    public static void setGameRates(Context ctx, java.util.Map<String, Integer> rates) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = sp.edit();
        for (String k : sp.getAll().keySet()) if (k.startsWith(KEY_GAME_FPS_PREFIX)) e.remove(k);
        for (java.util.Map.Entry<String, Integer> r : rates.entrySet()) {
            if (r.getValue() != null && r.getValue() > 0) e.putInt(KEY_GAME_FPS_PREFIX + r.getKey(), r.getValue());
        }
        e.apply();
    }

    public static void saveIgnoredPackages(Context ctx, Set<String> pkgs) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_IGNORED, new LinkedHashSet<>(pkgs)).apply();
    }

    public static int getEffectiveGameFps(Context ctx, String pkg) {
        int own = getGameFps(ctx, pkg);
        return own > 0 ? effectiveRate(ctx, own) : getEffectiveTargetFps(ctx);
    }

    public static void setGameFps(Context ctx, String pkg, int fps) {
        SharedPreferences.Editor e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (fps > 0) e.putInt(KEY_GAME_FPS_PREFIX + pkg, fps);
        else e.remove(KEY_GAME_FPS_PREFIX + pkg);
        e.apply();
    }

    // ---------------------------------------------------------------- health

    /** Written by Auto120Service on every loop so the UI can tell if HyperOS killed it. */
    public static void markServiceAlive(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_SERVICE_BEAT, System.currentTimeMillis()).apply();
    }

    static long updatedAt(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    public static long lastServiceBeat(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_SERVICE_BEAT, 0L);
    }

    public static void markServiceSent(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_SERVICE_SENT, System.currentTimeMillis()).apply();
    }

    public static String backgroundReport(Context ctx) {
        long now = System.currentTimeMillis();
        return "- Background override: " + (isAutoEnabled(ctx) ? "on" : "off")
            + "\n- Last service heartbeat: " + reportAge(now, lastServiceBeat(ctx))
            + "\n- Last background request sent: " + reportAge(now,
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_SERVICE_SENT, 0L)) + "\n"
            + (Backend.other(ctx) instanceof SettingsBackend && ((SettingsBackend) Backend.other(ctx)).gameLimit(ctx) != null
                ? "- Android game limit: " + ((SettingsBackend) Backend.other(ctx)).gameLimit(ctx) + "\n" : "")
            + (sendRefusal(ctx) == null ? "" : "- Override refused: " + sendRefusal(ctx) + "\n")
            + (isServiceBlocked(ctx) ? "- Background service start: refused\n" : "");
    }

    private static String reportAge(long now, long timestamp) {
        return timestamp > 0 && timestamp <= now ? (now - timestamp) / 1000 + " seconds ago" : "unavailable";
    }

    /** True when this install was already set up by an older version (so the guide is a re-check, not a reset). */
    public static boolean isUpdateFromOlder(Context ctx) {
        android.content.SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return p.contains("onboarded_v42") || p.contains(KEY_TARGET_FPS) || p.contains(KEY_AUTO_ENABLED);
    }

    public static boolean isOnboarded(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ONBOARDED, false);
    }

    public static void setOnboarded(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ONBOARDED, true).apply();
    }

    // ---------------------------------------------------------------- system refresh-rate setting

    /**
     * The refresh rate chosen in the phone's own Settings → Display → Refresh rate, or -1 if it
     * can't be read. PowerKeeper can't raise a game above this, so 60 here means no game gets 120.
     * HyperOS keeps it in Secure "user_refresh_rate" / "miui_refresh_rate"; AOSP in System "peak_refresh_rate".
     */
    public static int getSystemRefreshSetting(Context ctx) {
        android.content.ContentResolver cr = ctx.getContentResolver();
        for (String key : new String[]{"user_refresh_rate", "miui_refresh_rate"}) {
            try {
                int v = android.provider.Settings.Secure.getInt(cr, key, -1);
                if (v > 0) return v;
            } catch (Throwable ignored) {
            }
        }
        try {
            float v = android.provider.Settings.System.getFloat(cr, "peak_refresh_rate", -1f);
            if (v > 0 && !Float.isInfinite(v)) return Math.round(v);
        } catch (Throwable ignored) {
        }
        return -1;
    }

    /** True when the phone itself is set to a low refresh rate (e.g. 60Hz "Standard"). */
    public static boolean isSystemRefreshTooLow(Context ctx) {
        if (Backend.other(ctx) != null) return false;   // elsewhere that setting doesn't cap a request, and may be our own
        int v = getSystemRefreshSetting(ctx);
        return v > 0 && v < 90 && getMaxSupportedFps(ctx) >= 90;
    }

    // ---------------------------------------------------------------- device / ROM info

    static String prop(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object v = sp.getMethod("get", String.class).invoke(null, key);
            return v == null ? "" : v.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    /** "CN", "Global", "EEA", "India"... from the ROM's build properties. */
    public static String romRegion() {
        String mod = prop("ro.product.mod_device").toLowerCase(java.util.Locale.ROOT);
        if (mod.contains("_eea")) return "EEA";
        if (mod.contains("_in_")) return "India";
        if (mod.contains("_ru")) return "Russia";
        if (mod.contains("_id_")) return "Indonesia";
        if (mod.contains("_tw")) return "Taiwan";
        if (mod.contains("_tr")) return "Turkey";
        if (mod.contains("_global")) return "Global";
        String r = prop("ro.miui.build.region");
        if (r.isEmpty()) r = prop("ro.miui.region");
        if (r.equalsIgnoreCase("cn")) return "CN";
        if (r.equalsIgnoreCase("global")) return "Global";
        return r.isEmpty() ? "Unknown" : r.toUpperCase(java.util.Locale.ROOT);
    }

    /** e.g. "HyperOS OS3.0 (OS3.0.307.0.WNCCNXM)" or "MIUI V14 (...)". */
    public static String romVersion() {
        String os = prop("ro.mi.os.version.name");
        String inc = prop("ro.mi.os.version.incremental");
        if (inc.isEmpty()) inc = prop("ro.build.version.incremental");
        if (!os.isEmpty()) return "HyperOS " + os + " (" + inc + ")";
        String miui = prop("ro.miui.ui.version.name");
        if (!miui.isEmpty()) return "MIUI " + miui + " (" + inc + ")";
        return Build.DISPLAY;
    }

    /** Multi-line device block used in GitHub reports. */
    private static String needNote(int need) {
        String[] what = {"", "background override", "usage access", "Shizuku", "display over other apps"};
        return need == Backend.NEED_NONE ? "" : ", still needs " + what[need];
    }

    public static String deviceReport(Context ctx) {
        return "Device: " + modelName() + " (" + Build.MODEL + ", " + Build.DEVICE + ")\n"
            + "ROM: " + romVersion() + " | Region: " + romRegion() + "\n"
            + "Android: " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
            + "Panel max: " + getMaxSupportedFps(ctx) + "Hz | Target: " + getTargetFps(ctx) + "Hz"
            + " | Phone refresh setting: " + (getSystemRefreshSetting(ctx) > 0 ? getSystemRefreshSetting(ctx) + "Hz" : "unknown") + "\n"
            + "PowerKeeper: " + (isPowerKeeperInstalled(ctx) ? "found" : "missing")
            + (Backend.other(ctx) == null ? "" : " | Method: " + Backend.other(ctx).id + " (experimental)" + needNote(Backend.other(ctx).need(ctx)))
            + " | Hyper120 v" + appVersion(ctx);
    }

    /** True when Android Battery Saver / Power Save Mode is currently active. */
    public static boolean isBatterySaverOn(Context ctx) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isUsageSharingEnabled(Context ctx) {
        return true;
    }

    static void setUsageSharingEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHARE_USAGE, true).apply();
        pingActiveUser(ctx);
    }

    /** Sends an anonymous ping at most once per 12 hours after setup finishes. */
    public static void pingActiveUser(Context ctx) {
        if (!isOnboarded(ctx)) return;
        Context app = ctx.getApplicationContext();
        new Thread(() -> {
            synchronized (PING_LOCK) {
                sendUsagePing(app);
            }
        }, "Hyper120 usage").start();
    }

    private static void sendUsagePing(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        if (now - sp.getLong(KEY_LAST_PING, 0L) < PING_INTERVAL_MS) {
            return;
        }
        String id = sp.getString(KEY_ANON_ID, null);
        if (id == null || id.isEmpty()) {
            id = UUID.randomUUID().toString();
            sp.edit().putString(KEY_ANON_ID, id).apply();
        }
        HttpURLConnection conn = null;
        try {
            URL url = new URL(PING_URL + "?id=" + id + "&v=" + appVersion(ctx));
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestMethod("GET");
            if (conn.getResponseCode() == 200) {
                sp.edit().putLong(KEY_LAST_PING, System.currentTimeMillis()).apply();
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Records a distinct calendar day the user actively opened Hyper120. */
    /** The random install ID used by the usage ping (created on first use). */
    static String installId(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String id = sp.getString(KEY_ANON_ID, null);
        if (id == null || id.isEmpty()) {
            id = UUID.randomUUID().toString();
            sp.edit().putString(KEY_ANON_ID, id).apply();
        }
        return id;
    }

    public static void recordAppActiveDay(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        String last = sp.getString(KEY_LAST_ACTIVE_DAY, "");
        if (!today.equals(last)) {
            int days = sp.getInt(KEY_ACTIVE_DAYS, 0) + 1;
            sp.edit().putString(KEY_LAST_ACTIVE_DAY, today).putInt(KEY_ACTIVE_DAYS, days).apply();
        }
    }

    /** Records a passing Apply display verification test. */
    public static void recordVerifiedWorking(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putInt(KEY_VERIFIED_COUNT, sp.getInt(KEY_VERIFIED_COUNT, 0) + 1).apply();
    }

    /** How often the override was measured working on this phone. */
    static int verifiedCount(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_VERIFIED_COUNT, 0);
    }

    /** True when the app is verified working and actively used, and the user hasn't dismissed/snoozed. */
    public static boolean shouldShowGamePrompt(Context ctx) {
        if (!isOnboarded(ctx) || !isPowerKeeperInstalled(ctx)) return false;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.getBoolean(KEY_COFFEE_DISMISSED, false)) return false;
        if (System.currentTimeMillis() < sp.getLong(KEY_COFFEE_SNOOZE_UNTIL, 0L)) return false;
        int verified = sp.getInt(KEY_VERIFIED_COUNT, 0);
        int days = sp.getInt(KEY_ACTIVE_DAYS, 0);
        return (verified >= 2 && days >= 2) || verified >= 3;
    }

    public static void snoozeGamePrompt(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_COFFEE_SNOOZE_UNTIL, System.currentTimeMillis() + COFFEE_SNOOZE_MS).apply();
    }

    public static void dismissGamePrompt(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_COFFEE_DISMISSED, true).apply();
    }

    public static String appVersion(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
