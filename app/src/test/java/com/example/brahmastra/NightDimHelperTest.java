package com.example.brahmastra;

import com.example.brahmastra.utils.NightDimHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * JVM unit tests for {@link NightDimHelper}.
 */
public class NightDimHelperTest {

    @Test
    public void isNightTime_handlesMidnightWraparoundAndEdgeHours() {
        assertFalse(NightDimHelper.isNightTime(18, 19, 7));
        assertTrue(NightDimHelper.isNightTime(19, 19, 7));
        assertTrue(NightDimHelper.isNightTime(23, 19, 7));
        assertTrue(NightDimHelper.isNightTime(0, 19, 7));
        assertTrue(NightDimHelper.isNightTime(6, 19, 7));
        assertFalse(NightDimHelper.isNightTime(7, 19, 7));
        assertFalse(NightDimHelper.isNightTime(12, 19, 7));

        // Same-day window and equal-hour window
        assertTrue(NightDimHelper.isNightTime(10, 9, 17));
        assertFalse(NightDimHelper.isNightTime(17, 9, 17));
        assertFalse(NightDimHelper.isNightTime(12, 12, 12));

        // Negative / out-of-range hour normalization
        assertTrue(NightDimHelper.isNightTime(25, 19, 7));
        assertTrue(NightDimHelper.isNightTime(-1, 19, 7));
    }

    @Test
    public void computeCombinedScrimColor_leavesInactiveUnchangedAndDarkensActive() {
        int baseScrim = 0x40203040; // alpha=64, RGB=(32,48,64)
        assertEquals(baseScrim, NightDimHelper.computeCombinedScrimColor(baseScrim, false, true));
        assertEquals(baseScrim, NightDimHelper.computeCombinedScrimColor(baseScrim, false, false));

        int lightDimmed = NightDimHelper.computeCombinedScrimColor(baseScrim, true, true);
        int darkDimmed = NightDimHelper.computeCombinedScrimColor(baseScrim, true, false);

        int baseA = (baseScrim >>> 24) & 0xFF;
        int lightA = (lightDimmed >>> 24) & 0xFF;
        int darkA = (darkDimmed >>> 24) & 0xFF;
        assertTrue(lightA > darkA);
        assertTrue(darkA > baseA);
        assertTrue(((lightDimmed >>> 16) & 0xFF) < ((baseScrim >>> 16) & 0xFF));
        assertTrue(((darkDimmed >>> 16) & 0xFF) < ((baseScrim >>> 16) & 0xFF));

        // Custom intensity clamping and hour formatting
        assertEquals("7 PM", NightDimHelper.formatHour(19));
        assertEquals("12 AM", NightDimHelper.formatHour(0));
        assertEquals("12 PM", NightDimHelper.formatHour(12));
        assertEquals(NightDimHelper.MIN_INTENSITY_PCT, NightDimHelper.clampIntensityPct(0));
        assertEquals(NightDimHelper.MAX_INTENSITY_PCT, NightDimHelper.clampIntensityPct(95));
        int strongDim = NightDimHelper.computeCombinedScrimColor(baseScrim, true, false, 65);
        assertTrue(((strongDim >>> 24) & 0xFF) > darkA);
    }
}
