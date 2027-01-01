package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.util.*;

/** Scans bounded history pages and returns the next cursor alongside matching rows. */
final class HistorySearch {
    static final int PAGE=8;
    final List<MediaItem> results=new ArrayList<>();
    MediaGroup cursor;
    static boolean matches(String title,String creator,String query){
        String record=((title==null?"":title)+" "+(creator==null?"":creator)).toLowerCase(Locale.ROOT);
        for(String word:query.trim().toLowerCase(Locale.ROOT).split("\\s+"))
            if(!record.contains(word))return false;
        return true;
    }
    static HistorySearch read(ContentService api,MediaGroup cursor,String query){
        HistorySearch batch=new HistorySearch();
        Set<String> visited=new HashSet<>();
        for(int i=0;i<3 && !Thread.currentThread().isInterrupted();i++){
            MediaGroup group=cursor==null?api.getHistory():api.continueGroup(cursor);
            if(group==null)throw new IllegalStateException("History unavailable");
            batch.collect(group,query);
            String next=group.getNextPageKey();
            if(next==null || next.isEmpty() || !visited.add(next) || cursor!=null && next.equals(cursor.getNextPageKey())){
                batch.cursor=null;
                break;
            }
            batch.cursor=cursor=group;
            if(!batch.results.isEmpty())break;
        }
        return batch;
    }
    private void collect(MediaGroup group,String query){
        if(group.getMediaItems()!=null)for(MediaItem item:group.getMediaItems()){
            if(item!=null && item.getVideoId()!=null && (query.isEmpty() || matches(item.getTitle(),item.getAuthor(),query)))
                results.add(item);
        }
    }
}
