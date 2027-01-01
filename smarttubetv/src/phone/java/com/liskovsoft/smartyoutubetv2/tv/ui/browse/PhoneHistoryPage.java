package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.View;
import android.widget.TextView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.YTSignInPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** History refresh, continuation and account prompts. */
final class PhoneHistoryPage {
    private final PhoneScreen rootScreen;

    PhoneHistoryPage(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    // Only suppress deletions that raced this read. A later watch can legitimately
    // put the same video back in History, so do not persist a blocklist.
    private final Set<String> removedDuringRead=new HashSet<>();

    void removed(String videoId){
        removedDuringRead.add(videoId);
    }

    boolean include(Video video,Set<String> ids){
        return video.hasVideo() && !removedDuringRead.contains(video.videoId) && ids.add(video.videoId);
    }

    void refreshRecentHistory(PhonePages.Page destination){
        if(rootScreen.loading!=null)rootScreen.loading.dispose();
        removedDuringRead.clear();
        rootScreen.loading=Observable.fromCallable(()->HistorySearch.read(YouTubeServiceManager.instance().getContentService(),null,""))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(batch->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                List<Video> recent=new ArrayList<>();
                Set<String> latest=new HashSet<>();
                for(MediaItem item:batch.results){
                    Video v=Video.from(item);
                    if(include(v,latest))recent.add(v);
                }
                destination.historyLoaded(null,batch.cursor);
                rootScreen.ids.clear();
                rootScreen.ids.addAll(latest);
                rootScreen.videos.clear();
                rootScreen.videos.addAll(recent);
                renderHistory();
                historyFooter(destination);
            },error->{ /* Keep the last successful page while offline. */ });
    }
    private final Map<View,Video> historyRows=new WeakHashMap<>();
    void showHistorySignIn(){
        rootScreen.feed.addView(rootScreen.label("Sign in to see your YouTube watch history.",16,INK));
        accountAction();
    }
    void accountAction(){
        if(GeneralData.instance(rootScreen.host).isChildModeEnabled())return;
        if(YouTubeServiceManager.instance().getSignInService().getAccounts().isEmpty())
            rootScreen.button(rootScreen.feed,"Sign in to YouTube",()->YTSignInPresenter.instance(rootScreen.host).start());
        else rootScreen.button(rootScreen.feed,"Switch account",()->AccountSettingsPresenter.instance(rootScreen.host).show());
    }
    void releaseRowsFrom(int start){
        if(historyRows.isEmpty())return;
        for(int i=start;i<rootScreen.feed.getChildCount();i++){
            Video removed=historyRows.remove(rootScreen.feed.getChildAt(i));
            if(removed==null)continue;
            PhoneFeedCards.CardRenderer renderer=rootScreen.feedCards.renderers.remove(removed.videoId);
            if(renderer!=null)renderer.release();
        }
    }
    void renderHistory(){
        if(rootScreen.restore==null && rootScreen.scroll.getScrollY()>0)rootScreen.restore=rootScreen.navigationUi.capturePosition();
        // Keep existing images and progress listeners while appending. Remove the old footer.
        int keep=0;
        while(keep<rootScreen.videos.size() && keep<rootScreen.feed.getChildCount()
                && rootScreen.videos.get(keep)==historyRows.get(rootScreen.feed.getChildAt(keep)))keep++;
        releaseRowsFrom(keep);
        rootScreen.feed.removeViews(keep,rootScreen.feed.getChildCount()-keep);
        for(int i=keep;i<rootScreen.videos.size();i++){
            Video video=rootScreen.videos.get(i);
            rootScreen.feedCards.card(video,true);
            historyRows.put(rootScreen.feed.getChildAt(i),video);
        }
    }
    void loadHistory(PhonePages.Page destination){
        // A cached footer can be tapped while the first page is refreshing.
        if(rootScreen.loading!=null)rootScreen.loading.dispose();
        removedDuringRead.clear();
        MediaGroup cursor=destination.historyCursor;
        View wait=rootScreen.feedLoader.listLoader();
        rootScreen.feed.addView(wait,-1,rootScreen.dp(64));
        rootScreen.loading=Observable.fromCallable(()->HistorySearch.read(YouTubeServiceManager.instance().getContentService(),
                cursor,destination.query))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(batch->{
                rootScreen.feed.removeView(wait);
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                destination.historyLoaded(cursor,batch.cursor);
                for(MediaItem item:batch.results){
                    Video v=Video.from(item);
                    if(include(v,rootScreen.ids))rootScreen.videos.add(v);
                }
                renderHistory();
                historyFooter(destination);
            },error->{
                rootScreen.feed.removeView(wait);
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                olderButton(destination,rootScreen.query.isEmpty()?"Retry watch history":"Retry history search");
            });
    }
    private void olderButton(PhonePages.Page destination,String label){
        TextView button=PhoneSearch.button(rootScreen.feed,rootScreen.largeText,rootScreen.options.highContrast,label,()->{});
        button.setOnClickListener(v->{rootScreen.feed.removeView(v);loadHistory(destination);});
    }
    void historyFooter(PhonePages.Page destination){
        if(destination.historyCursor!=null)olderButton(destination,rootScreen.query.isEmpty()?"Load older history":"Search older history");
        else if(rootScreen.videos.isEmpty())rootScreen.feed.addView(rootScreen.label(rootScreen.query.isEmpty()?"No watch history":"No matching videos in your history",15,INK));
    }
}
