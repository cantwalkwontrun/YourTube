package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Collections;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlaybackLifecycleTest {
    private final Context context = RuntimeEnvironment.getApplication();
    private final Video video = Video.from("timing");
    private long duration = 600_000;
    private long position = 150_000;
    private int positionReads;
    private final PlaybackView player = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
            new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "isEmbed":
                    case "isEmbedMuted":
                    case "getPlayWhenReady": return false;
                    case "containsMedia": return true;
                    case "getDurationMs": return duration;
                    case "getPositionMs": positionReads++; return position;
                    case "getSpeed": return 1.0f;
                    default: throw new AssertionError(method.getName());
                }
            });

    private final VideoStateController state = new VideoStateController() {
        @Override public Context getContext() { return context; }
        @Override public PlaybackView getPlayer() { return player; }
        @Override public Video getVideo() { return video; }
    };

    @Test public void pauseSurvivesReloadBeforeHistoryTimerAndSkipsPrivatePlayback() {
        VideoStateService states = VideoStateService.instance(context);
        try {
            state.onPause();
            ShadowLooper.shadowMainLooper().idle();
            states.onProfileChanged(); // read persisted data without advancing the clock
            assertEquals(position, states.getByVideoId(video.videoId).positionMs);
            video.incognito = true;
            position += 30_000;
            state.onPause();
            ShadowLooper.shadowMainLooper().idle();
            states.onProfileChanged();
            assertEquals(150_000, states.getByVideoId(video.videoId).positionMs);
        } finally {
            state.onFinish();
            states.removeByVideoId(video.videoId);
            states.persistNow();
            ShadowLooper.shadowMainLooper().idle();
        }
    }

    @Test public void invalidTimelinePreservesProgressAndKnownEndStillCompletes() {
        GeneralData data = GeneralData.instance(context);
        int history = data.getHistoryState();
        VideoStateService states = VideoStateService.instance(context);
        try {
            data.setHistoryState(GeneralData.HISTORY_DISABLED);
            state.onEngineReleased();
            VideoStateService.State saved = states.getByVideoId(video.videoId);
            assertEquals(150_000, saved.positionMs);
            assertEquals(25, video.percentWatched, .01);
            for (long unknown : new long[]{0, -1, Long.MIN_VALUE + 1}) {
                duration = unknown;
                state.onEngineReleased();
                assertSame(saved, states.getByVideoId(video.videoId));
            }
            video.isLive = true;
            state.onEngineReleased();
            video.isLive = false;
            duration = 600_000;
            position = -1;
            state.onEngineReleased();
            assertSame(saved, states.getByVideoId(video.videoId));
            assertEquals(25, video.percentWatched, .01);
            position = duration;
            state.onPlayEnd();
            assertEquals(100, video.percentWatched, .01);
            assertEquals(duration, states.getByVideoId(video.videoId).positionMs);
        } finally {
            states.removeByVideoId(video.videoId);
            data.setHistoryState(history);
        }
    }

    @Test public void manualNextDoesNotEraseProgressOfUnselectedRecommendation() {
        Video normal = Video.from("normal");
        video.nextMediaItem = SimpleMediaItem.from(normal);
        VideoStateService states = VideoStateService.instance(context);
        VideoStateService.State saved = new VideoStateService.State(normal, position, duration);
        Playlist queue = Playlist.instance();
        try {
            states.save(saved);
            queue.setCurrent(video);
            queue.schedule(Video.from("queued"), true);
            duration = 0;
            assertFalse(state.onNextClicked());
            assertSame(saved, states.getByVideoId(normal.videoId));
        } finally {
            states.removeByVideoId(normal.videoId);
            queue.clear();
        }
    }

    @Test public void delayedLoadEventsAndLiveEdgeIntentDoNotCarryBetweenVideos() throws Exception {
        Video other = Video.from("other");
        state.onSourceChanged(other);
        state.onVideoLoaded(other);
        assertEquals(0, positionReads);
        Field liveEdge = field(VideoStateController.class, "mRestoreLiveEdge");
        liveEdge.set(state, true);
        duration = 0;
        state.onNewVideo(other);
        assertNull(liveEdge.get(state));
    }

    @Test public void pauseAndSeekWritesAreCancelledOnTransitionAndTeardown() throws Exception {
        Runnable history = (Runnable) field(VideoStateController.class, "mUpdateHistory").get(state);
        duration = 0;
        state.onPause();
        assertTrue(Utils.sHandler.hasCallbacks(history));
        state.onNewVideo(Video.from("next"));
        assertFalse(Utils.sHandler.hasCallbacks(history));
        state.onSeekPositionChanged(1_000);
        assertTrue(Utils.sHandler.hasCallbacks(history));
        state.onEngineReleased();
        assertFalse(Utils.sHandler.hasCallbacks(history));
        state.onPause();
        state.onPlayEnd();
        assertFalse(Utils.sHandler.hasCallbacks(history));
        state.onPause();
        state.onFinish();
        assertFalse(Utils.sHandler.hasCallbacks(history));
    }

    @Test public void chapterTimerHonoursPreferenceChangesAndStopsOnVideoChange() throws Exception {
        SuggestionsController suggestions = new SuggestionsController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return player; }
        };
        PlayerTweaksData data = PlayerTweaksData.instance(context);
        boolean previous = data.isChapterNotificationEnabled();
        Runnable timer = (Runnable) field(SuggestionsController.class, "mChapterHandler").get(suggestions);
        try {
            data.setChapterNotificationEnabled(true);
            field(SuggestionsController.class, "mChapters").set(suggestions, Collections.singletonList(new ChapterItem() {
                @Override public String getTitle() { return "Start"; }
                @Override public long getStartTimeMs() { return 0; }
                @Override public String getCardImageUrl() { return null; }
            }));
            suggestions.onControlsShown(false);
            assertTrue(Utils.sHandler.hasCallbacks(timer));
            data.setChapterNotificationEnabled(false);
            ShadowLooper.shadowMainLooper().idleFor(Duration.ofSeconds(1));
            assertEquals(0, positionReads);
            assertFalse(Utils.sHandler.hasCallbacks(timer));
            data.setChapterNotificationEnabled(true);
            suggestions.onControlsShown(false);
            assertTrue(Utils.sHandler.hasCallbacks(timer));
            suggestions.onNewVideo(Video.from("next"));
            assertFalse(Utils.sHandler.hasCallbacks(timer));
            suggestions.onControlsShown(false);
            assertFalse(Utils.sHandler.hasCallbacks(timer));
        } finally {
            suggestions.onFinish();
            data.setChapterNotificationEnabled(previous);
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test public void oldPlayerCannotSaveIntoTheNextProfilesHistory() {
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs profiles =
                com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(context);
        com.liskovsoft.mediaserviceinterfaces.oauth.Account other =
                new com.liskovsoft.mediaserviceinterfaces.oauth.Account() {
                    public int getId() { return 7; }
                    public String getName() { return "Second profile"; }
                    public String getEmail() { return null; }
                    public String getAvatarImageUrl() { return null; }
                    public boolean isSelected() { return true; }
                    public boolean isEmpty() { return false; }
                };
        profiles.enableMultiProfiles(false);
        profiles.onAccountChanged(null);
        VideoStateService states = VideoStateService.instance(context);
        GeneralData data = GeneralData.instance(context);
        int previous = data.getHistoryState();
        Video[] current = {null};
        VideoStateController controller = new VideoStateController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return player; }
            @Override public Video getVideo() { return current[0]; }
        };
        try {
            data.setHistoryState(GeneralData.HISTORY_DISABLED);
            controller.onNewVideo(video);
            current[0] = video;
            controller.onPause();
            assertEquals(150_000, states.getByVideoId(video.videoId).positionMs);
            profiles.onAccountChanged(other);
            data.setHistoryState(GeneralData.HISTORY_DISABLED);
            assertNull(states.getByVideoId(video.videoId));
            states.save(new VideoStateService.State(video, 40_000, duration));
            position = 200_000;
            controller.onPause();
            controller.onEngineReleased();
            assertEquals(40_000, states.getByVideoId(video.videoId).positionMs);
            // Retrying the old occurrence must not assign it to the new owner.
            controller.onNewVideo(video);
            controller.onEngineReleased();
            Video next = Video.from("second");
            controller.onNewVideo(next);
            assertEquals(40_000, states.getByVideoId(video.videoId).positionMs);
            current[0] = next;
            // Normal transitions within the new profile still save the previous item.
            position = 230_000;
            controller.onNewVideo(Video.from("third"));
            assertEquals(230_000, states.getByVideoId(next.videoId).positionMs);
            profiles.onAccountChanged(null);
            assertEquals(150_000, states.getByVideoId(video.videoId).positionMs);
            assertNull(states.getByVideoId(next.videoId));
        } finally {
            controller.onFinish();
            profiles.onAccountChanged(null);
            data.setHistoryState(previous);
        }
    }
}
