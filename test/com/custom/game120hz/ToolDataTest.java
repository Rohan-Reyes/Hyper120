package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The commands and defaults in res/raw. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ToolDataTest {
    private final Application app = RuntimeEnvironment.getApplication();

    /** A PC's own shell would replace these before adb sees them. */
    @Test public void copiedCommandsSurviveAPcShell() {
        assertFalse(Catalog.tweaks(app).isEmpty());
        for (Catalog.Tweak t : Catalog.tweaks(app)) {
            for (String cmd : new String[]{t.apply, t.restore, t.check}) assertFalse(t.key + ": " + cmd, cmd != null && cmd.matches("(?s).*[$`].*"));
        }
    }

    /** android.util.FeatureFlagUtils in Android 14 to 16. */
    @Test public void flagDefaultsMatchAndroid() {
        java.util.Map<String, Boolean> aosp = new java.util.HashMap<>();
        aosp.put("settings_enable_monitor_phantom_procs", true);
        aosp.put("settings_bluetooth_hearing_aid", false);
        aosp.put("settings_app_locale_opt_in_enabled", true);
        aosp.put("settings_volume_panel_in_systemui", false);
        aosp.put("settings_need_connected_ble_device_for_broadcast", true);
        int seen = 0;
        for (Catalog.Flag f : Catalog.flags(app)) {
            if (!aosp.containsKey(f.flag)) continue;
            assertEquals(f.flag, aosp.get(f.flag), f.def);
            seen++;
        }
        assertEquals(aosp.size(), seen);
    }

    @Test public void switchingAFlagBackOnUndoesItsExtra() {
        for (Catalog.Flag f : Catalog.flags(app)) {
            if (f.extraFalse == null) continue;
            assertTrue(f.setCmd(false).endsWith(f.extraFalse));
            assertTrue(f.setCmd(true).endsWith(f.extraReset));
        }
    }

    @Test public void textsFollowALanguageChange() {
        java.util.Locale was = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.ENGLISH);
            FaqData.init(app);
            GameCaps.init(app);
            String q = FaqData.items().get(0).question, tip = GameCaps.get("com.roblox.client").note;
            java.util.Locale.setDefault(java.util.Locale.JAPANESE);
            FaqData.init(app);
            GameCaps.init(app);
            assertNotEquals(q, FaqData.items().get(0).question);
            assertNotEquals(tip, GameCaps.get("com.roblox.client").note);
        } finally {
            java.util.Locale.setDefault(was);
            FaqData.init(app);
            GameCaps.init(app);
        }
    }
}
