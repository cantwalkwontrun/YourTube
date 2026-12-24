package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.View;
import android.widget.LinearLayout;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** One browsing session. No activity, view or account history is persisted. */
final class PhonePages {
    static final int PLAYLIST_RESULTS=9, UPLOADS=10;

    static final class Position {
        final int y,offset;
        final String id;
        Position(int y,String id,int offset){this.y=y;this.id=id;this.offset=offset;}

        static Position capture(LinearLayout feed,int y){
            for(int i=0;i<feed.getChildCount();i++){
                View row=feed.getChildAt(i);
                if(row.getBottom()>y){
                    if(row.getTag() instanceof String)
                        return new Position(y,(String)row.getTag(),y-row.getTop());
                    break;
                }
            }
            return new Position(y,null,0);
        }
        int resolve(LinearLayout feed){
            if(id!=null)for(int i=0;i<feed.getChildCount();i++){
                View row=feed.getChildAt(i);
                if(id.equals(row.getTag()))return row.getTop()+Math.min(offset,Math.max(0,row.getHeight()-1));
            }
            return y;
        }
    }

    static final class Page {
        final int number;
        final String query;
        final List<Video> items=new ArrayList<>();
        Position position;
        MediaGroup historyCursor;
        private boolean olderHistoryLoaded;
        int channelOffset;
        PhoneChannelHeader.Data channel;
        MediaItem playlist;

        void historyLoaded(MediaGroup from,MediaGroup next){
            // The last batch has no next cursor, even if older rows are on screen.
            olderHistoryLoaded=from!=null;
            historyCursor=next;
            searched=true;
        }

        boolean shouldRefreshHistory(boolean explicit){
            return number==3 && searched && (explicit || !olderHistoryLoaded);
        }

        String channelSourceId(){
            // Keep the original query as the navigation key after resolving the uploader.
            return query.startsWith("video:") && channel!=null && channel.id!=null && channel.id.startsWith("UC")
                    ?channel.id:query;
        }

        boolean samePlaylist(MediaItem selection){
            // Retry and appearance changes reuse the page without a new selection.
            if(selection==null || selection==playlist)return true;
            String id=selection.getPlaylistId();
            return playlist!=null && id!=null && !id.isEmpty() && id.equals(playlist.getPlaylistId());
        }

        final PhoneFeed feed=new PhoneFeed();
        long subscriptionRevision = -1;
        void refreshSubscriptions(long revision) {
            if (subscriptionRevision == revision) return;
            subscriptionRevision = revision;
            items.clear();
            feed.reset();
            feed.fetchedAt = 0;
            position = null;
            channelOffset = 0;
        }
        boolean searched;
        Page(int number,String query){this.number=number;this.query=query;}
        boolean tab(){return PhoneTabs.ALL.contains(number) && query.isEmpty();}
    }

    private final Page[] tabs=new Page[PhoneTabs.TRENDING+1];
    private final ArrayDeque<Page> parents=new ArrayDeque<>();
    Page current;

    void invalidateHome(){
        Page home=tabs[0];
        if(home!=null){home.items.clear();home.feed.reset();home.position=null;}
    }

    Page visit(int number,String query){return visit(number,query,null);}
    Page visit(int number,String query,MediaItem playlist){
        Page next=new Page(number,query);
        next.playlist=playlist;
        if(next.tab()){
            parents.clear();
            if(tabs[number]==null)tabs[number]=next;
            return current=tabs[number];
        }
        if(current!=null){
            if(current.number==number && current.query.equals(query) && current.samePlaylist(playlist))return current;
            // Refining an inline search should keep Back one step from the original feed.
            if(current.number==number && (number==HistorySearch.PAGE || number==PLAYLIST_RESULTS ||
                    (number==0 && !current.query.isEmpty())))return current=next;
            // Bound nested channel/search history while keeping the originating tab.
            if(parents.size()>=12){
                Page origin=parents.removeLast();
                parents.removeLast();
                parents.addLast(origin);
            }
            parents.push(current);
        }
        return current=next;
    }
    List<Video> homeItems(){return tabs[0]==null?java.util.Collections.emptyList():tabs[0].items;}
    boolean hasParent(){return !parents.isEmpty();}
    Page back(int fallback){return parents.isEmpty()?visit(fallback,""): (current=parents.pop());}
}
