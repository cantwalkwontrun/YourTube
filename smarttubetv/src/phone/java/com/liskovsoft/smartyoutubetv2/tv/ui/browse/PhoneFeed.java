package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.util.*;

/** One window of views per feed, with the remaining remote cursors held by its page. */
final class PhoneFeed {
    static final int SIZE=40;
    final ArrayDeque<MediaGroup> cursors=new ArrayDeque<>();
    private final Set<String> keys=new HashSet<>();
    int start;
    boolean extended;
    long fetchedAt;

    static String threshold(boolean onlyUnwatched,boolean hideWatched,int percent){
        if(onlyUnwatched)return "Count as watched \u00b7 any progress";
        if(!hideWatched)return "Count as watched \u00b7 off";
        return "Count as watched \u00b7 "+percent+"%";
    }
    void reset(){
        start=0;
        extended=false;
        cursors.clear();
        keys.clear();
    }
    void offer(MediaGroup group){
        if(group==null)return;
        String key=group.getNextPageKey();
        if(key!=null && !key.isEmpty() && keys.add(key))cursors.addLast(group);
    }
    void position(int count,int anchor){
        if(anchor>=0)start=anchor/SIZE*SIZE;
        start=Math.max(0,Math.min(start,Math.max(0,count-1)/SIZE*SIZE));
    }
    boolean more(int count){return start+SIZE<count || !cursors.isEmpty();}

    static List<MediaItem> playlists(ContentService api,MediaGroup group,String term){
        List<MediaItem> found=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        while(group!=null && !Thread.currentThread().isInterrupted()){
            if(group.getMediaItems()!=null)for(MediaItem item:group.getMediaItems()){
                if(item!=null && item.getTitle()!=null && item.getTitle().toLowerCase(Locale.ROOT).contains(term))found.add(item);
            }
            String key=group.getNextPageKey();
            if(key==null || key.isEmpty() || !seen.add(key))break;
            group=api.continueGroup(group);
            if(group==null)throw new IllegalStateException("Playlist page unavailable");
        }
        return found;
    }
}
