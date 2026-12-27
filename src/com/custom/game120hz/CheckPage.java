package com.custom.game120hz;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.Build;
import android.view.Choreographer;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Check override, as an in-tab subpage. Points the override at Hyper120 itself, asks for that
 * display mode on this window and times every frame (median of the last 2 s): the gauge shows
 * whether the phone really switched. Leaving the page restores the window and the real selection.
 */
final class CheckPage implements Choreographer.FrameCallback {
    private static final long WARMUP_NS = 1_000_000_000L, WINDOW_NS = 2_000_000_000L;
    private static WeakReference<CheckPage> current;

    private final Activity a;
    private GaugeView gauge;
    private MotionBarView motion;
    private TextView chip, verdict, report;
    private View tDisplay, tTesting;
    private final List<TextView> segs = new ArrayList<>();
    private GlassSegment rateSwitch;
    private final long[] intervals = new long[1024];
    private int iHead, iCount;
    private long lastFrameNs, warmUntilNs, lastReadoutNs, collectedNs;
    private float measuredFps, displayHz;
    private int onTimePct, maxHz, testFps;
    private boolean running;

    private CheckPage(Activity a) { this.a = a; }

    static void open(Activity a) {
        if (a instanceof HomeActivity) ((HomeActivity) a).cancelApplyCheck();   // its end would clear this page's rate
        CheckPage p = new CheckPage(a);
        Subpages.Handle h = Subpages.page(a, p.build());
        h.setOnDismissListener(x -> p.close());
        h.show();
        current = new WeakReference<>(p);
        p.resume();
    }

    /** HomeActivity forwards pause/resume so the frame clock only runs while the page is visible. */
    static void onActivityPause(Activity a) { CheckPage p = of(a); if (p != null) p.pause(); }
    static void onActivityResume(Activity a) { CheckPage p = of(a); if (p != null && p.gauge != null) p.resume(); }
    /** A rotation drops the page without dismissing it. */
    static void onActivityDestroy(Activity a) { CheckPage p = of(a); if (p != null) p.close(); }

    private static CheckPage of(Activity a) {
        CheckPage p = current == null ? null : current.get();
        return p != null && p.a == a ? p : null;
    }

    private int dp(float v) { return UiHelper.dp(a, v); }
    private String s(int id, Object... args) { return args.length == 0 ? a.getString(id) : a.getString(id, args); }

    private View build() {
        maxHz = FpsApplier.getMaxSupportedFps(a);
        testFps = Math.min(FpsApplier.getTargetFps(a), maxHz);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = UiHelper.text(a, s(R.string.tester_title), 28, UiHelper.COL_TEXT, UiHelper.TF_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        chip = UiHelper.chip(a, s(R.string.tester_measuring), UiHelper.COL_PRIMARY);
        head.addView(chip);
        root.addView(head);

        // Gauge + rate picker in one glass card
        LinearLayout card = UiHelper.card(a);
        card.setBackground(UiHelper.glassTint(a, 30, UiHelper.COL_PRIMARY));
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(14), dp(10), dp(14), dp(16));
        gauge = new GaugeView(a, FpsApplier.detectSupportedFps(a), maxHz);
        card.addView(gauge, UiHelper.matchWrap(a, 0));
        motion = new MotionBarView(a);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, dp(22));
        mp.topMargin = dp(2);
        mp.bottomMargin = dp(14);
        card.addView(motion, mp);
        GlassSegment seg = new GlassSegment(a);
        int[] rates = FpsApplier.selectableRates(a);
        for (int fps : rates) {
            TextView o = UiHelper.text(a, rates.length > 4 ? String.valueOf(fps) : fps + " Hz", 14, UiHelper.COL_MUTED, UiHelper.TF_BOLD);
            o.setTag(fps);
            o.setOnClickListener(v -> { Motion.tick(v); startTest(fps); });
            seg.add(o);
            segs.add(o);
        }
        rateSwitch = seg;
        card.addView(seg, UiHelper.matchWrap(a, 0));
        root.addView(card);

        verdict = UiHelper.text(a, s(R.string.tester_keep_open), 13, UiHelper.COL_MUTED, UiHelper.TF_REGULAR);
        verdict.setGravity(Gravity.CENTER);
        verdict.setLineSpacing(dp(3), 1f);
        verdict.setPadding(dp(8), dp(12), dp(8), dp(2));
        root.addView(verdict, UiHelper.matchWrap(a, 0));

        tDisplay = Tabs.tile(a, R.drawable.ui_display, UiHelper.COL_PRIMARY, s(R.string.stat_display), "--", null);
        tTesting = Tabs.tile(a, R.drawable.ui_gauge, UiHelper.COL_ACCENT_2, s(R.string.stat_testing), s(R.string.hz_value, testFps), null);
        View tPanel = Tabs.tile(a, R.drawable.ui_phone, 0xFFA78BFA, s(R.string.stat_panel), s(R.string.hz_value, maxHz), null);
        boolean pk = FpsApplier.isSupported(a);
        View tPk = Tabs.tile(a, R.drawable.ui_gamepad, pk ? UiHelper.COL_TEAL : UiHelper.COL_WARN, Backend.other(a) != null ? Backend.other(a).label : s(R.string.stat_pk),
            s(pk ? R.string.found : R.string.missing), null);
        root.addView(Tabs.grid(a, 2, tDisplay, tTesting, tPanel, tPk));

        TextView re = UiHelper.button(a, s(R.string.tester_reapply, FpsApplier.getEffectiveTargetFps(a)), R.drawable.ui_refresh, true, v -> {
            FpsApplier.ApplyResult res = FpsApplier.apply120Hz(a, FpsApplier.loadPackages(a));
            startTest(testFps);
            Toast.makeText(a, res.refused ? s(R.string.health_refused_title) : s(R.string.btn_sent, res.fps, res.count),
                Toast.LENGTH_SHORT).show();
        });
        ((LinearLayout.LayoutParams) re.getLayoutParams()).topMargin = dp(14);
        root.addView(re);
        LinearLayout row = new LinearLayout(a);
        row.setLayoutParams(UiHelper.matchWrap(a, 10));
        TextView copy = UiHelper.button(a, s(R.string.tester_copy), R.drawable.ui_copy, false, v -> Tabs.copy(a, report()));
        TextView rep = UiHelper.button(a, s(R.string.tester_report), R.drawable.ui_flag, false, v -> openIssue());
        report = rep;
        setReportReady(false);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(52), 1f);
        l1.rightMargin = dp(5);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(52), 1f);
        l2.leftMargin = dp(5);
        row.addView(copy, l1);
        row.addView(rep, l2);
        root.addView(row);
        return root;
    }

    private void resume() {
        if (running) return;
        running = true;
        resetSamples();
        startTest(testFps);
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void pause() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(this);
        FpsApplier.endTest(a);   // other apps must not keep the test rate
    }

    private void close() {
        pause();
        setWindowRate(0);
        FpsApplier.apply120Hz(a, FpsApplier.loadPackages(a));   // undo the self-test override
        gauge = null;
        if (current != null && current.get() == this) current = null;
    }

    private void setWindowRate(int target) {
        int fps = Backend.windowRate(a, target);
        try {
            android.view.WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.preferredDisplayModeId = 0;
            lp.preferredRefreshRate = 0;
            if (fps > 0) {
                Display d = a.getWindowManager().getDefaultDisplay();
                Display.Mode cur = d.getMode();
                for (Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && Math.round(m.getRefreshRate()) == fps) lp.preferredDisplayModeId = m.getModeId();
                }
                lp.preferredRefreshRate = fps;
            }
            a.getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    private void startTest(int fps) {
        testFps = fps;
        FpsApplier.applyTargetFps(a, java.util.Collections.singleton(a.getPackageName()), fps);
        setWindowRate(fps);
        for (int i = 0; i < segs.size(); i++) if ((Integer) segs.get(i).getTag() == fps) rateSwitch.setSelected(i, true);
        Tabs.valueOf(tTesting).setText(s(R.string.hz_value, fps));
        resetSamples();
        UiHelper.setChip(a, chip, s(R.string.tester_measuring_at, fps), UiHelper.COL_PRIMARY);
        verdict.setText(s(R.string.tester_keep_open));
        setReportReady(false);
    }

    @Override
    public void doFrame(long t) {
        if (!running || gauge == null) return;
        motion.step(t);
        if (warmUntilNs == 0L) warmUntilNs = t + WARMUP_NS;
        if (lastFrameNs != 0L && t >= warmUntilNs) {
            long dt = t - lastFrameNs;
            if (dt > 0 && dt < 250_000_000L) {
                intervals[iHead] = dt;
                iHead = (iHead + 1) % intervals.length;
                if (iCount < intervals.length) iCount++;
                collectedNs += dt;
            }
        }
        lastFrameNs = t;
        if (t - lastReadoutNs >= 250_000_000L) {
            lastReadoutNs = t;
            computeStats();
            updateReadouts();
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    private void resetSamples() {
        iHead = 0; iCount = 0; lastFrameNs = 0; warmUntilNs = 0; lastReadoutNs = 0; collectedNs = 0;
        measuredFps = 0; onTimePct = 0;
    }

    private void computeStats() {
        if (iCount < 8) return;
        long[] w = new long[iCount];
        int n = 0;
        long sum = 0;
        for (int k = 1; k <= iCount && sum < WINDOW_NS; k++) {
            long dt = intervals[(iHead - k + intervals.length) % intervals.length];
            w[n++] = dt;
            sum += dt;
        }
        long[] sorted = java.util.Arrays.copyOf(w, n);
        java.util.Arrays.sort(sorted);
        long median = sorted[n / 2];
        if (median <= 0) return;
        measuredFps = 1e9f / median;
        int onTime = 0;
        for (int i = 0; i < n; i++) if (w[i] <= median * 1.5) onTime++;
        onTimePct = Math.round(onTime * 100f / n);
    }

    private void updateReadouts() {
        displayHz = DeviceInfo.activeHz(a);
        int expected = Math.min(testFps, maxHz);
        if (measuredFps > 0) gauge.setValue(measuredFps);
        if (collectedNs < 1_500_000_000L) return;
        setReportReady(reportReady(collectedNs, measuredFps));
        Tabs.valueOf(tDisplay).setText(s(R.string.hz_value, Math.round(displayHz)));
        boolean ignored = Backend.ignored(a, expected, displayHz);
        boolean high = !ignored && !Backend.refused(a) && displayHz >= expected - 1 && measuredFps >= expected * 0.95f;
        if (!FpsApplier.isSupported(a)) {
            UiHelper.setChip(a, chip, s(R.string.v_not_supported), UiHelper.COL_WARN);
            verdict.setText(s(R.string.v_not_supported_body));
        } else if (ignored) {
            if (collectedNs < 3_000_000_000L) return;   // the switch may still be on its way
            UiHelper.setChip(a, chip, s(R.string.check_fail_title_unknown, expected), UiHelper.COL_ERROR);
            verdict.setText(s(R.string.brand_refused_body));
        } else if (expected <= 60) {
            UiHelper.setChip(a, chip, s(R.string.v_testing60), UiHelper.COL_PRIMARY);
            verdict.setText(s(R.string.v_testing60_body));
        } else if (high) {
            UiHelper.setChip(a, chip, s(R.string.v_works, expected), UiHelper.COL_TEAL);
            verdict.setText(s(R.string.tester_pacing, onTimePct));
        } else if (collectedNs >= 3_000_000_000L) {
            UiHelper.setChip(a, chip, s(R.string.v_clamped, Math.round(measuredFps)), UiHelper.COL_ERROR);
            verdict.setText(s(R.string.v_clamped_refresh));
        }
    }

    private String report() {
        return "Hyper120 Diagnostic Report\n" + FpsApplier.deviceReport(a) + "\n"
            + "Tested at: " + testFps + "Hz | "
            + String.format(Locale.US, "Display Mode: %.1f Hz | Measured: %.1f FPS (median of 2 s) | On time: %d%%",
                displayHz, measuredFps, onTimePct) + "\n" + FpsApplier.backgroundReport(a);
    }

    /** A measurement is finished once 1.5 s of frames after warm-up exist and stats were computed. */
    static boolean reportReady(long collectedNs, float measuredFps) {
        return collectedNs >= 1_500_000_000L && measuredFps > 0;
    }

    /** Issue title suffix. Never "Works" at 60 Hz or below: the triage workflow closes such titles as confirmed. */
    static String issueVerdict(int expected, float displayHz, float measuredFps, int testedHz) {
        int fps = Math.round(measuredFps);
        if (expected <= 60) return "Tested at " + testedHz + " Hz (" + fps + " FPS)";
        return displayHz >= expected - 1 && measuredFps >= expected * 0.95f
            ? "Works (" + fps + " FPS)" : "Clamped at " + fps + " FPS";
    }

    private void setReportReady(boolean ready) {
        if (report == null) return;
        report.setEnabled(ready);
        report.setAlpha(ready ? 1f : 0.4f);
    }

    private void openIssue() {
        if (!FpsApplier.isSupported(a)) {
            Toast.makeText(a, s(R.string.report_blocked_unsupported), Toast.LENGTH_LONG).show();
            return;
        }
        if (!reportReady(collectedNs, measuredFps)) return;
        try {
            int expected = Math.min(testFps, maxHz);
            String v = Backend.refused(a) || Backend.ignored(a, expected, displayHz)
                ? "Not applied (" + Math.round(measuredFps) + " FPS at " + testFps + " Hz)"
                : issueVerdict(expected, displayHz, measuredFps, testFps);
            String title = "[Compatibility] " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ") - " + v;
            String body = "### Device & Tester Output\n```\n" + report() + "\n```\n\n### Games Tested & Notes\n- Games tested:\n";
            UiHelper.openUrl(a, UiHelper.GITHUB_REPO_URL + "/issues/new?title=" + URLEncoder.encode(title, "UTF-8")
                + "&body=" + URLEncoder.encode(body, "UTF-8"));
        } catch (Exception e) {
            UiHelper.openUrl(a, UiHelper.GITHUB_REPO_URL + "/issues/new/choose");
        }
    }

    // ---------------------------------------------------------------- views

    /** 240° arc gauge with refresh-rate ticks; the needle value eases toward the measurement. */
    private static final class GaugeView extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final int[] marks;
        private final float max, density;
        private float value, shown;

        GaugeView(Context c, int[] marks, int maxHz) {
            super(c);
            this.marks = marks;
            this.max = Math.max(maxHz, 60) * 1.1f;
            density = c.getResources().getDisplayMetrics().density;
            float sw = 13 * density;
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeWidth(sw);
            track.setStrokeCap(Paint.Cap.ROUND);
            track.setColor(UiHelper.alpha(UiHelper.COL_TEXT, UiHelper.LIGHT ? 0.08f : 0.07f));
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeWidth(sw);
            arc.setStrokeCap(Paint.Cap.ROUND);
            tick.setStrokeWidth(2 * density);
            tick.setStrokeCap(Paint.Cap.ROUND);
            label.setTextSize(11 * density);
            label.setTextAlign(Paint.Align.CENTER);
            label.setTypeface(UiHelper.TF_BOLD);
            big.setTextSize(56 * density);
            big.setTextAlign(Paint.Align.CENTER);
            big.setTypeface(UiHelper.TF_DISPLAY);
            big.setColor(UiHelper.COL_TEXT);
            small.setTextSize(12 * density);
            small.setTextAlign(Paint.Align.CENTER);
            small.setTypeface(UiHelper.TF_BOLD);
            small.setLetterSpacing(0.2f);
            small.setColor(UiHelper.COL_MUTED);
        }

        void setValue(float v) { value = v; invalidate(); }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            setMeasuredDimension(width, (int) (width * 0.62f));
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float r = Math.min(w * 0.31f, h * 0.38f);
            float cx = w / 2f, cy = h * 0.58f + 6 * density;
            oval.set(cx - r, cy - r, cx + r, cy + r);
            SweepGradient sg = new SweepGradient(cx, cy,
                new int[]{UiHelper.COL_ACCENT_2, UiHelper.COL_PRIMARY, UiHelper.COL_TEAL, UiHelper.COL_ACCENT_2},
                new float[]{0f, 0.35f, 0.66f, 1f});
            Matrix m = new Matrix();
            m.setRotate(130f, cx, cy);
            sg.setLocalMatrix(m);
            arc.setShader(sg);
        }

        @Override protected void onDraw(Canvas c) {
            shown += (value - shown) * 0.16f;
            float start = 150f, sweep = 240f;
            c.drawArc(oval, start, sweep, false, track);
            c.drawArc(oval, start, sweep * Math.max(0.005f, Math.min(1f, shown / max)), false, arc);
            float cx = oval.centerX(), cy = oval.centerY(), r = oval.width() / 2f;
            for (int hz : marks) {
                double ang = Math.toRadians(start + sweep * Math.min(1f, hz / max));
                float cos = (float) Math.cos(ang), sin = (float) Math.sin(ang);
                float r1 = r + 13 * density, r2 = r + 19 * density, rl = r + 32 * density;
                boolean reached = shown >= hz - 4;
                tick.setColor(reached ? UiHelper.COL_TEXT : UiHelper.COL_DIM);
                label.setColor(reached ? UiHelper.COL_TEXT : UiHelper.COL_DIM);
                c.drawLine(cx + r1 * cos, cy + r1 * sin, cx + r2 * cos, cy + r2 * sin, tick);
                c.drawText(String.valueOf(hz), cx + rl * cos, cy + rl * sin + 4 * density, label);
            }
            c.drawText(shown < 1 ? "--" : String.valueOf(Math.round(shown)), cx, cy + 14 * density, big);
            c.drawText("FPS", cx, cy + 38 * density, small);
            if (Math.abs(value - shown) > 0.2f) postInvalidateOnAnimation();
        }
    }

    /** Puck gliding across a track: judder is easy to see at low refresh rates. */
    private static final class MotionBarView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG), puck = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float pos, dir = 1f;
        private long lastNs;

        MotionBarView(Context c) {
            super(c);
            trackPaint.setColor(UiHelper.alpha(UiHelper.COL_TEXT, 0.06f));
            puck.setColor(UiHelper.COL_PRIMARY);
        }

        void step(long t) {
            if (lastNs != 0L) {
                float dt = Math.min((t - lastNs) / 1e9f, 0.05f);
                pos += dir * dt * 1.6f;
                if (pos >= 1f) { pos = 1f; dir = -1f; } else if (pos <= 0f) { pos = 0f; dir = 1f; }
            }
            lastNs = t;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            c.drawRoundRect(0, 0, w, h, r, r, trackPaint);
            float pad = 3 * getResources().getDisplayMetrics().density, d = h - pad * 2, x = pad + pos * (w - pad * 2 - d);
            c.drawRoundRect(x, pad, x + d, pad + d, d / 2, d / 2, puck);
        }
    }
}
