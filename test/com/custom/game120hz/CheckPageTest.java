package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.regex.Pattern;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.Shadows;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class CheckPageTest {
    /** The triage workflow closes any [Compatibility] title matching this as "confirmed working". */
    private static final Pattern WORKS = Pattern.compile("\\b(Works|Working)\\b", Pattern.CASE_INSENSITIVE);

    @Test public void sixtyHertzTitleIsNeverWorks() {
        String t = CheckPage.issueVerdict(60, 60f, 60f, 60);
        assertFalse(t, WORKS.matcher(t).find());
        t = CheckPage.issueVerdict(60, 60f, 59f, 60);
        assertFalse(t, WORKS.matcher(t).find());
        t = CheckPage.issueVerdict(30, 60f, 30f, 30);
        assertFalse(t, WORKS.matcher(t).find());
    }

    @Test public void highRateTitleKeepsWorksAndClamped() {
        assertEquals("Works (120 FPS)", CheckPage.issueVerdict(120, 120f, 119.6f, 120));
        assertEquals("Clamped at 60 FPS", CheckPage.issueVerdict(120, 60f, 60.2f, 120));
    }

    @Test public void reportNeedsAFinishedMeasurement() {
        assertFalse(CheckPage.reportReady(0L, 0f));
        assertFalse(CheckPage.reportReady(1_000_000_000L, 60f));
        assertFalse(CheckPage.reportReady(2_000_000_000L, 0f));
        assertTrue(CheckPage.reportReady(1_500_000_000L, 60f));
    }

    // An activity-level test (open the page, tap Report at once) hangs under Robolectric because the page
    // runs a Choreographer callback every frame; the guard itself is covered by reportNeedsAFinishedMeasurement.
}
