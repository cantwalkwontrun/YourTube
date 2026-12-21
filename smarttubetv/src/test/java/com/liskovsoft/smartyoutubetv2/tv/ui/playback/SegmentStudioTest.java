package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import org.junit.Test;
import org.json.*;
import static org.junit.Assert.*;

public class SegmentStudioTest {
    @Test public void skipOrMuteMustReachInsideWindowBeforeEnd() {
        assertTrue(SegmentStudio.missedWindow("skip",10120,10100));
        assertTrue(SegmentStudio.missedWindow("mute",10100,10100));
        assertFalse(SegmentStudio.missedWindow("mute",10099,10100));
        assertFalse(SegmentStudio.missedWindow("poi",10100,10100));
    }
    private static final String ID="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final long LENGTH=600000;
    private final StudioDrafts group=new StudioDrafts();

    private SponsorDraft add(long start,long end) {
        SponsorDraft d=new SponsorDraft();
        d.start=start;d.end=end;
        group.items.add(d);group.duration=LENGTH;
        return d;
    }

    @Test public void presentationOrderAndVariableIntervals() {
        StudioFrames f=new StudioFrames(25);
        for (long pts:new long[]{100000,170000,140000,210000,210000}) f.queued(pts);
        assertEquals(140000,f.step(170000,-1));
        assertEquals(170000,f.step(100000,2));
        assertEquals(100000,f.step(210000,-3));
        f.queued(900000);
        assertEquals(250000,f.step(210000,1));
        f.onVideoFrameAboutToBeRendered(170000,0,null);
        assertEquals(170000,f.renderedUs());
        f.reset();
        assertEquals(-1,f.renderedUs());
    }

    @Test public void fractionalRatesRoundOncePerJump() {
        StudioFrames f=new StudioFrames(30000f/1001);
        for(int count:new int[]{1,5,10,20,50,100}) {
            long next=f.step(0,count);
            assertEquals(count*1001000d/30,next,1);
            assertEquals(0,f.step(next,-count));
        }
    }

    @Test public void editedDraftMustBePreviewedAgain() throws Exception {
        SponsorDraft d=add(2000,6000);
        assertFalse(group.ready(LENGTH));
        group.previews.add(d.previewKey(LENGTH));
        assertTrue(group.ready(LENGTH));
        assertFalse(group.ready(LENGTH+1));
        d.end++;
        assertFalse(group.ready(LENGTH));
        d.end--;
        d.action="mute";
        assertFalse(group.ready(LENGTH));
        d.action="skip";d.category="intro";
        assertFalse(group.ready(LENGTH));
        try {group.submission("01234567890",ID,LENGTH,"fixture");fail();} catch(JSONException expected){}
    }

    @Test public void batchRoundTripAndUncertainDelivery() throws Exception {
        SponsorDraft first=add(5000,10000),second=add(10000,14000);
        group.index=1;
        group.previews.add(first.previewKey(LENGTH));
        assertFalse(group.ready(LENGTH));
        group.previews.add(second.previewKey(LENGTH));
        StudioDrafts saved=StudioDrafts.read(new JSONObject(group.local().toString()));
        assertTrue(saved.ready(LENGTH));
        assertEquals(10000,saved.current().start);
        assertEquals(2,saved.submission("01234567890",ID,LENGTH,"fixture").getJSONArray("segments").length());
        saved.uncertain=true;
        assertFalse(StudioDrafts.read(saved.local()).ready(LENGTH));
    }

    @Test public void previousDraftFormatNeverGrantsApproval() throws Exception {
        SponsorDraft first=add(1000,5000);
        StudioDrafts migrated=StudioDrafts.read(first.local());
        assertEquals(5000,migrated.current().end);
        assertTrue(migrated.previews.isEmpty());
        assertFalse(migrated.ready(LENGTH));
    }

    @Test public void duplicatesAndIntersections() {
        SponsorDraft a=add(0,6000),b=add(3000,7000);
        assertTrue(group.conflict(a));
        b.start=6000;
        assertFalse(group.conflict(a));
        b.start=0;b.end=6000;
        assertTrue(group.conflict(a));
    }
}
