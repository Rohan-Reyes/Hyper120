package com.custom.game120hz;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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
 * About tab: features overview, What's new, setup guide, in-app FAQ, activity log, privacy & ping
 * disclosure, supporter tiers / restore (Play) or update checker (GitHub), appearance and links.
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
        // Scrolling page: every section inline, kept short and visual.
        root.addView(sectionLabel(a.getString(R.string.about_whats_new)));
        root.addView(changelog());

        root.addView(sectionLabel(a.getString(R.string.about_appearance)));
        root.addView(appearanceContent());

        root.addView(sectionLabel(a.getString(Plus.STORE ? R.string.about_section_plus : R.string.about_section_support)));
        root.addView(supportContent());

        root.addView(sectionLabel(a.getString(R.string.about_section_help)));
        root.addView(helpContent());

        root.addView(sectionLabel(a.getString(R.string.faq_title)));
        root.addView(faqContent());

        View backup = Plus.backupSection(a);
        if (backup != null) {
            root.addView(sectionLabel(a.getString(R.string.about_backup_short)));
            root.addView(backup);
        }

        root.addView(sectionLabel(a.getString(R.string.automation_title)));
        root.addView(automationContent());

        root.addView(sectionLabel(a.getString(R.string.about_privacy_short)));
        root.addView(privacyContent(currentVer));

        root.addView(sectionLabel(a.getString(R.string.tool_log)));
        root.addView(logContent());

        root.addView(sectionLabel(a.getString(R.string.about_links)));
        root.addView(linkButtons());
        TextView footer = UiHelper.text(a, a.getString(R.string.about_footer), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(18), 0, 0);
        root.addView(footer, UiHelper.matchWrap(a, 0));
        return root;
    }

    /** Four round glass buttons instead of a text list. */
    private View linkButtons() {
        LinearLayout row = new LinearLayout(a);
        row.setLayoutParams(UiHelper.matchWrap(a, 12));
        Object[][] items = {
            {R.drawable.ui_code, "GitHub", UiHelper.GITHUB_REPO_URL, 0xFFA5B4FC},
            {R.drawable.ui_display, a.getString(R.string.about_website), SITE_URL, UiHelper.COL_PRIMARY},
            {R.drawable.ui_share, "XDA", XDA_URL, 0xFFF59E0B},
            {R.drawable.ui_share, "Reddit", REDDIT_URL, 0xFFFF5700},
        };
        for (int i = 0; i < items.length; i++) {
            final String url = (String) items[i][2];
            LinearLayout b = new LinearLayout(a);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(14), 0, dp(12));
            b.setBackground(UiHelper.ripple(a, UiHelper.glass(a, 22), 22));
            b.addView(UiHelper.icon(a, (Integer) items[i][0], (Integer) items[i][3], 22));
            TextView t = UiHelper.text(a, (String) items[i][1], 12, UiHelper.COL_TEXT, UiHelper.TF_MEDIUM);
            t.setPadding(0, dp(8), 0, 0);
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            b.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            b.setOnClickListener(v -> UiHelper.openUrl(a, url));
            Motion.pressable(b, 0.94f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = dp(10);
            row.addView(b, lp);
        }
        return row;
    }

    private LinearLayout box() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private View withFeatures(View changelog) {
        LinearLayout c = box();
        c.addView(changelog);
        c.addView(sectionLabel(a.getString(R.string.about_features)));
        LinearLayout feats = UiHelper.card(a);
        feats.setPadding(dp(14), dp(4), dp(14), dp(4));
        int[][] f = {
            {R.drawable.ui_zap, R.string.feat_override, R.string.feat_override_sub},
            {R.drawable.ui_grid, R.string.feat_apps, R.string.feat_apps_sub},
            {R.drawable.ui_gauge, R.string.feat_overlay, R.string.feat_overlay_sub},
            {R.drawable.ui_phone, R.string.feat_device, R.string.feat_device_sub},
            {R.drawable.ui_wrench, R.string.feat_tools, R.string.feat_tools_sub},
        };
        for (int i = 0; i < f.length; i++) {
            if (i > 0) feats.addView(UiHelper.divider(a, 58));
            feats.addView(UiHelper.row(a, f[i][0], UiHelper.COL_PRIMARY, a.getString(f[i][1]), a.getString(f[i][2]), null, null));
        }
        c.addView(feats);
        return c;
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
        more.setOnClickListener(v -> UiHelper.openUrl(a, SITE_URL + "#faq"));
        faq.addView(more);
        return faq;
    }

    private View logContent() {
        LinearLayout logCard = UiHelper.card(a);
        logCard.setBackground(UiHelper.pillBg(a, UiHelper.COL_LOG_BG, UiHelper.COL_OUTLINE, 20));
        String lt = log == null ? "" : log.text();
        TextView logText = UiHelper.text(a, lt.isEmpty() ? a.getString(R.string.log_empty) : lt, 11.5f, 0xFF9FB3C8,
            android.graphics.Typeface.MONOSPACE);
        logText.setLineSpacing(dp(4), 1f);
        logText.setTextIsSelectable(true);
        logCard.addView(logText);
        return logCard;
    }

    private View appearanceContent() {
        LinearLayout look = UiHelper.card(a);
        look.setPadding(dp(14), dp(2), dp(14), dp(2));
        Switch light = UiHelper.styledSwitch(a);
        light.setChecked(Theme.light(a));
        light.setOnCheckedChangeListener((b, on) -> { Theme.setLight(a, on); a.recreate(); });
        LinearLayout lr = UiHelper.row(a, R.drawable.ui_sun, UiHelper.COL_WARN, a.getString(R.string.theme_light),
            a.getString(R.string.theme_light_sub), light, null);
        lr.setOnClickListener(v -> light.toggle());
        look.addView(lr);
        Plus.appearance(a, look);
        return look;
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

    private View helpContent() {
        LinearLayout help = UiHelper.card(a);
        help.setPadding(dp(14), dp(4), dp(14), dp(4));
        help.addView(UiHelper.row(a, R.drawable.ui_info, UiHelper.COL_PRIMARY,
            a.getString(R.string.about_guide), a.getString(R.string.about_guide_sub), null,
            v -> a.startActivity(new Intent(a, OnboardingActivity.class))));
        help.addView(UiHelper.divider(a, 58));
        help.addView(UiHelper.row(a, R.drawable.ui_settings, UiHelper.COL_TEAL,
            a.getString(R.string.about_appinfo), a.getString(R.string.about_appinfo_sub), null,
            v -> a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.getPackageName(), null)))));
        help.addView(UiHelper.divider(a, 58));
        help.addView(UiHelper.row(a, R.drawable.ui_gauge, 0xFF818CF8,
            a.getString(R.string.about_widget), a.getString(R.string.about_widget_sub), null, v -> addWidget()));
        help.addView(UiHelper.divider(a, 58));
        help.addView(UiHelper.row(a, R.drawable.ui_flag, UiHelper.COL_ERROR,
            a.getString(R.string.about_report), a.getString(R.string.about_report_sub), null,
            v -> UiHelper.openUrl(a, UiHelper.GITHUB_REPO_URL + "/issues/new/choose")));
        return help;
    }

    private View supportContent() {
        LinearLayout c = box();
        View plus = Plus.supportSection(a);
        if (plus != null) {
            c.addView(plus);
        } else {
            LinearLayout coffee = UiHelper.card(a);
            coffee.setPadding(dp(14), dp(4), dp(14), dp(4));
            coffee.addView(UiHelper.row(a, R.drawable.ui_coffee, UiHelper.COL_COFFEE_BG,
                a.getString(R.string.about_coffee), a.getString(R.string.about_coffee_sub), null,
                v -> UiHelper.openUrl(a, UiHelper.BUY_ME_A_COFFEE_URL)));
            c.addView(coffee);
        }
        TextView honest = UiHelper.text(a, a.getString(R.string.plus_honest), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        honest.setLineSpacing(dp(2), 1f);
        honest.setPadding(dp(6), dp(10), dp(6), 0);
        c.addView(honest);
        return c;
    }

    private View privacyContent(String currentVer) {
        LinearLayout c = box();
        TextView t = UiHelper.text(a, a.getString(R.string.about_ping_body), 13.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        t.setLineSpacing(dp(3), 1f);
        t.setPadding(dp(2), dp(4), 0, dp(10));
        c.addView(t);
        LinearLayout links = UiHelper.card(a);
        links.setPadding(dp(14), dp(4), dp(14), dp(4));
        if (!Plus.STORE) {   // the Play build is updated by Google Play only
            final LinearLayout[] updateRow = new LinearLayout[1];
            updateRow[0] = UiHelper.row(a, R.drawable.ui_refresh, UiHelper.COL_PRIMARY,
                a.getString(R.string.about_update), a.getString(R.string.about_update_sub, currentVer), null,
                v -> checkForUpdates(updateRow[0], currentVer));
            links.addView(updateRow[0]);
            links.addView(UiHelper.divider(a, 58));
        }
        links.addView(UiHelper.row(a, R.drawable.ui_info, UiHelper.COL_MUTED,
            a.getString(R.string.about_privacy), a.getString(R.string.about_privacy_sub), null,
            v -> UiHelper.openUrl(a, PRIVACY_URL)));
        c.addView(links);
        return c;
    }

    private View linksContent() {
        LinearLayout lk = UiHelper.card(a);
        lk.setPadding(dp(14), dp(4), dp(14), dp(4));
        lk.addView(UiHelper.row(a, R.drawable.ui_code, 0xFFA5B4FC, a.getString(R.string.about_source),
            "github.com/Rohan-Reyes/Hyper120", null, v -> UiHelper.openUrl(a, UiHelper.GITHUB_REPO_URL)));
        lk.addView(UiHelper.divider(a, 58));
        lk.addView(UiHelper.row(a, R.drawable.ui_display, UiHelper.COL_PRIMARY, a.getString(R.string.about_website),
            "hyper120.aten-systems.site", null, v -> UiHelper.openUrl(a, SITE_URL)));
        lk.addView(UiHelper.divider(a, 58));
        lk.addView(UiHelper.row(a, R.drawable.ui_share, 0xFFF59E0B, "XDA Forums", a.getString(R.string.about_xda_sub), null,
            v -> UiHelper.openUrl(a, XDA_URL)));
        lk.addView(UiHelper.divider(a, 58));
        lk.addView(UiHelper.row(a, R.drawable.ui_share, 0xFFFF5700, "r/hyper120", a.getString(R.string.about_reddit_sub), null,
            v -> UiHelper.openUrl(a, REDDIT_URL)));
        TextView footer = UiHelper.text(a, a.getString(R.string.about_footer), 12, UiHelper.COL_DIM, UiHelper.TF_REGULAR);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(16), 0, dp(4));
        LinearLayout c = box();
        c.addView(lk);
        c.addView(footer);
        return c;
    }


    /** This release, plus whatever this build adds to the list. */
    private View changelog() {
        LinearLayout c = UiHelper.card(a);
        int[][] versions = Plus.changelog(new int[]{R.string.cl_50_title, R.string.cl_50_1, R.string.cl_50_2, R.string.cl_50_3,
            R.string.cl_50_4, R.string.cl_50_5, R.string.cl_50_7, R.string.cl_50_6});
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
            holder[0] = UiHelper.sheet(a, c);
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
        t.setPadding(dp(6), dp(24), 0, dp(0));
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
                final boolean newer = compareVersions(tag, currentVer) > 0;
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

    private static int compareVersions(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseDigits(pa[i]) : 0;
            int vb = i < pb.length ? parseDigits(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseDigits(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private int dp(float v) {
        return UiHelper.dp(a, v);
    }
}
