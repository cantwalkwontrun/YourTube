package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;

import com.liskovsoft.mediaserviceinterfaces.RemoteControlService;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class QueueTransitionsTest {
    private final Playlist queue = Playlist.instance();
    private final Video start = Video.from("start");
    private final Video first = Video.from("Aa");
    private final Video middle = Video.from("BB"); // Same Java hash as Aa.
    private final Video last = Video.from("Aa");

    @Test public void windowUsesConfirmedAbsolutePositionAndRejectsAmbiguousRepeats() {
        start.playlistIndex = 37;
        assertEquals(1, CastQueueProjection.windowPosition(start, Arrays.asList(first, start, middle), 37, 74));
        assertEquals(-1, CastQueueProjection.windowPosition(start, Arrays.asList(first, start), 2, 74));
        assertEquals(-1, CastQueueProjection.windowPosition(start, Arrays.asList(start, first, start), 37, 74));
        first.playlistIndex=0;
        middle.playlistIndex=2;
        assertEquals(3, CastQueueProjection.pageSpan(Arrays.asList(start, first, middle), 1));
    }

    @Test public void changingCastListWithoutSenderOrderDropsOnlyStaleUpcomingVideos() {
        queue.clear();
        queue.setCurrent(start);
        queue.setCurrent(first);
        queue.replaceUpcoming(first, Arrays.asList(middle,last));
        assertFalse(RemoteController.discardOldTail(first,false,null));
        assertSame(middle,queue.getNext());
        assertFalse(RemoteController.discardOldTail(first,true,new String[]{first.videoId,middle.videoId}));
        assertTrue(RemoteController.discardOldTail(first,true,null));
        assertNull(queue.getNext());
        assertSame(first,queue.getCurrent());
        assertSame(start,queue.getPrevious());
    }

    @Test public void lastEntryDoesNotFetchHistoryAsUpcoming() {
        assertTrue(CastQueueProjection.atEnd(11, 12, 11, 11, 12));
        assertFalse(CastQueueProjection.atEnd(11, 12, 11, 11, 13));
        assertFalse(CastQueueProjection.atEnd(11, 12, 11, 2, 12));
        assertFalse(CastQueueProjection.atEnd(11, 12, -1, 11, -1));
    }

    @Test public void repeatedPageNeedsEvidenceBeyondMatchingVideoIds() {
        Video other = Video.from("BB");
        assertFalse(CastQueueProjection.replayedPage(Arrays.asList(start,middle,start,other),2,-1));
        assertTrue(CastQueueProjection.replayedPage(Arrays.asList(start,middle,start,other),2,2));
        middle.playlistIndex = other.playlistIndex = 1;
        assertTrue(CastQueueProjection.replayedPage(Arrays.asList(start,middle,start,other),2,-1));
        other.playlistIndex = 3;
        assertFalse(CastQueueProjection.replayedPage(Arrays.asList(start,middle,start,other),2,4));
    }

    @Test public void passiveQueriesIgnoreStalePlayIntentAfterEndAndRelease() {
        assertEquals(RemoteControlService.STATE_PAUSED, RemoteController.playbackState(null));
        assertSnapshot(false, true, true, false, RemoteControlService.STATE_PAUSED); // retained view
        assertSnapshot(true, true, false, false, RemoteControlService.STATE_PAUSED); // ended or idle
        assertSnapshot(true, false, false, false, RemoteControlService.STATE_PAUSED);
        assertSnapshot(true, false, false, true, RemoteControlService.STATE_PAUSED);
        assertSnapshot(true, true, false, true, RemoteControlService.STATE_PLAYING);
        assertSnapshot(true, true, true, false, RemoteControlService.STATE_PLAYING);
    }

    private void assertSnapshot(boolean attached, boolean ready, boolean playing, boolean buffering, int expected) {
        PlayerEngine engine = (PlayerEngine) Proxy.newProxyInstance(PlayerEngine.class.getClassLoader(),
                new Class<?>[]{PlayerEngine.class}, (proxy, method, args) -> {
                    if (method.getName().equals("isEngineInitialized")) return attached;
                    assertTrue("Detached engine accessed", attached);
                    switch (method.getName()) {
                        case "isPlaying": return playing;
                        case "isBuffering": return buffering;
                        case "getPlayWhenReady": return ready;
                        default: throw new AssertionError(method.getName());
                    }
                });
        assertEquals(expected, RemoteController.playbackState(engine));
    }

    @Before public void prepare() {
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(org.robolectric.RuntimeEnvironment.getApplication());
        reset();
        queue.setCurrent(start);
        queue.replaceUpcoming(start, Arrays.asList(first, middle, last));
    }

    @After public void reset() {
        queue.clear();
        queue.onNewSession();
    }

    @Test public void removalAndMoveIdentifyTheExactRepeat() {
        assertTrue(queue.removeUpcoming(last));
        assertSame(first, queue.getNext());
        assertTrue(queue.restoreUpcoming(start, last, 2));
        assertTrue(queue.schedule(last, true));
        assertSame(last, queue.getNext());
        assertEquals(1, queue.upcomingIndex(first));
        assertEquals(2, queue.upcomingIndex(middle));
    }

    @Test public void freshBrowseCardMovesOnlyTheFirstUpcomingRepeat() {
        Video before = Video.from("before");
        for (boolean playNext : new boolean[]{true, false}) {
            queue.replaceUpcoming(start, Arrays.asList(before, first, middle, last));
            Video card = Video.from(first.videoId);
            long revision = queue.orderRevision();
            assertTrue(queue.schedule(card, playNext));
            assertEquals(revision + 1, queue.orderRevision());
            assertSame(start, queue.getCurrent());
            assertEquals(4, queue.getAllAfterCurrent().size());
            assertEquals(-1, queue.upcomingIndex(first));
            assertEquals(playNext ? 0 : 3, queue.upcomingIndex(card));
            assertEquals(playNext ? 1 : 0, queue.upcomingIndex(before));
            assertEquals(playNext ? 2 : 1, queue.upcomingIndex(middle));
            assertEquals(playNext ? 3 : 2, queue.upcomingIndex(last));
        }
    }

    @Test public void clonedSelectionDoesNotSkipTheInterveningVideos() {
        Video cloned = Video.from("Aa");
        queue.setCurrent(cloned);
        assertSame(cloned, queue.getCurrent());
        assertSame(middle, queue.getNext());
        assertEquals(1, queue.upcomingIndex(last));
    }

    @Test public void indexedRepeatMustWaitForItsOwnPage() {
        first.playlistIndex = 0;
        middle.playlistIndex = 1;
        start.playlistIndex = 2;
        last.playlistIndex = 3;
        Video current = Video.from("Aa");
        current.playlistIndex = 3;
        assertEquals(-1, CastQueueProjection.position(current, Arrays.asList(first, middle, start), 0));
        assertEquals(3, CastQueueProjection.position(current, Arrays.asList(first, middle, start, last), 0));
        // Some cached pages omit every item index or use zero for all of them.
        first.playlistIndex = middle.playlistIndex = start.playlistIndex = last.playlistIndex = 0;
        assertEquals(-1, CastQueueProjection.position(current, Arrays.asList(first, middle, start), 0, true));
        assertEquals(3, CastQueueProjection.position(current, Arrays.asList(first, middle, start, last), 0, true));
    }

    @Test public void phoneSelectionKeepsOnlyPlayedHistoryAndUnconsumedTail() {
        Video selected = Video.from("BB");
        middle.playlistIndex = selected.playlistIndex = 2;
        start.remotePlaylistId = selected.remotePlaylistId = "phone";
        queue.selectRemote(selected);
        assertSame(selected, queue.getCurrent());
        assertSame(start, queue.getPrevious());
        assertSame(last, queue.getNext());
        assertEquals(-1, queue.upcomingIndex(first));
    }

    @Test public void phoneJumpBetweenTwoOccurrencesDoesNotInventHistory() {
        Video after = Video.from("after");
        first.playlistIndex = 1;
        last.playlistIndex = 3;
        queue.setCurrent(first);
        queue.replaceUpcoming(first, Arrays.asList(middle, last, after));
        Video selected = Video.from(first.videoId);
        selected.isRemote = true;
        selected.playlistIndex = 3;
        new VideoLoaderController() {
            @Override public PlaybackView getPlayer() { return null; }
        }.onNewVideo(selected);
        assertSame(selected, queue.getCurrent());
        assertSame(first, queue.getPrevious());
        assertSame(after, queue.getNext());
    }

    @Test public void progressSurvivesHashCollisionsAndUpdatesEveryRepeat() {
        first.percentWatched = 40;
        queue.sync(first);
        middle.percentWatched = 20;
        queue.sync(middle);
        Video updated = Video.from("Aa");
        updated.percentWatched = 90;
        queue.sync(updated);
        assertEquals(2, queue.getChangedItems().size());
        assertSame(middle, queue.getChangedItems().get(0));
        assertSame(updated, queue.getChangedItems().get(1));
        assertEquals(90, last.percentWatched, 0);
        assertEquals(90, first.percentWatched, 0);
        assertEquals(20, middle.percentWatched, 0);
        queue.removeUpcoming(middle);
        assertFalse(queue.contains(middle));
    }

    @Test public void groupNavigationUsesTheSelectedOccurrence() throws Exception {
        Video after = Video.from("after");
        VideoGroup group = VideoGroup.from(Arrays.asList(first, middle, last, after));
        queue.clear();
        queue.setCurrent(last);
        Loader loader = new Loader();
        loader.current = last;
        assertSame(group, last.getGroup());
        assertSame(middle, loader.suggestions.getPrevious());
        Method next = SuggestionsController.class.getDeclaredMethod("findNextSectionVideo", Video.class);
        next.setAccessible(true);
        next.invoke(loader.suggestions, last);
        assertSame(after, loader.suggestions.getNext());
    }

    @Test public void lateMetadataChecksEndPositionAndVideoIdentity() throws Exception {
        queue.removeAllAfterCurrent();
        Loader loader = new Loader();
        Runnable callback = loader.waitForMetadata();
        queue.schedule(first, false);
        loader.position = 500;
        callback.run();
        assertEquals(0, loader.ends);
        loader.position = 10000;
        loader.current = Video.from("start");
        callback.run();
        assertEquals(0, loader.ends);
        loader.current = start;
        callback.run();
        assertEquals(1, loader.ends);
        assertSame(first, loader.suggestions.getNext());
    }

    @Test public void transportChangeCancelsPendingEnd() throws Exception {
        queue.removeAllAfterCurrent();
        Loader loader = new Loader();
        Runnable callback = loader.waitForMetadata();
        loader.revision++;
        callback.run();
        assertEquals(0, loader.ends);
    }

    @Test public void releasedEngineCannotAdvanceSameVideoOnRestart() throws Exception {
        queue.removeAllAfterCurrent();
        Loader loader = new Loader();
        Runnable callback = loader.waitForMetadata();
        loader.onEngineReleased();
        callback.run();
        assertEquals(0, loader.ends);
    }

    private class Loader extends VideoLoaderController {
        private Video current = start;
        private long position = 10000;
        private int ends;
        private long revision;
        private final PlaybackView player = (PlaybackView) Proxy.newProxyInstance(
                PlaybackView.class.getClassLoader(), new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    if ("transportRevision".equals(method.getName())) return revision;
                    if ("getPlayWhenReady".equals(method.getName())) return true;
                    if ("getDurationMs".equals(method.getName())) return 10000L;
                    if ("getPositionMs".equals(method.getName())) return position;
                    return null;
                });
        private final SuggestionsController suggestions = new SuggestionsController() {
            @Override public PlaybackView getPlayer() { return player; }
            @Override public Video getVideo() { return current; }
        };
        @Override public PlaybackView getPlayer() { return player; }
        @Override public Video getVideo() { return current; }
        @Override public void onPlayEnd() { ends++; }

        Runnable waitForMetadata() throws Exception {
            Class<VideoLoaderController> type = VideoLoaderController.class;
            Field controller = type.getDeclaredField("mSuggestionsController");
            controller.setAccessible(true);
            controller.set(this, suggestions);
            Method wait = type.getDeclaredMethod("waitMetadataSync", Video.class, boolean.class, boolean.class);
            wait.setAccessible(true);
            wait.invoke(this, current, false, true);
            Field retry = type.getDeclaredField("mMetadataSync");
            retry.setAccessible(true);
            return (Runnable) retry.get(this);
        }
    }

    @Test public void nearbyNextWrapsWithoutMetadataOrReinsertingHistory() {
        queue.clear();
        queue.setCurrent(start);
        queue.schedule(first, false);
        assertTrue(queue.queueControl(queue.orderRevision(), "loopQueue"));
        queue.setCurrent(first);
        assertFalse(start.fromQueue);
        assertFalse(start.belongsToPlaybackQueue());
        VideoLoaderController loader = new VideoLoaderController() {
            @Override public PlaybackView getPlayer() { return null; }
        };
        Video next = queue.selectNextQueueRow();
        assertSame(start, next);
        loader.onNewVideo(next);
        queue.setCurrent(next);
        assertEquals(2, queue.queueSize());
        assertEquals(1, queue.currentPosition());
        assertSame(first, queue.getNext());
        assertFalse(start.fromQueue);
    }
}
