package com.custom.game120hz;

import android.content.Context;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Canta-style debloater. Only user-0 operations that keep the APK on /system, so everything can be
 * restored without a reset: disable-user / uninstall -k --user 0, and install-existing / enable back.
 * What a phone doesn't tell us counts as a no: an app is only removed when this phone says it is
 * built in and not in use as the home screen, keyboard, phone, SMS, browser or accessibility app.
 */
final class Debloat {
    static final String SAFE = "safe", ADVANCED = "advanced", PROTECTED = "protected";
    static final int UNKNOWN = 0, ABSENT = 1, ENABLED = 2, DISABLED = 3, REMOVED = 4;

    static final class Pkg {
        String tier, pkg, name, note;
        int state = UNKNOWN;
        boolean system;   // built in, so "remove for user" can be undone
        int lock;         // why it can't be touched at all, or 0
    }

    /** Phones can fail to start without these, so there is no "disable anyway" for them. */
    private static final Set<String> NEVER = new HashSet<>(java.util.Arrays.asList(
        "com.miui.securitycenter", "com.xiaomi.finddevice"));
    private static final Set<String> LAUNCHERS = new HashSet<>(java.util.Arrays.asList(
        "com.miui.home", "com.mi.android.globallauncher"));

    /** Listed for their ads: Google Play bans an app that blocks other apps' ads or pushes people to disable them. */
    private static final Set<String> AD_APPS = new HashSet<>(java.util.Arrays.asList(
        "com.miui.msa.global", "com.miui.analytics", "com.xiaomi.glgm", "com.miui.player", "com.miui.videoplayer"));

    private Debloat() {}

    /** The list was written for HyperOS / MIUI. */
    static boolean madeFor(Context c) {
        String m = (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND).toLowerCase(java.util.Locale.ROOT);
        return FpsApplier.isPowerKeeperInstalled(c) || m.contains("xiaomi") || m.contains("redmi") || m.contains("poco");
    }

    /** Other brands only get the entries that are the same app on every phone. */
    private static boolean anyBrand(String pkg) { return pkg.startsWith("com.facebook."); }

    static List<Pkg> catalog(Context c) {
        List<Pkg> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(Catalog.raw(c, R.raw.debloat)).getJSONArray("packages");
            boolean own = madeFor(c);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pkg p = new Pkg();
                p.tier = o.optString("tier");
                p.pkg = o.optString("pkg");
                if (Plus.STORE && AD_APPS.contains(p.pkg)) continue;
                p.name = o.optString("name");
                p.note = Catalog.tr(c, o.optJSONObject("note"));
                if (NEVER.contains(p.pkg)) p.lock = R.string.debloat_lock_boot;
                if (own || anyBrand(p.pkg)) out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static final String STATUS_CMD = "echo @ALL; pm list packages -u --user 0; echo @INST; pm list packages --user 0;"
        + " echo @DIS; pm list packages -d --user 0; echo @SYS; pm list packages -s -u --user 0; echo @USE;"
        + " for r in HOME DIALER SMS BROWSER; do echo \"$r:$(cmd role get-role-holders android.app.role.$r 2>/dev/null)\"; done;"
        + " echo \"HOME:$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tail -n 1)\";"
        // Android 8 and 9 have no "cmd role": the defaults are in settings, the browser is whatever opens a web link
        + " echo \"SMS:$(settings get secure sms_default_application)\"; echo \"DIALER:$(settings get secure dialer_default_application)\";"
        + " echo \"BROWSER:$(cmd package resolve-activity --brief -a android.intent.action.VIEW -c android.intent.category.BROWSABLE"
        + " -d https://www.example.com 2>/dev/null | tail -n 1)\";"
        + " echo \"IME:$(settings get secure default_input_method)\"; echo \"A11Y:$(settings get secure enabled_accessibility_services)\"; echo @END";

    /** Fills each package's state from STATUS_CMD output. False (and nothing changed) when the output isn't complete. */
    static boolean applyStatus(List<Pkg> list, String out) {
        if (!out.trim().endsWith("@END")) return false;
        Set<String> all = new HashSet<>(), inst = new HashSet<>(), dis = new HashSet<>(), sys = new HashSet<>(), use = new HashSet<>();
        boolean home = false, using = false;
        Set<String> cur = null;
        for (String line : out.split("\n")) {
            line = line.trim();
            if (line.equals("@ALL")) cur = all;
            else if (line.equals("@INST")) cur = inst;
            else if (line.equals("@DIS")) cur = dis;
            else if (line.equals("@SYS")) cur = sys;
            else if (line.equals("@USE")) { cur = null; using = true; }
            else if (using && line.indexOf(':') > 0) {   // ROLE:pkg;pkg or ROLE:pkg/.Class:pkg/.Class
                for (String x : line.substring(line.indexOf(':') + 1).split("[;:,\\s]+")) {
                    int slash = x.indexOf('/');
                    String pkg = slash > 0 ? x.substring(0, slash) : x;
                    if (pkg.indexOf('.') <= 0) continue;
                    use.add(pkg);
                    if (line.startsWith("HOME:")) home = true;
                }
            }
            else if (line.startsWith("package:") && cur != null) cur.add(line.substring(8).trim());
        }
        if (all.isEmpty() || inst.isEmpty()) return false;
        for (Pkg p : list) {
            p.system = sys.contains(p.pkg);
            if (p.lock == 0 && (use.contains(p.pkg) || !home && LAUNCHERS.contains(p.pkg))) p.lock = R.string.debloat_lock_used;
            if (!all.contains(p.pkg)) p.state = ABSENT;
            else if (!inst.contains(p.pkg)) p.state = REMOVED;
            else if (dis.contains(p.pkg)) p.state = DISABLED;
            else p.state = ENABLED;
        }
        return true;
    }

    /** "Remove for user" is offered only when it can be undone. */
    static boolean canUninstall(Pkg p) { return p.state == ENABLED && p.system && p.lock == 0 && !isProtected(p); }

    static boolean canDisable(Pkg p) { return p.lock == 0 && (p.state == ENABLED || p.state == UNKNOWN); }

    /**
     * The part of a saved list that is safe on this phone: only apps from our own list, installed here,
     * not protected and not in use. {@code catalog} needs a status. Fills {@code names} for the question.
     */
    static String importScript(List<Pkg> catalog, JSONArray saved, List<String> names) {
        java.util.Map<String, String> want = new java.util.HashMap<>();
        for (int i = 0; i < saved.length(); i++) {
            JSONObject o = saved.optJSONObject(i);
            if (o != null) want.put(o.optString("pkg"), o.optString("state"));
        }
        StringBuilder sb = new StringBuilder();
        for (Pkg p : catalog) {
            String state = want.get(p.pkg);
            if (state == null || p.state != ENABLED || p.lock != 0 || isProtected(p)) continue;
            names.add(p.name);
            sb.append("removed".equals(state) && canUninstall(p) ? uninstallCmd(p.pkg) : disableCmd(p.pkg)).append("; ");
        }
        return sb.toString();
    }

    static String disableCmd(String pkg) { return "pm disable-user --user 0 " + pkg; }
    static String uninstallCmd(String pkg) { return "pm uninstall -k --user 0 " + pkg; }
    static String restoreCmd(String pkg) { return "cmd package install-existing --user 0 " + pkg + " ; pm enable " + pkg; }

    /** Hyper120 itself, the shell provider and anything the catalog marks protected can't be removed in one tap. */
    static boolean isProtected(Pkg p) { return PROTECTED.equals(p.tier); }
}
