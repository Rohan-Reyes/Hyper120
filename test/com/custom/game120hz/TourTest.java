package com.custom.game120hz;

import static org.junit.Assert.*;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The first-install tour: five stops, once, skippable, and never after an update. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class TourTest {
    private ActivityController<HomeActivity> c;
    private HomeActivity h;

    @Before public void setUp() { FpsApplier.setOnboarded(RuntimeEnvironment.getApplication()); }
    @After public void close() { if (c != null) c.pause().stop().destroy(); }

    private void open(boolean tour) {
        if (tour) Tour.request(RuntimeEnvironment.getApplication());
        c = Robolectric.buildActivity(HomeActivity.class).setup();
        h = c.get();
        ScreensTest.settle();
    }

    private boolean tap(String text) {
        TextView t = find(h.getWindow().getDecorView(), text);
        if (t == null) return false;
        t.performClick();
        ScreensTest.settle();
        return true;
    }

    private static TextView find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText()) && v.isShown()) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = ((ViewGroup) v).getChildCount() - 1; i >= 0; i--) {
            TextView t = find(((ViewGroup) v).getChildAt(i), text);
            if (t != null) return t;
        }
        return null;
    }

    @Test public void walksThroughOnce() throws Exception {
        open(true);
        int[] titles = {R.string.tour_rate, R.string.tour_games, R.string.tour_apply, R.string.tour_check, R.string.tour_more};
        for (int i = 0; i < titles.length; i++) {
            assertNotNull("stop " + i, find(h.getWindow().getDecorView(), h.getString(titles[i])));
            ScreensTest.snap(h, "tour-" + i);
            assertTrue(tap(h.getString(i < 4 ? R.string.ob_next : R.string.ob3_done)));
        }
        assertFalse(Tour.showing());
        assertFalse("only once", Tour.pending(h));
    }

    @Test public void skipEndsIt() {
        open(true);
        assertTrue(tap(h.getString(R.string.ob_skip)));
        assertFalse(Tour.showing());
        assertFalse(Tour.pending(h));
    }

    @Test public void notShownWithoutARequest() {
        open(false);
        assertFalse(Tour.showing());
    }
}
