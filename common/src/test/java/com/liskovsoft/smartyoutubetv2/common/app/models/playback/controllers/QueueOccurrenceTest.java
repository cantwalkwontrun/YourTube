package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.Arrays;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,manifest=Config.NONE)
public class QueueOccurrenceTest {
    private final Playlist queue=Playlist.instance();
    @Before public void start(){queue.clear();}
    @After public void end(){queue.clear();}

    @Test public void dragIsOneOrderedEditAndRejectsStaleOrInvalidMoves(){
        Video playing=Video.from("playing"),a=Video.from("a"),b=Video.from("b"),c=Video.from("a"),d=Video.from("d");
        queue.setCurrent(playing);
        queue.restoreTail(Arrays.asList(a,b,c,d));
        long order=queue.orderRevision();
        assertTrue(queue.editOccurrence(order,0,"a",3));
        assertEquals(Arrays.asList(b,c,d,a),queue.getAllAfterCurrent());
        assertSame(c,queue.getAllAfterCurrent().get(1));
        assertSame(a,queue.getAllAfterCurrent().get(3));
        assertFalse(queue.editOccurrence(order,3,"a",-3));
        order=queue.orderRevision();
        assertFalse(queue.editOccurrence(order,0,"b",-1));
        assertFalse(queue.editOccurrence(order,1,"a",Integer.MAX_VALUE));
        assertFalse(queue.editOccurrence(order,2,"d",Integer.MIN_VALUE));
        assertTrue(queue.editOccurrence(order,3,"a",-3));
        assertSame(playing,queue.getCurrent());
        assertEquals(Arrays.asList(a,b,c,d),queue.getAllAfterCurrent());
    }

    @Test public void clearingBeforePlaybackRemovesTheEntireQueue(){
        queue.schedule(Video.from("a"),false);
        queue.schedule(Video.from("b"),false);
        assertNull(queue.getCurrent());
        long revision=queue.orderRevision();
        queue.removeAllAfterCurrent();
        assertTrue(queue.getAllAfterCurrent().isEmpty());
        assertTrue(revision!=queue.orderRevision());
    }

    @Test public void repeatedIdsRestoreBeforeAndDuringPlayback(){
        Video first=Video.from("a"), second=Video.from("b"),third=Video.from("a");
        assertTrue(queue.restoreTail(Arrays.asList(first,second,third)));
        assertNull(queue.getCurrent());
        assertEquals(3,queue.getAllAfterCurrent().size());
        queue.setCurrent(first);
        assertTrue(queue.restoreTail(Arrays.asList(first,second,third)));
        assertSame(first,queue.getCurrent());
        long revision=queue.orderRevision();
        assertFalse(queue.editOccurrence(revision,2,"b",0));
        assertTrue(queue.editOccurrence(revision,2,"a",0));
        assertFalse(queue.editOccurrence(revision,0,"a",0));
        assertSame(first,queue.getAllAfterCurrent().get(0));
        assertSame(second,queue.getAllAfterCurrent().get(1));
        assertEquals(2,queue.getAllAfterCurrent().size());
        assertFalse(queue.restoreTail(Arrays.asList(first,null)));
        assertEquals(2,queue.getAllAfterCurrent().size());
    }
}
