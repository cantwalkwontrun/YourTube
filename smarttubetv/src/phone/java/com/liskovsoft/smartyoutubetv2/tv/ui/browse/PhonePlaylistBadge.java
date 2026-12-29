package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.text.TextUtils;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.playlistgroups.PlaylistCounts;

/** Playlist totals come from the library response, never the number of loaded rows. */
final class PhonePlaylistBadge {
    private PhonePlaylistBadge(){}

    static int icon(MediaItem item){
        String id=item.getPlaylistId(),browse=item.getChannelId(),title=item.getTitle();
        boolean missingId=TextUtils.isEmpty(id) && TextUtils.isEmpty(browse);
        if("WL".equals(id) || "VLWL".equals(browse) || missingId && "Watch later".equalsIgnoreCase(title))
            return R.drawable.yt_action_later;
        if("LL".equals(id) || browse!=null && browse.startsWith("VLLL") || missingId && "Liked videos".equalsIgnoreCase(title))
            return R.drawable.phone_watch_like;
        if(PlaylistCounts.podcast(item.getContentLabels()) || PlaylistCounts.podcast(item.getSecondTitle()) || PlaylistCounts.podcast(item.getBadgeText()))
            return R.drawable.phone_playlist_podcast;
        return R.drawable.yt_action_next;
    }

    static String count(MediaItem item){return PlaylistCounts.count(item);}
}
