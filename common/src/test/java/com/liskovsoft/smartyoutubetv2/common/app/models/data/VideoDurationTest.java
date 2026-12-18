package com.liskovsoft.smartyoutubetv2.common.app.models.data;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import java.lang.reflect.Proxy;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class VideoDurationTest {
    private static <T> T response(Class<T> type, String id, long duration, boolean live) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (object, method, args) -> {
            switch (method.getName()) {
                case "getVideoId": return id;
                case "getProductionDate": return "2 weeks ago";
                case "getPublishedDate": return method.getReturnType() == long.class ? Long.valueOf(1700000000000L) : null;
                case "getDurationMs":
                case "getMediaDurationMs": return duration;
                case "isLive": return live;
            }
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            if (method.getReturnType() == float.class) return 0f;
            if (method.getReturnType() == long.class) return 0L;
            return null;
        }));
    }

    private static MediaItemMetadata metadata(String id, long duration) {
        return response(MediaItemMetadata.class, id, duration, false);
    }

    @Test public void watchNextMayOmitAnExistingDuration() {
        Video card = Video.from(SimpleMediaItem.from(metadata("a", 59_999)));
        card.sync(metadata("a", -1));
        card.sync(metadata("a", 0));
        assertEquals(59_999, card.getDurationMs());
        assertEquals(59_999, card.mediaItem.getDurationMs());
        card.sync(metadata("b", 120_000));
        assertEquals(59_999, card.getDurationMs());
        card.sync(metadata("a", 60_001));
        assertEquals(60_001, card.getDurationMs());
    }

    @Test public void missingWatchNextFieldsKeepBrowseDateAndChannel() {
        Video card = Video.from(response(MediaItem.class, "dated", 80000, false));
        card.channelId = "creator";
        card.sync(metadata("dated", -1));
        assertEquals("creator", card.channelId);
        assertEquals("2 weeks ago",card.mediaItem.getProductionDate());
        assertEquals(1700000000000L,card.mediaItem.getPublishedDate());
    }

    @Test public void copiesKeepRuntimeAndShortsFlag() {
        Video original = Video.from(SimpleMediaItem.from(metadata("a", 59_999)));
        original.isShorts = true;
        for (Video copy : new Video[]{Video.from(original), original.copy(), Video.from(original.toMediaItem())}) {
            assertTrue(copy.isShorts);
            assertEquals(59_999, copy.getDurationMs());
        }
    }

    @Test public void onlyMatchingFiniteVideosCanFillMissingDuration() {
        Video card = Video.from("a");
        Video source = Video.from(SimpleMediaItem.from(metadata("b", 300_000)));
        card.sync(source);
        assertTrue(card.getDurationMs() <= 0);
        source.videoId = "a";
        source.isLive = true;
        card.sync(source);
        assertTrue(card.getDurationMs() <= 0);
        source.isLive = false;
        card.sync(source);
        assertEquals(300_000, card.getDurationMs());
        card.sync(new VideoStateService.State(card, 150_000, 0));
        assertEquals(50f, card.percentWatched, 0.01f);
    }

    @Test public void matchingPlaybackFormatsFillMissingRuntime() {
        Video card = Video.from("a");
        card.sync(response(MediaItemFormatInfo.class, "b", 600_000, false));
        assertTrue(card.getDurationMs() <= 0);
        card.sync(response(MediaItemFormatInfo.class, "a", 600_000, false));
        assertEquals(600_000, card.getDurationMs());
    }
}
