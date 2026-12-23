package com.custom.game120hz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The glass 60/90/120 switch: taps and drags pick a rate, a refused one changes nothing. */
@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = 35)
public class GlassSegmentTest {
    private GlassSegment seg;
    private int clicks, refused = -1;

    @Before public void build() {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        seg = new GlassSegment(a);
        for (int i = 0; i < 3; i++) {
            final int n = i;
            TextView t = new TextView(a);
            t.setText(String.valueOf(60 + 30 * i));
            t.setOnClickListener(v -> { clicks++; if (n != refused) seg.setSelected(n, true); });
            seg.add(t);
        }
        a.setContentView(seg);
        seg.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(48, View.MeasureSpec.EXACTLY));
        seg.layout(0, 0, 600, 48);
        seg.setSelected(2, false);
    }

    private void drag(float from, float to) {
        long t = SystemClock.uptimeMillis();
        float[] xs = {from, from + (to - from) / 2, to, to};
        int[] act = {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP};
        for (int i = 0; i < 4; i++) {
            MotionEvent e = MotionEvent.obtain(t, t + i * 16, act[i], xs[i], 24, 0);
            seg.dispatchTouchEvent(e);
            e.recycle();
        }
    }

    @Test public void clickMovesTheSelection() {
        seg.getChildAt(0).performClick();
        assertEquals(0, seg.selectedIndex());
        assertTrue(seg.getChildAt(0).isSelected());
        assertFalse(seg.getChildAt(2).isSelected());
    }

    @Test public void dragPicksWhereItEndsAndOnlyOnce() {
        drag(500, 100);
        assertEquals(0, seg.selectedIndex());
        assertEquals("only the rate it was dropped on is applied", 1, clicks);
    }

    @Test public void refusedRateKeepsTheOldOne() {
        refused = 0;
        drag(500, 100);
        assertEquals(1, clicks);
        assertEquals(2, seg.selectedIndex());
    }

    @Test public void droppingItBackChangesNothing() {
        drag(500, 480);
        assertEquals(0, clicks);
        assertEquals(2, seg.selectedIndex());
    }
}
