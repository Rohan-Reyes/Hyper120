package com.custom.game120hz;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

/** Glass panes reuse their gradients while the light or a finger moves: nothing is allocated per draw. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w400dp-h890dp-xxhdpi")
public class GlassAllocTest {
    private int quality;
    private float lx, ly;

    @Before public void save() {
        quality = Glass.quality;
        lx = Glass.Light.I.x;
        ly = Glass.Light.I.y;
    }

    @After public void restore() {
        Glass.quality = quality;
        Glass.Light.I.x = lx;
        Glass.Light.I.y = ly;
    }

    private static Glass.Surface pane() {
        Glass.Surface s = new Glass.Surface(3f, 16f, 0, false, 0, 0);
        s.setBounds(0, 0, 300, 120);
        return s;
    }

    private static Shader shader(Glass.Surface s, String paint) {
        return ((Paint) ReflectionHelpers.getField(s, paint)).getShader();
    }

    private static void press(Glass.Surface s, float x, float y) {
        s.setHotspot(x, y);
        s.setState(new int[]{android.R.attr.state_pressed});
    }

    @Test public void pressedPaneKeepsItsTouchShader() {
        Glass.quality = Glass.FULL;
        Glass.Surface s = pane();
        Canvas c = new Canvas(Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888));
        press(s, 40, 30);
        s.draw(c);
        s.draw(c);   // the press fades in from the second draw
        Shader first = shader(s, "touch");
        assertNotNull(first);
        for (int i = 0; i < 6; i++) {
            s.setHotspot(40 + i * 20, 30 + i * 5);
            s.draw(c);
            assertSame(first, shader(s, "touch"));
        }
    }

    @Test public void basicPaneKeepsItsTouchShaderToo() {
        Glass.quality = Glass.BASIC;
        Glass.Surface s = pane();
        Canvas c = new Canvas(Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888));
        press(s, 40, 30);
        s.draw(c);
        s.draw(c);
        Shader first = shader(s, "touch");
        assertNotNull(first);
        for (int i = 0; i < 6; i++) {
            s.setHotspot(40 + i * 20, 30 + i * 5);
            s.draw(c);
            assertSame(first, shader(s, "touch"));
        }
        assertNull("basic draws no lit rim", shader(s, "rim"));
        assertNull("basic draws no sheen", shader(s, "sheen"));
    }

    @Test public void movingLightKeepsRimAndSheenShaders() {
        Glass.quality = Glass.FULL;
        Glass.Surface s = pane();
        Canvas c = new Canvas(Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888));
        s.draw(c);
        Shader rim = shader(s, "rim"), sheen = shader(s, "sheen");
        assertNotNull(rim);
        assertNotNull(sheen);
        for (int i = 1; i <= 6; i++) {
            Glass.Light.I.x = -0.35f + i * 0.1f;
            Glass.Light.I.y = -0.94f + i * 0.05f;
            s.draw(c);
            assertSame(rim, shader(s, "rim"));
            assertSame(sheen, shader(s, "sheen"));
        }
    }

    @Test public void pressedPaneStillLightsUnderTheFinger() {
        Glass.quality = Glass.LITE;
        Glass.Surface s = pane();
        Bitmap bmp = Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        press(s, 60, 60);
        for (int i = 0; i < 8; i++) s.draw(c);   // press animation reaches full
        int near = bmp.getPixel(60, 60), far = bmp.getPixel(290, 110);
        assertTrue("brighter at the finger than far from it", brightness(near) > brightness(far));
    }

    private static int brightness(int p) {
        return ((p >> 16) & 255) + ((p >> 8) & 255) + (p & 255);
    }
}
