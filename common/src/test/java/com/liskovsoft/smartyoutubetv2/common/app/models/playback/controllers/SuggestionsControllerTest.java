package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItemMetadata;

import io.reactivex.Observable;
import io.reactivex.subjects.PublishSubject;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class SuggestionsControllerTest {
    @Before
    public void setUp() {
        Playlist.instance().clear();
    }

    @After
    public void tearDown() {
        Playlist.instance().clear();
    }

    @Test
    public void downloadsUseOnlyAdjacentLocalFilesFromSameAccount() {
        Video previous = video("previous", null);
        Video current = video("current", null);
        Video next = video("next", null);
        Playlist queue = Playlist.instance();
        for (Video item : Arrays.asList(previous, current, next)) {
            item.playDownload = true;
            item.downloadOwner = "owner";
            queue.add(item);
        }
        queue.setCurrent(current);
        TestController controller = new TestController(current);
        assertSame(previous, controller.getPrevious());
        assertSame(next, controller.getNext());
        assertTrue(next.fromQueue);
        next.downloadOwner = "other";
        assertNull(controller.getNext());
        previous.playDownload = false;
        assertNull(controller.getPrevious());
        queue.setCurrent(next);
        next.nextMediaItem = SimpleMediaItem.from(video("online", null));
        assertNull(new TestController(next).getNext());
    }

    @Test
    public void explicitStreamInDownloadsKeepsBothNeighborsAndStopsAtEnd() {
        Playlist queue = Playlist.instance();
        Video old = video("old", null);
        queue.setCurrent(old);
        Video a = video("a", null), b = video("b", null), stream = video("stream", null);
        for (Video item : Arrays.asList(a,b)) {
            item.playDownload = true;
            item.downloadOwner = "owner";
            item.offlineSegments = java.util.Collections.emptyList();
        }
        queue.openDownloads(Arrays.asList(a,b),a);
        assertTrue(queue.schedule(stream,true));
        assertSame(stream,new TestController(a).getNext());
        queue.beforePlayback(stream);
        queue.setCurrent(stream);
        assertSame(a,new TestController(stream).getPrevious());
        assertSame(b,new TestController(stream).getNext());
        queue.setCurrent(b);
        Video last = video("last", "RDmix");
        last.nextMediaItem = SimpleMediaItem.from(video("suggested","RDmix"));
        assertTrue(queue.schedule(last,false));
        assertSame(last,new TestController(b).getNext());
        queue.beforePlayback(last);
        queue.setCurrent(last);
        assertNull(new TestController(last).getNext());
        queue.beforePlayback(old);
        assertSame(old,queue.getCurrent());
    }

    @Test
    public void mixAutoplayPrefersInMixItemOverSection() throws Exception {
        Video current = video("current", "RDxxxx");
        Video mixNext = video("mixNext", "RDxxxx");
        current.nextMediaItem = SimpleMediaItem.from(mixNext);

        TestController controller = new TestController(current);
        controller.onNewVideo(current);

        Field field = SuggestionsController.class.getDeclaredField("mNextSectionVideo");
        field.setAccessible(true);
        field.set(controller, video("section", null));

        assertEquals("mixNext", controller.getNext().videoId);
    }

    @Test
    public void shuffleDoesNotReplaceQueueOrNormalSuccessorAndCancelsLateResponses() throws Exception {
        checkShuffle(50);
    }

    @Test
    public void shortPlaylistsUseShuffleAndRespectExplicitQueue() throws Exception {
        checkShuffle(5);
    }

    private void checkShuffle(int size) throws Exception {
        Video current = video("current", "PLuser");
        current.nextMediaItem = SimpleMediaItem.from(video("normal", "PLuser"));
        current.playlistInfo = new PlaylistInfo() {
            @Override public String getTitle() { return "Playlist"; }
            @Override public String getPlaylistId() { return "PLuser"; }
            @Override public boolean isSelected() { return true; }
            @Override public int getSize() { return size; }
            @Override public int getCurrentIndex() { return 4; }
        };
        Playlist queue = Playlist.instance();
        queue.setCurrent(current);
        TestController controller = new TestController(current);
        PublishSubject<MediaItemMetadata> responses = PublishSubject.create();
        Field service = SuggestionsController.class.getDeclaredField("mMediaItemService");
        service.setAccessible(true);
        service.set(controller, Proxy.newProxyInstance(MediaItemService.class.getClassLoader(),
                new Class<?>[]{MediaItemService.class}, (proxy, method, args) -> {
                    assertEquals("getMetadataObserve", method.getName());
                    assertEquals("PLuser", args[1]);
                    return responses;
                }));
        PlayerData prefs = PlayerData.instance(controller.getContext());
        int previous = prefs.getPlaybackMode();
        try {
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_SHUFFLE);
            controller.refreshShuffle();
            assertTrue(responses.hasObservers());
            queue.schedule(video("queued", null), true);
            YouTubeMediaItemMetadata random = new YouTubeMediaItemMetadata();
            random.setVideoId("random");
            random.setPlaylistInfo(current.playlistInfo);
            responses.onNext(random);
            assertEquals("queued", controller.getNext().videoId);
            queue.removeAllAfterCurrent();
            assertEquals("random", controller.getNext().videoId);
            assertEquals(4, controller.getNext().playlistIndex);
            assertEquals("normal", current.nextMediaItem.getVideoId());

            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
            controller.refreshShuffle();
            assertFalse(responses.hasObservers());
            responses.onNext(random);
            assertEquals("normal", controller.getNext().videoId);

            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_SHUFFLE);
            controller.refreshShuffle();
            assertTrue(responses.hasObservers());
            controller.onNewVideo(video("different", null));
            assertFalse(responses.hasObservers());
            assertEquals("normal", controller.getNext().videoId);
        } finally {
            controller.onFinish();
            prefs.setPlaybackMode(previous);
        }
    }

    @Test
    public void chaptersAreStableReadOnlySnapshotsForOneOccurrence() {
        Video active = video("same", null);
        TestController controller = new TestController(active);
        ChapterItem start = chapter(0), later = chapter(15_000);
        try {
            assertTrue(controller.chaptersFor(active).isEmpty());
            controller.sponsorChapters(Arrays.asList(later, start));
            List<ChapterItem> snapshot = controller.chaptersFor(active);
            assertEquals(Arrays.asList(start, later), snapshot);
            assertTrue(controller.chaptersFor(null).isEmpty());
            assertTrue(controller.chaptersFor(video("same", null)).isEmpty());
            controller.sponsorChapters(Arrays.asList(start, later));
            assertSame(snapshot, controller.chaptersFor(active));
            try {
                snapshot.clear();
                fail("Callers must not be able to edit playback chapters");
            } catch (UnsupportedOperationException expected) {
                // A subsequent refresh must leave snapshots held by open menus intact.
            }
            controller.sponsorChapters(Collections.singletonList(later));
            assertEquals(Collections.singletonList(later), controller.chaptersFor(active));
            assertEquals(Arrays.asList(start, later), snapshot);
            controller.sponsorChapters(null);
            assertTrue(controller.chaptersFor(active).isEmpty());
        } finally {
            controller.onFinish();
        }
    }

    @Test
    public void chapterSnapshotsClearOnReplayAndRelease() {
        Video active = video("same", null);
        TestController controller = new TestController(active);
        List<ChapterItem> chapters = Collections.singletonList(chapter(0));
        controller.sponsorChapters(chapters);
        assertEquals(chapters, controller.chaptersFor(active));
        controller.onNewVideo(active);
        assertTrue(controller.chaptersFor(active).isEmpty());
        controller.sponsorChapters(chapters);
        assertEquals(chapters, controller.chaptersFor(active));
        controller.onEngineReleased();
        assertTrue(controller.chaptersFor(active).isEmpty());
    }

    private static ChapterItem chapter(long start) {
        return new ChapterItem() {
            @Override public String getTitle() { return "Chapter"; }
            @Override public long getStartTimeMs() { return start; }
            @Override public String getCardImageUrl() { return null; }
        };
    }

    @Test
    public void liveRefreshKeepsSectionNextDuringAndAfterDelayedResponse() throws Exception {
        Video live = video("live", null), next = video("section", null);
        live.isLive = true;
        VideoGroup group = VideoGroup.from(Arrays.asList(live, next));
        TestController controller = new TestController(live);
        PublishSubject<MediaItemMetadata> responses = PublishSubject.create();
        Field service = SuggestionsController.class.getDeclaredField("mMediaItemService");
        service.setAccessible(true);
        service.set(controller, Proxy.newProxyInstance(MediaItemService.class.getClassLoader(),
                new Class<?>[]{MediaItemService.class}, (proxy, method, args) -> {
                    if ("getDislikeDataObserve".equals(method.getName())) return Observable.empty();
                    assertEquals("getMetadataObserve", method.getName());
                    assertEquals(live.videoId, args[0]);
                    return responses;
                }));
        Method findNext = SuggestionsController.class.getDeclaredMethod("findNextSectionVideo", Video.class);
        findNext.setAccessible(true);
        findNext.invoke(controller, group.get(0));
        assertSame(next, controller.getNext());

        controller.onTickle();
        assertTrue(responses.hasObservers());
        assertSame(next, controller.getNext());
        YouTubeMediaItemMetadata updated = new YouTubeMediaItemMetadata();
        updated.setVideoId(live.videoId);
        updated.setNextVideo(SimpleMediaItem.from(video("recommendation", null)));
        responses.onNext(updated);
        assertSame(updated.getNextVideo(), live.nextMediaItem);
        assertSame(next, controller.getNext());

        controller.onEngineReleased();
        assertFalse(responses.hasObservers());
        assertEquals("recommendation", controller.getNext().videoId);
    }

    @Test
    public void localSectionFocusUsesExactRepeatAndStopsAtLastItem() throws Exception {
        Video first = video("same", null);
        Video last = video("same", null);
        VideoGroup group = VideoGroup.from(Arrays.asList(first, video("middle", null), last));
        TestController controller = new TestController(last);
        Method focus = SuggestionsController.class.getDeclaredMethod("focusAndContinueIfNeeded", VideoGroup.class);
        focus.setAccessible(true);
        focus.invoke(controller, group);
        assertSame(last, controller.focused);

        Method next = SuggestionsController.class.getDeclaredMethod("findNextSectionVideo", Video.class);
        next.setAccessible(true);
        next.invoke(controller, last);
        assertNull(controller.getNext());
    }

    private static Video video(String videoId, String playlistId) {
        Video video = new Video();
        video.videoId = videoId;
        video.playlistId = playlistId;
        return video;
    }

    private static class TestController extends SuggestionsController {
        private final PlaybackView mPlayer;
        private final Video mVideo;
        private Video focused;

        private TestController(Video video) {
            mPlayer = (PlaybackView) Proxy.newProxyInstance(
                    PlaybackView.class.getClassLoader(),
                    new Class<?>[]{PlaybackView.class},
                    (proxy, method, args) -> {
                        if ("isPlaying".equals(method.getName())) return true;
                        if ("getDurationMs".equals(method.getName())) return 90_000L;
                        if ("focusSuggestedItem".equals(method.getName())) focused = (Video) args[0];
                        return null;
                    });
            mVideo = video;
        }

        @Override
        public Context getContext() {
            return RuntimeEnvironment.getApplication();
        }

        @Override
        public PlaybackView getPlayer() {
            return mPlayer;
        }

        @Override
        public Video getVideo() {
            return mVideo;
        }
    }
}
