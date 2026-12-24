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

    // Keep one previous screenful of rows (at least a full page) when trimming.
    static int trimHome(int rendered,int columns){
        return rendered<2*SIZE?0:SIZE/columns*columns;
    }
    static boolean nearEnd(int bottom,int scrollY,int height){
        return height>0 && bottom>0 && bottom-scrollY<=height+height/2;
    }
    static int homeEnd(int start,int count){
        return Math.min(start+SIZE,count);
    }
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

    static io.reactivex.Observable<List<MediaItem>> playlistResults(ContentService api,
            io.reactivex.Observable<MediaGroup> source,String term){
        return source.observeOn(io.reactivex.schedulers.Schedulers.io()).map(group->playlists(api,group,term));
    }

    static List<MediaItem> playlists(ContentService api,MediaGroup group,String term){
        List<MediaItem> found=new ArrayList<>();
        java.util.Map<String,Integer> positions=new java.util.HashMap<>();
        Set<String> seen=new HashSet<>();
        while(group!=null && !Thread.currentThread().isInterrupted()){
            if(group.getMediaItems()!=null)for(MediaItem item:group.getMediaItems()){
                if(item!=null && item.getTitle()!=null && item.getTitle().toLowerCase(Locale.ROOT).contains(term)){
                    String id=item.getPlaylistId();
                    if(id==null || id.isEmpty())found.add(item);
                    else if(positions.containsKey(id))found.set(positions.get(id),item);
                    else {positions.put(id,found.size());found.add(item);}
                }
            }
            String key=group.getNextPageKey();
            if(key==null || key.isEmpty() || !seen.add(key))break;
            group=api.continueGroup(group);
            if(group==null)throw new IllegalStateException("Playlist page unavailable");
        }
        return found;
    }
}
