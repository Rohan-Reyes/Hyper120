package com.custom.game120hz;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** The paramedic's motorbike with Gus bouncing on the back, from my Roblox game Worst Paramedic Ever. */
final class GameArtView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private final Bitmap bike, gus;

    GameArtView(Context ctx) {
        super(ctx);
        bike = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.game_bike);
        gus = BitmapFactory.decodeResource(ctx.getResources(), R.drawable.game_gus);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (bike == null || gus == null) return;
        boolean still = !android.animation.ValueAnimator.areAnimatorsEnabled();
        double t = still ? 0 : (System.nanoTime() / 1_000_000L) / 1000.0;
        float h = getHeight() * 0.98f, w = Math.min(getWidth(), h * 0.95f), x = (getWidth() - w) / 2f;
        float gw = w * 0.39f, gh = gw * gus.getHeight() / gus.getWidth();
        float bounce = (float) Math.abs(Math.sin(t * 5.2)) * w * 0.045f;
        float gx = x + w * 0.02f, bottom = h - w * 0.25f - bounce;
        c.save();
        c.rotate(-7f + (float) Math.sin(t * 6.5) * 6f, gx + gw / 2f, bottom - gh * 0.15f);
        r.set(gx, bottom - gh, gx + gw, bottom);
        c.drawBitmap(gus, null, r, p);
        c.restore();
        float shake = (float) Math.sin(t * 17) * w * 0.004f;
        r.set(x, h - w * bike.getHeight() / bike.getWidth() + shake, x + w, h + shake);
        c.drawBitmap(bike, null, r, p);
        if (!still) postInvalidateOnAnimation();
    }
}
