package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import android.os.Looper;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import io.reactivex.subjects.PublishSubject;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class SponsorCastTest {
    private final Video video = Video.from("current");
    private final PublishSubject<List<SponsorSegment>> response = PublishSubject.create();
    private int requests;
    private long position = 1500;
    private long duration = 60000;
    private int markerUpdates;
    private SeekBarSegment marker;

    private SponsorBlockController start() {
        return start(SponsorBlockData.ACTION_SKIP_ONLY);
    }

    private SponsorBlockController start(int action) {
        Context context = RuntimeEnvironment.getApplication();
        SponsorBlockData data = SponsorBlockData.instance(context);
        data.setSponsorBlockEnabled(true);
        data.setAction("sponsor", action);
        if (action == SponsorBlockData.ACTION_DO_NOTHING) data.enableColorMarker("sponsor");
        PlaybackView player = (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isEngineInitialized": case "isPlaying": return true;
                        case "getDurationMs": return duration;
                        case "setSponsorMarkers":
                            List<?> marks = (List<?>)args[0];
                            marker = marks == null || marks.isEmpty() ? null : (SeekBarSegment)marks.get(0);
                            markerUpdates++;
                            return null;
                        case "getPositionMs": return position;
                        case "getSpeed": return 1f;
                        case "seekPrecisely": position = (long)args[0]; return null;
                        default: return null;
                    }
                });
        SponsorBlockController controller = new SponsorBlockController() {
            @Override public PlaybackView getPlayer() { return player; }
            @Override public Video getVideo() { return video; }
            @Override public Context getContext() { return context; }
        };
        ReflectionHelpers.setField(controller, "mMediaItemService",
                Proxy.newProxyInstance(MediaItemService.class.getClassLoader(), new Class<?>[]{MediaItemService.class},
                        (proxy, method, args) -> {
                            assertEquals("getSponsorSegmentsObserve", method.getName());
                            assertEquals(video.videoId, args[0]);
                            requests++;
                            return response;
                        }));
        controller.onVideoLoaded(video);
        return controller;
    }

    private MediaItemMetadata metadata(String channel) {
        return (MediaItemMetadata) Proxy.newProxyInstance(MediaItemMetadata.class.getClassLoader(),
                new Class<?>[]{MediaItemMetadata.class}, (proxy, method, args) ->
                        "getChannelId".equals(method.getName()) ? channel : video.videoId);
    }

    @Test public void lateCreatorDoesNotCancelOpeningSkip() { checkCreatorTiming(true); }
    @Test public void creatorAfterSkipPreservesUndo() { checkCreatorTiming(false); }

    @Test public void markerOnlyCastTracksCorrectedDurationWithoutAnotherLookup() {
        video.isRemote = true;
        SponsorBlockController controller = start(SponsorBlockData.ACTION_DO_NOTHING);
        try {
            response.onNext(Collections.singletonList(new SponsorSegment() {
                public long getStartMs() { return 12000; }
                public long getEndMs() { return 18000; }
                public String getCategory() { return "sponsor"; }
                public String getAction() { return ACTION_SKIP; }
            }));
            response.onComplete();
            shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(marker);
            assertEquals(.2f, marker.startProgress, .0001f);
            int updates = markerUpdates;
            duration = 30000;
            position = 15000;
            shadowOf(Looper.getMainLooper()).idleFor(1, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(.4f, marker.startProgress, .0001f);
            assertEquals(.6f, marker.endProgress, .0001f);
            shadowOf(Looper.getMainLooper()).idleFor(1, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(updates + 1, markerUpdates);
            assertEquals(1, requests);
            assertEquals(15000L, position);
        } finally { controller.onEngineReleased(); }
    }

    private void checkCreatorTiming(boolean duringLookup) {
        SponsorBlockController controller = start();
        try {
            assertTrue(controller.isFetching());
            if (duringLookup) controller.onMetadata(metadata("creator"));
            assertEquals(1, requests);
            response.onNext(Collections.singletonList(new SponsorSegment() {
                public long getStartMs() { return 0; }
                public long getEndMs() { return 6000; }
                public String getCategory() { return "sponsor"; }
                public String getAction() { return ACTION_SKIP; }
                public long getVideoDurationMs() { return 60000; }
            }));
            response.onComplete();
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(6000L, position);
            if (!duringLookup) controller.onMetadata(metadata("creator"));
            assertEquals(1, requests);
            assertTrue(controller.canUndo());
            controller.undo();
            assertEquals(0L, position);
        } finally { controller.onEngineReleased(); }
    }

    @Test public void unknownChannelStillWaitsAndHonorsExclusion() {
        SponsorBlockData data = SponsorBlockData.instance(RuntimeEnvironment.getApplication());
        data.excludeChannel("excluded");
        SponsorBlockController controller = start();
        try {
            assertTrue(controller.waitingForChannel());
            controller.onMetadata(metadata("excluded"));
            assertEquals(0, requests);
            controller.onMetadata(metadata("allowed"));
            assertEquals(1, requests);
        } finally {
            controller.onEngineReleased();
            data.stopExcludingChannel("excluded");
        }
    }
}
