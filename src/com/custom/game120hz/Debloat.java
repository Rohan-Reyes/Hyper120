package com.custom.game120hz;

import android.content.Context;
import android.net.Uri;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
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
    static final String MIME = "application/json";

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

    // ---------------------------------------------------------------- backup (Gold)

    static String fileName() { return "hyper120-debloat-" + new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        .format(new java.util.Date()) + ".json"; }

    static void write(Context c, Uri uri, List<Pkg> list) throws Exception {
        JSONArray a = new JSONArray();
        for (Pkg p : list) {
            if (p.state != DISABLED && p.state != REMOVED) continue;
            a.put(new JSONObject().put("pkg", p.pkg).put("state", p.state == REMOVED ? "removed" : "disabled"));
        }
        JSONObject root = new JSONObject().put("type", "hyper120-debloat").put("version", 1)
            .put("device", android.os.Build.DEVICE).put("packages", a);
        try (OutputStream o = c.getContentResolver().openOutputStream(uri, "wt")) {
            o.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Returns a shell script that re-applies a saved list (protected packages are skipped). */
    static String readScript(Context c, Uri uri, List<Pkg> catalog) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            byte[] b = new byte[(int) Math.min(1 << 20, Math.max(1024, in.available()))];
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            JSONObject root = new JSONObject(bo.toString("UTF-8"));
            if (!"hyper120-debloat".equals(root.optString("type"))) throw new IllegalArgumentException("not a debloat list");
            JSONArray a = root.getJSONArray("packages");
            Set<String> blocked = new HashSet<>();
            for (Pkg p : catalog) if (isProtected(p)) blocked.add(p.pkg);
            blocked.add(c.getPackageName());
            blocked.add(Shell.SHIZUKU_PKG);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String pkg = o.optString("pkg");
                if (!pkg.matches("[A-Za-z0-9_.]+") || blocked.contains(pkg)) continue;
                sb.append("removed".equals(o.optString("state")) ? uninstallCmd(pkg) : disableCmd(pkg)).append("; ");
            }
        }
        return sb.toString();
    }
}
