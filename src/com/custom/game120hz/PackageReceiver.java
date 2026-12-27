package com.custom.game120hz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.util.Set;

/** Adds a newly installed game to the override list at once. Registered by Auto120Service while it runs. */
public class PackageReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // An app update also sends PACKAGE_ADDED (with EXTRA_REPLACING); only a new install can add a game,
        // and the 15 s beat re-applies updated games anyway, so skip the full package scan then.
        if (Intent.ACTION_PACKAGE_ADDED.equals(intent.getAction())
                && !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
            Set<String> pkgs = FpsApplier.syncInstalledGames(context);
            FpsApplier.apply120Hz(context, pkgs);
            Hyper120Widget.updateAll(context);   // also counts a ticked game that was missing until now
        }
    }
}
