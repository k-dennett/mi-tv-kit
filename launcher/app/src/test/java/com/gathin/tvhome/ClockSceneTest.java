package com.gathin.tvhome;

import android.view.Gravity;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ClockSceneTest {
    @Test public void noticeUsesTheOppositeEdgeAsTheClockMoves() {
        assertEquals(Gravity.BOTTOM, ClockNotice.edge(1080, 20f, 350));
        assertEquals(Gravity.TOP, ClockNotice.edge(1080, 650f, 350));
        assertEquals(Gravity.BOTTOM, ClockNotice.edge(1080, 365f, 350));
        assertEquals(Gravity.TOP, ClockNotice.edge(1080, 365.5f, 350));
    }

    @Test public void aShortWaitingMessageAndAFullClockCanUseDifferentEdges() {
        assertEquals(Gravity.BOTTOM, ClockNotice.edge(1080, 420f, 120));
        assertEquals(Gravity.TOP, ClockNotice.edge(1080, 420f, 360));
    }

    @Test public void sleepTimerUsesRemainingMinutesWhileWaitingForTheClock() {
        assertEquals(90, GoSleep.remainingMinutes(90 * 60_000L));
        assertEquals(15, GoSleep.remainingMinutes(15 * 60_000L - 500));
        assertEquals(2, GoSleep.remainingMinutes(60_001));
        assertEquals(1, GoSleep.remainingMinutes(60_000));
        assertEquals(1, GoSleep.remainingMinutes(1));
    }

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
