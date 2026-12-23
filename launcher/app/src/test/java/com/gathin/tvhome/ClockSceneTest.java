package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ClockSceneTest {
    @Test public void moveKeepsClearOfSecondTicksWithoutExtraWakeups() {
        for (int offset = 0; offset < 1000; offset++) {
            long now = 3_000_000_000L + offset;
            long first = ClockScene.nextMove(now, true);
            assertEquals(500, first % 1000);
            assertTrue(first - now >= 59_500 && first - now <= 60_500);
            assertEquals(first + 60_000, ClockScene.nextMove(first, true));
            assertEquals(first + 60_000, ClockScene.nextMove(first + 45, true));
        }
    }

    @Test public void otherClocksKeepTheirOriginalInterval() {
        assertEquals(60_901, ClockScene.nextMove(901, false));
    }
}
