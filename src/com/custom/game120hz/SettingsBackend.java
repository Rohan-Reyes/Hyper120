package com.custom.game120hz;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Android's own refresh-rate settings, written through Shizuku while a selected game is in front.
 * The phone's values are stored before the first write and put back afterwards.
 */
final class SettingsBackend extends FollowBackend {
    interface Runner { Shell.Result run(Context c, String cmd); }

    static Runner shell = Shell::execSync;
    private static final Pattern VALUE = Pattern.compile("null|-?[0-9.]+(E[0-9]+)?|Infinity");
    private static final Pattern PKG = Pattern.compile("[A-Za-z0-9_.]+");
    private static final Pattern MODE = Pattern.compile("current mode: (standard|performance|battery|custom)\\b");
    private static final Pattern CUSTOM_FPS = Pattern.compile("Game Mode:4,[^\\]]*Fps:(\\d+)");
    private static final String K_SAVED = "saved_", K_GAME = "game_mode_pkg", K_LIMIT = "game_limit", K_GAME_WAS = "game_mode_was", K_GAME_FPS = "game_mode_fps";
    private final boolean samsung;
    private final String[][] keys;

    SettingsBackend(String id, String label, boolean samsung) {
        super(id, label);
        this.samsung = samsung;
        String[] peak = {"system", "peak_refresh_rate"}, min = {"system", "min_refresh_rate"};
        keys = samsung ? new String[][]{peak, min, {"secure", "refresh_rate_mode"}} : new String[][]{peak, min};
    }

    @Override int need(Context c) { return Shell.ready(c) ? super.need(c) : NEED_SHIZUKU; }

    @Override String pin(Context c, String pkg, int hz) {
        raiseGameLimit(c, pkg, hz);   // first and on its own: it helps even where the settings are refused
        String err = save(c);
        if (err != null) return err;
        StringBuilder cmd = new StringBuilder();
        // Standard (0) hides the high modes on One UI; Adaptive (1) is offered on every phone that has them
        if (samsung && hz > 60 && "0".equals(sp(c).getString(K_SAVED + "refresh_rate_mode", ""))) {
            cmd.append("settings put secure refresh_rate_mode 1 && ");
        }
        cmd.append("settings put system min_refresh_rate 0.0 && settings put system peak_refresh_rate ").append(hz)
            .append(".0 && settings put system min_refresh_rate ").append(hz).append(".0");
        Shell.Result r = shell.run(c, cmd.toString());
        return r.ok() ? null : "settings: " + r.out.trim();
    }

    /** Android 15 and later hold games at 60 FPS unless a game mode says otherwise. */
    private void raiseGameLimit(Context c, String pkg, int hz) {
        endGameMode(c, pkg);
        if (samsung || Build.VERSION.SDK_INT < 35 || pkg.equals(c.getPackageName()) || !PKG.matcher(pkg).matches()
            || !FpsApplier.isGame(c, pkg)) return;
        Shell.Result r = pkg.equals(sp(c).getString(K_GAME, "")) ? null : saveGameMode(c, pkg);   // later it is our own mode
        if (r == null || r.code >= 0) r = shell.run(c, "cmd game set --fps " + hz + " " + pkg);
        String why = r.out.trim();
        sp(c).edit().putString(K_LIMIT, pkg + (r.ok() ? " raised to " + hz
            : " refused (" + r.code + "): " + (why.length() > 90 ? why.substring(0, 90) : why))).apply();
    }

    /** For reports: what the phone answered about Android's own 60 FPS limit on games, or null. */
    String gameLimit(Context c) { return sp(c).getString(K_LIMIT, null); }

    /** Stores the phone's own values once. Nothing is written when they can't be read. */
    private String save(Context c) {
        if (saved(c)) return null;
        SharedPreferences.Editor e = sp(c).edit();
        for (String[] k : keys) {   // one at a time, so a line the ROM adds can't shift the values
            Shell.Result r = shell.run(c, "settings get " + k[0] + ' ' + k[1]);
            String[] lines = r.out.trim().split("\\s*\\n\\s*");
            String v = lines[lines.length - 1];
            if (!r.ok() || !VALUE.matcher(v).matches()) {
                return "could not read " + k[1] + " (" + r.code + "): " + (v.length() > 60 ? v.substring(0, 60) : v);
            }
            e.putString(K_SAVED + k[1], v);
        }
        return e.commit() ? null : "could not store the current settings";
    }

    @Override boolean unpin(Context c) {
        if (!dirty(c)) return true;
        endGameMode(c, "");
        if (!saved(c)) return !dirty(c);   // the settings were never touched
        StringBuilder cmd = new StringBuilder("settings put system min_refresh_rate 0.0");
        for (String[] k : keys) {
            String v = sp(c).getString(K_SAVED + k[1], "null");
            cmd.append(" && settings ").append(v.equals("null") ? "delete " : "put ").append(k[0]).append(' ').append(k[1]);
            if (!v.equals("null")) cmd.append(' ').append(v);
        }
        if (!shell.run(c, cmd.toString()).ok()) return false;
        SharedPreferences.Editor e = sp(c).edit();
        for (String[] k : keys) e.remove(K_SAVED + k[1]);
        return e.commit();
    }

    /** Stores the game mode and custom FPS the user had, unless the shell was gone and nothing could be asked. */
    private Shell.Result saveGameMode(Context c, String pkg) {
        Shell.Result r = shell.run(c, "cmd game list-modes " + pkg + "; cmd game list-configs " + pkg);
        if (r.code < 0) return r;
        Matcher mode = MODE.matcher(r.out), fps = CUSTOM_FPS.matcher(r.out);
        sp(c).edit().putString(K_GAME, pkg).putString(K_GAME_WAS, mode.find() ? mode.group(1) : "standard")
            .putString(K_GAME_FPS, fps.find() ? fps.group(1) : "0").commit();
        return r;
    }

    private void endGameMode(Context c, String except) {
        SharedPreferences p = sp(c);
        String was = p.getString(K_GAME, "");
        if (was.isEmpty() || was.equals(except)) return;
        Shell.Result r = shell.run(c, "cmd game set --fps " + p.getString(K_GAME_FPS, "0") + " " + was
            + "; cmd game mode " + p.getString(K_GAME_WAS, "standard") + " " + was);
        if (r.code < 0) return;   // the shell itself was gone: keep it for the next try
        p.edit().remove(K_GAME).remove(K_GAME_WAS).remove(K_GAME_FPS).commit();
    }

    private boolean saved(Context c) { return sp(c).contains(K_SAVED + "peak_refresh_rate"); }

    @Override boolean dirty(Context c) { return saved(c) || sp(c).contains(K_GAME); }
}
