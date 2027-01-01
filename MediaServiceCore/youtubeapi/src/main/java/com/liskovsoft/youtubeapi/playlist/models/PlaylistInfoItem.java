package com.liskovsoft.youtubeapi.playlist.models;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

/** Only ALL and NONE establish membership in a save picker response. */
public class PlaylistInfoItem {
    private static final String CONTAINS_SELECTED_NONE = "NONE";
    private static final String CONTAINS_SELECTED_ALL = "ALL";

    @JsonPath("$.playlistId")
    private String mPlaylistId;

    @JsonPath("$.title.simpleText")
    private String mTitle;

    @JsonPath("$.containsSelectedVideos")
    private String mContainsSelected;

    public String getPlaylistId() {
        return mPlaylistId;
    }

    public String getTitle() {
        return mTitle;
    }

    public String getContainsSelected() {
        return mContainsSelected;
    }

    public boolean isSelected() {
        return Boolean.TRUE.equals(getMembership());
    }

    @androidx.annotation.Nullable
    public Boolean getMembership() {
        if (CONTAINS_SELECTED_ALL.equals(mContainsSelected)) return true;
        if (CONTAINS_SELECTED_NONE.equals(mContainsSelected)) return false;
        return null;
    }
}
