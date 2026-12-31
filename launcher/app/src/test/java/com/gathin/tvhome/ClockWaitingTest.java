package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ClockWaitingTest {
    @Test public void automaticTimeDistinguishesNoNetworkFromUnvalidatedAccess() {
        assertEquals(R.string.kit_clock_offline, ClockWaiting.message(1, true, false));
        assertEquals(R.string.kit_clock_waiting, ClockWaiting.message(1, false, false));
        assertEquals(R.string.kit_clock_syncing, ClockWaiting.message(1, false, true));
    }

    @Test public void manualTimeAndUnreadableSettingsDoNotMakeNetworkClaims() {
        for (int state : new int[]{0, -1}) {
            int expected = state == 0 ? R.string.kit_clock_manual : R.string.kit_clock_waiting;
            assertEquals(expected, ClockWaiting.message(state, true, false));
            assertEquals(expected, ClockWaiting.message(state, false, false));
            assertEquals(expected, ClockWaiting.message(state, false, true));
        }
    }
}
