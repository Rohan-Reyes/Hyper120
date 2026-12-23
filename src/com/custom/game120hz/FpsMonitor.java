package com.custom.game120hz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Choreographer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Two ways to measure, always labelled so the user knows which one is on screen:
 *
 * LIVE (Shizuku / ADB): SurfaceFlinger TimeStats, the same source Scene-style tools use. Every
 * interval we dump and clear the per-layer stats, pick the foreground app's layer and get the
 * frames it actually presented: real game FPS, frame time, rolling average and 1% low.
 *
 * STANDARD (no shell): Android does not let an app see other apps' frames, so we report the
 * active display mode (Hz) and the vsync pacing measured with Choreographer. Never shows 0 FPS.
 */
class FpsMonitor {
    interface Listener { void onSample(Sample s); }

    static final class Sample {
        boolean live;
        float fps;          // live: presented game FPS, standard: measured vsync rate
        float frameMs;
        float avgFps;
        float low1;         // live only (NaN otherwise)
        int displayHz;
        String pkg = "";    // foreground package when known (live)
        float cpuC = Float.NaN, gpuC = Float.NaN;
        DeviceInfo.Battery battery;
        int ramPct;
        final float[] history = new float[60];   // oldest → newest fps
        int historyCount;
        int[] frameHist;    // live only: present-to-present counts of this interval, indexed by ms
    }

    private static final Pattern FOCUS = Pattern.compile("u\\d+ ([A-Za-z0-9_.]+)/");
    private static final String DUMP = "dumpsys SurfaceFlinger --timestats -dump -clear | grep -E -A1 "
        + "'^(uid|layerName|totalFrames) =|^present2present histogram'";
    private static final String SYSTEM_LAYERS = "StatusBar|NavigationBar|GestureStub|Wallpaper|ScreenDecor|"
        + "Splash|InputMethod|ShellDropTarget|Hyper120|PointerLocation|NotificationShade|FloatingIcon";

    /** Last app measured in Live mode and its rolling average, for game reports. */
    static volatile String lastPkg = "";
    static volatile float lastAvg;

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    /**
     * One worker for every monitor, so shell commands keep their order: a stopped monitor's
     * "-disable" can never land after the next one's "-enable".
     */
    private static HandlerThread worker;
    /** This run's queue. A new one per start(), so work left over from an older run sees it is stale. */
    private volatile Handler bg;
    private volatile boolean running;
    private long intervalMs = 1000, wantInterval = 1000;
    private boolean wantLive;
    private BroadcastReceiver screenReceiver;
    private volatile boolean live;
    private long lastDump;
    private int tickNo;
    private String focusPkg = "";
    private float cpuC = Float.NaN, gpuC = Float.NaN;
    private final ArrayDeque<Float> window = new ArrayDeque<>();
    private final ArrayDeque<int[]> histWindow = new ArrayDeque<>();
    private final float[] history = new float[60];
    private int historyCount;
    private final int myUid = android.os.Process.myUid();

    FpsMonitor(Context c, Listener l) {
        ctx = c.getApplicationContext();
        listener = l;
    }

    boolean isLive() { return live; }

    void start(long interval, boolean preferLive) {
        stop();
        wantInterval = interval;
        wantLive = preferLive;
        if (screenReceiver == null) {
            screenReceiver = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) halt();   // no sampling with the screen off
                    else if (Intent.ACTION_SCREEN_ON.equals(i.getAction()) && screenReceiver != null && !running) begin();
                }
            };
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            ctx.registerReceiver(screenReceiver, f);
        }
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        if (pm == null || pm.isInteractive()) begin();   // else the next SCREEN_ON begins
    }

    private void begin() {
        intervalMs = Math.max(250, Math.min(3000, wantInterval));
        live = wantLive && canLive();
        running = true;
        window.clear();
        histWindow.clear();
        historyCount = 0;
        if (live) {
            Handler h = new Handler(workerLooper());
            bg = h;
            h.post(() -> startLive(h));
        } else {
            main.post(this::standardTick);
        }
    }

    void stop() {
        if (screenReceiver != null) {
            try { ctx.unregisterReceiver(screenReceiver); } catch (RuntimeException ignored) {}
            screenReceiver = null;
        }
        halt();
    }

    private void halt() {
        running = false;
        main.removeCallbacksAndMessages(null);
        Handler h = bg;
        bg = null;
        if (h == null) return;
        h.removeCallbacksAndMessages(null);
        if (live) h.post(() -> exec("dumpsys SurfaceFlinger --timestats -disable"));
    }

    private static synchronized Looper workerLooper() {
        if (worker == null) {
            worker = new HandlerThread("hyper120-fps");
            worker.start();
        }
        return worker.getLooper();
    }

    boolean canLive() { return Shell.ready(ctx); }

    Shell.Result exec(String cmd) { return Shell.execSync(ctx, cmd); }

    /** Connecting to Shizuku can take seconds; stop() or a restart may happen meanwhile. */
    private void startLive(Handler h) {
        if (bg != h) return;
        String enable = "dumpsys SurfaceFlinger --timestats -clear -enable";
        Shell.Result r = exec(enable);
        if (!r.ok() && bg == h) r = exec(enable);   // the shell service may only just have come up
        lastDump = SystemClock.elapsedRealtime();
        if (r.ok()) next(h);
        else toStandard(h);
    }

    private void next(Handler h) {
        if (bg == h) h.postDelayed(() -> liveTick(h), intervalMs);
    }

    /** Shizuku isn't answering: show the display rate instead of nothing. */
    private void toStandard(Handler h) {
        main.post(() -> {
            if (bg != h) return;
            live = false;
            standardTick();
        });
    }

    // ---------------------------------------------------------------- live

    static final class Layer {
        int uid;
        String name = "";
        int frames;
        int[] hist;
    }

    private void liveTick(Handler h) {
        if (bg != h) return;
        tickNo++;
        boolean slow = tickNo % 4 == 1;   // focus + thermal every 4th sample
        String cmd = DUMP + (slow ? "; echo @FOCUS; dumpsys window | grep -m1 mCurrentFocus; echo @THERM; "
            + DeviceInfo.THERMAL_CMD : "");
        Shell.Result r = exec(cmd);
        long now = SystemClock.elapsedRealtime();
        float dt = Math.max(0.1f, (now - lastDump) / 1000f);
        lastDump = now;
        if (bg != h) return;
        if (r.code < 0) {   // Shizuku went away
            toStandard(h);
            return;
        }
        String out = r.out;
        int f = out.indexOf("@FOCUS");
        if (f >= 0) {
            int t = out.indexOf("@THERM", f);
            String focus = t > 0 ? out.substring(f, t) : out.substring(f);
            Matcher m = FOCUS.matcher(focus);
            if (m.find()) focusPkg = m.group(1);
            if (t > 0) {
                DeviceInfo.Temps temps = DeviceInfo.parseThermal(out.substring(t));
                cpuC = temps.cpu;
                gpuC = temps.gpu;
            }
            out = out.substring(0, f);
        }
        List<Layer> layers = parse(out);
        Layer best = null;
        for (Layer l : layers) {
            if (!focusPkg.isEmpty() && l.name.contains(focusPkg) && (best == null || l.frames > best.frames)) best = l;
        }
        if (best == null) {
            for (Layer l : layers) {
                if (l.uid < 10000 || l.uid == myUid || l.name.matches(".*(" + SYSTEM_LAYERS + ").*")) continue;
                if (best == null || l.frames > best.frames) best = l;
            }
        }
        int hz = Math.round(DeviceInfo.activeHz(ctx));
        float fps = best == null ? 0 : best.frames / dt;
        if (hz > 0) fps = Math.min(fps, hz * 1.02f);
        if (best != null && best.hist != null) {
            histWindow.addLast(best.hist);
            while (histWindow.size() > Math.max(5, 10000 / intervalMs)) histWindow.removeFirst();
        }
        Sample s = buildSample(true, fps, hz);
        s.low1 = lowPercentile(s.avgFps);
        s.pkg = focusPkg;
        s.frameHist = best == null ? null : best.hist;
        if (best != null && !focusPkg.isEmpty() && s.fps > 5) { lastPkg = focusPkg; lastAvg = s.avgFps; }
        main.post(() -> { if (bg == h) listener.onSample(s); });
        next(h);
    }

    static List<Layer> parse(String out) {
        List<Layer> list = new ArrayList<>();
        Layer cur = null;
        boolean nextIsHist = false;
        for (String raw : out.split("\n")) {
            String line = raw.trim();
            if (nextIsHist) {
                nextIsHist = false;
                if (cur != null && line.contains("ms=")) cur.hist = parseHist(line);
                continue;
            }
            if (line.startsWith("uid = ")) {
                cur = new Layer();
                list.add(cur);
                try { cur.uid = Integer.parseInt(line.substring(6).trim()); } catch (Exception ignored) {}
            } else if (cur != null && line.startsWith("layerName = ")) {
                cur.name = line.substring(12);
            } else if (cur != null && line.startsWith("totalFrames = ")) {
                try { cur.frames = Integer.parseInt(line.substring(14).trim()); } catch (Exception ignored) {}
            } else if (line.startsWith("present2present histogram")) {
                nextIsHist = true;
            }
        }
        return list;
    }

    /** "0ms=0 1ms=3 ..." → counts indexed by bucket ms (buckets go up to 1000). */
    private static int[] parseHist(String line) {
        int[] h = new int[1001];
        for (String part : line.split(" ")) {
            int ms = part.indexOf("ms=");
            if (ms <= 0) continue;
            try {
                int b = Integer.parseInt(part.substring(0, ms));
                int n = Integer.parseInt(part.substring(ms + 3));
                if (b >= 0 && b <= 1000) h[b] += n;
            } catch (Exception ignored) {
            }
        }
        return h;
    }

    /** 1% low FPS: the frame time that 99% of recent frames beat. */
    private float lowPercentile(float avg) {
        int[] sum = new int[1001];
        long total = 0;
        for (int[] h : histWindow) for (int i = 0; i < h.length; i++) { sum[i] += h[i]; total += h[i]; }
        if (total < 20) return Float.NaN;
        long need = (long) Math.ceil(total * 0.99);
        long acc = 0;
        for (int i = 0; i < sum.length; i++) {
            acc += sum[i];
            if (acc >= need) {
                float low = 1000f / (i + 0.5f);   // bucket i covers [i, next bucket)
                return avg > 0 ? Math.min(low, avg) : low;
            }
        }
        return Float.NaN;
    }

    // ---------------------------------------------------------------- standard

    private long frameStart;
    private int frames;
    private final Choreographer.FrameCallback vsync = new Choreographer.FrameCallback() {
        @Override public void doFrame(long t) {
            if (!running || live) return;
            if (frameStart == 0) frameStart = t;
            frames++;
            if (t - frameStart < 300_000_000L) {   // sample ~0.3 s of vsync, then rest until the next interval
                Choreographer.getInstance().postFrameCallback(this);
                return;
            }
            float measured = frames > 1 ? (frames - 1) * 1e9f / (t - frameStart) : 0;
            int hz = Math.round(DeviceInfo.activeHz(ctx));
            float fps = measured > 0 ? Math.min(measured, hz > 0 ? hz : measured) : hz;
            Sample s = buildSample(false, fps, hz);
            s.pkg = Foreground.usageAccess(ctx) ? Foreground.get(ctx) : "";   // never a shell call from here
            deliver(s);
            if (running && !live) main.postDelayed(FpsMonitor.this::standardTick, Math.max(0, intervalMs - 300));
        }
    };

    private void standardTick() {
        if (!running || live) return;
        frameStart = 0;
        frames = 0;
        Choreographer.getInstance().postFrameCallback(vsync);
    }

    // ---------------------------------------------------------------- common

    private Sample buildSample(boolean isLive, float fps, int hz) {
        Sample s = new Sample();
        s.live = isLive;
        s.fps = fps;
        s.displayHz = hz;
        s.frameMs = fps > 0 ? 1000f / fps : 0;
        window.addLast(fps);
        while (window.size() > 30) window.removeFirst();
        float sum = 0;
        for (float v : window) sum += v;
        s.avgFps = window.isEmpty() ? fps : sum / window.size();
        s.low1 = Float.NaN;
        s.cpuC = cpuC;
        s.gpuC = gpuC;
        s.battery = DeviceInfo.battery(ctx);
        long[] ram = DeviceInfo.ram(ctx);
        s.ramPct = ram[1] > 0 ? Math.round(100f * ram[0] / ram[1]) : 0;
        System.arraycopy(history, 1, history, 0, history.length - 1);
        history[history.length - 1] = fps;
        historyCount = Math.min(history.length, historyCount + 1);
        System.arraycopy(history, 0, s.history, 0, history.length);
        s.historyCount = historyCount;
        return s;
    }

    private void deliver(Sample s) {
        main.post(() -> { if (running) listener.onSample(s); });
    }

    /** FPS colour code shared by the overlay and the app: green ≥ 90, amber 60–89, red < 60. */
    static int color(float fps) {
        return fps >= 89.5f ? 0xFF4ADE80 : fps >= 59.5f ? 0xFFFBBF24 : 0xFFF87171;
    }
}
