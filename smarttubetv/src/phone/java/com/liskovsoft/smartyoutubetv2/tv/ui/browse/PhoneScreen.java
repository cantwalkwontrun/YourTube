package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.ScrollView;
import android.widget.TextView;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneActionSheet.Choice;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import io.reactivex.disposables.Disposable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONObject;

import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneActionSheet.rowIcon;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.BG;

/** Mobile view root. Wires screen controllers, Android lifecycle callbacks and shared views. */
@android.annotation.SuppressLint("ViewConstructor")
public final class PhoneScreen extends LinearLayout {
    final PhonePlaybackLifecycle playbackLifecycle=new PhonePlaybackLifecycle(this);
    final PhoneDownloadPage downloadPageUi=new PhoneDownloadPage(this);
    final PhoneProfilePage profileUi=new PhoneProfilePage(this);
    final PhoneChannelPage channelUi=new PhoneChannelPage(this);
    final PhoneHistoryPage historyUi=new PhoneHistoryPage(this);
    final PhoneFeedLoader feedLoader=new PhoneFeedLoader(this);
    final PhoneFeedWindow feedWindow=new PhoneFeedWindow(this);
    final PhoneFeedCards feedCards=new PhoneFeedCards(this);
    final PhoneSearchBar searchUi=new PhoneSearchBar(this);
    final PhonePreferencesPage settingsUi=new PhonePreferencesPage(this);
    final PhoneVideoActions videoActions=new PhoneVideoActions(this);
    final PhoneQueuePanel queueUi=new PhoneQueuePanel(this);
    final PhoneDiscussion discussionUi=new PhoneDiscussion(this);
    final PhoneWatchPage watchPage=new PhoneWatchPage(this);
    final PhoneCasting castingUi=new PhoneCasting(this);
    final PhoneTransport transportUi=new PhoneTransport(this);
    final PhonePlayerWindow playerWindow=new PhonePlayerWindow(this);
    final PhoneNavigation navigationUi=new PhoneNavigation(this);
    final PhoneScreenLayout windowUi=new PhoneScreenLayout(this);
    final PhoneAccountSession accountSession=new PhoneAccountSession(this);
    final PhoneScreenMenus menus=new PhoneScreenMenus(this);

    static java.lang.ref.WeakReference<PhoneScreen> browser=new java.lang.ref.WeakReference<>(null);
    PhoneMini mini;
    boolean inPip;
    final Activity host;
    final PlaybackActivity playback;
    final PlaybackPresenter presenter;
    final FeedOptions options;
    final PhoneSettings preferences;
    final PhoneCards videoCards;
    final PhoneWatch watchUi;
    final PhoneQueueActions queueActions;
    final CastIcon cast;
    final ScrollView scroll;
    final HomePull pull;
    final PhoneOffline connection;
    boolean waitingForNetwork;
    final PhoneFeedLayout feed;
    final LinearLayout nav, transport;
    final HorizontalScrollView navStrip, headerStrip;
    final QueueDock dock;
    final LinearLayout queueRows;
    final ScrollView queueScroll;
    boolean expanded;
    final PhonePlaybackState controlsState = new PhonePlaybackState();
    Video queueCurrent;
    PhoneCastBar castBar;
    String castCount;
    final PhoneFeed.Rows videos=new PhoneFeed.Rows();
    final Set<String> ids=new HashSet<>();
    Disposable loading, playlists, channelRequest;
    PhoneFeed.Branding branding=new PhoneFeed.Branding();
    final LinearLayout channelPanel;
    PhoneChannelStrip channelStrip;
    final List<MediaItem> subscriptions=new ArrayList<>();
    static long subscriptionRevision(){
        return com.liskovsoft.youtubeapi.actions.ActionsServiceWrapper.subscriptionRevision();
    }
    final ArrayDeque<Video> pendingCards=new ArrayDeque<>();
    PhoneTabs navigation;
    TextView transfer;
    PhonePages pages=new PhonePages();
    PhonePages.Position restore,resizeAnchor;
    int resizeScroll;
    String owner;
    int page=-1;
    String query="", filters="";
    boolean first;
    View videoSurface;
    PhonePlayerOverlay spacer;
    LinearLayout header, standardHeader, belowVideo;
    FrameLayout castSlot;
    ImageView profileShortcut;
    boolean profileBound;
    ImageView fullButton, captionsButton;
    boolean fullScreen, remotePlayer, returningFromCast, castFallback;
    Object handoffSession;
    final Rect insets=new Rect();

    LinearLayout lockPanel;
    PhoneChannelHeader channelHeader;
    final List<Video> visibleFeed=new ArrayList<>();
    View footer;
    int renderedEnd;
    final List<Video> downloads=new ArrayList<>();
    final LinearLayout searchPanel;
    EditText searchInput;
    // These profile preferences are shared by every bound card and label.
    boolean largeText,showProgress;
    MobileSettingsPages settingsPages;
    boolean chatOpen;
    // A TV reply can arrive before the next UI tick. Only target the occurrence on screen.
    PhoneCasting.CastTransport castTransport;
    PhoneCasting.CastPage castPage;

    public static boolean localMediaAllowed(){return !NearbyLink.casting();}
    public static Runnable listenForRouteLoss(android.content.Context context,Runnable pause){
        return PhoneMedia.listenForRouteLoss(context,pause);
    }
    public static Runnable media(android.content.Context context,android.support.v4.media.session.MediaSessionCompat session) {
        return new PhoneMedia(context,session)::close;
    }
    public static boolean open(Activity a) {
        PhoneScreen screen=new PhoneScreen(a);
        if(screen.playback==null){
            browser=new java.lang.ref.WeakReference<>(screen);
            FrameLayout root=new FrameLayout(a);
            root.addView(screen,-1,-1);
            screen.mini=new PhoneMini(a,screen.playerWindow::restoreLocalPlayer);
            root.addView(screen.mini,-1,-1);
            a.setContentView(root);
        }
        else {
            screen.videoSurface=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
            a.addContentView(screen,new ViewGroup.LayoutParams(-1,-1));
        }
        if(screen.accountSession.checkLock())return true;
        int firstPage=screen.navigation.page(0);
        screen.navigationUi.show(screen.playback!=null && firstPage==PhoneTabs.DOWNLOADS?0:firstPage,"");
        return true;
    }
    static PhoneScreen find(Activity host){
        View content=host.findViewById(android.R.id.content);
        return content==null?null:content.findViewWithTag("mobileRoot");
    }
    public static boolean leave(Activity host){return PhonePlaybackLifecycle.leave(host);}
    public static void pip(Activity host,boolean enabled){PhonePlaybackLifecycle.pip(host,enabled);}
    public static boolean keepOnLock(Activity host){return PhonePlaybackLifecycle.keepOnLock(host);}
    public static void resumed(Activity host){PhonePlaybackLifecycle.resumed(host);}
    public static void stopped(Activity host,boolean externalLeave){PhonePlaybackLifecycle.stopped(host,externalLeave);}
    public static boolean back(Activity host){
        PhoneScreen screen=find(host);
        return screen!=null && screen.navigationUi.back();
    }

    int dp(int n) {return PhoneUi.dp(getContext(),n);}
    LinearLayout row(){return PhoneUi.row(host,BG);}
    TextView label(CharSequence text,int sp,int color){
        return PhoneUi.label(host,text,sp,color,options!=null && largeText,options!=null && options.highContrast);
    }
    ImageView icon(int id,String name,Runnable click){return PhoneUi.icon(host,id,name,click);}
    void action(LinearLayout l,int id,String name,Runnable r) {l.addView(icon(id,name,r),dp(48),dp(48));}
    private PhoneScreen(Activity a) {
        super(a);host=a;playback=a instanceof PlaybackActivity?(PlaybackActivity)a:null;
        presenter=PlaybackPresenter.instance(a);
        options=new FeedOptions(a);
        preferences=new PhoneSettings(a,options,this);
        videoCards=new PhoneCards(a,this,presenter,options);
        watchUi=new PhoneWatch(a,options);
        queueActions=new PhoneQueueActions(a,this,presenter,options,preferences,queueUi.queueRequests);
        settingsUi.readCardOptions();
        owner=sessionOwner();
        PhoneDownloads.initialise(host);
        navigation=new PhoneTabs(preferences.read("tabs",""));
        setTag("mobileRoot");setOrientation(VERTICAL);
        setOnApplyWindowInsetsListener((v,in)->{
            insets.set(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());
            playerWindow.applyPlayerInsets();
            return in;
        });
        header=row();
        cast=new CastIcon(a);
        LinearLayout top=windowUi.toolbar(a);
        headerStrip=new HorizontalScrollView(host);
        headerStrip.setFillViewport(true);
        headerStrip.setHorizontalScrollBarEnabled(false);
        headerStrip.addView(top,-2,-1);
        header.addView(headerStrip,-1,-1);
        addView(header,-1,dp(52));
        LinearLayout content=this;
        if(playback!=null) {
            header.setVisibility(GONE);
            spacer=new PhonePlayerOverlay(a);
            addView(spacer,-1,0);
            playerWindow.playerTouch();
            belowVideo=content=row();
            content.setOrientation(VERTICAL);
            addView(content,new LayoutParams(-1,0,1));
        } else setBackgroundColor(BG);
        transport=row();transport.setOrientation(VERTICAL);
        searchPanel=row();
        searchPanel.setOrientation(VERTICAL);
        searchPanel.setVisibility(GONE);
        content.addView(searchPanel,-1,-2);
        channelPanel=row();
        channelPanel.setVisibility(GONE);
        content.addView(channelPanel,-1,-2);
        scroll=windowUi.feedScroll(a);scroll.setBackgroundColor(BG);
        feed=new PhoneFeedLayout(host,playback==null);feed.setBackgroundColor(BG);feed.setGravity(Gravity.TOP);
        scroll.setFillViewport(true);
        if(playback==null)scroll.addView(feed,-1,-2);
        else {
            // Keep the video fixed while the title and actions scroll with the recommendations.
            LinearLayout watch=row();
            watch.setOrientation(VERTICAL);
            watch.addView(transport,-1,-2);
            watch.addView(feed,-1,-2);
            scroll.addView(watch,-1,-2);
        }
        feed.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->feedWindow.prepareMoreCards());
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(b-t>ob-ot)feedWindow.prepareMoreCards();
        });
        connection=new PhoneOffline(host,feedLoader::retryFeed);
        content.addView(connection.banner,-1,-2);
        pull=windowUi.pullToRefresh();
        content.addView(pull==null?scroll:pull,new LayoutParams(-1,0,1));
        if(playback==null){
            transport.setTag(PhoneNotice.DOCKED_PLAYER);
            content.addView(transport,-1,-2);
        }
        dock=windowUi.dock();
        dock.setBackgroundColor(BG);
        dock.setOrientation(VERTICAL);dock.setGravity(Gravity.TOP);
        dock.setVisibility(GONE);
        queueRows=row();queueRows.setOrientation(VERTICAL);
        queueScroll=windowUi.queueScroll();
        queueScroll.addView(queueRows,-1,-2);
        content.addView(dock,-1,-2);
        nav=windowUi.tabs();
        nav.setBackgroundColor(BG);
        navStrip=windowUi.tabStrip();
        navStrip.setFillViewport(true);
        navStrip.setHorizontalScrollBarEnabled(false);
        navStrip.addView(nav,-2,-1);
        if(playback!=null)navigationUi.showNav(false);
        content.addView(navStrip,-1,dp(PhoneNavigation.NAV_HEIGHT_DP));
        post(transportUi.tick);
    }
    // Reserve the video before measuring the weighted feed. A size change during layout
    // is too late: the spacer can otherwise keep the previous picture-in-picture height.
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        windowUi.prepareMeasure(widthSpec,heightSpec);
        super.onMeasure(widthSpec,heightSpec);
        if(windowUi.collapseChannelPanel())super.onMeasure(widthSpec,heightSpec);
    }
    static int videoHeight(int width,int height,int bars){
        return Math.max(0,Math.min(width*9/16,Math.max(0,height-bars)));
    }
    private final com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener accountListener=
        account->post(this::accountUpdated);
    private void accountUpdated(){
        if(!isAttachedToWindow())return;
        boolean changed=accountSession.ownerChanged();
        if(!accountSession.checkLock() && changed && playback==null)navigationUi.display(pages.visit(navigation.page(0),""));
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().addAccountListener(accountListener);
    }
    String boundOwner(){return owner;}
    String sessionOwner(){
        return options.prefs.activeScope()+":"+com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.accountKey(
            com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount());
    }

    String flag(boolean value){return PhoneActionSheet.flag(value);}
    void button(LinearLayout l,String name,Runnable click) {
        TextView text=label(name,16,-1);
        if(l==feed || l==lockPanel || l==channelPanel)rowIcon(text,name,dp(22),dp(12));
        PhoneUi.actionRow(text,click);l.addView(text,-1,-2);
    }
    void menu(String title,String[] names,Choice callback){menus.menu(title,names,callback);}
    void notice(String message){
        if(isAttachedToWindow())settingsUi.notice(message);
    }

    public static com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView dialog(Activity host) {
        return new PhoneOptions(host);
    }
    boolean flag(String name){return preferences.enabled(name);}
    void readCardOptions(){settingsUi.readCardOptions();}

    MobileSettingsPages settingsDialog(boolean create){return settingsUi.settingsDialog(create);}
    void refreshCurrentPage(){
        if(pages.current==null)return;
        resizeAnchor=null;
        navigationUi.rememberPage();
        navigationUi.display(pages.current!=null?pages.current:pages.visit(navigation.page(0),""));
    }
    void refreshSearchControls(){searchUi.refreshSearchControls();}
    public static void chat(Activity host,com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver receiver){
        PhoneScreen screen=host.findViewById(android.R.id.content).findViewWithTag("mobileRoot");
        if(screen==null)return;
        if(screen.discussionUi.chatReceiver!=null)screen.discussionUi.chatReceiver.setCallback(null);
        screen.discussionUi.chatReceiver=receiver;
        if(receiver!=null)screen.discussionUi.openChat();
        else if(screen.chatOpen)screen.discussionUi.closeChat(true);
    }
    void refreshSponsor(){settingsUi.refreshSponsor();}
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility!=VISIBLE){
            if(profileUi.watchTime!=null)profileUi.watchTime.stop();
            PhoneNotice.background(host);
            returningFromCast=false;
        }else if(mini!=null && !inPip && lockPanel==null && owner.equals(sessionOwner())){
            // Attach the mini surface for the first browser frame, before focus and the next transport tick.
            PlaybackView local=presenter.getPlayer();
            if(local!=null && local.isEngineBlocked())transportUi.syncMini(local,local.getVideo(),NearbyLink.casting());
        }
        if(playerWindow.transition!=null)playerWindow.transition.reset();
    }
    void chooseQueuePlaylist(String title,String[] names,int count,Choice callback){videoActions.chooseQueuePlaylist(title,names,count,callback);}
    void playlistUpdated(String id){videoActions.playlistUpdated(id);}
    boolean localQueueActive(){return queueUi.localQueueActive();}
    void queue(){queueUi.queue();}
    boolean compactTransport(){
        PlaybackView active=presenter.getPlayer();
        return playback==null && active!=null && active.isEngineBlocked() && active.isEngineInitialized() && flag("hideMini");
    }
    static void commentAuthor(View portrait,CommentItem item){PhoneDiscussion.commentAuthor(portrait,item);}

    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)castFallback=false;
        playbackLifecycle.focusChanged(focused);
        if(focused){
            if(playerWindow.transition!=null)playerWindow.transition.reset();
            if(fullScreen && !inPip)playerWindow.immersive();
            PhoneNotice.foreground(host);
            settingsUi.readCardOptions();
            String request=host instanceof BrowseActivity?((BrowseActivity)host).takeCastRequest():null;
            if(accountSession.checkLock())return;
            PhoneCastService.attach(host);
            if(mini!=null){removeCallbacks(transportUi.tick);post(transportUi.tick);}
            if(options!=null && accountSession.ownerChanged())navigationUi.display(pages.visit(navigation.page(0),""));
            else if(searchUi.historyPage() && pages.current!=null && pages.current.searched && (loading==null || loading.isDisposed())){
                historyUi.renderHistory();
                historyUi.historyFooter(pages.current);
                if(pages.current.shouldRefreshHistory(false))historyUi.refreshRecentHistory(pages.current);
            }
            if(navigation!=null){
                PhoneTabs savedTabs=new PhoneTabs(preferences.read("tabs",""));
                if(!navigation.save().equals(savedTabs.save())){
                    navigation=savedTabs;
                    navigationUi.tabs();
                }
            }
            if(PhoneCastService.currentRequest(request)){
                JSONObject item=NearbyLink.state().optJSONObject("current");
                if(item!=null && !item.optString("id").isEmpty())castingUi.castNowPlaying(PhonePlaybackState.unpack(item));
            }
        }
    }
    @Override protected void onDetachedFromWindow() {
        profileUi.closeWatchTime();
        if(discussionUi.commenter!=null)discussionUi.commenter.dismiss();
        watchPage.commentPreview.clear();
        discussionUi.detach();
        if(settingsPages!=null)settingsPages.dismiss();
        if(castingUi.remoteCard!=null)castingUi.remoteCard.dismiss();
        if(castPage!=null)castPage.dismiss();
        queueUi.queueRequests.clear();queueUi.detailsRequests.clear();
        if(playerWindow.transition!=null)playerWindow.transition.reset();
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().removeAccountListener(accountListener);
        channelUi.hideChannels();
        feedWindow.cancelPendingWork();
        removeCallbacks(transportUi.tick);
        if(playlists!=null)playlists.dispose();
        branding.dispose();
        if(loading!=null)loading.dispose();
        super.onDetachedFromWindow();
    }
}
