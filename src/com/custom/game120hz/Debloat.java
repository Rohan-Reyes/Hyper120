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
 */
final class Debloat {
    static final String SAFE = "safe", ADVANCED = "advanced", PROTECTED = "protected";
    static final int UNKNOWN = 0, ABSENT = 1, ENABLED = 2, DISABLED = 3, REMOVED = 4;

    static final class Pkg {
        String tier, pkg, name, note;
        int state = UNKNOWN;
    }

    private Debloat() {}

    static List<Pkg> catalog(Context c) {
        List<Pkg> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(Catalog.raw(c, R.raw.debloat)).getJSONArray("packages");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pkg p = new Pkg();
                p.tier = o.optString("tier");
                p.pkg = o.optString("pkg");
                p.name = o.optString("name");
                p.note = Catalog.tr(c, o.optJSONObject("note"));
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static final String STATUS_CMD = "echo @ALL; pm list packages -u --user 0; echo @INST; pm list packages --user 0;"
        + " echo @DIS; pm list packages -d --user 0";

    /** Fills each package's state from STATUS_CMD output. */
    static void applyStatus(List<Pkg> list, String out) {
        Set<String> all = new HashSet<>(), inst = new HashSet<>(), dis = new HashSet<>();
        Set<String> cur = null;
        for (String line : out.split("\n")) {
            line = line.trim();
            if (line.equals("@ALL")) cur = all;
            else if (line.equals("@INST")) cur = inst;
            else if (line.equals("@DIS")) cur = dis;
            else if (line.startsWith("package:") && cur != null) cur.add(line.substring(8).trim());
        }
        for (Pkg p : list) {
            if (!all.contains(p.pkg)) p.state = ABSENT;
            else if (!inst.contains(p.pkg)) p.state = REMOVED;
            else if (dis.contains(p.pkg)) p.state = DISABLED;
            else p.state = ENABLED;
        }
    }

    static String disableCmd(String pkg) { return "pm disable-user --user 0 " + pkg; }
    static String uninstallCmd(String pkg) { return "pm uninstall -k --user 0 " + pkg; }
    static String restoreCmd(String pkg) { return "cmd package install-existing --user 0 " + pkg + " ; pm enable " + pkg; }

    /** Hyper120 itself, the shell provider and anything the catalog marks protected can't be removed in one tap. */
    static boolean isProtected(Pkg p) { return PROTECTED.equals(p.tier); }
}
