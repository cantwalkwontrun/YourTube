package com.liskovsoft.youtubeapi.playlist;

import com.google.gson.Gson;
import org.junit.Test;
import com.liskovsoft.youtubeapi.actions.models.ActionResult;
import static org.junit.Assert.*;

public class PlaylistMutationTest {
    @Test public void roundTripPlaylistName() {
        String name = "TV \"favourites\" \\ holiday\n2026";
        assertEquals(name, new Gson().fromJson(PlaylistApiHelper.title(name), String.class));
    }

    @Test(expected = IllegalStateException.class)
    public void missingActionResponseFails() {
        ActionResult.confirmed(null);
    }

    @Test public void failedUnsaveDoesNotEscalate() {
        RuntimeException transport = new IllegalStateException("offline");
        PlaylistService stub = new PlaylistService(null) {
            @Override void removeForeignPlaylist(String playlistId) {
                assertEquals("PL012345", playlistId);
                throw transport;
            }
        };
        try {
            stub.removePlaylist("PL012345");
            fail("Expected unsave failure");
        } catch (RuntimeException error) {
            assertSame(transport, error);
        }
    }
}
