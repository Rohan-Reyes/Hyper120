package com.custom.game120hz;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import java.util.Set;

/** Lightweight background service that keeps PowerKeeper's 120Hz overrides active. */
public class Auto120Service extends Service {
    private static final String CHANNEL_ID = "hyper120_bg";
    private static final int NOTIF_ID = 120;
    /** The beat for everything but the request itself: heartbeat, presets, widgets. */
    private static final long BEAT_MS = 15000L;
    /** How often the request may be sent again, in seconds; the user picks one (#1596). */
    static final int[] RESEND_S = {5, 15, 30, 60};
    private static final String K_RESEND = "resend_s";

    private Handler handler;
    private PowerManager powerManager;
    private BroadcastReceiver screenReceiver;
    private final PackageReceiver packageReceiver = new PackageReceiver();
    private boolean refused;

    static int resendSeconds(Context c) {
        int s = c.getSharedPreferences("hyper120_service", Context.MODE_PRIVATE).getInt(K_RESEND, 15);
        for (int ok : RESEND_S) if (ok == s) return s;
        return 15;
    }

    /** A running service picks it up at its next send. */
    static void setResendSeconds(Context c, int s) {
        c.getSharedPreferences("hyper120_service", Context.MODE_PRIVATE).edit().putInt(K_RESEND, s).apply();
        if (FpsApplier.isAutoEnabled(c)) start(c);
    }

    /** Where the user can minimise or silence the notification Android requires. */
    static Intent notificationSettings(Context c) {
        return new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.getPackageName())
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CHANNEL_ID);
    }

    /** Starts the service; a ROM or Android refusal is remembered so the next app open retries. */
    static boolean start(Context c) {
        try {
            c.startForegroundService(new Intent(c, Auto120Service.class));
            return true;
        } catch (RuntimeException e) {   // ForegroundServiceStartNotAllowedException, SecurityException
            Log.w("Hyper120", "service start refused: " + e);
            FpsApplier.setServiceBlocked(c, true);
            return false;
        }
    }

    private final Runnable periodicApply = new Runnable() {
        @Override
        public void run() {
            if (powerManager != null && !powerManager.isInteractive()) return;   // screen off: SCREEN_ON restarts the beat
            FpsApplier.markServiceAlive(Auto120Service.this);
            Plus.serviceTick(Auto120Service.this);
            handler.postDelayed(this, BEAT_MS);
        }
    };

    private final Runnable resend = new Runnable() {
        @Override
        public void run() {
            if (powerManager != null && !powerManager.isInteractive()) return;
            applyInBackground(FpsApplier.loadPackages(Auto120Service.this));
            handler.postDelayed(this, resendSeconds(Auto120Service.this) * 1000L);
        }
    };

    /** Brands other than Xiaomi: follow the app in front, or ask again for the open game. */
    private static final long FOLLOW_MS = 1500L;
    private final Runnable follow = new Runnable() {
        @Override
        public void run() {
            Backend b = Backend.other(Auto120Service.this);
            if (b == null || (powerManager != null && !powerManager.isInteractive())) return;
            b.tick(Auto120Service.this);
            handler.postDelayed(this, FOLLOW_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        createChannel();
        try {
            startForeground(NOTIF_ID, buildNotification());
        } catch (RuntimeException e) {
            Log.w("Hyper120", "foreground refused: " + e);
            refused = true;
            FpsApplier.setServiceBlocked(this, true);
            stopSelf();
            return;
        }
        FpsApplier.setServiceBlocked(this, false);
        GameCaps.init(this);   // game profiles need the list, also when no screen was opened since the reboot
        screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    handler.removeCallbacks(periodicApply);
                    handler.removeCallbacks(resend);
                    handler.removeCallbacks(follow);
                    GameWatcher.pause();
                } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    FpsApplier.markServiceAlive(context);
                    handler.removeCallbacks(resend);
                    handler.post(resend);
                    handler.removeCallbacks(periodicApply);
                    handler.postDelayed(periodicApply, BEAT_MS);
                    handler.removeCallbacks(follow);
                    handler.postDelayed(follow, FOLLOW_MS);
                    GameWatcher.resume();
                }
            }
        };
        IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screen.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenReceiver, screen);
        // Android does not deliver this one to manifest receivers, so it only works from here
        IntentFilter added = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        added.addDataScheme("package");
        registerReceiver(packageReceiver, added);
        handler.post(periodicApply);
        handler.post(resend);
        handler.postDelayed(follow, FOLLOW_MS);
        GameWatcher.start(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (refused) return START_NOT_STICKY;
        if (startId > 1) {   // already running: the time between sends may have changed. A new service keeps its send at once
            handler.removeCallbacks(resend);
            handler.postDelayed(resend, resendSeconds(this) * 1000L);
        }
        FpsApplier.syncInstalledGamesAsync(this, this::applyInBackground);   // apply stays on the main thread, like the beat
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(NOTIF_ID, buildNotification());
        }
        return START_STICKY;
    }

    private void applyInBackground(Set<String> packages) {
        FpsApplier.ApplyResult result = FpsApplier.apply120Hz(this, packages);
        if (result.powerKeeperFound && result.count > 0) FpsApplier.markServiceSent(this);
    }

    @Override
    public void onDestroy() {
        GameWatcher.stop();
        if (handler != null) {
            handler.removeCallbacks(periodicApply);
            handler.removeCallbacks(resend);
            handler.removeCallbacks(follow);
        }
        if (!refused && Backend.other(this) != null) Backend.other(this).release(this);
        if (screenReceiver != null) {
            unregisterReceiver(screenReceiver);
            unregisterReceiver(packageReceiver);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        NotificationChannel ch = new NotificationChannel(
            CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, HomeActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE);
        int fps = FpsApplier.getEffectiveTargetFps(this);
        return new Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title, fps))
            .setContentText(getString(R.string.notif_text, fps))
            .setSmallIcon(R.drawable.ic_tile)
            .setContentIntent(pi)
            .setOngoing(true)
            .build();
    }
}
