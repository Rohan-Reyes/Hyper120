package com.custom.game120hz;

import android.content.Context;
import android.os.IBinder;
import android.os.Parcel;

/**
 * vivo and iQOO: the "rms" service (com.vivo.rms.IRM) takes refresh-rate votes from any app.
 * Parcel layout and vote rules adapted from vivo-HighRefresh-NoRoot, Copyright (c) AndroPlus,
 * MIT licence: see Credits in README.md.
 */
final class VivoBackend extends FollowBackend {
    static final String SERVICE = "rms";
    private static final int TX_RELEASE = 24, TX_ACQUIRE = 31;
    /** The system numbers its own votes from 1; vivo HiHz uses 900001 and 900002. */
    static final long HANDLE = 912001;
    /** -100 to 100. An iQOO Pad Ultra on OriginOS 7 ignores every rate asked for with -1; vivo's own adb path sends 100. */
    private static final int PRIORITY = 100, FLAGS = 14;
    private static final String K_HANDLE = "vivo_handle";

    VivoBackend() { super("vivo", "OriginOS"); }

    /**
     * A vote for a handle that already holds one is ignored, and a release can land after the vote that
     * follows it. So two handles take turns: the new vote goes in first, then the old one is dropped.
     */
    @Override String pin(Context c, String pkg, int hz) {
        IBinder b = service(SERVICE);
        if (b == null) return "rms service missing";
        long old = sp(c).getLong(K_HANDLE, 0), next = old == HANDLE ? HANDLE + 1 : HANDLE;
        sp(c).edit().putLong(K_HANDLE, next).commit();   // before the vote: it outlives this process
        Parcel d = Parcel.obtain();
        try {
            writeVote(d, next, hz);
            if (!b.transact(TX_ACQUIRE, d, null, IBinder.FLAG_ONEWAY)) return "rms refused the vote";
        } catch (Exception e) {
            return e.toString();
        } finally {
            d.recycle();
        }
        if (old != 0) drop(b, old);
        return null;
    }

    /** No interface token: vivo's own caller does not write one. */
    static void writeVote(Parcel d, long handle, int hz) {
        d.writeLong(handle);
        d.writeString("FixRate");
        d.writeString("Hyper120");
        for (int v : new int[]{-1 /* every display */, 0, hz, 0, 0, 0, PRIORITY, 0, 0 /* caller: the system */, 0, FLAGS, 0, 0}) d.writeInt(v);
    }

    @Override boolean unpin(Context c) {
        IBinder b = service(SERVICE);
        if (b == null || !(drop(b, HANDLE) & drop(b, HANDLE + 1))) return false;
        sp(c).edit().remove(K_HANDLE).commit();
        return true;
    }

    @Override boolean dirty(Context c) { return sp(c).contains(K_HANDLE); }

    private static boolean drop(IBinder b, long handle) {
        Parcel d = Parcel.obtain();
        try {
            d.writeInt(0);
            d.writeLong(handle);
            return b.transact(TX_RELEASE, d, null, IBinder.FLAG_ONEWAY);
        } catch (Exception e) {
            return false;
        } finally {
            d.recycle();
        }
    }
}
