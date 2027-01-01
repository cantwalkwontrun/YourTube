package com.liskovsoft.youtubeapi.playlist.impl;

import com.liskovsoft.mediaserviceinterfaces.data.ItemGroup;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.youtubeapi.playlist.models.PlaylistInfoItem;
import com.liskovsoft.youtubeapi.playlist.models.PlaylistsResult;

import java.util.ArrayList;
import java.util.List;

/** Use getMembership for edits because isSelected also returns false for unknown membership. */
public class YouTubePlaylistInfo implements PlaylistInfo {
    private String mTitle;
    private String mPlaylistId;
    private Boolean mMembership;

    public static PlaylistInfo watchLaterEntry() {
        YouTubePlaylistInfo info = new YouTubePlaylistInfo();
        info.mTitle = "Watch Later";
        info.mPlaylistId = "WL";
        info.mMembership = true;
        return info;
    }

    public static List<PlaylistInfo> from(PlaylistsResult info) {
        if (info == null || info.getPlaylists() == null) {
            return null;
        }

        List<PlaylistInfo> result = new ArrayList<>();

        for (PlaylistInfoItem playlist : info.getPlaylists()) {
            result.add(from(playlist));
        }

        return result;
    }

    private static YouTubePlaylistInfo from(PlaylistInfoItem playlist) {
        YouTubePlaylistInfo info = new YouTubePlaylistInfo();

        info.mTitle = playlist.getTitle();
        info.mPlaylistId = playlist.getPlaylistId();
        info.mMembership = playlist.getMembership();

        return info;
    }

    public static YouTubePlaylistInfo from(ItemGroup itemGroup, boolean isSelected) {
        YouTubePlaylistInfo info = new YouTubePlaylistInfo();

        info.mTitle = itemGroup.getTitle();
        info.mPlaylistId = String.valueOf(itemGroup.getId());
        info.mMembership = isSelected;

        return info;
    }

    @Override
    public String getTitle() {
        return mTitle;
    }

    @Override
    public String getPlaylistId() {
        return mPlaylistId;
    }

    @Override
    public boolean isSelected() {
        return Boolean.TRUE.equals(mMembership);
    }

    @Override
    @androidx.annotation.Nullable
    public Boolean getMembership() {
        return mMembership;
    }

    @Override
    public int getSize() {
        return -1;
    }

    @Override
    public int getCurrentIndex() {
        return -1;
    }

    public void setSelected(boolean selected) {
        mMembership = selected;
    }
}
