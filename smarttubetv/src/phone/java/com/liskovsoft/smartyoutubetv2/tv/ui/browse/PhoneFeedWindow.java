package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.Gravity;
import android.view.View;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ConnectionFailure;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static android.view.View.VISIBLE;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Windowed rendering, pagination, scroll restoration and artwork scheduling. */
final class PhoneFeedWindow {
    private final PhoneScreen rootScreen;

    PhoneFeedWindow(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    private boolean compactCards;
    void verifyHomeCard(Video video,String channel,ChannelPicture avatar){
        if(!homeFeed())return;
        PhonePages.Page source=rootScreen.pages.current;
        rootScreen.options.verifyHomeCard(video,channel,avatar,()->{
            if(!homeFeed() || rootScreen.pages.current!=source || !rootScreen.isAttachedToWindow())return;
            rootScreen.removeCallbacks(rootScreen.feedLoader.refilterHome);
            rootScreen.postOnAnimation(rootScreen.feedLoader.refilterHome);
        });
    }
    boolean visibleInWindow(Video video,long now,Map<String,VideoStateService.State> history){
        return rootScreen.page!=0 || !rootScreen.query.isEmpty() || ((rootScreen.playback==null || !video.videoId.equals(rootScreen.discussionUi.watchId)) && rootScreen.options.accept(video,now,history));
    }
    private String anchorId(PhonePages.Position saved,long now,Map<String,VideoStateService.State> history){
        if(saved==null || saved.id==null)return null;
        if(!homeFeed() || rootScreen.visibleFeed.isEmpty())return saved.id;
        PhoneFeed.Rows rows=rootScreen.videos;
        Integer original=rows.position(saved.id);
        if(original==null || visibleInWindow(rows.get(original),now,history))return saved.id;
        // Newly eligible duplicates are appended on screen but retain their original shelf slot.
        // Follow the displayed order, checking each card against its latest data.
        boolean after=false;
        int last=original;
        for(Video shown:rootScreen.visibleFeed){
            Integer index=rows.position(shown.videoId);
            if(index!=null){
                last=Math.max(last,index);
                if(after && visibleInWindow(rows.get(index),now,history))return shown.videoId;
            }
            if(saved.id.equals(shown.videoId))after=true;
        }
        // At the displayed tail, prefer an incoming card before falling back to the last survivor.
        return after?rows.get(Math.min(last+1,rows.size()-1)).videoId:saved.id;
    }
    void renderWindow(){renderWindow(false);}
    private void renderWindow(boolean continuing){
        rootScreen.resizeAnchor=null;
        rootScreen.branding.dispose();
        rootScreen.branding=new PhoneFeed.Branding();
        long now=System.currentTimeMillis();
        Map<String,VideoStateService.State> history=rootScreen.page==0 && rootScreen.query.isEmpty()?rootScreen.options.progressSnapshot():null;
        PhonePages.Position saved=rootScreen.restore;
        String target=anchorId(saved,now,history);
        resetCards();
        rootScreen.first=true;
        rootScreen.feed.removeAllViews();
        int anchor=-1;
        for(Video video:rootScreen.videos){
            // Record the slot even when updated watch progress filters out this card.
            if(target!=null && target.equals(video.videoId))anchor=rootScreen.visibleFeed.size();
            if(visibleInWindow(video,now,history))rootScreen.visibleFeed.add(video);
        }
        if(anchor>=0 && !rootScreen.visibleFeed.isEmpty()){
            // Keep the next surviving card at the saved offset, or the last one at the end.
            anchor=Math.min(anchor,rootScreen.visibleFeed.size()-1);
            String id=rootScreen.visibleFeed.get(anchor).videoId;
            if(!saved.id.equals(id))rootScreen.restore=new PhonePages.Position(saved.y,id,saved.offset);
        }
        PhoneFeed window=rootScreen.pages.current.feed;
        int columns=rootScreen.playback==null?rootScreen.feed.columnsForWidth(rootScreen.feed.getWidth()):1;
        // Scrolling feeds trim complete grid rows so the columns stay aligned.
        window.position(rootScreen.visibleFeed.size(),anchor,scrollingFeed()?columns:1);
        if(rootScreen.visibleFeed.isEmpty()){
            if(continuing || playlistFeed() && !window.cursors.isEmpty()){
                rootScreen.restore=null;
                rootScreen.feed.setGravity(Gravity.TOP);
            }else rootScreen.feedLoader.empty();
        }
        else{
            rootScreen.first=false;
            rootScreen.feed.setGravity(Gravity.TOP);
            compactCards=rootScreen.playback!=null && !rootScreen.remotePlayer || rootScreen.flag("compact") || rootScreen.page!=0 || !rootScreen.query.isEmpty();
            if(window.start>0 && !playlistFeed())rootScreen.button(rootScreen.feed,"Previous videos",()->moveWindow(-1));
            // The saved row needs content below it before ScrollView clamps its offset.
            int origin=scrollingFeed()?Math.max(window.start,anchor):window.start;
            rootScreen.renderedEnd=PhoneFeed.pageEnd(origin,rootScreen.visibleFeed.size());
            int eagerEnd=PhoneFeed.eagerEnd(window.start,anchor,rootScreen.restore!=null && rootScreen.restore.y>0,compactCards,columns,rootScreen.renderedEnd);
            for(int i=window.start;i<rootScreen.renderedEnd;i++){
                Video v=rootScreen.visibleFeed.get(i);
                if(i<eagerEnd)rootScreen.feedCards.card(v,compactCards);
                else{
                    rootScreen.feedCards.renderers.put(v.videoId,null);
                    rootScreen.pendingCards.addLast(v);
                }
            }
            rootScreen.feedLoader.brand(window.start);
        }
        addFooter();
    }
    boolean retryFeedEnd;
    boolean homeFeed(){
        return rootScreen.playback==null && rootScreen.page==0 && rootScreen.query.isEmpty() && rootScreen.pages.current!=null;
    }
    boolean playlistFeed(){
        return rootScreen.playback==null && rootScreen.page==6 && rootScreen.pages.current!=null && rootScreen.pages.current.number==6 && !rootScreen.chatOpen;
    }
    boolean scrollingFeed(){return homeFeed() || playlistFeed();}
    private final Runnable checkFeedEnd=this::checkFeedEnd;
    @androidx.annotation.VisibleForTesting
    boolean needsNextPage(){
        if(!scrollingFeed() || rootScreen.footer!=null || !rootScreen.pendingCards.isEmpty())return false;
        if(playlistFeed()){
            // Continue through rows already fetched even if the connection drops.
            if(rootScreen.renderedEnd>=rootScreen.visibleFeed.size() && (rootScreen.waitingForNetwork || rootScreen.pages.current.feed.cursors.isEmpty()))return false;
            if(rootScreen.first)return true;
        }else if(rootScreen.waitingForNetwork || retryFeedEnd)return false;
        // A filtered first page has no cards to scroll past, but its shelves can still advance.
        if(rootScreen.first)return !rootScreen.videos.isEmpty() && !rootScreen.pages.current.feed.cursors.isEmpty();
        return PhoneFeed.nearEnd(rootScreen.feed.getBottom(),rootScreen.scroll.getScrollY(),rootScreen.scroll.getHeight());
    }
    private void checkFeedEnd(){
        if(!needsNextPage() || !rootScreen.isShown() || rootScreen.searchPanel.getVisibility()==VISIBLE || rootScreen.expanded || rootScreen.restore!=null)return;
        extendFeed();
    }
    void extendFeed(){
        if(!scrollingFeed() || !rootScreen.owner.equals(rootScreen.sessionOwner()) || rootScreen.loading!=null && !rootScreen.loading.isDisposed())return;
        if(rootScreen.footer!=null){rootScreen.feed.removeView(rootScreen.footer);rootScreen.footer=null;}
        if(retryFeedEnd || rootScreen.scroll.getScrollY()>0)rootScreen.pages.current.feed.recoveredEmptyHome=false;
        retryFeedEnd=false;
        if(rootScreen.renderedEnd<rootScreen.visibleFeed.size()){
            appendCards();
            return;
        }
        if(playlistFeed() && rootScreen.pages.current.feed.cursors.isEmpty())return;
        if(PhoneOffline.disconnected(rootScreen.host)){
            feedEndRetry();
            rootScreen.feedLoader.connectionProblem(true);
            return;
        }
        rootScreen.feedLoader.clearConnectionProblem();
        rootScreen.footer=rootScreen.feedLoader.listLoader();
        rootScreen.feed.addView(rootScreen.footer,-1,rootScreen.dp(48));
        loadFeedEnd(rootScreen.pages.current,3,rootScreen.footer);
    }
    private void loadFeedEnd(PhonePages.Page destination,int remaining,View indicator){
        PhoneFeed window=destination.feed;
        MediaGroup cursor=remaining>0?window.cursors.peekFirst():null;
        boolean playlist=destination.number==6;
        // Only Home is allowed to request fresh recommendations after its last cursor.
        if(playlist && cursor==null){
            if(!window.cursors.isEmpty())feedEndRetry();
            else{
                rootScreen.feed.removeView(indicator);
                rootScreen.footer=null;
                if(rootScreen.first)rootScreen.feed.addView(rootScreen.label("No videos in this playlist",15,INK));
            }
            return;
        }
        com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
        // A shelf may return only duplicates. Bound the work before asking for fresh Home rows.
        Observable<List<MediaGroup>> source=cursor!=null?
                Observable.fromCallable(()->Collections.singletonList(api.continueFeed(cursor))):
                HomeRefresh.request(api,false,rootScreen.ids,rootScreen.options,null).map(batch->batch.groups);
        rootScreen.loading=source.subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(groups->{
                if(destination!=rootScreen.pages.current || rootScreen.footer!=indicator || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                if(cursor!=null)window.cursors.removeFirst();
                long now=System.currentTimeMillis();
                int before=rootScreen.videos.size();
                PhoneFeed.Merge incoming=rootScreen.feedLoader.merge(rootScreen.videos,rootScreen.ids);
                for(MediaGroup group:groups){
                    window.offer(group);
                    incoming.collect(group);
                }
                if(incoming.visibilityChanged){
                    if(rootScreen.scroll.getScrollY()>0 && rootScreen.restore==null)rootScreen.restore=rootScreen.navigationUi.capturePosition();
                    window.extended=true;
                    renderWindow(cursor!=null);
                    if(rootScreen.first && cursor!=null){
                        // A fresh batch can itself be invalidated by its next cursor. Don't
                        // restart the paging budget forever without a scroll or an explicit retry.
                        if(!playlist && window.recoveredEmptyHome){
                            feedEndRetry();
                            return;
                        }
                        window.recoveredEmptyHome=!playlist;
                        rootScreen.footer=indicator;
                        rootScreen.feed.addView(indicator,-1,rootScreen.dp(48));
                        loadFeedEnd(destination,remaining-1,indicator);
                    }
                    return;
                }
                // Each replacement has already passed the current filters.
                if(!incoming.replaced.isEmpty()){
                    Set<String> shown=new HashSet<>();
                    for(Video video:rootScreen.visibleFeed)shown.add(video.videoId);
                    for(Video video:incoming.replaced.values())if(shown.add(video.videoId))rootScreen.visibleFeed.add(video);
                }
                Map<String,VideoStateService.State> history=incoming.history();
                for(int i=before;i<rootScreen.videos.size();i++){
                    Video v=rootScreen.videos.get(i);
                    if(playlist || !v.isUnplayable && visibleInWindow(v,now,history))rootScreen.visibleFeed.add(v);
                }
                if(rootScreen.renderedEnd>=rootScreen.visibleFeed.size()){
                    if(cursor!=null)loadFeedEnd(destination,remaining-1,indicator);
                    else feedEndRetry();
                    return;
                }
                window.extended=true;
                rootScreen.feed.removeView(rootScreen.footer);
                rootScreen.footer=null;
                appendCards();
            },error->{
                if(destination!=rootScreen.pages.current || rootScreen.footer!=indicator || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                boolean offline=PhoneOffline.disconnected(rootScreen.host);
                if(!playlist && cursor!=null && !offline && !ConnectionFailure.isNetwork(error)){
                    // An expired shelf token must not trap Home on the same failed page.
                    window.cursors.removeFirst();
                    loadFeedEnd(destination,0,indicator);
                    return;
                }
                feedEndRetry();
                if(offline)rootScreen.feedLoader.connectionProblem(true);
            });
    }
    private void feedEndRetry(){
        if(rootScreen.footer!=null)rootScreen.feed.removeView(rootScreen.footer);
        retryFeedEnd=true;
        rootScreen.button(rootScreen.feed,playlistFeed()?"Retry":"More videos",this::extendFeed);
        rootScreen.footer=rootScreen.feed.getChildAt(rootScreen.feed.getChildCount()-1);
    }
    void appendShelf(int oldCount){
        long now=System.currentTimeMillis();
        Map<String,VideoStateService.State> history=homeFeed()?rootScreen.options.progressSnapshot():null;
        for(int i=oldCount;i<rootScreen.videos.size();i++){
            Video video=rootScreen.videos.get(i);
            if(visibleInWindow(video,now,history))rootScreen.visibleFeed.add(video);
        }
        int end=PhoneFeed.pageEnd(rootScreen.pages.current.feed.start,rootScreen.visibleFeed.size());
        if(rootScreen.renderedEnd<end)enqueueCards(end);
        else if(scrollingFeed())prepareMoreCards();
        else addFooter();
    }
    @androidx.annotation.VisibleForTesting
    void appendCards(){
        if(rootScreen.first){renderWindow();return;}
        PhoneFeed window=rootScreen.pages.current.feed;
        int trim=PhoneFeed.trimRows(rootScreen.renderedEnd-window.start,rootScreen.feed.columns());
        if(trim>0 && rootScreen.scroll.getScrollY()>0){
            int offset=window.start>0 && !playlistFeed()?1:0;
            // Never recycle the row the user returned to during a slow request.
            if(rootScreen.feed.getChildAt(offset+trim).getTop()<rootScreen.scroll.getScrollY()){
                rootScreen.restore=rootScreen.navigationUi.capturePosition();
                for(int i=window.start;i<window.start+trim;i++)rootScreen.feedCards.renderers.remove(rootScreen.visibleFeed.get(i).videoId);
                rootScreen.feed.removeViews(offset,trim);
                if(offset==0 && !playlistFeed()){
                    rootScreen.button(rootScreen.feed,"Previous videos",()->moveWindow(-1));
                    View previous=rootScreen.feed.getChildAt(rootScreen.feed.getChildCount()-1);
                    rootScreen.feed.removeView(previous);
                    rootScreen.feed.addView(previous,0);
                }
                window.start+=trim;
            }
        }
        enqueueCards(PhoneFeed.pageEnd(rootScreen.renderedEnd,rootScreen.visibleFeed.size()));
    }
    private final Runnable earlierRows=this::prependPlaylistRows;
    void prepareEarlierRows(){
        if(!playlistFeed() || rootScreen.pages.current.feed.start==0 || rootScreen.scroll.getScrollY()>=rootScreen.scroll.getHeight())return;
        rootScreen.removeCallbacks(earlierRows);
        rootScreen.postOnAnimation(earlierRows);
    }
    private void prependPlaylistRows(){
        if(!playlistFeed() || rootScreen.first || rootScreen.restore!=null || !rootScreen.isShown() || rootScreen.scroll.getScrollY()>=rootScreen.scroll.getHeight()
                || rootScreen.expanded || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
        PhoneFeed window=rootScreen.pages.current.feed;
        if(window.start==0)return;
        // Bring back a few cached rows per frame. Keep the visible row at the same pixel.
        int columns=rootScreen.feed.columns();
        int start=Math.max(0,window.start-columns*Math.max(1,4/columns));
        rootScreen.restore=rootScreen.navigationUi.capturePosition();
        while(window.start>start)rootScreen.feedCards.card(rootScreen.visibleFeed.get(--window.start),compactCards,false,0);
        // Bound the view count on a long reverse scroll, including cards still awaiting inflation.
        if(rootScreen.renderedEnd-start>3*PhoneFeed.SIZE){
            int keep=2*PhoneFeed.SIZE;
            int trim=rootScreen.renderedEnd-start-keep;
            if(rootScreen.footer!=null){
                if(rootScreen.footer instanceof LoadingLogo && rootScreen.loading!=null)rootScreen.loading.dispose();
                rootScreen.feed.removeView(rootScreen.footer);
                rootScreen.footer=null;
                retryFeedEnd=false;
            }
            for(int i=start+keep;i<rootScreen.renderedEnd;i++)rootScreen.feedCards.renderers.remove(rootScreen.visibleFeed.get(i).videoId);
            while(trim>0 && !rootScreen.pendingCards.isEmpty()){rootScreen.pendingCards.removeLast();trim--;}
            if(trim>0)rootScreen.feed.removeViews(keep,trim);
            rootScreen.renderedEnd=start+keep;
        }
    }
    private void enqueueCards(int end){
        int start=rootScreen.renderedEnd;
        while(rootScreen.renderedEnd<end){
            Video v=rootScreen.visibleFeed.get(rootScreen.renderedEnd++);
            rootScreen.feedCards.renderers.put(v.videoId,null);
            rootScreen.pendingCards.addLast(v);
        }
        rootScreen.feedLoader.brand(start);
        prepareMoreCards();
    }
    void addFooter(){
        if(scrollingFeed()){
            if(rootScreen.pendingCards.isEmpty())rootScreen.postOnAnimation(checkFeedEnd);
            return;
        }
        if(rootScreen.footer!=null || !rootScreen.pendingCards.isEmpty() || !rootScreen.pages.current.feed.more(rootScreen.visibleFeed.size()))return;
        rootScreen.button(rootScreen.feed,"More videos",()->moveWindow(1));
        rootScreen.footer=rootScreen.feed.getChildAt(rootScreen.feed.getChildCount()-1);
    }
    private void moveWindow(int direction){
        moveWindow(direction,rootScreen.pages.current.feed.cursors.size());
    }
    private void moveWindow(int direction,int remaining){
        PhonePages.Page current=rootScreen.pages.current;
        PhoneFeed window=current.feed;
        int stride=homeFeed() && direction<0?PhoneFeed.stride(rootScreen.feed.columns()):PhoneFeed.SIZE;
        int target=Math.max(0,window.start+direction*stride);
        if(rootScreen.loading!=null)rootScreen.loading.dispose();
        if(direction<0 || target<rootScreen.visibleFeed.size()){
            window.start=target;
            rootScreen.restore=null;
            rootScreen.scroll.scrollTo(0,0);
            renderWindow();
            return;
        }
        MediaGroup cursor=window.cursors.peekFirst();
        if(cursor==null)return;
        if(PhoneOffline.disconnected(rootScreen.host)){rootScreen.feedLoader.connectionProblem(true);return;}
        rootScreen.feed.removeView(rootScreen.footer);
        rootScreen.footer=rootScreen.feedLoader.listLoader();
        rootScreen.feed.addView(rootScreen.footer,-1,rootScreen.dp(48));
        rootScreen.loading=Observable.fromCallable(()->Collections.singletonList(
                YouTubeServiceManager.instance().getContentService().continueFeed(cursor)))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(result->{
                if(current!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()) || window.cursors.peekFirst()!=cursor)return;
                if(PhoneOffline.disconnected(rootScreen.host)){
                    restorePageButton();
                    rootScreen.feedLoader.connectionProblem(true);
                    return;
                }
                window.cursors.removeFirst();
                MediaGroup next=result.get(0);
                if(next==null){
                    if(!window.cursors.isEmpty()){
                        restorePageButton();
                        if(remaining>1)moveWindow(1,remaining-1);
                        else PhoneNotice.show(rootScreen.host,"Could not load more videos. Tap to retry.");
                    }
                    else {rootScreen.feed.removeView(rootScreen.footer);rootScreen.footer=null;}
                    return;
                }
                window.offer(next);
                window.extended=true;
                rootScreen.feedLoader.merge(rootScreen.videos,rootScreen.ids).collect(next);
                int count=0;
                long now=System.currentTimeMillis();
                for(Video video:rootScreen.videos)if(visibleInWindow(video,now,null) && ++count>target)break;
                if(rootScreen.visibleFeed.size()<target || count<=target){
                    // A short network page can end in the middle of a window.
                    // Fill the gap first or those intervening cards would be skipped.
                    rootScreen.restore=rootScreen.navigationUi.capturePosition();
                }else{
                    window.start=target;
                    rootScreen.restore=null;
                    rootScreen.scroll.scrollTo(0,0);
                }
                renderWindow();
            },error->{
                if(current!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()) || window.cursors.peekFirst()!=cursor)return;
                restorePageButton();
                if(PhoneOffline.disconnected(rootScreen.host))rootScreen.feedLoader.connectionProblem(true);
                else if(!(error instanceof java.io.IOException) && !ConnectionFailure.isNetwork(error)
                        && window.defer(cursor,remaining))
                    moveWindow(1,remaining-1);
                else PhoneNotice.show(rootScreen.host,"Could not load more videos. Tap to retry.");
            });
    }
    private void restorePageButton(){
        rootScreen.feed.removeView(rootScreen.footer);
        rootScreen.footer=null;
        addFooter();
    }
    private final Runnable moreCards=this::renderMoreCards;
    // History owns its own pagination, but uses the same thumbnail prefetch window.
    boolean windowArtwork(){
        return scrollingFeed() || rootScreen.playback==null && rootScreen.searchUi.historyPage();
    }

    private boolean artworkScheduled;
    private final Runnable updateArtwork=this::updateArtwork;
    void scheduleArtwork(){
        if(artworkScheduled || !windowArtwork())return;
        artworkScheduled=true;
        rootScreen.postOnAnimation(updateArtwork);
    }
    private void updateArtwork(){
        artworkScheduled=false;
        if(windowArtwork() && rootScreen.isAttachedToWindow() && !rootScreen.host.isDestroyed())
            rootScreen.feed.updateArtwork(rootScreen.scroll.getScrollY(),rootScreen.scroll.getHeight());
    }
    private void renderMoreCards(){
        // Leave time for measurement and drawing even on a wide grid.
        long start=System.nanoTime();
        int columns=rootScreen.feed.columns();
        int limit=homeFeed()?2:Math.max(4,columns);
        for(int i=1;i<=limit && !rootScreen.pendingCards.isEmpty();i++){
            rootScreen.feedCards.card(rootScreen.pendingCards.removeFirst(),compactCards);
            if(System.nanoTime()-start>=4_000_000L)break;
        }
        addFooter();
        // Completing a partial grid row may not change the feed's bounds.
        if(columns>1 && !rootScreen.pendingCards.isEmpty())prepareMoreCards();
    }
    void prepareMoreCards(){
        if(rootScreen.scroll.getHeight()==0)return;
        if(rootScreen.pendingCards.isEmpty()){
            if(needsNextPage()){
                rootScreen.removeCallbacks(checkFeedEnd);
                rootScreen.postOnAnimation(checkFeedEnd);
            }
            return;
        }
        if(rootScreen.feed.getBottom()-rootScreen.scroll.getScrollY()<3*rootScreen.scroll.getHeight()){
            rootScreen.removeCallbacks(moreCards);
            rootScreen.postOnAnimation(moreCards);
        }
    }
    void resetCards(){
        cancelPendingWork();
        if(scrollingFeed() && rootScreen.footer instanceof LoadingLogo && rootScreen.loading!=null)rootScreen.loading.dispose();
        retryFeedEnd=false;
        rootScreen.renderedEnd=0;
        rootScreen.pendingCards.clear();
        rootScreen.visibleFeed.clear();
        rootScreen.footer=null;
        rootScreen.feedCards.renderers.clear();
    }

    void cancelPendingWork(){
        rootScreen.removeCallbacks(rootScreen.feedLoader.refilterHome);
        rootScreen.removeCallbacks(updateArtwork);
        artworkScheduled=false;
        rootScreen.removeCallbacks(checkFeedEnd);
        rootScreen.removeCallbacks(earlierRows);
        rootScreen.removeCallbacks(moreCards);
    }
}
