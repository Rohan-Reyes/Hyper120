package com.custom.game120hz;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RenderNode;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;
import org.robolectric.util.ReflectionHelpers;

/** What HyperOS / MIUI builds can refuse: settings screens, the override broadcast, shaders, service starts. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class RomGuardTest {
    private final String lensAgsl = Glass.LENS_AGSL, barAgsl = Glass.BAR_AGSL;
    private Application app;
    private ActivityController<HomeActivity> c;

    @Before public void setUp() {
        app = RuntimeEnvironment.getApplication();
        FpsApplier.setOnboarded(app);
    }

    @After public void close() {
        Glass.LENS_AGSL = lensAgsl;
        Glass.BAR_AGSL = barAgsl;
        ReflectionHelpers.setStaticField(Glass.class, "lensBroken", false);
        if (c != null) c.pause().stop().destroy();
    }

    private HomeActivity home() {
        c = Robolectric.buildActivity(HomeActivity.class, new Intent()).setup();
        settle();
        return c.get();
    }

    private static void settle() { ShadowLooper.idleMainLooper(1500, java.util.concurrent.TimeUnit.MILLISECONDS); }

    // ---------------------------------------------------------------- settings screens

    /** A ROM that only lets some screens open. */
    public static class Picky extends Activity {
        RuntimeException refusal;
        boolean appInfoToo;
        final List<String> opened = new ArrayList<>();

        @Override public void startActivity(Intent i) {
            if (appInfoToo || !Settings.ACTION_APPLICATION_DETAILS_SETTINGS.equals(i.getAction())) throw refusal;
            opened.add(i.getAction());
        }
    }

    private static Picky picky(RuntimeException refusal) {
        Picky p = Robolectric.buildActivity(Picky.class).create().get();
        p.refusal = refusal;
        return p;
    }

    private static void openEveryScreen(Activity a) {
        UiHelper.openAutostart(a);
        UiHelper.openDisplaySettings(a);
        UiHelper.openAppInfo(a);
        UiHelper.requestBatteryExemption(a);
        Hyper120Widget.openMiuiPermissions(a);
        UiHelper.openSettings(a, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
    }

    @Test public void missingSettingsScreenOpensAppInfo() {
        Picky p = picky(new ActivityNotFoundException("gone"));
        openEveryScreen(p);
        assertEquals(6, p.opened.size());
    }

    @Test public void guardedSettingsScreenOpensAppInfo() {
        Picky p = picky(new SecurityException("not exported"));
        openEveryScreen(p);
        assertEquals(6, p.opened.size());
    }

    @Test public void nothingOpensEndsInAToast() {
        Picky p = picky(new SecurityException("locked down"));
        p.appInfoToo = true;
        openEveryScreen(p);
        assertEquals(p.getString(R.string.hidden_blocked), ShadowToast.getTextOfLatestToast());
    }

    // ---------------------------------------------------------------- override broadcast

    private ContextWrapper refusingContext() {
        return new ContextWrapper(app) {
            @Override public void sendBroadcast(Intent i) { throw new SecurityException("PowerKeeper guarded"); }
            @Override public android.content.ComponentName startForegroundService(Intent i) {
                throw new IllegalStateException("startForegroundService not allowed");
            }
        };
    }

    private static boolean shows(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (shows(g.getChildAt(i), text)) return true;
        }
        return false;
    }

    @Test public void refusedBroadcastShowsTroubleshootingUntilOneGoesThrough() {
        PackageInfo pk = new PackageInfo();
        pk.packageName = "com.miui.powerkeeper";
        shadowOf(app.getPackageManager()).installPackage(pk);
        HomeActivity h = home();
        View health = ReflectionHelpers.getField(h, "healthSlot");
        String title = h.getString(R.string.health_refused_title);
        assertFalse(shows(health, title));

        FpsApplier.ApplyResult res = FpsApplier.apply120Hz(refusingContext(), Collections.singleton(app.getPackageName()));
        assertTrue(res.refused);
        assertEquals(0, res.count);
        ReflectionHelpers.callInstanceMethod(h, "updateHealth");
        assertTrue(shows(health, title));
        assertTrue(shows(health, h.getString(R.string.health_open_turbo)));
        assertTrue(shows(health, h.getString(R.string.health_autostart)));
        assertTrue(shows(health, h.getString(R.string.health_fix_battery)));

        FpsApplier.apply120Hz(app, Collections.singleton(app.getPackageName()));
        ReflectionHelpers.callInstanceMethod(h, "updateHealth");
        assertNull(FpsApplier.sendRefusal(app));
        assertFalse(shows(health, title));
    }

    // ---------------------------------------------------------------- service starts

    @Test public void refusedStartsFromBootAndWidgetDoNotCrash() {
        FpsApplier.setAutoEnabled(app, true);
        new BootReceiver().onReceive(refusingContext(), new Intent(Intent.ACTION_BOOT_COMPLETED));
        assertTrue(FpsApplier.isServiceBlocked(app));
        new WidgetActionReceiver().onReceive(refusingContext(), new Intent("com.custom.game120hz.widget.NEXT_RATE"));
        assertFalse(Auto120Service.start(refusingContext()));
    }

    @Test public void refusedForegroundStopsTheServiceAndTheNextOpenRestartsIt() {
        ServiceController<Auto120Service> s = Robolectric.buildService(Auto120Service.class);
        shadowOf(s.get()).setThrowInStartForeground(new SecurityException("no"));
        s.create().startCommand(0, 1);
        assertTrue(shadowOf(s.get()).isStoppedBySelf());
        assertTrue(FpsApplier.isServiceBlocked(app));
        s.destroy();

        FpsApplier.setAutoEnabled(app, true);
        home();
        while (shadowOf(app).getNextStartedService() != null) { }
        c.pause().resume();
        Intent started = shadowOf(app).getNextStartedService();
        assertNotNull(started);
        assertEquals(Auto120Service.class.getName(), started.getComponent().getClassName());
    }

    // ---------------------------------------------------------------- blur

    /** Claims to be hardware accelerated so the lens path runs on a test bitmap. */
    private static final class FakeGpuCanvas extends Canvas {
        FakeGpuCanvas(Bitmap b) { super(b); }
        @Override public boolean isHardwareAccelerated() { return true; }
        @Override public void drawRenderNode(RenderNode n) { }
    }

    private static Bitmap bitmap(View v) {
        return Bitmap.createBitmap(Math.max(1, v.getWidth()), Math.max(1, v.getHeight()), Bitmap.Config.ARGB_8888);
    }

    private static Glass.Surface surfaceOn(View host) {
        Glass.Surface s = Glass.surface(3f, 20f);
        s.setCallback(host);
        s.setBounds(0, 0, 300, 150);
        return s;
    }

    @Test public void glassAndNavBarDrawInSoftware() {
        HomeActivity h = home();
        View nav = ReflectionHelpers.getField(h, "nav");
        assertTrue(nav.getWidth() > 0);
        nav.draw(new Canvas(bitmap(nav)));
        surfaceOn(nav).draw(new Canvas(bitmap(nav)));
        View root = h.getWindow().getDecorView();
        root.draw(new Canvas(bitmap(root)));
        assertTrue(Glass.lensSupported());   // a software canvas is not a shader failure
    }

    @Test public void brokenTileShaderFallsBackToFrost() {
        HomeActivity h = home();
        View nav = ReflectionHelpers.getField(h, "nav");
        Glass.LENS_AGSL = "not a shader";
        surfaceOn(nav).draw(new FakeGpuCanvas(bitmap(nav)));
        assertFalse(Glass.lensSupported());
        surfaceOn(nav).draw(new FakeGpuCanvas(bitmap(nav)));
    }

    /** Only the bar's own drawing: its children would insist on a real GPU canvas. */
    private static void paint(View nav) {
        ReflectionHelpers.callInstanceMethod(nav, "onDraw",
            ReflectionHelpers.ClassParameter.from(Canvas.class, new FakeGpuCanvas(bitmap(nav))));
    }

    @Test public void brokenNavShaderFallsBackToFrost() {
        HomeActivity h = home();
        View nav = ReflectionHelpers.getField(h, "nav");
        Glass.BAR_AGSL = "not a shader";
        paint(nav);
        assertFalse(Glass.lensSupported());
        paint(nav);
    }

    // ---------------------------------------------------------------- newly installed games

    /** A game installed while the background service runs joins the override at once, even if it is not labelled a game. */
    @Test public void newGameIsPickedUpWhileRunning() {
        ServiceController<Auto120Service> svc = Robolectric.buildService(Auto120Service.class).create();
        String game = "com.dts.freefireth", other = "com.example.notes";
        for (String pkg : new String[]{game, other}) {
            PackageInfo i = new PackageInfo();
            i.packageName = pkg;
            i.applicationInfo = new android.content.pm.ApplicationInfo();
            i.applicationInfo.packageName = pkg;
            shadowOf(app.getPackageManager()).installPackage(i);
            android.content.ComponentName main = new android.content.ComponentName(pkg, pkg + ".Main");
            shadowOf(app.getPackageManager()).addActivityIfNotPresent(main);
            android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_MAIN);
            f.addCategory(Intent.CATEGORY_LAUNCHER);
            shadowOf(app.getPackageManager()).addIntentFilterForActivity(main, f);
            assertFalse(FpsApplier.loadPackages(app).contains(pkg));
            app.sendBroadcast(new Intent(Intent.ACTION_PACKAGE_ADDED, android.net.Uri.parse("package:" + pkg)));
            ShadowLooper.shadowMainLooper().idle();
        }
        assertTrue(FpsApplier.loadPackages(app).contains(game));
        assertFalse(FpsApplier.loadPackages(app).contains(other));
        svc.destroy();
    }

    /** Free Fire says on its row and its page that it may stay at 60; other games do not. */
    @Test public void limitedGameCarriesItsDisclaimer() throws Exception {
        HomeActivity h = home();
        String note = h.getString(R.string.game_limited_note);
        assertTrue(GameCaps.get("com.dts.freefireth").limited);
        assertFalse(GameCaps.get("com.mobile.legends").limited);
        Class<?> entry = Class.forName("com.custom.game120hz.HomeActivity$AppEntry");
        java.lang.reflect.Constructor<?> make = entry.getDeclaredConstructors()[0];
        make.setAccessible(true);
        for (String pkg : new String[]{"com.mobile.legends", "com.dts.freefireth"}) {
            boolean limited = pkg.contains("freefire");
            Object e = make.newInstance("Game", pkg, new android.graphics.drawable.ColorDrawable(0), true, false);
            TextView sub = new TextView(h);
            ReflectionHelpers.setField(e, "sub", sub);
            ReflectionHelpers.callInstanceMethod(h, "bindSub", ReflectionHelpers.ClassParameter.from((Class) entry, e));
            assertEquals(limited, sub.getText().toString().startsWith(h.getString(R.string.tag_limited)));
            ReflectionHelpers.callInstanceMethod(h, "showGameSheet", ReflectionHelpers.ClassParameter.from((Class) entry, e));
            settle();
            assertEquals(limited, shows(h.getWindow().getDecorView(), note));
            ReflectionHelpers.callInstanceMethod(h, "showGameCheck", ReflectionHelpers.ClassParameter.from((Class) entry, e));
            settle();
        }
    }

    /** A button added without a height is still a full-size touch target. */
    @Test public void buttonsAreNeverSquashed() {
        HomeActivity h = home();
        TextView b = UiHelper.button(h, "Report", R.drawable.ui_flag, true, v -> { });
        b.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        assertTrue(b.getMeasuredHeight() >= UiHelper.dp(h, 48));
    }
}
