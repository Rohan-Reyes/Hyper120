package com.custom.game120hz;

import static com.custom.game120hz.HomeActivity.*;
import static org.junit.Assert.*;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** What the Apply check says about the rate it reached. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class CheckVerdictTest {
    @Test public void askedRateReachedIsVerified() {
        assertEquals(CHECK_VERIFIED, checkVerdict(120, 120, 118f));
        assertEquals(CHECK_VERIFIED, checkVerdict(120, 119, 115f));
        assertEquals(CHECK_VERIFIED, checkVerdict(144, 144, 140f));
        assertEquals(CHECK_VERIFIED, checkVerdict(60, 60, 59f));
    }

    @Test public void lowerHighRateIsPartial() {
        assertEquals(CHECK_PARTIAL, checkVerdict(144, 120, 120f));   // #959 #957
        assertEquals(CHECK_PARTIAL, checkVerdict(120, 90, 89f));     // #865
    }

    @Test public void nothingHighWorkedFails() {
        assertEquals(CHECK_FAIL, checkVerdict(120, 60, 60f));
        assertEquals(CHECK_FAIL, checkVerdict(120, 60, 0f));
        assertEquals(CHECK_FAIL, checkVerdict(144, 120, 0f));        // no measurement
        assertEquals(CHECK_FAIL, checkVerdict(144, 120, 80f));       // display said 120 but frames did not follow
        assertEquals(CHECK_FAIL, checkVerdict(120, 120, 90f));
        assertEquals(CHECK_FAIL, checkVerdict(90, 60, 59f));
    }

    @Test public void phoneSettingHint() {
        assertTrue(phoneSettingBelow(144, 120));
        assertFalse(phoneSettingBelow(120, 120));
        assertFalse(phoneSettingBelow(120, 144));
        assertFalse(phoneSettingBelow(120, -1));   // unknown
    }

    /** Tester report: the first Apply sometimes did nothing and a second or third tap fixed it. */
    @Test public void missedRequestIsSentAgain() {
        assertTrue(resendAfter(CHECK_FAIL, 0, false, false));
        assertTrue(resendAfter(CHECK_FAIL, 1, false, false));
        assertFalse(resendAfter(CHECK_FAIL, MAX_RESENDS, false, false));   // then say it failed
        assertFalse(resendAfter(CHECK_VERIFIED, 0, false, false));
        assertFalse(resendAfter(CHECK_PARTIAL, 0, false, false));
        assertFalse(resendAfter(CHECK_FAIL, 0, true, false));              // other brands answer for themselves
        assertFalse(resendAfter(CHECK_FAIL, 0, false, true));              // the phone setting has to change first
    }
}
