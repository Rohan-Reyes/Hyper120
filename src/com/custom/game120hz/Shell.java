package com.custom.game120hz;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import rikka.shizuku.Shizuku;

/**
 * Optional shell access through Shizuku (started with Wireless debugging or a PC). Everything that
 * needs it degrades to a copyable "adb shell" command when Shizuku isn't installed, running or allowed.
 */
final class Shell {
    static final int NOT_INSTALLED = 0, NOT_RUNNING = 1, NO_PERMISSION = 2, READY = 3;
    static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    static final String SHIZUKU_URL = Plus.STORE
        ? "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api" : "https://shizuku.rikka.app/download/";
    static final String SHIZUKU_GUIDE_URL = "https://shizuku.rikka.app/guide/setup/";
    private static final int REQ = 120;

    interface Callback { void done(Result r); }

    static final class Result {
        final int code;
        final String out;
        Result(int code, String out) { this.code = code; this.out = out; }
        boolean ok() { return code == 0; }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();
    private static volatile IShellService service;
    private static volatile CountDownLatch bound;
    private static boolean hooked;
    private static Shizuku.UserServiceArgs args;

    private static final ServiceConnection CONN = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            if (b != null && b.pingBinder()) service = IShellService.Stub.asInterface(b);
            CountDownLatch l = bound;
            if (l != null) l.countDown();
            notifyChanged();
        }
        @Override public void onServiceDisconnected(ComponentName n) {
            service = null;
            notifyChanged();
        }
    };

    private Shell() {}

    /** Registers Shizuku listeners once; safe to call from every screen and thread. */
    static synchronized void init(Context c) {
        if (hooked) return;
        hooked = true;
        Context app = c.getApplicationContext();
        args = new Shizuku.UserServiceArgs(new ComponentName(app.getPackageName(), ShellService.class.getName()))
            .daemon(false).processNameSuffix("shell").debuggable(false).version(1);
        try {
            Shizuku.addBinderReceivedListenerSticky(Shell::notifyChanged);
            Shizuku.addBinderDeadListener(() -> { service = null; notifyChanged(); });
            Shizuku.addRequestPermissionResultListener((code, result) -> notifyChanged());
        } catch (Throwable ignored) {
        }
    }

    static void addListener(Runnable r) { listeners.add(r); }
    static void removeListener(Runnable r) { listeners.remove(r); }

    private static void notifyChanged() {
        MAIN.post(() -> { for (Runnable r : listeners) r.run(); });
    }

    static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static int state(Context c) {
        try {
            if (!Shizuku.pingBinder()) return installed(c) ? NOT_RUNNING : NOT_INSTALLED;
            if (Shizuku.isPreV11()) return NOT_RUNNING;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ? READY : NO_PERMISSION;
        } catch (Throwable t) {
            return installed(c) ? NOT_RUNNING : NOT_INSTALLED;
        }
    }

    static boolean ready(Context c) { return state(c) == READY; }

    /** "ADB" when Shizuku runs as shell, "root" when it was started with root. */
    static String mode() {
        try { return Shizuku.getUid() == 0 ? "root" : "ADB"; } catch (Throwable t) { return "ADB"; }
    }

    static void requestPermission() {
        try {
            if (Shizuku.shouldShowRequestPermissionRationale()) return;   // user picked "deny and don't ask"
            Shizuku.requestPermission(REQ);
        } catch (Throwable ignored) {
        }
    }

    /** Runs on a background thread; binds the shell service when needed (up to 10 s: phones with little memory start it slowly). */
    static Result execSync(Context c, String cmd) {
        init(c);   // after a reboot the service runs without any screen having done it
        if (!ready(c)) return new Result(-2, "Shizuku not ready");
        IShellService s = service;
        if (s == null) {
            CountDownLatch l = new CountDownLatch(1);
            bound = l;
            MAIN.post(() -> {
                try { Shizuku.bindUserService(args, CONN); } catch (Throwable t) { l.countDown(); }
            });
            try { l.await(10, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
            s = service;
            if (s == null) return new Result(-3, "Could not start the Shizuku shell service");
        }
        try {
            String raw = s.exec(cmd);
            int nl = raw.indexOf('\n');
            int code = -1;
            try { code = Integer.parseInt(raw.substring(0, nl).trim()); } catch (Exception ignored) {}
            return new Result(code, nl >= 0 ? raw.substring(nl + 1) : raw);
        } catch (Throwable t) {
            service = null;
            return new Result(-4, String.valueOf(t));
        }
    }

    /** Async; the callback runs on the main thread. */
    static void exec(Context c, String cmd, Callback cb) {
        Context app = c.getApplicationContext();
        POOL.execute(() -> {
            Result r = execSync(app, cmd);
            if (cb != null) MAIN.post(() -> cb.done(r));
        });
    }

    static void unbind() {
        try { if (service != null) Shizuku.unbindUserService(args, CONN, true); } catch (Throwable ignored) {}
        service = null;
    }

    /** The same command for a PC: adb shell '...'. */
    static String adb(String cmd) {
        return "adb shell \"" + cmd.replace("\"", "\\\"") + "\"";
    }
}
