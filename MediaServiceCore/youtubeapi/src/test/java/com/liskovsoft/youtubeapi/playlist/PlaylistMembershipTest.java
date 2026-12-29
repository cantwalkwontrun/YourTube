package com.liskovsoft.youtubeapi.playlist;

import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo;
import com.liskovsoft.youtubeapi.playlist.models.PlaylistsResult;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class PlaylistMembershipTest {
    private PlaylistInfo row(String state) {
        String field = state == null ? "" : ",\"containsSelectedVideos\":\"" + state + "\"";
        String json = "\n{\"contents\":[{\"addToPlaylistRenderer\":{\"playlists\":["
                + "{\"playlistAddToOptionRenderer\":{\"playlistId\":\"WL\"" + field + "}}]}}]}";
        PlaylistsResult result = RetrofitHelper.<PlaylistsResult>adaptJsonPathSkip(PlaylistsResult.class)
                .read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        return YouTubePlaylistInfo.from(result).get(0);
    }

    @Test public void onlyExplicitAllAndNoneEstablishMembership() {
        assertEquals(Boolean.TRUE, row("ALL").getMembership());
        assertEquals(Boolean.FALSE, row("NONE").getMembership());
        assertNull(row(null).getMembership());
        assertNull(row("SOME").getMembership());
        assertTrue(row("ALL").isSelected());
        assertFalse(row("NONE").isSelected());
        assertFalse(row(null).isSelected());
    }
}
