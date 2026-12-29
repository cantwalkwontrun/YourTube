package com.liskovsoft.youtubeapi.playlist;

import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;

public class PlaylistApiHelper {
    static String title(String value) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("Enter a playlist name");
        return new com.google.gson.JsonPrimitive(value).toString();
    }

    private static final String PLAYLISTS_INFO_QUERY = "\"videoIds\":[\"%s\"]";
    private static final String PLAYLIST_ORDER_QUERY = "\"playlistId\":\"%s\"," +
            "\"actions\":[{\"playlistVideoOrder\":\"%s\",\"action\":\"ACTION_SET_PLAYLIST_VIDEO_ORDER\"}]";
    private static final String REMOVE_FROM_PLAYLISTS_QUERY = "\"playlistId\":\"%s\"," +
            "\"actions\":[{\"removedVideoId\":\"%s\",\"action\":\"ACTION_REMOVE_VIDEO_BY_VIDEO_ID\"}]";
    private static final String RENAME_PLAYLISTS_QUERY = "\"playlistId\":\"%s\"," +
            "\"actions\":[{\"playlistName\":%s,\"action\":\"ACTION_SET_PLAYLIST_NAME\"}]";
    private static final String SAVE_REMOVE_PLAYLIST_QUERY = "\"target\":{\"playlistId\":\"%s\"}";
    private static final String CREATE_PLAYLIST_QUERY = "\"title\":%s";
    private static final String CREATE_PLAYLIST_AND_ADD_QUERY = "\"title\":%s,\"privacyStatus\":\"PRIVATE\",\"videoIds\":[\"%s\"]";

    public static String getPlaylistsInfoQuery(String videoId) {
        String queryTemplate = String.format(PLAYLISTS_INFO_QUERY, videoId);
        return PostDataHelper.createQueryTV(queryTemplate);
    }

    public static String getAddToPlaylistQuery(String playlistId, String videoId) {
        return PostDataHelper.createQueryTV(appendAction(playlistId, videoId, null));
    }

    // No successor means the end. Keep the original entry and avoid a delete/add gap.
    static String appendAction(String playlistId, String videoId, String setVideoId) {
        com.google.gson.JsonObject action = new com.google.gson.JsonObject();
        if (setVideoId == null) {
            action.addProperty("action", "ACTION_ADD_VIDEO");
            action.addProperty("addedVideoId", videoId);
            action.addProperty("dedupeOption", "DEDUPE_OPTION_SKIP");
        } else {
            action.addProperty("action", "ACTION_MOVE_VIDEO_BEFORE");
            action.addProperty("setVideoId", setVideoId);
        }
        return "\"playlistId\":" + new com.google.gson.JsonPrimitive(playlistId) + ",\"actions\":[" + action + "]";
    }

    static String playlistPage(String playlistId, String continuation) {
        return PostDataHelper.createQueryWeb(continuation == null
                ? "\"browseId\":" + new com.google.gson.JsonPrimitive("VL" + playlistId)
                : "\"continuation\":" + new com.google.gson.JsonPrimitive(continuation));
    }

    public static String getRemoveFromPlaylistsQuery(String playlistId, String videoId) {
        String queryTemplate = String.format(REMOVE_FROM_PLAYLISTS_QUERY, playlistId, videoId);
        return PostDataHelper.createQueryTV(queryTemplate);
    }

    public static String getRenamePlaylistsQuery(String playlistId, String newName) {
        String queryTemplate = String.format(RENAME_PLAYLISTS_QUERY, playlistId, title(newName));
        return PostDataHelper.createQueryTV(queryTemplate);
    }

    public static String getPlaylistOrderQuery(String playlistId, int playlistOrder) {
        String queryTemplate = String.format(PLAYLIST_ORDER_QUERY, playlistId, playlistOrder);
        return PostDataHelper.createQueryTV(queryTemplate);
    }

    public static String getSaveRemoveForeignPlaylistQuery(String playlistId) {
        String queryTemplate = String.format(SAVE_REMOVE_PLAYLIST_QUERY, playlistId);
        return PostDataHelper.createQueryTV(queryTemplate);
    }

    public static String getCreatePlaylistQuery(String playlistName, String videoId) {
        String queryTemplate = videoId == null ?
                String.format(CREATE_PLAYLIST_QUERY, title(playlistName)) : String.format(CREATE_PLAYLIST_AND_ADD_QUERY, title(playlistName), videoId);
        return PostDataHelper.createQueryWeb(queryTemplate);
    }
}
