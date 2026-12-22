package com.custom.game120hz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Our own drawing of a phone's back, from the numbers in the catalog (100 units wide, 208 tall).
 * The view shows as much of the phone as fits, from the top. Without an entry it draws a plain phone.
 */
final class PhoneArt extends View {
    private final JSONObject phone;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    PhoneArt(Context c, JSONObject phone) {
        super(c);
        this.phone = phone;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static int color(String s, int fallback) {
        try { return Color.parseColor(s); } catch (IllegalArgumentException e) { return fallback; }
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
            Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
            Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private void fill(Shader s, int c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(c);
        p.setShader(s);
    }

    private void line(int c, float w) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setColor(c);
    }

    private static float f(JSONObject o, String k) { return (float) o.optDouble(k, 0); }

    @Override protected void onDraw(Canvas c) {
        float u = getWidth() / 100f;
        c.save();
        c.scale(u, u);
        int body = phone == null ? 0xFF334155 : color(phone.optString("body"), 0xFF334155);
        int accent = phone == null ? 0xFF1E293B : color(phone.optString("accent"), mix(body, Color.BLACK, 0.4f));
        r.set(1, 1, 99, 207);
        fill(new LinearGradient(0, 0, 100, 208, mix(body, Color.WHITE, 0.16f), mix(body, Color.BLACK, 0.28f), Shader.TileMode.CLAMP), body);
        c.drawRoundRect(r, 14, 14, p);
        // one soft band of light, like the app's glass
        c.save();
        c.clipRect(r);
        fill(new LinearGradient(20, 0, 95, 75, new int[]{0x00FFFFFF, 0x24FFFFFF, 0x00FFFFFF}, new float[]{0.35f, 0.5f, 0.65f}, Shader.TileMode.CLAMP), Color.WHITE);
        c.drawRoundRect(r, 14, 14, p);
        c.restore();
        line(0x66FFFFFF, 1.2f);
        c.drawRoundRect(r, 14, 14, p);

        JSONArray islands = phone == null ? null : phone.optJSONArray("islands"), lenses = phone == null ? null : phone.optJSONArray("lenses");
        for (int i = 0; islands != null && i < islands.length(); i++) {
            JSONObject o = islands.optJSONObject(i);
            if (o == null) continue;
            r.set(f(o, "x"), f(o, "y"), f(o, "x") + f(o, "w"), f(o, "y") + f(o, "h"));
            float rad = Math.min(f(o, "r"), Math.min(r.width(), r.height()) / 2);
            fill(new LinearGradient(r.left, r.top, r.right, r.bottom, mix(accent, Color.WHITE, 0.14f), mix(accent, Color.BLACK, 0.18f), Shader.TileMode.CLAMP), accent);
            c.drawRoundRect(r, rad, rad, p);
            line(0x59FFFFFF, 0.9f);
            c.drawRoundRect(r, rad, rad, p);
        }
        for (int i = 0; lenses != null && i < lenses.length(); i++) {
            JSONObject o = lenses.optJSONObject(i);
            if (o != null) lens(c, f(o, "x"), f(o, "y"), f(o, "d") / 2);
        }
        if (phone == null) {
            lens(c, 24, 26, 11);
            lens(c, 24, 54, 11);
        }
        JSONObject flash = phone == null ? null : phone.optJSONObject("flash");
        if (flash != null) {
            float w = Math.max(3, f(flash, "w")) / 2, h = Math.max(3, f(flash, "h")) / 2;
            r.set(f(flash, "x") - w, f(flash, "y") - h, f(flash, "x") + w, f(flash, "y") + h);
            fill(null, 0xFFFDF3D0);
            c.drawRoundRect(r, Math.min(w, h), Math.min(w, h), p);
        }
        c.restore();
    }

    private void lens(Canvas c, float x, float y, float d) {
        if (d <= 0) return;
        fill(new LinearGradient(x - d, y - d, x + d, y + d, 0xFFAEB9C9, 0xFF3B4556, Shader.TileMode.CLAMP), 0xFF64748B);
        c.drawCircle(x, y, d, p);
        fill(new RadialGradient(x, y, d * 0.88f, new int[]{0xFF1E3A5F, 0xFF0B1220, 0xFF05070C}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP), 0xFF05070C);
        c.drawCircle(x, y, d * 0.86f, p);
        line(0x4038BDF8, d * 0.07f);
        c.drawCircle(x, y, d * 0.5f, p);
        fill(null, 0xB3FFFFFF);
        c.drawCircle(x - d * 0.3f, y - d * 0.32f, d * 0.11f, p);
    }
}
