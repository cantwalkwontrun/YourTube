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

    @Test public void previousRowCannotRemoveOrMoveUpcomingDuplicate(){
        Video previous=Video.from("same"), playing=Video.from("playing"), next=Video.from("same");
        queue.setCurrent(previous);
        queue.restoreTail(Arrays.asList(playing,next));
        queue.setCurrent(playing);
        Playlist.QueueMenuTarget history=queue.queueMenuTarget(previous,true);
        assertFalse(history.canRemove());
        assertFalse(history.canSchedule());
        assertFalse(history.remove());
        assertSame(previous,queue.getPrevious());
        assertSame(next,queue.getNext());
    }

    @Test public void staleMenuCannotRemoveSurvivingDuplicateOrReplacement(){
        Video first=Video.from("same"), second=Video.from("same");
        queue.setCurrent(Video.from("playing"));
        queue.restoreTail(Arrays.asList(first,second));
        Playlist.QueueMenuTarget selected=queue.queueMenuTarget(second,true);
        Playlist.QueueMenuTarget other=queue.queueMenuTarget(first,true);
        assertTrue(selected.remove());
        assertSame(first,queue.getNext());
        assertFalse(other.remove());
        assertFalse(other.schedule(true));
        assertFalse(selected.remove());
        assertFalse(queue.queueMenuTarget(second,true).remove());
        assertSame(first,queue.getNext());
        assertTrue(queue.queueMenuTarget(Video.from("same"),false).remove());
        assertNull(queue.getNext());
    }

    @Test public void sharedRowObjectRequiresAnAbsoluteSelection(){
        Video shared=Video.from("same");
        queue.setCurrent(Video.from("playing"));
        queue.restoreTail(Arrays.asList(shared,shared));
        assertFalse(queue.queueMenuTarget(shared,true).remove());
        assertEquals(3,queue.queueSize());
    }

    @Test public void upcomingCopyOfPlayingVideoCanBeRemovedByIdentity(){
        Video playing=Video.from("same"), next=Video.from("same");
        queue.setCurrent(playing);
        queue.restoreTail(Arrays.asList(next));
        assertFalse(queue.queueMenuTarget(playing,true).remove());
        assertTrue(queue.queueMenuTarget(next,true).remove());
        assertSame(playing,queue.getCurrent());
        assertNull(queue.getNext());
    }

    @Test public void clearAtLastVideoPreservesExactOccurrenceAndDisablesRepeat(){
        Video last=Video.from("same");
        queue.setCurrent(Video.from("same"));
        queue.restoreTail(Arrays.asList(last));
        queue.setCurrent(last);
        assertEquals(2,queue.currentPosition());
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        long revision=queue.orderRevision();
        assertTrue(queue.clearQueue(revision,true));
        assertSame(last,queue.getCurrent());
        assertEquals(1,queue.getAll().size());
        assertEquals(1,queue.currentPosition());
        assertNull(queue.getPrevious());
        assertNull(queue.getNext());
        assertFalse(queue.isLoopingQueue());
        assertFalse(queue.clearQueue(revision,false));
        assertSame(last,queue.getCurrent());
    }

    @Test public void clearRemovesBothSidesOrAllWhenIdle(){
        Video middle=Video.from("middle");
        queue.setCurrent(Video.from("first"));
        queue.restoreTail(Arrays.asList(middle,Video.from("last")));
        queue.setCurrent(middle);
        long old=queue.orderRevision();
        queue.schedule(Video.from("more"),false);
        assertFalse(queue.clearQueue(old,true));
        assertEquals(4,queue.getAll().size());
        assertTrue(queue.clearQueue(queue.orderRevision(),true));
        assertSame(middle,queue.getCurrent());
        assertEquals(1,queue.getAll().size());
        assertTrue(queue.clearQueue(queue.orderRevision(),false));
        assertTrue(queue.getAll().isEmpty());
        assertNull(queue.getCurrent());
    }

    @Test public void tvQueueMovesAcrossPlayingAndUndoesPreviousRemoval(){
        Video playing=Video.from("first"), a=Video.from("a"), b=Video.from("a"), c=Video.from("c");
        queue.setCurrent(playing);
        queue.restoreTail(Arrays.asList(a,b,c));
        assertTrue(queue.editUpcoming(c,-2));
        assertFalse(queue.editUpcoming(c,-1));
        assertTrue(queue.editUpcoming(c,2));
        assertTrue(queue.editQueueRow(queue.orderRevision(),0,playing.videoId,2));
        assertSame(playing,queue.getCurrent());
        assertSame(c,queue.getNext());
        assertTrue(queue.editQueueRow(queue.orderRevision(),1,b.videoId,0));
        assertEquals(2,queue.currentPosition());
        long removed=queue.orderRevision();
        assertTrue(queue.restoreQueueRow(removed,b,1));
        assertFalse(queue.restoreQueueRow(removed,b,1));
        assertSame(b,queue.getPrevious());
        assertSame(playing,queue.getCurrent());
        assertEquals(3,queue.currentPosition());
    }

    @Test public void tvUndoRestoresRepeatAfterRemovalLeavesOnlyPlayingRow(){
        Video first=Video.from("first"), playing=Video.from("last");
        queue.setCurrent(first);
        assertTrue(queue.restoreTail(Arrays.asList(playing)));
        queue.setCurrent(playing);
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        boolean wasLooping=queue.isLoopingQueue();
        assertTrue(queue.editQueueRow(queue.orderRevision(),0,first.videoId,0));
        assertFalse(queue.isLoopingQueue());
        assertNull(queue.getNext());
        assertTrue(queue.restoreQueueRow(queue.orderRevision(),first,0,wasLooping));
        assertTrue(queue.isLoopingQueue());
        assertSame(playing,queue.getCurrent());
        assertSame(first,queue.getNext());
    }

    @Test public void shuffleAndLoopRetainCurrentAndRejectStaleCommands(){
        Video playing=Video.from("first"), a=Video.from("a"), b=Video.from("b");
        queue.setCurrent(playing);
        queue.restoreTail(Arrays.asList(a,b));
        long revision=queue.orderRevision();
        assertTrue(queue.queueControl(revision,"shuffleQueue"));
        assertSame(playing,queue.getCurrent());
        assertEquals(Arrays.asList(b,a),queue.getAllAfterCurrent());
        assertFalse(queue.queueControl(revision,"loopQueue"));
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        queue.setCurrent(a);
        assertSame(playing,queue.getNext());
        queue.setCurrent(queue.getNext());
        assertEquals(1,queue.currentPosition());
        assertSame(b,queue.getNext());
        queue.clear();
        assertFalse(queue.isLoopingQueue());
    }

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

    @Test public void movingAcrossCursorDoesNotEvictTheMovedItem(){
        Video first=Video.from("first"), last=Video.from("last");
        queue.setCurrent(first);
        for(int i=0;i<299;i++)queue.schedule(Video.from("video"+i),false);
        queue.schedule(last,false);
        assertTrue(queue.editQueueRow(queue.orderRevision(),300,"last",-300));
        assertEquals(301,queue.getAll().size());
        assertSame(last,queue.getAll().get(0));
        assertSame(first,queue.getCurrent());
    }

    @Test public void repeatedReferenceStillSelectsTheChosenOccurrence(){
        Video retained=Video.from("retained");
        queue.setCurrent(retained);
        queue.setCurrent(Video.from("second"));
        assertTrue(queue.schedule(retained,true));
        Video first=queue.selectQueueRow(queue.orderRevision(),0,"retained");
        first.fromQueue=false;
        queue.setCurrent(first);
        assertEquals(1,queue.currentPosition());
        assertSame(retained,queue.getAll().get(2));
        assertNotSame(retained,first);
    }

    @Test public void selectingFourthRowDoesNotAppendItToTheEnd(){
        for(int i=0;i<6;i++)queue.schedule(Video.from("video"+i),false);
        long order=queue.orderRevision();
        Video selected=queue.selectQueueRow(order,3,"video3");
        assertTrue(selected.fromQueue);
        queue.setCurrent(selected);
        assertEquals(4,queue.currentPosition());
        assertEquals(6,queue.getAll().size());
        assertEquals("video4",queue.getNext().videoId);
        assertNull(queue.selectQueueRow(order,3,"video3"));
        assertNull(queue.selectQueueRow(queue.orderRevision(),3,"video2"));
    }

    @Test public void absoluteMovesAcrossPlayingPreserveExactOccurrence(){
        Video a=Video.from("a"), b=Video.from("b"), c=Video.from("a"), d=Video.from("d");
        queue.restoreTail(Arrays.asList(a,b,c,d));
        queue.setCurrent(c);
        long rev=queue.orderRevision();
        assertTrue(queue.editQueueRow(rev,2,"a",-2));
        assertSame(c,queue.getCurrent());
        assertSame(a,queue.getNext());
        assertFalse(queue.editQueueRow(rev,0,"a",1));
        assertFalse(queue.editQueueRow(queue.orderRevision(),0,"a",0));
        assertTrue(queue.editQueueRow(queue.orderRevision(),0,"a",3));
        assertEquals(4,queue.currentPosition());
        assertSame(c,queue.getCurrent());
        assertTrue(queue.editQueueRow(queue.orderRevision(),0,"a",3));
        assertSame(c,queue.getCurrent());
        assertSame(a,queue.getNext());
        assertTrue(queue.editQueueRow(queue.orderRevision(),3,"a",-3));
        assertTrue(queue.editQueueRow(queue.orderRevision(),1,"b",0));
        assertSame(c,queue.getCurrent());
        assertEquals(3,queue.currentPosition());
        assertFalse(queue.editQueueRow(queue.orderRevision(),0,"a",Integer.MIN_VALUE));
        assertFalse(queue.editQueueRow(queue.orderRevision(),0,"a",Integer.MAX_VALUE));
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

    @Test public void repeatRetainsTheWholeQueueBeyondTheHistoryLimit(){
        Video first=Video.from("first");
        queue.setCurrent(first);
        for(int i=0;i<300;i++)assertTrue(queue.schedule(Video.from("q"+i),false));
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        queue.setCurrent(queue.getNext());
        assertEquals(301,queue.getAll().size());
        queue.setCurrent(queue.getAll().get(300));
        assertSame(first,queue.getNext());
    }

    @Test public void repeatWrapsWhenTheSameBrowseCardWasQueuedAgain() {
        Video a=Video.from("a"), b=Video.from("b");
        queue.setCurrent(a);
        queue.setCurrent(b);
        assertTrue(queue.schedule(a,false));
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        queue.setCurrent(queue.getNext());
        assertEquals(3,queue.currentPosition());
        queue.setCurrent(queue.getNext());
        assertEquals(1,queue.currentPosition());
        assertSame(b,queue.getNext());
    }

    private static Video savedDownload(String id,String owner){
        Video v=Video.from(id);
        v.playDownload=true;
        v.downloadOwner=owner;
        v.offlineSegments=java.util.Collections.emptyList();
        return v;
    }

    @Test public void deletingDownloadsUpdatesBothCursorsAndKeepsStreamsAndOtherOwners(){
        Video a=savedDownload("a","one"), b=savedDownload("b","one");
        Video c=savedDownload("c","one"), d=savedDownload("d","one");
        Video stream=Video.from("a"), foreign=savedDownload("c","two");
        Video playing=Video.from("playing");
        queue.setCurrent(Video.from(a));
        queue.setCurrent(playing);
        queue.restoreTail(Arrays.asList(Video.from(c),stream,foreign));
        queue.openDownloads(Arrays.asList(a,b,c,d),b);
        assertSame(c,queue.getAllAfterCurrent().get(0));
        long revision=queue.orderRevision();
        assertFalse(queue.removeDeletedDownloads("other",java.util.Collections.singleton("c"),true));
        assertEquals(revision,queue.orderRevision());
        assertTrue(queue.removeDeletedDownloads("one",new java.util.HashSet<>(Arrays.asList("a","c")),true));
        assertEquals(revision+1,queue.orderRevision());
        assertSame(b,queue.getCurrent());
        assertEquals(1,queue.currentPosition());
        assertSame(d,queue.getAllAfterCurrent().get(0));
        queue.resumeStreamingQueue();
        assertSame(playing,queue.getCurrent());
        assertEquals(1,queue.currentPosition());
        assertEquals(3,queue.queueSize());
        assertSame(stream,queue.getNext());
        assertSame(foreign,queue.getAll().get(2));
    }

    @Test public void replacementDownloadDoesNotReviveDeletedFileInParkedQueue(){
        Video original=savedDownload("a","one"), replacement=savedDownload("a","one");
        Video stream=Video.from("stream");
        queue.setCurrent(original);
        queue.schedule(stream,false);
        queue.removeDeletedDownloads("one",java.util.Collections.singleton("a"),true);
        assertSame(original,queue.getCurrent());
        queue.openDownloads(Arrays.asList(replacement),replacement);
        assertSame(replacement,queue.getCurrent());
        queue.resumeStreamingQueue();
        assertNull(queue.getCurrent());
        assertEquals(1,queue.queueSize());
        assertSame(stream,queue.getAll().get(0));
    }

    @Test public void deletedPlayingFileRetiresOnAdvanceAndCannotLoopBack(){
        Video a=savedDownload("a","one"), b=savedDownload("b","one"), c=savedDownload("c","one");
        queue.openDownloads(Arrays.asList(a,b,c),a);
        assertTrue(queue.queueControl(queue.orderRevision(),"loopQueue"));
        queue.removeDeletedDownloads("one",new java.util.HashSet<>(Arrays.asList("a","b")),true);
        assertSame(a,queue.getCurrent());
        assertSame(c,queue.getNext());
        queue.setCurrent(c);
        assertSame(c,queue.getCurrent());
        assertNull(queue.getPrevious());
        assertFalse(queue.isLoopingQueue());
        assertNull(queue.getNext());
        assertTrue(queue.removeDeletedDownloads("one",java.util.Collections.singleton("c"),false));
        assertEquals(0,queue.queueSize());
    }

    @Test public void closingDeletedPlayingFileLeavesOnlyTheRemainingDownloads(){
        Video a=savedDownload("a","one"), b=savedDownload("b","one");
        queue.openDownloads(Arrays.asList(a,b),a);
        queue.removeDeletedDownloads("one",java.util.Collections.singleton("a"),true);
        assertSame(a,queue.getCurrent());
        queue.finishDeletedDownload();
        assertNull(queue.getCurrent());
        assertEquals(1,queue.queueSize());
        assertSame(b,queue.getAll().get(0));
    }

    @Test public void invalidIdleRestorePreservesPreviousCursorAndOrder() {
        Video current=Video.from("a"), next=Video.from("b");
        queue.setCurrent(current);
        queue.schedule(next,false);
        long revision=queue.orderRevision();
        assertFalse(queue.restoreTail(Arrays.asList(next,null),false));
        assertEquals(revision,queue.orderRevision());
        assertSame(current,queue.getCurrent());
        assertSame(next,queue.getNext());
    }
}
