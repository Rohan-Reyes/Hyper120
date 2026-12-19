package com.custom.game120hz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Shared animated sad coffee mug drawn purely on Canvas:
 *  - breathing amber halo & drifting sparkle dust
 *  - bobbing ceramic mug with glossy eye highlights, drooping brows & wobbling frown
 *  - animated teardrop forming, falling & splashing on the saucer
 *  - curling steam wisps & coffee surface ripple
 */
final class SadCoffeeView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final float dp;

    SadCoffeeView(Context ctx) {
        super(ctx);
        dp = ctx.getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f + 10 * dp;
        double t = System.nanoTime() / 1e9;

        float bob = (float) Math.sin(t * 2.1) * 3.8f * dp;
        float pulse = 0.5f + 0.5f * (float) Math.sin(t * 2.6);

        // Warm breathing amber aura
        p.setStyle(Paint.Style.FILL);
        p.setColor(UiHelper.alpha(UiHelper.COL_COFFEE_BG, 0.06f + 0.07f * pulse));
        c.drawCircle(cx, cy - 3 * dp + bob * 0.35f, 52 * dp + 6 * dp * pulse, p);
        p.setColor(UiHelper.alpha(UiHelper.COL_COFFEE_BG, 0.12f + 0.06f * pulse));
        c.drawCircle(cx, cy - 3 * dp + bob * 0.35f, 38 * dp, p);

        // Subtle drifting dust motes / dim sparkles
        for (int i = 0; i < 6; i++) {
            double phase = (t * 0.28 + i * 0.17) % 1.0;
            float angle = (float) (i * 1.05 + Math.sin(t * 0.7 + i) * 0.25);
            float dist = (38 + (float) (phase * 18)) * dp;
            float mx = cx + (float) Math.cos(angle) * dist;
            float my = cy - 6 * dp + (float) Math.sin(angle) * dist * 0.72f;
            float ma = (float) Math.sin(phase * Math.PI) * 0.48f;
            p.setColor(UiHelper.alpha(i % 2 == 0 ? 0xFFFDE68A : 0xFF7DD3FC, ma));
            c.drawCircle(mx, my, (1.6f + (i % 2) * 0.7f) * dp, p);
        }

        // Floating miniature "$1" badge on top right
        float badgeY = cy - 32 * dp + (float) Math.sin(t * 2.4 + 0.8) * 3 * dp;
        float badgeX = cx + 31 * dp;
        p.setStyle(Paint.Style.FILL);
        p.setColor(UiHelper.alpha(UiHelper.COL_COFFEE_BG, 0.20f + 0.08f * pulse));
        rect.set(badgeX - 11 * dp, badgeY - 8 * dp, badgeX + 11 * dp, badgeY + 8 * dp);
        c.drawRoundRect(rect, 8 * dp, 8 * dp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f * dp);
        p.setColor(UiHelper.alpha(0xFFFDE68A, 0.65f));
        c.drawRoundRect(rect, 8 * dp, 8 * dp, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFDE68A);
        p.setTextSize(9.5f * dp);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(UiHelper.TF_BOLD);
        c.drawText("$1", badgeX, badgeY + 3.4f * dp, p);

        // Rising curling steam wisps
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.6f * dp);
        for (int i = -1; i <= 1; i++) {
            double phase = (t * 0.6 + (i + 1) * 0.33) % 1.0;
            float sy = cy - 28 * dp - (float) (phase * 25 * dp);
            float sx = cx + i * 11 * dp + (float) Math.sin(t * 2.5 + i * 1.4) * 3.5f * dp;
            float alpha = (float) Math.sin(phase * Math.PI) * 0.58f;
            p.setColor(UiHelper.alpha(0xFFFDE68A, alpha));
            path.reset();
            path.moveTo(sx, sy + 8 * dp);
            path.quadTo(sx - 4.5f * dp, sy + 2 * dp, sx + 2.5f * dp, sy - 5 * dp);
            c.drawPath(path, p);
        }

        // Saucer shadow (breathes inversely with mug bob)
        float shadowScale = 1f - bob / (28f * dp);
        p.setStyle(Paint.Style.FILL);
        p.setColor(UiHelper.alpha(0xFF000000, 0.32f));
        rect.set(cx - 26 * dp * shadowScale, cy + 24 * dp, cx + 26 * dp * shadowScale, cy + 31 * dp);
        c.drawOval(rect, p);

        c.save();
        c.translate(0, bob);

        // Mug handle
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5.4f * dp);
        p.setColor(UiHelper.COL_COFFEE_BG);
        rect.set(cx + 17 * dp, cy - 12 * dp, cx + 33 * dp, cy + 12 * dp);
        c.drawArc(rect, -85, 170, false, p);
        p.setStrokeWidth(1.6f * dp);
        p.setColor(UiHelper.alpha(0xFFFDE68A, 0.35f));
        rect.set(cx + 19 * dp, cy - 9 * dp, cx + 30 * dp, cy + 9 * dp);
        c.drawArc(rect, -60, 120, false, p);

        // Mug body fill + outline
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF2B2418);
        rect.set(cx - 24 * dp, cy - 20 * dp, cx + 24 * dp, cy + 22 * dp);
        c.drawRoundRect(rect, 10 * dp, 10 * dp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.2f * dp);
        p.setColor(UiHelper.COL_COFFEE_BG);
        c.drawRoundRect(rect, 10 * dp, 10 * dp, p);

        // Mug side highlight
        p.setStrokeWidth(2f * dp);
        p.setColor(UiHelper.alpha(0xFFFFFFFF, 0.14f));
        c.drawLine(cx - 19 * dp, cy - 6 * dp, cx - 19 * dp, cy + 12 * dp, p);

        // Coffee surface + subtle ripple
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF5C3D1E);
        rect.set(cx - 20.5f * dp, cy - 16.5f * dp, cx + 20.5f * dp, cy - 9.5f * dp);
        c.drawRoundRect(rect, 4 * dp, 4 * dp, p);
        double rip = (t * 0.7) % 1.0;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f * dp);
        p.setColor(UiHelper.alpha(0xFFFDE68A, (float) (1.0 - rip) * 0.35f));
        float rw = (float) (5 + rip * 14) * dp;
        rect.set(cx - rw, cy - 14 * dp, cx + rw, cy - 12 * dp);
        c.drawOval(rect, p);

        // Sad drooping eyes with glossy watery shine (blink every ~2.8s)
        double blinkPhase = t % 2.8;
        boolean blinking = blinkPhase > 2.66;
        if (blinking) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * dp);
            p.setColor(0xFFFDE68A);
            c.drawLine(cx - 12 * dp, cy + 1 * dp, cx - 5 * dp, cy + 2 * dp, p);
            c.drawLine(cx + 5 * dp, cy + 2 * dp, cx + 12 * dp, cy + 1 * dp, p);
        } else {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFDE68A);
            c.drawCircle(cx - 8.5f * dp, cy + 1 * dp, 3.3f * dp, p);
            c.drawCircle(cx + 8.5f * dp, cy + 1 * dp, 3.3f * dp, p);
            // Watery eye highlights
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx - 9.5f * dp, cy - 0.1f * dp, 1.2f * dp, p);
            c.drawCircle(cx + 7.5f * dp, cy - 0.1f * dp, 1.2f * dp, p);
            // Drooping sad eyebrows
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.2f * dp);
            p.setColor(0xFFFDE68A);
            c.drawLine(cx - 13.5f * dp, cy - 3.2f * dp, cx - 4.8f * dp, cy - 6.3f * dp, p);
            c.drawLine(cx + 4.8f * dp, cy - 6.3f * dp, cx + 13.5f * dp, cy - 3.2f * dp, p);
        }

        // Subtle rosy cheek blush
        p.setStyle(Paint.Style.FILL);
        p.setColor(UiHelper.alpha(0xFFFB7185, 0.22f));
        c.drawCircle(cx - 14 * dp, cy + 6.5f * dp, 3.2f * dp, p);
        c.drawCircle(cx + 14 * dp, cy + 6.5f * dp, 3.2f * dp, p);

        // Wobbling sad frown
        float frownDip = (float) Math.sin(t * 3.1) * 1.2f * dp;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.4f * dp);
        p.setColor(0xFFFDE68A);
        path.reset();
        path.moveTo(cx - 7 * dp, cy + 12.5f * dp);
        path.quadTo(cx, cy + 6.2f * dp + frownDip, cx + 7 * dp, cy + 12.5f * dp);
        c.drawPath(path, p);

        // Two-stage animated teardrop: forms -> falls -> splashes
        double dropPhase = (t * 0.52) % 1.0;
        if (dropPhase < 0.78) {
            float prog = (float) (dropPhase / 0.78);
            float dy = cy + 4.5f * dp + prog * prog * 21f * dp;
            float da = prog < 0.15f ? (prog / 0.15f) : 0.95f;
            float scale = prog < 0.15f ? (0.65f + 0.35f * (prog / 0.15f)) : 1f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(UiHelper.alpha(0xFF7DD3FC, da));
            path.reset();
            path.moveTo(cx - 10 * dp, dy - 3.8f * dp * scale);
            path.quadTo(cx - 13.6f * dp * scale, dy + 2.2f * dp * scale, cx - 10 * dp, dy + 4.8f * dp * scale);
            path.quadTo(cx - 6.4f * dp * scale, dy + 2.2f * dp * scale, cx - 10 * dp, dy - 3.8f * dp * scale);
            c.drawPath(path, p);
        } else {
            float sp = (float) ((dropPhase - 0.78) / 0.22);
            float sa = (1f - sp) * 0.85f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(UiHelper.alpha(0xFF7DD3FC, sa));
            c.drawCircle(cx - 10 * dp - sp * 7 * dp, cy + 25 * dp - (float) Math.sin(sp * Math.PI) * 5 * dp, 1.8f * dp, p);
            c.drawCircle(cx - 10 * dp + sp * 7 * dp, cy + 25 * dp - (float) Math.sin(sp * Math.PI) * 5 * dp, 1.8f * dp, p);
        }

        c.restore();

        // Saucer plate rim
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.2f * dp);
        p.setColor(UiHelper.alpha(UiHelper.COL_COFFEE_BG, 0.78f));
        c.drawLine(cx - 31 * dp, cy + 26.5f * dp, cx + 31 * dp, cy + 26.5f * dp, p);

        postInvalidateOnAnimation();
    }
}
