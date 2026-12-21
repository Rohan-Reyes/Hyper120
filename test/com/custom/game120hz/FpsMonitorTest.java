package com.custom.game120hz;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class FpsMonitorTest {
    // Trimmed from "dumpsys SurfaceFlinger --timestats -dump" on a Xiaomi 14, HyperOS 4 (Android 17).
    private static final String DUMP = "totalFrames = 172\n--\nuid = 10362\n"
        + "layerName = VRI-com.instagram.android/com.instagram.mainactivity.InstagramMainActivity#272430\n--\n"
        + "totalFrames = 145\ndroppedFrames = 0\n--\npresent2present histogram is as below:\n"
        + "0ms=0 7ms=0 8ms=134 9ms=0 16ms=2 24ms=1 58ms=3 66ms=1 74ms=1 86ms=1 110ms=1 300ms=1 1000ms=0\n--\n"
        + "uid = 10142\nlayerName = VRI-GestureStubLeft#123243\n--\ntotalFrames = 23\n--\n"
        + "present2present histogram is as below:\n8ms=21 24ms=1 300ms=1\n";

    @Test public void readsLayers() {
        List<FpsMonitor.Layer> l = FpsMonitor.parse(DUMP);
        assertEquals(2, l.size());   // the global totals before the first uid are not a layer
        assertEquals(10362, l.get(0).uid);
        assertEquals(145, l.get(0).frames);
        assertTrue(l.get(0).name.contains("com.instagram.android"));
        assertEquals(134, l.get(0).hist[8]);
        assertEquals(1, l.get(0).hist[300]);
        assertEquals(23, l.get(1).frames);
    }

    @Test public void survivesNoise() {
        assertTrue(FpsMonitor.parse("").isEmpty());
        assertTrue(FpsMonitor.parse("Can't find service: SurfaceFlinger").isEmpty());
        assertNull(FpsMonitor.parse("uid = x\npresent2present histogram is as below:\n").get(0).hist);
    }
}
