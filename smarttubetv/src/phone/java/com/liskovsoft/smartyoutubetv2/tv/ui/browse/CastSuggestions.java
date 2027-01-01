package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.text.TextUtils;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.BlockedChannelData;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Keeps shelf order and applies the same eligibility rules to the fallback Next item. */
final class CastSuggestions {
    private CastSuggestions(){}

    static void append(List<Video> related,String currentId,MediaItemMetadata data,
                       BlockedChannelData blocked,boolean skipShorts){
        Set<String> seen=new HashSet<>();
        seen.add(currentId);
        List<MediaGroup> groups=data.getSuggestions();
        if(groups!=null)for(MediaGroup group:groups){
            if(group==null || (group.getType()!=MediaGroup.TYPE_SUGGESTIONS
                    && group.getType()!=MediaGroup.TYPE_RECOMMENDED))continue;
            List<MediaItem> items=group.getMediaItems();
            if(items==null)continue;
            for(MediaItem item:items)addRelated(item,seen,blocked,skipShorts,related);
        }
        if(related.isEmpty())addRelated(data.getNextVideo(),seen,blocked,skipShorts,related);
    }

    private static void addRelated(MediaItem item,Set<String> seen,BlockedChannelData blocked,
                                   boolean skipShorts,List<Video> related){
        // A compact Next card may lack the shelf's Shorts or blocked channel metadata.
        if(item==null || TextUtils.isEmpty(item.getVideoId())
                || TextUtils.isEmpty(item.getTitle()) || !TextUtils.isEmpty(item.getPlaylistId())
                || (item.getType()!=MediaItem.TYPE_VIDEO && item.getType()!=MediaItem.TYPE_MUSIC)
                || !seen.add(item.getVideoId())
                || item.isUpcoming() || item.isShorts() && skipShorts)return;
        Video next=Video.from(item);
        if(blocked.containsChannel(next.channelId,next.getAuthor()))return;
        related.add(next);
    }
}
