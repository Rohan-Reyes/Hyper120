package com.custom.game120hz;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Offline catalogs for the Tools tab (res/raw): hidden HyperOS settings, ADB/Shizuku tweaks and the
 * debloat list. Every OEM activity is resolved and checked for exported=true before it is shown,
 * so ROM differences (Global/EEA/China/India) hide entries instead of crashing.
 */
final class Catalog {
    static final String K_JSON = "json";
    private static final String K_FETCHED = "fetched";
    private Catalog() {}

    static String raw(Context c, int res) {
        try (InputStream in = c.getResources().openRawResource(res)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    interface Use { boolean accept(String json); }

    /** Downloads a list from the website at most once a day and keeps it when {@code use} accepts it. */
    static void fetchDaily(Context ctx, String url, String prefs, Use use) {
        Context app = ctx.getApplicationContext();
        android.content.SharedPreferences sp = app.getSharedPreferences(prefs, Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - sp.getLong(K_FETCHED, 0L) < 24L * 60L * 60L * 1000L) return;
        new Thread(() -> {
            java.net.HttpURLConnection conn = null;
            try {
                conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", "Hyper120/" + FpsApplier.appVersion(app));
                if (conn.getResponseCode() != 200) return;
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                try (InputStream in = conn.getInputStream()) {
                    while ((n = in.read(b)) > 0 && buf.size() < 1_000_000) buf.write(b, 0, n);
                }
                String body = buf.toString("UTF-8");
                if (use.accept(body)) sp.edit().putString(K_JSON, body).putLong(K_FETCHED, System.currentTimeMillis()).apply();
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    /** The key our data files use for a phone language: Indonesian and Filipino have two codes each. */
    static String key(String lang) { return "id".equals(lang) ? "in" : "fil".equals(lang) ? "tl" : lang; }

    static String lang() { return key(java.util.Locale.getDefault().getLanguage()); }

    /** Picks en / es / in / ja from a {"en":..,"es":..,"in":..,"ja":..} object for the app's current language. */
    static String tr(Context c, JSONObject o) {
        if (o == null) return "";
        String lang = key(c.getResources().getConfiguration().getLocales().get(0).getLanguage());
        String v = o.optString(lang, "");
        return v.isEmpty() ? o.optString("en", "") : v;
    }

    // ---------------------------------------------------------------- hidden settings

    static final class Setting {
        String section, goal, key, title, desc, icon;
        Intent intent;          // first target that resolves to an exported activity
        String dial;            // dialer code target (opened in the dialer, never auto-dialed)
        boolean available() { return intent != null || dial != null; }
    }

    static List<Setting> hiddenSettings(Context c) {
        List<Setting> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(raw(c, R.raw.hidden_settings));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Setting s = new Setting();
                s.section = o.optString("section");
                s.key = o.optString("key");
                if (Plus.STORE && "authrev".equals(s.key)) continue;   // about stopping ads, which Play bans
                s.goal = o.optString("goal");
                s.title = tr(c, o.optJSONObject("title"));
                s.desc = tr(c, o.optJSONObject(Plus.STORE && o.has("storeDesc") ? "storeDesc" : "desc"));
                s.icon = o.optString("icon", "settings");
                JSONArray targets = o.getJSONArray("targets");
                for (int k = 0; k < targets.length() && s.intent == null; k++) {
                    JSONObject t = targets.getJSONObject(k);
                    if (t.has("dial")) { s.dial = t.getString("dial"); continue; }
                    Intent in = build(c, t);
                    if (in != null && launchable(c, in)) s.intent = in;
                }
                out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static Intent build(Context c, JSONObject t) {
        Intent in;
        if (t.has("action")) {
            in = new Intent(t.optString("action"));
            if (t.optBoolean("self")) in.setData(Uri.fromParts("package", c.getPackageName(), null));
        } else {
            in = new Intent(Intent.ACTION_MAIN);
            in.setComponent(new ComponentName(t.optString("pkg"), t.optString("cls")));
        }
        if (t.has("fragment")) {
            in.putExtra(":settings:show_fragment", t.optString("fragment"));
        }
        if (t.optBoolean("extraPkg")) {
            in.putExtra("extra_pkgname", c.getPackageName());
            in.putExtra("extra_package_uid", android.os.Process.myUid());
        }
        in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return in;
    }

    /** Resolves and refuses activities we may not start (not exported or permission-gated). */
    static boolean launchable(Context c, Intent in) {
        try {
            PackageManager pm = c.getPackageManager();
            ResolveInfo ri = pm.resolveActivity(in, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null && in.getComponent() != null) ri = pm.resolveActivity(in, 0);
            if (ri == null || ri.activityInfo == null) return false;
            ActivityInfo ai = ri.activityInfo;
            if (ai.packageName.equals(c.getPackageName())) return true;
            if (!ai.exported) return false;
            if (ai.permission != null && c.checkSelfPermission(ai.permission) != PackageManager.PERMISSION_GRANTED) return false;
            // SubSettings fragments are allow-listed by Settings itself; a non-exported fragment just shows Settings home.
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Opens a setting; returns false (caller shows a toast) when the ROM refuses it. */
    static boolean open(Activity act, Setting s) {
        if (s.intent != null) {
            try {
                act.startActivity(s.intent);
                return true;
            } catch (Exception ignored) {
            }
        }
        if (s.dial != null) return dial(act, s.dial);
        return false;
    }

    /** Puts a secret code in the dialer. Apps can't trigger *#*# codes themselves since Android 10. */
    static boolean dial(Activity act, String code) {
        try {
            act.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(code))));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- tweaks

    static final class Tweak {
        String key, title, desc, apply, restore, check, kind;
        boolean danger;
    }

    static List<Tweak> tweaks(Context c) {
        List<Tweak> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(raw(c, R.raw.adb_tweaks));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Tweak t = new Tweak();
                t.key = o.optString("key");
                if (Plus.STORE && "ads".equals(t.key)) continue;   // Play bans ad blocking
                t.title = tr(c, o.optJSONObject("title"));
                t.desc = tr(c, o.optJSONObject("desc"));
                t.apply = o.optString("apply");
                t.restore = o.isNull("restore") ? null : o.optString("restore");
                t.check = o.isNull("check") ? null : o.optString("check");
                t.kind = o.optString("kind", "tweak");
                t.danger = o.optBoolean("danger");
                out.add(t);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ---------------------------------------------------------------- feature flags

    /** AOSP FeatureFlagUtils flags (Developer options → Feature flags, which HyperOS leaves empty). */
    static final class Flag {
        String flag, title, desc, extraFalse, extraReset;
        boolean def;
        Boolean current;   // null = not overridden / unknown
        String setCmd(boolean v) {
            String extra = v ? extraReset : extraFalse;
            return "settings put global " + flag + " " + v + (extra != null ? "; " + extra : "");
        }
        String resetCmd() {
            return "settings delete global " + flag + (extraReset != null ? "; " + extraReset : "");
        }
        boolean effective() { return current != null ? current : def; }
    }

    static List<Flag> flags(Context c) {
        List<Flag> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(raw(c, R.raw.feature_flags));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Flag f = new Flag();
                f.flag = o.optString("flag");
                f.def = o.optBoolean("default");
                f.title = tr(c, o.optJSONObject("title"));
                f.desc = tr(c, o.optJSONObject("desc"));
                f.extraFalse = o.isNull("extraFalse") ? null : o.optString("extraFalse", null);
                f.extraReset = o.isNull("extraReset") ? null : o.optString("extraReset", null);
                out.add(f);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** One shell call that prints "flag=value" for every flag. */
    static String flagsReadCmd(List<Flag> flags) {
        StringBuilder sb = new StringBuilder();
        for (Flag f : flags) sb.append("echo ").append(f.flag).append("=$(settings get global ").append(f.flag).append("); ");
        return sb.toString();
    }

    static void applyFlagValues(List<Flag> flags, String out) {
        for (Flag f : flags) {
            f.current = null;
            for (String line : out.split("\n")) {
                if (!line.startsWith(f.flag + "=")) continue;
                String v = line.substring(f.flag.length() + 1).trim();
                if (v.equalsIgnoreCase("true") || v.equals("1")) f.current = true;
                else if (v.equalsIgnoreCase("false") || v.equals("0")) f.current = false;
            }
        }
    }

    // ---------------------------------------------------------------- activity explorer

    static final String[] EXPLORER_PKGS = {
        "com.android.settings", "com.miui.securitycenter", "com.miui.powerkeeper", "com.miui.cit",
        "com.android.systemui", "com.xiaomi.misettings", "com.android.phone",
    };

    /** Exported, permission-free activities of the explorer packages that are installed. */
    static List<ActivityInfo> exportedActivities(Context c) {
        List<ActivityInfo> out = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        for (String p : EXPLORER_PKGS) {
            try {
                PackageInfo pi = pm.getPackageInfo(p, PackageManager.GET_ACTIVITIES);
                if (pi.activities == null) continue;
                for (ActivityInfo ai : pi.activities) {
                    if (!ai.exported || !ai.enabled) continue;
                    if (ai.permission != null && c.checkSelfPermission(ai.permission) != PackageManager.PERMISSION_GRANTED) continue;
                    out.add(ai);
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    static boolean launch(Activity act, ActivityInfo ai) {
        try {
            act.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(ai.packageName, ai.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static Bundle empty() { return new Bundle(); }
}
