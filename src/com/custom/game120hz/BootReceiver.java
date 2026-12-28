package com.custom.game120hz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Re-applies saved 120Hz game overrides and starts Auto120Service after a reboot, or after an app update stopped it. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction());
        if (boot || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            FpsApplier.apply120Hz(context, FpsApplier.syncInstalledGames(context));
            if (FpsApplier.isAutoEnabled(context)) {
                Auto120Service.start(context);
            }
            OverlayService.sync(context);
            Hyper120Widget.updateAll(context);   // widgets placed before an update still hold the old buttons
            Plus.redrawWidgets(context);
            if (boot) Plus.booted(context);
        }
    }
}
