package com.custom.game120hz;

import static org.junit.Assert.*;

import org.junit.Test;

public class DeviceInfoTest {
    @Test public void oversizedThermalTypeIsSkippedNotThrown() {
        String dump = "Temperature{mValue=40.0, mType=99999999999, mName=x}\n"
            + "Temperature{mValue=45.5, mType=0, mName=cpu0}\n";
        DeviceInfo.Temps t = DeviceInfo.parseThermal(dump);
        assertEquals(45.5f, t.cpu, 0.001f);
    }
}
