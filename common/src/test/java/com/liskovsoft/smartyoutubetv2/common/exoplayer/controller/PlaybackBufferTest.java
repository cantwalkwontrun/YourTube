package com.liskovsoft.smartyoutubetv2.common.exoplayer.controller;

import com.google.android.exoplayer2.Player;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PlaybackBufferTest {
    private final PlaybackBuffer buffer = new PlaybackBuffer();

    @Test public void startupHasOneHundredStepsAndAccountsForSpeed() {
        buffer.stateChanged(true, Player.STATE_BUFFERING);
        for (int step = 1; step <= 100; step++) {
            assertEquals(step, buffer.percent(25L * step, 1f, 60_000, 0));
            assertEquals(step, buffer.percent(50L * step, 2f, 60_000, 0));
        }
        assertEquals(-1, buffer.percent(0, 1f, 60_000, 0));
        assertEquals(-1, buffer.percent(2000, Float.NaN, 0, 0));
        assertEquals(100, buffer.percent(Long.MAX_VALUE, 1f, -1, 0));
    }

    @Test public void stallsAndSponsorSeeksHaveDifferentTargets() {
        buffer.stateChanged(true, Player.STATE_READY);
        buffer.stateChanged(true, Player.STATE_BUFFERING);
        assertEquals(25, buffer.percent(1250, 1f, 60_000, 0));
        buffer.stateChanged(false, Player.STATE_BUFFERING);
        buffer.stateChanged(true, Player.STATE_BUFFERING);
        assertEquals(50, buffer.percent(1250, 1f, 60_000, 0));
        buffer.stateChanged(true, Player.STATE_READY);
        buffer.stateChanged(true, Player.STATE_BUFFERING);
        buffer.reset(); // Position discontinuity from an exact seek.
        buffer.stateChanged(true, Player.STATE_BUFFERING);
        assertEquals(50, buffer.percent(1250, 1f, 60_000, 0));
        assertEquals(50, buffer.percent(250, 1f, 60_000, 59_500));
        assertEquals(100, buffer.percent(500, 1f, 60_000, 59_500));
    }
}
