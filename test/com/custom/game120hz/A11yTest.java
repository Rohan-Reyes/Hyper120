package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Screen reader labels on shared UI pieces. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class A11yTest {
    @Test public void topBarBackButtonHasLabel() {
        Activity a = Robolectric.buildActivity(Activity.class).create().get();
        LinearLayout bar = UiHelper.topBar(a, "Title");
        View back = bar.getChildAt(0);
        assertTrue(back.isClickable());
        CharSequence d = back.getContentDescription();
        assertNotNull("back button needs a contentDescription", d);
        assertFalse(d.toString().trim().isEmpty());
        assertEquals(a.getString(R.string.back), d.toString());
    }
}
