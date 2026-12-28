package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.Context;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;

/** What Google Play bans is gone from the store build only, plus the checks that must not pass on a refused request. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class StoreRulesTest {
    private Context app;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        ShadowBuild.setManufacturer("Xiaomi");
        ShadowBuild.setBrand("Redmi");
        android.content.pm.PackageInfo powerKeeper = new android.content.pm.PackageInfo();
        powerKeeper.packageName = "com.miui.powerkeeper";
        org.robolectric.Shadows.shadowOf(app.getPackageManager()).installPackage(powerKeeper);
    }

    @Test public void adEntriesAreOnlyInTheGithubBuild() {
        boolean github = !Plus.STORE;
        assertEquals(github, Catalog.tweaks(app).stream().anyMatch(t -> t.key.equals("ads")));
        assertEquals(github, Catalog.hiddenSettings(app).stream().anyMatch(s -> s.key.equals("authrev")));
        for (String p : new String[]{"com.miui.msa.global", "com.miui.analytics", "com.miui.player"})
            assertEquals(p, github, Debloat.catalog(app).stream().anyMatch(x -> x.pkg.equals(p)));
        for (Catalog.Setting s : Catalog.hiddenSettings(app))
            if (s.key.equals("dns")) assertEquals(github, s.desc.contains("block ads"));
    }

    @Test public void faqSendsNobodyElsewhereOnPlay() {
        assertEquals("Yes.\n- No root.", FaqData.storeText("Yes.\n- Get the APK.\n- No root.\n- See GitHub."));
        assertNull(FaqData.storeText("Buy me a coffee."));
        assertNotNull(FaqData.storeText("Ketuk **Terapkan**."));   // Indonesian for Apply, with "apk" inside
        FaqData.init(app);
        List<FaqData.Item> items = FaqData.items();
        String safe = items.stream().filter(i -> i.id.equals("safe")).findFirst().get().answer;
        assertEquals(!Plus.STORE, safe.contains("APK"));
        assertEquals(!Plus.STORE, safe.contains("GitHub"));
    }

    @Test public void aRefusedRequestFailsTheCheckOnXiaomi() {
        assertFalse(Backend.sendFailed(app));
        FpsApplier.setSendRefusal(app, "SecurityException");
        assertTrue(Backend.sendFailed(app));
        FpsApplier.setSendRefusal(app, null);
    }

    @Test public void widgetStepsThroughTheRates() {
        assertEquals(120, Hyper120Widget.nextRate(new int[]{60, 90, 120}, 90));
        assertEquals(60, Hyper120Widget.nextRate(new int[]{60, 90, 120}, 120));
        assertEquals(90, Hyper120Widget.nextRate(new int[0], 90));
    }

    /** Android 8 and 9 answer from settings; the "open with" chooser is not an app in use. */
    @Test public void defaultAppsAreLockedWithoutRoles() {
        assertTrue(Debloat.STATUS_CMD.contains("sms_default_application"));
        assertTrue(Debloat.STATUS_CMD.contains("dialer_default_application"));
        List<Debloat.Pkg> l = Debloat.catalog(app);
        String all = "package:com.miui.notes\npackage:com.mi.globalbrowser\npackage:com.xiaomi.midrop\n";
        assertTrue(Debloat.applyStatus(l, "@ALL\n" + all + "@INST\n" + all + "@DIS\n@SYS\n@USE\nSMS:com.miui.notes\nDIALER:null\n"
            + "BROWSER:com.mi.globalbrowser/.Main\nBROWSER:android/com.android.internal.app.ResolverActivity\n@END"));
        for (Debloat.Pkg p : l) {
            if (p.pkg.equals("com.miui.notes") || p.pkg.equals("com.mi.globalbrowser")) assertFalse(p.pkg, Debloat.canDisable(p));
            if (p.pkg.equals("com.xiaomi.midrop")) assertTrue(Debloat.canDisable(p));
        }
    }
}
