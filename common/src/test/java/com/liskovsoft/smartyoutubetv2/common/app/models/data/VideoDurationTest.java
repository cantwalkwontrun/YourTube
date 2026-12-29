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
    @Test public void historyComparesIdsAndStillDistinguishesMixes() {
        java.util.List<VideoStateService.State> states =
                com.liskovsoft.sharedutils.helpers.Helpers.createSafeLRUList(300);
        for (int i = 0; i < 300; i++) {
            Video video = Video.from("watch-" + i);
            video.badge = "12:34";
            states.add(new VideoStateService.State(video, i));
        }
        assertEquals(300, states.size());
        Video replay = Video.from("watch-0");
        states.add(new VideoStateService.State(replay, 1000));
        assertEquals(300, states.size());
        assertEquals("watch-1", states.get(0).video.videoId);
        assertSame(replay, states.get(299).video);
        Video mix = Video.from("watch-0");
        mix.playlistId = "mix-list";
        mix.badge = "Mix";
        assertTrue(mix.isMix());
        assertNotEquals(replay, mix);
        assertNotEquals(mix, replay);
        assertNotEquals(mix, Video.from("watch-1"));
        Video playlist = new Video();
        playlist.playlistId = "playlist";
        Video copy = new Video();
        copy.playlistId = "playlist";
        assertEquals(playlist, copy);
        assertNotEquals(copy, replay);
    }

    @Test public void verifiedOwnerSurvivesCopyPlaybackAndPlaylistStorage() {
        Video card = Video.from(SimpleMediaItem.from(metadata("a", 59_999)));
        assertFalse(Video.fromString(card.toString()).isAuthorVerified);
        card.isAuthorVerified = true;
        assertTrue(Video.from(card).isAuthorVerified);
        assertTrue(Video.from(card.toMediaItem()).isAuthorVerified);
        assertTrue(Video.fromString(card.toString()).isAuthorVerified);
        card.sync(metadata("a", -1));
        assertTrue(card.isAuthorVerified);
    }

    @Test public void castChannelUsesOnlyMatchingFormatsAndPreservesKnownCreator() {
        Video video = Video.from("a");
        video.sync(response(MediaItemFormatInfo.class, "b", 12000, false));
        video.sync(response(MediaItemFormatInfo.class, null, 12000, false));
        assertNull(video.channelId);
        video.sync(response(MediaItemFormatInfo.class, "a", 12000, false));
        assertEquals("channel-a", video.channelId);
        video.channelId = "known";
        video.sync(response(MediaItemFormatInfo.class, "a", 12000, false));
        assertEquals("known", video.channelId);
    }

    private static <T> T response(Class<T> type, String id, long duration, boolean live) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (object, method, args) -> {
            switch (method.getName()) {
                case "getVideoId": return id;
                case "getChannelId": return type == MediaItemFormatInfo.class ? "channel-" + id : null;
                case "getAuthor": return "Creator" + id;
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
        card.sync(metadata("a", 59_999));
        card.isAuthorVerified = true;
        assertEquals("Creatora", card.getAuthor());
        card.sync(metadata("b", 120_000));
        assertEquals("Creatora", card.getAuthor());
        assertTrue(card.isAuthorVerified);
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
