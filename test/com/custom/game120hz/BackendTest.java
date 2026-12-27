package com.custom.game120hz;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Parcel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowBuild;

/** Brands other than Xiaomi: which method a phone gets, and that the phone's own settings always come back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class BackendTest {
    private static final String GAME = "com.example.game";
    private final Executor io = Backend.io;
    private final SettingsBackend.Runner shell = SettingsBackend.shell;
    private final Map<String, String> phone = new HashMap<>();
    private final List<String> cmds = new ArrayList<>();
    private boolean shellFails, shellGone;
    private String gameModes = "";
    private String noise = "";
    private Application app;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        Backend.io = Runnable::run;
        SettingsBackend.shell = (c, cmd) -> run(cmd);
        phone.put("peak_refresh_rate", "120.0");
        install(GAME);
    }

    @After public void tearDown() {
        Backend.io = io;
        SettingsBackend.shell = shell;
    }

    private void install(String pkg) {
        PackageInfo p = new PackageInfo();
        p.packageName = pkg;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = pkg;
        p.applicationInfo.category = ApplicationInfo.CATEGORY_GAME;
        Shadows.shadowOf(app.getPackageManager()).installPackage(p);
    }

    /** A tiny "settings" command. */
    private Shell.Result run(String all) {
        cmds.add(all);
        if (shellGone) return new Shell.Result(-3, "gone");
        if (shellFails) return new Shell.Result(1, "denied");
        if (all.startsWith("settings get")) return new Shell.Result(0, noise + phone.getOrDefault(all.split(" ")[3], "null") + "\n");
        if (all.startsWith("cmd game list-modes")) return new Shell.Result(0, gameModes);
        StringBuilder out = new StringBuilder();
        for (String cmd : all.split(" && ")) {
            String[] w = cmd.split(" ");
            if (!w[0].equals("settings")) continue;
            if (w[1].equals("get")) out.append(phone.getOrDefault(w[3], "null")).append('\n');
            else if (w[1].equals("put")) phone.put(w[3], w[4]);
            else if (w[1].equals("delete")) phone.remove(w[3]);
            else fail(cmd);
        }
        return new Shell.Result(0, out.toString());
    }

    @Test public void eachBrandGetsItsMethod() {
        assertSame(Backend.OPLUS, Backend.pick("oneplus", "oneplus", true, false));
        assertSame(Backend.OPLUS, Backend.pick("realme", "realme", true, false));
        assertSame(Backend.VIVO, Backend.pick("vivo", "iqoo", false, true));
        assertSame("no rms: Android's settings", Backend.ANDROID, Backend.pick("vivo", "vivo", false, false));
        assertSame(Backend.SAMSUNG, Backend.pick("samsung", "samsung", false, false));
        for (String b : new String[]{"google", "nothing", "motorola", "honor", "huawei", "tecno", "infinix"}) {
            assertSame(b, Backend.ANDROID, Backend.pick(b, b, false, false));
        }
        assertNull(Backend.pick("xiaomi", "redmi", false, false));
        assertNull("another maker's service called rms", Backend.pick("acme", "acme", false, true));
    }

    @Test public void everyShippedBrandWorksInReleaseBuilds() {
        for (Backend b : new Backend[]{Backend.OPLUS, Backend.SAMSUNG, Backend.VIVO, Backend.ANDROID}) assertTrue(b.id, Backend.allowed(b, false));
    }

    @Test public void powerKeeperWinsOnAnyBrand() {
        ShadowBuild.setManufacturer("google");
        assertSame("no Shizuku here", Backend.OVERLAY, Backend.get(app));
        install("com.miui.powerkeeper");
        assertSame(Backend.POWERKEEPER, Backend.get(app));
        assertNull(Backend.other(app));
    }

    @Test public void settingsComeBackExactly() {
        SettingsBackend b = (SettingsBackend) Backend.ANDROID;
        assertNull(b.pin(app, GAME, 120));
        assertEquals("120.0", phone.get("min_refresh_rate"));
        assertTrue(b.dirty(app));
        assertNull(b.pin(app, GAME, 90));   // a second write must not store our own values as the phone's
        assertEquals("90.0", phone.get("peak_refresh_rate"));
        assertTrue(b.unpin(app));
        assertEquals("120.0", phone.get("peak_refresh_rate"));
        assertFalse("was not set before", phone.containsKey("min_refresh_rate"));
        assertFalse(b.dirty(app));
    }

    @Test public void nothingIsWrittenWhenSettingsCannotBeRead() {
        shellFails = true;
        assertNotNull(((SettingsBackend) Backend.ANDROID).pin(app, GAME, 120));
        for (String cmd : cmds) assertFalse(cmd, cmd.contains("settings put"));
        shellFails = false;
        phone.put("peak_refresh_rate", "1;reboot");
        assertNotNull(((SettingsBackend) Backend.ANDROID).pin(app, GAME, 120));
        assertTrue(((FollowBackend) Backend.ANDROID).unpin(app));
        for (String cmd : cmds) assertFalse(cmd, cmd.contains("settings put"));
        assertFalse(((FollowBackend) Backend.ANDROID).dirty(app));
    }

    /** Android's 60 FPS limit on games is lifted even when the screen settings can't be read, and put back. */
    @Test @Config(sdk = 35) public void theGameLimitDoesNotDependOnTheSettings() {
        SettingsBackend b = (SettingsBackend) Backend.ANDROID;
        String free = "com.dts.freefireth";
        GameCaps.init(app);
        SettingsBackend.shell = (c, cmd) -> {
            cmds.add(cmd);
            return cmd.startsWith("cmd game") ? new Shell.Result(0, "") : new Shell.Result(1, "denied");
        };
        assertEquals("could not read peak_refresh_rate (1): denied", b.pin(app, free, 120));
        assertTrue("the user's own mode is asked for first", cmds.get(0).startsWith("cmd game list-modes " + free));
        assertEquals("cmd game set --fps 120 " + free, cmds.get(1));
        assertEquals(free + " raised to 120", b.gameLimit(app));
        assertTrue("the limit still has to be put back", b.dirty(app));
        cmds.clear();
        assertTrue(b.unpin(app));
        assertEquals("settings it never saved are left alone", 1, cmds.size());
        assertTrue(cmds.get(0).startsWith("cmd game set --fps 0 " + free));
        assertFalse(b.dirty(app));
    }

    @Test @Config(sdk = 35) public void aRefusedGameLimitIsInTheReport() {
        SettingsBackend b = (SettingsBackend) Backend.ANDROID;
        GameCaps.init(app);
        SettingsBackend.shell = (c, cmd) -> cmd.startsWith("cmd game") ? new Shell.Result(255, "not of game type") : run(cmd);
        assertNull("the screen settings still went through", b.pin(app, "com.dts.freefireth", 120));
        assertEquals("com.dts.freefireth refused (255): not of game type", b.gameLimit(app));
        assertTrue(b.unpin(app));
    }

    @Test public void anExtraLineFromTheRomDoesNotStopIt() {
        noise = "WARNING: linker: something\n";
        assertNull(((SettingsBackend) Backend.ANDROID).pin(app, GAME, 120));
        assertTrue(((SettingsBackend) Backend.ANDROID).unpin(app));
        assertEquals("120.0", phone.get("peak_refresh_rate"));
    }

    @Test public void theReasonIsNamed() {
        shellFails = true;
        assertEquals("could not read peak_refresh_rate (1): denied", ((SettingsBackend) Backend.ANDROID).pin(app, GAME, 120));
    }

    @Test public void aRefusedRateIsAskedForAgain() {
        int[] tries = {0};
        FollowBackend b = new FollowBackend("test", "Test") {
            @Override String pin(Context c, String pkg, int hz) { return ++tries[0] == 1 ? "not yet" : null; }
            @Override boolean unpin(Context c) { return true; }
            @Override boolean dirty(Context c) { return false; }
        };
        b.apply(app, Collections.singletonMap(GAME, 120), false);
        b.follow(app, GAME);
        assertEquals("not yet", FpsApplier.sendRefusal(app));
        b.follow(app, GAME);
        assertNull(FpsApplier.sendRefusal(app));
        b.follow(app, GAME);
        assertEquals("once it is on, it is not sent again", 2, tries[0]);
    }

    @Test public void reportsNeverCarryThePhonesPersonalName() {
        android.provider.Settings.Global.putString(app.getContentResolver(), "device_name", "Alex's phone");
        ShadowBuild.setManufacturer("samsung");
        ShadowBuild.setModel("SM-A165M");
        String r = FpsApplier.deviceReport(app);
        assertFalse(r, r.contains("Alex"));
        assertTrue(r, r.contains("samsung SM-A165M") && r.contains("still needs Shizuku"));
    }

    @Test public void failedRestoreIsKeptForLater() {
        SettingsBackend b = (SettingsBackend) Backend.ANDROID;
        b.pin(app, GAME, 120);
        shellFails = true;
        assertFalse(b.unpin(app));
        assertTrue(b.dirty(app));
        shellFails = false;
        assertTrue(b.unpin(app));
        assertEquals("120.0", phone.get("peak_refresh_rate"));
    }

    @Test public void samsungLeavesStandardModeAndReturnsToIt() {
        SettingsBackend b = (SettingsBackend) Backend.SAMSUNG;
        phone.put("refresh_rate_mode", "0");
        assertNull(b.pin(app, GAME, 120));
        assertEquals("1", phone.get("refresh_rate_mode"));
        assertTrue(b.unpin(app));
        assertEquals("0", phone.get("refresh_rate_mode"));
    }

    private static String last(List<String> l) { return l.get(l.size() - 1); }

    /** What Android 15 and 16 print for "cmd game list-modes" and "list-configs". */
    private static String modes(String mode, String fps) {
        return GAME + " current mode: " + mode + ", available game modes: [standard,performance,battery,custom]\n" + GAME
            + " interventions: \n[Name:" + GAME + " Modes: {2=[Game Mode:2,Scaling:-1.0,Use Angle:false,Fps:30,Loading Boost Duration:-1], "
            + "4=[Game Mode:4,Scaling:-1.0,Use Angle:false,Fps:" + fps + ",Loading Boost Duration:-1]}]\n";
    }

    @Test public void theUsersGameModeComesBack() {
        SettingsBackend b = (SettingsBackend) Backend.ANDROID;
        gameModes = modes("performance", "45");
        b.pin(app, GAME, 120);
        gameModes = modes("custom", "120");   // now it is ours, and must not be stored as the user's
        b.pin(app, GAME, 120);
        b.unpin(app);
        assertTrue(cmds.contains("cmd game set --fps 45 " + GAME + "; cmd game mode performance " + GAME));
        gameModes = "";
        cmds.clear();
        b.pin(app, GAME, 120);
        b.unpin(app);
        assertTrue("nothing readable: standard, as before", cmds.contains("cmd game set --fps 0 " + GAME + "; cmd game mode standard " + GAME));
    }

    @Test public void aGameModeIsNotForgottenWhileTheShellIsGone() {
        SettingsBackend b = (SettingsBackend) Backend.ANDROID;
        gameModes = modes("battery", "");
        b.pin(app, GAME, 120);
        shellGone = true;
        assertFalse(b.unpin(app));
        shellGone = false;
        cmds.clear();
        assertTrue(b.unpin(app));
        assertEquals("cmd game set --fps 0 " + GAME + "; cmd game mode battery " + GAME, cmds.get(0));
    }

    /** After a reboot only the service runs, so no screen has set the shell up. */
    @Test public void theShellSetsItselfUp() {
        org.robolectric.util.ReflectionHelpers.setStaticField(Shell.class, "hooked", false);
        org.robolectric.util.ReflectionHelpers.setStaticField(Shell.class, "args", null);
        Shell.execSync(app, "id");
        assertNotNull(org.robolectric.util.ReflectionHelpers.getStaticField(Shell.class, "args"));
    }

    @Test public void theBeatDoesNotEndATestButEndTestDoes() {
        Recorder r = new Recorder();
        String self = app.getPackageName();
        r.apply(app, Collections.singletonMap(self, 120), true);
        r.apply(app, Collections.singletonMap(GAME, 90), false);   // the 15 s beat
        assertEquals(Collections.singletonList(self + "=120"), r.log);
        r.endTest(app);
        assertEquals("back", last(r.log));
        r.follow(app, GAME);
        assertEquals("the selection sent during the test counts", GAME + "=90", last(r.log));
        r.endTest(app);
        assertEquals("only a test can be ended", GAME + "=90", last(r.log));
    }

    /** ColorOS takes a rate per app, so its background beat would take back the one Hyper120 tests with. */
    @Test public void theBeatDoesNotEndATestOnColorOs() {
        List<String> votes = new ArrayList<>();
        android.os.Binder phone = new android.os.Binder() {
            @Override protected boolean onTransact(int code, Parcel d, Parcel r, int flags) {
                d.enforceInterface("com.oplus.screenmode.IOplusScreenMode");
                votes.add(d.readString() + "=" + d.readInt());
                r.writeNoException();
                r.writeInt(1);
                return true;
            }
        };
        org.robolectric.shadows.ShadowServiceManager.addBinderService(OplusBackend.SERVICE, android.os.IInterface.class, () -> phone);
        Map<String, Object> services = org.robolectric.util.ReflectionHelpers.getStaticField(org.robolectric.shadows.ShadowServiceManager.class, "binderServices");
        org.robolectric.util.ReflectionHelpers.setField(services.get(OplusBackend.SERVICE), "cachedBinder", phone);
        String self = app.getPackageName();
        OplusBackend b = new OplusBackend();
        b.apply(app, Collections.singletonMap(self, 120), true);
        assertEquals(self + "=3", last(votes));
        b.apply(app, Collections.singletonMap(GAME, 90), false);
        assertEquals("the game is asked for", GAME + "=1", last(votes));
        assertFalse("nothing taken back", votes.subList(votes.indexOf(self + "=3"), votes.size()).contains(self + "=0"));
        b.endTest(app);
        assertEquals("the end of the test does", self + "=0", last(votes));
        int n = votes.size();
        b.endTest(app);
        assertEquals(n, votes.size());
    }

    private static final class Recorder extends FollowBackend {
        final List<String> log = new ArrayList<>();
        boolean dirty;
        Recorder() { super("test", "Test"); }
        @Override String pin(Context c, String pkg, int hz) { log.add(pkg + "=" + hz); dirty = true; return null; }
        @Override boolean unpin(Context c) { log.add("back"); dirty = false; return true; }
        @Override boolean dirty(Context c) { return dirty; }
    }

    @Test public void rateFollowsTheGameInFront() {
        Recorder r = new Recorder();
        r.apply(app, Collections.singletonMap(GAME, 120), false);
        r.follow(app, "launcher");
        assertTrue(r.log.isEmpty());
        r.follow(app, GAME);
        r.follow(app, GAME);
        assertEquals("sent once, not on every tick", Collections.singletonList(GAME + "=120"), r.log);
        r.follow(app, "launcher");
        assertEquals("back", r.log.get(1));
        r.follow(app, "launcher");
        assertEquals(2, r.log.size());
    }

    @Test public void selfTestHoldsUntilTheAppIsLeft() {
        Recorder r = new Recorder();
        String self = app.getPackageName();
        r.apply(app, Collections.singletonMap(self, 90), true);
        r.follow(app, self);
        assertEquals(Collections.singletonList(self + "=90"), r.log);
        r.follow(app, "launcher");
        assertEquals("back", r.log.get(1));
    }

    @Test public void leftoverFromAnEarlierRunIsCleanedUp() {
        Recorder r = new Recorder();
        r.dirty = true;
        r.release(app);
        assertEquals(Collections.singletonList("back"), r.log);
    }

    @Test public void vivoVoteHasTheLayoutTheServiceReads() {
        Parcel p = Parcel.obtain();
        VivoBackend.writeVote(p, 7, 144);
        p.setDataPosition(0);
        assertEquals(7, p.readLong());
        assertEquals("FixRate", p.readString());
        assertEquals("Hyper120", p.readString());
        int[] want = {-1, 0, 144, 0, 0, 0, 100, 0, 0, 0, 14, 0, 0};
        for (int w : want) assertEquals(w, p.readInt());
        assertEquals(0, p.dataAvail());
        p.recycle();
    }

    private static android.view.Display.Mode mode(int id, int w, int h, float hz) {
        return org.robolectric.util.ReflectionHelpers.callConstructor(android.view.Display.Mode.class,
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class, id),
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class, w),
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class, h),
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(float.class, hz));
    }

    @Test public void overlayAsksAndLeavesNothingBehind() {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        android.view.WindowManager.LayoutParams lp = OverlayBackend.params(120, 3);
        assertEquals(3, lp.preferredDisplayModeId);
        assertTrue("never takes a touch", (lp.flags & android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0);
        android.view.Display d = app.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0);
        int w = d.getMode().getPhysicalWidth(), h = d.getMode().getPhysicalHeight();
        org.robolectric.shadows.ShadowDisplayManager.setSupportedModes(0,
            mode(1, w, h, 60f),
            mode(2, w, h, 120f),
            mode(3, w * 2, h * 2, 144f));
        assertEquals(2, OverlayBackend.modeFor(app, 120));
        assertEquals("only at another resolution", 0, OverlayBackend.modeFor(app, 144));
        assertNull(Backend.OVERLAY.pin(app, GAME, 120));
        assertTrue(Backend.OVERLAY.shown());
        assertTrue(Backend.OVERLAY.unpin(app));
        assertFalse(Backend.OVERLAY.shown());
        assertNotNull("a rate the screen doesn't have", Backend.OVERLAY.pin(app, GAME, 999));
        assertFalse(Backend.OVERLAY.shown());
    }

    @Test public void refusedRequestNeverCountsAsAPassAndIsNotSticky() {
        ShadowBuild.setManufacturer("INFINIX");
        ShadowBuild.setBrand("Infinix");
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false);
        java.util.Set<String> self = Collections.singleton(app.getPackageName());
        FpsApplier.applyTargetFps(app, self, 60);
        assertTrue(Backend.blocked(app));
        assertTrue(Backend.refused(app));
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        assertFalse("allowed now, so the check may run again", Backend.blocked(app));
        sixtyHzScreen();
        FpsApplier.applyTargetFps(app, self, 60);
        assertNull(FpsApplier.sendRefusal(app));
        assertFalse(Backend.refused(app));
        assertTrue(Backend.OVERLAY.shown());
        Backend.OVERLAY.release(app);
        assertFalse(Backend.OVERLAY.shown());
    }

    private void sixtyHzScreen() {
        android.view.Display.Mode m = app.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(0).getMode();
        org.robolectric.shadows.ShadowDisplayManager.setSupportedModes(0, mode(1, m.getPhysicalWidth(), m.getPhysicalHeight(), 60f));
    }

    /** An iQOO Pad Ultra ran at its own 165 Hz while 90 was asked for, and the check called that a pass. */
    @Test public void fasterThanAskedIsNotOurDoing() {
        ShadowBuild.setManufacturer("google");
        ShadowBuild.setBrand("google");
        assertTrue(Backend.ignored(app, 90, 165f));
        assertTrue(Backend.ignored(app, 60, 120f));
        assertFalse(Backend.ignored(app, 120, 120.00001f));
        assertFalse(Backend.ignored(app, 144, 144.00002f));
        assertFalse("too low is another verdict", Backend.ignored(app, 120, 60f));
        install("com.miui.powerkeeper");
        assertFalse("the window asks for the rate itself there", Backend.ignored(app, 90, 120f));
    }

    /** Xiaomi must work exactly as before the other brands were added. */
    @Test public void xiaomiPathIsUntouched() {
        install("com.miui.powerkeeper");
        String game = "com.example.xiaomigame";   // request history is shared between tests
        install(game);
        ShadowBuild.setManufacturer("Xiaomi");
        ShadowBuild.setBrand("Redmi");
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
        assertNull(Backend.other(app));
        assertFalse(Backend.blocked(app));
        assertFalse(Backend.refused(app));
        for (int hz : new int[]{0, 60, 90, 120, 144}) assertEquals(hz, Backend.windowRate(app, hz));
        int before = Shadows.shadowOf(app).getBroadcastIntents().size();
        FpsApplier.ApplyResult r = FpsApplier.applyTargetFps(app, Collections.singleton(game), 120);
        assertTrue(r.powerKeeperFound);
        assertEquals(1, r.count);
        List<android.content.Intent> sent = Shadows.shadowOf(app).getBroadcastIntents();
        assertEquals(before + 1, sent.size());
        android.content.Intent i = sent.get(before);
        assertEquals("com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE", i.getAction());
        assertEquals("com.miui.powerkeeper", i.getPackage());
        assertEquals(game, i.getStringExtra("override_pkg_name"));
        assertTrue(i.getIntExtra("override_freshrate", 0) > 0);
        assertTrue("no shell command", cmds.isEmpty());
        assertFalse("no overlay", Backend.OVERLAY.shown());
        assertFalse(FpsApplier.deviceReport(app).contains("Method:"));
        FpsApplier.applyTargetFps(app, Collections.singleton(app.getPackageName()), 90);
        FpsApplier.endTest(app);
        i = Shadows.shadowOf(app).getBroadcastIntents().get(Shadows.shadowOf(app).getBroadcastIntents().size() - 1);
        assertEquals("a test must not leave its rate on our own screens", app.getPackageName(), i.getStringExtra("override_pkg_name"));
        assertEquals(FpsApplier.getEffectiveTargetFps(app), i.getIntExtra("override_freshrate", 0));
    }

    @Test public void oplusRateNumbers() {
        int[][] ids = {{60, 2}, {90, 1}, {120, 3}, {144, 4}, {165, 7}, {185, 8}, {100, -1}};
        for (int[] i : ids) assertEquals(i[1], OplusBackend.rateId(i[0]));
    }

    @Test public void missingStepsAreReportedNotHidden() {
        ShadowBuild.setManufacturer("google");
        assertEquals(Backend.NEED_OVERLAY, Backend.get(app).need(app));
        FpsApplier.ApplyResult r = FpsApplier.applyTargetFps(app, Collections.singleton(GAME), 120);
        assertTrue(r.refused);
        assertNull("nothing was asked, so nothing counts as sent", FpsApplier.lastRequest(app, GAME));
        assertTrue(cmds.isEmpty());
    }
}
