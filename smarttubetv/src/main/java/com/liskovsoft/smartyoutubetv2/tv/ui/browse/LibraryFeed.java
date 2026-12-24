package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import java.util.*;

/** Library groups replay their accumulated items on pagination. Preserve each
 * occurrence and non-video entries rather than using a Home video-ID map. */
final class LibraryFeed {
    private final List<VideoGroup> order=new ArrayList<>();
    private final Map<VideoGroup,List<Video>> rows=new IdentityHashMap<>();
    private final Set<String> removed=new HashSet<>(), removedAuthors=new HashSet<>();
    private final Set<String> removedChannels=new HashSet<>(), removedPlaylists=new HashSet<>();
    void clear() {
        removedChannels.clear(); removedPlaylists.clear();
        rows.clear(); order.clear(); removed.clear(); removedAuthors.clear();
    }
    void update(VideoGroup group,boolean twoColumns) {
        int action=group.getAction();
        if (action==VideoGroup.ACTION_REPLACE) {
            if (twoColumns && group.getPosition()==1) {
                for (Iterator<VideoGroup> it=order.iterator();it.hasNext();) {
                    VideoGroup old=it.next();
                    if (old.getPosition()==1) { rows.remove(old);it.remove(); }
                }
            } else clear();
        }
        if (action==VideoGroup.ACTION_REMOVE || action==VideoGroup.ACTION_REMOVE_AUTHOR || action==VideoGroup.ACTION_SYNC) {
            for (Video item:group.getVideos()) {
                if (item==null) continue;
                if (action==VideoGroup.ACTION_REMOVE_AUTHOR && item.channelId!=null) removedAuthors.add(item.channelId);
                if (action==VideoGroup.ACTION_REMOVE) {
                    if (playlistRow(item)) removedPlaylists.add(item.playlistId);
                    else if (item.hasVideo()) removed.add(item.videoId);
                    else if (item.isChannel()) removedChannels.add(item.channelId);
                }
                if (action==VideoGroup.ACTION_SYNC) for (List<Video> list:rows.values()) {
                    for (int i=0;i<list.size();i++) {
                        Video old=list.get(i);
                        if (old==item || item.videoId!=null && item.videoId.equals(old.videoId) && old.getGroup()==item.getGroup())
                            list.set(i,item);
                    }
                }
            }
            return;
        }
        if (!rows.containsKey(group)) order.add(action==VideoGroup.ACTION_PREPEND?0:order.size(),group);
        List<Video> items=new ArrayList<>();
        for (Video v:group.getVideos()) if (v!=null && !v.isContinuation()) items.add(v);
        rows.put(group,items);
    }
    private static boolean playlistRow(Video v) {
        return v.hasPlaylist() && (!v.hasVideo() ||
                v.itemType==com.liskovsoft.mediaserviceinterfaces.data.MediaItem.TYPE_PLAYLIST);
    }
    void copyInto(List<Video> target) {
        for (VideoGroup group:order) for (Video v:rows.get(group)) {
            if (removedAuthors.contains(v.channelId)) continue;
            if (v.isChannel() && removedChannels.contains(v.channelId)) continue;
            if (playlistRow(v) ? removedPlaylists.contains(v.playlistId) : removed.contains(v.videoId)) continue;
            target.add(v);
        }
    }
}
