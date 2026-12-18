package com.example.brahmastra;

import com.example.brahmastra.adapters.AppInfoDiffCallback;
import com.example.brahmastra.models.AppInfo;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for core Brahmastra Launcher models, adapters, and configuration.
 */
public class BrahmastraUnitTest {

    @Test
    public void appInfoDiffCallback_detectsSameItemsAndChangedLabels() {
        List<AppInfo> oldList = Arrays.asList(
                new AppInfo("com.fighterchecks", "FighterChecks", null),
                new AppInfo("com.su30", "SU30", null)
        );
        List<AppInfo> newList = Arrays.asList(
                new AppInfo("com.fighterchecks", "Anudarshan", null),
                new AppInfo("com.su30", "SU30", null)
        );

        AppInfoDiffCallback callback = new AppInfoDiffCallback(oldList, newList);
        assertEquals(2, callback.getOldListSize());
        assertEquals(2, callback.getNewListSize());
        assertTrue(callback.areItemsTheSame(0, 0));
        assertFalse(callback.areContentsTheSame(0, 0));
        assertTrue(callback.areItemsTheSame(1, 1));
        assertTrue(callback.areContentsTheSame(1, 1));
    }

    @Test
    public void appConfig_containsRequiredOrganizationPackagesAndDefaults() {
        List<String> allowed = Arrays.asList(AppConfig.ALLOWED_PACKAGES);
        assertTrue(allowed.contains("com.fighterchecks"));
        assertTrue(allowed.contains("com.su30"));
        assertTrue(AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS.contains("Power off"));
        assertTrue(AppConfig.SESSION_TIMEOUT_MS > 0);
    }
}
