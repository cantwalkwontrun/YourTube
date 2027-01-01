package com.liskovsoft.youtubeapi.playlist.models;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

import java.util.List;

/** Contains the available playlist destinations for the queried video. */
public class PlaylistsResult {
    @JsonPath("$.contents[0].addToPlaylistRenderer.playlists[*].playlistAddToOptionRenderer")
    private List<PlaylistInfoItem> mPlaylists;

    public List<PlaylistInfoItem> getPlaylists() {
        return mPlaylists;
    }
}
