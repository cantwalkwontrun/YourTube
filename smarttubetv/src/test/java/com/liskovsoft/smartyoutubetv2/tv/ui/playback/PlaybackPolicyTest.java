package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SegmentClock;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class PlaybackPolicyTest {
    private SponsorSegment segment(long start,long end) {
        return new SponsorSegment() {
            public long getStartMs(){return start;}
            public long getEndMs(){return end;}
            public String getAction(){return "skip";}
            public String getCategory(){return "sponsor";}
            public long getVideoDurationMs(){return 120000;}
        };
    }

    @Test public void rangesAreHalfOpenAndGapsSurvive() {
        SponsorSegment s=segment(12000,19120);
        assertFalse(SegmentClock.contains(s,11999));
        assertTrue(SegmentClock.contains(s,12000));
        assertTrue(SegmentClock.contains(s,19119));
        assertFalse(SegmentClock.contains(s,19120));
        for(int gap : new int[]{1,10,100,400,2999,3000,3001}) {
            assertEquals(19120,SegmentClock.endOfRun(Arrays.asList(s,segment(19120+gap,30000)),12000,120000));
        }
    }
    @Test public void overlapAndDurationLimits() {
        List<SponsorSegment> items=Arrays.asList(segment(1000,12000),segment(2000,3000),segment(11999,19000),segment(19000,24000));
        assertEquals(24000,SegmentClock.endOfRun(items,1000,120000));
        assertEquals(23000,SegmentClock.endOfRun(items,5000,23000));
        assertEquals(999,SegmentClock.endOfRun(items,999,120000));
        assertTrue(SegmentClock.valid(items.get(0),120001));
        assertFalse(SegmentClock.valid(items.get(0),110000));
        assertFalse(SegmentClock.valid(segment(4000,3000),120000));
    }
    @Test public void clockFollowsPlaybackRateWithoutSkippingEarly() {
        Random random=new Random(107);
        for(int quarter=1;quarter<=12;quarter++) {
            float rate=quarter/4f;
            for(int i=0;i<1000;i++) {
                long start=5000+random.nextInt(100000);
                double media=start-random.nextInt(5000)-1;
                SponsorSegment segment=segment(start,start+5000);
                int ticks=0;
                while (media<start) {
                    assertFalse(SegmentClock.contains(segment,(long)media));
                    long step=SegmentClock.delay(start-(long)media,rate);
                    assertTrue(step>=2 && step<=500);
                    media+=step*rate;
                    assertTrue(++ticks<100);
                }
                assertTrue(SegmentClock.contains(segment,(long)media));
                assertTrue(media-start<7);
            }
        }
        assertEquals(10000,SegmentClock.wallTime(20000,2));
        assertEquals(40000,SegmentClock.wallTime(20000,.5f));
    }
    @Test public void timeoutAndKeyPolicy() {
        assertFalse(CinemaPolicy.expire(90000,0,true,false,true));
        assertFalse(CinemaPolicy.expire(6000,5,true,true,true));
        assertFalse(CinemaPolicy.expire(6000,5,true,false,false));
        assertFalse(CinemaPolicy.expire(4999,5,true,false,true));
        assertTrue(CinemaPolicy.expire(5000,5,true,false,true));
        assertEquals(5000,CinemaPolicy.step(5000,0,1));
        assertEquals(-15000,CinemaPolicy.step(5000,7,-1));
        assertEquals(0,CinemaPolicy.seek(1200,-10000,80000));
        assertEquals(80000,CinemaPolicy.seek(79999,10000,80000));
        boolean[] enabled={true,false,false,true};
        assertEquals(3,CinemaPolicy.move(0,1,enabled));
        assertEquals(0,CinemaPolicy.move(3,-1,enabled));
    }
    @Test public void cursorSurvivesRepeatedVideos() {
        List<String> ids=Arrays.asList("a","b","a","c");
        assertEquals(0,CinemaPolicy.indexForOccurrence(ids,"a",0));
        assertEquals(2,CinemaPolicy.indexForOccurrence(ids,"a",1));
        assertEquals(-1,CinemaPolicy.indexForOccurrence(ids,"a",2));
    }
}
