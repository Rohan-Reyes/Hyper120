package com.custom.game120hz;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import java.util.Collections;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Automatic game profiles, driven by the background service: when a game opens, re-send its rate and
 * switch the overlay; put things back when it closes. Plus hooks into the same loop.
 */
final class GameWatcher {
    static final int OVERLAY_KEEP = -1, OVERLAY_HIDE = -2;
    private static final String PREFS = "hyper120_auto";
    private static final String K_ON = "profiles_on", K_GAME = "game_", K_ACTIVE = "active_pkg", K_RESTORE = "restore_overlay";
    private static final long PERIOD_MS = 3000L;

    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static Context app;
    private static int leftTicks;

    private GameWatcher() {}

    static SharedPreferences sp(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    // ---------------------------------------------------------------- settings

    static boolean profilesOn(Context c) { return sp(c).getBoolean(K_ON, false); }
    static void setProfilesOn(Context c, boolean on) {
        sp(c).edit().putBoolean(K_ON, on).apply();
        if (!on) leave(c);
    }

    /** What happens to the overlay when this game opens: keep, hide, or an OverlaySkin id. */
    static int overlayFor(Context c, String pkg) { return game(c, pkg).optInt("overlay", OVERLAY_KEEP); }
    static boolean recordFor(Context c, String pkg) { return game(c, pkg).optBoolean("record", false); }
    static boolean hasProfile(Context c, String pkg) { return sp(c).contains(K_GAME + pkg); }

    private static JSONObject game(Context c, String pkg) {
        try { return new JSONObject(sp(c).getString(K_GAME + pkg, "{}")); } catch (JSONException e) { return new JSONObject(); }
    }

    static void setGame(Context c, String pkg, int overlay, boolean record) {
        SharedPreferences.Editor e = sp(c).edit();
        if (overlay == OVERLAY_KEEP && !record) e.remove(K_GAME + pkg);
        else try { e.putString(K_GAME + pkg, new JSONObject().put("overlay", overlay).put("record", record).toString()); } catch (JSONException ignored) {}
        e.apply();
    }

    static int profileCount(Context c) {
        int n = 0;
        for (String k : sp(c).getAll().keySet()) if (k.startsWith(K_GAME)) n++;
        return n;
    }

    // ---------------------------------------------------------------- loop

    private static final Runnable loop = new Runnable() {
        @Override public void run() {
            if (app == null) return;
            PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) return;   // screen off: resume() restarts the loop
            tick(app);
            ui.postDelayed(this, PERIOD_MS);
        }
    };

    /** Screen went off: stop ticking. */
    static void pause() { ui.removeCallbacks(loop); }

    /** Screen came on: tick again right away. */
    static void resume() {
        if (app == null) return;
        ui.removeCallbacks(loop);
        ui.post(loop);
    }

    static void start(Context c) {
        app = c.getApplicationContext();
        ui.removeCallbacks(loop);
        ui.post(loop);
    }

    static void stop() {
        ui.removeCallbacks(loop);
        if (app != null) leave(app);
        app = null;
    }

    private static void tick(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return;
        Plus.watchTick(c);
        boolean profiles = profilesOn(c);
        if (!profiles && !Plus.autoRecord(c)) return;
        String front = Foreground.get(c), active = sp(c).getString(K_ACTIVE, "");
        if (front.isEmpty()) return;
        boolean selected = FpsApplier.loadPackages(c).contains(front);
        if (front.equals(active)) { leftTicks = 0; return; }
        if (!active.isEmpty() && ++leftTicks < 3) return;   // ignore a notification or permission pop-up
        leftTicks = 0;
        if (!active.isEmpty()) leave(c);
        if (selected && FpsApplier.isGame(c, front)) enter(c, front, profiles);
    }

    private static void enter(Context c, String pkg, boolean profiles) {
        SharedPreferences.Editor e = sp(c).edit().putString(K_ACTIVE, pkg);
        int overlay = profiles ? overlayFor(c, pkg) : OVERLAY_KEEP;
        boolean was = OverlayService.isOn(c);
        if (overlay != OVERLAY_KEEP) e.putInt(K_RESTORE, was ? 1 : 0);
        e.apply();
        FpsApplier.apply120Hz(c, Collections.singleton(pkg));   // HyperOS can drop the override between launches
        if (overlay != OVERLAY_KEEP) OverlayService.setOn(c, overlay != OVERLAY_HIDE);
        Plus.gameOpened(c, pkg, profiles);
    }

    /** The game closed: put the overlay back. */
    private static void leave(Context c) {
        int restore = sp(c).getInt(K_RESTORE, -1);
        if (sp(c).getString(K_ACTIVE, "").isEmpty() && restore < 0) return;
        sp(c).edit().remove(K_ACTIVE).remove(K_RESTORE).apply();
        if (restore >= 0) OverlayService.setOn(c, restore == 1);   // also rebuilds it in the saved style
        Plus.gameClosed(c);
    }

    /** Style the overlay should use right now: the open game's, or the saved one. */
    static int skin(Context c, int saved) {
        String active = sp(c).getString(K_ACTIVE, "");
        if (active.isEmpty() || !profilesOn(c)) return saved;
        int o = overlayFor(c, active);
        for (OverlaySkin s : OverlayService.skins()) if (s.id == o && s.allowed(c)) return o;
        return saved;
    }
}
