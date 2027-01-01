package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.ConnectionFailure;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Page requests, connection recovery and Home refresh. */
final class PhoneFeedLoader {
    private final PhoneScreen rootScreen;

    PhoneFeedLoader(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    long checkConnectionAt;
    // Keep the layout slot, but don't flash a spinner for a memory or disk cache hit.
    LoadingLogo listLoader(){
        LoadingLogo logo=new LoadingLogo(rootScreen.host);
        PhoneMotion.revealIfPending(logo);
        return logo;
    }
    void loadFeed(Observable<List<MediaGroup>> source,boolean cached){
        PhonePages.Page destination=rootScreen.pages.current;
        boolean[] received={false};
        // Preserve shelves already queued for the UI if a later network read fails.
        rootScreen.loading=source.subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread(),true)
            .subscribe(groups->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                if(!received[0]){
                    // Channel sections arrive independently. Do not wait for the final section to render.
                    if(!updateFeed(groups,cached))return;
                    rootScreen.channelUi.resolveSubscriptionChannel(destination);
                    received[0]=!rootScreen.videos.isEmpty() || !destination.feed.cursors.isEmpty();
                    return;
                }
                int oldCount=rootScreen.videos.size();
                PhoneFeed.Merge incoming=merge(rootScreen.videos,rootScreen.ids);
                for(MediaGroup group:groups){
                    incoming.collect(group);
                    destination.feed.offer(group);
                }
                boolean changedShelf=incoming.visibilityChanged || !incoming.replaced.isEmpty();
                if(!changedShelf && oldCount!=rootScreen.videos.size() && rootScreen.playback==null && !rootScreen.first && rootScreen.restore==null &&
                        (rootScreen.feedWindow.homeFeed() || !rootScreen.feedWindow.scrollingFeed() && rootScreen.footer==null)){
                    // Search and channel results can also arrive one shelf at a time.
                    // Keep bound rows and their artwork alive when only the tail changed.
                    rootScreen.feedWindow.appendShelf(oldCount);
                }else if(changedShelf || oldCount!=rootScreen.videos.size() && rootScreen.visibleFeed.size()<destination.feed.start+PhoneFeed.SIZE){
                    if(rootScreen.scroll.getScrollY()>0 && rootScreen.restore==null)rootScreen.restore=rootScreen.navigationUi.capturePosition();
                    rootScreen.feedWindow.renderWindow();
                }else{
                    long now=System.currentTimeMillis();
                    for(int i=oldCount;i<rootScreen.videos.size();i++){
                        Video v=rootScreen.videos.get(i);
                        if(rootScreen.feedWindow.visibleInWindow(v,now,null))rootScreen.visibleFeed.add(v);
                    }
                    rootScreen.feedWindow.addFooter();
                }
            },error->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                boolean offline=PhoneOffline.disconnected(rootScreen.host);
                if(offline || ConnectionFailure.isNetwork(error) || (rootScreen.first && rootScreen.page==0 && rootScreen.query.isEmpty()))connectionProblem(offline);
                else if(!cached)empty();
                if(rootScreen.feedWindow.scrollingFeed() && !rootScreen.first && !offline)rootScreen.feedWindow.prepareMoreCards();
            },()->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                if(PhoneOffline.disconnected(rootScreen.host))connectionProblem(true);
                else if(!cached && !received[0] && (rootScreen.page==4 || rootScreen.page==PhonePages.UPLOADS) &&
                        (rootScreen.page==PhonePages.UPLOADS || !destination.channelSourceId().startsWith("video:"))){
                    rootScreen.feed.removeAllViews();
                    rootScreen.feed.setGravity(Gravity.TOP);
                    rootScreen.feed.addView(rootScreen.label("No public videos found for this channel.",15,INK));
                    rootScreen.button(rootScreen.feed,"Refresh",this::retryFeed);
                }else if(!cached && !received[0])empty();
                else if(rootScreen.feedWindow.scrollingFeed())rootScreen.feedWindow.prepareMoreCards();
            });
    }

    void clearConnectionProblem(){
        rootScreen.waitingForNetwork=false;
        rootScreen.connection.banner.setVisibility(GONE);
    }

    void connectionProblem(boolean offline){
        rootScreen.waitingForNetwork=offline;
        if(!rootScreen.first){
            if(offline){
                rootScreen.connection.banner.setVisibility(VISIBLE);
                rootScreen.connection.banner.announceForAccessibility(rootScreen.getResources().getString(R.string.yt_phone_offline));
            }else PhoneNotice.show(rootScreen.host,rootScreen.getResources().getString(R.string.yt_unreachable));
            return;
        }
        rootScreen.restore=null;
        rootScreen.feed.removeAllViews();
        rootScreen.feed.setGravity(rootScreen.channelHeader==null?Gravity.CENTER:Gravity.TOP);
        rootScreen.feed.addView(rootScreen.connection.empty(offline,rootScreen.playback==null?()->rootScreen.navigationUi.show(PhoneTabs.DOWNLOADS,""):null),-1,-2);
    }

    void networkRestored(){
        retryFeed(true);
    }
    void retryFeed(){
        retryFeed(false);
    }
    private void retryFeed(boolean automatic){
        if(rootScreen.accountSession.checkLock() || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
        if(PhoneOffline.disconnected(rootScreen.host)){connectionProblem(true);return;}
        PhoneDownloads.initialise(rootScreen.host);
        if(automatic && !rootScreen.first && rootScreen.page==0 && rootScreen.query.isEmpty()
                && !rootScreen.feedWindow.retryFeedEnd){
            clearConnectionProblem();
            rootScreen.feedWindow.prepareMoreCards();
            return;
        }
        // Keep the pending retry until refreshHome or display actually starts.
        if(rootScreen.feedWindow.playlistFeed() && rootScreen.feedWindow.retryFeedEnd)rootScreen.feedWindow.extendFeed();
        else if(!rootScreen.first && rootScreen.page==0 && rootScreen.query.isEmpty() && rootScreen.pull!=null){
            if(rootScreen.feedWindow.retryFeedEnd)rootScreen.feedWindow.extendFeed();
            else if(rootScreen.loading==null || rootScreen.loading.isDisposed())refreshHome();
        }else{
            rootScreen.navigationUi.rememberPage();
            rootScreen.navigationUi.display(rootScreen.pages.current,true);
        }
    }
    PhoneFeed.Merge merge(PhoneFeed.Rows out,Set<String> seen){
        return new PhoneFeed.Merge(out,seen,rootScreen.page==0 && rootScreen.query.isEmpty()?rootScreen.options:null);
    }
    private boolean updateFeed(List<MediaGroup> groups,boolean preserve){
        PhoneFeed.Rows replacement=new PhoneFeed.Rows();
        Set<String> seen=new HashSet<>();
        PhoneFeed.Merge incoming=merge(replacement,seen);
        for(MediaGroup group:groups)incoming.collect(group);
        if(!rootScreen.videos.isEmpty()){
            if(replacement.isEmpty() && rootScreen.page!=1)return false;
            if(preserve && rootScreen.page==0 && rootScreen.query.isEmpty()){
                long now=System.currentTimeMillis();
                boolean eligible=false;
                for(Video v:replacement)if(!v.isUnplayable && rootScreen.options.accept(v,now)){eligible=true;break;}
                if(!eligible)return false;
            }
        }
        PhoneFeed window=rootScreen.pages.current.feed;
        if(rootScreen.page==1){
            preserve=false;
            rootScreen.pages.current.items.clear();
            rootScreen.pages.current.position=null;
        }
        if(preserve){
            if(rootScreen.scroll.getScrollY()>0 && rootScreen.restore==null)rootScreen.restore=rootScreen.navigationUi.capturePosition();
            // Preserve already loaded continuations and the visible row while refreshing the head.
            if(window.start>0 || rootScreen.restore!=null || window.extended){
                for(Video old:rootScreen.videos)incoming.add(old);
            }else window.reset();
        }else{
            window.reset();
            rootScreen.restore=null;
            rootScreen.scroll.scrollTo(0,0);
        }
        for(MediaGroup group:groups)window.offer(group);
        window.fetchedAt=SystemClock.elapsedRealtime();
        rootScreen.videos.clear();rootScreen.videos.addAll(replacement);
        rootScreen.ids.clear();rootScreen.ids.addAll(seen);
        rootScreen.feedWindow.renderWindow();
        return true;
    }
    Observable<List<MediaGroup>> homeSource(com.liskovsoft.mediaserviceinterfaces.ContentService api){
        Observable<List<MediaGroup>> fallback=Observable.concatArrayDelayError(
            api.getTrendingObserve(),api.getNewsObserve(),api.getGamingObserve(),api.getMusicObserve())
            .filter(this::containsVideo).take(1);
        // A shelf cursor does not mean we have enough eligible videos for Home.
        HomeRefresh.Candidates candidates=new HomeRefresh.Candidates(rootScreen.options,Collections.emptySet(),null);
        return api.getHomeObserve().take(3).takeUntil(Observable.timer(8,java.util.concurrent.TimeUnit.SECONDS))
            .filter(this::containsVideo)
            .takeUntil((List<MediaGroup> groups)->candidates.enough(groups,PhoneFeed.SIZE)).onErrorResumeNext((io.reactivex.functions.Function<Throwable,Observable<List<MediaGroup>>>)error ->
                    ConnectionFailure.isNetwork(error) ? Observable.error(error) : Observable.empty())
            .switchIfEmpty(fallback);
    }
    private boolean containsVideo(List<MediaGroup> groups){
        for(MediaGroup g:groups)if(g!=null && g.getMediaItems()!=null)
            for(MediaItem m:g.getMediaItems())if(m!=null && !TextUtils.isEmpty(m.getVideoId()))return true;
        return false;
    }
    void refreshHome(){
        clearConnectionProblem();
        PhonePages.Page destination=rootScreen.pages.current;
        Set<String> previous=new HashSet<>();
        for(Video v:rootScreen.visibleFeed)previous.add(v.videoId);
        boolean signedIn=com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount()!=null;
        rootScreen.loading=HomeRefresh.request(YouTubeServiceManager.instance().getContentService(),signedIn,previous,rootScreen.options,null)
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(rootScreen.pull::complete)
            .subscribe(batch->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()) || rootScreen.page!=0 || !rootScreen.query.isEmpty())return;
                if(PhoneOffline.disconnected(rootScreen.host)){connectionProblem(true);return;}
                PhoneFeed.Rows replacement=new PhoneFeed.Rows();
                Set<String> seen=new HashSet<>();
                PhoneFeed.Merge incoming=merge(replacement,seen);
                for(MediaGroup group:batch.groups)incoming.collect(group);
                boolean eligible=batch.hasRecommendation(rootScreen.options,null);
                if(!eligible){
                    if(rootScreen.first){
                        if(replacement.isEmpty())connectionProblem(false);
                        else empty();
                        return;
                    }
                    PhoneNotice.show(rootScreen.host,replacement.isEmpty()?"Could not refresh Home. Keeping your previous videos.":"No matching recommendations. Keeping your previous videos.");
                    return;
                }
                destination.feed.reset();
                for(MediaGroup group:batch.groups)destination.feed.offer(group);
                destination.feed.fetchedAt=SystemClock.elapsedRealtime();
                rootScreen.restore=null;
                rootScreen.scroll.scrollTo(0,0);
                rootScreen.videos.clear();
                rootScreen.videos.addAll(batch.rank(replacement,previous,v->v.videoId));
                rootScreen.ids.clear();rootScreen.ids.addAll(seen);
                rootScreen.feedWindow.renderWindow();
            },error->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                boolean offline=PhoneOffline.disconnected(rootScreen.host);
                if(offline || rootScreen.first || ConnectionFailure.isNetwork(error))connectionProblem(offline);
                else PhoneNotice.show(rootScreen.host,"Could not refresh Home. Keeping your previous videos.");
            });
    }
    PhoneFeed.TitleSource titleSource(DeArrowData da){
        return PhoneFeed.TitleSource.choose(MainUIData.instance(rootScreen.host).isUnlocalizedTitlesEnabled(),
                da.isDeArrowEnabled(),da.isReplaceTitlesEnabled());
    }
    void brand(int start) {
        DeArrowData da=DeArrowData.instance(rootScreen.host);
        boolean originals=titleSource(da)==PhoneFeed.TitleSource.ORIGINAL;
        if(rootScreen.feedCards.renderers.isEmpty() || (!originals && !da.isDeArrowEnabled()))return;
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        io.reactivex.disposables.CompositeDisposable batch=new io.reactivex.disposables.CompositeDisposable();
        rootScreen.branding.add(rootScreen.pages.current.feed.start,rootScreen.renderedEnd,batch);
        if(originals){
            List<Video> window=rootScreen.visibleFeed.subList(start,rootScreen.renderedEnd);
            batch.add(PhoneFeed.originalTitles(api,window)
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(result->{
                    if(titleSource(da)!=PhoneFeed.TitleSource.ORIGINAL)return;
                    Video v=result.getKey();
                    v.unlocalizedTitle=result.getValue();
                    PhoneFeedCards.CardRenderer render=rootScreen.feedCards.renderers.get(v.videoId);
                    if(render!=null)render.update(false);
                },error->{}));
        }
        if(!da.isDeArrowEnabled())return;
        Map<String,Video> batchVideos=new LinkedHashMap<>();
        for(int i=start;i<rootScreen.renderedEnd;i++){
            Video video=rootScreen.visibleFeed.get(i);
            batchVideos.put(video.videoId,video);
        }
        batch.add(api.getDeArrowDataObserve(new ArrayList<>(batchVideos.keySet()))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(data->{
                if(!da.isDeArrowEnabled())return;
                Video v=batchVideos.get(data.getVideoId());
                if(v==null)return;
                boolean artwork=da.isReplaceThumbnailsEnabled() && !TextUtils.equals(v.altCardImageUrl,data.getThumbnailUrl());
                if(da.isReplaceTitlesEnabled())v.deArrowTitle=data.getTitle();
                if(artwork)v.altCardImageUrl=data.getThumbnailUrl();
                PhoneFeedCards.CardRenderer render=rootScreen.feedCards.renderers.get(v.videoId);
                if(render!=null)render.update(artwork);
            },error->{}));
    }
    void empty() {
        if(!rootScreen.first)return;
        rootScreen.restore=null;
        rootScreen.feed.setGravity(Gravity.TOP);
        rootScreen.feed.removeAllViews();
        if(rootScreen.page==4 || rootScreen.page==PhonePages.UPLOADS){
            rootScreen.feed.addView(rootScreen.label("Couldn’t load videos for this channel.",15,INK));
            rootScreen.button(rootScreen.feed,"Retry",this::retryFeed);
            return;
        }
        if(rootScreen.page==0 && rootScreen.query.isEmpty()) {
            rootScreen.button(rootScreen.feed,rootScreen.getResources().getString(R.string.yt_offline_retry),this::retryFeed);
            PhoneSearch.button(rootScreen.feed,rootScreen.largeText,rootScreen.options.highContrast,"Search",rootScreen.searchUi::search);
        } else rootScreen.button(rootScreen.feed,"Retry",this::retryFeed);
        if(!YouTubeServiceManager.instance().getSignInService().isSigned())rootScreen.historyUi.accountAction();
        if(rootScreen.page==0 && rootScreen.query.isEmpty())rootScreen.button(rootScreen.feed,"Home filters",rootScreen.settingsUi::filtersMenu);
    }
    final Runnable refilterHome=this::refilter;
    private void refilter(){
        if(rootScreen.feedWindow.homeFeed() && rootScreen.isAttachedToWindow() && rootScreen.owner.equals(rootScreen.sessionOwner()))redraw();
    }
    private YourTubeAppearance lastAppearance;
    void refreshFiltersIfChanged(){
        // AppPrefs invalidates the profile's appearance on a successful filter
        // write (including sync). Avoid opening its file every half-second.
        YourTubeAppearance appearance=YourTubeAppearance.get(rootScreen.host);
        if(appearance==lastAppearance)return;
        lastAppearance=appearance;
        String raw=rootScreen.options.prefs.getProfileData(FeedOptions.KEY);
        if(Objects.equals(rootScreen.filters,raw))return;
        if(!rootScreen.videos.isEmpty())redraw();
        else {rootScreen.options.read();rootScreen.filters=rootScreen.options.loadedFilters();}
    }
    void redraw() {
        rootScreen.options.read();
        rootScreen.filters=rootScreen.options.loadedFilters();
        if(rootScreen.page==0 && rootScreen.query.isEmpty()) {
            if(rootScreen.restore==null && rootScreen.scroll.getScrollY()>0)rootScreen.restore=rootScreen.navigationUi.capturePosition();
            rootScreen.feedWindow.renderWindow();
        }
    }
}
