package com.custom.game120hz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The widgets' buttons. Not exported: the widget providers must be, so any app could press buttons handled there. */
public class WidgetActionReceiver extends BroadcastReceiver {
    static final String ACTION_TOGGLE = "com.custom.game120hz.widget.TOGGLE";
    static final String ACTION_NEXT_RATE = "com.custom.game120hz.widget.NEXT_RATE";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action)) {
            boolean next = !FpsApplier.isAutoEnabled(ctx);
            FpsApplier.setAutoEnabled(ctx, next);
            Intent svc = new Intent(ctx, Auto120Service.class);
            if (next) {
                Auto120Service.start(ctx);
                FpsApplier.apply120Hz(ctx, FpsApplier.syncInstalledGames(ctx));
            } else {
                ctx.stopService(svc);
            }
        } else if (ACTION_NEXT_RATE.equals(action)) {
            FpsApplier.setTargetFps(ctx, Hyper120Widget.nextRate(ctx));
            FpsApplier.apply120Hz(ctx, FpsApplier.loadPackages(ctx));
            if (FpsApplier.isAutoEnabled(ctx)) Auto120Service.start(ctx);
        } else {
            Plus.widgetAction(ctx, intent);
            return;
        }
        Hyper120TileService.requestTileSync(ctx);
        Hyper120Widget.updateAll(ctx);
    }
}
