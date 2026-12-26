package com.example.brahmastra;

import com.example.brahmastra.utils.DynamicColorApplier;
import com.example.brahmastra.utils.MonetColorExtractor;
import com.example.brahmastra.utils.MonetColorScheme;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * JVM unit tests verifying WCAG contrast guarantees, tonal style variants,
 * hue-diverse 4-seed selection, monochrome fallback, and hex formatting.
 */
public class MonetColorEngineTest {

    private static final int[] TEST_SEEDS = {
            0xFF1A73E8, // Blue
            0xFF386A20, // Sage
            0xFF9C4146, // Terracotta
            0xFF6750A4, // Lavender
            0xFF5F6368, // Monochrome gray
            0xFFFFEB3B, // Bright yellow (hard contrast case)
            0xFF00BFA5, // Aurora teal
            0xFF000000  // Pure black edge case
    };

    @Test
    public void allStylesContrastsModesMeetWcagContrast() {
        for (int seed : TEST_SEEDS) {
            for (String style : MonetColorScheme.ALL_STYLES) {
                for (String contrast : MonetColorScheme.ALL_CONTRASTS) {
                    double minText = MonetColorScheme.CONTRAST_HIGH.equals(contrast) ? 7.0
                            : (MonetColorScheme.CONTRAST_MEDIUM.equals(contrast) ? 5.5 : 4.5);
                    double minUi = MonetColorScheme.CONTRAST_HIGH.equals(contrast) ? 4.5 : 3.0;

                    for (boolean isDark : new boolean[]{false, true}) {
                        MonetColorScheme scheme = MonetColorScheme.generate(seed, style, contrast, isDark);
                        String ctx = String.format("seed=%06X style=%s contrast=%s dark=%b",
                                seed & 0xFFFFFF, style, contrast, isDark);

                        assertTrue(ctx + " minText=" + scheme.getMinTextContrast(),
                                scheme.getMinTextContrast() >= minText);
                        assertTrue(ctx + " outline/surface",
                                MonetColorScheme.calculateContrast(scheme.outline, scheme.surface) >= minUi);
                        assertTrue(ctx + " primary/surface",
                                MonetColorScheme.calculateContrast(scheme.primary, scheme.surface) >= minUi);
                        assertEquals(ctx + " triad len", 3, scheme.toSwatchTriad().length);
                    }
                }
            }
        }
    }

    @Test
    public void monochromeStyleProducesPureGrayscale() {
        MonetColorScheme light = MonetColorScheme.generate(
                0xFFFF5722, MonetColorScheme.STYLE_MONOCHROME, MonetColorScheme.CONTRAST_STANDARD, false);
        MonetColorScheme dark = MonetColorScheme.generate(
                0xFF00BFA5, MonetColorScheme.STYLE_MONOCHROME, MonetColorScheme.CONTRAST_HIGH, true);

        assertGrayscale("light.primary", light.primary);
        assertGrayscale("light.primaryContainer", light.primaryContainer);
        assertGrayscale("light.secondary", light.secondary);
        assertGrayscale("light.tertiary", light.tertiary);
        assertGrayscale("light.surface", light.surface);

        assertGrayscale("dark.primary", dark.primary);
        assertGrayscale("dark.primaryContainer", dark.primaryContainer);
        assertGrayscale("dark.surface", dark.surface);
    }

    @Test
    public void selectFourDistinctSeedsMaintainsHueSeparation() {
        int[] richInput = {
                0xFF00BFA5, // teal
                0xFF00C4AA, // near-duplicate teal (should be skipped)
                0xFF5C6BC0, // indigo
                0xFFFF7043, // coral
                0xFFFFB300  // amber
        };
        int[] seeds = MonetColorExtractor.selectFourDistinctFromColors(
                richInput, 0xFF00BFA5, 0xFF5C6BC0, 0xFFFF7043, 0xFF1A73E8);

        assertEquals(4, seeds.length);
        float[] h1 = new float[3];
        float[] h2 = new float[3];
        for (int i = 0; i < seeds.length; i++) {
            MonetColorScheme.colorToHsl(seeds[i], h1);
            for (int j = i + 1; j < seeds.length; j++) {
                MonetColorScheme.colorToHsl(seeds[j], h2);
                float diff = Math.abs(h1[0] - h2[0]);
                float circularDist = Math.min(diff, 360f - diff);
                assertTrue("Expected hue distance >= 28°, got " + circularDist, circularDist >= 28f);
            }
        }
    }

    @Test
    public void selectFourDistinctSeedsMonochromeFallbackSynthesizesFour() {
        int[] monoInput = {0xFF5F6368};
        int[] seeds = MonetColorExtractor.selectFourDistinctFromColors(
                monoInput, 0xFF5F6368, 0, 0, 0xFF5F6368);

        assertEquals(4, seeds.length);
        for (int i = 0; i < seeds.length; i++) {
            assertEquals("Seed must be opaque", 0xFF, (seeds[i] >>> 24) & 0xFF);
            for (int j = i + 1; j < seeds.length; j++) {
                assertNotEquals("Fallback monochrome seeds should be distinct", seeds[i], seeds[j]);
            }
        }
    }

    @Test
    public void toHexStringFormatsUppercaseRgb() {
        assertEquals("#1A73E8", DynamicColorApplier.toHexString(0xFF1A73E8));
        assertEquals("#00BFA5", DynamicColorApplier.toHexString(0x8000BFA5));
        assertEquals("#000000", DynamicColorApplier.toHexString(0xFF000000));
        assertEquals("#FFFFFF", DynamicColorApplier.toHexString(0xFFFFFFFF));
    }

    @Test
    public void cacheKeysDistinguishStyleContrastAndMode() {
        MonetColorScheme a = MonetColorScheme.generate(
                0xFF1A73E8, MonetColorScheme.STYLE_TONAL_SPOT, MonetColorScheme.CONTRAST_STANDARD, false);
        MonetColorScheme b = MonetColorScheme.generate(
                0xFF1A73E8, MonetColorScheme.STYLE_VIBRANT, MonetColorScheme.CONTRAST_STANDARD, false);
        MonetColorScheme c = MonetColorScheme.generate(
                0xFF1A73E8, MonetColorScheme.STYLE_TONAL_SPOT, MonetColorScheme.CONTRAST_HIGH, false);
        MonetColorScheme d = MonetColorScheme.generate(
                0xFF1A73E8, MonetColorScheme.STYLE_TONAL_SPOT, MonetColorScheme.CONTRAST_STANDARD, true);

        assertNotEquals(a.cacheKey(), b.cacheKey());
        assertNotEquals(a.cacheKey(), c.cacheKey());
        assertNotEquals(a.cacheKey(), d.cacheKey());
    }

    private static void assertGrayscale(String label, int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        assertEquals(label + " R==G", r, g);
        assertEquals(label + " G==B", g, b);
    }
}
