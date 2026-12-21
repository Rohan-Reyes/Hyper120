package com.custom.game120hz;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Results other players reported on GitHub. tools/merge_results.py turns the reports into
 * data/community.json; the app bundles a copy and fetches newer ones from the website daily.
 */
final class Community {
    private static final String REMOTE_URL = "https://hyper120.aten-systems.site/community.json";
    private static final String PREFS = "hyper120_community", K_JSON = "json", K_FETCHED = "fetched";
    private static final long INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static volatile JSONObject games = new JSONObject();
    private static volatile int version = -1;

    private Community() {}

    static synchronized void init(Context c) {
        if (version >= 0) return;
        use(Catalog.raw(c, R.raw.community));
        use(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(K_JSON, ""));
    }

    private static boolean use(String json) {
        try {
            JSONObject o = new JSONObject(json);
            int v = o.getInt("version");
            JSONObject g = o.getJSONObject("games");
            if (v < version) return false;
            games = g;
            version = v;
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    static void refreshAsync(Context ctx) {
        Context app = ctx.getApplicationContext();
        android.content.SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (System.currentTimeMillis() - sp.getLong(K_FETCHED, 0L) < INTERVAL_MS) return;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(REMOTE_URL).openConnection();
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
                if (use(body)) sp.edit().putString(K_JSON, body).putLong(K_FETCHED, System.currentTimeMillis()).apply();
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    /** "What players report" card for a game, or null when nobody has reported it yet. */
    static View card(Activity a, String pkg) {
        JSONObject g = games.optJSONObject(pkg);
        if (g == null) return null;
        int works = g.optInt("works"), stuck = g.optInt("stuck"), best = g.optInt("best");
        if (works + stuck == 0) return null;
        LinearLayout c = UiHelper.card(a);
        c.setPadding(UiHelper.dp(a, 16), UiHelper.dp(a, 14), UiHelper.dp(a, 16), UiHelper.dp(a, 14));
        c.addView(UiHelper.overline(a, a.getString(R.string.community_title), UiHelper.COL_DIM));
        LinearLayout chips = new LinearLayout(a);
        chips.setPadding(0, UiHelper.dp(a, 10), 0, 0);
        if (works > 0) chips.addView(Tabs.chip(a, a.getString(R.string.community_works, works), UiHelper.COL_TEAL));
        if (stuck > 0) chips.addView(Tabs.chip(a, a.getString(R.string.community_stuck, stuck), UiHelper.COL_WARN));
        if (best > 0) chips.addView(Tabs.chip(a, a.getString(R.string.community_best, best), UiHelper.COL_PRIMARY));
        c.addView(chips);
        JSONArray d = g.optJSONArray("devices");
        if (d != null && d.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length() && i < 5; i++) {
                JSONObject o = d.optJSONObject(i);
                if (o == null) continue;
                if (sb.length() > 0) sb.append("\n");
                int fps = o.optInt("fps");
                sb.append(o.optString("name")).append(" · ").append(fps > 0 ? fps + " FPS"
                    : a.getString(o.optBoolean("works") ? R.string.community_above : R.string.community_at60));
            }
            TextView t = UiHelper.text(a, sb, 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            t.setLineSpacing(UiHelper.dp(a, 4), 1f);
            t.setPadding(0, UiHelper.dp(a, 10), 0, 0);
            c.addView(t);
        }
        return c;
    }

    /** Machine-readable block added to game reports so they can be merged without retyping. */
    static String reportBlock(Context c, String pkg, boolean works) {
        JSONObject o = new JSONObject();
        try {
            o.put("pkg", pkg);
            o.put("result", works ? "works" : "stuck");
            String model = FpsApplier.prop("ro.product.marketname");
            o.put("device", model.isEmpty() ? android.os.Build.MODEL : model);   // never the name the user gave the phone
            o.put("codename", android.os.Build.DEVICE);
            o.put("rom", DeviceInfo.buildString());
            o.put("fps", pkg.equals(FpsMonitor.lastPkg) ? Math.round(FpsMonitor.lastAvg) : 0);   // only if Live mode measured it
        } catch (JSONException ignored) {
        }
        return "\n```hyper120-result\n" + o + "\n```\n";
    }
}
