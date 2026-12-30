package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import java.util.*;

/** One window of views per feed, with the remaining remote cursors held by its page. */
final class PhoneFeed {
    static final int SIZE=40;

    /** Keep the lazy duplicate index across continuation batches. Structural edits
     * outside append (including iterator removals after feedback) invalidate it. */
    static class Rows extends ArrayList<Video> {
        private Map<String,Integer> positions;
        private int indexedVersion;

        Integer position(String id){
            if(positions==null || indexedVersion!=modCount){
                positions=new HashMap<>();
                for(int i=0;i<size();i++)positions.put(get(i).videoId,i);
                indexedVersion=modCount;
            }
            return positions.get(id);
        }
        void append(Video video){
            boolean indexed=positions!=null && indexedVersion==modCount;
            add(video);
            if(indexed){
                positions.put(video.videoId,size()-1);
                indexedVersion=modCount;
            }
        }
        @Override public Video set(int index,Video video){
            Video old=super.set(index,video);
            // Same-ID replacements keep their position. A reorder via set does not.
            if(positions!=null && !Objects.equals(old.videoId,video.videoId))positions=null;
            return old;
        }
        @Override public void clear(){
            positions=null;
            super.clear();
        }
    }

    static final class Merge {
        private final Rows rows;
        private final Set<String> ids;
        private final FeedOptions options;
        private final int before;
        private final long now=System.currentTimeMillis();
        private Map<String,VideoStateService.State> history;
        boolean visibilityChanged;
        final SortedMap<Integer,Video> replaced=new TreeMap<>();

        Merge(Rows rows,Set<String> ids,FeedOptions options){
            this.rows=rows;
            this.ids=ids;
            this.options=options;
            before=rows.size();
        }
        Map<String,VideoStateService.State> history(){
            if(options!=null && history==null)history=options.progressSnapshot();
            return history;
        }
        void collect(MediaGroup group){
            if(group==null || group.getMediaItems()==null)return;
            for(MediaItem item:group.getMediaItems()){
                if(item==null || item.getVideoId()==null || item.getVideoId().isEmpty())continue;
                Video video=Video.from(item);
                if(!video.hasVideo())continue;
                video.homeShelfTitle=group.getTitle();
                add(video);
            }
        }
        void add(Video video){
            if(ids.add(video.videoId)){
                rows.append(video);
                return;
            }
            if(options==null || video.isUnplayable)return;
            Integer index=rows.position(video.videoId);
            if(index==null)return;
            // A hidden shelf can precede the same ID in ordinary recommendations.
            Video old=rows.get(index);
            if(old==video)return;
            boolean visible=!old.isUnplayable && options.accept(old,now,history());
            if(!old.isUnplayable){
                if(old.mergeFeedProgress(video) && visible && index<before && !options.accept(old,now,history())){
                    visibilityChanged=true;
                    replaced.remove(index);
                }
                if(visible)return;
                video.mergeFeedProgress(old);
            }
            if(options.accept(video,now,history())){
                rows.set(index,video);
                // New rows already belong to the append range.
                if(index<before)replaced.put(index,video);
            }
        }
    }

    // Keep just the requests intersecting the retained window across Home appends.
    static final class Branding implements Disposable {
        private boolean disposed;
        private final Map<Integer,Disposable> batches=new LinkedHashMap<>();
        void add(int first,int end,Disposable next){
            if(disposed){next.dispose();return;}
            Iterator<Map.Entry<Integer,Disposable>> it=batches.entrySet().iterator();
            while(it.hasNext()){
                Map.Entry<Integer,Disposable> batch=it.next();
                if(batch.getKey()<=first || batch.getKey()==end){
                    batch.getValue().dispose();
                    it.remove();
                }
            }
            batches.put(end,next);
        }
        @Override public void dispose(){
            for(Disposable batch:batches.values())batch.dispose();
            disposed=true;
            batches.clear();
        }
        @Override public boolean isDisposed(){return disposed;}
    }

    static int eagerEnd(int start,int anchor,boolean scrolled,boolean compact,int columns,int end){
        // A pixel-only restore needs the old height. Otherwise inflate just past the anchor.
        if(scrolled && anchor<start)return end;
        return Math.min(end,Math.max(start,anchor)+(compact?12:6*columns));
    }

    enum TitleSource {
        DEFAULT, ORIGINAL, COMMUNITY;

        static TitleSource choose(boolean original,boolean deArrow,boolean titles){
            if(deArrow && titles)return COMMUNITY;
            return original?ORIGINAL:DEFAULT;
        }

        void retain(Video card){
            if(this!=COMMUNITY)card.deArrowTitle=null;
            if(this!=ORIGINAL)card.unlocalizedTitle=null;
        }
    }

    // Snapshot the window before it can be trimmed. YouTube oEmbed accepts only
    // one ID per call, so limit concurrent lookups and reuse successful results.
    static Observable<Map.Entry<Video,String>> originalTitles(MediaItemService service,List<Video> window){
        Map<String,Video> pending=new LinkedHashMap<>();
        for(Video v:window){
            if(v.videoId!=null && !v.videoId.isEmpty() && v.unlocalizedTitle==null)
                pending.put(v.videoId,v);
        }
        return Observable.fromIterable(pending.entrySet())
            .flatMap(entry->Observable.defer(()->service.getUnlocalizedTitleObserve(entry.getKey()))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .filter(title->!title.trim().isEmpty())
                .<Map.Entry<Video,String>>map(title->new AbstractMap.SimpleImmutableEntry<>(entry.getValue(),title))
                .onErrorResumeNext(Observable.empty()),2);
    }

    final ArrayDeque<MediaGroup> cursors=new ArrayDeque<>();
    private final Set<String> keys=new HashSet<>();
    int start;
    boolean extended;
    boolean recoveredEmptyHome;

    // Keep one previous screenful of rows (at least a full page) when trimming.
    static int trimRows(int rendered,int columns){
        if(rendered<2*SIZE)return 0;
        // A 40-card page leaves one extra card on a 3-column grid.
        // Include those remainders as soon as they form a complete row.
        int width=Math.max(1,columns);
        return (rendered-SIZE)/width*width;
    }
    static boolean nearEnd(int bottom,int scrollY,int height){
        return height>0 && bottom>0 && bottom-scrollY<=2*height;
    }
    static int pageEnd(int start,int count){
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
        recoveredEmptyHome=false;
        cursors.clear();
        keys.clear();
    }
    void offer(MediaGroup group){
        if(group==null)return;
        String key=group.getNextPageKey();
        if(key!=null && !key.isEmpty() && keys.add(key))cursors.addLast(group);
    }
    // One pass per tap. A failed shelf must not trap later shelves or be discarded.
    boolean defer(MediaGroup failed,int remaining){
        if(failed==null || cursors.peekFirst()!=failed || cursors.size()<2)return false;
        cursors.addLast(cursors.removeFirst());
        return remaining>1;
    }
    static int stride(int columns){return columns>1 && columns<=SIZE?SIZE/columns*columns:SIZE;}
    void position(int count,int anchor){position(count,anchor,1);}
    void position(int count,int anchor,int columns){
        // Start on a complete grid row, matching trimRows on a three-column tablet.
        int stride=stride(columns);
        if(anchor>=0)start=anchor/stride*stride;
        start=Math.max(0,Math.min(start,Math.max(0,count-1)/stride*stride));
    }
    boolean more(int count){return start+SIZE<count || !cursors.isEmpty();}

    static Observable<List<MediaItem>> playlistResults(ContentService api,
            Observable<MediaGroup> source,String term){
        return source.observeOn(io.reactivex.schedulers.Schedulers.io()).map(group->playlists(api,group,term));
    }

    static List<MediaItem> playlists(ContentService api,MediaGroup group,String term){
        List<MediaItem> found=new ArrayList<>();
        Map<String,Integer> positions=new HashMap<>();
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
            // A repeated terminal page ends the list. Only actual fetch failures should trigger Retry.
            group=api.continueFeed(group);
        }
        return found;
    }
}
