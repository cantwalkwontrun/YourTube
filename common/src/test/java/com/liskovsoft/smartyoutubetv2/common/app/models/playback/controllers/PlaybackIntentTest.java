package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import com.google.android.exoplayer2.source.sabr.parser.exceptions.SabrBackoffError;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.autoframerate.AutoFrameRateHelper;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = 28, manifest = Config.NONE)
public class PlaybackIntentTest {
    @Test public void compactNextCardUsesShortsFlagOnlyForTheMatchingVideo() {
        Video compact = Video.from("abcdefghijk");
        Video shortVideo = Video.from("abcdefghijk");
        shortVideo.isShorts = true;
        YouTubeMediaGroup row = new YouTubeMediaGroup(MediaGroup.TYPE_SUGGESTIONS);
        row.setMediaItems(Arrays.asList(null, SimpleMediaItem.from(shortVideo)));
        assertTrue(SuggestionsController.shortSuggestion(SimpleMediaItem.from(compact), Arrays.asList(row)));
        assertFalse(SuggestionsController.shortSuggestion(SimpleMediaItem.from(Video.from("other_video")), Arrays.asList(row)));
    }

    @Test public void skipShortsAndFrameRateExceptionAreIndependent() {
        boolean skip = prefs.isSkipShortsEnabled(), afr = prefs.skipShortsForAfr();
        try {
            prefs.setSkipShortsEnabled(false);
            prefs.setSkipShortsForAfr(true);
            assertFalse(prefs.isSkipShortsEnabled());
            prefs.setSkipShortsEnabled(true);
            prefs.setSkipShortsForAfr(false);
            assertTrue(prefs.isSkipShortsEnabled());
            assertFalse(prefs.skipShortsForAfr());
        } finally {
            prefs.setSkipShortsEnabled(skip);
            prefs.setSkipShortsForAfr(afr);
        }
    }

    private final Context context = RuntimeEnvironment.getApplication();
    private final Video video = Video.from("fixture");
    private Video activeVideo = video;
    private final PlayerData prefs = PlayerData.instance(context);
    private float speed = 1f;
    private boolean ready = true;
    private long revision;
    private long position = 30_000;
    private long lastSeek = -1;
    private int advances;
    private int restarts;
    private boolean waiting = true;
    private Video opened;
    private final PlaybackView view = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
            new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "isEmbed": case "isEmbedMuted": return false;
                    case "restartEngine": restarts++; return null;
                    case "isOverlayShown": return false;
                    case "setVolume": case "setPitch": return null;
                    case "getPlayWhenReady": return ready;
                    case "setPlayWhenReady": ready = (Boolean) args[0]; revision++; return null;
                    case "transportRevision": return revision;
                    case "isEngineInitialized": case "containsMedia": return true;
                    case "getVideo": return activeVideo;
                    case "getDurationMs": return 600_000L;
                    case "getPositionMs": return video.isLive ? 600_000L : position;
                    case "setPositionMs": lastSeek = (Long) args[0]; return null;
                    case "showSuggestions": case "showOverlay": case "setTitle": return null;
                    case "getSpeed": return speed;
                    case "setSpeed":
                        speed = (float) args[0];
                        this.state.onSpeedChanged(speed);
                        return null;
                    default: throw new AssertionError(method.getName());
                }
            });
    private final VideoStateController state = new VideoStateController() {
        @Override public Context getContext() { return context; }
        @Override public Video getVideo() { return activeVideo; }
        @Override public PlaybackView getPlayer() { return view; }
    };

    private static Field field(Class<?> type, String name) throws Exception {
        Field result = type.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    @Test public void explicitPauseDuringDisplaySwitchSurvivesResumeTimer() throws Exception {
        prefs.setAfrEnabled(true);
        prefs.setAfrPauseMs(2000);
        AutoFrameRateHelper helper = AutoFrameRateHelper.instance(context);
        Object sync = field(helper.getClass(), "mSyncHelper").get(helper);
        field(sync.getClass(), "mModeLength").setInt(sync, 2);
        assertTrue(helper.isSupported());
        AutoFrameRateController afr = new AutoFrameRateController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        };
        field(AutoFrameRateController.class, "mStateController").set(afr, state);
        state.setPlayEnabled(true);
        afr.onVideoLoaded(video);
        Method pause = AutoFrameRateController.class.getDeclaredMethod("maybePausePlayback");
        pause.setAccessible(true);
        pause.invoke(afr);
        assertFalse(ready);
        view.setPlayWhenReady(false);
        state.onPause();
        ((Runnable) field(AutoFrameRateController.class, "mPlaybackResumeHandler").get(afr)).run();
        assertFalse(ready);
    }

    @Test public void sameItemReloadKeepsPause() throws Exception {
        GeneralData.instance(context).setHistoryState(GeneralData.HISTORY_DISABLED);
        view.setPlayWhenReady(false);
        state.onPause();
        VideoLoaderController loader = new VideoLoaderController() {
            @Override public Video getVideo() { return video; }
            @Override protected PlayerEventListener getMainController() { return state; }
        };
        ((Runnable) field(VideoLoaderController.class, "mReloadVideo").get(loader)).run();
        assertFalse(state.isPlayEnabled());
    }

    @Test public void playFromStartOverridesOutgoingSaveAndOnlyRestartsOnce() {
        GeneralData.instance(context).setHistoryState(GeneralData.HISTORY_DISABLED);
        VideoStateService history = VideoStateService.instance(context);
        prefs.setSpeedPerVideoEnabled(true);
        ready = false;
        speed = 1.5f;
        video.pendingPosMs = 55_000;
        video.playFromStart = true;
        try {
            state.onNewVideo(video); // Same paused object is still at 30 seconds.
            assertFalse(video.playFromStart);
            assertEquals(position, history.getByVideoId(video.videoId).positionMs);
            state.onNewVideo(video); // Loader retry before the first tracks attach.
            state.onVideoLoaded(video);
            assertTrue(ready);
            assertEquals(0, lastSeek);
            assertEquals(0, history.getByVideoId(video.videoId).positionMs);
            assertEquals(1.5f, history.getByVideoId(video.videoId).speed, 0f);

            position = 47_000;
            state.onNewVideo(video);
            state.onVideoLoaded(video);
            assertEquals(position, lastSeek);
        } finally {
            state.onFinish();
            history.removeByVideoId(video.videoId);
        }
    }

    @Test public void playFromStartOnAnotherCardForTheSameIdHonorsLaterPause() {
        GeneralData.instance(context).setHistoryState(GeneralData.HISTORY_DISABLED);
        Video card = Video.from(video.videoId);
        card.playFromStart = true;
        try {
            state.onNewVideo(card);
            activeVideo = card;
            state.onPauseClicked();
            state.onNewVideo(card);
            state.onVideoLoaded(card);
            assertEquals(0, lastSeek);
            assertFalse(ready);
        } finally {
            state.onFinish();
            VideoStateService.instance(context).removeByVideoId(video.videoId);
        }
    }

    @Test public void incognitoLeavesNoProgressOrCompletion() {
        VideoStateService history = VideoStateService.instance(context);
        history.removeByVideoId(video.videoId);
        assertNull(history.getByVideoId(video.videoId));
        video.incognito = true;
        state.onNewVideo(video);
        state.onEngineReleased();
        assertNull(history.getByVideoId(video.videoId));
        position = 600_000;
        state.onPlayEnd();
        assertNull(history.getByVideoId(video.videoId));
    }

    @Test public void pausedCastKeepsSavedSpeedWhenReadyPrecedesMetadata() {
        video.isRemote = true;
        ready = false;
        prefs.setSpeedPerVideoEnabled(true);
        GeneralData.instance(context).setHistoryState(GeneralData.HISTORY_DISABLED);
        VideoStateService history = VideoStateService.instance(context);
        history.save(new VideoStateService.State(video, position, 600_000, 1.5f));
        try {
            state.onEngineInitialized();
            state.setPlayEnabled(true);
            assertTrue(state.deferNearbyPlay(false));
            state.onVideoLoaded(video);
            assertFalse(ready);
            state.onPause(); // READY without a playing BUFFERING callback
            assertEquals(1.5f, history.getByVideoId(video.videoId).speed, 0f);
            assertFalse(ready);
            view.setPlayWhenReady(true);
            state.onPlay();
            assertEquals(1.5f, speed, 0f);
            state.onMetadata(null);
            assertEquals(1.5f, speed, 0f);
        } finally {
            state.onFinish();
            history.removeByVideoId(video.videoId);
        }
    }

    @Test public void bufferingKeepsCurrentSpeedAheadOfSavedPosition() {
        video.channelId = "A";
        prefs.setSpeedPerVideoEnabled(true);
        VideoStateService.instance(context).save(new VideoStateService.State(video, position, 600_000, 1f));
        view.setSpeed(1.75f);
        state.onBuffering();
        assertEquals(1.75f, speed, 0f);
    }

    @Test public void liveEdgePreservesGlobalDefault() { checkLiveSpeed(false); }
    @Test public void liveEdgePreservesChannelDefault() { checkLiveSpeed(true); }

    private void checkLiveSpeed(boolean channel) {
        video.channelId = "A";
        if (channel) prefs.setSpeedPerChannelEnabled(true);
        else prefs.setAllSpeedEnabled(true);
        view.setSpeed(1.75f);
        video.isLive = true;
        state.onBuffering();
        assertEquals(1f, speed, 0f);
        assertEquals(1.75f, channel ? prefs.getSpeed("A") : prefs.getSpeed(), 0f);
    }

    private Runnable pendingNext(VideoLoaderController loader, boolean manual) throws Exception {
        video.isRemote = true;
        video.remotePlaylistId = "queue";
        prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
        SuggestionsController suggestions = new SuggestionsController() {
            @Override boolean awaitingPhoneQueue() { return waiting; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        };
        field(VideoLoaderController.class, "mSuggestionsController").set(loader, suggestions);
        if (manual) loader.loadNext();
        else if (position == 600_000) loader.onPlayEnd();
        else new ErrorFixerController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
            @Override protected PlayerEventListener getMainController() { return loader; }
        }.onEngineError(0, 0, new RuntimeException("fixture"));
        Runnable retry = (Runnable) field(VideoLoaderController.class, "mMetadataSync").get(loader);
        assertNotNull(retry);
        assertEquals(0, advances);
        waiting = false;
        return retry;
    }

    @Test public void manualNextWaitsForPlayNextInsertionAndConsumesItOnce() throws Exception {
        Playlist queue = Playlist.instance();
        Video old = Video.from("old");
        Video inserted = Video.from("inserted");
        queue.setCurrent(video);
        queue.replaceUpcoming(video, Arrays.asList(old));
        try {
            VideoLoaderController loader = new FixtureLoader() {
                @Override protected PlayerEventListener getMainController() {
                    return new VideoStateController() {
                        @Override public void onNewVideo(Video item) { opened = item; advances++; }
                    };
                }
            };
            Runnable retry = pendingNext(loader, true);
            queue.replaceUpcoming(video, Arrays.asList(inserted, old));
            retry.run();
            retry.run();
            assertSame(inserted, opened);
            assertEquals(1, advances);
        } finally {
            queue.clear();
            queue.onNewSession();
        }
    }

    @Test public void explicitPauseCancelsUnplayableVideoTimer() throws Exception {
        VideoLoaderController loader = new FixtureLoader() {
            @Override public void loadNext() { advances++; }
        };
        Method delayed = VideoLoaderController.class.getDeclaredMethod("loadNextVideo", int.class);
        delayed.setAccessible(true);
        delayed.invoke(loader, 5_000);
        Runnable callback = (Runnable) field(VideoLoaderController.class, "mLoadNext").get(loader);
        view.setPlayWhenReady(false);
        callback.run();
        assertEquals(0, advances);
        loader.onEngineReleased();
    }

    @Test public void reversePlaylistUsesActualOccurrenceAndStopsAtFirst() {
        Video first = Video.from("repeated"), middle = Video.from("other"), last = Video.from("repeated");
        VideoGroup group = VideoGroup.from(Arrays.asList(first, middle, last));
        SuggestionsController suggestions = new SuggestionsController();
        assertSame(middle, suggestions.getPreviousFromGroup(last));
        assertNull(suggestions.getPreviousFromGroup(first));
        group.isQueue = true;
        assertNull(suggestions.getPreviousFromGroup(last));
    }

    @Test public void reverseCompletionAtFirstRowClearsPlaybackIntent() throws Exception {
        int original = prefs.getPlaybackMode();
        video.playlistId = "PLfixture";
        VideoGroup group = VideoGroup.from(Arrays.asList(video, Video.from("second")));
        FixtureLoader loader = new FixtureLoader();
        field(VideoLoaderController.class, "mSuggestionsController").set(loader, new SuggestionsController());
        try {
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_REVERSE_LIST);
            position = 600_000;
            loader.onPlayEnd();
            assertFalse(ready);
            assertSame(group, video.getGroup());
        } finally {
            prefs.setPlaybackMode(original);
        }
    }

    @Test public void lastDownloadPausesWithoutClosing() throws Exception {
        checkLastDownload(PlayerConstants.PLAYBACK_MODE_PAUSE);
        assertFalse(ready);
    }

    @Test public void lastDownloadRepeatsWithoutClosing() throws Exception {
        checkLastDownload(PlayerConstants.PLAYBACK_MODE_ONE);
        assertTrue(ready);
        assertEquals(0L, lastSeek);
    }

    private void checkLastDownload(int mode) throws Exception {
        Playlist queue = Playlist.instance();
        PlayerTweaksData tweaks = PlayerTweaksData.instance(context);
        boolean respect = tweaks.isQueueRespectsPlaybackMode();
        int original = prefs.getPlaybackMode();
        FixtureLoader loader = new FixtureLoader();
        field(VideoLoaderController.class, "mSuggestionsController").set(loader, new SuggestionsController() {
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        });
        try {
            prefs.setPlaybackMode(mode);
            tweaks.setQueueRespectsPlaybackMode(false);
            video.playDownload = true;
            video.downloadOwner = "owner";
            video.offlineSegments = java.util.Collections.emptyList();
            queue.openDownloads(Arrays.asList(video), video);
            assertNull(queue.getNext());
            position = 600_000;
            loader.onPlayEnd(); // The fixture rejects finishReally and any unexpected navigation.
        } finally {
            queue.resumeStreamingQueue();
            prefs.setPlaybackMode(original);
            tweaks.setQueueRespectsPlaybackMode(respect);
        }
    }

    @Test public void enablingSkipShortsAfterSyncUsesShelfEvidenceAndKeepsExplicitQueue() {
        boolean original = prefs.isSkipShortsEnabled();
        Playlist queue = Playlist.instance();
        SuggestionsController suggestions = new SuggestionsController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        };
        queue.clear();
        try {
            queue.setCurrent(video);
            prefs.setSkipShortsEnabled(false);
            Video compact = Video.from("compact"), flagged = Video.from("compact"), alternate = Video.from("alternate");
            compact.itemType = flagged.itemType = alternate.itemType = MediaItem.TYPE_VIDEO;
            flagged.isShorts = true;
            video.nextMediaItem = SimpleMediaItem.from(compact);
            YouTubeMediaGroup row = new YouTubeMediaGroup(MediaGroup.TYPE_SUGGESTIONS);
            row.setMediaItems(Arrays.asList(video.nextMediaItem, SimpleMediaItem.from(flagged), SimpleMediaItem.from(alternate)));
            suggestions.prepareNext(video, Arrays.asList(row));
            assertEquals("compact", suggestions.getNext().videoId);
            prefs.setSkipShortsEnabled(true);
            assertEquals("alternate", suggestions.getNext().videoId);
            prefs.setSkipShortsEnabled(false);
            assertEquals("compact", suggestions.getNext().videoId);
            prefs.setSkipShortsEnabled(true);
            video.nextMediaItem = null;
            row.setMediaItems(Arrays.asList(SimpleMediaItem.from(flagged), SimpleMediaItem.from(alternate)));
            suggestions.prepareNext(video, Arrays.asList(row));
            assertEquals("alternate", suggestions.getNext().videoId);
            prefs.setSkipShortsEnabled(false);
            assertEquals("compact", suggestions.getNext().videoId);
            prefs.setSkipShortsEnabled(true);
            queue.add(flagged);
            assertSame(flagged, suggestions.getNext());
        } finally {
            queue.clear();
            prefs.setSkipShortsEnabled(original);
        }
    }

    private VideoLoaderController backoffLoader() {
        return new FixtureLoader() {
            @Override public Video getVideo() { return activeVideo; }
            @Override protected PlayerEventListener getMainController() {
                return new VideoStateController() {
                    @Override public void onNewVideo(Video item) { opened = item; advances++; }
                };
            }
        };
    }

    @Test public void serverBackoffWaitsFullIntervalAndStopsOnRepeatedFailure() throws Exception {
        ErrorFixerController errors = new ErrorFixerController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return activeVideo; }
        };
        VideoLoaderController loader = backoffLoader();
        field(ErrorFixerController.class, "mVideoLoaderController").set(errors, loader);
        org.robolectric.shadows.ShadowLooper main =
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
        Throwable failure = new java.io.IOException(new SabrBackoffError(30_000));
        errors.onEngineError(PlayerEventListener.ERROR_TYPE_SOURCE, -1, failure);
        loader.reloadVideo();
        loader.restartEngine();
        main.idleFor(29_999, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(0, advances);
        assertEquals(0, restarts);
        main.idleFor(1, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertSame(video, opened);
        assertEquals(1, advances);
        errors.onNewVideo(opened); // automatic reload, no successful playback yet
        errors.onEngineError(PlayerEventListener.ERROR_TYPE_SOURCE, -1, failure);
        assertFalse(ready);
        main.idleFor(31_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1, advances);

        activeVideo = Video.from(video.videoId);
        assertNotSame(video, activeVideo);
        view.setPlayWhenReady(true);
        errors.onNewVideo(activeVideo);
        errors.onEngineError(PlayerEventListener.ERROR_TYPE_SOURCE, -1, failure);
        assertTrue(ready);
        main.idleFor(30_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(2, advances);
        assertSame(activeVideo, opened);
    }

    @Test public void backoffCannotReloadAnotherOccurrenceOrReleasedPlayer() {
        VideoLoaderController loader = backoffLoader();
        org.robolectric.shadows.ShadowLooper main =
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
        loader.reloadAfterBackoff(30_000);
        activeVideo = Video.from(video.videoId);
        main.idleFor(30_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(0, advances);
        loader.reloadAfterBackoff(30_000);
        loader.onEngineReleased();
        main.idleFor(30_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(0, advances);
    }

    @Test public void exhaustedFormatRetriesClearPlaybackIntent() throws Exception {
        ErrorFixerController errors = new ErrorFixerController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        };
        field(ErrorFixerController.class, "mVideoLoaderController").set(errors, new FixtureLoader() {
            @Override public void reloadVideo() { restarts++; }
        });
        for (int i = 0; i < 3; i++) errors.runFormatErrorAction(new RuntimeException("fixture"));
        assertTrue(ready);
        errors.runFormatErrorAction(new RuntimeException("fixture"));
        assertFalse(ready);
        assertEquals(3, restarts);
    }

    @Test public void persistentFormatErrorsStopUntilSuccessOrAnotherOccurrence() {
        ErrorFixerController errors = new ErrorFixerController();
        assertFalse(errors.shouldRetryFormat(null));
        for (int i = 0; i < 3; i++) assertTrue(errors.shouldRetryFormat(video));
        assertFalse(errors.shouldRetryFormat(video));
        assertFalse(errors.shouldRetryFormat(video));
        errors.onVideoLoaded(video);
        assertTrue(errors.shouldRetryFormat(video));
        errors.shouldRetryFormat(video);
        errors.shouldRetryFormat(video);
        assertTrue(errors.shouldRetryFormat(Video.from(video.videoId)));
    }

    @Test public void unplayableTimerHonorsReverseRepeatAndExplicitQueue() throws Exception {
        Playlist queue = Playlist.instance();
        PlayerTweaksData tweaks = PlayerTweaksData.instance(context);
        boolean respect = tweaks.isQueueRespectsPlaybackMode();
        int original = prefs.getPlaybackMode();
        Video first = Video.from("first"), last = Video.from("last");
        video.playlistId = "PLfixture";
        VideoGroup group = VideoGroup.from(Arrays.asList(first, video, last));
        FixtureLoader loader = new FixtureLoader() {
            @Override protected PlayerEventListener getMainController() {
                return new VideoStateController() {
                    @Override public void onNewVideo(Video item) { opened = item; advances++; }
                };
            }
        };
        field(VideoLoaderController.class, "mSuggestionsController").set(loader, new SuggestionsController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        });
        Method delayed = VideoLoaderController.class.getDeclaredMethod("loadNextVideo", int.class);
        delayed.setAccessible(true);
        Field timer = field(VideoLoaderController.class, "mLoadNext");
        queue.clear();
        try {
            queue.setCurrent(video);
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_REVERSE_LIST);
            tweaks.setQueueRespectsPlaybackMode(false);
            queue.add(last);
            delayed.invoke(loader, 5_000);
            ((Runnable) timer.get(loader)).run();
            assertSame(group.get(0), opened);
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ONE);
            tweaks.setQueueRespectsPlaybackMode(true);
            delayed.invoke(loader, 5_000);
            ((Runnable) timer.get(loader)).run();
            assertFalse(ready);
            assertEquals(1, advances);
            view.setPlayWhenReady(true);
            tweaks.setQueueRespectsPlaybackMode(false);
            delayed.invoke(loader, 5_000);
            ((Runnable) timer.get(loader)).run();
            assertSame(last, opened);
            assertEquals(2, advances);
        } finally {
            loader.onEngineReleased();
            queue.clear();
            prefs.setPlaybackMode(original);
            tweaks.setQueueRespectsPlaybackMode(respect);
        }
    }

    @Test public void unplayableTimerRechecksAutoplayWithoutChangingManualNext() throws Exception {
        VideoLoaderController loader = new FixtureLoader() {
            @Override public void loadNext() { advances++; }
        };
        int original = prefs.getPlaybackMode();
        try {
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
            Method delayed = VideoLoaderController.class.getDeclaredMethod("loadNextVideo", int.class);
            delayed.setAccessible(true);
            delayed.invoke(loader, 5_000);
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_PAUSE);
            ((Runnable) field(VideoLoaderController.class, "mLoadNext").get(loader)).run();
            assertEquals(0, advances);
            loader.loadNext();
            assertEquals(1, advances);
        } finally {
            loader.onEngineReleased();
            prefs.setPlaybackMode(original);
        }
    }

    @Test public void replayBehindDialogUsesLatestEndOnce() {
        FixtureLoader loader = new FixtureLoader() {
            @Override void loadNext(boolean ended) { advances++; }
        };
        int original = prefs.getPlaybackMode();
        try {
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
            position = 600_000;
            Runnable finish = loader.deferDialogEnd();
            view.setPlayWhenReady(false);
            finish.run();
            assertEquals(0, advances);
            view.setPlayWhenReady(true);
            Runnable next = loader.deferDialogEnd();
            view.setPlayWhenReady(true);
            assertSame(next, loader.deferDialogEnd());
            next.run();
            next.run();
            assertEquals(1, advances);
        } finally {
            prefs.setPlaybackMode(original);
        }
    }

    private class FixtureLoader extends VideoLoaderController {
        @Override public Context getContext() { return context; }
        @Override public PlaybackView getPlayer() { return view; }
        @Override public Video getVideo() { return video; }
    }

    @Test public void recommendationAtEndRespectsAutoplayAndExplicitQueue() throws Exception {
        Playlist queue = Playlist.instance();
        int original = prefs.getPlaybackMode();
        queue.clear();
        try {
            queue.setCurrent(video);
            video.isSynced = true;
            SuggestionsController suggestions = new SuggestionsController() {
                @Override public Context getContext() { return context; }
                @Override public PlaybackView getPlayer() { return view; }
                @Override public Video getVideo() { return video; }
            };
            VideoLoaderController loader = new FixtureLoader() {
                @Override protected PlayerEventListener getMainController() {
                    return new VideoStateController() {
                        @Override public void onNewVideo(Video item) { opened = item; advances++; }
                    };
                }
            };
            field(VideoLoaderController.class,"mSuggestionsController").set(loader,suggestions);
            YouTubeMediaGroup row = new YouTubeMediaGroup(MediaGroup.TYPE_SUGGESTIONS);
            Video upcoming = Video.from("upcoming"), suggestion = Video.from("suggestion");
            video.itemType = upcoming.itemType = suggestion.itemType = MediaItem.TYPE_VIDEO;
            upcoming.isUpcoming = true;
            row.setMediaItems(Arrays.asList(null, SimpleMediaItem.from(video), SimpleMediaItem.from(upcoming),
                    SimpleMediaItem.from(suggestion)));
            video.nextMediaItem = suggestions.recommendation(video, Arrays.asList(row));
            assertNotNull(video.nextMediaItem);
            assertEquals("suggestion",video.nextMediaItem.getVideoId());
            position = 600_000;
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_PAUSE);
            loader.onPlayEnd();
            assertFalse(ready);
            assertEquals(0, advances);
            ready = true;
            prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
            loader.onPlayEnd();
            assertEquals(1, advances);
            assertEquals("suggestion",opened.videoId);
            video.isRemote = true;
            assertSame(video.nextMediaItem, suggestions.recommendation(video, Arrays.asList(row)));
            video.remotePlaylistId = "sender";
            assertNull(suggestions.recommendation(video, Arrays.asList(row)));
            assertSame(video.nextMediaItem, suggestions.recommendation(video, Arrays.asList(row, row)));
            video.remotePlaylistId = null;
            Video queued = Video.from("queued");
            queue.add(queued);
            loader.onPlayEnd();
            assertEquals(2, advances);
            assertSame(queued,opened);
        } finally {
            queue.clear();
            prefs.setPlaybackMode(original);
        }
    }

    @Test public void streamErrorWithinEndThresholdAdvances() throws Exception { checkEnd(598_000, false, 1); }
    @Test public void pauseDuringQueueWaitCancelsAdvance() throws Exception { checkEnd(600_000, true, 0); }
    @Test public void actualEndAdvancesOnce() throws Exception { checkEnd(600_000, false, 1); }
    @Test public void seekDuringQueueWaitCancelsAdvance() throws Exception { checkEnd(600_000, false, 0); }

    private void checkEnd(long original, boolean pause, int expected) throws Exception {
        position = original;
        Runnable retry = pendingNext(new FixtureLoader() {
            @Override void loadNext(boolean playbackEnded) { assertTrue(playbackEnded); advances++; }
        }, false);
        if (pause) view.setPlayWhenReady(false);
        else if (expected == 0) position -= 1_000;
        retry.run();
        assertEquals(expected, advances);
    }

    @Test public void sessionPauseDuringBufferingSurvivesTrackAttachment() {
        checkBufferingCommand(false);
    }

    @Test public void sessionPlaySupersedesPauseBeforeTrackAttachment() {
        checkBufferingCommand(true);
    }

    private void checkBufferingCommand(boolean resume) {
        video.incognito = true;
        state.onNewVideo(video);
        try {
            assertTrue(state.isAttaching());
            state.setPlayEnabled(!resume);
            // ExoPlayer does not report a READY pause while it is still buffering.
            state.onPauseClicked();
            view.setPlayWhenReady(false);
            if (resume) {
                state.onPlayClicked();
                view.setPlayWhenReady(true);
            }
            state.onNewVideo(video); // Engine retry, same occurrence
            state.onVideoLoaded(video);
            assertEquals(resume, ready);
            assertFalse(state.isAttaching());
        } finally {
            state.onFinish();
        }
    }

    @Test public void openingCinemaControlsKeepsPendingEngineRetry() {
        VideoLoaderController loader = new FixtureLoader();
        org.robolectric.shadows.ShadowLooper main =
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper());
        loader.restartEngine();
        loader.onKeyDown(-1);
        main.idleFor(1_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1, restarts);
        loader.restartEngine();
        loader.onKeyDown(android.view.KeyEvent.KEYCODE_BACK);
        main.idleFor(1_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1, restarts);
        loader.restartEngine();
        loader.onEngineReleased();
        main.idleFor(1_000, java.util.concurrent.TimeUnit.MILLISECONDS);
        assertEquals(1, restarts);
    }

    @Test public void lateEndCannotStopReplacementPlayer() throws Exception {
        PlaybackView[] active={view};
        VideoLoaderController loader=new FixtureLoader(){
            @Override public PlaybackView getPlayer(){return active[0];}
        };
        position=600_000;
        Runnable completion=pendingNext(loader,false);
        active[0]=(PlaybackView)Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class},(proxy,method,args)->{
                    throw new AssertionError("Stale completion reached replacement player: "+method.getName());
                });
        completion.run();
        assertTrue(ready);
    }

    @Test public void manualNextDuringEndWaitStillStopsWhenQueueIsEmpty() throws Exception {
        VideoLoaderController loader = new FixtureLoader();
        video.isRemote = video.isSynced = true;
        position = 600_000;
        prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
        field(VideoLoaderController.class, "mSuggestionsController").set(loader, new SuggestionsController() {
            @Override boolean awaitingPhoneQueue() { return waiting; }
            @Override public Video getNext() { return null; }
        });
        loader.onPlayEnd();
        loader.loadNext();
        waiting = false;
        ((Runnable)field(VideoLoaderController.class, "mMetadataSync").get(loader)).run();
        assertFalse(ready);
    }

    @Test public void syncedEndWithoutSuccessorStopsButManualNextDoesNotPause() throws Exception {
        VideoLoaderController loader = new FixtureLoader();
        video.isSynced = true;
        prefs.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
        field(VideoLoaderController.class, "mSuggestionsController").set(loader, new SuggestionsController() {
            @Override public Video getNext() { return null; }
        });
        position = 599_950;
        loader.loadNext();
        assertTrue(ready);
        position = 598_000;
        loader.onPlayEnd();
        assertFalse(ready);
    }

    @Test public void failedCastMetadataStopsPollingAfterSixRetries() throws Exception {
        video.isRemote = true;
        video.isSynced = false;
        VideoLoaderController loader = new FixtureLoader();
        SuggestionsController suggestions = new SuggestionsController() {
            @Override public Video getNext() { return null; }
        };
        Class<VideoLoaderController> type = VideoLoaderController.class;
        field(type, "mSuggestionsController").set(loader, suggestions);
        Method wait = type.getDeclaredMethod("waitMetadataSync", Video.class, boolean.class, boolean.class);
        wait.setAccessible(true);
        try {
            // Manual Next attempts away from the end must not exhaust the automatic retries.
            for (int i = 0; i < 7; i++) wait.invoke(loader, video, false, false);
            assertTrue(ready);
            assertNull(field(type, "mMetadataSync").get(loader));
            position = 598_000; // Missing final segment, reported as completion.
            for (int i = 0; i < 6; i++) {
                wait.invoke(loader, video, false, true);
                assertTrue(ready);
                assertNotNull(field(type, "mMetadataSync").get(loader));
            }
            wait.invoke(loader, video, false, true);
            assertFalse(ready);
            assertNull(field(type, "mMetadataSync").get(loader));
        } finally {
            loader.onEngineReleased();
        }
    }

    @Test public void displaySwitchRestoresPlayRequestedDuringAttachment() throws Exception {
        prefs.setAfrEnabled(true);
        prefs.setAfrPauseMs(2000);
        AutoFrameRateHelper helper = AutoFrameRateHelper.instance(context);
        Object sync = field(helper.getClass(), "mSyncHelper").get(helper);
        field(sync.getClass(), "mModeLength").setInt(sync, 2);
        assertTrue(helper.isSupported());
        AutoFrameRateController afr = new AutoFrameRateController() {
            @Override public Context getContext() { return context; }
            @Override public PlaybackView getPlayer() { return view; }
            @Override public Video getVideo() { return video; }
        };
        field(AutoFrameRateController.class, "mStateController").set(afr, state);
        video.incognito = true;
        state.onNewVideo(video);
        try {
            state.setPlayEnabled(false);
            state.onPlayClicked();
            view.setPlayWhenReady(true);
            state.onVideoLoaded(video);
            assertTrue(ready);
            afr.onVideoLoaded(video);
            // A matching display cancels the mode switch without issuing a user command.
            afr.onModeCancel();
            assertTrue(ready);
        } finally {
            afr.onNewVideo(null);
            state.onFinish();
        }
    }

    @Test public void pauseSurvivesEngineRestartWithoutNewVideo() {
        video.incognito = true;
        state.onNewVideo(video);
        state.onVideoLoaded(video);
        state.onEngineInitialized();
        state.setPlayEnabled(true);
        state.onPauseClicked();
        view.setPlayWhenReady(false);
        state.onVideoLoaded(video);
        assertFalse(ready);
    }
}
