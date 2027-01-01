package com.liskovsoft.youtubeapi.playlist;

import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.youtubeapi.actions.models.ActionResult;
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
    private static boolean acknowledged(String body) throws java.io.IOException {
        retrofit2.Converter<okhttp3.ResponseBody, ?> converter =
                com.liskovsoft.googlecommon.common.converters.jsonpath.converter.JsonPathConverterFactory.create()
                        .responseBodyConverter(ActionResult.class, null, null);
        ActionResult result = (ActionResult) converter.convert(okhttp3.ResponseBody.create(null, new com.google.gson.Gson().fromJson(body, com.google.gson.JsonObject.class).toString()));
        return result != null && result.acknowledgesSave("WL", "wanted");
    }

    @Test public void onlyPositiveMatchingReceiptsConfirmASave() throws java.io.IOException {
        for (String reply : new String[]{"{}", "{status:'STATUS_FAILED'}", "{status:'STATUS_UNKNOWN'}",
                "{status:'STATUS_SUCCEEDED',error:{code:403}}", "{status:'STATUS_SUCCEEDED',playlistId:'PL'}",
                "{status:'STATUS_SUCCEEDED',playlistEditResults:[{playlistEditVideoAddedResultData:{videoId:'other'}}]}"}) {
            assertFalse(reply, acknowledged(reply));
        }
        assertTrue(acknowledged("{status:'STATUS_SUCCEEDED'}"));
        assertTrue(acknowledged("{playlistEditResults:[{playlistEditVideoAddedResultData:{videoId:'wanted'}}]}"));
    }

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
