package com.liskovsoft.youtubeapi.playlist;

import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.youtubeapi.actions.models.ActionResult;
import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo;
import com.liskovsoft.youtubeapi.playlist.models.PlaylistsResult;
import com.liskovsoft.youtubeapi.playlist.models.PlaylistInfoItem;
import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import okhttp3.ResponseBody;

import java.util.List;
import java.util.Map;

import retrofit2.Call;

public class PlaylistService {
    private final PlaylistApi mPlaylistManager;

    public PlaylistService() {
        this(RetrofitHelper.create(PlaylistApi.class));
    }

    PlaylistService(PlaylistApi api) {
        mPlaylistManager = api;
    }

    public List<PlaylistInfo> getPlaylistsInfo(String videoId) {
        Call<PlaylistsResult> wrapper =
                mPlaylistManager.getPlaylistsInfo(PlaylistApiHelper.getPlaylistsInfoQuery(videoId));

        return YouTubePlaylistInfo.from(RetrofitHelper.get(wrapper));
    }

    boolean containsForAccount(Map<String, String> headers, String playlistId, String videoId) {
        Call<PlaylistsResult> call = mPlaylistManager.playlistsForAccount(headers, PlaylistApiHelper.getPlaylistsInfoQuery(videoId));
        PlaylistsResult result = RetrofitHelper.get(call, false);
        if (result != null && result.getPlaylists() != null) {
            for (PlaylistInfoItem item : result.getPlaylists()) {
                if (item != null && playlistId.equals(item.getPlaylistId())) {
                    Boolean membership = item.getMembership();
                    if (membership != null) return membership;
                }
            }
        }
        throw new IllegalStateException("Could not verify playlist membership");
    }

    JsonObject page(Map<String, String> headers, String playlistId, String continuation) {
        Call<ResponseBody> call = mPlaylistManager.playlistPage(headers, PlaylistApiHelper.playlistPage(playlistId, continuation));
        try (ResponseBody body = RetrofitHelper.get(call, false)) {
            return body == null ? null : new Gson().fromJson(body.charStream(), JsonObject.class);
        }
    }

    // Readback cannot prove a move or an edit that stopped before dispatch.
    public static class PlacementFailed extends IllegalStateException {
        PlacementFailed(String message, RuntimeException cause) { super(message, cause); }
    }

    public static final class MoveFailed extends PlacementFailed {
        public MoveFailed(RuntimeException cause) { super("Could not move the playlist entry", cause); }
    }

    String findEntryId(Map<String, String> headers, String playlistId, String videoId, Runnable checkAccount) {
        return PlaylistEntry.find(playlistId, videoId, continuation -> {
            checkAccount.run();
            return page(headers, playlistId, continuation);
        });
    }

    ActionResult moveForAccount(Map<String, String> headers, String playlistId, String videoId, Runnable checkAccount) {
        try {
            String entry = findEntryId(headers, playlistId, videoId, checkAccount);
            checkAccount.run();
            return editForAccount(headers, PostDataHelper.createQueryWeb(PlaylistApiHelper.appendAction(playlistId, videoId, entry)));
        } catch (RuntimeException error) {
            throw new MoveFailed(error);
        }
    }

    ActionResult editForAccount(Map<String, String> headers, String query) {
        Call<ActionResult> call = mPlaylistManager.editForAccount(headers, query);
        com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper.addAuthSkip(call.request());
        return ActionResult.confirmed(RetrofitHelper.requireMutation(call));
    }

    public void addToPlaylist(String playlistId, String videoId) {
        Call<ActionResult> wrapper =
                mPlaylistManager.editPlaylist(PlaylistApiHelper.getAddToPlaylistQuery(playlistId, videoId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void removeFromPlaylist(String playlistId, String videoId) {
        Call<ActionResult> wrapper =
                mPlaylistManager.editPlaylist(PlaylistApiHelper.getRemoveFromPlaylistsQuery(playlistId, videoId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void renamePlaylist(String playlistId, String newName) {
        Call<ActionResult> wrapper =
                mPlaylistManager.editPlaylist(PlaylistApiHelper.getRenamePlaylistsQuery(playlistId, newName));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void setPlaylistOrder(String playlistId, int playlistOrder) {
        Call<ActionResult> wrapper =
                mPlaylistManager.editPlaylist(PlaylistApiHelper.getPlaylistOrderQuery(playlistId, playlistOrder));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void savePlaylist(String playlistId) {
        Call<ActionResult> wrapper =
                mPlaylistManager.saveForeignPlaylist(PlaylistApiHelper.getSaveRemoveForeignPlaylistQuery(playlistId));

        ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper));
    }

    public void removePlaylist(String playlistId) {
        if (playlistId.length() < 5) {
            throw new IllegalStateException("Built-in playlists cannot be removed");
        }

        // An unsave failure never proves ownership or authorises deletion.
        removeForeignPlaylist(playlistId);
    }

    void removeForeignPlaylist(String playlistId) {
        Call<ActionResult> removeWrapper =
                mPlaylistManager.removeForeignPlaylist(PlaylistApiHelper.getSaveRemoveForeignPlaylistQuery(playlistId));
        ActionResult.confirmed(RetrofitHelper.requireMutation(removeWrapper));
    }

    public String createPlaylist(String playlistName, String videoId) {
        Call<ActionResult> wrapper =
                mPlaylistManager.createPlaylist(PlaylistApiHelper.getCreatePlaylistQuery(playlistName, videoId));

        return ActionResult.confirmed(RetrofitHelper.requireMutation(wrapper)).getPlaylistId();
    }
}
