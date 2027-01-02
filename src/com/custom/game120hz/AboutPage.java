package com.custom.game120hz;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * About tab, about one screen: header, support, appearance, a Help card, a More card and the links.
 * The details open as subpages out of their rows: supporter tiers, codes and restore (Play; the GitHub
 * build has its game row on the page), FAQ, What's new, backup (Play), automation, activity log and
 * privacy. The GitHub build also checks for updates here.
 */
final class AboutPage {
    private static final String PRIVACY_URL = "https://hyper120.aten-systems.site/privacy.html";
    private static final String SITE_URL = "https://hyper120.aten-systems.site/";
    private static final String XDA_URL = "https://xdaforums.com/search/?q=Hyper120";
    private static final String REDDIT_URL = "https://www.reddit.com/r/hyper120/";
    private final Activity a;
    private final LogSource log;
    private boolean checking = false;
    private String updateUrl = null;

    /** The live activity log lives in HomeActivity; About shows it. */
    interface LogSource { String text(); }

    AboutPage(Activity a, LogSource log) {
        this.a = a;
        this.log = log;
    }

    View build() {
        String currentVer = UiHelper.appVersion(a);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        // Compact header: icon, name, version + flavour
        LinearLayout hero = new LinearLayout(a);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(4), dp(4), dp(4), dp(4));
        ImageView icon = new ImageView(a);
        icon.setImageResource(Plus.iconPreview(a));
        hero.addView(icon, new LinearLayout.LayoutParams(dp(60), dp(60)));
        LinearLayout hc = new LinearLayout(a);
        hc.setOrientation(LinearLayout.VERTICAL);
        hc.setPadding(dp(14), 0, 0, 0);
        hc.addView(UiHelper.text(a, a.getString(R.string.app_name), 26, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        LinearLayout chips = new LinearLayout(a);
        chips.setPadding(0, dp(8), 0, 0);
        chips.addView(Tabs.chip(a, a.getString(R.string.about_version, currentVer), UiHelper.COL_TEAL));
        chips.addView(Tabs.chip(a, a.getString(Plus.STORE ? R.string.about_flavor_play : R.string.about_flavor_github), UiHelper.COL_PRIMARY));
        hc.addView(chips);
        hero.addView(hc, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(hero);

        View support = Plus.supportRow(a, v -> open(R.string.about_section_plus, supportContent()));
        root.addView(support != null ? support : gameCard());

        root.addView(sectionLabel(a.getString(R.string.about_appearance)));
        root.addView(appearanceContent());

        root.addView(sectionLabel(a.getString(R.string.about_section_help)));
        root.addView(helpContent());

        root.addView(sectionLabel(a.getString(R.string.about_more)));
        root.addView(moreContent(currentVer));

        root.addView(linkButtons());
        TextView footer = UiHelper.text(a, a.getString(R.string.about_footer), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(14), 0, 0);
        root.addView(footer, UiHelper.matchWrap(a, 0));
        return root;
    }

    /** Small glass buttons in one row. */
    private View linkButtons() {
        LinearLayout row = new LinearLayout(a);
        row.setLayoutParams(UiHelper.matchWrap(a, 16));
        // Play links only to our help page and email: the other places offer downloads outside the store
        Object[][] items = Plus.STORE ? new Object[][]{
            {R.drawable.ui_info, a.getString(R.string.about_faq), Plus.HELP_URL, UiHelper.COL_PRIMARY},
            {R.drawable.ui_share, "Email", (Runnable) () -> Plus.report(a, null, null), 0xFFA5B4FC},
        } : new Object[][]{
            {R.drawable.ui_code, "GitHub", UiHelper.GITHUB_REPO_URL, 0xFFA5B4FC},
            {R.drawable.ui_display, a.getString(R.string.about_website), SITE_URL, UiHelper.COL_PRIMARY},
            {R.drawable.ui_share, "XDA", XDA_URL, 0xFFF59E0B},
            {R.drawable.ui_share, "Reddit", REDDIT_URL, 0xFFFF5700},
        };
        for (int i = 0; i < items.length; i++) {
            final Object to = items[i][2];   // a link, or something to run
            LinearLayout b = new LinearLayout(a);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(10), 0, dp(9));
            b.setBackground(UiHelper.ripple(a, UiHelper.glass(a, 18), 18));
            b.addView(UiHelper.icon(a, (Integer) items[i][0], (Integer) items[i][3], 22));
            TextView t = UiHelper.text(a, (String) items[i][1], 12, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
            t.setPadding(0, dp(6), 0, 0);
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            b.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            b.setOnClickListener(v -> {
                if (to instanceof Runnable) ((Runnable) to).run();
                else UiHelper.openUrl(a, (String) to);
            });
            Motion.pressable(b, 0.94f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = dp(10);
            row.addView(b, lp);
        }
        return row;
    }

    private Subpages.Handle open(int title, View content) {
        return Tabs.sheet(a, a.getString(title), content);
    }

    /** A grouped card of one-line rows. */
    private LinearLayout group() {
        LinearLayout c = UiHelper.card(a);
        c.setLayoutParams(UiHelper.matchWrap(a, 8));
        c.setPadding(dp(14), dp(3), dp(14), dp(3));
        return c;
    }

    /** Adds a compact row: icon, title, a short value if any, chevron. */
    private void item(LinearLayout card, int icon, int color, CharSequence title, String value, View.OnClickListener l) {
        LinearLayout end = new LinearLayout(a);
        end.setGravity(Gravity.CENTER_VERTICAL);
        if (value != null) {
            TextView v = UiHelper.text(a, value, 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            v.setSingleLine(true);
            v.setPadding(dp(10), 0, dp(6), 0);
            end.addView(v);
        }
        end.addView(UiHelper.icon(a, R.drawable.ui_chevron, UiHelper.COL_DIM, 18));
        compact(card, UiHelper.row(a, icon, color, title.toString(), null, end, l));
    }

    private void compact(LinearLayout card, LinearLayout row) {
        if (card.getChildCount() > 0) card.addView(UiHelper.divider(a, 50));
        row.setPadding(dp(4), dp(7), dp(4), dp(7));
        row.setMinimumHeight(dp(50));
        LinearLayout.LayoutParams badge = (LinearLayout.LayoutParams) row.getChildAt(0).getLayoutParams();
        badge.width = badge.height = dp(36);
        Motion.pressable(row, 0.98f);   // the subpage grows out of the pressed row
        card.addView(row);
    }

    private View helpContent() {
        LinearLayout help = group();
        int c = UiHelper.COL_PRIMARY;
        item(help, R.drawable.ui_phone, c, a.getString(R.string.about_guide_short), a.getString(R.string.about_guide_value),
            v -> a.startActivity(new Intent(a, OnboardingActivity.class)));
        if (a instanceof HomeActivity) item(help, R.drawable.ui_refresh, c, a.getString(R.string.help_tour), null,
            v -> ((HomeActivity) a).replayTour());
        if (android.os.Build.VERSION.SDK_INT >= 33) item(help, R.drawable.ui_zap, c, a.getString(R.string.help_tile), null,
            v -> addTile());
        item(help, R.drawable.ui_info, c, a.getString(R.string.about_faq_short),
            a.getString(R.string.about_faq_value, FaqData.items().size()), v -> openFaq());
        item(help, R.drawable.ui_settings, c, a.getString(R.string.about_appinfo_short), null,
            v -> UiHelper.openAppInfo(a));
        item(help, R.drawable.ui_grid, c, a.getString(R.string.about_widget_short), null, v -> addWidget());
        item(help, R.drawable.ui_flag, c, a.getString(R.string.about_report_short), Plus.STORE ? null : "GitHub",
            v -> Plus.report(a, null, null));
        return help;
    }

    private View moreContent(String currentVer) {
        LinearLayout more = group();
        int c = UiHelper.COL_ACCENT_2;
        item(more, R.drawable.ui_star, c, a.getString(R.string.about_whats_new), currentVer,
            v -> open(R.string.about_whats_new, changelog()));
        if (Plus.STORE) {
            String lock = Plus.backupLocked(a) ? "\uD83D\uDD12 " : "";
            item(more, R.drawable.ui_copy, 0xFFFACC15, lock + a.getString(R.string.about_backup_short),
                a.getString(R.string.about_backup_value), v -> open(R.string.about_backup_short, Plus.backupSection(a)));
        }
        item(more, R.drawable.ui_code, c, a.getString(R.string.automation_title), "Tasker",
            v -> open(R.string.automation_title, automationContent()));
        item(more, R.drawable.ui_terminal, c, a.getString(R.string.tool_log), a.getString(R.string.about_log_value),
            v -> openLog());
        item(more, R.drawable.ui_shield, c, a.getString(R.string.about_privacy_short), a.getString(R.string.about_privacy_value),
            v -> open(R.string.about_privacy_short, privacyContent()));
        if (!Plus.STORE) {   // the Play build is updated by Google Play only
            final LinearLayout[] updateRow = new LinearLayout[1];
            updateRow[0] = UiHelper.row(a, R.drawable.ui_refresh, c,
                a.getString(R.string.about_update), a.getString(R.string.about_update_sub, currentVer), null,
                v -> checkForUpdates(updateRow[0], currentVer));
            compact(more, updateRow[0]);
        }
        return more;
    }

    /** The FAQ subpage; the home screen's "FAQ" health button lands here too. */
    void openFaq() {
        open(R.string.faq_title, faqContent());
    }

    private View faqContent() {
        LinearLayout faq = UiHelper.card(a);
        faq.setPadding(dp(16), dp(2), dp(16), dp(8));
        java.util.List<FaqData.Item> qa = FaqData.items();
        for (int i = 0; i < qa.size(); i++) {
            if (i > 0) faq.addView(UiHelper.divider(a, 0));
            faq.addView(UiHelper.faqItem(a, qa.get(i)));
        }
        TextView more = UiHelper.text(a, a.getString(R.string.faq_more), 13, UiHelper.COL_PRIMARY, UiHelper.TF_MEDIUM);
        more.setPadding(0, dp(12), 0, dp(6));
        more.setOnClickListener(v -> UiHelper.openUrl(a, Plus.HELP_URL));
        faq.addView(more);
        if (Plus.STORE) return faq;   // Play shows the honesty line under the tiers
        LinearLayout c = box();
        c.addView(faq);
        c.addView(honest());
        return c;
    }

    private TextView logText;   // set while the log subpage is open

    /** Shows what has happened since the log page was opened. */
    void refreshLog() {
        if (logText == null) return;
        String lt = log == null ? "" : log.text();
        logText.setText(lt.isEmpty() ? a.getString(R.string.log_empty) : lt);
    }

    private void openLog() {
        LinearLayout logCard = UiHelper.card(a);
        logCard.setBackground(UiHelper.pillBg(a, UiHelper.COL_LOG_BG, UiHelper.COL_OUTLINE, 20));
        TextView text = UiHelper.text(a, "", 11.5f, 0xFF9FB3C8, android.graphics.Typeface.MONOSPACE);
        text.setLineSpacing(dp(4), 1f);
        text.setTextIsSelectable(true);
        logCard.addView(text);
        logText = text;
        refreshLog();
        open(R.string.tool_log, logCard).setOnDismissListener(x -> {
            if (logText == text) logText = null;
        });
    }

    /** Liquid glass or Material, on one line. */
    private View styleRow() {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(4), dp(5), 0, dp(5));
        c.addView(UiHelper.text(a, a.getString(R.string.style_title), 15, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM), new LinearLayout.LayoutParams(0, -2, 1f));
        GlassSegment seg = new GlassSegment(a);
        int[] names = {R.string.glass_level, R.string.style_material};
        for (int i = 0; i < names.length; i++) {
            boolean material = i == 1;
            TextView t = UiHelper.text(a, a.getString(names[i]), 14, UiHelper.COL_MUTED, UiHelper.TF_MEDIUM);
            t.setSingleLine(true);
            t.setOnClickListener(v -> {
                if (Theme.material(a) == material) return;
                Motion.tick(v);
                Theme.setMaterial(a, material);
                a.recreate();
            });
            seg.add(t);
        }
        seg.setSelected(Theme.material(a) ? 1 : 0, false);
        c.addView(seg, new LinearLayout.LayoutParams(0, -2, 2.4f));
        return c;
    }

    private View appearanceContent() {
        LinearLayout look = group();
        look.addView(styleRow());
        look.addView(UiHelper.divider(a, 4));
        Switch light = UiHelper.styledSwitch(a);
        light.setChecked(Theme.light(a));
        light.setOnCheckedChangeListener((b, on) -> { Theme.setLight(a, on); a.recreate(); });
        LinearLayout lr = UiHelper.row(a, R.drawable.ui_sun, UiHelper.COL_WARN, a.getString(R.string.theme_light),
            a.getString(R.string.theme_light_sub), light, null);
        lr.setOnClickListener(v -> light.toggle());
        look.addView(lr);
        Plus.appearance(a, look);
        LinearLayout both = new LinearLayout(a);
        both.setOrientation(LinearLayout.VERTICAL);
        both.addView(look);
        both.addView(GlassSlider.card(a));
        return both;
    }

    /** Tasker / MacroDroid switch with the intent to copy. Off until the user turns it on. */
    private View automationContent() {
        LinearLayout card = UiHelper.card(a);
        card.setPadding(dp(14), dp(2), dp(14), dp(12));
        Switch on = UiHelper.styledSwitch(a);
        on.setChecked(AutomationReceiver.enabled(a));
        on.setOnCheckedChangeListener((b, v) -> AutomationReceiver.setEnabled(a, v));
        LinearLayout r = UiHelper.row(a, R.drawable.ui_code, UiHelper.COL_ACCENT_2, a.getString(R.string.automation_switch),
            a.getString(R.string.automation_sub), on, null);
        r.setOnClickListener(v -> on.toggle());
        card.addView(r);
        card.addView(ToolsTab.codeBlock(a, AutomationReceiver.EXAMPLE));
        return card;
    }

    private View gameCard() {
        LinearLayout game = group();
        compact(game, UiHelper.row(a, R.drawable.ui_gamepad, UiHelper.COL_COFFEE_BG,
            a.getString(R.string.game_title), a.getString(R.string.game_sub), null,
            v -> UiHelper.openUrl(a, UiHelper.GAME_URL)));
        return game;
    }

    /** The Play build's "Your support" subpage. */
    private View supportContent() {
        LinearLayout c = box();
        c.addView(Plus.supportSection(a));
        LinearLayout wall = box();   // stays empty, and invisible, until there are names
        Runnable fill = () -> {
            wall.removeAllViews();
            View w = Plus.setupWall(a);
            if (w != null) wall.addView(w);
        };
        fill.run();
        Plus.refreshWall(a, () -> { if (!a.isFinishing() && !a.isDestroyed()) fill.run(); });
        c.addView(wall);
        c.addView(honest());
        return c;
    }

    private View honest() {
        TextView honest = UiHelper.text(a, a.getString(R.string.plus_honest), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        honest.setLineSpacing(dp(2), 1f);
        honest.setPadding(dp(6), dp(10), dp(6), 0);
        return honest;
    }

    private View privacyContent() {
        LinearLayout c = box();
        TextView t = UiHelper.text(a, a.getString(R.string.about_ping_body), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(dp(2), dp(8), 0, 0);
        c.addView(t);
        LinearLayout links = group();
        item(links, R.drawable.ui_info, UiHelper.COL_PRIMARY, a.getString(R.string.about_privacy), null,
            v -> UiHelper.openUrl(a, PRIVACY_URL));
        c.addView(links);
        return c;
    }

    private LinearLayout box() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }


    /** This release, plus whatever this build adds to the list. */
    private View changelog() {
        LinearLayout c = UiHelper.card(a);
        int[][] versions = Plus.changelog(new int[]{R.string.cl_535_title, R.string.cl_535_1, R.string.cl_535_2}, new int[]{R.string.cl_534_title, R.string.cl_534_1, R.string.cl_534_2, R.string.cl_534_3, R.string.cl_534_4, R.string.cl_534_5}, new int[]{R.string.cl_533_title, R.string.cl_533_5, R.string.cl_533_1, R.string.cl_533_2, R.string.cl_533_3, R.string.cl_533_4}, new int[]{R.string.cl_532_title, R.string.cl_532_1, R.string.cl_532_2, R.string.cl_532_3, R.string.cl_532_4}, new int[]{R.string.cl_531_title, R.string.cl_531_1, R.string.cl_531_4, R.string.cl_531_2, R.string.cl_531_3}, new int[]{R.string.cl_53_title, R.string.cl_53_1, R.string.cl_53_2, R.string.cl_53_3, R.string.cl_53_4}, new int[]{R.string.cl_50_title, R.string.cl_50_1, R.string.cl_50_2, R.string.cl_50_3,
            R.string.cl_50_4, R.string.cl_50_5, R.string.cl_50_7, R.string.cl_50_8, R.string.cl_50_6});
        for (int v = 0; v < versions.length; v++) {
            TextView t = UiHelper.text(a, a.getString(versions[v][0]), 15, v == 0 ? UiHelper.COL_PRIMARY : UiHelper.COL_TEXT, UiHelper.TF_BOLD);
            if (v > 0) t.setPadding(0, dp(16), 0, 0);
            c.addView(t);
            LinearLayout items = new LinearLayout(a);
            items.setOrientation(LinearLayout.VERTICAL);
            for (int i = 1; i < versions[v].length; i++) {
                LinearLayout row = new LinearLayout(a);
                row.setPadding(0, dp(7), 0, 0);
                row.addView(UiHelper.text(a, "\u2022", 15, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD),
                    new LinearLayout.LayoutParams(dp(16), ViewGroup.LayoutParams.WRAP_CONTENT));
                TextView n = UiHelper.text(a, a.getString(versions[v][i]), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
                n.setLineSpacing(dp(2), 1f);
                row.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                items.addView(row);
            }
            if (v > 0) {   // older release collapsed behind its title
                items.setVisibility(View.GONE);
                t.setOnClickListener(x -> Motion.expand(items, items.getVisibility() != View.VISIBLE));
            }
            c.addView(items);
        }
        return c;
    }

    /** Android asks the user itself; when the tile is already there it says nothing, so the app does. */
    @android.annotation.TargetApi(33)
    private void addTile() {
        android.app.StatusBarManager bar = a.getSystemService(android.app.StatusBarManager.class);
        if (bar == null) return;
        bar.requestAddTileService(new android.content.ComponentName(a, Hyper120TileService.class), a.getString(R.string.app_name),
            android.graphics.drawable.Icon.createWithResource(a, R.drawable.ic_tile), a.getMainExecutor(), result -> {
                if (result == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                    android.widget.Toast.makeText(a, a.getString(R.string.help_tile_added), android.widget.Toast.LENGTH_SHORT).show();
            });
    }

    /** Pins the widget, or explains HyperOS's "Home screen shortcuts" permission first. */
    private void addWidget() {
        if (!Hyper120Widget.isMiuiShortcutAllowed(a)) {
            android.widget.LinearLayout c = new android.widget.LinearLayout(a);
            c.setOrientation(android.widget.LinearLayout.VERTICAL);
            final android.app.Dialog[] holder = new android.app.Dialog[1];
            TextView t = UiHelper.text(a, a.getString(R.string.widget_perm_title), 18, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
            c.addView(t);
            TextView b = UiHelper.text(a, a.getString(R.string.widget_perm_body), 14, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
            b.setLineSpacing(dp(4), 1f);
            b.setPadding(0, dp(12), 0, dp(18));
            c.addView(b);
            c.addView(UiHelper.button(a, a.getString(R.string.widget_perm_open), R.drawable.ui_settings, true, v -> {
                holder[0].dismiss();
                Hyper120Widget.openMiuiPermissions(a);
            }));
            TextView manual = UiHelper.button(a, a.getString(R.string.widget_perm_manual), 0, false, v -> {
                holder[0].dismiss();
                android.widget.Toast.makeText(a, a.getString(R.string.widget_pin_manual),
                    android.widget.Toast.LENGTH_LONG).show();
            });
            ((android.widget.LinearLayout.LayoutParams) manual.getLayoutParams()).topMargin = dp(10);
            c.addView(manual);
            holder[0] = UiHelper.popup(a, c);
            holder[0].show();
            return;
        }
        if (!Hyper120Widget.requestPin(a)) {
            android.widget.Toast.makeText(a, a.getString(R.string.widget_pin_manual),
                android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private View sectionLabel(String s) {
        TextView t = UiHelper.overline(a, s, UiHelper.COL_DIM);
        t.setPadding(dp(6), dp(18), 0, 0);
        return t;
    }

    private void checkForUpdates(LinearLayout row, String currentVer) {
        if (updateUrl != null) {
            UiHelper.openUrl(a, updateUrl);
            return;
        }
        if (checking) return;
        checking = true;
        TextView sub = UiHelper.subtitleOf(row);
        sub.setText(a.getString(R.string.upd_checking));
        sub.setTextColor(UiHelper.COL_MUTED);
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://api.github.com/repos/Rohan-Reyes/Hyper120/releases/latest");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "Hyper120/" + currentVer);
                if (conn.getResponseCode() != 200) throw new RuntimeException("HTTP " + conn.getResponseCode());
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject json = new JSONObject(sb.toString());
                String tag = json.optString("tag_name", "").replaceFirst("^v", "");
                String releaseUrl = json.optString("html_url", UiHelper.GITHUB_REPO_URL + "/releases/latest");
                String apkUrl = releaseUrl;
                JSONArray assets = json.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        if (a.optString("name", "").endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", releaseUrl);
                            break;
                        }
                    }
                }
                final String target = apkUrl;
                final boolean newer = UpdateChecker.compare(tag, currentVer) > 0;
                main.post(() -> {
                    checking = false;
                    if (newer) {
                        updateUrl = target;
                        sub.setText(a.getString(R.string.upd_available, tag));
                        sub.setTextColor(UiHelper.COL_TEAL);
                    } else {
                        sub.setText(a.getString(R.string.upd_current, currentVer));
                        sub.setTextColor(UiHelper.COL_TEAL);
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    checking = false;
                    updateUrl = UiHelper.GITHUB_REPO_URL + "/releases/latest";
                    sub.setText(a.getString(R.string.upd_failed));
                    sub.setTextColor(UiHelper.COL_WARN);
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private int dp(float v) {
        return UiHelper.dp(a, v);
    }
}
