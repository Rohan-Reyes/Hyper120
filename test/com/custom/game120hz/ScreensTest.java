package com.custom.game120hz;

import static org.junit.Assert.*;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/** Opens every shared screen in the real activity. Pictures land in build/screens for a look. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class ScreensTest {
    static final String BUILD = Plus.STORE ? "play" : "github";
    private ActivityController<HomeActivity> c;
    private HomeActivity h;

    @Before public void open() {
        FpsApplier.setOnboarded(RuntimeEnvironment.getApplication());
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        h = c.get();
        settle();
    }

    @After public void close() { if (c != null) c.pause().stop().destroy(); }

    static void settle() { ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS); }

    static void shoot(android.app.Activity a, String name) throws Exception {
        settle();
        snap(a, name);
    }

    /** The screen as it is right now, mid-animation included. */
    static void snap(android.app.Activity a, String name) throws Exception {
        View v = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir = new File("build/screens");
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, BUILD + "-" + name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    private void materialTabs(boolean light) throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        try {
            Theme.setMaterial(app, true);
            Theme.setLight(app, light);
            c.pause().stop().destroy();
            c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
            h = c.get();
            settle();
            assertTrue(UiHelper.MATERIAL);
            String mode = light ? "light" : "dark";
            int[] tabs = {R.string.tab_home, R.string.tab_features, R.string.tab_device, R.string.tab_about};
            for (int i = 0; i < tabs.length; i++) {
                tap(h, tabs[i]);
                shoot(h, "material-" + mode + "-" + i);
                Bitmap page = android.graphics.BitmapFactory.decodeFile("build/screens/" + BUILD + "-material-" + mode + "-" + i + ".png");
                java.util.Set<Integer> colours = new java.util.HashSet<>();
                for (int y = 0; y < page.getHeight() * 3 / 4; y += 7) for (int x = 0; x < page.getWidth(); x += 7) colours.add(page.getPixel(x, y));
                assertTrue("the bar covers the page", colours.size() > 20);
            }
            for (int p : new int[]{R.string.tools_hidden_short, R.string.debloat_title, R.string.tools_adb_short, R.string.flags_title,
                R.string.explorer_title_short, R.string.tools_sec_check, R.string.overlay_title_short}) {
                h.showTab(HomeActivity.TAB_FEATURES);
                tap(h, p);
                shoot(h, "material-" + mode + "-" + h.getResources().getResourceEntryName(p));
                assertTrue(h.subpageHost().back());
                settle();
            }
        } finally {
            Theme.setMaterial(app, false);
            Theme.setLight(app, false);
            Theme.apply(app);
        }
    }

    @Test public void materialDark() throws Exception { materialTabs(false); }
    @Test public void materialLight() throws Exception { materialTabs(true); }

    @Test public void styleSwitchPicksMaterialAndBack() {
        tap(h, R.string.tab_about);
        settle();
        try {
            tap(h, R.string.style_material);
            assertTrue(Theme.material(h));
            c.pause().stop().destroy();   // the pick redrew the app: go on in the new screen
            c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
            h = c.get();
            settle();
            tap(h, R.string.tab_about);
            tap(h, R.string.glass_level);
            assertFalse(Theme.material(h));
        } finally {
            Theme.setMaterial(h, false);
        }
    }

    static TextView find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().contains(text) && v.isShown()) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = ((ViewGroup) v).getChildCount() - 1; i >= 0; i--) {
            TextView t = find(((ViewGroup) v).getChildAt(i), text);
            if (t != null) return t;
        }
        return null;
    }

    /** Clicks the nearest clickable ancestor of the text, the way a finger would hit it. */
    static void tap(android.app.Activity a, int text) {
        View v = find(a.getWindow().getDecorView(), a.getString(text));
        assertNotNull("not on screen: " + a.getString(text), v);
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        settle();
    }

    @Test public void tabs() throws Exception {
        String[] names = {"home", "features", "device", "about"};
        for (int i = 0; i < names.length; i++) {
            h.showTab(i);
            shoot(h, names[i]);
        }
    }

    @Test public void toolPages() throws Exception {
        int[] pages = {R.string.tools_hidden_short, R.string.debloat_title, R.string.tools_adb_short, R.string.flags_title,
            R.string.explorer_title_short, R.string.tools_sec_check, R.string.overlay_title_short};
        for (int p : pages) {
            h.showTab(HomeActivity.TAB_FEATURES);
            tap(h, p);
            assertFalse(h.subpageHost().isEmpty());
            shoot(h, "tools-" + h.getResources().getResourceEntryName(p));
            assertTrue(h.subpageHost().back());
            settle();
            assertTrue(h.subpageHost().isEmpty());
        }
    }

    @Test public void gamesRowOpensTheListAndKeepsSelections() throws Exception {
        android.content.pm.PackageInfo i = new android.content.pm.PackageInfo();
        i.packageName = "com.example.game";
        i.applicationInfo = new android.content.pm.ApplicationInfo();
        i.applicationInfo.packageName = i.packageName;
        i.applicationInfo.nonLocalizedLabel = "Example Game";
        org.robolectric.shadows.ShadowPackageManager pm = org.robolectric.Shadows.shadowOf(h.getPackageManager());
        pm.installPackage(i);
        android.content.ComponentName main = new android.content.ComponentName(i.packageName, "Main");
        pm.addActivityIfNotPresent(main);
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_MAIN);
        f.addCategory(Intent.CATEGORY_LAUNCHER);
        pm.addIntentFilterForActivity(main, f);
        c.recreate();
        h = c.get();
        for (int t = 0; t < 40; t++) {   // the list loads on a background thread
            settle();
            h.openApps();
            settle();
            if (find(h.getWindow().getDecorView(), "Example Game") != null) break;
            Thread.sleep(50);
        }
        View row = find(h.getWindow().getDecorView(), "Example Game");
        assertNotNull(row);
        while (!row.hasOnClickListeners()) row = (View) row.getParent();
        row.performClick();
        settle();
        assertTrue(FpsApplier.loadPackages(h).contains(i.packageName));
        shoot(h, "games");
        assertTrue("the list is on Home itself", h.subpageHost().isEmpty());
        String count = h.getString(R.string.apps_selected, 1);
        assertNotNull(find(h.getWindow().getDecorView(), count));

        android.widget.EditText box = null;
        for (View v : h.getWindow().getDecorView().getTouchables()) if (v instanceof android.widget.EditText) box = (android.widget.EditText) v;
        assertNotNull(box);
        box.setText("nothing like it");
        settle();
        assertNull(find(h.getWindow().getDecorView(), "Example Game"));
        box.setText("exam");
        settle();
        assertNotNull(find(h.getWindow().getDecorView(), "Example Game"));
        box.setText("");
        settle();
        assertNotNull(find(h.getWindow().getDecorView(), h.getString(R.string.filter_selected) + "  1"));
        h.showTab(HomeActivity.TAB_FEATURES);
        settle();
        h.openApps();
        settle();
        assertNotNull(find(h.getWindow().getDecorView(), "Example Game"));
    }

    @Test public void homeFitsOneScreenWithoutWarnings() throws Exception {
        android.content.pm.PackageInfo i = new android.content.pm.PackageInfo();
        i.packageName = "com.miui.powerkeeper";
        i.applicationInfo = new android.content.pm.ApplicationInfo();
        i.applicationInfo.packageName = i.packageName;
        org.robolectric.Shadows.shadowOf(h.getPackageManager()).installPackage(i);
        org.robolectric.Shadows.shadowOf(h.getSystemService(android.os.PowerManager.class))
            .setIgnoringBatteryOptimizations(h.getPackageName(), true);   // no health warning at all
        h.getSharedPreferences("hyper120_tips", 0).edit().putBoolean("tip_turbo_dismissed", true).commit();
        c.recreate();
        h = c.get();
        shoot(h, "home-supported");
        View row = find(h.getWindow().getDecorView(), h.getString(R.string.games_apps));
        int[] at = new int[2];
        row.getLocationInWindow(at);
        float density = h.getResources().getDisplayMetrics().density;
        // the app list starts above the floating bar (66 dp high, 12 dp up)
        assertTrue(at[1] + row.getHeight() + 14 * density < h.getWindow().getDecorView().getHeight() - 78 * density);
    }

    @Test public void supportBannerPlaces() {
        String sub = h.getString(Plus.BANNER[1]);
        View decor = h.getWindow().getDecorView();
        TextView banner = find(decor, sub), list = find(decor, h.getString(R.string.games_apps));
        assertNotNull(banner);
        int[] a = new int[2], b = new int[2];
        banner.getLocationInWindow(a);
        list.getLocationInWindow(b);
        assertTrue("above the games list", a[1] < b[1]);
        for (int tab : new int[]{HomeActivity.TAB_FEATURES, HomeActivity.TAB_DEVICE}) {   // everywhere in the free build only
            h.showTab(tab);
            settle();
            TextView pill = find(decor, sub);
            if (Plus.STORE) assertNull(pill); else assertNotNull(pill);
        }
    }

    // ---------------------------------------------------------------- about

    private View decor() { return h.getWindow().getDecorView(); }

    private Intent started() { return org.robolectric.Shadows.shadowOf(h.getApplication()).getNextStartedActivity(); }

    private void back() {
        assertTrue(h.subpageHost().back());
        settle();
        assertTrue(h.subpageHost().isEmpty());
    }

    @Test public void everyAboutRowOpensItsPage() throws Exception {
        h.showTab(HomeActivity.TAB_ABOUT);
        settle();
        int[][] pages = {
            {R.string.about_faq_short, R.string.faq_more},
            {R.string.about_whats_new, R.string.cl_50_title},
            {R.string.automation_title, R.string.automation_switch},
            {R.string.tool_log, R.string.tool_log},
            {R.string.about_privacy_short, R.string.about_ping_body},
        };
        for (int[] p : pages) {
            tap(h, p[0]);
            assertFalse(h.getString(p[0]), h.subpageHost().isEmpty());
            assertNotNull(h.getString(p[1]), find(decor(), h.getString(p[1])));
            shoot(h, "about-" + h.getResources().getResourceEntryName(p[0]));
            back();
        }
        while (started() != null) {}
        tap(h, R.string.about_guide_short);
        assertEquals(OnboardingActivity.class.getName(), started().getComponent().getClassName());
        tap(h, R.string.about_appinfo_short);
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started().getAction());
        tap(h, R.string.about_report_short);
        if (Plus.STORE) assertEquals("mailto", started().getData().getScheme());
        else assertTrue(started().getDataString().endsWith("/issues/new/choose"));
        tap(h, R.string.about_widget_short);   // pins it, or says why it can't: either way it must not crash
        if (Plus.STORE) {   // no website, GitHub or forum links on Play
            assertNull(find(decor(), h.getString(R.string.about_website)));
        } else {
            tap(h, R.string.about_website);
            assertEquals(Intent.ACTION_VIEW, started().getAction());
        }
        if (Plus.STORE) {
            tap(h, R.string.about_backup_short);
            assertNotNull(find(decor(), h.getString(h.getResources().getIdentifier("about_import", "string", h.getPackageName()))));
            back();
            assertNull(find(decor(), h.getString(R.string.about_update)));
        } else {
            assertNotNull(find(decor(), h.getString(R.string.about_update)));
            tap(h, R.string.about_coffee);
            assertEquals(UiHelper.BUY_ME_A_COFFEE_URL, started().getDataString());
        }
    }

    @Test public void aboutStaysAboutOneScreen() throws Exception {
        h.showTab(HomeActivity.TAB_ABOUT);
        shoot(h, "about");
        android.widget.ScrollView page = (android.widget.ScrollView) find(decor(), h.getString(R.string.about_footer)).getParent().getParent();
        float screens = page.getChildAt(0).getHeight() / (float) decor().getHeight();
        assertTrue("screens: " + screens, screens <= 1.5f);
        page.scrollTo(0, 10000);
        shoot(h, "about-end");
        Theme.setLight(h, true);
        c.recreate();
        h = c.get();
        h.showTab(HomeActivity.TAB_ABOUT);
        shoot(h, "about-light");
        Theme.setLight(h, false);
    }

    @Test public void logShowsInAbout() {
        h.showTab(HomeActivity.TAB_ABOUT);
        settle();
        h.appendLog("before opening");
        tap(h, R.string.tool_log);
        assertNotNull(find(decor(), "before opening"));
        h.appendLog("hello from the test");
        settle();
        assertNotNull("updates while open", find(decor(), "hello from the test"));
        back();
        h.appendLog("after closing");
        settle();
        assertNull(find(decor(), "after closing"));
        tap(h, R.string.tool_log);
        assertNotNull(find(decor(), "after closing"));
    }

    // ---------------------------------------------------------------- device check

    private static final String GAME = "com.example.game";

    /** A Xiaomi-like phone: PowerKeeper, a 60/90/120 Hz panel and one selected game at 120. */
    private void fakeXiaomi() {
        // frames at the looper clock's pace, so a sweep takes as long as it would on a phone
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
        org.robolectric.shadows.ShadowPackageManager pm = org.robolectric.Shadows.shadowOf(h.getPackageManager());
        for (String p : new String[]{"com.miui.powerkeeper", GAME}) {
            android.content.pm.PackageInfo i = new android.content.pm.PackageInfo();
            i.packageName = p;
            i.applicationInfo = new android.content.pm.ApplicationInfo();
            i.applicationInfo.packageName = p;
            pm.installPackage(i);
        }
        android.view.Display.Mode[] modes = new android.view.Display.Mode[3];
        for (int i = 0; i < 3; i++) {
            modes[i] = org.robolectric.shadows.ShadowDisplayManager.ModeBuilder.modeBuilder(i + 1)
                .setWidth(1200).setHeight(2670).setRefreshRate(60 + 30 * i).build();
        }
        org.robolectric.shadows.ShadowDisplayManager.setSupportedModes(android.view.Display.DEFAULT_DISPLAY, modes);
        FpsApplier.savePackages(h, java.util.Collections.singleton(GAME));
        FpsApplier.setTargetFps(h, 120);
    }

    /** One frame at a time: a paused choreographer draws once per step of the clock. */
    private static void idle(long ms) {
        for (long t = 0; t < ms; t += 16) ShadowLooper.idleMainLooper(16, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    /** Taps the tile and lets the page arrive: the first rate is still being measured. */
    private void openCheck() {
        h.showTab(HomeActivity.TAB_FEATURES);
        idle(800);
        View v = find(decor(), h.getString(R.string.tools_sec_check));
        while (!v.hasOnClickListeners()) v = (View) v.getParent();
        v.performClick();
        idle(900);
    }

    private static int count(View v, java.util.function.Predicate<View> what) {
        int n = what.test(v) ? 1 : 0;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) n += count(((ViewGroup) v).getChildAt(i), what);
        return n;
    }

    private int rings() {
        return count(decor(), v -> v.getClass().getSimpleName().equals("ScoreRing") && v.isShown());
    }

    private int labels(String text) {
        return count(decor(), v -> v instanceof TextView && v.isShown() && ((TextView) v).getText().toString().equals(text));
    }

    /** Overrides sent for one package, and the rate in the last one. */
    private int[] sent(String pkg) {
        int n = 0, rate = 0;
        for (Intent i : org.robolectric.Shadows.shadowOf(h.getApplication()).getBroadcastIntents()) {
            if (pkg.equals(i.getStringExtra("override_pkg_name"))) {
                n++;
                rate = i.getIntExtra("override_freshrate", 0);
            }
        }
        return new int[]{n, rate};
    }

    private float windowRate() { return h.getWindow().getAttributes().preferredRefreshRate; }

    /** The button even while it is hidden, to press it the way a late double tap would. */
    private View runAgain() {
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        count(decor(), v -> v instanceof TextView
            && ((TextView) v).getText().toString().equals(h.getString(R.string.check_run_again)) && found.add(v));
        return found.get(found.size() - 1);
    }

    @Test public void deviceCheckRunsOneAtATime() throws Exception {
        fakeXiaomi();
        openCheck();
        assertEquals(1, rings());
        assertFalse("hidden while running", runAgain().isShown());
        snap(h, "check-loading");
        idle(1600);
        snap(h, "check-loading-second");
        runAgain().performClick();
        idle(700);
        runAgain().performClick();
        idle(12000);
        assertTrue(runAgain().isShown());
        assertEquals(1, rings());
        for (int fps : new int[]{60, 90, 120}) assertEquals(1, labels(h.getString(R.string.chk_sweep, fps)));
        assertEquals(0f, windowRate(), 0f);
        snap(h, "check-done");   // the card's tint crossfade starts with the first frame drawn
        idle(1500);
        snap(h, "check-done");
        runAgain().performClick();
        idle(100);
        assertFalse(runAgain().isShown());
        assertEquals(0, labels(h.getString(R.string.chk_sweep, 60)));
        idle(12000);
        assertEquals(1, labels(h.getString(R.string.chk_sweep, 60)));
    }

    @Test public void closingDeviceCheckCancelsAndRestores() throws Exception {
        fakeXiaomi();
        for (int leave = 0; leave < 3; leave++) {
            int games = sent(GAME)[0];
            openCheck();
            assertEquals(60f, windowRate(), 0f);
            if (leave == 0) h.subpageHost().back();
            else if (leave == 1) h.showTab(HomeActivity.TAB_FEATURES);   // re-tapping the tab
            else h.showTab(HomeActivity.TAB_HOME);
            idle(800);
            assertEquals(0f, windowRate(), 0f);
            assertEquals("restored once", games + 1, sent(GAME)[0]);
            assertEquals(120, sent(GAME)[1]);
            int own = sent(h.getPackageName())[0];
            idle(10000);
            assertEquals("the sweep stopped", own, sent(h.getPackageName())[0]);
            assertEquals(games + 1, sent(GAME)[0]);
        }
    }

    @Test public void destroyingTheScreenCancelsDeviceCheck() {
        fakeXiaomi();
        openCheck();
        int games = sent(GAME)[0];
        c.pause().stop().destroy();   // what a theme change or finishing does
        c = null;
        assertEquals(games + 1, sent(GAME)[0]);
        assertEquals(120, sent(GAME)[1]);
        idle(10000);
        assertEquals(games + 1, sent(GAME)[0]);
    }

    @Test public void deviceCheckMeasuresWithAnimationsOff() throws Exception {
        fakeXiaomi();
        org.robolectric.util.ReflectionHelpers.callStaticMethod(android.animation.ValueAnimator.class, "setDurationScale",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(float.class, 0f));
        openCheck();
        snap(h, "check-loading-still");
        idle(12000);
        assertEquals(1, labels(h.getString(R.string.chk_sweep, 120)));
        assertTrue(runAgain().isShown());
    }

    @Test public void overlayPage() throws Exception {
        h.showOverlaySheet();
        shoot(h, "overlay");
        assertNotNull(find(h.getWindow().getDecorView(), h.getString(R.string.overlay_style_compact)));
        tap(h, R.string.overlay_style_compact);
        assertEquals(OverlaySkin.COMPACT, OverlayService.style(h));
    }

    @Test public void lightTheme() throws Exception {
        Theme.setLight(h, true);
        c.recreate();
        h = c.get();
        shoot(h, "home-light");
    }

    // ---------------------------------------------------------------- hidden settings

    /** Fake HyperOS: an exported activity for the first target of most entries (every 9th stays missing). */
    private void fakeRom() throws Exception {
        org.robolectric.shadows.ShadowPackageManager pm = org.robolectric.Shadows.shadowOf(h.getPackageManager());
        org.json.JSONArray all = new org.json.JSONArray(Catalog.raw(h, R.raw.hidden_settings));
        for (int i = 0; i < all.length(); i++) {
            org.json.JSONObject t = all.getJSONObject(i).getJSONArray("targets").getJSONObject(0);
            if (t.has("dial") || i % 9 == 8) continue;
            String pkg = t.has("pkg") ? t.getString("pkg") : "com.android.settings";
            android.content.ComponentName at = new android.content.ComponentName(pkg,
                t.has("cls") ? t.getString("cls") : "fake.Screen" + i);
            android.content.pm.ActivityInfo ai = new android.content.pm.ActivityInfo();
            ai.packageName = pkg;
            ai.name = at.getClassName();
            ai.exported = true;
            ai.applicationInfo = new android.content.pm.ApplicationInfo();
            ai.applicationInfo.packageName = pkg;
            pm.addOrUpdateActivity(ai);
            android.content.IntentFilter f = new android.content.IntentFilter(
                t.has("action") ? t.getString("action") : Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            if (t.optBoolean("self")) f.addDataScheme("package");
            pm.addIntentFilterForActivity(at, f);
        }
    }

    private View openHidden() throws Exception {
        fakeRom();
        h.showTab(HomeActivity.TAB_FEATURES);
        tap(h, R.string.tools_hidden_short);
        return h.getWindow().getDecorView();
    }

    private static boolean shown(View root, String key) {
        View row = root.findViewWithTag(key);
        return row != null && row.isShown();
    }

    private void type(View root, String text) {
        ((TextView) root.findViewWithTag("hidden_search")).setText(text);
        settle();
    }

    private void chip(View root, String goal) {
        root.findViewWithTag("goal:" + goal).performClick();
        settle();
    }

    private static HiddenPage.Star star(View root, String key) {
        ViewGroup row = (ViewGroup) root.findViewWithTag(key);
        return (HiddenPage.Star) row.getChildAt(row.getChildCount() - 1);
    }

    @Test public void everyHiddenSettingHasAKnownGoal() {
        java.util.List<String> goals = java.util.Arrays.asList(HiddenPage.GOALS);
        java.util.List<Catalog.Setting> all = Catalog.hiddenSettings(h);
        assertFalse(all.isEmpty());
        for (Catalog.Setting s : all) assertTrue(s.key + ": " + s.goal, goals.contains(s.goal));
    }

    @Test public void hiddenPageRenders() throws Exception {
        openHidden();
        shoot(h, "hidden");
        Theme.setLight(h, true);
        c.recreate();
        h = c.get();
        openHidden();
        shoot(h, "hidden-light");
        Theme.setLight(h, false);
    }

    @Test public void hiddenSearchAndGoalChips() throws Exception {
        View root = openHidden();
        assertTrue(shown(root, "refresh"));
        assertTrue(shown(root, "dns"));
        assertNotNull(root.findViewWithTag("hidden_top"));

        type(root, "PRIVATE dns");   // title
        assertTrue(shown(root, "dns"));
        assertFalse(shown(root, "refresh"));
        type(root, Plus.STORE ? "dns.google" : "adguard");   // description
        assertTrue(shown(root, "dns"));
        assertFalse(shown(root, "vpn"));
        type(root, "pr\u00edvate");    // accents don't matter
        assertTrue(shown(root, "dns"));
        type(root, "zzzz");
        assertFalse(shown(root, "dns"));
        assertNotNull(find(root, h.getString(R.string.hidden_empty)));

        type(root, "");
        chip(root, "network");
        assertTrue(shown(root, "dns"));
        assertFalse(shown(root, "refresh"));
        type(root, "refresh rate");  // search looks past the chip
        assertTrue(shown(root, "refresh"));
        type(root, "");
        assertFalse(shown(root, "refresh"));
        chip(root, "all");
        assertTrue(shown(root, "refresh"));
    }

    @Test public void hiddenFavouritePersists() throws Exception {
        View root = openHidden();
        assertFalse(root.findViewWithTag("goal:fav").isShown());
        star(root, "dns").performClick();
        settle();
        assertTrue(star(root, "dns").isChecked());
        assertTrue(h.getSharedPreferences("hyper120_hidden", 0).getStringSet("favs", null).contains("dns"));
        chip(root, "fav");
        assertTrue(shown(root, "dns"));
        assertFalse(shown(root, "vpn"));

        assertTrue(h.subpageHost().back());
        settle();
        tap(h, R.string.tools_hidden_short);
        root = h.getWindow().getDecorView();
        assertTrue(star(root, "dns").isChecked());
        chip(root, "fav");
        star(root, "dns").performClick();   // last favourite gone: back to everything
        settle();
        assertFalse(root.findViewWithTag("goal:fav").isShown());
        assertTrue(shown(root, "vpn"));
    }

    @Test public void dialerCodesAreTagged() throws Exception {
        View root = openHidden();
        assertNotNull(root.findViewWithTag("volte").findViewWithTag("dialer"));
        assertNull(root.findViewWithTag("dns").findViewWithTag("dialer"));
    }

    @Test public void automationIsOffUntilAllowed() {
        android.content.Context x = RuntimeEnvironment.getApplication();
        FpsApplier.setTargetFps(x, 60);
        Intent set = new Intent(AutomationReceiver.ACTION).putExtra("background", "false").putExtra("game", "a.b").putExtra("rate", "60");
        new AutomationReceiver().onReceive(x, set);
        assertEquals(0, FpsApplier.getGameFps(x, "a.b"));
        AutomationReceiver.setEnabled(x, true);
        new AutomationReceiver().onReceive(x, set);
        assertEquals(60, FpsApplier.getGameFps(x, "a.b"));   // strings work, that's what Tasker sends
        assertFalse(FpsApplier.isAutoEnabled(x));
        new AutomationReceiver().onReceive(x, new Intent(AutomationReceiver.ACTION).putExtra("rate", 9999));
        assertEquals(60, FpsApplier.getTargetFps(x));        // rates the phone doesn't offer are ignored
    }

    @Test public void freeFireButtonIsOnlyForItsPlayers() {
        String title = h.getString(R.string.freefire_title);
        java.util.ArrayList<View> found = new java.util.ArrayList<>();
        h.findViewById(android.R.id.content).findViewsWithText(found, title, View.FIND_VIEWS_WITH_TEXT);
        assertTrue("no Free Fire here", found.isEmpty());
        android.content.pm.PackageInfo p = new android.content.pm.PackageInfo();
        p.packageName = "com.dts.freefiremax";
        org.robolectric.Shadows.shadowOf(h.getPackageManager()).installPackage(p);
        org.robolectric.util.ReflectionHelpers.callInstanceMethod(h, "updateHealth");
        h.findViewById(android.R.id.content).findViewsWithText(found, title, View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, found.size());
        View row = found.get(0);
        while (!row.hasOnClickListeners()) row = (View) row.getParent();
        row.performClick();
        assertEquals(Plus.FREE_FIRE_URL, org.robolectric.Shadows.shadowOf(h).getNextStartedActivity().getDataString());
    }

    @Test @Config(qualifiers = "ar-w400dp-h890dp-xxhdpi") public void reportsStayInEnglish() {
        assertEquals("Selected \u2022 Configured request: 120 Hz", HomeActivity.english(h).getString(R.string.game_check_selected, 120));
    }

    @Test @Config(qualifiers = "es-w400dp-h890dp-xxhdpi") public void reportsStayInEnglishInSpanish() {
        assertEquals("Selected \u2022 Configured request: 120 Hz", HomeActivity.english(h).getString(R.string.game_check_selected, 120));
    }

    @Test public void communityDataLoads() {
        Community.init(h);
        assertNotNull(Community.card(h, "com.dts.freefireth"));
        assertNull(Community.card(h, "no.such.game"));
        assertTrue(Community.reportBlock(h, "a.b", true).contains("\"result\":\"works\""));
    }

    // ---------------------------------------------------------------- phone catalog

    @Test public void phoneCatalogMatchesNameAndCodename() throws Exception {
        assertTrue(Phones.all().size() >= 30);
        org.json.JSONObject p = Phones.find("houji");
        assertEquals("Xiaomi 14", p.getString("name"));
        assertSame(p, Phones.drawingFor(p, "xiaomi 14"));
        assertNull("same codename, other phone: no wrong picture", Phones.drawingFor(p, "Xiaomi 14 Civi"));
        assertNull(Phones.find("nokia3310"));
        assertSame(Phones.find("sapphire"), Phones.find("sapphiren"));
        for (org.json.JSONObject o : Phones.all()) {
            assertTrue(o.optInt("works") <= o.optInt("reports"));
            if (o.has("lenses")) assertTrue(o.getString("name"), o.has("chip") && o.getInt("hz") >= 60 && o.getString("body").length() == 7);
        }
        assertFalse("junk from the server is ignored", Phones.use("{\"version\":99999999,\"phones\":[]}"));
        assertFalse(Phones.use("<html>"));
        assertFalse("older lists are ignored", Phones.use("{\"version\":1,\"phones\":[{\"code\":\"a\",\"name\":\"b\"}]}"));
    }

    @Test public void devicePageShowsThePhone() throws Exception {
        org.robolectric.shadows.ShadowBuild.setDevice("houji");
        ReflectionHelpers.setStaticField(android.os.Build.class, "MODEL", "Xiaomi 14");
        c.recreate();
        h = c.get();
        h.showTab(HomeActivity.TAB_DEVICE);
        settle();
        shoot(h, "device-phone");
        Phones.showAll(h);
        settle();
        assertNotNull(find(decor(), "POCO X7 Pro"));
        shoot(h, "phones");
        back();
    }
}
