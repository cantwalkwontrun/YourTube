package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CinemaAccessibilityTest {
    @Test public void physicalArrowsMirrorRowsButKeepChronologicalSeeking() {
        for(boolean right:new boolean[]{false,true}) {
            int direction=right?1:-1;
            assertEquals(direction,CinemaPolicy.horizontalStep(right,false,false));
            assertEquals(-direction,CinemaPolicy.horizontalStep(right,true,false));
            assertEquals(direction,CinemaPolicy.horizontalStep(right,true,true));
        }
    }

    @Test public void explorationAndManualTimeoutPreventAutoHide() {
        assertEquals(0,CinemaPolicy.timeoutMillis(0,60000,false));
        assertEquals(0,CinemaPolicy.timeoutMillis(2,60000,true));
        assertEquals(15000,CinemaPolicy.timeoutMillis(15,1000,false));
        int timeout=CinemaPolicy.timeoutMillis(2,12500,false);
        assertEquals(12500,timeout);
        assertFalse(CinemaPolicy.expireMillis(12499,timeout,true,false,true));
        assertTrue(CinemaPolicy.expireMillis(12500,timeout,true,false,true));
        assertFalse(CinemaPolicy.expireMillis(Long.MAX_VALUE,0,true,false,true));
        assertEquals(Integer.MAX_VALUE,CinemaPolicy.timeoutMillis(Integer.MAX_VALUE,0,false));
    }

    @Test public void everyQuarterSpeedRemainsInTheSevenChipWindow() {
        int seen=0;
        for (int rate=1;rate<=12;rate++) {
            int start=CinemaPolicy.speedStart(rate);
            assertTrue(start>=1 && start+6<=12);
            assertTrue(rate>=start && rate<start+7);
            for (int i=start;i<start+7;i++) seen|=1<<(i-1);
        }
        assertEquals(4095,seen);
    }

    @Test public void pendingSpeedCannotStickOnPauseOrAcrossVideos() {
        assertTrue(CinemaPolicy.pendingSpeed(1.25f,1f,true,1499));
        assertFalse(CinemaPolicy.pendingSpeed(1.25f,1f,true,1500));
        assertFalse(CinemaPolicy.pendingSpeed(1.25f,1.25f,true,42));
        assertFalse(CinemaPolicy.pendingSpeed(1.25f,1f,false,42));
        assertFalse(CinemaPolicy.pendingSpeed(0,1f,true,42));
    }

    @Test public void estimateIncludesAdvancedSpeedsAndUnknownCurrentDuration() {
        assertEquals(30000,CinemaPolicy.remainingMillis(30000,10000,40000,2f));
        assertEquals(1200000,CinemaPolicy.remainingMillis(30000,10000,40000,.05f));
        assertEquals(10000,CinemaPolicy.remainingMillis(Long.MIN_VALUE,80000,40000,4f));
        assertEquals(40000,CinemaPolicy.remainingMillis(30000,60000,40000,0f));
        assertEquals(Long.MAX_VALUE,CinemaPolicy.remainingMillis(Long.MAX_VALUE,0,Long.MAX_VALUE,.25f));
    }

    @Test public void everyQueueCursorIsVisibleAtEveryThumbnailSize() {
        for (int visible=2;visible<=4;visible++) {
            assertEquals(0,CinemaPolicy.queueStart(0,0,visible));
            for (int size=1;size<=350;size++) {
                for (int cursor=0;cursor<size;cursor++) {
                    int start=CinemaPolicy.queueStart(cursor,size,visible);
                    assertTrue(start>=0 && start<=cursor && cursor<start+visible);
                    assertTrue(size<visible || start+visible<=size);
                }
            }
        }
    }

    @Test public void phoneRefreshPrefersSameObjectThenSameOccurrenceThenNearestPosition() {
        List<String> ids=Arrays.asList("a","b","a","a");
        assertEquals(3,CinemaPolicy.queueCursor(3,1,ids,"a",1));
        assertEquals(2,CinemaPolicy.queueCursor(-1,1,ids,"a",1));
        assertEquals(3,CinemaPolicy.queueCursor(-1,19,ids,"removed",0));
        assertEquals(0,CinemaPolicy.queueCursor(-1,19,Collections.emptyList(),"removed",0));
    }

    @Test public void staleSeekPositionsAreClampedBeforeApplyingAnAdjustment() {
        assertEquals(9000,CinemaPolicy.seek(11000,-1000,10000));
        assertEquals(1000,CinemaPolicy.seek(-10000,1000,10000));
        assertEquals(0,CinemaPolicy.seek(10000,1000,Long.MIN_VALUE));
        assertEquals(Long.MAX_VALUE,CinemaPolicy.seek(Long.MAX_VALUE-1,1000,Long.MAX_VALUE));
    }
}
