package com.custom.game120hz;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Phone catalog: chip, screen, a drawing of the back and what people report on GitHub.
 * tools/update_catalog.py builds it daily on the server; the app bundles a copy and fetches newer ones.
 */
final class Phones {
    private static final String REMOTE_URL = "https://hyper120.aten-systems.site/phones.json";
    private static final String PREFS = "hyper120_phones";
    private static volatile List<JSONObject> all = new ArrayList<>();
    private static volatile int version = -1;

    private Phones() {}

    static synchronized void init(Context c) {
        if (version >= 0) return;
        use(Catalog.raw(c, R.raw.phones));
        use(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(Catalog.K_JSON, ""));
    }

    static void refreshAsync(Context c) { Catalog.fetchDaily(c, REMOTE_URL, PREFS, Phones::use); }

    static boolean use(String json) {
        try {
            JSONObject o = new JSONObject(json);
            int v = o.getInt("version");
            JSONArray a = o.getJSONArray("phones");
            if (v < version || a.length() == 0) return false;
            List<JSONObject> l = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject p = a.getJSONObject(i);
                if (!p.optString("code").isEmpty() && !p.optString("name").isEmpty()) l.add(p);
            }
            all = l;
            version = v;
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    static List<JSONObject> all() { return all; }

    /** The catalog entry for a codename, or null. */
    static JSONObject find(String code) {
        for (JSONObject p : all) {
            if (code.equalsIgnoreCase(p.optString("code"))) return p;
            JSONArray twins = p.optJSONArray("codes");
            for (int i = 0; twins != null && i < twins.length(); i++) if (code.equalsIgnoreCase(twins.optString(i))) return p;
        }
        return null;
    }

    /** Some phones share a codename but not a camera: the drawing is only right when the name matches too. */
    static JSONObject drawingFor(JSONObject p, String name) {
        return p != null && p.has("lenses") && p.optString("name").equalsIgnoreCase(name.trim()) ? p : null;
    }

    /** "24 of 37 people got above 60 FPS", or null when nobody reported this phone. */
    static String reports(Context c, JSONObject p) {
        int n = p == null ? 0 : p.optInt("reports");
        return n == 0 ? null : c.getString(R.string.phones_tile_value, p.optInt("works"), n);
    }

    static int reportColor(JSONObject p) {
        return p.optInt("works") * 2 >= p.optInt("reports") ? UiHelper.COL_TEAL : UiHelper.COL_WARN;
    }

    static int vendorColor(String vendor) {
        switch (vendor) {
            case "snapdragon": return 0xFFF87171;
            case "mediatek": return 0xFFFBBF24;
            case "xiaomi": return 0xFFFB923C;
            default: return 0xFF818CF8;
        }
    }

    static void showAll(Activity a) {
        List<View> cards = new ArrayList<>();
        for (JSONObject p : all) if (p.has("lenses")) cards.add(card(a, p));
        Tabs.sheet(a, a.getString(R.string.phones_title), Tabs.grid(a, 2, cards.toArray(new View[0]))).show();
    }

    private static View card(Activity a, JSONObject p) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(UiHelper.dp(a, 14), UiHelper.dp(a, 14), UiHelper.dp(a, 12), 0);
        c.setBackground(UiHelper.glass(a, 22));
        TextView name = UiHelper.text(a, p.optString("name"), 14.5f, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        c.addView(name);
        TextView chip = UiHelper.text(a, p.optString("chip"), 12, vendorText(p.optString("vendor")), UiHelper.TF_MEDIUM);
        chip.setPadding(0, UiHelper.dp(a, 3), 0, 0);
        c.addView(chip);
        String r = reports(a, p);
        TextView rep = UiHelper.text(a, p.optInt("hz") + " Hz" + (r == null ? "" : "\n" + r), 11.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        rep.setPadding(0, UiHelper.dp(a, 3), 0, UiHelper.dp(a, 10));
        c.addView(rep);
        c.addView(new View(a), new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(UiHelper.dp(a, 96), UiHelper.dp(a, 104));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        c.addView(new PhoneArt(a, p), lp);
        return c;
    }

    static int vendorText(String vendor) {
        int c = vendorColor(vendor);
        return UiHelper.LIGHT ? 0xFF000000 | ((c >> 16 & 255) * 5 / 9 << 16) | ((c >> 8 & 255) * 5 / 9 << 8) | (c & 255) * 5 / 9 : c;
    }
}
