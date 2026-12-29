package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyTimelineTest {
    private final NearbyTimeline.Sender sender=new NearbyTimeline.Sender();
    private final List<ChapterItem> chapters=Arrays.asList(chapter(0,"Intro"),chapter(30000,"Part two"));
    private final List<SeekBarSegment> marks=Collections.singletonList(mark(.25f,.3f));

    private static ChapterItem chapter(long time,String name){
        return new ChapterItem(){
            public String getTitle(){return name;}
            public long getStartTimeMs(){return time;}
            public String getCardImageUrl(){return null;}
        };
    }

    private static SeekBarSegment mark(float start,float end){
        SeekBarSegment mark=new SeekBarSegment();
        mark.startProgress=start;
        mark.endProgress=end;
        mark.color=0xffff0033;
        return mark;
    }

    private static JSONObject state() throws Exception {
        return new JSONObject().put("receiver","tv").put("revision",7).put("queuePosition",1)
                .put("current",new JSONObject().put("id","same")).put("duration",90000);
    }

    private static JSONObject request(JSONObject state) throws Exception {
        return new JSONObject().put("receiver","tv").put("knownTimeline",NearbyTimeline.known(state));
    }

    private static JSONObject wire(JSONObject body) throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        NearbyQueue.send(new DataOutputStream(bytes),body);
        return NearbyQueue.receive(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    @Test public void unchangedPlaybackOnlySendsARevisionAndKeepsDecodedLists() throws Exception {
        JSONObject first=state();
        sender.append(request(state()),first,1,marks,chapters);
        first=wire(first);
        NearbyTimeline timeline=NearbyTimeline.from(first);
        assertEquals(.25f,timeline.marks.get(0).startProgress,0f);
        assertEquals(.3f,timeline.marks.get(0).endProgress,0f);
        assertEquals(0xffff0033,timeline.marks.get(0).color);
        assertEquals(0,timeline.chapters.get(0).getStartTimeMs());
        assertEquals(30000,timeline.chapters.get(1).getStartTimeMs());
        assertEquals("Part two",timeline.chapters.get(1).getTitle());
        JSONObject next=state().put("position",2000);
        sender.append(request(first),next,1,marks,chapters);
        next=wire(next);
        assertFalse(next.has("timeline"));
        NearbyTimeline.accept(first,next);
        assertSame(timeline,NearbyTimeline.from(next));
        assertSame(timeline.chapters,NearbyTimeline.from(next).chapters);
    }

    @Test public void lateChaptersAndMarkerClearsDoNotNeedAQueueChange() throws Exception {
        JSONObject first=state(),second=state(),third=state(),cleared=state();
        sender.append(request(state()),first,3,marks,Collections.emptyList());
        sender.append(request(first),second,3,marks,chapters);
        assertNotEquals(NearbyTimeline.known(first),NearbyTimeline.known(second));
        assertEquals(2,NearbyTimeline.from(second).chapters.size());
        sender.append(request(second),third,4,Collections.emptyList(),chapters);
        assertTrue(NearbyTimeline.from(third).marks.isEmpty());
        assertEquals(2,NearbyTimeline.from(third).chapters.size());
        sender.append(request(third),cleared,5,Collections.emptyList(),Collections.emptyList());
        NearbyTimeline.accept(third,cleared);
        assertEquals(-1,NearbyTimeline.known(cleared));
        assertTrue(NearbyTimeline.from(cleared).chapters.isEmpty());
    }

    @Test public void matchingTokenCannotReuseAnotherOccurrenceOrReceiver() throws Exception {
        JSONObject first=state();
        sender.append(request(state()),first,4,marks,chapters);
        for(JSONObject changed:new JSONObject[]{state().put("receiver","other"),state().put("revision",8),
                state().put("queuePosition",2),state().put("current",new JSONObject().put("id","other"))}){
            changed.put("timelineRev",NearbyTimeline.known(first));
            NearbyTimeline.accept(first,changed);
            assertTrue(NearbyTimeline.from(changed).marks.isEmpty());
            assertEquals(-1,NearbyTimeline.known(changed));
        }
        JSONObject repeated=state().put("queuePosition",2);
        sender.append(request(first),repeated,4,marks,chapters);
        assertTrue(repeated.has("timeline"));
        JSONObject replacement=state().put("receiver","other");
        new NearbyTimeline.Sender().append(request(first),replacement,4,marks,chapters);
        assertTrue(replacement.has("timeline"));
    }

    @Test public void oldPeersNeverRequireATimeline() throws Exception {
        JSONObject reply=state();
        sender.append(new JSONObject(),reply,1,marks,chapters);
        assertFalse(reply.has("timelineRev"));
        assertFalse(reply.has("timeline"));
        assertTrue(NearbyTimeline.from(reply).marks.isEmpty());
        assertTrue(NearbyTimeline.from(null).chapters.isEmpty());
    }

    @Test public void escapedTitlesFitAlongsideFiltersAndKeepMarkersFirst() throws Exception {
        List<ChapterItem> many=new ArrayList<>();
        char[] label=new char[200];
        Arrays.fill(label,'界');
        for(int i=0;i<500;i++)many.add(chapter(100L*i,"\"\n"+new String(label)));
        char[] large=new char[240*1024-64];
        Arrays.fill(large,'a');
        JSONObject reply=state().put("sync",true).put("filters",new JSONObject().put("large",new String(large)));
        sender.append(request(state()),reply,1,Collections.nCopies(80,mark(.25f,.75f)),many);
        assertTrue(reply.getJSONObject("timeline").toString().getBytes(StandardCharsets.UTF_8).length<=10*1024);
        JSONObject received=wire(reply);
        assertTrue(received.getBoolean("sync"));
        NearbyTimeline data=NearbyTimeline.from(received);
        assertEquals(80,data.marks.size());
        assertTrue(data.chapters.size()>0 && data.chapters.size()<many.size());
    }

    @Test public void malformedEntriesCannotHideValidRows() throws Exception {
        JSONObject invalid=state().put("timelineRev",1).put("timeline",new JSONObject()
                .put("marks",new JSONArray("[[-1,0,1],[0.7,0.3,1],[0.5,0.5,123]]"))
                .put("chapters",new JSONArray("[null,[-1,\"Before\"],[0,\"Intro\"],[0,\"Duplicate\"]]")));
        NearbyTimeline data=NearbyTimeline.from(invalid);
        assertEquals(1,data.marks.size());
        assertEquals(123,data.marks.get(0).color);
        assertEquals(1,data.chapters.size());
        assertEquals("Intro",data.chapters.get(0).getTitle());
    }
}
