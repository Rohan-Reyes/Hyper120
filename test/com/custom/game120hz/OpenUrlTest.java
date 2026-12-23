package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** openUrl must not crash when no browser can handle the link. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class OpenUrlTest {
    public static class NoBrowserActivity extends Activity {
        @Override public void startActivity(Intent intent) {
            throw new ActivityNotFoundException("no browser");
        }
    }

    @Test public void noBrowserDoesNotThrow() {
        Activity a = Robolectric.buildActivity(NoBrowserActivity.class).create().get();
        UiHelper.openUrl(a, "https://example.com");
    }
}
