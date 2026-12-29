package com.custom.game120hz;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/**
 * A page that still scrolls when the finger lands on a switch or a slider (#1038). Those claim the touch at the
 * first sideways movement, which a thumb's arc makes before it goes up. Here the claim only counts once the drag
 * is clearly sideways; if it turns out to go up or down, the page scrolls.
 */
class PageScroll extends ScrollView {
    private final int slop;
    private float downX, downY, dx, dy;
    private boolean claimed;

    PageScroll(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            claimed = false;
        }
        dx = Math.abs(e.getX() - downX);
        dy = Math.abs(e.getY() - downY);
        return super.dispatchTouchEvent(e);
    }

    @Override public void requestDisallowInterceptTouchEvent(boolean disallow) {
        // asked for before any movement (the photo cropper): it needs every direction
        if (disallow && Math.max(dx, dy) > slop) claimed = true;
        else super.requestDisallowInterceptTouchEvent(disallow);
    }

    /**
     * ScrollView leaves the bottom padding out of its range, but scrolls through it. On a page that only just fits, it then
     * believes there is nothing to scroll and never takes a drag over from a button at the top (#1038).
     */
    @Override protected int computeVerticalScrollRange() { return super.computeVerticalScrollRange() + getPaddingBottom(); }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (claimed && e.getActionMasked() == MotionEvent.ACTION_MOVE && dx >= dy) {
            if (dx > 3 * slop) super.requestDisallowInterceptTouchEvent(true);
            return false;
        }
        return super.onInterceptTouchEvent(e);
    }
}
