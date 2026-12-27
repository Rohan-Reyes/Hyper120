package com.custom.game120hz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

/**
 * Tasker / MacroDroid / adb control. Off by default: other apps can only change rates after the
 * user turns it on in About. Broadcast com.custom.game120hz.SET to this receiver with any of:
 *   rate (int)          global target in Hz, must be a rate the phone offers
 *   game (string)       with rate: set that one game's rate instead (rate 0 = follow the target)
 *   background (bool)   background override on/off
 *   overlay (bool)      FPS overlay on/off
 */
public class AutomationReceiver extends BroadcastReceiver {
    static final String ACTION = "com.custom.game120hz.SET";
    static final String EXAMPLE = "am broadcast -a com.custom.game120hz.SET -n com.custom.game120hz/.AutomationReceiver --ei rate 120";
    private static final String PREFS = "hyper120_automation", K_ON = "on";

    static boolean enabled(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(K_ON, false); }
    static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(K_ON, on).apply();
    }

    @Override
    public void onReceive(Context c, Intent in) {
        if (!ACTION.equals(in.getAction()) || !enabled(c)) return;
        Bundle b = in.getExtras();
        if (b == null) return;
        try {
            Integer rate = number(b.get("rate"));
            String game = b.getString("game", "");
            if (rate != null) {
                if (!game.isEmpty()) {
                    if (rate == 0 || offered(c, rate)) FpsApplier.setGameFps(c, game, rate);
                } else if (offered(c, rate)) {
                    FpsApplier.setTargetFps(c, rate);
                }
            }
            Boolean bg = bool(b.get("background"));
            if (bg != null) FpsApplier.setAutoEnabled(c, bg);
            Boolean overlay = bool(b.get("overlay"));
            if (overlay != null) {
                GameWatcher.overlayChosen(c, overlay);
                OverlayService.setOn(c, overlay);
            }
            Plus.automation(c, b);
            FpsApplier.apply120Hz(c, FpsApplier.loadPackages(c));
            Intent svc = new Intent(c, Auto120Service.class);
            if (FpsApplier.isAutoEnabled(c)) Auto120Service.start(c);
            else c.stopService(svc);
        } catch (Exception e) {   // bad extras, or Android refused a background service start
            Log.w("Hyper120", "automation: " + e);
        }
        Hyper120Widget.updateAll(c);
        Hyper120TileService.requestTileSync(c);
    }

    private static boolean offered(Context c, int rate) {
        for (int r : FpsApplier.selectableRates(c)) if (r == rate) return true;
        return false;
    }

    // Automation apps send numbers and booleans as strings as often as not.
    private static Integer number(Object o) {
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) try { return Integer.parseInt(((String) o).trim()); } catch (NumberFormatException ignored) {}
        return null;
    }

    private static Boolean bool(Object o) {
        if (o instanceof Boolean) return (Boolean) o;
        if (o == null) return null;
        String s = o.toString().trim();
        if (s.equalsIgnoreCase("true") || s.equals("1") || s.equalsIgnoreCase("on")) return true;
        if (s.equalsIgnoreCase("false") || s.equals("0") || s.equalsIgnoreCase("off")) return false;
        return null;
    }
}
