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
        int profileHistoryX=-1,profileListsX=-1;
        int profileHistoryHeight,profileListsHeight;
        PhoneChannelHeader.Data channel;
        MediaItem playlist;
        String playlistTitle;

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

    void removeHistoryItem(String videoId){
        removeHistoryItem(tabs[3],videoId);
        removeHistoryItem(current,videoId);
        for(Page parent:parents)removeHistoryItem(parent,videoId);
    }
    private static void removeHistoryItem(Page page,String videoId){
        if(page==null || (page.number!=3 && page.number!=HistorySearch.PAGE))return;
        for(int i=page.items.size()-1;i>=0;i--){
            if(videoId.equals(page.items.get(i).videoId))page.items.remove(i);
        }
    }
    void invalidateHome(){
        Page home=tabs[0];
        if(home!=null){home.items.clear();home.feed.reset();home.position=null;}
    }

    Page visit(int number,String query){return visit(number,query,null,null);}
    Page fromProfile(int number){
        return visit(number,"",null,null,true);
    }
    Page visit(int number,String query,MediaItem playlist,PhoneTabs navigation){
        return visit(number,query,playlist,navigation,false);
    }
    private Page visit(int number,String query,MediaItem playlist,PhoneTabs navigation,boolean fromProfile){
        Page next=new Page(number,query);
        next.playlist=playlist;
        if(next.tab()){
            if(tabs[number]==null)tabs[number]=next;
            next=tabs[number];
            // Shortcuts to hidden tabs share the cache but keep their origin on Back.
            if(!fromProfile && (navigation==null || navigation.index(number)>=0)){
                parents.clear();
                return current=next;
            }
            // A shortcut can reopen a hidden tab from several levels below it.
            if(parents.contains(next)){
                while(parents.peek()!=next)parents.pop();
                return current=parents.pop();
            }
        }
        if(current!=null){
            // Explicit History submissions rescan recent watches. Back restores the existing page.
            if(number!=HistorySearch.PAGE && current.number==number && current.query.equals(query)
                    && current.samePlaylist(playlist))return current;
            Page previous=parents.peek();
            // Clearing the Playlist tab's filter shows the same list as the tab itself.
            if(number==PLAYLIST_RESULTS && query.isEmpty() && tabs[2]!=null){
                if(current==tabs[2])return current;
                if(current.number==PLAYLIST_RESULTS && previous==tabs[2])return current=parents.pop();
            }
            // Toggling the same search back to its previous scope restores those results.
            if(!query.isEmpty() && !current.query.isEmpty() &&
                    (number==0 && current.number==PLAYLIST_RESULTS || number==PLAYLIST_RESULTS && current.number==0)){
                if(previous!=null && previous.number==number && query.equals(previous.query))return current=parents.pop();
            }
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
