package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.browse.v2.BrowseService2Wrapper;
import com.liskovsoft.youtubeapi.playlistgroups.PlaylistGroupServiceImpl;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class PlaylistLibraryMergeTest {
    @Before public void setup() {
        GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        cache("PLone");
    }

    private void cache(String id) {
        PlaylistGroupServiceImpl.addPlaylistGroup(PlaylistGroupServiceImpl.newPlaylist(id, "Travel", null));
    }

    private YouTubeMediaItem row(String id) {
        YouTubeMediaItem item = new YouTubeMediaItem();
        item.setPlaylistId(id);
        item.setTitle("Travel");
        if (id == null) item.setReloadPageKey("opaque");
        return item;
    }

    private List<MediaItem> merge(MediaItem... rows) throws Exception {
        YouTubeMediaGroup page = new YouTubeMediaGroup(MediaGroup.TYPE_USER_PLAYLISTS);
        page.setMediaItems(Arrays.asList(rows));
        Method method = BrowseService2Wrapper.class.getDeclaredMethod("getCachedPlaylists", MediaGroup.class);
        method.setAccessible(true);
        return ((MediaGroup) method.invoke(BrowseService2Wrapper.INSTANCE, page)).getMediaItems();
    }

    @Test public void ambiguousTitleCannotHideEitherPlaylist() throws Exception {
        cache("PLtwo");
        MediaItem opaque = row(null);
        List<MediaItem> result = merge(opaque);
        assertEquals(3, result.size());
        assertEquals("PLtwo", result.get(0).getPlaylistId());
        assertEquals("PLone", result.get(1).getPlaylistId());
        assertSame(opaque, result.get(2));
    }

    @Test public void exactIdentityLeavesOneUnambiguousTitleMatch() throws Exception {
        cache("PLtwo");
        MediaItem opaque = row(null), exact = row("PLtwo");
        List<MediaItem> result = merge(opaque, exact, row("PLtwo"));
        assertEquals(2, result.size());
        assertSame(exact, result.get(0));
        assertSame(opaque, result.get(1));
    }

    @Test public void repeatSaveMovesOnlyThatVideoAndReplacesItsMetadata() {
        ItemGroup group = PlaylistGroupServiceImpl.findPlaylistGroup("PLone");
        for (String id : new String[]{"a", "b", "c", "b", "b"}) {
            YouTubeMediaItem item = row(null);
            item.setVideoId(id);
            if (group.contains(id)) item.setChannelId("UCrefreshed");
            PlaylistGroupServiceImpl.cacheAddition(group,
                    com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl.fromMediaItem(item));
        }
        assertEquals(3, group.getItems().size());
        assertEquals("a", group.getItems().get(0).getVideoId());
        assertEquals("c", group.getItems().get(1).getVideoId());
        assertEquals("b", group.getItems().get(2).getVideoId());
        assertEquals("UCrefreshed", group.getItems().get(2).getChannelId());
    }

    @Test public void delayedCountPreservesQueueAppendOrder() throws Exception {
        ItemGroup group = PlaylistGroupServiceImpl.findPlaylistGroup("PLone");
        for (String id : new String[]{"a", "b", "c"}) {
            YouTubeMediaItem item = row(null);
            item.setVideoId(id);
            PlaylistGroupServiceImpl.cacheAddition(group,
                    com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl.fromMediaItem(item));
            if ("b".equals(id)) {
                YouTubeMediaItem delayed = row("PLone");
                delayed.setBadgeText("1 video");
                merge(delayed);
            }
        }
        assertEquals("a", group.getItems().get(0).getVideoId());
        assertEquals("c", group.getItems().get(2).getVideoId());
    }

    @Test public void onlyAnExactContradictoryTotalInvalidatesCompleteness() throws Exception {
        YouTubeMediaItem opaque = row(null);
        opaque.setBadgeText("4 videos");
        merge(opaque);
        assertEquals("0 videos", merge().get(0).getBadgeText());
        YouTubeMediaItem exact = row("PLone");
        exact.setBadgeText("4K+");
        merge(exact);
        assertEquals("0 videos", merge().get(0).getBadgeText());
        ItemGroup pending = PlaylistGroupServiceImpl.findPlaylistGroup("PLone");
        exact.setBadgeText("4 vidéos");
        merge(exact);
        assertNull(merge().get(0).getBadgeText());
        // The completion of an older addition moves the original group back to the top.
        PlaylistGroupServiceImpl.addPlaylistGroup(pending);
        assertNull(merge().get(0).getBadgeText());
    }
}
