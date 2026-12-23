package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SystemSettingsTest {
    @Test
    public void exportedPlaceholdersDoNotOfferAHomePicker() {
        assertFalse(SystemSettings.usablePage("com.android.tv.settings.EmptyStubActivity", true));
        assertFalse(SystemSettings.usablePage("com.amazon.tv.settings.CTSDummyActivity", true));
    }

    @Test
    public void missingOrPrivatePagesAreUnavailable() {
        assertFalse(SystemSettings.usablePage(null, true));
        assertFalse(SystemSettings.usablePage("", true));
        assertFalse(SystemSettings.usablePage("com.android.settings.HomeSettings", false));
    }

    @Test
    public void workingPagesRemainAvailableOnTheSameFirmware() {
        assertTrue(SystemSettings.usablePage("com.android.tv.settings.MainSettings", true));
        assertTrue(SystemSettings.usablePage("com.android.tv.settings.device.apps.AppManagementActivity", true));
        assertTrue(SystemSettings.usablePage("com.android.settings.HomeSettings", true));
    }
}
