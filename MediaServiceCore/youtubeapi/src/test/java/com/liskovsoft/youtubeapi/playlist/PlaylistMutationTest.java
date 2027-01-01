package com.liskovsoft.youtubeapi.playlist;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.Test;
import com.liskovsoft.youtubeapi.actions.models.ActionResult;
import static org.junit.Assert.*;

public class PlaylistMutationTest {
    private static JsonObject json(String text) {
        return new Gson().fromJson(text, JsonObject.class);
    }

    @Test public void appendingAndMovingAreSingleDistinctEdits() {
        JsonObject add = json("{" + PlaylistApiHelper.appendAction("WL","video",null) + "}");
        JsonObject action = add.getAsJsonArray("actions").get(0).getAsJsonObject();
        assertEquals("ACTION_ADD_VIDEO",action.get("action").getAsString());
        assertEquals("DEDUPE_OPTION_SKIP",action.get("dedupeOption").getAsString());
        assertEquals("video",action.get("addedVideoId").getAsString());
        JsonObject move = json("{" + PlaylistApiHelper.appendAction("PLprivate","video","set-id") + "}");
        assertEquals("PLprivate",move.get("playlistId").getAsString());
        assertEquals(1,move.getAsJsonArray("actions").size());
        action = move.getAsJsonArray("actions").get(0).getAsJsonObject();
        assertEquals("ACTION_MOVE_VIDEO_BEFORE",action.get("action").getAsString());
        assertEquals("set-id",action.get("setVideoId").getAsString());
        assertEquals(2,action.entrySet().size());
    }

    @Test public void membershipDoesNotRequireAMoveToken() {
        PlaylistEntry.Pages source = cursor -> json("{playlistVideoListRenderer:{playlistId:'WL',contents:["
                + "{playlistVideoRenderer:{videoId:'wanted'}}]}}");
        PlaylistEntry.requireMembership("WL", "wanted", source);
        try {
            PlaylistEntry.find("WL", "wanted", source);
            fail("Move still requires an occurrence ID");
        } catch (IllegalStateException expected) { }
    }

    @Test public void findsOnlyTheRequestedPlaylistEntry() {
        JsonObject page = json("{suggestions:[{playlistVideoRenderer:{videoId:'wanted',setVideoId:'wrong'}}],"
                + "contents:{playlistVideoListRenderer:{contents:["
                + "{playlistVideoRenderer:{videoId:'other',setVideoId:'other-id'}},"
                + "{playlistVideoRenderer:{videoId:'wanted',setVideoId:'right'}}]}}}");
        assertEquals("right",PlaylistEntry.find("WL","wanted",cursor->page));
    }

    @Test public void followsContinuationAndMatchesTheCorrectPlaylistMenu() {
        int[] calls={0};
        String found=PlaylistEntry.find("PLtest","wanted",cursor->{
            calls[0]++;
            if(cursor==null)return json("{playlistVideoListRenderer:{contents:["
                    + "{continuationItemRenderer:{continuationEndpoint:{continuationCommand:{token:'next'}}}}]}}");
            assertEquals("next",cursor);
            return json("{onResponseReceivedActions:[{appendContinuationItemsAction:{continuationItems:["
                    + "{lockupViewModel:{contentId:'wanted',menu:{playlistEditEndpoint:{playlistId:'PLtest',"
                    + "actions:[{action:'ACTION_REMOVE_VIDEO',setVideoId:'right'}]}}}}]}}]}");
        });
        assertEquals("right",found);
        assertEquals(2,calls[0]);
    }

    @Test public void repeatedCursorAndMissingEntryCannotTurnIntoAnAdd() {
        int[] calls={0};
        try {
            PlaylistEntry.find("WL","wanted",cursor->{
                calls[0]++;
                String rows = "[{lockupViewModel:{contentId:'wanted',menu:{playlistEditEndpoint:{playlistId:'different',"
                        + "actions:[{action:'ACTION_REMOVE_VIDEO',setVideoId:'wrong'}]}}}},"
                        + "{continuationItemRenderer:{continuationCommand:{token:'cycle'}}}]";
                return json(cursor==null?"{playlistVideoListRenderer:{contents:"+rows+"}}":
                        "{appendContinuationItemsAction:{continuationItems:"+rows+"}}");
            });
            fail("Missing entry must stop the edit");
        }catch(IllegalStateException expected){
            assertEquals(2,calls[0]);
        }
    }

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
