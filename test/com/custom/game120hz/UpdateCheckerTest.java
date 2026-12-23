package com.custom.game120hz;

import static org.junit.Assert.*;

import org.junit.Test;

/** Version comparison used for the "update available" check. */
public class UpdateCheckerTest {
    @Test public void preReleaseSuffixDoesNotChangeTheNumber() {
        assertEquals(0, UpdateChecker.compare("5.1.0-rc1", "5.1.0"));
    }

    @Test public void numericNotLexicographic() {
        assertTrue(UpdateChecker.compare("5.10.0", "5.9.9") > 0);
    }

    @Test public void leadingVIsIgnored() {
        assertTrue(UpdateChecker.compare("v5.0", "4.6") > 0);
    }

    @Test public void emptyIsOlder() {
        assertTrue(UpdateChecker.compare("", "1") < 0);
    }

    @Test public void equalVersions() {
        assertEquals(0, UpdateChecker.compare("4.6", "4.6"));
    }

    @Test public void hugeDigitRunDoesNotThrow() {
        UpdateChecker.compare("99999999999999999999.1", "1.0");
    }
}
