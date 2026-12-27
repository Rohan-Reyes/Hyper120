package com.custom.game120hz;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.view.Display;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read-only hardware, ROM, display, battery and thermal facts for the Device tab and reports. */
final class DeviceInfo {
    private DeviceInfo() {}

    // ---------------------------------------------------------------- ROM & identity

    static String marketName(Context c) {
        String m = FpsApplier.prop("ro.product.marketname");
        if (m.isEmpty()) m = FpsApplier.prop("ro.product.vendor.marketname");
        return m.isEmpty() ? FpsApplier.getDeviceName(c) : m;
    }

    static String codename() { return Build.DEVICE; }

    /** Full build string, e.g. OS3.0.4.0.WNCMIXM. */
    static String buildString() {
        String inc = FpsApplier.prop("ro.mi.os.version.incremental");
        if (inc.isEmpty()) inc = FpsApplier.prop("ro.build.version.incremental");
        return inc.isEmpty() ? Build.DISPLAY : inc;
    }

    /** "HyperOS 3.0", "MIUI 14" or the Android build. */
    static String romName() {
        String os = FpsApplier.prop("ro.mi.os.version.name");
        if (!os.isEmpty()) return "HyperOS " + os.replaceFirst("^OS", "");
        String miui = FpsApplier.prop("ro.miui.ui.version.name");
        if (!miui.isEmpty()) return "MIUI " + miui.replaceFirst("^V", "");
        return "Android " + Build.VERSION.RELEASE;
    }

    static final String[][] REGIONS = {
        {"MIXM", "Global"}, {"EUXM", "EEA (Europe)"}, {"CNXM", "China"}, {"INXM", "India"},
        {"IDXM", "Indonesia"}, {"TWXM", "Taiwan"}, {"RUXM", "Russia"}, {"TRXM", "Turkey"},
        {"JPXM", "Japan"}, {"KRXM", "Korea"}, {"LMXM", "Latin America"}, {"MXXM", "Mexico"},
        {"THXM", "Thailand"}, {"PHXM", "Philippines"}, {"VNXM", "Vietnam"}, {"MYXM", "Malaysia"},
    };

    /** Region code from the build suffix (e.g. MIXM) or "" when the build has none. */
    static String regionCode() {
        String b = buildString().toUpperCase(Locale.ROOT);
        Matcher m = Pattern.compile("([A-Z]{2}XM)$").matcher(b);
        return m.find() ? m.group(1) : "";
    }

    /** The same in the phone's language, for the screen; reports stay in English. */
    static String regionLabel(Context c) {
        String code = regionCode();
        java.util.Locale here = c.getResources().getConfiguration().getLocales().get(0);
        for (String[] r : REGIONS) {
            if (!r[0].equals(code)) continue;
            String iso = code.substring(0, 2);   // the ROM's two letters are the country's, except for these three
            return "MI".equals(iso) || "EU".equals(iso) || "LM".equals(iso) ? regionLabel()
                : new java.util.Locale("", iso).getDisplayCountry(here) + " (" + code + ")";
        }
        String guess = regionLabel();
        return "Unknown".equals(guess) ? c.getString(R.string.dev_unknown) : guess;
    }

    /** "Global (MIXM)", "China (CNXM)", else the property-based guess. */
    static String regionLabel() {
        String code = regionCode();
        for (String[] r : REGIONS) if (r[0].equals(code)) return r[1] + " (" + code + ")";
        if (!code.isEmpty()) return code;
        return FpsApplier.romRegion();
    }

    static boolean isChinaRom() { return "CNXM".equals(regionCode()) || "CN".equals(FpsApplier.romRegion()); }

    static String securityPatch() { return Build.VERSION.SECURITY_PATCH; }

    // ---------------------------------------------------------------- display

    static Display display(Context c) {
        DisplayManager dm = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
        return dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
    }

    static String resolution(Context c) {
        Display d = display(c);
        if (d == null) return "?";
        Display.Mode m = d.getMode();
        return m.getPhysicalWidth() + " × " + m.getPhysicalHeight();
    }

    static int dpi(Context c) { return c.getResources().getDisplayMetrics().densityDpi; }

    static float activeHz(Context c) {
        Display d = display(c);
        return d == null ? 0 : d.getRefreshRate();
    }

    static int activeModeId(Context c) {
        Display d = display(c);
        return d == null ? -1 : d.getMode().getModeId();
    }

    /** Distinct refresh rates the panel exposes at the current resolution. */
    static List<Integer> supportedRates(Context c) {
        TreeSet<Integer> set = new TreeSet<>();
        Display d = display(c);
        if (d != null) {
            Display.Mode cur = d.getMode();
            for (Display.Mode m : d.getSupportedModes()) {
                if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()) {
                    set.add(Math.round(m.getRefreshRate()));
                }
            }
        }
        return new ArrayList<>(set);
    }

    static boolean hdr(Context c) {
        Display d = display(c);
        return d != null && d.isHdr();
    }

    // ---------------------------------------------------------------- packages

    /** Version name of a package, or null when it is not installed (or not visible to us). */
    static String version(Context c, String pkg) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- hardware

    static String soc() {
        String model = "";
        if (Build.VERSION.SDK_INT >= 31) {
            String man = Build.SOC_MANUFACTURER, mod = Build.SOC_MODEL;
            if (mod != null && !mod.isEmpty() && !"unknown".equalsIgnoreCase(mod)) {
                model = (man != null && !"unknown".equalsIgnoreCase(man) ? man + " " : "") + mod;
            }
        }
        if (model.isEmpty()) model = FpsApplier.prop("ro.soc.model");
        if (model.isEmpty()) model = Build.HARDWARE;
        return model;
    }

    /** Only codes that mean one chip; MediaTek reuses some codes for several (MT6769, MT6877), those stay raw. */
    private static final String[][] CHIPS = {
        {"SM8850", "Snapdragon 8 Elite Gen 5"}, {"SM8750", "Snapdragon 8 Elite"}, {"SM8650", "Snapdragon 8 Gen 3"},
        {"SM8550", "Snapdragon 8 Gen 2"}, {"SM8475", "Snapdragon 8+ Gen 1"}, {"SM8450", "Snapdragon 8 Gen 1"},
        {"SM8735", "Snapdragon 8s Gen 4"}, {"SM8635", "Snapdragon 8s Gen 3"}, {"SM8350", "Snapdragon 888"},
        {"SM7675", "Snapdragon 7+ Gen 3"}, {"SM7550", "Snapdragon 7 Gen 3"}, {"SM7635", "Snapdragon 7s Gen 3"},
        {"SM7475", "Snapdragon 7+ Gen 2"}, {"SM7435", "Snapdragon 7s Gen 2"}, {"SM7325", "Snapdragon 778G"},
        {"SM7150", "Snapdragon 732G"}, {"SM7125", "Snapdragon 720G"}, {"SM6450", "Snapdragon 6 Gen 1"},
        {"SM6375", "Snapdragon 695"}, {"SM4450", "Snapdragon 4 Gen 2"},
        {"MT6993", "Dimensity 9500"}, {"MT6991", "Dimensity 9400"}, {"MT6989", "Dimensity 9300"}, {"MT6985", "Dimensity 9200"},
        {"MT6983", "Dimensity 9000"}, {"MT6899", "Dimensity 8400"}, {"MT6897", "Dimensity 8300"}, {"MT6896", "Dimensity 8200"},
        {"MT6895", "Dimensity 8100"}, {"MT6886", "Dimensity 7200"}, {"MT6878", "Dimensity 7300"},
        {"MT6789", "Helio G99"}, {"MT6781", "Helio G96"},
    };

    static String socFriendly() {
        String s = soc();
        String m = s.toUpperCase(Locale.ROOT);
        for (String[] c : CHIPS) if (m.contains(c[0])) return c[1] + " (" + s + ")";
        return s;
    }

    static String abis() { return android.text.TextUtils.join(", ", Build.SUPPORTED_ABIS); }

    /** {used, total} bytes. */
    static long[] ram(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) am.getMemoryInfo(mi);
        return new long[]{mi.totalMem - mi.availMem, mi.totalMem};
    }

    /** {used, total} bytes of internal storage. */
    static long[] storage() {
        try {
            StatFs s = new StatFs(Environment.getDataDirectory().getPath());
            long total = s.getTotalBytes(), free = s.getAvailableBytes();
            return new long[]{total - free, total};
        } catch (Exception e) {
            return new long[]{0, 0};
        }
    }

    static String gb(long bytes) {
        return String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0);
    }

    // ---------------------------------------------------------------- battery

    static final class Battery {
        int level;
        float tempC;
        float volts;
        int currentMa;      // positive = charging
        float watts;
        boolean charging;
        int status, health, plugged;
    }

    static Battery battery(Context c) {
        Battery b = new Battery();
        Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i != null) {
            b.level = Math.round(100f * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
                / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)));
            b.tempC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            int mv = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            b.volts = mv > 100 ? mv / 1000f : mv;
            b.status = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
            b.health = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0);
            b.plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
            b.charging = b.status == BatteryManager.BATTERY_STATUS_CHARGING || b.status == BatteryManager.BATTERY_STATUS_FULL;
        }
        BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) {
            int raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            if (raw != Integer.MIN_VALUE && raw != 0) {
                // Spec says microamps; some kernels report milliamps. Anything above 20 A must be µA.
                int ma = Math.abs(raw) > 20_000 ? raw / 1000 : raw;
                // Sign conventions differ between vendors: use the charging state for direction.
                b.currentMa = b.charging ? Math.abs(ma) : -Math.abs(ma);
                b.watts = Math.abs(b.currentMa) / 1000f * b.volts;
            }
        }
        return b;
    }

    static int healthRes(int h) {
        switch (h) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return R.string.dev_health_good;
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return R.string.dev_health_hot;
            case BatteryManager.BATTERY_HEALTH_COLD: return R.string.dev_health_cold;
            case BatteryManager.BATTERY_HEALTH_DEAD: return R.string.dev_health_dead;
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return R.string.dev_health_volt;
            default: return R.string.dev_unknown;
        }
    }

    // ---------------------------------------------------------------- thermal

    /** PowerManager thermal status 0 (none) .. 6 (shutdown), or -1 before Android 10. */
    static int thermalStatus(Context c) {
        if (Build.VERSION.SDK_INT < 29) return -1;
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm == null ? -1 : pm.getCurrentThermalStatus();
    }

    static int thermalRes(int s) {
        switch (s) {
            case 0: return R.string.dev_thermal_none;
            case 1: return R.string.dev_thermal_light;
            case 2: return R.string.dev_thermal_moderate;
            case 3: return R.string.dev_thermal_severe;
            case 4: return R.string.dev_thermal_critical;
            case 5: return R.string.dev_thermal_emergency;
            case 6: return R.string.dev_thermal_shutdown;
            default: return R.string.dev_unknown;
        }
    }

    /** Max temperatures per group from "dumpsys thermalservice" (needs the shell). */
    static final class Temps {
        float cpu = Float.NaN, gpu = Float.NaN, skin = Float.NaN, battery = Float.NaN, npu = Float.NaN;
        boolean any() { return !Float.isNaN(cpu) || !Float.isNaN(gpu) || !Float.isNaN(skin); }
    }

    private static final Pattern TEMP = Pattern.compile(
        "Temperature\\{mValue=([-0-9.]+), mType=(-?\\d+), mName=([^,}\\n]+)");

    static Temps parseThermal(String dump) {
        Temps t = new Temps();
        if (dump == null) return t;
        // Only the first block (cached/current HAL temperatures); later blocks repeat thresholds.
        Matcher m = TEMP.matcher(dump);
        while (m.find()) {
            float v;
            try { v = Float.parseFloat(m.group(1)); } catch (Exception e) { continue; }
            int type;
            try { type = Integer.parseInt(m.group(2)); } catch (NumberFormatException e) { continue; }
            if (v <= -50 || v > 150) continue;
            switch (type) {
                case 0: t.cpu = Float.isNaN(t.cpu) ? v : Math.max(t.cpu, v); break;
                case 1: t.gpu = Float.isNaN(t.gpu) ? v : Math.max(t.gpu, v); break;
                case 2: t.battery = v; break;
                case 3: t.skin = Float.isNaN(t.skin) ? v : Math.max(t.skin, v); break;
                case 9: t.npu = Float.isNaN(t.npu) ? v : Math.max(t.npu, v); break;
                default: break;
            }
        }
        return t;
    }

    static final String THERMAL_CMD = "dumpsys thermalservice | grep -m 80 'Temperature{'";

    // ---------------------------------------------------------------- security (Device Check)

    /** Days since the security patch date, or -1 when it can't be parsed. */
    static int patchAgeDays() {
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            long t = f.parse(Build.VERSION.SECURITY_PATCH).getTime();
            return (int) ((System.currentTimeMillis() - t) / 86_400_000L);
        } catch (Exception e) {
            return -1;
        }
    }

    /** su binaries / Magisk on the usual paths (a heuristic, like most checkers). */
    static boolean looksRooted() {
        for (String p : new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sbin/su", "/vendor/bin/su",
            "/data/adb/magisk", "/data/adb/ksu", "/system/app/Superuser.apk"}) {
            if (new java.io.File(p).exists()) return true;
        }
        return "test-keys".equals(Build.TAGS);
    }

    /** "green" = locked bootloader with verified boot; "orange" = unlocked. */
    static String verifiedBoot() { return FpsApplier.prop("ro.boot.verifiedbootstate"); }

    static boolean screenLock(Context c) {
        android.app.KeyguardManager km = (android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    static boolean usbDebugging(Context c) {
        return android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.ADB_ENABLED, 0) == 1;
    }
}
