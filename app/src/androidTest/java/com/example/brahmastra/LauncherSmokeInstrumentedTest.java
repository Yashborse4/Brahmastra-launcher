package com.example.brahmastra;

import android.content.Context;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Flavor-aware instrumented smoke test verifying the target package name matches
 * {@link BuildConfig#APPLICATION_ID} and {@link ModernLauncherActivity} launches cleanly.
 */
@RunWith(AndroidJUnit4.class)
public class LauncherSmokeInstrumentedTest {

    @Test
    public void appContext_matchesFlavorApplicationId() {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(BuildConfig.APPLICATION_ID, appContext.getPackageName());
    }

    @Test
    public void modernLauncherActivity_launchesWithoutCrash() {
        try (ActivityScenario<ModernLauncherActivity> scenario =
                     ActivityScenario.launch(ModernLauncherActivity.class)) {
            scenario.onActivity(activity -> assertNotNull(activity));
        }
    }
}
