package com.custom.game120hz;

import android.content.Context;

/** The open-source build has no tiers: everything in it is free. */
final class Perks {
    static final int TIER_FREE = 0;

    private Perks() {}

    static int tier(Context c) { return TIER_FREE; }
    static boolean hasGold(Context c) { return false; }
    static void addListener(Runnable r) {}
    static void removeListener(Runnable r) {}
}
