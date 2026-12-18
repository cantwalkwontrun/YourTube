package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CinemaControlsExtraTest {
    @Test public void previewCannotUndoLaterPauseOrTakeOverPhonePlayback() {
        assertTrue(CinemaPolicy.ownsPreviewPause(8,8,false,false));
        assertFalse(CinemaPolicy.ownsPreviewPause(8,9,false,false));
        assertFalse(CinemaPolicy.ownsPreviewPause(8,10,false,false));
        assertFalse(CinemaPolicy.ownsPreviewPause(8,8,true,false));
        assertFalse(CinemaPolicy.ownsPreviewPause(8,8,false,true));
    }

    @Test public void allButtonCombinationsReachOnlyEnabledNeighbours() {
        boolean[] enabled = new boolean[8];
        for (int mask = 1; mask < 256; mask++) {
            int previous = -1;
            for (int i = 0; i < enabled.length; i++) enabled[i] = (mask & (1 << i)) != 0;
            for (int i = 0; i < enabled.length; i++) {
                if (!enabled[i]) continue;
                assertEquals(previous < 0 ? i : previous, CinemaPolicy.move(i, -1, enabled));
                if (previous >= 0) assertEquals(i, CinemaPolicy.move(previous, 1, enabled));
                previous = i;
            }
            assertEquals(previous, CinemaPolicy.move(previous, 1, enabled));
        }
    }

    @Test public void configuredSeekIntervalsAccelerateOnSeventhRepeatAndClamp() {
        for (int seconds : new int[]{1, 2, 3, 5, 7, 10, 15, 20, 30, 60}) {
            int interval = seconds * 1000;
            for (int sign : new int[]{-1, 1}) {
                assertEquals(sign * interval, CinemaPolicy.step(interval, 6, sign));
                long step = CinemaPolicy.step(interval, 7, sign);
                assertEquals(sign * 3L * interval, step);
                assertEquals(sign < 0 ? 0 : 3000, CinemaPolicy.seek(1500, step, 3000));
            }
        }
        assertEquals(-10000L, CinemaPolicy.step(0, 0, -1));
        assertEquals(30000L, CinemaPolicy.step(-1, 7, 1));
    }

    @Test public void timeoutRequiresActivePlaybackAndWindowFocus() {
        for (int seconds = 1; seconds <= 15; seconds++) {
            long threshold = seconds * 1000L;
            assertFalse(CinemaPolicy.expire(threshold - 1, seconds, true, false, true));
            assertTrue(CinemaPolicy.expire(threshold, seconds, true, false, true));
            assertFalse(CinemaPolicy.expire(threshold, seconds, false, false, true));
            assertFalse(CinemaPolicy.expire(threshold, seconds, true, true, true));
            assertFalse(CinemaPolicy.expire(threshold, seconds, true, false, false));
        }
    }

    @Test public void cursorDistinguishesDuplicateAndHashCollidingIds() {
        List<String> queue = Arrays.asList("FB", "Ea", null, "FB", "Ea", "Ea");
        assertEquals(3, CinemaPolicy.indexForOccurrence(queue, "FB", 1));
        assertEquals(5, CinemaPolicy.indexForOccurrence(queue, "Ea", 2));
        assertEquals(-1, CinemaPolicy.indexForOccurrence(queue, "FB", 2));
        assertEquals(-1, CinemaPolicy.indexForOccurrence(queue, null, 0));
    }
}
