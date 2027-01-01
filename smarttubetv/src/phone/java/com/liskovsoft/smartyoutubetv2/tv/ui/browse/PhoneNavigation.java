package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import java.util.Collections;
import java.util.List;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneTabs.TAB_ICONS;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneTabs.TAB_NAMES;

/** Tab navigation, page transitions and position capture. */
final class PhoneNavigation {
    private final PhoneScreen rootScreen;

    PhoneNavigation(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    void browse(int target){
        if(target==0 && rootScreen.feedWindow.homeFeed() && rootScreen.owner.equals(rootScreen.sessionOwner())){
            if(rootScreen.accountSession.checkLock())return;
            if(rootScreen.expanded)rootScreen.queueUi.expandQueue(false);
            rootScreen.searchUi.closeSearch(false);
            rootScreen.restore=rootScreen.resizeAnchor=null;
            rootScreen.pages.current.position=null;
            // A zero-velocity fling settles at its starting Y. Stop momentum at the new position.
            rootScreen.scroll.scrollTo(0,0);
            rootScreen.scroll.fling(0);
            if(rootScreen.pages.current.feed.start>0){
                rootScreen.pages.current.feed.start=0;
                rootScreen.feedWindow.renderWindow();
            }
            return;
        }
        PhoneScreen parent=PhoneScreen.browser.get();
        if(rootScreen.playback!=null && parent!=null && parent.isAttachedToWindow() && !parent.host.isFinishing() && !NearbyLink.casting()){
            parent.navigationUi.selectPage(target);
            rootScreen.playerWindow.minimise();
        }else selectPage(target);
    }
    void selectPage(int target){
        if(target==3 && rootScreen.page==3){
            rememberPage();
            display(rootScreen.pages.current,false,true);
        }else show(target,"");
    }
    void showNav(boolean visible){
        rootScreen.navStrip.setVisibility(visible?VISIBLE:GONE);
        rootScreen.nav.setVisibility(rootScreen.navStrip.getVisibility());
    }
    static final int NAV_HEIGHT_DP=52;
    private int highlightedTab=-1;
    void tabs() {
        if(rootScreen.profileShortcut!=null){
            boolean show=rootScreen.navigation.index(PhoneTabs.PROFILE)<0 && rootScreen.page!=PhoneTabs.PROFILE;
            rootScreen.profileShortcut.setVisibility(show?VISIBLE:GONE);
            if(show && !rootScreen.profileBound){
                rootScreen.profileUi.profileIcon(rootScreen.profileShortcut);
                rootScreen.profileBound=true;
            }
        }
        rootScreen.nav.removeAllViews();
        int previous=highlightedTab;
        highlightedTab=-1;
        int[] filled={R.drawable.phone_tab_home_active,R.drawable.phone_tab_subs_active,R.drawable.phone_tab_queue_active,
            R.drawable.phone_tab_history_active,0,0,0,R.drawable.phone_tab_downloads_active,0,0,0,R.drawable.phone_shorts,R.drawable.phone_profile,R.drawable.phone_trending};
        for(int j=0;j<rootScreen.navigation.size();j++) {
            int i=rootScreen.navigation.page(j);
            LinearLayout item=rootScreen.row();item.setOrientation(VERTICAL);item.setGravity(Gravity.CENTER);
            boolean selected=rootScreen.page==i && rootScreen.query.isEmpty() || rootScreen.page==HistorySearch.PAGE && i==3
                    || i==2 && (rootScreen.page==PhonePages.PLAYLIST_RESULTS || rootScreen.page==6);
            item.setSelected(selected);
            ImageView icon=new ImageView(rootScreen.host);
            icon.setImageResource(selected?filled[i]:TAB_ICONS[i]);
            if(i==PhoneTabs.PROFILE)rootScreen.profileUi.profileIcon(icon);
            // These destinations use the same artwork in both states, including the account photo.
            boolean highlight=selected && filled[i]==TAB_ICONS[i];
            if(highlight){
                icon.setBackground(rootScreen.watchPage.pill(0xff34353a,16));
                icon.setPadding(rootScreen.dp(8),rootScreen.dp(4),rootScreen.dp(8),rootScreen.dp(4));
            }
            if(selected){
                highlightedTab=i;
                if(previous!=-1 && previous!=i)YourTubeMotion.select(icon);
            }
            else icon.setAlpha(.85f);
            item.addView(icon,rootScreen.dp(highlight?40:24),rootScreen.dp(highlight?32:24));
            item.setContentDescription(TAB_NAMES[i]);
            if(Build.VERSION.SDK_INT>=26)item.setTooltipText(TAB_NAMES[i]);
            PhoneMotion.responsive(item);item.setOnClickListener(v->browse(i));rootScreen.nav.addView(item,new LayoutParams(0,-1,1));
        }
    }
    PhonePages.Position capturePosition(){
        int y=rootScreen.scroll.getScrollY();
        if(y<rootScreen.feed.getTop())return new PhonePages.Position(y,null,0);
        PhonePages.Position anchor=PhonePages.Position.capture(rootScreen.feed,y-rootScreen.feed.getTop());
        return new PhonePages.Position(y,anchor.id,anchor.offset);
    }
    /** A settings or account change can happen in the activity above this one. */
    void restoreOnFocus(){
        if(rootScreen.accountSession.ownerChanged()){
            display(rootScreen.pages.visit(rootScreen.navigation.page(0),""));
        }else if(rootScreen.searchUi.historyPage() && rootScreen.pages.current!=null
                && rootScreen.pages.current.searched && (rootScreen.loading==null || rootScreen.loading.isDisposed())){
            PhonePages.Page current=rootScreen.pages.current;
            rootScreen.historyUi.renderHistory();
            rootScreen.historyUi.historyFooter(current);
            if(current.shouldRefreshHistory(false))rootScreen.historyUi.refreshRecentHistory(current);
        }
        PhoneTabs saved=new PhoneTabs(rootScreen.preferences.read("tabs",""));
        if(!rootScreen.navigation.save().equals(saved.save())){
            rootScreen.navigation=saved;
            tabs();
        }
    }

    void rememberPage(){
        if(rootScreen.accountSession.ownerChanged() || rootScreen.pages.current==null || rootScreen.page!=rootScreen.pages.current.number || rootScreen.chatOpen)return;
        if(rootScreen.page==1 && rootScreen.channelStrip!=null)rootScreen.pages.current.channelOffset=rootScreen.channelStrip.getScrollX();
        if(!rootScreen.first || rootScreen.page==2 || rootScreen.page==0 && !rootScreen.videos.isEmpty()){
            rootScreen.pages.current.position=rootScreen.restore!=null?rootScreen.restore:capturePosition();
            rootScreen.pages.current.items.clear();
            if(rootScreen.page!=2 && rootScreen.page!=PhoneTabs.DOWNLOADS)rootScreen.pages.current.items.addAll(rootScreen.videos);
        }
    }
    void show(int target,String q) { show(target,q,null); }
    void show(int target,String q,PhoneChannelHeader.Data channel) { show(target,q,channel,null); }
    void show(int target,String q,PhoneChannelHeader.Data channel,MediaItem playlist) {
        rootScreen.resizeAnchor=null;
        rememberPage();
        PhonePages.Page destination=rootScreen.pages.visit(target,q,playlist,rootScreen.navigation);
        if(channel!=null && destination.channel==null)destination.channel=channel;
        display(destination);
    }
    void display(PhonePages.Page destination){display(destination,false);}
    void display(PhonePages.Page destination,boolean retry){display(destination,retry,retry);}
    void display(PhonePages.Page destination,boolean retry,boolean reloadHistory){
        display(destination,retry,reloadHistory,false);
    }
    void backToPage(int fallback){
        display(rootScreen.pages.back(fallback),false,false,true);
    }
    void display(PhonePages.Page destination,boolean retry,boolean reloadHistory,boolean returning){
        if(rootScreen.accountSession.checkLock())return;
        boolean changed=rootScreen.page!=-1 && (rootScreen.page!=destination.number || !TextUtils.equals(rootScreen.query,destination.query));
        boolean topLevel=destination.tab() && rootScreen.navigation.index(destination.number)>=0 && !rootScreen.pages.hasParent();
        rootScreen.resizeAnchor=null;
        if(rootScreen.expanded)rootScreen.queueUi.expandQueue(false);
        int target=destination.number;
        if(target==1)destination.refreshSubscriptions(PhoneScreen.subscriptionRevision());
        String q=destination.query;
        rootScreen.restore=destination.position;
        if(rootScreen.playlists!=null)rootScreen.playlists.dispose();
        if(rootScreen.pull!=null)rootScreen.pull.reset();
        rootScreen.feedLoader.clearConnectionProblem();
        rootScreen.downloads.clear();
        rootScreen.downloadPageUi.pausedDownloads.clear();
        rootScreen.downloadPageUi.downloadSnapshot=null;
        rootScreen.downloadPageUi.downloadRows.clear();
        rootScreen.downloadPageUi.transfers.clear();
        rootScreen.downloadPageUi.selectedDownloads.clear();
        rootScreen.downloadPageUi.selectingDownloads=false;
        rootScreen.channelUi.toolbarCast=null;
        // Reconnecting must not destroy text being edited above the same feed.
        if(!retry || (rootScreen.searchInput!=null && rootScreen.channelStrip!=null && rootScreen.searchInput.getTag()==rootScreen.channelStrip))rootScreen.searchUi.closeSearch(false);
        if(rootScreen.chatOpen)rootScreen.discussionUi.closeChat(false);
        rootScreen.page=target;rootScreen.query=q;tabs();rootScreen.options.read();rootScreen.settingsUi.readCardOptions();rootScreen.filters=rootScreen.options.loadedFilters();
        if(destination.channel!=null)rootScreen.channelUi.channelToolbar(destination);
        else rootScreen.downloadPageUi.downloadsToolbar();
        boolean searchable=rootScreen.searchUi.searchPage();
        boolean guestHistory=rootScreen.searchUi.historyPage() && !searchable;
        if(rootScreen.searchInput==null && searchable)rootScreen.searchUi.openSearch();
        rootScreen.channelUi.hideChannels();
        if(rootScreen.page==1)rootScreen.channelUi.showChannels(destination);
        if(destination.channel!=null){
            rootScreen.channelHeader=new PhoneChannelHeader(rootScreen.host,rootScreen.flag("large"),rootScreen.options.highContrast);
            rootScreen.channelPanel.setVisibility(VISIBLE);
            rootScreen.channelPanel.addView(rootScreen.channelHeader,-1,-2);
            rootScreen.channelHeader.bind(destination.channel);
            rootScreen.channelUi.loadChannelInfo(destination);
            rootScreen.channelUi.channelSubscription(destination);
        }
        if(rootScreen.page==6)rootScreen.profileUi.playlistNavigation(destination.playlist);
        if(changed && !retry){
            int distance=returning?-rootScreen.dp(28):topLevel?0:rootScreen.dp(32);
            // HomePull's child handles the finger drag. Keep the player and navigation stationary.
            YourTubeMotion.page(rootScreen.pull==null?rootScreen.scroll:rootScreen.pull,distance);
            if(rootScreen.channelPanel.getVisibility()==VISIBLE)YourTubeMotion.page(rootScreen.channelPanel,distance);
        }
        if(rootScreen.loading!=null) rootScreen.loading.dispose();
        rootScreen.branding.dispose();
        // Release history renderers before resetting the shared card registry.
        rootScreen.historyUi.releaseRowsFrom(0);
        rootScreen.feedWindow.resetCards();
        rootScreen.scroll.scrollTo(0,0);
        rootScreen.scroll.fling(0);
        rootScreen.feed.removeAllViews();rootScreen.videos.clear();rootScreen.ids.clear();rootScreen.first=true;
        rootScreen.transfer=null;
        if(rootScreen.page==2 || rootScreen.page==PhonePages.PLAYLIST_RESULTS){
            rootScreen.feed.setGravity(Gravity.TOP);
            rootScreen.profileUi.playlistSearch(q);
            return;
        }
        if(rootScreen.page==PhoneTabs.PROFILE){rootScreen.profileUi.profilePage(destination);return;}
        if(rootScreen.page==PhoneTabs.DOWNLOADS){
            // Only retry recovery on entry. Progress updates also call downloadPage().
            PhoneDownloads.initialise(rootScreen.host);
            rootScreen.downloadPageUi.downloadPage();
            return;
        }
        if(rootScreen.searchUi.historyPage()){
            rootScreen.first=false;
            rootScreen.feed.setGravity(Gravity.TOP);
            if(guestHistory){
                rootScreen.historyUi.showHistorySignIn();
                return;
            }
            for(Video v:destination.items)if(rootScreen.ids.add(v.videoId))rootScreen.videos.add(v);
            rootScreen.historyUi.renderHistory();
            if(destination.searched)rootScreen.historyUi.historyFooter(destination);
            else rootScreen.historyUi.loadHistory(destination);
            if(destination.shouldRefreshHistory(reloadHistory))rootScreen.historyUi.refreshRecentHistory(destination);
            return;
        }
        boolean cached=!destination.items.isEmpty();
        if(cached){
            for(Video v:destination.items)if(rootScreen.ids.add(v.videoId))rootScreen.videos.add(v);
            rootScreen.feedWindow.renderWindow();
            if(PhoneOffline.disconnected(rootScreen.host)){rootScreen.feedLoader.connectionProblem(true);return;}
            // Home is a browsing session. Only a deliberate refresh should replace its ranking.
            if(!retry && (!destination.tab() || target==0 && !rootScreen.first ||
                    SystemClock.elapsedRealtime()-destination.feed.fetchedAt<30000))return;
        }else{
            if(PhoneOffline.disconnected(rootScreen.host)){rootScreen.feedLoader.connectionProblem(true);return;}
            rootScreen.feed.setGravity(rootScreen.channelHeader==null?Gravity.CENTER:Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            rootScreen.feed.addView(rootScreen.feedLoader.listLoader(),rootScreen.dp(64),rootScreen.dp(64));
        }
        com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
        Observable<List<MediaGroup>> source=target==PhonePages.UPLOADS?api.getGroupObserve(q).map(Collections::singletonList):
            target==6 && destination.playlist!=null?
                (TextUtils.isEmpty(destination.playlist.getChannelId()) && !TextUtils.isEmpty(destination.playlist.getReloadPageKey())?
                    api.getGroupObserve(destination.playlist).map(Collections::singletonList):api.getChannelObserve(destination.playlist)):
            target==4?rootScreen.channelUi.channelSource(api,destination):!q.isEmpty()?api.getSearchObserve(q):
            target==PhoneTabs.SHORTS?api.getShortsObserve().map(Collections::singletonList):
            target==PhoneTabs.TRENDING?api.getTrendingObserve():
            target==1?api.getSubscriptionsObserve().map(Collections::singletonList):
            rootScreen.feedLoader.homeSource(api);
        rootScreen.feedLoader.loadFeed(source,cached);
    }
    void editTabs(){
        new PhoneTabEditor(rootScreen.host,rootScreen.largeText,rootScreen.options.highContrast).show(rootScreen.navigation,rootScreen.settingsPages,this::applyTabs);
    }
    void applyTabs(PhoneTabs next){
        boolean removed=rootScreen.navigation.index(rootScreen.page)>=0 && next.index(rootScreen.page)<0;
        rootScreen.navigation=next;
        rootScreen.preferences.write("tabs",next.save());
        if(removed && rootScreen.query.isEmpty())show(next.page(0),"");
        else tabs();
    }

    boolean back(){
        if(rootScreen.lockPanel!=null)return false;
        if(rootScreen.fullScreen){rootScreen.playerWindow.fullScreen(false);return true;}
        if(rootScreen.expanded){rootScreen.queueUi.expandQueue(false);return true;}
        if(rootScreen.downloadPageUi.selectingDownloads){rootScreen.downloadPageUi.selectDownloads(false);return true;}
        if(rootScreen.chatOpen){rootScreen.discussionUi.closeChat(true);return true;}
        if(rootScreen.searchPanel.getVisibility()==VISIBLE && !rootScreen.searchUi.searchPage()){
            rootScreen.searchUi.closeSearch();
            return true;
        }
        if(!rootScreen.pages.hasParent()){
            if(rootScreen.playback!=null)return rootScreen.playerWindow.collapse();
            if(rootScreen.page==rootScreen.navigation.page(0) && rootScreen.query.isEmpty())return false;
        }
        rememberPage();
        backToPage(rootScreen.navigation.page(0));
        return true;
    }
}
