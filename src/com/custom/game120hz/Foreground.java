package com.custom.game120hz;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which app is in front. Uses usage access when the user granted it, otherwise Shizuku.
 * Only the package name in front right now is looked at; nothing is stored or sent.
 */
final class Foreground {
    private static final Pattern FOCUS = Pattern.compile("u\\d+ ([A-Za-z0-9_.]+)/");
    private static String current = "";
    private static long queriedTo;
    private static boolean asking;

    private Foreground() {}

    static boolean usageAccess(Context c) {
        AppOpsManager ops = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
        return ops != null && ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    static boolean available(Context c) { return usageAccess(c) || Shell.ready(c); }

    /** Latest known package in front, or "". With Shizuku the answer is refreshed for the next call. */
    static String get(Context c) {
        if (usageAccess(c)) {
            UsageStatsManager m = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            long from = queriedTo == 0 || now < queriedTo ? now - 3_600_000L : queriedTo - 2000L;   // clock set back: start over
            UsageEvents ev = m == null ? null : m.queryEvents(from, now);
            queriedTo = now;
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev != null && ev.hasNextEvent()) {
                ev.getNextEvent(e);
                if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) current = e.getPackageName();
            }
        } else if (Shell.ready(c)) {
            if (!asking) {
                asking = true;
                Shell.exec(c, "dumpsys window | grep -m1 mCurrentFocus", r -> {
                    asking = false;
                    Matcher m = FOCUS.matcher(r.out);
                    if (m.find()) current = m.group(1);
                });
            }
        } else {
            current = "";
        }
        return current;
    }
}
