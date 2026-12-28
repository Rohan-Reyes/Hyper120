package com.custom.game120hz;

import android.app.Activity;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import android.view.ViewGroup;
import org.json.JSONObject;
import java.util.Locale;

/**
 * Device tab: a one-screen live dashboard (display, battery, thermal, memory, storage, chipset,
 * gaming stack, Shizuku). Every tile opens the full details in a glass sheet.
 */
final class DeviceTab {
    private final Activity a;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private View tDisplay, tBattery, tThermal, tRam, tStorage, tSoc, tStack, tShell;
    private boolean live;
    private String socTemps = "";

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!live) return;
            refreshLive();
            ui.postDelayed(this, 2000);
        }
    };

    DeviceTab(Activity a) { this.a = a; }

    private int dp(float v) { return UiHelper.dp(a, v); }
    private String s(int id, Object... args) { return args.length == 0 ? a.getString(id) : a.getString(id, args); }

    View build() {
        root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(Tabs.pageTitle(a, s(R.string.tab_device), null));

        LinearLayout hero = UiHelper.card(a);
        hero.setBackground(UiHelper.ripple(a, UiHelper.glassTint(a, 26, UiHelper.COL_PRIMARY), 26));
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setPadding(dp(18), 0, dp(18), 0);
        JSONObject phone = Phones.find(DeviceInfo.codename());
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, dp(16), dp(12), dp(16));
        col.addView(UiHelper.text(a, DeviceInfo.marketName(a), 22, UiHelper.COL_TEXT, UiHelper.TF_BOLD));
        TextView code = UiHelper.text(a, DeviceInfo.codename() + " · " + DeviceInfo.buildString(), 12.5f, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        code.setPadding(0, dp(4), 0, 0);
        col.addView(code);
        chipRow(col, 12, Tabs.chip(a, DeviceInfo.romName(), UiHelper.COL_PRIMARY),
            Tabs.chip(a, "Android " + Build.VERSION.RELEASE, UiHelper.COL_ACCENT_2));
        chipRow(col, 6, Tabs.chip(a, DeviceInfo.regionLabel(a), UiHelper.COL_TEAL));
        hero.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        // the phone stands behind the card's bottom edge; tap it for the whole catalog
        View art = new PhoneArt(a, Phones.drawingFor(phone, DeviceInfo.marketName(a)));
        LinearLayout phones = new LinearLayout(a);
        phones.setOrientation(LinearLayout.VERTICAL);
        phones.addView(art, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView hint = UiHelper.text(a, s(R.string.phones_hint) + " \u203A", 11.5f, UiHelper.COL_PRIMARY, UiHelper.TF_BOLD);
        hint.setGravity(android.view.Gravity.CENTER);
        hint.setMaxLines(2);
        hint.setMinHeight(dp(30));
        phones.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        phones.setContentDescription(s(R.string.phones_title));
        phones.setFocusable(true);
        phones.setOnClickListener(v -> Phones.showAll(a));
        Motion.pressable(phones, 0.97f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.MATCH_PARENT);
        alp.topMargin = dp(18);
        hero.addView(phones, alp);
        hero.setOnClickListener(v -> showDetails());
        Motion.pressable(hero, 0.98f);
        root.addView(hero);

        View.OnClickListener details = v -> showDetails();
        tDisplay = Tabs.tile(a, R.drawable.ui_display, UiHelper.COL_PRIMARY, s(R.string.dev_sec_display_short), "", details);
        tBattery = Tabs.tile(a, R.drawable.ui_battery, UiHelper.COL_TEAL, s(R.string.dev_sec_battery), "", details);
        tThermal = Tabs.tile(a, R.drawable.ui_thermo, UiHelper.COL_WARN, s(R.string.dev_sec_thermal), "", details);
        tRam = Tabs.tile(a, R.drawable.ui_cpu, UiHelper.COL_ACCENT_2, "RAM", "", details);
        tStorage = Tabs.tile(a, R.drawable.ui_layers, 0xFFA78BFA, s(R.string.dev_storage), "", details);
        tSoc = Tabs.tile(a, R.drawable.ui_cpu, 0xFF818CF8, s(R.string.dev_soc), chipName(phone), details);
        boolean pk = FpsApplier.isSupported(a);
        if (pk) {   // without PowerKeeper nothing can work, so that comes first
            int up = phone == null ? 0 : phone.optInt("works"), n = phone == null ? 0 : phone.optInt("reports");
            tStack = Tabs.tile(a, R.drawable.ui_flag, n == 0 ? UiHelper.COL_PRIMARY : Phones.reportColor(phone), s(R.string.phones_tile),
                n == 0 ? s(R.string.phones_first) : s(R.string.phones_tile_value, up, n), v -> CheckPage.open(a));
        } else {
            tStack = Tabs.tile(a, R.drawable.ui_gamepad, UiHelper.COL_WARN, "PowerKeeper", s(R.string.dev_missing), details);
        }
        tShell = Tabs.tile(a, R.drawable.ui_plug, Shell.ready(a) ? UiHelper.COL_TEAL : UiHelper.COL_MUTED, "Shizuku", shellState(),
            v -> { if (Shell.state(a) == Shell.READY) showDetails(); else ToolsTab.showShizukuSetup(a); });
        root.addView(Tabs.grid(a, 2, tDisplay, tBattery, tThermal, tRam, tStorage, tSoc, tStack, tShell));
        refreshLive();
        return root;
    }

    private String shellState() { return Shell.ready(a) ? s(R.string.adb_connected_mode, Shell.mode()) : s(R.string.adb_title_off_short); }

    private void chipRow(LinearLayout col, int top, View... chips) {
        LinearLayout row = new LinearLayout(a);
        row.setPadding(0, dp(top), 0, 0);
        for (View c : chips) row.addView(c);
        col.addView(row);
    }

    /** The catalog knows which version of a chip this phone has; otherwise the chip's own code decides. */
    private String chipName(JSONObject phone) {
        String chip = Phones.drawingFor(phone, DeviceInfo.marketName(a)) == null ? "" : phone.optString("chip");
        return chip.isEmpty() ? DeviceInfo.socFriendly().replaceFirst(" \\(.*\\)$", "") : chip;
    }

    void setLive(boolean on) {
        live = on;
        ui.removeCallbacks(tick);
        if (on) ui.post(tick);
    }

    private static void setValue(View tile, String v) {
        TextView t = Tabs.valueOf(tile);
        if (t != null && !v.contentEquals(t.getText())) t.setText(v);
    }

    private void refreshLive() {
        if (root == null) return;
        setValue(tShell, shellState());
        float hz = DeviceInfo.activeHz(a);
        List<Integer> rates = DeviceInfo.supportedRates(a);
        int max = rates.isEmpty() ? Math.round(hz) : rates.get(rates.size() - 1);
        setValue(tDisplay, String.format(Locale.US, "%.0f Hz", hz) + "\n" + s(R.string.dev_up_to, max));

        DeviceInfo.Battery b = DeviceInfo.battery(a);
        setValue(tBattery, b.level + "%" + (b.currentMa != 0 ? String.format(Locale.US, " · %.1f W", b.watts) : "")
            + "\n" + String.format(Locale.US, "%.1f°C", b.tempC));
        Tabs.valueOf(tBattery).setTextColor(b.level <= 15 ? UiHelper.COL_ERROR : UiHelper.COL_TEXT);

        int ts = DeviceInfo.thermalStatus(a);
        setValue(tThermal, s(DeviceInfo.thermalRes(ts)) + (socTemps.isEmpty() ? "" : "\n" + socTemps));
        Tabs.valueOf(tThermal).setTextColor(ts >= 3 ? UiHelper.COL_ERROR : ts >= 1 ? UiHelper.COL_WARN : UiHelper.COL_TEXT);

        long[] ram = DeviceInfo.ram(a);
        setValue(tRam, (ram[1] > 0 ? Math.round(100f * ram[0] / ram[1]) : 0) + "%\n" + DeviceInfo.gb(ram[1]));
        long[] stg = DeviceInfo.storage();
        setValue(tStorage, (stg[1] > 0 ? Math.round(100f * stg[0] / stg[1]) : 0) + "%\n" + DeviceInfo.gb(stg[1]));

        if (Shell.ready(a)) {
            Shell.exec(a, DeviceInfo.THERMAL_CMD, r -> {
                DeviceInfo.Temps t = DeviceInfo.parseThermal(r.out);
                socTemps = Float.isNaN(t.cpu) ? "" : String.format(Locale.US, "CPU %.0f°", t.cpu)
                    + (Float.isNaN(t.gpu) ? "" : String.format(Locale.US, " · GPU %.0f°", t.gpu));
            });
        }
    }

    /** Full details (everything the 4.x-style lists showed) in one glass sheet. */
    private void showDetails() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);

        c.addView(Tabs.section(a, s(R.string.dev_sec_rom)));
        LinearLayout rom = Tabs.kvCard(a);
        Tabs.kv(a, rom, s(R.string.dev_build), DeviceInfo.buildString(), true);
        Tabs.kv(a, rom, s(R.string.dev_region), DeviceInfo.regionLabel(a), false);
        Tabs.kv(a, rom, s(R.string.dev_android), Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")", false);
        Tabs.kv(a, rom, s(R.string.dev_patch), DeviceInfo.securityPatch(), false);
        Tabs.kv(a, rom, s(R.string.dev_codename), DeviceInfo.codename() + " · " + Build.MODEL, false);
        c.addView(rom);

        c.addView(Tabs.section(a, s(R.string.dev_sec_display)));
        LinearLayout disp = Tabs.kvCard(a);
        Tabs.kv(a, disp, s(R.string.dev_resolution), DeviceInfo.resolution(a) + " · " + DeviceInfo.dpi(a) + " dpi", true);
        Tabs.kv(a, disp, s(R.string.dev_active_mode), String.format(Locale.US, "%.0f Hz · mode %d", DeviceInfo.activeHz(a),
            DeviceInfo.activeModeId(a)), false);
        StringBuilder rs = new StringBuilder();
        for (int r : DeviceInfo.supportedRates(a)) rs.append(rs.length() == 0 ? "" : " / ").append(r);
        Tabs.kv(a, disp, s(R.string.dev_rates), rs + " Hz", false);
        int sys = FpsApplier.getSystemRefreshSetting(a);
        Tabs.kv(a, disp, s(R.string.dev_sys_setting), sys > 0 ? sys + " Hz" : s(R.string.dev_unknown), false);
        Tabs.kv(a, disp, "HDR", s(DeviceInfo.hdr(a) ? R.string.dev_yes : R.string.dev_no), false);
        c.addView(disp);

        c.addView(Tabs.section(a, s(R.string.dev_sec_stack)));
        LinearLayout stack = Tabs.kvCard(a);
        stackRow(stack, "PowerKeeper", "com.miui.powerkeeper", true, true);
        stackRow(stack, "Joyose", "com.xiaomi.joyose", false, false);
        stackRow(stack, s(R.string.dev_security_app), "com.miui.securitycenter", false, false);
        int st = Shell.state(a);
        Tabs.kv(a, stack, "Shizuku", st == Shell.READY ? s(R.string.adb_connected_mode, Shell.mode())
            : st == Shell.NO_PERMISSION ? s(R.string.adb_needs_permission)
            : st == Shell.NOT_RUNNING ? s(R.string.adb_not_running) : s(R.string.adb_not_installed), false);
        c.addView(stack);

        c.addView(Tabs.section(a, s(R.string.dev_sec_hw)));
        LinearLayout hw = Tabs.kvCard(a);
        Tabs.kv(a, hw, s(R.string.dev_soc), DeviceInfo.socFriendly(), true);
        Tabs.kv(a, hw, "ABI", DeviceInfo.abis(), false);
        long[] ram = DeviceInfo.ram(a);
        Tabs.kv(a, hw, "RAM", DeviceInfo.gb(ram[0]) + " / " + DeviceInfo.gb(ram[1]), false);
        long[] stg = DeviceInfo.storage();
        Tabs.kv(a, hw, s(R.string.dev_storage), DeviceInfo.gb(stg[0]) + " / " + DeviceInfo.gb(stg[1]), false);
        c.addView(hw);

        c.addView(Tabs.section(a, s(R.string.dev_sec_battery)));
        LinearLayout bat = Tabs.kvCard(a);
        DeviceInfo.Battery b = DeviceInfo.battery(a);
        Tabs.kv(a, bat, s(R.string.dev_sec_battery), b.level + "% · " + s(b.charging ? R.string.dev_charging : R.string.dev_discharging), true);
        Tabs.kv(a, bat, s(R.string.dev_temp), String.format(Locale.US, "%.1f°C", b.tempC), false);
        Tabs.kv(a, bat, s(R.string.dev_voltage), String.format(Locale.US, "%.2f V", b.volts), false);
        if (b.currentMa != 0) Tabs.kv(a, bat, s(R.string.dev_power), String.format(Locale.US, "%.1f W · %d mA", b.watts, Math.abs(b.currentMa)), false);
        Tabs.kv(a, bat, s(R.string.dev_health), s(DeviceInfo.healthRes(b.health)), false);
        c.addView(bat);

        c.addView(Tabs.section(a, s(R.string.dev_sec_thermal)));
        LinearLayout th = Tabs.kvCard(a);
        Tabs.kv(a, th, s(R.string.dev_status), s(DeviceInfo.thermalRes(DeviceInfo.thermalStatus(a))), true);
        TextView zones = Tabs.kv(a, th, "CPU / GPU", Shell.ready(a) ? "…" : s(R.string.dev_zones_need_adb), false);
        c.addView(th);
        if (Shell.ready(a)) {
            Shell.exec(a, DeviceInfo.THERMAL_CMD, r -> {
                DeviceInfo.Temps t = DeviceInfo.parseThermal(r.out);
                if (!t.any()) { zones.setText(s(R.string.dev_zones_none)); return; }
                StringBuilder sb = new StringBuilder();
                if (!Float.isNaN(t.cpu)) sb.append(String.format(Locale.US, "CPU %.1f°C", t.cpu));
                if (!Float.isNaN(t.gpu)) sb.append(String.format(Locale.US, "\nGPU %.1f°C", t.gpu));
                if (!Float.isNaN(t.npu)) sb.append(String.format(Locale.US, "\nNPU %.1f°C", t.npu));
                if (!Float.isNaN(t.skin)) sb.append(String.format(Locale.US, "\n%s %.1f°C", s(R.string.dev_skin), t.skin));
                zones.setText(sb.toString());
            });
        }
        Tabs.sheet(a, DeviceInfo.marketName(a), c);
    }

    private void stackRow(LinearLayout card, String name, String pkg, boolean first, boolean important) {
        String v = DeviceInfo.version(a, pkg);
        TextView t = Tabs.kv(a, card, name, v == null ? s(R.string.dev_missing) : (v.isEmpty() ? s(R.string.dev_found) : "v" + v), first);
        t.setTextColor(v == null ? (important ? UiHelper.COL_WARN : UiHelper.COL_DIM) : UiHelper.COL_TEAL);
    }
}
