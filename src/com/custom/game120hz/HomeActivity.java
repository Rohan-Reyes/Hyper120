package com.custom.game120hz;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Hyper120 home: target refresh rate, background settings and the app picker. */
public class HomeActivity extends Activity implements Subpages.Owner {
    static final String EXTRA_TAB = "tab";
    static final int TAB_HOME = 0, TAB_FEATURES = 1, TAB_DEVICE = 2, TAB_ABOUT = 3;
    private static final String K_TIP_TURBO = "tip_turbo_dismissed";
    private static final int FILTER_ALL = 0;
    private static final int FILTER_SELECTED = 1;
    private static final int FILTER_GAMES = 2;

    private static class AppEntry {
        final String label;
        final String packageName;
        final Drawable icon;
        final boolean isGame;
        final boolean isSmartApp;
        View row;
        FrameLayout check;
        ImageView settings;
        TextView sub;

        AppEntry(String label, String packageName, Drawable icon, boolean isGame, boolean isSmartApp) {
            this.label = label;
            this.packageName = packageName;
            this.icon = icon;
            this.isGame = isGame;
            this.isSmartApp = isSmartApp;
        }
    }

    private final List<AppEntry> allApps = new ArrayList<>();
    private boolean appsLoading;
    private boolean appsLoadFailed;
    private Set<String> selectedPackages;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable resetBtnRunnable = this::resetApplyButton;
    private final Deque<String> logLines = new ArrayDeque<>();
    private final List<TextView> segments = new ArrayList<>();
    private GlassSegment rateSwitch;
    private final TextView[] filterChips = new TextView[3];

    private TextView statusChip;
    private TextView appCountText;
    private TextView hzNumber;
    private TextView applyBtn;
    private TextView lastApplied;
    private View appsSection, checkButton;
    private EditText appSearch;
    private int listPass;   // the running refreshList; older batches stop
    private TextView selectedCountText;
    private LinearLayout listCard;
    private TextView emptyText;
    private Switch autoSwitch;
    private LinearLayout healthSlot, bannerSlot, freeFireSlot;
    private TextView heroCaption;
    private int checkResultTarget;
    private int checkDisplayHz;
    private float checkMeasuredFps;
    private LinearLayout faqSlot;
    private ScrollView mainScroll;
    private LinearLayout checkBox;
    private OverrideCheck check;
    private LinearLayout bgRow;   // Home's "Background override"
    private boolean serviceWasKilled = false;
    private boolean batteryDismissed = false;
    private int filter = FILTER_ALL;
    private String query = "";
    private String themeKey;
    private TextView tierBadge;
    private final Runnable onPerks = () -> runOnUiThread(this::onPerksChanged);

    // v5 shell: four pages under a floating glass bar
    private FrameLayout pages;
    private final ScrollView[] pageViews = new ScrollView[4];
    private GlassNavBar nav;
    private Glass.Watch watch;
    private int currentTab = TAB_HOME;
    private DeviceTab deviceTab;
    private ToolsTab toolsTab;
    ToolsTab tools() { return toolsTab; }
    private AboutPage aboutPage;
    private Subpages.Host subpages;

    @Override public Subpages.Host subpageHost() { return subpages; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiHelper.setupDarkBars(this);
        themeKey = themeKey();
        Plus.init(this);
        selectedPackages = FpsApplier.loadPackages(this);
        FpsApplier.syncInstalledGamesAsync(this, this::onScanDone);
        GameCaps.init(this);
        Community.init(this);
        Phones.init(this);
        FaqData.init(this);
        // A stale heartbeat means HyperOS killed the background service while we were away. An app update stops it too.
        long beat = FpsApplier.lastServiceBeat(this);
        serviceWasKilled = FpsApplier.isAutoEnabled(this) && beat > 0
            && System.currentTimeMillis() - beat > 60_000L && beat > FpsApplier.updatedAt(this);

        Shell.init(this);
        if (savedInstanceState != null) filter = savedInstanceState.getInt("filter", FILTER_ALL);
        buildShell(savedInstanceState != null ? savedInstanceState.getInt(EXTRA_TAB, TAB_HOME)
            : getIntent().getIntExtra(EXTRA_TAB, TAB_HOME));
        if (savedInstanceState == null) Plus.openFrom(this, getIntent());

        if (savedInstanceState != null) appSearch.setText(savedInstanceState.getString("query", ""));

        updateSegments();
        updateStatusChip(FpsApplier.isSupported(this));
        applyNow(false, getString(R.string.log_started));
        syncServiceState(FpsApplier.isAutoEnabled(this));
        FpsApplier.recordAppActiveDay(this);
        FpsApplier.pingActiveUser(this);
        appsChanged();   // everything up to now is in the list loaded next
        loadInstalledAppsAsync();
        GameCaps.refreshAsync(this, this::rebindTags);
        Community.refreshAsync(this);
        Phones.refreshAsync(this);
        FaqData.refreshAsync(this, () -> fillFaq(false));
        Perks.addListener(onPerks);
    }

    // ---------------------------------------------------------------- v5 shell

    private void buildShell(int startTab) {
        // Draw behind the system bars so the glass bar floats over scrolling content on every Android version.
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(getWindow().getDecorView().getSystemUiVisibility()
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
        getWindow().setNavigationBarColor(0x00000000);
        if (android.os.Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);

        FrameLayout root = new FrameLayout(this);
        Glass.init(this);
        watch = new Glass.Watch(this);
        Glass.BACKDROP.refresh();
        root.setBackground(Glass.BACKDROP);
        getWindow().setBackgroundDrawable(null);   // the root covers every pixel: painting under it is wasted
        pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        subpages = new Subpages.Host(this, pages, () -> {
            syncBackCallback();
            closeKeyboard();
            if (nav != null) nav.expand();
        });

        nav = new GlassNavBar(this,
            new int[]{R.drawable.ui_home, R.drawable.ui_grid, R.drawable.ui_phone, R.drawable.ui_info},
            new String[]{getString(R.string.tab_home), getString(R.string.tab_features), getString(R.string.tab_device),
                getString(R.string.tab_about)});
        nav.setBackdrop(pages);
        subpages.onScroll = nav::onScroll;
        nav.setOnSelect(this::showTab);
        boolean material = UiHelper.MATERIAL;
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, dp(material ? 72 : 66), Gravity.BOTTOM);
        if (!material) {
            np.leftMargin = dp(14);
            np.rightMargin = dp(14);
            np.bottomMargin = dp(12);
        }
        root.addView(nav, np);
        if ((Glass.X & 2) != 0) nav.setVisibility(View.GONE);
        if ((Glass.X & 4) != 0) nav.setElevation(0);
        // Status-bar scrim: content scrolls under a soft fade instead of colliding with the clock/icons.
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{UiHelper.COL_BG, UiHelper.alpha(UiHelper.COL_BG, 0.85f), UiHelper.alpha(UiHelper.COL_BG, 0f)}));
        if ((Glass.X & 8) != 0) scrim.setVisibility(View.GONE);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, dp(40), Gravity.TOP));
        int[] last = {-1, -1};
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                top = insets.getInsets(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.displayCutout()).top;
                bottom = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            // Only on change: every layout request in here causes another inset pass.
            if (top != last[0] || bottom != last[1]) {
                last[0] = top;
                last[1] = bottom;
                scrim.getLayoutParams().height = top + dp(14);
                scrim.requestLayout();
                // gesture nav: sit just above the handle; 3-button nav: clear the buttons
                if (material) {
                    nav.getLayoutParams().height = dp(72) + bottom;
                    nav.setBottomInset(bottom);
                } else ((FrameLayout.LayoutParams) nav.getLayoutParams()).bottomMargin = bottom + dp(bottom > dp(30) ? 8 : 10);
                nav.requestLayout();
            }
            return insets;
        });
        setContentView(root);

        // Home is always built first: it owns the apply flow and health checks.
        ensurePage(TAB_HOME);
        currentTab = -1;
        showTab(startTab);
        nav.setSelected(currentTab, false);
    }

    private ScrollView ensurePage(int tab) {
        if (pageViews[tab] != null) return pageViews[tab];
        View content;
        switch (tab) {
            case TAB_HOME: content = buildHomePage(); break;
            case TAB_DEVICE: deviceTab = new DeviceTab(this); content = deviceTab.build(); break;
            case TAB_FEATURES: toolsTab = new ToolsTab(this); content = toolsTab.build(); break;
            default:
                aboutPage = new AboutPage(this, () -> TextUtils.join("\n", logLines));
                content = aboutPage.build();
        }
        // the free build lives on tips, so its coffee pill is on Features and Device too (About has its own row)
        if (!Plus.STORE && (tab == TAB_FEATURES || tab == TAB_DEVICE)) {
            ((LinearLayout) content).addView(buildCoffeeBanner());
            View teaser = tab == TAB_FEATURES ? Plus.teaser(this) : null;
            if (teaser != null) ((LinearLayout) content).addView(teaser);
        }
        ScrollView scroll = new PageScroll(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(content);
        if ((Glass.X & 32) != 0) content.setVisibility(View.INVISIBLE);
        // bottom padding clears the floating bar (66 dp + margins) plus the system nav inset
        UiHelper.applyNotchSafePadding(this, scroll, 16, 12, 66 + 12 + 28);
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> { nav.backdropChanged(); nav.onScroll(y - oy); Glass.Light.I.poke(); });
        scroll.setVisibility(View.GONE);
        pages.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        pageViews[tab] = scroll;
        return scroll;
    }

    /** Cross-fade with a short horizontal glide in the direction of travel. */
    void showTab(int tab) {
        if (tab < 0 || tab > TAB_ABOUT) tab = TAB_HOME;
        nav.expand();
        if (tab == currentTab) {   // re-tap: close subpages, else scroll to top
            if (!subpages.isEmpty()) { subpages.clear(); syncBackCallback(); return; }
            ScrollView sv = pageViews[tab];
            if (sv != null) sv.smoothScrollTo(0, 0);
            return;
        }
        closeKeyboard();
        int prev = currentTab;
        if (subpages != null) subpages.clear();
        ScrollView in = ensurePage(tab);
        subpages.setBase(in);
        ScrollView out = prev >= 0 ? pageViews[prev] : null;
        currentTab = tab;
        mainScroll = in;
        if (tab == TAB_HOME) updateHealth();   // another tab's apply may have been refused or gone through
        float dir = prev < 0 ? 0 : (tab > prev ? 1 : -1);
        if (out != null) {
            out.animate().cancel();
            out.animate().alpha(0f).translationX(-dir * dp(28)).setDuration(170).setInterpolator(Motion.EASE_IN_OUT)
                .withEndAction(() -> { out.setVisibility(View.GONE); out.setTranslationX(0); out.setAlpha(1f); }).start();
        }
        in.animate().cancel();
        in.setVisibility(View.VISIBLE);
        in.setAlpha(0f);
        in.setTranslationX(dir * dp(36));
        in.animate().alpha(1f).translationX(0).setStartDelay(out != null ? 60 : 0).setDuration(340)
            .setInterpolator(Motion.EASE_OUT)
            .setUpdateListener(an -> { nav.backdropChanged(); Glass.Light.I.poke(); }).start();
        in.bringToFront();
        if (nav != null && nav.selectedIndex() != tab) nav.setSelected(tab, true);
        if (deviceTab != null) deviceTab.setLive(tab == TAB_DEVICE);
        if (tab == TAB_FEATURES) toolsTab.bindOverlayCard();
        if (tab == TAB_ABOUT) aboutPage.refreshLog();
        syncBackCallback();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(EXTRA_TAB, currentTab);
        out.putInt("filter", filter);
        if (appSearch != null) out.putString("query", appSearch.getText().toString());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.hasExtra(EXTRA_TAB)) showTab(intent.getIntExtra(EXTRA_TAB, TAB_HOME));
        Plus.openFrom(this, intent);
    }

    /** Back from another tab returns Home (predictive-back callback on Android 13+, onBackPressed before). */
    private Object backCallback;

    private void syncBackCallback() {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        android.window.OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        boolean want = currentTab != TAB_HOME || (subpages != null && !subpages.isEmpty());
        if (want && backCallback == null) {
            android.window.OnBackInvokedCallback cb = () -> { if (!subpages.back()) showTab(TAB_HOME); };
            d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            backCallback = cb;
        } else if (!want && backCallback != null) {
            d.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
    }

    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {   // Android 12 and older
        if (Tour.back()) return;
        if (subpages != null && subpages.back()) return;
        if (currentTab != TAB_HOME) { showTab(TAB_HOME); return; }
        super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Plus.onActivityResult(this, requestCode, data.getData());
    }

    private View buildHomePage() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(buildHeader());
        healthSlot = new LinearLayout(this);
        healthSlot.setOrientation(LinearLayout.VERTICAL);
        content.addView(healthSlot);
        content.addView(buildHero());
        bannerSlot = new LinearLayout(this);
        bannerSlot.setOrientation(LinearLayout.VERTICAL);
        if (!Plus.STORE) content.addView(bannerSlot);   // tips are all that pays for this build: ask right under the main card
        freeFireSlot = new LinearLayout(this);
        freeFireSlot.setOrientation(LinearLayout.VERTICAL);
        content.addView(freeFireSlot);
        content.addView(buildSettings());
        if (Plus.STORE) content.addView(bannerSlot);
        refreshBanner();
        appsSection = buildAppsSection();
        content.addView(appsSection);
        Motion.stagger(content, 6);
        return content;
    }

    /** Leaving a page with a search field: its keyboard must not stay over the next one. */
    private void closeKeyboard() {
        View f = getCurrentFocus();
        if (!(f instanceof EditText)) return;
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(f.getWindowToken(), 0);
        f.clearFocus();
    }

    /** Shows the app list, which sits under the switches on Home. */
    void openApps() {
        if (currentTab != TAB_HOME || !subpages.isEmpty()) showTab(TAB_HOME);
        scrollTo(appsSection);
    }

    /** While searching, the section stays a screen tall so a short result list can't pull the page away. */
    private void holdAppsAtTop() {
        if (appsSection == null || mainScroll == null || appSearch == null) return;
        boolean searching = appSearch.hasFocus() || appSearch.length() > 0;
        appsSection.setMinimumHeight(searching
            ? mainScroll.getHeight() - mainScroll.getPaddingTop() - mainScroll.getPaddingBottom() : 0);
    }

    /** The overlay was switched on without "Display over other apps": ask about notifications on the way back. */
    private boolean askOnOverlayGrant;

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == UiHelper.REQ_NOTIFICATIONS) UiHelper.onNotificationResult(this, grantResults);
    }

    private void toggleOverlay(android.widget.CompoundButton b, boolean checked) {
        if (checked && !OverlayService.canDraw(this)) {
            b.setChecked(false);
            OverlayService.sp(this).edit().putBoolean(OverlayService.K_ON, true).apply();
            askOnOverlayGrant = true;   // a dialog now would be buried under the system screen
            Toast.makeText(this, getString(R.string.overlay_perm), Toast.LENGTH_LONG).show();
            UiHelper.openSettings(this, new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:" + getPackageName())));
            return;
        }
        GameWatcher.overlayChosen(this, checked);
        OverlayService.setOn(this, checked);
        if (checked) UiHelper.askNotifications(this);
        logSwitch(R.string.overlay_title_short, checked);
        b.postDelayed(this::refreshOverlayCard, 250);
    }

    private void refreshOverlayCard() {
        if (toolsTab != null) toolsTab.bindOverlayCard();
    }

    /** The overlay switch used on the Features tab. */
    Switch overlaySwitch() {
        Switch sw = UiHelper.styledSwitch(this);
        sw.setChecked(OverlayService.isOn(this) && OverlayService.canDraw(this));
        sw.setOnCheckedChangeListener((b, on) -> toggleOverlay(b, on));
        return sw;
    }

    private String themeKey() {
        return Plus.lookKey(this) + "/" + Theme.light(this) + "/" + Theme.material(this);
    }

    /** A purchase, restore or expiry landed: redraw the badge, and the screen if the look changed. */
    private void onPerksChanged() {
        if (isFinishing() || isDestroyed()) return;
        if (!themeKey().equals(themeKey)) { recreate(); return; }
        bindTierBadge();
        refreshBanner();
        Plus.celebrate(this);
    }

    private void refreshBanner() {
        if (bannerSlot == null) return;
        bannerSlot.removeAllViews();
        View b = Plus.banner(this);
        if (b != null) bannerSlot.addView(b);
    }

    private void bindTierBadge() {
        if (tierBadge != null) Plus.bindBadge(this, tierBadge);
    }

    /** Shows the setup guide until it is finished; reuses the open guide instead of stacking copies. */
    @Override
    protected void onPause() {
        Plus.pause(this);
        super.onPause();
        if (deviceTab != null) deviceTab.setLive(false);
        Glass.Light.I.stop();
        if (watch != null) watch.stop();
        CheckPage.onActivityPause(this);
        if (toolsTab != null) toolsTab.onPause();
        cancelApplyCheck();
    }

    /** Don't leave the window pinned to a rate or the button half-filled. */
    void cancelApplyCheck() {
        if (check == null) return;
        check.cancel();
        check = null;
        resetApplyButton();
    }

    private void ensureOnboarded() {
        if (!FpsApplier.isOnboarded(this)) {
            startActivity(new Intent(this, OnboardingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!themeKey().equals(themeKey)) { recreate(); return; }
        Plus.resume(this);
        Glass.Light.I.start(this);
        if (watch != null) watch.start();
        CheckPage.onActivityResume(this);   // live glass lighting follows device tilt while the app is visible
        if (toolsTab != null) toolsTab.onResume();
        reloadChangedApps();
        syncAutoSwitch();
        GamePages.refreshAccess(this);
        OverlayService.sync(this);   // starts it once "Display over other apps" was granted
        if (askOnOverlayGrant) {
            askOnOverlayGrant = false;
            if (OverlayService.isOn(this) && OverlayService.canDraw(this)) UiHelper.askNotifications(this);
        }
        if (FpsApplier.isServiceBlocked(this) && FpsApplier.isAutoEnabled(this)) syncServiceState(true);
        updateHealth();
        if (hzNumber != null) updateSegments();
        refreshOverlayCard();
        if (deviceTab != null) deviceTab.setLive(currentTab == TAB_DEVICE);
        ensureOnboarded();
        checkForUpdate();
        if (Tour.pending(this) && FpsApplier.isOnboarded(this)) nav.postDelayed(this::startTour, 450);
    }

    /** Where Android's list of installed and removed apps was last read. */
    private int packageSeq;

    /** True when an app was installed, updated or removed since the last call. */
    private boolean appsChanged() {
        android.content.pm.ChangedPackages p = getPackageManager().getChangedPackages(packageSeq);
        if (p == null) return false;
        packageSeq = p.getSequenceNumber();
        return true;
    }

    /** Back in the app: show what was installed meanwhile, and what the background ticked. */
    private void reloadChangedApps() {
        if (appsLoading || !appsChanged()) return;
        selectedPackages = FpsApplier.loadPackages(this);
        FpsApplier.syncInstalledGamesAsync(this, this::onScanDone);
        loadInstalledAppsAsync();
    }

    /** The tile, the widget and automations change the switch too, also from the shade over this screen. */
    private void syncAutoSwitch() {
        if (autoSwitch == null || autoSwitch.isChecked() == FpsApplier.isAutoEnabled(this)) return;
        autoSwitch.setOnCheckedChangeListener(null);
        autoSwitch.setChecked(FpsApplier.isAutoEnabled(this));
        autoSwitch.setOnCheckedChangeListener(onAutoSwitch);
        updateStatusChip(FpsApplier.isSupported(this));
        updateHealth();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) syncAutoSwitch();
    }

    private void startTour() {
        if (isFinishing() || isDestroyed() || !Tour.pending(this) || segments.isEmpty()) return;
        if (currentTab != TAB_HOME || !subpages.isEmpty()) showTab(TAB_HOME);
        nav.expand();
        Tour.show(this, pageViews[TAB_HOME],
            new Tour.Stop((View) segments.get(0).getParent(), R.string.tour_rate, R.string.tour_rate_body, 60),
            new Tour.Stop(appsSection, R.string.tour_games, R.string.tour_games_body, 250),
            new Tour.Stop(applyBtn, R.string.tour_apply, R.string.tour_apply_body, 70),
            new Tour.Stop(checkButton, R.string.tour_check, R.string.tour_check_body, 60),
            new Tour.Stop(nav, R.string.tour_more, R.string.tour_more_body, 80));
    }

    /** Re-tags rows after a newer game list was downloaded. */
    private void rebindTags() {
        for (AppEntry e : allApps) if (e.sub != null) bindSub(e);
        appendLog(getString(R.string.log_games_updated, GameCaps.version()));
    }

    // ---------------------------------------------------------------- health

    private void updateHealth() {
        updateFreeFire();
        if (healthSlot == null) return;
        healthSlot.removeAllViews();
        if (Backend.other(this) != null) {   // always there, above any setup step: nobody should take this support for finished
            LinearLayout card = (LinearLayout) healthCard(R.string.brand_experimental_title, R.string.brand_experimental_body, null);
            card.removeViewAt(card.getChildCount() - 1);
            healthSlot.addView(card);
        }
        int sysRate = FpsApplier.getSystemRefreshSetting(this);
        int panelMax = FpsApplier.getMaxSupportedFps(this);
        if (!FpsApplier.isSupported(this)) {
            LinearLayout card = (LinearLayout) healthCard(R.string.health_unsupported_title, R.string.health_unsupported_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeAllViews();
            actions.addView(actionChip(getString(R.string.check_faq), UiHelper.COL_WARN, v -> openFaq()));
            healthSlot.addView(card);
        } else if (Backend.other(this) != null && brandCard(Backend.other(this))) {
            return;
        } else if (FpsApplier.sendRefusal(this) != null) {
            LinearLayout card = (LinearLayout) healthCard(R.string.health_refused_title, R.string.health_refused_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeViewAt(actions.getChildCount() - 1);   // no dismiss: it clears when a request goes through
            LinearLayout more = new LinearLayout(this);
            more.setPadding(dp(30), dp(8), 0, 0);
            more.addView(actionChip(getString(R.string.health_open_turbo), UiHelper.COL_WARN, v -> openGameTurbo()));
            card.addView(more);
            healthSlot.addView(card);
        } else if (FpsApplier.isBatterySaverOn(this)) {
            LinearLayout card = (LinearLayout) healthCard(R.string.health_saver_title, R.string.health_saver_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeAllViews();
            actions.addView(actionChip(getString(R.string.health_open_battery), UiHelper.COL_WARN,
                v -> UiHelper.openSettings(this, new Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS))));
            healthSlot.addView(card);
        } else if (FpsApplier.isSystemRefreshTooLow(this)) {
            LinearLayout card = (LinearLayout) healthCard(R.string.health_refresh_title, R.string.health_refresh_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeAllViews();
            actions.addView(actionChip(getString(R.string.health_open_display), UiHelper.COL_WARN,
                v -> UiHelper.openDisplaySettings(this)));
            TextView title = (TextView) ((LinearLayout) card.getChildAt(0)).getChildAt(1);
            title.setText(getString(R.string.health_refresh_title, sysRate));
            healthSlot.addView(card);
        } else if (Backend.other(this) == null && sysRate > 0 && sysRate < panelMax) {
            LinearLayout card = (LinearLayout) healthCard(R.string.health_below_max_title, R.string.health_below_max_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeAllViews();
            actions.addView(actionChip(getString(R.string.health_open_display), UiHelper.COL_WARN,
                v -> UiHelper.openDisplaySettings(this)));
            TextView title = (TextView) ((LinearLayout) card.getChildAt(0)).getChildAt(1);
            title.setText(getString(R.string.health_below_max_title, sysRate, panelMax));
            healthSlot.addView(card);
        } else if (!Plus.STORE && UpdateChecker.available(this) != null && !UpdateChecker.isSnoozed(this)) {
            healthSlot.addView(updateBanner(UpdateChecker.available(this)));
        } else if (serviceWasKilled) {
            healthSlot.addView(healthCard(R.string.health_killed_title, R.string.health_killed_body, () -> {
                serviceWasKilled = false;
                updateHealth();
            }));
        } else if (!batteryDismissed && FpsApplier.isAutoEnabled(this) && !UiHelper.isBatteryUnrestricted(this)) {
            healthSlot.addView(healthCard(R.string.health_battery_title, R.string.health_battery_body, () -> {
                batteryDismissed = true;
                updateHealth();
            }));
        } else if (Backend.other(this) == null && FpsApplier.getEffectiveTargetFps(this) > 90
            && !getSharedPreferences("hyper120_tips", MODE_PRIVATE).getBoolean(K_TIP_TURBO, false)) {
            // Game Turbo's Balanced mode caps many games at 90 FPS even when the override works.
            LinearLayout card = (LinearLayout) healthCard(R.string.health_turbo_title, R.string.health_turbo_body, null);
            LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
            actions.removeAllViews();
            actions.addView(actionChip(getString(R.string.health_open_turbo), UiHelper.COL_WARN, v -> openGameTurbo()));
            actions.addView(actionChip(getString(R.string.health_got_it), UiHelper.COL_MUTED, v -> {
                getSharedPreferences("hyper120_tips", MODE_PRIVATE).edit().putBoolean(K_TIP_TURBO, true).apply();
                updateHealth();
            }));
            healthSlot.addView(card);
        }
    }

    /** Free Fire picks which phones go above 60, so its players get a button to the page that explains it. */
    private void updateFreeFire() {
        if (freeFireSlot == null) return;
        boolean here = false;
        for (String pkg : new String[]{"com.dts.freefireth", "com.dts.freefiremax", "com.garena.game.ffi", "com.garena.ffvn"}) {
            try {
                getPackageManager().getPackageInfo(pkg, 0);
                here = true;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        if (here == freeFireSlot.getChildCount() > 0) return;
        freeFireSlot.removeAllViews();
        if (!here) return;
        LinearLayout card = UiHelper.card(this);
        card.setPadding(dp(14), dp(3), dp(14), dp(3));
        LinearLayout row = UiHelper.row(this, R.drawable.ui_gamepad, UiHelper.COL_WARN, getString(R.string.freefire_title), getString(R.string.freefire_sub),
            UiHelper.icon(this, R.drawable.ui_chevron, UiHelper.COL_DIM, 18), v -> UiHelper.openUrl(this, Plus.FREE_FIRE_URL));
        Motion.pressable(row, 0.98f);
        card.addView(row);
        freeFireSlot.addView(card);
    }

    /** Android 15 and later hold games at 60, and only Shizuku can lift that. */
    private boolean shizukuTip() {
        android.content.SharedPreferences tips = getSharedPreferences("hyper120_tips", MODE_PRIVATE);
        if (android.os.Build.VERSION.SDK_INT < 35 || tips.getBoolean("shizuku_games", false)) return false;
        LinearLayout card = (LinearLayout) healthCard(R.string.brand_tip_title, R.string.brand_tip_body, null);
        LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
        actions.removeAllViews();
        actions.addView(actionChip("Shizuku", UiHelper.COL_WARN, v -> {
            if (Shell.state(this) == Shell.NO_PERMISSION) Shell.requestPermission();
            else ToolsTab.showShizukuSetup(this);
        }));
        actions.addView(actionChip(getString(R.string.health_got_it), UiHelper.COL_MUTED, v -> {
            tips.edit().putBoolean("shizuku_games", true).apply();
            updateHealth();
        }));
        healthSlot.addView(card);
        return true;
    }

    /** What a phone without PowerKeeper still needs, or why it said no. False when all is well. */
    private boolean brandCard(Backend b) {
        int need = b.need(this);
        String refusal = FpsApplier.sendRefusal(this);
        if (need == Backend.NEED_NONE && refusal == null) return b == Backend.OVERLAY && shizukuTip();
        int body = need == Backend.NEED_OVERLAY ? R.string.brand_need_overlay : need == Backend.NEED_SHIZUKU ? R.string.brand_need_shizuku : need == Backend.NEED_FRONT_APP ? R.string.brand_need_front
            : need == Backend.NEED_BACKGROUND ? R.string.brand_need_background : R.string.brand_refused_body;
        LinearLayout card = (LinearLayout) healthCard(need == Backend.NEED_NONE ? R.string.health_refused_title : R.string.brand_need_title, body, null);
        LinearLayout actions = (LinearLayout) card.getChildAt(card.getChildCount() - 1);
        actions.removeAllViews();
        if (need == Backend.NEED_OVERLAY) {
            actions.addView(actionChip(getString(R.string.brand_allow), UiHelper.COL_WARN, v -> UiHelper.openSettings(this, OverlayBackend.permission(this))));
        } else if (need == Backend.NEED_SHIZUKU) {
            actions.addView(actionChip("Shizuku", UiHelper.COL_WARN, v -> {
                if (Shell.state(this) == Shell.NO_PERMISSION) Shell.requestPermission();
                else ToolsTab.showShizukuSetup(this);
            }));
        } else if (need == Backend.NEED_FRONT_APP) {
            actions.addView(actionChip(getString(R.string.auto_access), UiHelper.COL_WARN, v -> GamePages.needsForeground(this)));
        } else if (need == Backend.NEED_NONE) {
            actions.addView(actionChip(getString(R.string.check_faq), UiHelper.COL_WARN, v -> openFaq()));
        }
        healthSlot.addView(card);
        return true;
    }

    private void openGameTurbo() {
        for (Catalog.Setting st : Catalog.hiddenSettings(this)) {
            if ("gameturbo".equals(st.key) && Catalog.open(this, st)) return;
        }
        Toast.makeText(this, getString(R.string.hidden_blocked), Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------- updates

    private void checkForUpdate() {
        if (Plus.STORE) return;   // Google Play updates the Play build; no APK self-update prompts there
        UpdateChecker.checkAsync(this, () -> {
            if (isFinishing() || isDestroyed()) return;
            updateHealth();
            String v = UpdateChecker.available(this);
            // one-time sheet per version; never on top of the setup guide
            if (v != null && FpsApplier.isOnboarded(this) && UpdateChecker.shouldPrompt(this, v)) {
                UpdateChecker.markPrompted(this, v);
                // runs once the window is attached (the result can arrive before that on launch)
                getWindow().getDecorView().post(() -> {
                    if (!isFinishing() && !isDestroyed()) showUpdateSheet(v);
                });
            }
        });
    }

    private void openUpdate() {
        UiHelper.openUrl(this, UpdateChecker.downloadUrl(this));
        Toast.makeText(this, getString(R.string.upd_install_hint), Toast.LENGTH_LONG).show();
    }

    private View updateBanner(String v) {
        LinearLayout card = UiHelper.card(this);
        card.setBackground(UiHelper.glassTint(this, 24, UiHelper.COL_PRIMARY));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = UiHelper.icon(this, R.drawable.ui_refresh, UiHelper.COL_PRIMARY, 20);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(10);
        head.addView(ic);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(this, getString(R.string.upd_banner_title, v), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView sub = UiHelper.text(this, getString(R.string.upd_kept), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        sub.setPadding(0, dp(4), 0, 0);
        col.addView(sub);
        head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, dp(12), 0, 0);
        TextView now = actionChip(getString(R.string.upd_now), UiHelper.COL_PRIMARY, v2 -> openUpdate());
        now.setTextColor(UiHelper.COL_ON_PRIMARY);
        now.setBackground(UiHelper.ripple(this, UiHelper.gradientBg(this, 99, UiHelper.COL_FILL, UiHelper.COL_FILL_2), 99));
        actions.addView(now);
        actions.addView(actionChip(getString(R.string.upd_whats_new), UiHelper.COL_PRIMARY, v2 -> showUpdateSheet(v)));
        actions.addView(actionChip(getString(R.string.upd_later), UiHelper.COL_MUTED, v2 -> {
            UpdateChecker.snooze(this);
            updateHealth();
        }));
        card.addView(actions);
        return card;
    }

    private void showUpdateSheet(String v) {
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);

        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(UiHelper.gradientBg(this, 18, UiHelper.COL_FILL, UiHelper.COL_FILL_2));
        badge.addView(UiHelper.icon(this, R.drawable.ui_refresh, UiHelper.COL_ON_PRIMARY, 26),
            new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        c.addView(badge, new LinearLayout.LayoutParams(dp(54), dp(54)));

        TextView t = UiHelper.text(this, getString(R.string.upd_title), 22, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setPadding(0, dp(16), 0, dp(4));
        c.addView(t);
        c.addView(UiHelper.text(this, getString(R.string.upd_versions, v, FpsApplier.appVersion(this)),
            14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));

        String[] notes = UpdateChecker.notes(this);
        if (notes.length > 0) {
            TextView wn = UiHelper.overline(this, getString(R.string.upd_whats_new), UiHelper.COL_DIM);
            wn.setPadding(0, dp(18), 0, dp(4));
            c.addView(wn);
            for (String n : notes) {
                LinearLayout row = new LinearLayout(this);
                row.setPadding(0, dp(6), 0, 0);
                TextView dot = UiHelper.text(this, "\u2022", 15, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
                row.addView(dot, new LinearLayout.LayoutParams(dp(18), ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView nt = UiHelper.text(this, n, 14, UiHelper.COL_TEXT, UiHelper.TF_REGULAR);
                nt.setLineSpacing(dp(2), 1f);
                row.addView(nt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                c.addView(row);
            }
        }

        TextView kept = UiHelper.text(this, getString(R.string.upd_kept), 13, UiHelper.COL_TEAL, UiHelper.TF_MEDIUM);
        kept.setPadding(0, dp(18), 0, 0);
        c.addView(kept);

        TextView now = UiHelper.button(this, getString(R.string.upd_now), R.drawable.ui_refresh, true, x -> {
            holder[0].dismiss();
            openUpdate();
        });
        ((LinearLayout.LayoutParams) now.getLayoutParams()).topMargin = dp(20);
        c.addView(now);
        TextView later = UiHelper.button(this, getString(R.string.upd_later), 0, false, x -> holder[0].dismiss());
        ((LinearLayout.LayoutParams) later.getLayoutParams()).topMargin = dp(6);
        c.addView(later);
        holder[0] = UiHelper.popup(this, c);
        holder[0].show();
    }

    private View healthCard(int titleRes, int bodyRes, Runnable onDismiss) {
        LinearLayout card = UiHelper.card(this);
        card.setBackground(UiHelper.glassTint(this, 24, UiHelper.COL_WARN));
        card.setPadding(dp(16), dp(16), dp(16), dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_WARN, 20);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(10);
        head.addView(ic);
        head.addView(UiHelper.text(this, getString(titleRes), 15, UiHelper.COL_TEXT, UiHelper.TF_BOLD),
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);
        TextView body = UiHelper.text(this, getString(bodyRes), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        body.setLineSpacing(dp(3), 1f);
        body.setPadding(dp(30), dp(8), 0, dp(12));
        card.addView(body);
        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(dp(30), 0, 0, 0);
        actions.addView(actionChip(getString(R.string.health_fix_battery), UiHelper.COL_WARN,
            v -> UiHelper.requestBatteryExemption(this)));
        actions.addView(actionChip(getString(R.string.health_autostart), UiHelper.COL_WARN,
            v -> UiHelper.openAutostart(this)));
        actions.addView(actionChip(getString(R.string.health_dismiss), UiHelper.COL_MUTED, v -> onDismiss.run()));
        card.addView(actions);
        return card;
    }

    private TextView actionChip(String label, int color, View.OnClickListener l) {
        TextView c = UiHelper.text(this, label, 13, color, UiHelper.TF_BOLD);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(12), 0, dp(12), 0);
        c.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this, 0, UiHelper.alpha(color, 0.4f), 99), 99));
        c.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        lp.rightMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    // ---------------------------------------------------------------- header

    private View buildHeader() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(2), 0, 0, dp(6));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
        lp.rightMargin = dp(12);
        bar.addView(logo, lp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.addView(UiHelper.text(this, getString(R.string.app_name), 22, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        tierBadge = UiHelper.chip(this, "", UiHelper.COL_TEAL);
        LinearLayout.LayoutParams tb = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tb.leftMargin = dp(8);
        nameRow.addView(tierBadge, tb);
        bindTierBadge();
        col.addView(nameRow);
        TextView sub = UiHelper.text(this, deviceLine(), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(5), 0, 0);
        col.addView(sub);
        bar.addView(col);


        return bar;
    }

    private String deviceLine() {
        return getString(R.string.main_device_line, FpsApplier.getDeviceName(this),
            android.os.Build.VERSION.RELEASE, FpsApplier.getMaxSupportedFps(this));
    }

    // ---------------------------------------------------------------- hero

    private View buildHero() {
        LinearLayout hero = UiHelper.card(this);
        hero.setBackground(UiHelper.glassTint(this, 30, UiHelper.COL_PRIMARY));
        hero.setPadding(dp(16), dp(14), dp(16), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        statusChip = UiHelper.chip(this, "", UiHelper.COL_TEAL);
        top.addView(statusChip);
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        appCountText = UiHelper.text(this, "", 13, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
        top.addView(appCountText);
        hero.addView(top);

        LinearLayout numRow = new LinearLayout(this);
        numRow.setOrientation(LinearLayout.HORIZONTAL);
        numRow.setGravity(Gravity.BOTTOM);
        numRow.setPadding(0, dp(4), 0, dp(10));
        hzNumber = UiHelper.text(this, "", 60, UiHelper.COL_TEXT, UiHelper.TF_DISPLAY);
        hzNumber.setLetterSpacing(-0.03f);
        float h = hzNumber.getTextSize();
        if (!UiHelper.MATERIAL) hzNumber.getPaint().setShader(new LinearGradient(0, 0, 0, h,
            UiHelper.LIGHT ? new int[]{UiHelper.COL_TEXT, UiHelper.COL_PRIMARY, UiHelper.COL_ACCENT_2}
                : new int[]{0xFFFFFFFF, 0xFFBAE6FD, UiHelper.COL_PRIMARY}, null, Shader.TileMode.CLAMP));
        numRow.addView(hzNumber);
        TextView hz = UiHelper.text(this, "Hz", 24, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
        hz.setPadding(dp(6), 0, 0, dp(10));
        numRow.addView(hz);
        numRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView test = Tabs.smallButton(this, getString(R.string.mini_check), UiHelper.COL_PRIMARY, false, v -> CheckPage.open(this));
        Drawable gauge = getDrawable(R.drawable.ui_gauge).mutate();
        gauge.setTint(UiHelper.COL_PRIMARY);
        gauge.setBounds(0, 0, dp(15), dp(15));
        test.setCompoundDrawables(gauge, null, null, null);
        test.setCompoundDrawablePadding(dp(6));
        test.setContentDescription(getString(R.string.tool_tester));
        LinearLayout.LayoutParams testLp = (LinearLayout.LayoutParams) test.getLayoutParams();
        testLp.rightMargin = 0;
        testLp.bottomMargin = dp(10);
        numRow.addView(test);
        checkButton = test;
        hero.addView(numRow);

        heroCaption = UiHelper.text(this, getString(R.string.main_caption),
            13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        heroCaption.setPadding(0, 0, 0, dp(10));
        heroCaption.setLineSpacing(dp(3), 1f);
        hero.addView(heroCaption);

        // Segmented control
        GlassSegment seg = new GlassSegment(this);
        segments.clear();
        for (int fps : FpsApplier.selectableRates(this)) {
            TextView s = UiHelper.text(this, String.valueOf(fps), 15, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            s.setTag(fps);
            s.setOnClickListener(v -> {
                if (FpsApplier.isRateLocked(this, fps)) {
                    v.performHapticFeedback(HapticFeedbackConstants.REJECT);
                    android.widget.Toast.makeText(this, getString(R.string.rate_locked,
                        FpsApplier.getSystemRefreshSetting(this), fps), android.widget.Toast.LENGTH_LONG).show();
                    return;
                }
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (check != null) {
                    check.cancel();
                    check = null;
                }
                if (fps > 120) {
                    android.widget.Toast.makeText(this, getString(R.string.main_caption_high, fps),
                        android.widget.Toast.LENGTH_LONG).show();
                }
                FpsApplier.setTargetFps(this, fps);
                updateSegments();
                if (FpsApplier.isAutoEnabled(this)) syncServiceState(true);
                applyNow(true, getString(R.string.btn_apply, fps));
                Hyper120TileService.requestTileSync(this);
            });
            seg.add(s);
            segments.add(s);
        }
        rateSwitch = seg;
        hero.addView(seg);

        applyBtn = UiHelper.button(this, "", R.drawable.ui_zap, true, v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            applyNow(false, getString(R.string.btn_apply, FpsApplier.getEffectiveTargetFps(this)));
            startCheck();
        });
        ((LinearLayout.LayoutParams) applyBtn.getLayoutParams()).topMargin = dp(10);
        Motion.pressable(applyBtn);
        hero.addView(applyBtn);

        checkBox = new LinearLayout(this);
        checkBox.setOrientation(LinearLayout.VERTICAL);
        checkBox.setVisibility(View.GONE);
        hero.addView(checkBox, UiHelper.matchWrap(this, 12));

        lastApplied = UiHelper.text(this, "", 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        lastApplied.setGravity(Gravity.CENTER);
        lastApplied.setPadding(0, dp(8), 0, 0);
        hero.addView(lastApplied, UiHelper.matchWrap(this, 0));
        return hero;
    }

    void updateSegments() {
        int active = FpsApplier.getEffectiveTargetFps(this);
        int shown = 0;
        try { shown = Integer.parseInt(hzNumber.getText().toString()); } catch (Exception ignored) {}
        Motion.countTo(hzNumber, shown == 0 ? active : shown, active, "", 420);
        if (checkResultTarget != active) {
            checkResultTarget = 0;
            checkBox.setVisibility(View.GONE);
        }
        int picked = -1;
        for (int i = 0; i < segments.size(); i++) {
            TextView s = segments.get(i);
            int rate = (Integer) s.getTag();
            if (rate == active) picked = i;
            s.setText(FpsApplier.isRateLocked(this, rate) ? "\uD83D\uDD12 " + rate : String.valueOf(rate));
        }
        rateSwitch.setSelected(picked, true);
        heroCaption.setText(active > 120 ? getString(R.string.main_caption_high, active) : "");
        heroCaption.setVisibility(active > 120 ? View.VISIBLE : View.GONE);
        heroCaption.setTextColor(active > 120 ? UiHelper.COL_WARN : UiHelper.COL_MUTED);
        resetApplyButton();
    }

    private void updateStatusChip(boolean pkFound) {
        if (!pkFound) {
            UiHelper.setChip(this, statusChip, getString(R.string.chip_pk_missing), UiHelper.COL_WARN);
        } else if (FpsApplier.isAutoEnabled(this)) {
            UiHelper.setChip(this, statusChip, getString(R.string.chip_active), UiHelper.COL_TEAL);
        } else {
            UiHelper.setChip(this, statusChip, getString(R.string.chip_manual), UiHelper.COL_PRIMARY);
        }
    }

    // ---------------------------------------------------------------- settings

    private final android.widget.CompoundButton.OnCheckedChangeListener onAutoSwitch = (b, on) -> {
        FpsApplier.setAutoEnabled(this, on);
        syncServiceState(on);
        if (on) UiHelper.askNotifications(this);
        Hyper120Widget.updateAll(this);
        updateStatusChip(FpsApplier.isSupported(this));
        updateHealth();
        Hyper120TileService.requestTileSync(this);
        logSwitch(R.string.set_bg_title, on);
    };

    private View buildSettings() {
        LinearLayout card = UiHelper.card(this);
        card.setLayoutParams(UiHelper.matchWrap(this, 10));
        card.setPadding(dp(14), dp(2), dp(16), dp(2));

        autoSwitch = UiHelper.styledSwitch(this);
        autoSwitch.setChecked(FpsApplier.isAutoEnabled(this));
        LinearLayout autoRow = UiHelper.row(this, R.drawable.ui_zap, UiHelper.COL_TEAL,
            getString(R.string.set_bg_title) + " \u203A", backgroundSub(), autoSwitch, null);
        bgRow = autoRow;
        autoRow.setOnClickListener(v -> showBackgroundPage());   // the switch itself turns it on and off
        autoRow.setBackground(UiHelper.ripple(this, null, 14));
        autoSwitch.setOnCheckedChangeListener(onAutoSwitch);
        card.addView(autoRow);
        card.addView(UiHelper.divider(this, 58));

        Switch addSwitch = UiHelper.styledSwitch(this);
        addSwitch.setChecked(FpsApplier.isAutoAddGamesEnabled(this));
        LinearLayout addRow = UiHelper.row(this, R.drawable.ui_gamepad, 0xFF818CF8,
            getString(R.string.set_add_title), getString(R.string.set_add_sub), addSwitch, null);
        addRow.setOnClickListener(v -> addSwitch.toggle());
        addRow.setBackground(UiHelper.ripple(this, null, 14));
        addSwitch.setOnCheckedChangeListener((b, on) -> {
            FpsApplier.setAutoAddGamesEnabled(this, on);
            if (on) {
                selectedPackages = FpsApplier.syncInstalledGames(this);
                applyNow(false, getString(R.string.set_add_title));
                loadInstalledAppsAsync();
            } else {
                logSwitch(R.string.set_add_title, false);
            }
        });
        card.addView(addRow);
        card.addView(UiHelper.divider(this, 58));

        Switch smartSwitch = UiHelper.styledSwitch(this);
        smartSwitch.setChecked(FpsApplier.isAutoAddAppsEnabled(this));
        LinearLayout smartRow = UiHelper.row(this, R.drawable.ui_refresh, UiHelper.COL_PRIMARY,
            getString(R.string.set_smart_apps_title), getString(R.string.set_smart_apps_sub), smartSwitch, null);
        smartRow.setOnClickListener(v -> smartSwitch.toggle());
        smartRow.setBackground(UiHelper.ripple(this, null, 14));
        smartSwitch.setOnCheckedChangeListener((b, on) -> {
            FpsApplier.setAutoAddAppsEnabled(this, on);
            if (on) {
                int added = FpsApplier.syncSmartAppsCount(this);
                selectedPackages = FpsApplier.loadPackages(this);
                applyNow(false, getString(R.string.set_smart_apps_title) + " (+" + added + ")");
                loadInstalledAppsAsync();
                Toast.makeText(this, getString(R.string.smart_apps_added, added), Toast.LENGTH_SHORT).show();
            } else {
                logSwitch(R.string.set_smart_apps_title, false);
            }
        });
        card.addView(smartRow);
        for (LinearLayout r : new LinearLayout[]{autoRow, addRow, smartRow}) r.setPadding(dp(4), dp(8), dp(4), dp(8));
        return card;
    }

    // ---------------------------------------------------------------- performance overlay

    interface IntPick { void pick(int i); }

    /** Labelled segmented control for overlay settings; locked ones open the tier page. */
    /** How often the request is sent again, and the way to the notification's own settings. */
    void showBackgroundPage() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(this, getString(R.string.set_bg_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        int[] all = Auto120Service.RESEND_S;
        String[] names = new String[all.length];
        int cur = 1;
        for (int i = 0; i < all.length; i++) {
            names[i] = getString(R.string.bg_seconds, all[i]);
            if (all[i] == Auto120Service.resendSeconds(this)) cur = i;
        }
        c.addView(overlaySegment(R.string.bg_every, names, cur, true, i -> {
            Auto120Service.setResendSeconds(this, all[i]);
            UiHelper.subtitleOf(bgRow).setText(backgroundSub());
        }, null), UiHelper.matchWrap(this, 12));
        c.addView(backgroundNote(R.string.bg_every_note), UiHelper.matchWrap(this, 8));
        TextView b = UiHelper.button(this, getString(R.string.bg_notif), 0, false, v -> {
            try { startActivity(Auto120Service.notificationSettings(this)); } catch (RuntimeException e) { UiHelper.openAppInfo(this); }
        });
        ((LinearLayout.LayoutParams) b.getLayoutParams()).topMargin = dp(20);
        c.addView(b);
        c.addView(backgroundNote(R.string.bg_notif_note), UiHelper.matchWrap(this, 8));
        Subpages.open(this, c);
    }

    private String backgroundSub() { return getString(R.string.set_bg_sub, Auto120Service.resendSeconds(this)); }

    private TextView backgroundNote(int text) {
        TextView t = UiHelper.text(this, getString(text), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(dp(4), 0, dp(4), 0);
        return t;
    }

    View overlaySegment(int labelRes, String[] values, int selected, boolean enabled, IntPick onPick,
                                Subpages.Handle[] holder) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView l = UiHelper.text(this, getString(labelRes), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
        l.setPadding(dp(4), dp(6), 0, dp(6));
        box.addView(l);
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(UiHelper.pillBg(this, UiHelper.alpha(0xFF000000, UiHelper.LIGHT ? 0.05f : 0.28f), UiHelper.COL_OUTLINE, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        List<TextView> opts = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            final int idx = i;
            TextView o = UiHelper.text(this, values[i], 13, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            o.setGravity(Gravity.CENTER);
            o.setTag(i);
            o.setAlpha(enabled ? 1f : 0.45f);
            o.setOnClickListener(v -> {
                if (!enabled) { Plus.locked(this, labelRes); return; }
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                onPick.pick(idx);
                styleOptions(opts, idx);
            });
            seg.addView(o, new LinearLayout.LayoutParams(0, dp(36), 1f));
            opts.add(o);
        }
        styleOptions(opts, selected);
        box.addView(seg, UiHelper.matchWrap(this, 0));
        return box;
    }

    void showOverlaySheet() {
        final Subpages.Handle[] holder = new Subpages.Handle[1];
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(UiHelper.text(this, getString(R.string.overlay_title), 20, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        boolean live = OverlayService.liveAvailable(this);
        TextView mode = Tabs.chip(this, getString(live ? R.string.ov_badge_live : R.string.ov_badge_std),
            live ? UiHelper.COL_TEAL : UiHelper.COL_MUTED);
        ((LinearLayout.LayoutParams) mode.getLayoutParams()).topMargin = dp(10);
        c.addView(mode);
        TextView body = UiHelper.text(this, getString(live ? R.string.overlay_body_live : R.string.overlay_body_std),
            13f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        body.setLineSpacing(dp(3), 1f);
        body.setPadding(0, dp(10), 0, dp(4));
        body.setVisibility(View.GONE);
        TextView more = UiHelper.text(this, getString(R.string.how_it_works), 12.5f, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        more.setPadding(dp(2), dp(10), 0, dp(12));
        more.setOnClickListener(v -> { Motion.expand(body, true); more.setVisibility(View.GONE); });
        c.addView(body);
        c.addView(more);
        if (!live) {
            TextView connect = Tabs.smallButton(this, getString(R.string.overlay_connect), UiHelper.COL_PRIMARY, false, v -> {
                holder[0].dismiss();
                if (Shell.state(this) == Shell.NO_PERMISSION) Shell.requestPermission();
                else ToolsTab.showShizukuSetup(this);
            });
            ((LinearLayout.LayoutParams) connect.getLayoutParams()).bottomMargin = dp(12);
            c.addView(connect);
        }

        LinearLayout card = UiHelper.card(this);
        card.setPadding(dp(14), dp(2), dp(14), dp(2));
        Switch on = UiHelper.styledSwitch(this);
        on.setChecked(OverlayService.isOn(this) && OverlayService.canDraw(this));
        on.setOnCheckedChangeListener((b2, checked) -> {
            if (checked && !OverlayService.canDraw(this)) holder[0].dismiss();
            toggleOverlay(b2, checked);
        });
        LinearLayout r = UiHelper.row(this, R.drawable.ui_gauge, UiHelper.COL_TEAL,
            getString(R.string.overlay_show), getString(R.string.overlay_show_sub), on, null);
        r.setOnClickListener(v -> on.toggle());
        card.addView(r);
        c.addView(card, UiHelper.matchWrap(this, 0));

        // ---- style presets
        TextView sl = UiHelper.overline(this, getString(R.string.overlay_style), UiHelper.COL_DIM);
        sl.setPadding(dp(2), dp(18), 0, dp(10));
        c.addView(sl);
        int cur = OverlayService.style(this);
        List<OverlaySkin> skins = OverlayService.skins();
        View[] cells = new View[skins.size()];
        for (int i = 0; i < cells.length; i++) {
            OverlaySkin k = skins.get(i);
            boolean locked = !k.allowed(this);
            TextView t = UiHelper.text(this, (locked ? "\uD83D\uDD12 " : "") + getString(k.nameRes)
                + (k.id == cur ? "  \u2713" : ""), 13.5f, k.id == cur ? UiHelper.COL_PRIMARY : (locked ? UiHelper.COL_DIM : UiHelper.COL_TEXT),
                UiHelper.TF_MEDIUM);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setMinHeight(dp(52));
            t.setPadding(dp(12), dp(10), dp(10), dp(10));
            t.setSelected(k.id == cur);
            t.setBackground(UiHelper.ripple(this, k.id == cur ? UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.1f),
                UiHelper.COL_PRIMARY, 16) : UiHelper.glass(this, 16), 16));
            t.setOnClickListener(v -> {
                if (locked) { Plus.locked(this, k.nameRes); return; }
                holder[0].dismiss();
                OverlayService.setStyle(this, k.id);
                showOverlaySheet();
            });
            cells[i] = t;
        }
        LinearLayout styles = Tabs.grid(this, 2, cells);
        styles.setLayoutParams(UiHelper.matchWrap(this, 0));
        c.addView(styles);

        int[] secs = {500, 1000, 2000};
        int curSec = 1;
        for (int i = 0; i < secs.length; i++) if (secs[i] == OverlayService.interval(this)) curSec = i;
        c.addView(overlaySegment(R.string.overlay_interval, new String[]{"0.5 s", "1 s", "2 s"}, curSec, true,
            i -> OverlayService.setInt(this, OverlayService.K_INTERVAL, secs[i]), holder), UiHelper.matchWrap(this, 8));

        Plus.overlayPage(this, c, holder, () -> { holder[0].dismiss(); showOverlaySheet(); });

        LinearLayout opts = UiHelper.card(this);
        opts.setLayoutParams(UiHelper.matchWrap(this, 14));
        opts.setPadding(dp(14), dp(2), dp(14), dp(2));
        opts.addView(optionRow(R.drawable.ui_lock, UiHelper.COL_MUTED, getString(R.string.overlay_lock),
            getString(R.string.overlay_lock_sub), OverlayService.locked(this), true, OverlayService.K_LOCK, holder));
        opts.addView(UiHelper.divider(this, 58));
        opts.addView(optionRow(R.drawable.ui_display, UiHelper.COL_MUTED, getString(R.string.overlay_snap),
            getString(R.string.overlay_snap_sub), OverlayService.snap(this), true, OverlayService.K_SNAP, holder));
        opts.addView(UiHelper.divider(this, 58));
        opts.addView(optionRow(R.drawable.ui_gamepad, 0xFF818CF8, getString(R.string.overlay_auto),
            getString(OverlayService.canSeeForeground(this) ? R.string.overlay_auto_sub : R.string.auto_access_off),
            OverlayService.autoGames(this), OverlayService.canSeeForeground(this), OverlayService.K_AUTO, holder));
        opts.addView(UiHelper.divider(this, 58));
        opts.addView(optionRow(R.drawable.ui_plug, UiHelper.COL_TEAL, getString(R.string.overlay_prefer_live),
            getString(R.string.overlay_prefer_live_sub), OverlayService.preferLive(this), true, OverlayService.K_LIVE, holder));
        c.addView(opts);

        TextView reset = UiHelper.button(this, getString(R.string.overlay_reset), R.drawable.ui_refresh, false, v -> {
            OverlayService.resetPosition(this);
            Toast.makeText(this, getString(R.string.overlay_reset_done), Toast.LENGTH_SHORT).show();
        });
        ((LinearLayout.LayoutParams) reset.getLayoutParams()).topMargin = dp(12);
        c.addView(reset);
        TextView close = UiHelper.button(this, getString(R.string.dlg_close), 0, false, v -> holder[0].dismiss());
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(10);
        c.addView(close);
        holder[0] = Subpages.page(this, c);
        holder[0].setOnDismissListener(d -> refreshOverlayCard());
        holder[0].show();
    }

    LinearLayout optionRow(int icon, int color, String title, String sub, boolean checked, boolean enabled,
                                   String key, Subpages.Handle[] holder) {
        Switch sw = UiHelper.styledSwitch(this);
        sw.setChecked(checked);
        sw.setEnabled(enabled);
        sw.setOnCheckedChangeListener((b2, v) -> OverlayService.setBool(this, key, v));
        LinearLayout row = UiHelper.row(this, icon, color, title, sub, sw, null);
        row.setAlpha(enabled ? 1f : 0.55f);
        row.setOnClickListener(v -> {
            if (enabled) sw.toggle();
            else if (key.equals(OverlayService.K_AUTO)) { holder[0].dismiss(); GamePages.needsForeground(this); }
            else Plus.lockedOption(this, key);
        });
        return row;
    }

    /** A profile or import changed rates and switches: refresh what is on screen. */
    void refreshAfterRates() {
        if (autoSwitch != null) autoSwitch.setChecked(FpsApplier.isAutoEnabled(this));
        updateSegments();
        for (AppEntry e : allApps) if (e.sub != null) bindSub(e);
    }

    // ---------------------------------------------------------------- tiles + banner

    View miniTile(int icon, int color, String label, View.OnClickListener l) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(4), dp(14), dp(4), dp(12));
        t.setBackground(UiHelper.ripple(this, UiHelper.glass(this, 20), 20));
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(UiHelper.pillBg(this, UiHelper.alpha(color, 0.16f), 0, UiHelper.MATERIAL ? 99 : 12));
        badge.addView(UiHelper.icon(this, icon, color, 19), new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
        t.addView(badge, new LinearLayout.LayoutParams(dp(38), dp(38)));
        TextView tv = UiHelper.text(this, label, 12, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        tv.setMaxLines(2);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(2), dp(8), dp(2), 0);
        tv.setGravity(Gravity.CENTER);
        t.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        t.setOnClickListener(l);
        Motion.pressable(t, 0.94f);
        return t;
    }





    /** Solid yellow in every theme, with the cup: the one thing on the page that looks like this. */
    private View bigCoffee() {
        int dark = 0xFF1A1300;
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setLayoutParams(UiHelper.matchWrap(this, 12));
        c.setPadding(dp(16), dp(15), dp(14), dp(15));
        c.setBackground(UiHelper.ripple(this, UiHelper.gradientBg(this, 22, UiHelper.COL_COFFEE_BG, 0xFFFFF0A3), 22));
        c.setOnClickListener(v -> showCoffeeSheet());
        ImageView ic = UiHelper.icon(this, R.drawable.ui_coffee, dark, 30);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(14);
        c.addView(ic);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(this, getString(Plus.BANNER[0]), 18, dark, UiHelper.TF_BOLD));
        TextView s = UiHelper.text(this, getString(Plus.BANNER[1]), 12.5f, 0xCC1A1300, UiHelper.TF_MEDIUM);
        s.setPadding(0, dp(3), 0, 0);
        col.addView(s);
        c.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(UiHelper.icon(this, R.drawable.ui_chevron, dark, 18));
        return c;
    }

    View buildCoffeeBanner() {
        if (!Plus.STORE) return bigCoffee();
        int gold = UiHelper.LIGHT ? 0xFF8A6100 : UiHelper.COL_COFFEE_BG;   // yellow text vanishes on white
        LinearLayout coffee = new LinearLayout(this);
        coffee.setOrientation(LinearLayout.HORIZONTAL);
        coffee.setGravity(Gravity.CENTER_VERTICAL);
        coffee.setLayoutParams(UiHelper.matchWrap(this, 10));
        coffee.setPadding(dp(14), dp(10), dp(14), dp(10));
        coffee.setBackground(UiHelper.ripple(this,
            UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_COFFEE_BG, 0.12f),
                UiHelper.alpha(UiHelper.COL_COFFEE_BG, 0.45f), 16), 16));
        coffee.setOnClickListener(v -> {
            if (Plus.STORE) Plus.openStore(this);
            else showCoffeeSheet();
        });

        ImageView ic = UiHelper.icon(this, Plus.STORE ? R.drawable.ui_zap : R.drawable.ui_coffee, gold, 20);
        ((LinearLayout.LayoutParams) ic.getLayoutParams()).rightMargin = dp(10);
        coffee.addView(ic);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UiHelper.text(this, getString(Plus.BANNER[0]),
            14, gold, UiHelper.TF_BOLD));
        col.addView(UiHelper.text(this, getString(Plus.BANNER[1]),
            11.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR));
        coffee.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        coffee.addView(UiHelper.icon(this, R.drawable.ui_chevron, gold, 16));
        return coffee;
    }

    // ---------------------------------------------------------------- apps

    private View buildAppsSection() {
        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.VERTICAL);
        sec.setLayoutParams(UiHelper.matchWrap(this, 24));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        head.setPadding(dp(4), 0, dp(4), 0);
        TextView title = UiHelper.text(this, getString(R.string.games_apps), 22, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        selectedCountText = UiHelper.text(this, "", 13, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        head.addView(selectedCountText);
        sec.addView(head);

        // Search field
        LinearLayout search = new LinearLayout(this);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(UiHelper.glass(this, 18));
        search.setPadding(dp(16), 0, dp(12), 0);
        search.setLayoutParams(UiHelper.matchWrap(this, 12));
        search.addView(UiHelper.icon(this, R.drawable.ui_search, UiHelper.COL_DIM, 18));
        EditText box = new EditText(this);
        box.setHint(getString(R.string.search_hint));
        box.setHintTextColor(UiHelper.COL_DIM);
        box.setTextColor(UiHelper.COL_TEXT);
        box.setTextSize(14.5f);
        box.setSingleLine(true);
        box.setBackground(null);
        box.setPadding(dp(12), dp(14), 0, dp(14));
        box.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s.toString().trim().toLowerCase(Locale.ROOT);
                holdAppsAtTop();
                refreshList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        box.setOnFocusChangeListener((v, on) -> {
            holdAppsAtTop();
            if (on) scrollTo(sec);   // results show above the keyboard
        });
        box.setOnEditorActionListener((v, action, e) -> {
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(v.getWindowToken(), 0);
            return true;
        });
        appSearch = box;
        search.addView(box, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sec.addView(search);

        // Filter chips
        LinearLayout chips = new LinearLayout(this);
        chips.setLayoutParams(UiHelper.matchWrap(this, 12));
        String[] names = {getString(R.string.filter_all), getString(R.string.filter_selected), getString(R.string.filter_games)};
        for (int i = 0; i < 3; i++) {
            final int f = i;
            TextView c = UiHelper.text(this, names[i], 13, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(14), 0, dp(14), 0);
            c.setOnClickListener(v -> {
                filter = f;
                updateFilterChips();
                refreshList();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            lp.rightMargin = dp(8);
            chips.addView(c, lp);
            filterChips[i] = c;
        }
        sec.addView(chips);

        // Short reminder that each game keeps its own limit (details are in the FAQ)
        LinearLayout note = new LinearLayout(this);
        note.setGravity(Gravity.CENTER_VERTICAL);
        note.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_WARN, 0.07f),
            UiHelper.alpha(UiHelper.COL_WARN, 0.3f), 14));
        note.setPadding(dp(12), dp(10), dp(12), dp(10));
        note.setLayoutParams(UiHelper.matchWrap(this, 12));
        ImageView ni = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_WARN, 16);
        ((LinearLayout.LayoutParams) ni.getLayoutParams()).rightMargin = dp(10);
        note.addView(ni);
        TextView nt = UiHelper.text(this, getString(R.string.limit_note_short), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        nt.setLineSpacing(dp(2), 1f);
        note.addView(nt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // 4.x showed a limit note and the FAQ here; the tags explain limits and the FAQ lives in About.

        listCard = UiHelper.card(this);
        listCard.setPadding(dp(14), dp(4), dp(14), dp(4));
        emptyText = UiHelper.text(this, getString(R.string.loading_apps), 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(0, dp(28), 0, dp(28));
        listCard.addView(emptyText, UiHelper.matchWrap(this, 0));
        sec.addView(listCard);

        TextView hint = UiHelper.text(this,
            getString(R.string.tip_keep_running),
            12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(6), dp(16), dp(6), 0);
        updateFilterChips();
        return sec;
    }

    /** Collapsible FAQ above the app list. Content comes from FaqData (bundled + updated from the website). */
    private View buildFaqCard() {
        faqSlot = new LinearLayout(this);
        faqSlot.setOrientation(LinearLayout.VERTICAL);
        faqSlot.setLayoutParams(UiHelper.matchWrap(this, 12));
        fillFaq(false);
        return faqSlot;
    }

    private void fillFaq(boolean open) {
        if (faqSlot == null) return;
        faqSlot.removeAllViews();
        java.util.List<FaqData.Item> qa = FaqData.items();
        if (qa.isEmpty()) return;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiHelper.pillBg(this, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.05f),
            UiHelper.alpha(UiHelper.COL_PRIMARY, 0.25f), 18));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(13), dp(14), dp(13));
        head.setBackground(UiHelper.ripple(this, null, 18));
        ImageView hi = UiHelper.icon(this, R.drawable.ui_info, UiHelper.COL_PRIMARY, 18);
        ((LinearLayout.LayoutParams) hi.getLayoutParams()).rightMargin = dp(10);
        head.addView(hi);
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(UiHelper.text(this, getString(R.string.faq_title), 14.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM));
        TextView hs = UiHelper.text(this, getString(R.string.faq_sub, qa.size()), 12, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        hs.setPadding(0, dp(3), 0, 0);
        ht.addView(hs);
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = UiHelper.icon(this, R.drawable.ui_chevron, UiHelper.COL_MUTED, 18);
        chev.setRotation(open ? 270 : 90);
        head.addView(chev);
        card.addView(head);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(14), 0, dp(14), dp(8));
        list.setVisibility(open ? View.VISIBLE : View.GONE);
        for (FaqData.Item item : qa) {
            list.addView(UiHelper.divider(this, 0));
            list.addView(UiHelper.faqItem(this, item));
        }
        list.addView(UiHelper.divider(this, 0));
        TextView more = UiHelper.text(this, getString(R.string.faq_more), 13, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        more.setPadding(0, dp(12), 0, dp(6));
        more.setOnClickListener(v -> UiHelper.openUrl(this, Plus.HELP_URL));
        list.addView(more);
        card.addView(list);

        head.setOnClickListener(v -> {
            boolean show = list.getVisibility() != View.VISIBLE;
            list.setVisibility(show ? View.VISIBLE : View.GONE);
            chev.animate().rotation(show ? 270 : 90).setDuration(180).start();
        });
        faqSlot.addView(card);
    }

    private void updateFilterChips() {
        if (filterChips[0] == null) return;
        int games = 0;
        int selected = 0;
        for (AppEntry e : allApps) {
            if (inGamesFilter(e)) games++;
            if (selectedPackages.contains(e.packageName)) selected++;
        }
        if (allApps.isEmpty()) selected = selectedPackages.size();
        int[] counts = {allApps.size(), selected, games};
        String[] names = {getString(R.string.filter_all), getString(R.string.filter_selected), getString(R.string.filter_games)};
        for (int i = 0; i < 3; i++) {
            TextView c = filterChips[i];
            boolean on = i == filter;
            c.setText(allApps.isEmpty() ? names[i] : names[i] + "  " + counts[i]);
            c.setTextColor(on ? UiHelper.COL_PRIMARY : UiHelper.COL_MUTED);
            c.setBackground(UiHelper.ripple(this, UiHelper.pillBg(this,
                on ? UiHelper.alpha(UiHelper.COL_PRIMARY, 0.14f) : UiHelper.COL_SURFACE,
                on ? UiHelper.alpha(UiHelper.COL_PRIMARY, 0.45f) : UiHelper.COL_OUTLINE, 99), 99));
        }
        selectedCountText.setText(getString(R.string.apps_selected, selected));
    }

    /**
     * Renders an app icon into a bitmap at the size we actually show (48dp). Apps ship icons up to
     * 512px+, and keeping ~150 of those decoded cost ~180 MB, which made HyperOS likely to kill
     * the process (and the background service with it).
     */
    private Drawable smallIcon(Drawable d) {
        int px = dp(48);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        d.setBounds(0, 0, px, px);
        d.draw(c);
        return new android.graphics.drawable.BitmapDrawable(getResources(), b);
    }

    @Override
    protected void onDestroy() {
        Tour.drop(this);
        Perks.removeListener(onPerks);
        if (toolsTab != null) toolsTab.destroy();
        if (deviceTab != null) deviceTab.setLive(false);
        CheckPage.onActivityDestroy(this);
        if (subpages != null) subpages.destroy();   // open pages have tickers to stop
        // Let the icons go as soon as the screen closes; the background service stays light.
        allApps.clear();
        if (listCard != null) listCard.removeAllViews();
        super.onDestroy();
    }

    /** Main thread: the background scan found games that were not in the list yet. */
    private void onScanDone(Set<String> scanned) {
        if (isDestroyed() || selectedPackages == null) return;
        if (!selectedPackages.addAll(scanned)) return;
        applyNow(false, getString(R.string.set_add_title));
        if (listCard != null) {
            updateFilterChips();
            refreshList();
        }
    }

    private void loadInstalledAppsAsync() {
        if (appsLoading) return;
        appsLoading = true;
        appsLoadFailed = false;
        refreshList();
        new Thread(() -> {
            List<AppEntry> list = new ArrayList<>();
            boolean failed = false;
            try {
                PackageManager pm = getPackageManager();
                Set<String> seen = new HashSet<>();
                Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo entry : pm.queryIntentActivities(launcher, 0)) {
                    if (entry.activityInfo == null) continue;
                    ApplicationInfo ai = entry.activityInfo.applicationInfo;
                    if (ai == null || getPackageName().equals(ai.packageName) || !seen.add(ai.packageName)) continue;
                    boolean game = FpsApplier.isGameApp(ai) || GameCaps.get(ai.packageName) != null;
                    boolean smart = !game && FpsApplier.isSmartAppCandidate(ai);
                    list.add(new AppEntry(pm.getApplicationLabel(ai).toString(), ai.packageName,
                        smallIcon(pm.getApplicationIcon(ai)), game, smart));
                }
            } catch (RuntimeException ex) {
                android.util.Log.w("Hyper120", "Could not load installed apps", ex);
                failed = true;
            }
            boolean loadFailed = failed;
            ui.post(() -> {
                if (isDestroyed()) return;
                appsLoading = false;
                appsLoadFailed = loadFailed;
                if (!loadFailed) {
                    list.sort((a, b) -> {
                        boolean aSelected = selectedPackages.contains(a.packageName);
                        boolean bSelected = selectedPackages.contains(b.packageName);
                        if (aSelected != bSelected) return aSelected ? -1 : 1;
                        if (a.isGame != b.isGame) return a.isGame ? -1 : 1;
                        return a.label.compareToIgnoreCase(b.label);
                    });
                    allApps.clear();
                    allApps.addAll(list);
                }
                updateFilterChips();
                refreshList();
                if (appsListener != null) appsListener.run();
            });
        }).start();
    }

    /** Set while the game profiles page is open: the app list may still be loading when it opens. */
    Runnable appsListener;

    /** The first selected apps as rows that open their own settings. Uses the list (and icons) Home loaded. */
    void fillSelectedGames(LinearLayout box) {
        box.removeAllViews();
        LinearLayout card = GamePages.listCard(this);
        card.setLayoutParams(UiHelper.matchWrap(this, 14));
        int n = 0;
        for (AppEntry e : allApps) {
            if (!selectedPackages.contains(e.packageName)) continue;
            int rate = FpsApplier.getGameFps(this, e.packageName);
            LinearLayout row = UiHelper.row(this, 0, 0, e.label, rate == 0 ? getString(R.string.rate_default) : rate + " Hz", null,
                v -> showGameSheet(e));
            ImageView iv = new ImageView(this);
            Drawable.ConstantState copy = e.icon.getConstantState();   // Home shows the same icon at another size
            iv.setImageDrawable(copy == null ? e.icon : copy.newDrawable());
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(36), dp(36));
            ip.rightMargin = dp(12);
            row.addView(iv, 0, ip);
            Motion.pressable(row, 0.98f);
            if (n > 0) card.addView(UiHelper.divider(this, 52));
            card.addView(row);
            if (++n == 12) break;
        }
        if (n > 0) box.addView(card);
    }

    /** About's "Replay the tour": it runs on Home. */
    void replayTour() {
        Tour.request(this);
        showTab(TAB_HOME);
        nav.postDelayed(this::startTour, 450);
    }

    /** Games tab: detected games, games from our list, and anything the user selected (so Selected ⊆ Games). */
    private boolean inGamesFilter(AppEntry e) {
        return e.isGame || selectedPackages.contains(e.packageName);
    }

    private void refreshList() {
        int pass = ++listPass;
        listCard.removeAllViews();
        List<AppEntry> show = new ArrayList<>();
        for (AppEntry e : allApps) {
            if (filter == FILTER_SELECTED && !selectedPackages.contains(e.packageName)) continue;
            if (filter == FILTER_GAMES && !inGamesFilter(e)) continue;
            if (!query.isEmpty()
                && !e.label.toLowerCase(Locale.ROOT).contains(query)
                && !e.packageName.toLowerCase(Locale.ROOT).contains(query)) continue;
            show.add(e);
        }
        if (show.isEmpty()) {
            int message = appsLoading ? R.string.loading_apps
                : allApps.isEmpty() ? R.string.no_installed_apps : R.string.no_match;
            emptyText.setText(getString(appsLoadFailed ? R.string.apps_load_failed : message));
            listCard.addView(emptyText);
        }
        if (appsLoadFailed || (!appsLoading && allApps.isEmpty())) {
            listCard.addView(actionChip(getString(R.string.check_retry), UiHelper.COL_PRIMARY,
                v -> loadInstalledAppsAsync()));
        }
        addRows(show, 0, pass);
    }

    /** Home stays smooth while a long list fills in: a screenful now, the rest a few rows per frame. */
    private void addRows(List<AppEntry> show, int from, int pass) {
        if (pass != listPass || isDestroyed()) return;
        int to = Math.min(show.size(), from + (from == 0 ? 10 : 4));
        for (int i = from; i < to; i++) {
            AppEntry e = show.get(i);
            if (e.row == null) buildRow(e);
            else styleCheck(e, false);
            if (i > 0) listCard.addView(UiHelper.divider(this, 56));
            if (e.row.getParent() != null) ((ViewGroup) e.row.getParent()).removeView(e.row);
            listCard.addView(e.row);
        }
        if (to < show.size()) listCard.postOnAnimation(() -> addRows(show, to, pass));
    }

    private void buildRow(AppEntry e) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), dp(2), dp(12));
        row.setBackground(UiHelper.ripple(this, null, 14));

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(e.icon);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(42), dp(42));
        ip.rightMargin = dp(14);
        row.addView(iv, ip);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = UiHelper.text(this, e.label, 15.5f, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);

        TextView pkg = UiHelper.text(this, "", 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        pkg.setSingleLine(true);
        pkg.setEllipsize(TextUtils.TruncateAt.END);
        pkg.setPadding(0, dp(5), 0, 0);
        col.addView(pkg);
        e.sub = pkg;
        bindSub(e);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView settings = UiHelper.icon(this, R.drawable.ui_settings, UiHelper.COL_MUTED, 20);
        settings.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        settings.setPadding(dp(14), dp(14), dp(14), dp(14));
        settings.setBackground(UiHelper.ripple(this, null, 12));
        settings.setContentDescription(getString(R.string.game_settings_label, e.label));
        settings.setFocusable(true);
        settings.setOnClickListener(v -> showGameSheet(e));
        row.addView(settings);

        FrameLayout check = new FrameLayout(this);
        ImageView tick = UiHelper.icon(this, R.drawable.ui_check, UiHelper.COL_ON_PRIMARY, 16);
        check.addView(tick, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(26), dp(26));
        cp.leftMargin = dp(12);
        row.addView(check, cp);

        e.row = row;
        e.check = check;
        e.settings = settings;
        styleCheck(e, false);
        row.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showGameSheet(e);
            return true;
        });
        row.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            boolean nowOn = !selectedPackages.contains(e.packageName);
            FpsApplier.setPackageIgnored(this, e.packageName, !nowOn);
            selectedPackages = FpsApplier.setSelected(this, e.packageName, nowOn);
            appendLog((nowOn ? "+ " : "\u2212 ") + e.packageName);
            styleCheck(e, true);
            updateFilterChips();
            applyNow(true, getString(R.string.filter_selected));
        });
    }

    /** Second line of a row: limit tag, per-game rate, package name. */
    private void bindSub(AppEntry e) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        GameCaps.Info caps = GameCaps.get(e.packageName);
        String tag = null;
        int tagColor = UiHelper.COL_TEAL;
        if (caps != null) {
            if (caps.limited) {
                tag = getString(R.string.tag_limited);
                tagColor = UiHelper.COL_WARN;
            } else if (caps.cap == GameCaps.MAX_60) {
                tag = getString(R.string.tag_60);
                tagColor = UiHelper.COL_WARN;
            } else if (caps.cap == GameCaps.MAX_90) {
                tag = getString(R.string.tag_90);
                tagColor = UiHelper.COL_PRIMARY;
            } else {
                tag = getString(R.string.tag_120);
            }
        } else if (e.isGame) {
            tag = getString(R.string.tag_game);
        } else if (e.isSmartApp) {
            tag = getString(R.string.tag_smart_app);
            tagColor = UiHelper.COL_PRIMARY;
        }
        if (tag != null) {
            sb.append(tag);
            sb.setSpan(new ForegroundColorSpan(tagColor), 0, tag.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, tag.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append("  \u00B7  ");
        }
        int own = FpsApplier.getGameFps(this, e.packageName);
        if (own > 0) {
            int st = sb.length();
            sb.append(own + "Hz");
            sb.setSpan(new ForegroundColorSpan(UiHelper.COL_TEXT), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.setSpan(new StyleSpan(Typeface.BOLD), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append("  \u00B7  ");
        }
        sb.append(e.packageName);
        e.sub.setText(sb);
    }

    // ---------------------------------------------------------------- game sheet

    private void showGameSheet(AppEntry e) {
        GameCaps.Info caps = GameCaps.get(e.packageName);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        final Subpages.Handle[] holder = new Subpages.Handle[1];

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(e.icon);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(48), dp(48));
        ip.rightMargin = dp(14);
        head.addView(iv, ip);
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.addView(UiHelper.text(this, e.label, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView tagLine = UiHelper.text(this, "", 12.5f, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        tagLine.setPadding(0, dp(4), 0, 0);
        tagLine.setText(e.sub.getText());
        tagLine.setSingleLine(true);
        tagLine.setEllipsize(TextUtils.TruncateAt.END);
        hc.addView(tagLine);
        head.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(head);

        if (caps != null && caps.limited) {
            TextView warn = UiHelper.text(this, getString(R.string.game_limited_note), 14, UiHelper.COL_WARN, UiHelper.TF_MEDIUM);
            warn.setLineSpacing(dp(4), 1f);
            warn.setPadding(0, dp(16), 0, 0);
            c.addView(warn);
        }
        TextView tip = UiHelper.text(this, caps != null ? caps.note : getString(R.string.dlg_tip_unknown),
            14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(0, dp(16), 0, 0);
        c.addView(tip);

        TextView rateLabel = UiHelper.overline(this, getString(R.string.dlg_rate_title), UiHelper.COL_DIM);
        rateLabel.setPadding(dp(2), dp(22), 0, dp(10));
        c.addView(rateLabel);
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.VERTICAL);
        seg.setBackground(UiHelper.pillBg(this, UiHelper.alpha(0xFF000000, UiHelper.LIGHT ? 0.05f : 0.28f), UiHelper.COL_OUTLINE, 16));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        List<TextView> opts = new ArrayList<>();
        int[] rates = FpsApplier.selectableRates(this);
        int[] values = new int[rates.length + 1];
        values[0] = 0;
        System.arraycopy(rates, 0, values, 1, rates.length);
        LinearLayout line = new LinearLayout(this);
        seg.addView(line);
        for (int val : values) {
            String label = val == 0 ? getString(R.string.dlg_rate_default, FpsApplier.getEffectiveTargetFps(this)) : String.valueOf(val);
            TextView o = UiHelper.text(this, label, 13.5f, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            o.setGravity(Gravity.CENTER);
            o.setSingleLine(true);
            o.setTag(val);
            o.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                FpsApplier.setGameFps(this, e.packageName, val);
                styleOptions(opts, val);
                bindSub(e);
                tagLine.setText(e.sub.getText());
                android.widget.Toast.makeText(this, val == 0
                    ? getString(R.string.game_rate_default, e.label)
                    : getString(R.string.game_rate_saved, e.label, val), android.widget.Toast.LENGTH_SHORT).show();
                appendLog(e.packageName + ": " + (val == 0 ? label : val + "Hz"));
                if (selectedPackages.contains(e.packageName)) applyNow(false, getString(R.string.dlg_rate_title));
            });
            line.addView(o, new LinearLayout.LayoutParams(0, dp(40), 1f));
            if (val == 0) {   // its own line: beside the rates it is cut off in some languages
                line = new LinearLayout(this);
                seg.addView(line);
            }
            opts.add(o);
        }
        styleOptions(opts, FpsApplier.getGameFps(this, e.packageName));
        c.addView(seg, UiHelper.matchWrap(this, 0));

        View community = Community.card(this, e.packageName);
        if (community != null) c.addView(community);
        GamePages.gameSection(this, c, e.packageName);
        Plus.gameSheet(this, c, e.packageName, e.label, e.icon);

        TextView report = UiHelper.button(this, getString(R.string.check_game_help), R.drawable.ui_gauge, false, v -> {
            holder[0].dismiss();
            showGameCheck(e);
        });
        ((LinearLayout.LayoutParams) report.getLayoutParams()).topMargin = dp(10);
        c.addView(report);
        TextView close = UiHelper.button(this, getString(R.string.dlg_close), 0, false, v -> holder[0].dismiss());
        close.setBackground(UiHelper.ripple(this, null, 18));
        close.setTextColor(UiHelper.COL_MUTED);
        ((LinearLayout.LayoutParams) close.getLayoutParams()).topMargin = dp(4);
        c.addView(close);

        holder[0] = Subpages.page(this, c);
        holder[0].show();
    }

    void styleOptions(List<TextView> opts, int selected) {
        for (TextView o : opts) {
            boolean on = (Integer) o.getTag() == selected;
            o.setTextColor(on ? UiHelper.COL_ON_PRIMARY : UiHelper.COL_MUTED);
            o.setBackground(on ? UiHelper.gradientBg(this, 12, UiHelper.COL_FILL, UiHelper.COL_FILL_2)
                : UiHelper.ripple(this, null, 12));
        }
    }

    private void pickGameToCheck() {
        List<AppEntry> candidates = new ArrayList<>();
        for (AppEntry entry : allApps) {
            if (selectedPackages.contains(entry.packageName)) candidates.add(entry);
        }
        if (candidates.isEmpty()) {
            openApps();
            return;
        }
        String[] labels = new String[candidates.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = candidates.get(i).label;
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(R.string.check_game_help)
            .setItems(labels, (dialog, index) -> showGameCheck(candidates.get(index)))
            .setNegativeButton(R.string.check_browse_apps, (dialog, which) -> openApps())
            .show();
    }

    private void showGameCheck(AppEntry e) {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(UiHelper.text(this, e.label, 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        boolean selected = selectedPackages.contains(e.packageName);
        boolean pkOk = FpsApplier.isSupported(this);
        GameCaps.Info caps = GameCaps.get(e.packageName);
        TextView summary = UiHelper.text(this, gameRequestStatus(e), 14, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        summary.setLineSpacing(dp(4), 1f);
        content.addView(summary, UiHelper.matchWrap(this, 12));
        FpsApplier.SentRequest sent = FpsApplier.lastRequest(this, e.packageName);
        int guidance = !pkOk ? R.string.health_unsupported_body
            : !selected ? R.string.game_check_select_guide
            : (caps != null && caps.cap == GameCaps.MAX_60) ? R.string.game_check_capped60_guide
            : sent == null ? R.string.game_check_apply_guide : R.string.game_check_play_guide;
        TextView guideText = UiHelper.text(this, getString(guidance), 13,
            (!pkOk || (caps != null && caps.cap == GameCaps.MAX_60)) ? UiHelper.COL_WARN : UiHelper.COL_MUTED,
            UiHelper.TF_REGULAR);
        guideText.setLineSpacing(dp(3), 1f);
        content.addView(guideText, UiHelper.matchWrap(this, 10));
        if (caps != null && caps.limited) {
            TextView warn = UiHelper.text(this, getString(R.string.game_limited_note), 13, UiHelper.COL_WARN, UiHelper.TF_REGULAR);
            warn.setLineSpacing(dp(3), 1f);
            content.addView(warn, UiHelper.matchWrap(this, 10));
        }

        // Pre-flight reminders for common false "Stuck at 60" causes
        StringBuilder preflight = new StringBuilder();
        if (pkOk) {
            if (FpsApplier.isBatterySaverOn(this)) {
                preflight.append("\u2022 ").append(getString(R.string.preflight_battery_saver)).append("\n");
            }
            int sysRate = FpsApplier.getSystemRefreshSetting(this);
            int maxHz = FpsApplier.getMaxSupportedFps(this);
            boolean xiaomi = Backend.other(this) == null;   // the next hints are about HyperOS
            if (xiaomi && sysRate <= 0) {
                preflight.append("\u2022 ").append(getString(R.string.preflight_refresh_unknown)).append("\n");
            } else if (xiaomi && sysRate < maxHz) {
                preflight.append("\u2022 ").append(getString(R.string.preflight_refresh_low, sysRate, maxHz)).append("\n");
            }
            if (xiaomi) preflight.append("\u2022 ").append(getString(R.string.preflight_gameturbo));
            if (preflight.length() > 0) {
                TextView preView = UiHelper.text(this, preflight.toString().trim(), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
                preView.setLineSpacing(dp(3), 1f);
                content.addView(preView, UiHelper.matchWrap(this, 10));
            }
        }

        Subpages.Handle dialog = Subpages.page(this, content);
        if (pkOk) {
            content.addView(UiHelper.button(this, getString(R.string.dlg_report), R.drawable.ui_flag, true, v -> {
                dialog.dismiss();
                showReportSheet(e);
            }), UiHelper.matchWrap(this, 16));
        } else {
            TextView close = UiHelper.button(this, getString(R.string.dlg_close), 0, false, v -> dialog.dismiss());
            content.addView(close, UiHelper.matchWrap(this, 16));
        }
        dialog.show();
    }

    private String gameRequestStatus(AppEntry e) { return gameRequestStatus(this, e); }

    /** Reports are read by people and by the reply bot, so they stay in English whatever the app's language is. */
    static android.content.Context english(android.content.Context c) {
        android.content.res.Configuration conf = new android.content.res.Configuration(c.getResources().getConfiguration());
        conf.setLocale(Locale.US);
        return c.createConfigurationContext(conf);
    }

    private String gameRequestStatus(android.content.Context words, AppEntry e) {
        boolean selected = selectedPackages.contains(e.packageName);
        FpsApplier.SentRequest sent = FpsApplier.lastRequest(this, e.packageName);
        String status = selected
            ? words.getString(R.string.game_check_selected, FpsApplier.getEffectiveGameFps(this, e.packageName))
            : words.getString(R.string.game_check_unselected);
        if (sent == null) return status + "\n" + words.getString(R.string.game_check_no_request);
        long elapsed = (android.os.SystemClock.elapsedRealtime() - sent.sentAt) / 1000;
        return status + "\n" + words.getString(R.string.game_check_last_request, sent.rate, elapsed);
    }

    /** "Stuck at 60" only makes sense when the game is ticked, can go higher, and a request above 60 was sent. */
    static boolean canReportStuck(boolean selected, boolean cap60, int rate, FpsApplier.SentRequest sent) {
        return selected && !cap60 && rate > 60 && sent != null && sent.rate > 60;
    }

    /** "90/120 works" needs a ticked game that can go higher, a rate above 60, and no check that saw the display stay at 60. */
    static boolean canReportWorks(boolean selected, boolean cap60, int rate, int checkTarget, int checkDisplay) {
        return selected && !cap60 && rate > 60 && !(checkTarget > 60 && checkDisplay > 0 && checkDisplay <= 61);
    }

    private void showReportSheet(AppEntry e) {
        if (!FpsApplier.isSupported(this)) {
            Toast.makeText(this, getString(R.string.report_blocked_unsupported), Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        TextView q = UiHelper.text(this, getString(R.string.report_q, e.label), 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        q.setPadding(dp(2), 0, 0, dp(10));
        c.addView(q);
        GameCaps.Info caps = GameCaps.get(e.packageName);
        boolean selected = selectedPackages.contains(e.packageName);
        boolean cap60 = caps != null && caps.cap == GameCaps.MAX_60;
        int rate = FpsApplier.getEffectiveGameFps(this, e.packageName);
        FpsApplier.SentRequest sent = FpsApplier.lastRequest(this, e.packageName);
        boolean stuckPossible = canReportStuck(selected, cap60, rate, sent);
        if (!stuckPossible) {
            int next = !selected ? R.string.report_warn_unselected
                : cap60 ? R.string.game_check_capped60_guide
                : rate <= 60 ? R.string.report_next_pick_rate
                : R.string.game_check_apply_guide;
            TextView warn = UiHelper.text(this, getString(next), 12.5f, UiHelper.COL_WARN, UiHelper.TF_MEDIUM);
            warn.setPadding(dp(2), 0, 0, dp(12));
            c.addView(warn);
        }
        int[] labels = {R.string.report_yes, R.string.report_no, R.string.report_unsure};
        String[] results = {"Works above 60", "Stuck at 60", "Not sure"};
        int[] icons = {R.drawable.ui_check, R.drawable.ui_flag, R.drawable.ui_info};
        for (int i = 0; i < 3; i++) {
            if (i == 0 && !canReportWorks(selected, cap60, rate, checkResultTarget, checkDisplayHz)) continue;   // not possible, or not Hyper120's doing
            if (i == 1 && !stuckPossible) continue;   // nothing above 60 was asked for, so it cannot be stuck
            final String result = results[i];
            TextView b = UiHelper.button(this, getString(labels[i]), icons[i], i == 0, v -> {
                holder[0].dismiss();
                openGameReport(e, result);
            });
            if (i > 0) ((LinearLayout.LayoutParams) b.getLayoutParams()).topMargin = dp(10);
            c.addView(b);
        }
        holder[0] = UiHelper.sheet(this, c);
        holder[0].show();
    }

    /** Many games never set a category, so only one that says it is something else counts as an app. */
    private boolean knownAsApp(AppEntry e) {
        try {
            return e.isSmartApp || getPackageManager().getApplicationInfo(e.packageName, 0).category != ApplicationInfo.CATEGORY_UNDEFINED;
        } catch (PackageManager.NameNotFoundException gone) {
            return e.isSmartApp;
        }
    }

    /** Opens a GitHub issue pre-filled with the game, the result and this phone's ROM details. */
    private void openGameReport(AppEntry e, String result) {
        if (!FpsApplier.isSupported(this)) {
            Toast.makeText(this, getString(R.string.report_blocked_unsupported), Toast.LENGTH_LONG).show();
            return;
        }
        String gameVer = "?";
        try {
            gameVer = getPackageManager().getPackageInfo(e.packageName, 0).versionName;
        } catch (Exception ignored) {
        }
        GameCaps.Info caps = GameCaps.get(e.packageName);
        String title = (e.isGame || !knownAsApp(e) ? "[Game] " : "[App] ") + e.label + " - " + result + " - " + FpsApplier.modelName()
            + " (" + FpsApplier.romRegion() + ")";
        String body = "### Game\n" + e.label + " (`" + e.packageName + "` v" + gameVer + ")\n"
            + "Listed as: " + (caps == null ? "not in list" : caps.cap + " max") + "\n"
            + gameRequestStatus(english(this), e) + "\n\n"
            + "### Result\n" + result + "\n\n"
            + "### Device\n```\n" + FpsApplier.deviceReport(this) + "\n```\n\n"
            + "### Notes\n- FPS options shown in the game:\n- Selected FPS option, graphics preset and game mode:"
            + "\n- Observed gameplay FPS and measurement tool:\n- Low immediately or drops after a few minutes?:\n"
            + "- Hyper120 display test: " + (checkResultTarget > 0
                ? String.format(Locale.US, "requested %d Hz | display %d Hz | Hyper120 test %.1f FPS",
                    checkResultTarget, checkDisplayHz, checkMeasuredFps) : "not run for current target") + "\n"
            + FpsApplier.backgroundReport(this)
            + (result.equals("Not sure") || Backend.other(this) != null && FpsApplier.sendRefusal(this) != null ? "" : Community.reportBlock(this, e.packageName, result.startsWith("Works")));
        Plus.report(this, title, body);
    }

    private void styleCheck(AppEntry e, boolean animate) {
        boolean on = selectedPackages.contains(e.packageName);
        e.settings.setVisibility(e.isGame || on ? View.VISIBLE : View.GONE);
        GradientDrawable d;
        if (on) {
            d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{UiHelper.COL_FILL, UiHelper.COL_FILL_2});
        } else {
            d = new GradientDrawable();
            d.setColor(0);
            d.setStroke(dp(2), UiHelper.LIGHT ? 0xFFC3CAD6 : 0xFF323B4E);
        }
        d.setShape(GradientDrawable.OVAL);
        e.check.setBackground(d);
        e.check.getChildAt(0).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        if (animate) {
            e.check.setScaleX(0.7f);
            e.check.setScaleY(0.7f);
            e.check.animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(new OvershootInterpolator(2.5f)).start();
        }
    }

    // ---------------------------------------------------------------- apply

    private void syncServiceState(boolean enabled) {
        Intent svc = new Intent(this, Auto120Service.class);
        if (enabled) Auto120Service.start(this);
        else stopService(svc);
    }

    void applyNow(boolean animateBtn, String reason) {
        FpsApplier.ApplyResult res = FpsApplier.apply120Hz(this, selectedPackages);
        updateStatusChip(res.powerKeeperFound);
        appCountText.setText(getResources().getQuantityString(R.plurals.apps_count, res.count, res.count));
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        lastApplied.setText(res.refused ? getString(R.string.health_refused_title)
            : res.powerKeeperFound
            ? getString(R.string.last_sent, res.fps, res.count, ts)
            : getString(R.string.pk_not_found_long));
        updateHealth();

        String preview = "";
        if (!res.packages.isEmpty()) {
            int show = Math.min(2, res.packages.size());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < show; i++) {
                if (i > 0) sb.append(", ");
                sb.append(res.packages.get(i));
            }
            if (res.packages.size() > show) sb.append(" +").append(res.packages.size() - show);
            preview = " [" + sb + "]";
        }
        appendLog(reason + ": " + res.fps + "Hz → " + getResources().getQuantityString(R.plurals.apps_count, res.count, res.count)
            + (res.refused ? " (" + getString(R.string.health_refused_title) + ")"
                : res.powerKeeperFound ? "" : " (" + getString(R.string.chip_pk_missing) + ")") + preview);

        if (animateBtn && check == null) animateApplyButton(res);   // a running check owns the button
        Hyper120Widget.updateAll(this);
    }

    private void animateApplyButton(FpsApplier.ApplyResult res) {
        ui.removeCallbacks(resetBtnRunnable);
        applyBtn.animate().cancel();
        applyBtn.setScaleX(0.96f);
        applyBtn.setScaleY(0.96f);
        applyBtn.animate().scaleX(1f).scaleY(1f).setDuration(240)
            .setInterpolator(new DecelerateInterpolator()).start();
        if (res.powerKeeperFound && !res.refused) {
            applyBtn.setText(getString(R.string.btn_sent, res.fps, res.count));
            setButtonIcon(R.drawable.ui_check);
            applyBtn.setBackground(UiHelper.ripple(this,
                UiHelper.gradientBg(this, 18, UiHelper.COL_FILL_TEAL, 0xFF5EEAD4), 18));
        } else {
            applyBtn.setText(getString(res.refused ? R.string.health_refused_title : R.string.btn_pk_not_found));
            applyBtn.setBackground(UiHelper.ripple(this,
                UiHelper.gradientBg(this, 18, UiHelper.COL_WARN, 0xFFFCD34D), 18));
        }
        ui.postDelayed(resetBtnRunnable, 1500);
    }

    // ---------------------------------------------------------------- apply check

    /**
     * After Apply: sends the same rate to Hyper120 itself, asks for that display mode on this window,
     * keeps the button animating (HyperOS drops the rate on a still screen) and times every frame.
     * The median over ~1.6 s shows whether the phone really switched.
     */
    private final class OverrideCheck implements android.view.Choreographer.FrameCallback {
        final int fps;
        final int resends;   // how many times this Apply was already sent again
        final long[] dts = new long[600];
        int n = 0;
        long last = 0, start = 0;
        boolean done = false;
        android.animation.ValueAnimator anim;

        OverrideCheck(int fps, int resends) {
            this.fps = fps;
            this.resends = resends;
        }

        void begin() {
            FpsApplier.applyTargetFps(HomeActivity.this, java.util.Collections.singleton(getPackageName()), fps);
            setWindowRate(fps);
            ui.removeCallbacks(resetBtnRunnable);
            applyBtn.setText(getString(R.string.check_running, fps));
            setButtonIcon(R.drawable.ui_gauge);
            android.graphics.drawable.ClipDrawable fill = new android.graphics.drawable.ClipDrawable(
                UiHelper.gradientBg(HomeActivity.this, 18, UiHelper.COL_FILL, UiHelper.COL_FILL_2), Gravity.START,
                android.graphics.drawable.ClipDrawable.HORIZONTAL);
            applyBtn.setBackground(new android.graphics.drawable.LayerDrawable(new Drawable[]{
                UiHelper.gradientBg(HomeActivity.this, 18, UiHelper.alpha(UiHelper.COL_PRIMARY, 0.45f), UiHelper.alpha(UiHelper.COL_ACCENT_2, 0.45f)), fill}));
            anim = android.animation.ValueAnimator.ofInt(0, 10000);
            anim.setDuration(2400);
            anim.addUpdateListener(a -> fill.setLevel((Integer) a.getAnimatedValue()));
            anim.start();
            android.view.Choreographer.getInstance().postFrameCallback(this);
        }

        void cancel() {
            done = true;
            if (anim != null) anim.cancel();
            android.view.Choreographer.getInstance().removeFrameCallback(this);
            setWindowRate(0);
            FpsApplier.endTest(HomeActivity.this);   // give the test rate back
        }

        @Override
        public void doFrame(long t) {
            if (done) return;
            if (start == 0) start = t;
            if (t - start > 700_000_000L && last != 0) {      // skip the mode switch
                long dt = t - last;
                if (dt > 0 && dt < 250_000_000L && n < dts.length) dts[n++] = dt;
            }
            last = t;
            if (t - start >= 2_300_000_000L) {
                android.view.Display display = getWindowManager().getDefaultDisplay();
                int displayHz = Math.round(display.getMode().getRefreshRate());
                cancel();
                float measured = 0;
                if (n >= 10) {
                    long[] s = java.util.Arrays.copyOf(dts, n);
                    java.util.Arrays.sort(s);
                    measured = 1_000_000_000f / s[n / 2];
                }
                if (Backend.refused(HomeActivity.this)) {
                    check = null;
                    resetApplyButton();
                    updateHealth();   // says why
                    return;
                }
                if (resendAfter(checkVerdict(fps, displayHz, measured), resends,
                        Backend.other(HomeActivity.this) != null, FpsApplier.isRateLocked(HomeActivity.this, fps))) {
                    applyNow(false, getString(R.string.btn_apply, fps));
                    if (FpsApplier.sendRefusal(HomeActivity.this) != null) {   // refused this time: nothing to measure
                        check = null;
                        resetApplyButton();
                        return;
                    }
                    check = new OverrideCheck(fps, resends + 1);
                    check.begin();
                    return;
                }
                onCheckDone(fps, displayHz, measured);
                return;
            }
            android.view.Choreographer.getInstance().postFrameCallback(this);
        }
    }

    private void setWindowRate(int target) {
        int fps = Backend.windowRate(this, target);
        try {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = 0;
            lp.preferredRefreshRate = 0;
            if (fps > 0) {
                android.view.Display d = getWindowManager().getDefaultDisplay();
                android.view.Display.Mode cur = d.getMode();
                for (android.view.Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && Math.round(m.getRefreshRate()) == fps) {
                        lp.preferredDisplayModeId = m.getModeId();
                    }
                }
                lp.preferredRefreshRate = fps;
            }
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    private void startCheck() {
        cancelApplyCheck();
        checkResultTarget = 0;
        updateSegments();
        int fps = FpsApplier.getEffectiveTargetFps(this);
        // A refused request means there is nothing to measure.
        if (!FpsApplier.isSupported(this) || Backend.blocked(this)) return;
        if (Backend.other(this) == null && FpsApplier.sendRefusal(this) != null) return;
        check = new OverrideCheck(fps, 0);
        check.begin();
    }

    static final int CHECK_FAIL = 0, CHECK_PARTIAL = 1, CHECK_VERIFIED = 2;

    /** Verified: the asked rate was reached. Partial: a lower high rate (90+) was reached and measured. */
    static int checkVerdict(int requested, int displayHz, float measured) {
        if (displayHz >= requested - 1 && measured >= requested * 0.95f) return CHECK_VERIFIED;
        if (displayHz >= 90 && displayHz < requested - 1 && measured >= displayHz * 0.95f) return CHECK_PARTIAL;
        return CHECK_FAIL;
    }

    static final int MAX_RESENDS = 2;

    /** PowerKeeper sometimes misses a request and takes the same one a moment later, so ask again before saying it failed. */
    static boolean resendAfter(int verdict, int resends, boolean otherBrand, boolean rateLocked) {
        return verdict == CHECK_FAIL && resends < MAX_RESENDS && !otherBrand && !rateLocked;
    }

    /** The phone's own refresh setting is below what was asked, so raising it may unlock the rate. */
    static boolean phoneSettingBelow(int requested, int phoneSetting) {
        return phoneSetting > 0 && phoneSetting < requested;
    }

    private void onCheckDone(int fps, int displayHz, float measured) {
        check = null;
        boolean ignored = Backend.ignored(this, fps, displayHz);
        int verdict = ignored ? CHECK_FAIL : checkVerdict(fps, displayHz, measured);
        boolean verified = verdict == CHECK_VERIFIED;
        boolean partial = verdict == CHECK_PARTIAL;
        boolean raiseSetting = partial && phoneSettingBelow(fps, FpsApplier.getSystemRefreshSetting(this));
        appendLog(getString(R.string.log_check, fps, displayHz, measured));
        resetApplyButton();

        int accent = verified ? UiHelper.COL_TEAL : UiHelper.COL_WARN;
        checkBox.removeAllViews();
        checkBox.setPadding(dp(14), dp(14), dp(14), dp(6));
        checkBox.setBackground(UiHelper.pillBg(this, UiHelper.alpha(accent, 0.07f),
            UiHelper.alpha(accent, 0.30f), 16));

        TextView heading = UiHelper.text(this, verified ? getString(R.string.check_verified)
            : partial ? getString(R.string.check_partial_title, displayHz, fps)
            : getString(R.string.check_fail_title_unknown, fps), 15, accent, UiHelper.TF_BOLD);
        Drawable icon = getDrawable(verified ? R.drawable.ui_check : R.drawable.ui_info).mutate();
        icon.setTint(accent);
        icon.setBounds(0, 0, dp(16), dp(16));
        heading.setCompoundDrawablesRelative(icon, null, null, null);
        heading.setCompoundDrawablePadding(dp(8));
        checkBox.addView(heading, UiHelper.matchWrap(this, 0));

        TextView details = UiHelper.text(this, getString(R.string.check_result_modes, fps, displayHz)
            + "\n" + (measured > 0 ? getString(R.string.check_measured, measured)
                : getString(R.string.check_measurement_missing)),
            13, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
        details.setLineSpacing(dp(4), 1f);
        checkBox.addView(details, UiHelper.matchWrap(this, 8));

        boolean refreshLow = FpsApplier.isRateLocked(this, fps);
        int bodyRes = verified ? R.string.check_result_scope
            : partial ? (raiseSetting ? R.string.check_partial_raise : R.string.check_partial_choose)
            : refreshLow ? R.string.check_fail_refresh : ignored ? R.string.brand_refused_body : R.string.check_fail_body;
        TextView body = UiHelper.text(this, partial && !raiseSetting ? getString(bodyRes, displayHz) : getString(bodyRes),
            13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        body.setLineSpacing(dp(3), 1f);
        checkBox.addView(body, UiHelper.matchWrap(this, 8));

        if (!verified) {
            if (raiseSetting) addCheckAction(R.string.health_open_display, v -> UiHelper.openDisplaySettings(this));
            else if (partial) { /* the lower rate worked: nothing to report */ }
            else if (refreshLow) addCheckAction(R.string.health_open_display, v -> UiHelper.openDisplaySettings(this));
            else addCheckAction(R.string.check_report, v -> reportCheck(fps, displayHz, measured));
        } else {
            FpsApplier.recordVerifiedWorking(this);
            Plus.verified(this);
            if (!Plus.STORE && FpsApplier.shouldShowCoffeePrompt(this)) {
                ui.postDelayed(() -> {
                    if (!isFinishing() && !isDestroyed()) showCoffeeSheet();
                }, 1400L);
            }
        }
        addCheckAction(R.string.check_game_help, v -> pickGameToCheck());
        checkResultTarget = fps;
        checkDisplayHz = displayHz;
        checkMeasuredFps = measured;
        checkBox.setVisibility(View.VISIBLE);
    }

    /** GitHub build only: Google Play payments must go through Play Billing. */
    private void showCoffeeSheet() {
        final android.app.Dialog[] holder = new android.app.Dialog[1];
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);

        SadCoffeeView art = new SadCoffeeView(this);
        c.addView(art, new LinearLayout.LayoutParams(dp(140), dp(126)));

        TextView pill = UiHelper.chip(this, getString(R.string.coffee_chip_1usd), UiHelper.COL_COFFEE_BG);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = dp(2);
        c.addView(pill, pp);

        TextView t = UiHelper.text(this, getString(R.string.coffee_prompt_title), 22, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(8));
        c.addView(t);

        TextView b = UiHelper.text(this, getString(R.string.coffee_prompt_body),
            14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        b.setGravity(Gravity.CENTER);
        b.setLineSpacing(dp(4), 1f);
        b.setPadding(dp(4), 0, dp(4), 0);
        c.addView(b);

        TextView support = UiHelper.button(this, getString(R.string.coffee_cta_1usd), R.drawable.ui_coffee, true, v -> {
            FpsApplier.dismissCoffeePrompt(this);
            holder[0].dismiss();
            UiHelper.openUrl(this, UiHelper.BUY_ME_A_COFFEE_URL);
        });
        support.setTextColor(0xFF1A1200);
        support.setBackground(UiHelper.ripple(this,
            UiHelper.gradientBg(this, 18, UiHelper.COL_COFFEE_BG, 0xFFFDE047), 18));
        android.graphics.drawable.Drawable[] d = support.getCompoundDrawables();
        if (d[0] != null) d[0].setTint(0xFF1A1200);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        sp.topMargin = dp(20);
        c.addView(support, sp);

        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(UiHelper.matchWrap(this, 8));
        TextView later = UiHelper.button(this, getString(R.string.upd_later), 0, false, v -> {
            FpsApplier.snoozeCoffeePrompt(this);
            holder[0].dismiss();
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp1.rightMargin = dp(5);
        row.addView(later, lp1);

        TextView never = UiHelper.button(this, getString(R.string.coffee_dont_ask), 0, false, v -> {
            FpsApplier.dismissCoffeePrompt(this);
            holder[0].dismiss();
        });
        never.setTextColor(UiHelper.COL_MUTED);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp2.leftMargin = dp(5);
        row.addView(never, lp2);
        c.addView(row);

        holder[0] = UiHelper.popup(this, c);
        holder[0].show();
    }

    private void addCheckAction(int label, View.OnClickListener onClick) {
        TextView action = UiHelper.text(this, getString(label), 13, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
        action.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        action.setMinHeight(dp(48));
        action.setPadding(0, dp(8), 0, dp(8));
        action.setBackground(UiHelper.ripple(this, null, 8));
        action.setOnClickListener(onClick);
        checkBox.addView(action, UiHelper.matchWrap(this, 0));
    }

    private void reportCheck(int fps, int displayHz, float measured) {
        try {
            String title = "[Compatibility] " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + " (" + android.os.Build.DEVICE + ") - Apply check: " + Math.round(measured) + " FPS at " + fps + "Hz";
            String body = "### Device & check result\n```\n" + FpsApplier.deviceReport(this) + "\n"
                + String.format(Locale.US, "Apply check: requested %dHz | display mode %dHz | Hyper120 test %.1f FPS (median)",
                    fps, displayHz, measured)
                + "\n```\n\n### Games tested & notes\n- Autostart ON & Battery saver = No restrictions?\n- Games tested:\n"
                + FpsApplier.backgroundReport(this);
            Plus.report(this, title, body);
        } catch (Exception e) {
            Plus.report(this, null, null);
        }
    }

    /** Goes to About and opens the FAQ there. */
    private void openFaq() {
        showTab(TAB_ABOUT);
        aboutPage.openFaq();
    }

    private void scrollTo(View section) {
        if (mainScroll == null || section == null) return;
        mainScroll.post(() -> {
            int[] slot = new int[2], sv = new int[2];
            section.getLocationOnScreen(slot);
            mainScroll.getLocationOnScreen(sv);
            int y = mainScroll.getScrollY() + slot[1] - sv[1] - dp(16);
            mainScroll.smoothScrollTo(0, Math.max(0, y));
        });
    }

    private void resetApplyButton() {
        applyBtn.setText(getString(R.string.btn_apply, FpsApplier.getEffectiveTargetFps(this)));
        setButtonIcon(R.drawable.ui_zap);
        UiHelper.styleButton(this, applyBtn, true);
    }

    private void setButtonIcon(int res) {
        Drawable d = getDrawable(res).mutate();
        d.setTint(UiHelper.COL_ON_PRIMARY);
        d.setBounds(0, 0, dp(18), dp(18));
        applyBtn.setCompoundDrawables(d, null, null, null);
    }

    private void logSwitch(int name, boolean on) {
        appendLog(getString(name) + ": " + getString(on ? R.string.widget_status_on : R.string.widget_status_off));
    }

    void appendLog(String msg) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        logLines.addLast(ts + "  " + msg);
        while (logLines.size() > 6) logLines.removeFirst();
        if (aboutPage != null) aboutPage.refreshLog();
    }

    int dp(float v) {
        return UiHelper.dp(this, v);
    }
}
