package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;
import com.liskovsoft.smartyoutubetv2.common.utils.PlaybackTime;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.app.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.*;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorPanel;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorAdvanced;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.RuleSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.CatalogSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.BackupSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.ServiceSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorAccount;
import android.graphics.*;
import android.view.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import android.widget.*;
import android.text.TextUtils;
import android.os.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.*;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;
import java.util.*;
import org.json.*;

// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
public final class PhoneScreen extends LinearLayout {
    private static final int BG=0xff0b0c10, INK=0xffdedfe4, RED=0xffff0033;
    private static java.lang.ref.WeakReference<PhoneScreen> browser=new java.lang.ref.WeakReference<>(null);
    private PhoneMini mini;
    private boolean inPip;
    private java.lang.ref.WeakReference<PlaybackView> lockedPlayer;
    private final MiniPipSession miniPip=new MiniPipSession();

    // Android can report PiP exit before onStop. Only a return to the foreground
    // distinguishes an expansion from a dismissal in that callback order.
    static final class MiniPipSession {
        private boolean pending;
        void changed(boolean enabled){if(enabled)pending=true;}
        void resumed(){pending=false;}
        boolean stopped(){
            boolean dismiss=pending;
            pending=false;
            return dismiss;
        }
    }
    private final Activity host;
    private final PlaybackActivity playback;
    private final PlaybackPresenter presenter;
    private final FeedOptions options;
    private final CastIcon cast;
    private final ScrollView scroll;
    private final HomePull pull;
    private final PhoneOffline connection;
    private boolean waitingForNetwork;
    private long checkConnectionAt;
    private final PhoneFeedLayout feed;
    private final LinearLayout nav, transport;
    private final HorizontalScrollView navStrip, headerStrip;
    private final QueueDock dock;
    private final LinearLayout queueRows;
    private final ScrollView queueScroll;
    private boolean expanded;
    private boolean holdingQueueRow, queueUpdatePending;
    private final PhonePlaybackState controlsState = new PhonePlaybackState();
    private PhonePlaybackState.Queue renderedQueue;
    private int pendingQueueOffset=-1,pendingRowHeight;
    private Video queueCurrent;
    private PhoneCastBar castBar;
    private String castCount;
    private final Map<Video,Integer> queueItems=new IdentityHashMap<>();
    private Video playingRow;
    private Runnable refreshPlayingRow;
    private int editableRows;
    private final PhoneFeed.Rows videos=new PhoneFeed.Rows();
    private final Set<String> ids=new HashSet<>();
    private Disposable loading, playlists, channelRequest;
    private PhoneFeed.Branding branding=new PhoneFeed.Branding();
    private final LinearLayout channelPanel;
    private HorizontalScrollView channelStrip;
    private final List<MediaItem> subscriptions=new ArrayList<>();
    private long channelsRevision,channelsFetchedAt;
    private static long subscriptionRevision(){
        return com.liskovsoft.youtubeapi.actions.ActionsServiceWrapper.subscriptionRevision();
    }
    private final ArrayDeque<Video> pendingCards=new ArrayDeque<>();
    private boolean compactCards;
    private interface CardRenderer {void update(boolean artwork);}
    private final Map<String,CardRenderer> renderers=new LinkedHashMap<>();
    private PhoneTabs navigation;
    private long downloadsRevision;
    private TextView transfer;
    private PhonePages pages=new PhonePages();
    private PhonePages.Position restore,resizeAnchor;
    private int resizeScroll;
    private String owner;
    private WatchTime watchTime;
    private Dialog watchDialog;
    private PlaybackView reminderPlayer;
    private Video reminderVideo;
    private long reminderRevision;
    private int page=-1;
    private String query="", filters="";
    private boolean first;
    private View videoSurface;
    private PhonePlayerOverlay spacer;
    private LinearLayout header, standardHeader, belowVideo;
    private FrameLayout castSlot;
    private ImageView profileShortcut;
    private boolean profileBound;
    private ImageView fullButton, captionsButton;
    private boolean fullScreen, remotePlayer, returningFromCast, castFallback;
    private Object handoffSession;
    private int previousOrientation, previousUi;
    private final Rect insets=new Rect();
    private TextView title, time;
    private TextView speedButton;
    private PhoneAutoplay autoplayButton;
    private boolean syncingAutoplay;
    private float displayedSpeed;
    private ImageView pause;
    private TimelineSeek seek;
    private ImageView localChapters;
    private long elapsedSecond=-1,durationSecond=-1;
    private String elapsedLabel;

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
            screen.mini=new PhoneMini(a,screen::restoreLocalPlayer);
            root.addView(screen.mini,-1,-1);
            a.setContentView(root);
        }
        else {
            screen.videoSurface=((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);
            a.addContentView(screen,new ViewGroup.LayoutParams(-1,-1));
        }
        if(screen.checkLock())return true;
        int firstPage=screen.navigation.page(0);
        screen.show(screen.playback!=null && firstPage==PhoneTabs.DOWNLOADS?0:firstPage,"");
        return true;
    }
    private static PhoneScreen find(Activity host){
        View content=host.findViewById(android.R.id.content);
        return content==null?null:content.findViewWithTag("mobileRoot");
    }
    private boolean homeMode(int mode){
        return options.player.effectiveBackgroundMode()==mode &&
                options.player.effectiveShortcut(GeneralData.instance(host))!=GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK;
    }
    public static boolean leave(Activity host){
        // Changing focus to the other pane is not a request to collapse this one.
        if(Build.VERSION.SDK_INT>=24 && host.isInMultiWindowMode() && !host.isInPictureInPictureMode())return false;
        PhoneScreen screen=find(host);
        if(screen!=null && screen.retainingPlayer())return false;
        if(screen!=null && locked(host)){
            screen.rememberLockedPlayer();
            return false;
        }
        if(screen==null || Build.VERSION.SDK_INT<26 || screen.inPip || NearbyLink.casting()
            || !host.getPackageManager().hasSystemFeature("android.software.picture_in_picture"))return false;
        if(!screen.homeMode(PlayerData.BACKGROUND_MODE_PIP))return false;
        PlaybackView player=screen.presenter.getPlayer();
        if(player==null || !player.isEngineInitialized() || !player.getPlayWhenReady()
            || screen.mini!=null && screen.mini.getVisibility()!=VISIBLE)return false;
        try{
            android.app.PictureInPictureParams.Builder params=new android.app.PictureInPictureParams.Builder()
                .setAspectRatio(new android.util.Rational(16,9));
            Rect bounds=new Rect();
            View source=screen.mini!=null?screen.mini.pictureView():screen.videoSurface;
            if(source!=null && source.getGlobalVisibleRect(bounds))params.setSourceRectHint(bounds);
            boolean entered=host.enterPictureInPictureMode(params.build());
            if(entered)pip(host,true);
            return entered;
        }catch(IllegalStateException|IllegalArgumentException|SecurityException ignored){return false;}
    }
    public static void pip(Activity host,boolean enabled){
        PhoneScreen screen=find(host);
        if(screen==null)return;
        screen.lockedPlayer=null;
        screen.inPip=enabled;
        if(screen.mini!=null){
            screen.miniPip.changed(enabled);
            screen.mini.pip(enabled);
        }
        else {
            screen.applyPlayerInsets();
            if(!enabled && screen.fullScreen)screen.immersive();
            screen.requestLayout();
        }
        screen.setVisibility(enabled?INVISIBLE:VISIBLE);
    }
    private static boolean locked(Activity host){
        PowerManager power=(PowerManager)host.getSystemService(Activity.POWER_SERVICE);
        KeyguardManager guard=(KeyguardManager)host.getSystemService(Activity.KEYGUARD_SERVICE);
        return power!=null && !power.isInteractive() || guard!=null && guard.isKeyguardLocked();
    }
    private PlaybackView playingLocal(){
        if(inPip || miniPip.pending || NearbyLink.casting())return null;
        PlaybackView player=presenter.getPlayer();
        return player!=null && player.isEngineInitialized() && player.getPlayWhenReady()?player:null;
    }
    private void rememberLockedPlayer(){
        PlaybackView player=playingLocal();
        lockedPlayer=player==null?null:new java.lang.ref.WeakReference<>(player);
    }
    private boolean retainingPlayer(){
        PlaybackView previous=lockedPlayer==null?null:lockedPlayer.get();
        return previous!=null && previous==playingLocal();
    }
    // A notification can briefly resume us behind the keyguard and stop us after unlock.
    // Carry the lock across that one stop, only for the same still-playing local player.
    public static boolean keepOnLock(Activity host){
        if(host==null || host.isFinishing() || host.isChangingConfigurations() || NearbyLink.casting())return false;
        PhoneScreen screen=find(host);
        if(locked(host)){
            if(screen!=null)screen.rememberLockedPlayer();
            return true;
        }
        if(screen==null || screen.lockedPlayer==null)return false;
        boolean keep=screen.retainingPlayer();
        screen.lockedPlayer=null;
        return keep;
    }
    public static void resumed(Activity host){
        PhoneScreen screen=find(host);
        if(screen!=null){
            screen.miniPip.resumed();
            audioOnly(screen.presenter.getPlayer(),false);
        }
    }
    private static void audioOnly(PlaybackView player,boolean hidden){
        if(player instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)player).soundOnly(hidden);
    }
    public static void stopped(Activity host,boolean externalLeave){
        PhoneScreen screen=find(host);
        if(screen==null || screen.mini==null || host.isChangingConfigurations() || keepOnLock(host))return;
        if(screen.miniPip.stopped() || screen.inPip){
            screen.mini.dismissPip();
            pip(host,false);
        }else if(externalLeave && !NearbyLink.casting()){
            PlaybackView player=screen.presenter.getPlayer();
            if(player==null || !player.isEngineInitialized() || !player.isEngineBlocked())return;
            if(screen.homeMode(PlayerData.BACKGROUND_MODE_SOUND))audioOnly(player,true);
            else {
                if(player.getVideo()!=null && player.getVideo()==screen.presenter.getVideo())screen.presenter.onPauseClicked();
                player.setPlayWhenReady(false);
            }
        }
    }
    private void browse(int target){
        if(target==0 && homeFeed() && owner.equals(sessionOwner())){
            if(checkLock())return;
            if(expanded)expandQueue(false);
            closeSearch(false);
            restore=resizeAnchor=null;
            pages.current.position=null;
            // A zero-velocity fling settles at its starting Y. Stop momentum at the new position.
            scroll.scrollTo(0,0);
            scroll.fling(0);
            if(pages.current.feed.start>0){
                pages.current.feed.start=0;
                renderWindow();
            }
            return;
        }
        PhoneScreen parent=browser.get();
        if(playback!=null && parent!=null && parent.isAttachedToWindow() && !parent.host.isFinishing() && !NearbyLink.casting()){
            parent.selectPage(target);
            minimise();
        }else selectPage(target);
    }
    private void selectPage(int target){
        if(target==3 && page==3){
            rememberPage();
            display(pages.current,false,true);
        }else show(target,"");
    }
    public static boolean back(Activity a) {
        PhoneScreen screen=a.findViewById(android.R.id.content).findViewWithTag("mobileRoot");
        if(screen==null)return false;
        if(screen.lockPanel!=null)return false;
        if(screen.fullScreen){screen.fullScreen(false);return true;}
        if(screen.expanded){screen.expandQueue(false);return true;}
        if(screen.selectingDownloads){screen.selectDownloads(false);return true;}
        if(screen.chatOpen){screen.closeChat(true);return true;}
        if(screen.searchPanel.getVisibility()==VISIBLE && !screen.searchPage()){
            screen.closeSearch();
            return true;
        }
        if(!screen.pages.hasParent()){
            if(screen.playback!=null)return screen.collapse();
            if(screen.page==screen.navigation.page(0) && screen.query.isEmpty())return false;
        }
        screen.rememberPage();
        screen.backToPage(screen.navigation.page(0));
        return true;
    }
    private int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    static abstract class QueueDock extends LinearLayout {
        private final int slop,threshold;
        private float startX,startY;
        private boolean tracking,wasOpen,claimed,waitingForTop;
        private float downY;
        private int low,high,current,originHeight;
        private boolean snapTarget;
        private LayoutParams natural;
        private android.animation.ValueAnimator snap;

        QueueDock(android.content.Context context){
            super(context);
            slop=ViewConfiguration.get(context).getScaledTouchSlop();
            threshold=Math.max(slop*2,Math.round(40*getResources().getDisplayMetrics().density));
        }
        abstract boolean isOpen();
        abstract boolean canSwipe(float y);
        abstract void showQueue(boolean open);
        abstract int collapsedHeight();
        boolean ownsDrag(){return claimed;}
        abstract int expandedHeight();
        void revealFeed(){}

        private void resize(int height){
            current=Math.max(low,Math.min(high,height));
            setLayoutParams(new LayoutParams(-1,current));
        }

        private void cancelSnap(){
            if(snap!=null){
                snap.removeAllUpdateListeners();
                snap.removeAllListeners();
                snap.cancel();
                snap=null;
            }
        }

        void finish(boolean open){
            tracking=false;
            cancelSnap();
            if(natural!=null){
                setLayoutParams(natural);
                natural=null;
                showQueue(open);
            }
        }

        void settle(boolean open){
            if(!YourTubeMotion.enabled(this)){finish(open);return;}
            snapTarget=open;
            snap=android.animation.ValueAnimator.ofInt(current,open?high:low);
            snap.setDuration(180);
            snap.setInterpolator(YourTubeMotion.SETTLE);
            snap.addUpdateListener(a->resize((int)a.getAnimatedValue()));
            snap.addListener(new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(android.animation.Animator animation){finish(open);}
            });
            snap.start();
        }

        @Override protected void onDetachedFromWindow(){
            finish(wasOpen);
            super.onDetachedFromWindow();
        }

        // Raw coordinates stay stable as resizing moves the dock under the finger.
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                startX=event.getRawX();startY=event.getRawY();
                if(snap!=null){
                    // Re-grab at the displayed height. A tap resumes the pending snap.
                    cancelSnap();
                    originHeight=current;
                    wasOpen=snapTarget;
                    tracking=claimed=true;
                    return true;
                }
                claimed=false;
                wasOpen=isOpen();
                super.dispatchTouchEvent(event);
                downY=event.getY();
                tracking=canSwipe(downY);
                waitingForTop=wasOpen && !tracking;
                return true;
            }
            if(snap!=null || (claimed && !tracking))return true;
            if(action==MotionEvent.ACTION_POINTER_DOWN || action==MotionEvent.ACTION_CANCEL){
                tracking=waitingForTop=false;
                if(claimed){
                    settle(wasOpen);
                    return true;
                }
            }
            if(tracking && (action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP)){
                float dx=Math.abs(event.getRawX()-startX);
                float dy=event.getRawY()-startY;
                float travel=wasOpen?dy:-dy;
                if(!claimed && (travel<=-slop || (dx>=slop && dx>=Math.abs(dy))))tracking=false;
                if(!claimed && tracking && travel>=slop && travel>dx){
                    claimed=true;
                    MotionEvent cancel=MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    low=wasOpen?collapsedHeight():getVisibility()==GONE?0:getHeight();
                    if(!wasOpen)showQueue(true);
                    if(!isOpen()){tracking=false;return true;}
                    high=Math.max(low,wasOpen?getHeight():expandedHeight());
                    originHeight=wasOpen?high:low;
                    natural=(LayoutParams)getLayoutParams();
                    revealFeed();
                }
                if(claimed){
                    resize(originHeight-Math.round(dy));
                    if(action==MotionEvent.ACTION_UP){
                        tracking=false;
                        settle(travel>=threshold?!wasOpen:wasOpen);
                    }
                    return true;
                }
            }
            super.dispatchTouchEvent(event);
            // The list consumes the drag up to its first row. Only travel after that
            // point counts towards collapse. A reorder handle keeps its own gesture.
            if(waitingForTop && action==MotionEvent.ACTION_MOVE && canSwipe(downY)){
                waitingForTop=false;
                tracking=true;
                startX=event.getRawX();
                startY=event.getRawY();
            }
            return true;
        }
    }

    private LinearLayout row() {
        LinearLayout l=new LinearLayout(host);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBackgroundColor(BG);
        return l;
    }
    private TextView label(CharSequence text,int sp,int color) {
        TextView t=new TextView(host);
        t.setText(text); t.setTextSize(sp+(options!=null && sp>11 && largeText?2:0)); t.setTextColor(options!=null && options.highContrast && color!=RED?-1:color);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(10),dp(3),dp(10),dp(3));
        t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    private ImageView icon(int id,String name,Runnable click) {
        ImageView i=new ImageView(host);
        i.setImageResource(id);i.setColorFilter(Color.WHITE);i.setContentDescription(name);
        i.setPadding(dp(12),dp(12),dp(12),dp(12));PhoneMotion.responsive(i);i.setOnClickListener(v->click.run());
        return i;
    }
    private void action(LinearLayout l,int id,String name,Runnable r) {l.addView(icon(id,name,r),dp(48),dp(48));}
    private PhoneScreen(Activity a) {
        super(a);host=a;playback=a instanceof PlaybackActivity?(PlaybackActivity)a:null;
        presenter=PlaybackPresenter.instance(a);
        options=new FeedOptions(a);
        readCardOptions();
        owner=sessionOwner();
        PhoneDownloads.initialise(host);
        navigation=new PhoneTabs(read("tabs",""));
        setTag("mobileRoot");setOrientation(VERTICAL);
        setOnApplyWindowInsetsListener((v,in)->{
            insets.set(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());
            applyPlayerInsets();
            return in;
        });
        header=row();
        // Keep every action reachable on a narrow cover screen, including the
        // optional update and profile buttons. On wider screens the logo flexes.
        LinearLayout top=standardHeader=new LinearLayout(host){
            @Override protected void onMeasure(int width,int height){
                if(MeasureSpec.getMode(width)==MeasureSpec.UNSPECIFIED){
                    int visible=0;
                    for(int i=0;i<getChildCount();i++)if(getChildAt(i).getVisibility()!=GONE)visible++;
                    width=MeasureSpec.makeMeasureSpec(visible*dp(48)+dp(44),MeasureSpec.EXACTLY);
                }
                super.onMeasure(width,height);
            }
        };
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(a);logo.setImageResource(R.mipmap.yourtube_wordmark);
        logo.setScaleType(ImageView.ScaleType.FIT_START);logo.setPadding(dp(14),dp(10),0,dp(10));
        logo.setContentDescription("YourTube Home");
        // Enter can return keyboard focus to the first button. Keep the wordmark transparent.
        if(Build.VERSION.SDK_INT>=26)logo.setDefaultFocusHighlightEnabled(false);
        logo.setOnFocusChangeListener((v,focused)->{
            if(YourTubeMotion.enabled(v))v.animate().scaleX(focused?1.035f:1f).scaleY(focused?1.035f:1f)
                    .setDuration(150).setInterpolator(YourTubeMotion.SETTLE).start();
            else {v.animate().cancel();v.setScaleX(1f);v.setScaleY(1f);}
        });
        PhoneMotion.responsive(logo);logo.setOnClickListener(v->browse(0));
        top.addView(logo,new LayoutParams(0,dp(50),1));
        updateIcon=icon(R.drawable.phone_tab_downloads,"Update available",this::appUpdates);
        updateIcon.setColorFilter(RED);
        updateIcon.setVisibility(GONE);
        top.addView(updateIcon,dp(48),dp(48));
        action(top,R.drawable.phone_search,"Search",()->{
            if(searchInput!=null && channelStrip!=null && searchInput.getTag()==channelStrip)closeSearch();
            search();
        });
        cast=new CastIcon(a);
        castSlot=castButton(cast);
        top.addView(castSlot,dp(48),dp(48));
        if(playback==null){
            profileShortcut=icon(R.drawable.phone_profile,"Profile",()->browse(PhoneTabs.PROFILE));
            profileShortcut.setColorFilter(null);
            top.addView(profileShortcut,dp(48),dp(48));
        }
        action(top,R.drawable.yt_settings,"Settings",this::settings);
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
            playerTouch();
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
        scroll=new ScrollView(a){
            // A wider window can fit more cards than have been inflated. Retry
            // after the next batch unless the user has scrolled in the meantime.
            private PhonePages.Position waiting;
            private int clampedY;
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                if(waiting!=null && waiting==restore && getScrollY()!=clampedY)restore=null;
                waiting=null;
                // A height change or new batch can unclamp a previously constrained anchor.
                if(restore==null && resizeAnchor!=null && resizeScroll==getScrollY() && !first)
                    restore=resizeAnchor;
                super.onLayout(changed,l,t,r,b);
                if(restore!=null && !first){
                    int y=restore.resolve(feed)+(restore.id==null?0:feed.getTop());
                    boolean resizing=restore==resizeAnchor;
                    scrollTo(0,y);
                    if(resizing)resizeScroll=getScrollY();
                    if(y>getScrollY() && !pendingCards.isEmpty()){
                        clampedY=getScrollY();
                        waiting=restore;
                        prepareMoreCards();
                    }else restore=null;
                }
                scheduleArtwork();
                prepareEarlierRows();
            }
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                scheduleArtwork();
                if(y>oldY)prepareMoreCards();
                else if(y<oldY)prepareEarlierRows();
            }
        };scroll.setBackgroundColor(BG);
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
        feed.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->prepareMoreCards());
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(b-t>ob-ot)prepareMoreCards();
        });
        connection=new PhoneOffline(host,this::retryFeed);
        content.addView(connection.banner,-1,-2);
        pull=playback==null?new HomePull(scroll,new HomePull.Home(){
            public boolean visible(){return page==0 && query.isEmpty() && searchPanel.getVisibility()!=VISIBLE;}
            public boolean loading(){return loading!=null && !loading.isDisposed();}
            public boolean handleOfflinePull(){
                if(!PhoneOffline.disconnected(host))return false;
                if(loading!=null)loading.dispose();
                // Pull at the top supersedes a previous footer retry.
                if(footer!=null){feed.removeView(footer);footer=null;}
                retryFeedEnd=false;
                connectionProblem(true);
                return true;
            }
            public void reload(){refreshHome();}
            public int tab(){return !selectingDownloads && query.isEmpty()?navigation.index(page):-1;}
            public int tabCount(){return navigation.size();}
            public void selectTab(int target){show(navigation.page(target),"");}
        }):null;
        content.addView(pull==null?scroll:pull,new LayoutParams(-1,0,1));
        if(playback==null)content.addView(transport,-1,-2);
        dock=new QueueDock(host){
            @Override boolean isOpen(){return expanded;}
            @Override boolean canSwipe(float y){
                return !holdingQueueRow && (!expanded || y<queueScroll.getTop() || !queueScroll.canScrollVertically(-1));
            }
            @Override void showQueue(boolean open){
                expanded=open;
                queue();
            }
            @Override int collapsedHeight(){return castCount!=null?0:dp(56)+dp(1);}
            @Override int expandedHeight(){
                return queueScroll.getLayoutParams().height==0?getHeight()+scroll.getHeight():
                        dp(113)+queueScroll.getLayoutParams().height;
            }
            @Override void revealFeed(){scroll.setVisibility(VISIBLE);}
        };
        dock.setBackgroundColor(BG);
        dock.setOrientation(VERTICAL);dock.setGravity(Gravity.TOP);
        dock.setVisibility(GONE);
        queueRows=row();queueRows.setOrientation(VERTICAL);
        queueScroll=new MenuScrollView(host){
            @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
                // Preserve the visible row, including its fractional offset, as thumbnails resize.
                View firstRow=queueRows.getChildAt(0);
                boolean refreshed=pendingQueueOffset>=0;
                int before=refreshed?pendingRowHeight:firstRow==null?0:firstRow.getHeight();
                int offset=refreshed?pendingQueueOffset:getScrollY();
                super.onLayout(changed,left,top,right,bottom);
                int after=firstRow==null?0:firstRow.getHeight();
                if(before>0 && after>0 && before!=after)offset=Math.round(offset*(float)after/before);
                if(refreshed || before!=after)scrollTo(0,offset);
                if(refreshed){
                    pendingQueueOffset=-1;
                    post(PhoneScreen.this::visibleDetails);
                }
            }
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(queueScroll!=null)visibleDetails();
            }
            private View grip;
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                int action=event.getActionMasked();
                if(action==MotionEvent.ACTION_DOWN){
                    grip=null;
                    android.graphics.Rect hit=new android.graphics.Rect();
                    int[] origin=new int[2];
                    getRootView().getLocationOnScreen(origin);
                    for(int i=0;i<queueRows.getChildCount();i++){
                        ViewGroup row=(ViewGroup)queueRows.getChildAt(i);
                        View handle=row.getChildAt(0);
                        if(handle!=null && handle.getTag() instanceof QueueDrag &&
                                handle.getGlobalVisibleRect(hit)){
                            // Preserve the original drag target while narrowing the visible gutter.
                            if(handle.getLayoutDirection()==LAYOUT_DIRECTION_RTL)hit.left=hit.right-dp(48);
                            else hit.right=hit.left+dp(48);
                            if(!hit.contains((int)event.getRawX()-origin[0],(int)event.getRawY()-origin[1]))continue;
                            grip=handle;
                            break;
                        }
                    }
                    holdingQueueRow=grip!=null;
                }
                if(grip==null)return super.dispatchTouchEvent(event);
                // Keep one target for the full gesture even when rows translate
                // across the finger or the enclosing scroll view wants to pan.
                ((QueueDrag)grip.getTag()).onTouch(grip,event);
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
                    grip=null;
                    holdingQueueRow=false;
                    if(queueUpdatePending){
                        queueUpdatePending=false;
                        post(PhoneScreen.this::queue);
                    }
                }
                return true;
            }
            @Override protected void onDetachedFromWindow(){
                if(grip!=null)((QueueDrag)grip.getTag()).reset();
                grip=null;
                holdingQueueRow=false;
                queueUpdatePending=false;
                super.onDetachedFromWindow();
            }
        };
        queueScroll.addView(queueRows,-1,-2);
        content.addView(dock,-1,-2);
        // Keep all optional tabs reachable in narrow windows without shrinking touch targets.
        nav=new LinearLayout(host){
            @Override protected void onMeasure(int width,int height){
                int min=dp(48)*getChildCount();
                if(MeasureSpec.getMode(width)==MeasureSpec.UNSPECIFIED)
                    width=MeasureSpec.makeMeasureSpec(min,MeasureSpec.EXACTLY);
                super.onMeasure(width,height);
            }
        };
        nav.setBackgroundColor(BG);
        navStrip=new HorizontalScrollView(host){
            private View last;
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);
                for(int i=0;i<nav.getChildCount();i++){
                    View tab=nav.getChildAt(i);
                    if(!tab.isSelected())continue;
                    if(changed || tab!=last){
                        int x=Math.min(tab.getLeft(),Math.max(getScrollX(),tab.getRight()-getWidth()));
                        scrollTo(x,0);
                    }
                    last=tab;
                    break;
                }
            }
        };
        navStrip.setFillViewport(true);
        navStrip.setHorizontalScrollBarEnabled(false);
        navStrip.addView(nav,-2,-1);
        if(playback!=null)showNav(false);
        content.addView(navStrip,-1,dp(NAV_HEIGHT_DP));
        post(tick);
    }
    // Reserve the video before measuring the weighted feed. A size change during layout
    // is too late: the spacer can otherwise keep the previous picture-in-picture height.
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=Math.max(0,MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight());
        int usable=MeasureSpec.getSize(heightSpec)-getPaddingTop()-getPaddingBottom();
        if(playback!=null){
            // Below 300 dp the queue, video controls and a tappable row need
            // the toolbar's space. Restore it on resize or queue dismissal.
            boolean tight=usable<dp(300) && dock.getVisibility()==VISIBLE && dock.getChildCount()>0;
            header.setVisibility(!fullScreen && !inPip && (remotePlayer || channelHeader!=null && !tight)?VISIBLE:GONE);
            transport.setVisibility(channelHeader!=null && !remotePlayer?GONE:VISIBLE);
        }
        if(channelHeader!=null && width>0){
            // Keep uploads reachable alongside the player, keyboard or miniplayer.
            int reserve=playback!=null?dp(176):dp(80);
            if(getResources().getConfiguration().fontScale>1.3f)reserve+=dp(100);
            if(searchPanel.getVisibility()==VISIBLE)reserve+=dp(112);
            channelHeader.fit(width,Math.max(1,usable-reserve));
        }
        if(!queueOnCastPage())sizeQueue(width);
        // A fold can change the column count repeatedly before the window settles.
        // Retain the original card, even when it moves into the second column.
        if(width>0 && feed.getWidth()>0 && width!=feed.getWidth() && restore==null && !first &&
                playback==null && !chatOpen && (scroll.getScrollY()>0 || resizeAnchor!=null)){
            if(resizeAnchor==null || resizeScroll!=scroll.getScrollY())resizeAnchor=capturePosition();
            restore=resizeAnchor;
        }
        if(videoSurface!=null && spacer!=null){
            int height=MeasureSpec.getSize(heightSpec)-getPaddingTop()-getPaddingBottom();
            int childWidth=MeasureSpec.makeMeasureSpec(Math.max(0,width),MeasureSpec.EXACTLY);
            int top=header.getVisibility()==VISIBLE?dp(52):0;
            int used=top+dp(NAV_HEIGHT_DP);
            channelPanel.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
            for(int i=0;i<2;i++){
                View panel=i==0?searchPanel:channelPanel;
                if(panel.getVisibility()==GONE)continue;
                panel.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                used+=panel.getMeasuredHeight();
            }
            boolean typing=searchPanel.getVisibility()==VISIBLE;
            int room=videoHeight(width,height,used+dp(typing?120:136));
            int videoHeight=fullScreen?height:remotePlayer?0:
                    typing && room<dp(160)?0:Math.min(height,Math.max(room,Math.min(dp(176),height-used-dp(72))));
            // Two action rows, the centre transport and timeline need 174 dp.
            // On the watch page there is no bottom navigation to reserve.
            if(channelHeader==null && !typing && !expanded && !fullScreen && !remotePlayer && nav.getVisibility()==GONE){
                int free=height-top-dp(48);
                if(!inPip && dock.getVisibility()==VISIBLE && dock.getChildCount()>0){
                    dock.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                    free-=dock.getMeasuredHeight();
                }
                videoHeight=Math.min(Math.max(dp(176),videoHeight),Math.max(0,free));
            }
            if(channelHeader!=null && !fullScreen && !remotePlayer && !inPip && !typing && !expanded){
                // The local player has no navigation bar. Give its controls two
                // rows plus the seek target, leaving room for a collapsed queue.
                int free=height-used+dp(NAV_HEIGHT_DP);
                if(dock.getVisibility()==VISIBLE && dock.getChildCount()>0){
                    dock.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                    free-=dock.getMeasuredHeight();
                }
                if(free<dp(174)){
                    free+=channelPanel.getMeasuredHeight();
                    channelPanel.getLayoutParams().height=0;
                }
                videoHeight=Math.min(Math.max(dp(126),videoHeight),Math.max(0,free-dp(48)));
            }
            if(expanded && !fullScreen && !queueOnCastPage() && queueScroll.getParent()==dock && queueScroll.getLayoutParams().height==0){
                int chrome=dock.getPaddingTop()+dock.getPaddingBottom();
                for(int i=0;i<dock.getChildCount();i++){
                    View child=dock.getChildAt(i);
                    if(child==queueScroll || child.getVisibility()==GONE)continue;
                    LayoutParams lp=(LayoutParams)child.getLayoutParams();
                    if(lp.height<0)child.measure(childWidth,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                    chrome+=(lp.height>=0?lp.height:child.getMeasuredHeight())+lp.topMargin+lp.bottomMargin;
                }
                int fixed=used-(nav.getVisibility()==GONE?dp(NAV_HEIGHT_DP):0);
                if(channelHeader!=null && height-fixed-chrome<dp(174)){
                    fixed-=channelPanel.getMeasuredHeight();
                    channelPanel.getLayoutParams().height=0;
                }
                int available=Math.max(0,height-fixed-chrome);
                // Keep a whole queue row when the two control rows fit. In shorter
                // panes leave a tappable row and at least one transport row plus seek.
                int row=Math.max(dp(48),Math.min(queueHeight(),available-dp(126)));
                // Below this height the expanded queue takes over the pane until collapsed.
                int roomForPlayer=available<dp(78)+dp(48)?0:available-row;
                videoHeight=Math.min(roomForPlayer,Math.max(dp(176),videoHeight));
            }
            spacer.getLayoutParams().height=Math.max(0,videoHeight);
            int inset=inPip || fullScreen?0:top+getPaddingTop();
            int size=inPip || fullScreen?LayoutParams.MATCH_PARENT:Math.max(0,videoHeight);
            FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)videoSurface.getLayoutParams();
            int left=inPip || fullScreen?0:getPaddingLeft();
            int right=inPip || fullScreen?0:getPaddingRight();
            if(params.height!=size || params.topMargin!=inset || params.leftMargin!=left || params.rightMargin!=right){
                params.height=size;
                params.topMargin=inset;
                params.leftMargin=left;
                params.rightMargin=right;
                videoSurface.setLayoutParams(params);
            }
        }
        // The sheet shares height with the header, search, channel bar and transport.
        boolean hideBrowseHeader=false;
        if(playback==null){
            transport.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
            channelPanel.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
            searchPanel.getLayoutParams().height=LayoutParams.WRAP_CONTENT;
        }
        boolean hideNav=false;
        if(expanded && queueScroll.getParent()==dock && queueScroll.getLayoutParams().height>0
                && MeasureSpec.getMode(heightSpec)!=MeasureSpec.UNSPECIFIED){
            int remaining=MeasureSpec.getSize(heightSpec)-getPaddingTop()-getPaddingBottom()-dp(114);
            int w=MeasureSpec.makeMeasureSpec(Math.max(0,MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight()),MeasureSpec.EXACTLY);
            for(int i=0;i<getChildCount();i++){
                View child=getChildAt(i);
                LayoutParams lp=(LayoutParams)child.getLayoutParams();
                if(child==dock || (playback==null && (child==header || child==navStrip)) || child.getVisibility()==GONE || lp.weight>0)continue;
                if(lp.height<0)child.measure(w,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                remaining-=(lp.height>=0?lp.height:child.getMeasuredHeight())+lp.topMargin+lp.bottomMargin;
            }
            // Keep queue rows reachable when the cast controls consume the landscape feed space.
            if(playback==null){
                remaining-=navStrip.getLayoutParams().height;
                // In short landscape windows the channel strip can consume the entire
                // scrollable area. Restore its natural height on the next measure.
                if(remaining<dp(48) && channelPanel.getVisibility()==VISIBLE){
                    remaining+=channelPanel.getMeasuredHeight();
                    channelPanel.getLayoutParams().height=0;
                }
                if(remaining<dp(48) && searchPanel.getVisibility()==VISIBLE){
                    remaining+=searchPanel.getMeasuredHeight();
                    searchPanel.getLayoutParams().height=0;
                }
                if(remaining<dp(48)){
                    remaining+=navStrip.getLayoutParams().height;
                    hideNav=true;
                }
                // On a very shallow split screen a second transport can crowd out every row.
                // The queue close button restores the transport without interrupting playback.
                if(remaining<dp(48) && transport.getVisibility()==VISIBLE){
                    remaining+=transport.getMeasuredHeight();
                    transport.getLayoutParams().height=0;
                }
                int bar=header.getLayoutParams().height;
                hideBrowseHeader=remaining-bar<dp(48);
                if(!hideBrowseHeader)remaining-=bar;
            }
            int preview=Math.min(dp(36),Math.max(0,remaining-queueHeight()));
            int available=Math.min(MeasureSpec.getSize(heightSpec)/2,Math.max(0,remaining-preview));
            queueScroll.getLayoutParams().height=Math.max(1,Math.min(available,queueHeight()*queueRows.getChildCount()));
            queueScroll.setVisibility(available>0?VISIBLE:GONE);
        }
        if(playback==null){
            header.setVisibility(hideBrowseHeader?GONE:VISIBLE);
            showNav(!hideNav);
        }
        super.onMeasure(widthSpec,heightSpec);
        // On a shallow split screen a wrapped cast bar can use the last
        // available row. About remains available through the channel menu.
        if(channelHeader!=null && !expanded && !fullScreen && !inPip && scroll.getMeasuredHeight()<dp(48)
                && channelPanel.getMeasuredHeight()>0 && (playback==null || remotePlayer || searchPanel.getVisibility()==VISIBLE)){
            channelPanel.getLayoutParams().height=0;
            super.onMeasure(widthSpec,heightSpec);
        }
    }
    static int videoHeight(int width,int height,int bars){
        return Math.max(0,Math.min(width*9/16,Math.max(0,height-bars)));
    }
    private void showNav(boolean visible){
        navStrip.setVisibility(visible?VISIBLE:GONE);
        nav.setVisibility(navStrip.getVisibility());
    }
    private static final int NAV_HEIGHT_DP=52;
    private static final String[] TAB_NAMES={"Home","Subscriptions","Playlist","History","","","","Downloads","","","","Shorts","Profile","Trending"};
    private static final int[] TAB_ICONS={R.drawable.phone_tab_home,R.drawable.phone_tab_subs,R.drawable.phone_tab_queue,
            R.drawable.phone_tab_history,0,0,0,R.drawable.phone_tab_downloads,0,0,0,R.drawable.phone_shorts,R.drawable.phone_profile,R.drawable.phone_trending};
    private int highlightedTab=-1;
    private void tabs() {
        if(profileShortcut!=null){
            boolean show=navigation.index(PhoneTabs.PROFILE)<0 && page!=PhoneTabs.PROFILE;
            profileShortcut.setVisibility(show?VISIBLE:GONE);
            if(show && !profileBound){
                profileIcon(profileShortcut);
                profileBound=true;
            }
        }
        nav.removeAllViews();
        int previous=highlightedTab;
        highlightedTab=-1;
        int[] filled={R.drawable.phone_tab_home_active,R.drawable.phone_tab_subs_active,R.drawable.phone_tab_queue_active,
            R.drawable.phone_tab_history_active,0,0,0,R.drawable.phone_tab_downloads_active,0,0,0,R.drawable.phone_shorts,R.drawable.phone_profile,R.drawable.phone_trending};
        for(int j=0;j<navigation.size();j++) {
            int i=navigation.page(j);
            LinearLayout item=row();item.setOrientation(VERTICAL);item.setGravity(Gravity.CENTER);
            boolean selected=page==i && query.isEmpty() || page==HistorySearch.PAGE && i==3
                    || i==2 && (page==PhonePages.PLAYLIST_RESULTS || page==6);
            item.setSelected(selected);
            ImageView icon=new ImageView(host);
            icon.setImageResource(selected?filled[i]:TAB_ICONS[i]);
            if(i==PhoneTabs.PROFILE)profileIcon(icon);
            // These destinations use the same artwork in both states, including the account photo.
            boolean highlight=selected && filled[i]==TAB_ICONS[i];
            if(highlight){
                icon.setBackground(pill(0xff34353a,16));
                icon.setPadding(dp(8),dp(4),dp(8),dp(4));
            }
            if(selected){
                highlightedTab=i;
                if(previous!=-1 && previous!=i)YourTubeMotion.select(icon);
            }
            else icon.setAlpha(.85f);
            item.addView(icon,dp(highlight?40:24),dp(highlight?32:24));
            item.setContentDescription(TAB_NAMES[i]);
            if(Build.VERSION.SDK_INT>=26)item.setTooltipText(TAB_NAMES[i]);
            PhoneMotion.responsive(item);item.setOnClickListener(v->browse(i));nav.addView(item,new LayoutParams(0,-1,1));
        }
    }
    private LinearLayout lockPanel;
    private final com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.AccountChangeListener accountListener=
        account->post(this::accountUpdated);
    private void accountUpdated(){
        if(!isAttachedToWindow())return;
        boolean changed=ownerChanged();
        if(!checkLock() && changed && playback==null)display(pages.visit(navigation.page(0),""));
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().addAccountListener(accountListener);
    }
    private boolean checkLock(){
        boolean locked=!AccountsData.instance(host).isPasswordAccepted();
        if(!locked){
            if(lockPanel==null)return false;
            PhoneDownloads.initialise(host);
            // Focus dispatch walks a snapshot of the parent's child count.
            // Removing this sibling here can make Android visit a null slot.
            View panel=lockPanel;
            ViewGroup parent=(ViewGroup)panel.getParent();
            panel.setVisibility(GONE);
            if(parent!=null)new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                if(panel.getParent()==parent)parent.removeView(panel);
            });
            lockPanel=null;
            setVisibility(VISIBLE);
            display(pages.visit(navigation.page(0),""));
            return true;
        }
        PhoneDownloads.revokeStaleNotices();
        closeWatchTime();
        if(commenter!=null)commenter.dismiss();
        if(lockPanel!=null)return true;
        if(remoteCard!=null)remoteCard.dismiss();
        if(castPage!=null)castPage.dismiss();
        NearbyLink.stop();
        if(playback!=null){playback.finish();return true;}
        if(loading!=null)loading.dispose();
        branding.dispose();
        if(playlists!=null)playlists.dispose();
        hideChannels();
        closeSearch(false);
        resetCards();
        feed.removeAllViews();
        videos.clear();
        pages=new PhonePages();
        if(mini!=null)mini.stop();
        Playlist.instance().clear();
        setVisibility(GONE);
        lockPanel=row();
        lockPanel.setOrientation(VERTICAL);
        lockPanel.setGravity(Gravity.CENTER);
        lockPanel.setPadding(dp(24),dp(40),dp(24),dp(40));
        lockPanel.addView(label("Account locked",22,-1));
        button(lockPanel,"Unlock account",()->AccountSettingsPresenter.instance(host).showCheckPasswordDialog());
        button(lockPanel,"Switch account",()->com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(host).show(true));
        ((ViewGroup)getParent()).addView(lockPanel,-1,-1);
        return true;
    }
    private String sessionOwner(){
        return options.prefs.activeScope()+":"+com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.accountKey(
            com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount());
    }
    private boolean ownerChanged(){
        String active=sessionOwner();
        if(Objects.equals(owner,active))return false;
        closeWatchTime();
        if(commenter!=null)commenter.dismiss();
        NearbyLink.stop();
        clearPreview();
        if(settingsPages!=null)settingsPages.dismiss();
        if(remoteCard!=null)remoteCard.dismiss();
        if(castPage!=null)castPage.dismiss();
        queueRequests.clear();queueRatings.clear();detailsRequests.clear();detailCache.evictAll();
        subscriptions.clear();
        PhoneDownloads.initialise(host);
        if(mini!=null)mini.stop();
        PlaybackView previous=presenter.getPlayer();
        if(previous!=null && previous.isEngineInitialized()){
            previous.setPlayWhenReady(false);
            previous.finishReally();
        }
        Playlist.instance().clear();
        controlsState.invalidate();
        owner=active;
        if(profileShortcut!=null){Glide.with(host.getApplicationContext()).clear(profileShortcut);profileBound=false;}
        navigation=new PhoneTabs(read("tabs",""));
        pages=new PhonePages();
        restore=null;
        return true;
    }
    private PhonePages.Position capturePosition(){
        int y=scroll.getScrollY();
        if(y<feed.getTop())return new PhonePages.Position(y,null,0);
        PhonePages.Position anchor=PhonePages.Position.capture(feed,y-feed.getTop());
        return new PhonePages.Position(y,anchor.id,anchor.offset);
    }
    private void rememberPage(){
        if(ownerChanged() || pages.current==null || page!=pages.current.number || chatOpen)return;
        if(page==1 && channelStrip!=null)pages.current.channelOffset=channelStrip.getScrollX();
        if(!first || page==2 || page==0 && !videos.isEmpty()){
            pages.current.position=restore!=null?restore:capturePosition();
            pages.current.items.clear();
            if(page!=2 && page!=PhoneTabs.DOWNLOADS)pages.current.items.addAll(videos);
        }
    }
    private void show(int target,String q) { show(target,q,null); }
    private void show(int target,String q,PhoneChannelHeader.Data channel) { show(target,q,channel,null); }
    private void show(int target,String q,PhoneChannelHeader.Data channel,MediaItem playlist) {
        resizeAnchor=null;
        rememberPage();
        PhonePages.Page destination=pages.visit(target,q,playlist,navigation);
        if(channel!=null && destination.channel==null)destination.channel=channel;
        display(destination);
    }
    private void display(PhonePages.Page destination){display(destination,false);}
    private void display(PhonePages.Page destination,boolean retry){display(destination,retry,retry);}
    private void display(PhonePages.Page destination,boolean retry,boolean reloadHistory){
        display(destination,retry,reloadHistory,false);
    }
    private void backToPage(int fallback){
        display(pages.back(fallback),false,false,true);
    }
    private void display(PhonePages.Page destination,boolean retry,boolean reloadHistory,boolean returning){
        if(checkLock())return;
        boolean changed=page!=-1 && (page!=destination.number || !TextUtils.equals(query,destination.query));
        boolean topLevel=destination.tab() && navigation.index(destination.number)>=0 && !pages.hasParent();
        resizeAnchor=null;
        if(expanded)expandQueue(false);
        int target=destination.number;
        if(target==1)destination.refreshSubscriptions(subscriptionRevision());
        String q=destination.query;
        restore=destination.position;
        if(playlists!=null)playlists.dispose();
        if(pull!=null)pull.reset();
        clearConnectionProblem();
        downloads.clear();
        pausedDownloads.clear();
        downloadSnapshot=null;
        downloadRows.clear();
        transfers.clear();
        selectedDownloads.clear();
        selectingDownloads=false;
        toolbarCast=null;
        // Reconnecting must not destroy text being edited above the same feed.
        if(!retry || (searchInput!=null && channelStrip!=null && searchInput.getTag()==channelStrip))closeSearch(false);
        if(chatOpen)closeChat(false);
        chatOpen=false;page=target;query=q;tabs();options.read();readCardOptions();filters=options.loadedFilters();
        if(destination.channel!=null)channelToolbar(destination);
        else downloadsToolbar();
        boolean searchable=searchPage();
        boolean guestHistory=historyPage() && !searchable;
        if(searchInput==null && searchable)openSearch();
        hideChannels();
        if(page==1)showChannels(destination);
        if(destination.channel!=null){
            channelHeader=new PhoneChannelHeader(host,flag("large"),options.highContrast);
            channelPanel.setVisibility(VISIBLE);
            channelPanel.addView(channelHeader,-1,-2);
            channelHeader.bind(destination.channel);
            loadChannelInfo(destination);
            channelSubscription(destination);
        }
        if(page==6)playlistNavigation(destination.playlist);
        if(changed && !retry){
            int distance=returning?-dp(28):topLevel?0:dp(32);
            // HomePull's child handles the finger drag. Keep the player and navigation stationary.
            YourTubeMotion.page(pull==null?scroll:pull,distance);
            if(channelPanel.getVisibility()==VISIBLE)YourTubeMotion.page(channelPanel,distance);
        }
        if(loading!=null) loading.dispose();
        branding.dispose();
        resetCards();
        scroll.scrollTo(0,0);
        scroll.fling(0);
        feed.removeAllViews();videos.clear();ids.clear();first=true;
        transfer=null;
        if(page==2 || page==PhonePages.PLAYLIST_RESULTS){
            // The loading logo cannot restore the saved list offset.
            first=true;
            feed.setGravity(Gravity.TOP);
            playlistSearch(q);
            return;
        }
        if(page==PhoneTabs.PROFILE){profilePage(destination);return;}
        if(page==PhoneTabs.DOWNLOADS){
            // Only retry recovery on entry. Progress updates also call downloadPage().
            PhoneDownloads.initialise(host);
            downloadPage();
            return;
        }
        if(historyPage()){
            first=false;
            feed.setGravity(Gravity.TOP);
            if(guestHistory){
                showHistorySignIn();
                return;
            }
            for(Video v:destination.items)if(ids.add(v.videoId))videos.add(v);
            renderHistory();
            if(destination.searched)historyFooter(destination);
            else loadHistory(destination);
            if(destination.shouldRefreshHistory(reloadHistory))refreshRecentHistory(destination);
            return;
        }
        boolean cached=!destination.items.isEmpty();
        if(cached){
            for(Video v:destination.items)if(ids.add(v.videoId))videos.add(v);
            renderWindow();
            if(PhoneOffline.disconnected(host)){connectionProblem(true);return;}
            if(!retry && (!destination.tab() || SystemClock.elapsedRealtime()-destination.feed.fetchedAt<30000))return;
        }else{
            if(PhoneOffline.disconnected(host)){connectionProblem(true);return;}
            feed.setGravity(channelHeader==null?Gravity.CENTER:Gravity.TOP|Gravity.CENTER_HORIZONTAL);
            feed.addView(new LoadingLogo(host),dp(64),dp(64));
        }
        com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
        Observable<List<MediaGroup>> source=target==PhonePages.UPLOADS?api.getGroupObserve(q).map(Collections::singletonList):
            target==6 && destination.playlist!=null?
                (TextUtils.isEmpty(destination.playlist.getChannelId()) && !TextUtils.isEmpty(destination.playlist.getReloadPageKey())?
                    api.getGroupObserve(destination.playlist).map(Collections::singletonList):api.getChannelObserve(destination.playlist)):
            target==4?channelSource(api,destination):!q.isEmpty()?api.getSearchObserve(q):
            target==PhoneTabs.SHORTS?api.getShortsObserve().map(Collections::singletonList):
            target==PhoneTabs.TRENDING?api.getTrendingObserve():
            target==1?api.getSubscriptionsObserve().map(Collections::singletonList):
            homeSource(api);
        loadFeed(source,cached);
    }
    private void loadFeed(Observable<List<MediaGroup>> source,boolean cached){
        PhonePages.Page destination=pages.current;
        boolean[] received={false};
        loading=source.subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(groups->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                if(!received[0]){
                    // Channel sections arrive independently. Do not wait for the final section to render.
                    if(!updateFeed(groups,cached))return;
                    resolveSubscriptionChannel(destination);
                    received[0]=!videos.isEmpty() || !destination.feed.cursors.isEmpty();
                    return;
                }
                int oldCount=videos.size();
                PhoneFeed.Merge incoming=merge(videos,ids);
                for(MediaGroup group:groups){
                    incoming.collect(group);
                    destination.feed.offer(group);
                }
                boolean changedShelf=!incoming.replaced.isEmpty();
                if(!changedShelf && oldCount!=videos.size() && homeFeed() && !first && restore==null){
                    // Initial Home can deliver several small shelves. Keep bound views and
                    // their requests alive, and schedule only the new cards within this page.
                    appendHomeShelf(oldCount);
                }else if(changedShelf || oldCount!=videos.size() && visibleFeed.size()<destination.feed.start+PhoneFeed.SIZE){
                    if(scroll.getScrollY()>0 && restore==null)restore=capturePosition();
                    renderWindow();
                }else{
                    long now=System.currentTimeMillis();
                    for(int i=oldCount;i<videos.size();i++){
                        Video v=videos.get(i);
                        if(visibleInWindow(v,now,null))visibleFeed.add(v);
                    }
                    addFooter();
                }
            },error->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                boolean offline=PhoneOffline.disconnected(host);
                if(offline || ConnectionFailure.isNetwork(error) || (first && page==0 && query.isEmpty()))connectionProblem(offline);
                else if(!cached)empty();
                if(scrollingFeed() && !first && !offline)prepareMoreCards();
            },()->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                if(PhoneOffline.disconnected(host))connectionProblem(true);
                else if(!cached && !received[0] && (page==4 || page==PhonePages.UPLOADS) &&
                        (page==PhonePages.UPLOADS || !destination.channelSourceId().startsWith("video:"))){
                    feed.removeAllViews();
                    feed.setGravity(Gravity.TOP);
                    feed.addView(label("No public videos found for this channel.",15,INK));
                    button(feed,"Refresh",this::retryFeed);
                }else if(!cached && !received[0])empty();
                else if(scrollingFeed())prepareMoreCards();
            });
    }

    private void clearConnectionProblem(){
        waitingForNetwork=false;
        connection.banner.setVisibility(GONE);
    }

    private void connectionProblem(boolean offline){
        waitingForNetwork=offline;
        if(!first){
            if(offline){
                connection.banner.setVisibility(VISIBLE);
                connection.banner.announceForAccessibility(getResources().getString(R.string.yt_phone_offline));
            }else PhoneNotice.show(host,getResources().getString(R.string.yt_unreachable));
            return;
        }
        restore=null;
        feed.removeAllViews();
        feed.setGravity(channelHeader==null?Gravity.CENTER:Gravity.TOP);
        feed.addView(connection.empty(offline,playback==null?()->show(PhoneTabs.DOWNLOADS,""):null),-1,-2);
    }

    private void retryFeed(){
        if(checkLock() || !owner.equals(sessionOwner()))return;
        if(PhoneOffline.disconnected(host)){connectionProblem(true);return;}
        PhoneDownloads.initialise(host);
        // Keep the pending retry until refreshHome or display actually starts.
        if(playlistFeed() && retryFeedEnd)extendFeed();
        else if(!first && page==0 && query.isEmpty() && pull!=null){
            if(retryFeedEnd)extendFeed();
            else if(loading==null || loading.isDisposed())refreshHome();
        }else{
            rememberPage();
            display(pages.current,true);
        }
    }
    private PhoneFeed.Merge merge(PhoneFeed.Rows out,Set<String> seen){
        return new PhoneFeed.Merge(out,seen,page==0 && query.isEmpty()?options:null);
    }
    private boolean updateFeed(List<MediaGroup> groups,boolean preserve){
        PhoneFeed.Rows replacement=new PhoneFeed.Rows();
        Set<String> seen=new HashSet<>();
        PhoneFeed.Merge incoming=merge(replacement,seen);
        for(MediaGroup group:groups)incoming.collect(group);
        if(!videos.isEmpty()){
            if(replacement.isEmpty() && page!=1)return false;
            if(preserve && page==0 && query.isEmpty()){
                long now=System.currentTimeMillis();
                boolean eligible=false;
                for(Video v:replacement)if(!v.isUnplayable && options.accept(v,now)){eligible=true;break;}
                if(!eligible)return false;
            }
        }
        PhoneFeed window=pages.current.feed;
        if(page==1){
            preserve=false;
            pages.current.items.clear();
            pages.current.position=null;
        }
        if(preserve){
            if(scroll.getScrollY()>0 && restore==null)restore=capturePosition();
            // Preserve already loaded continuations and the visible row while refreshing the head.
            if(window.start>0 || restore!=null || window.extended){
                for(Video old:videos)incoming.add(old);
            }else window.reset();
        }else{
            window.reset();
            restore=null;
            scroll.scrollTo(0,0);
        }
        for(MediaGroup group:groups)window.offer(group);
        window.fetchedAt=SystemClock.elapsedRealtime();
        videos.clear();videos.addAll(replacement);
        ids.clear();ids.addAll(seen);
        renderWindow();
        return true;
    }
    private PhoneChannelHeader channelHeader;
    private Disposable channelStatus;
    // TV subscription chips can carry only a reload cursor. Use the same uploader
    // identity as Go to channel, skipping any guest appearances in the uploads list.
    private void resolveSubscriptionChannel(PhonePages.Page destination){
        PhoneChannelHeader.Data data=destination.channel;
        if(data==null || data.videoId!=null || channelHeader==null)return;
        // A chip can be unsubscribed before the uploads arrive. Don't replace
        // its identity or dispose the write to start a metadata lookup.
        if(channelHeader.changingSubscription())return;
        boolean known=data.id!=null && data.id.startsWith("UC");
        Video fallback=null;
        for(Video upload:videos){
            if(TextUtils.isEmpty(upload.videoId))continue;
            // A commenter has no source video. Only use an upload from that exact channel.
            if(!data.fromSubscriptions && (!known || !data.id.equals(upload.channelId)))continue;
            if(known && !TextUtils.isEmpty(upload.channelId)){
                if(!data.id.equals(upload.channelId))continue;
                fallback=upload;
                break;
            }
            if(fallback==null)fallback=upload;
            if(TextUtils.isEmpty(data.name) || !data.name.equalsIgnoreCase(upload.getAuthor()))continue;
            fallback=upload;
            if(!TextUtils.isEmpty(upload.channelId) && upload.channelId.startsWith("UC") &&
                    !upload.channelId.equals(data.id)){
                data.id=upload.channelId;
                if(channelRequest!=null)channelRequest.dispose();
                data.profile=null;
                loadChannelInfo(destination);
            }
            break;
        }
        if(fallback==null)return;
        data.videoId=fallback.videoId;
        channelSubscription(destination);
    }

    private void channelSubscription(PhonePages.Page destination){
        PhoneChannelHeader.Data data=destination.channel;
        if(channelHeader==null || channelHeader.changingSubscription() || data==null || PhoneOffline.disconnected(host))return;
        if(data.fromSubscriptions && data.id!=null && data.id.startsWith("UC") &&
                channelsRevision==subscriptionRevision())bindSubscription(destination,true);
        if(TextUtils.isEmpty(data.videoId) || destination.channelSourceId().startsWith("video:"))return;
        if(channelStatus!=null)channelStatus.dispose();
        channelStatus=YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(data.videoId)
            .take(1).subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(item->{
                if(destination!=pages.current || channelHeader==null || !owner.equals(sessionOwner()))return;
                String id=item.getChannelId();
                if(TextUtils.isEmpty(id) || !id.startsWith("UC"))return;
                if(!id.equals(data.id)){
                    if(data.id!=null && data.id.startsWith("UC"))return;
                    if(data.fromSubscriptions){
                        if(TextUtils.isEmpty(data.name) || !data.name.equalsIgnoreCase(item.getAuthor()))return;
                    }
                    if(channelRequest!=null)channelRequest.dispose();
                    data.profile=null;
                    data.id=id;
                    loadChannelInfo(destination);
                }
                data.verified|=item.isAuthorVerified();
                data.subscribers=item.getSubscriberCount();
                channelHeader.bind(data);
                bindSubscription(destination,item.isSubscribed());
            },ignored->{});
    }

    private void bindSubscription(PhonePages.Page destination,boolean subscribed){
        if(destination!=pages.current || channelHeader==null || !owner.equals(sessionOwner()))return;
        if(GeneralData.instance(host).isChildModeEnabled() ||
                !YouTubeServiceManager.instance().getSignInService().isSigned())return;
        PhoneChannelHeader.Data data=destination.channel;
        String channelId=data.id;
        PhoneChannelHeader bound=channelHeader;
        bound.subscription(subscribed,v->menu(data.name,new String[]{subscribed?"Unsubscribe":"Subscribe","Cancel"},choice->{
            if(choice!=0 || destination!=pages.current || !owner.equals(sessionOwner()) || bound!=channelHeader ||
                    TextUtils.isEmpty(channelId) || !channelId.equals(data.id) || !bound.canChangeSubscription(subscribed) ||
                    GeneralData.instance(host).isChildModeEnabled() || !YouTubeServiceManager.instance().getSignInService().isSigned())return;
            if(channelStatus!=null)channelStatus.dispose();
            v.setEnabled(false);
            com.liskovsoft.mediaserviceinterfaces.MediaItemService service=YouTubeServiceManager.instance().getMediaItemService();
            channelStatus=(subscribed?service.unsubscribeObserve(channelId):service.subscribeObserve(channelId))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(ignore->{},error->{
                    v.setEnabled(true);
                    notice("Couldn’t update subscription");
                    if(bound==channelHeader && destination==pages.current)resolveSubscriptionChannel(destination);
                },()->{
                    v.setEnabled(true);
                    channelsRevision=-1;
                    bindSubscription(destination,!subscribed);
                    if(bound==channelHeader && destination==pages.current)resolveSubscriptionChannel(destination);
                });
        }));
    }
    private void loadChannelInfo(PhonePages.Page destination){
        PhoneChannelHeader.Data data=destination.channel;
        if(data.profile!=null || data.id==null || !data.id.startsWith("UC") || PhoneOffline.disconnected(host))return;
        channelRequest=com.liskovsoft.googleapi.service.YouTubeDataService.getChannelProfile(data.id)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(profile->{
                    if(destination!=pages.current || channelHeader==null || !owner.equals(sessionOwner()))return;
                    data.profile=profile;
                    channelHeader.bind(data);
                },ignored->{ /* Keep the name and avatar supplied by the clicked item. */ });
    }
    private Observable<List<MediaGroup>> channelSource(com.liskovsoft.mediaserviceinterfaces.ContentService api,PhonePages.Page destination){
        String id=destination.channelSourceId();
        if(!id.startsWith("video:"))return api.getChannelUploadsObserve(id);
        // Some feeds omit the creator ID. Resolve only the selected video, within the page subscription.
        return YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(id.substring(6))
            .filter(item->!TextUtils.isEmpty(item.getChannelId()))
            .take(1).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doOnNext(item->{
                if(destination!=pages.current || channelHeader==null || !owner.equals(sessionOwner()))return;
                PhoneChannelHeader.Data data=destination.channel;
                data.id=item.getChannelId();
                if(!TextUtils.isEmpty(item.getAuthor()))data.name=item.getAuthor();
                if(!TextUtils.isEmpty(item.getAuthorImageUrl()))data.avatar=item.getAuthorImageUrl();
                data.subscribers=item.getSubscriberCount();
                data.verified|=item.isAuthorVerified();
                channelHeader.bind(data);
                loadChannelInfo(destination);
                bindSubscription(destination,item.isSubscribed());
            }).flatMap(item->api.getChannelUploadsObserve(item.getChannelId()).subscribeOn(io.reactivex.schedulers.Schedulers.io()));
    }
    private Observable<List<MediaGroup>> homeSource(com.liskovsoft.mediaserviceinterfaces.ContentService api){
        Observable<List<MediaGroup>> fallback=Observable.concatArrayDelayError(
            api.getTrendingObserve(),api.getNewsObserve(),api.getGamingObserve(),api.getMusicObserve())
            .filter(this::containsVideo).take(1);
        // A shelf cursor does not mean we have enough eligible videos for Home.
        Set<String> found=new HashSet<>();
        return api.getHomeObserve().take(3).takeUntil(Observable.timer(8,java.util.concurrent.TimeUnit.SECONDS))
            .filter(this::containsVideo)
            .takeUntil(groups->{return HomeRefresh.enough(groups,found,Collections.emptySet(),options,PhoneFeed.SIZE);}).onErrorResumeNext((io.reactivex.functions.Function<Throwable,Observable<List<MediaGroup>>>)error ->
                    ConnectionFailure.isNetwork(error) ? Observable.error(error) : Observable.empty())
            .switchIfEmpty(fallback);
    }
    private boolean containsVideo(List<MediaGroup> groups){
        for(MediaGroup g:groups)if(g!=null && g.getMediaItems()!=null)
            for(MediaItem m:g.getMediaItems())if(m!=null && !TextUtils.isEmpty(m.getVideoId()))return true;
        return false;
    }
    private void refreshHome(){
        clearConnectionProblem();
        PhonePages.Page destination=pages.current;
        Set<String> previous=new HashSet<>();
        for(Video v:visibleFeed)previous.add(v.videoId);
        boolean signedIn=com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount()!=null;
        loading=HomeRefresh.request(YouTubeServiceManager.instance().getContentService(),signedIn,previous,options)
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(pull::complete)
            .subscribe(batch->{
                if(destination!=pages.current || !owner.equals(sessionOwner()) || page!=0 || !query.isEmpty())return;
                if(PhoneOffline.disconnected(host)){connectionProblem(true);return;}
                PhoneFeed.Rows replacement=new PhoneFeed.Rows();
                Set<String> seen=new HashSet<>();
                PhoneFeed.Merge incoming=merge(replacement,seen);
                for(MediaGroup group:batch.groups)incoming.collect(group);
                long now=System.currentTimeMillis();
                boolean eligible=batch.hasRecommendation((shelf,item)->{
                    Video video=Video.from(item);
                    video.homeShelfTitle=shelf.getTitle();
                    return video.hasVideo() && !video.isUnplayable && options.accept(video,now);
                });
                if(!eligible){
                    if(first){
                        if(replacement.isEmpty())connectionProblem(false);
                        else empty();
                        return;
                    }
                    PhoneNotice.show(host,replacement.isEmpty()?"Could not refresh Home. Keeping your previous videos.":"No matching recommendations. Keeping your previous videos.");
                    return;
                }
                destination.feed.reset();
                for(MediaGroup group:batch.groups)destination.feed.offer(group);
                destination.feed.fetchedAt=SystemClock.elapsedRealtime();
                restore=null;
                scroll.scrollTo(0,0);
                videos.clear();
                videos.addAll(batch.rank(replacement,previous,v->v.videoId));
                ids.clear();ids.addAll(seen);
                renderWindow();
            },error->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                boolean offline=PhoneOffline.disconnected(host);
                if(offline || first || ConnectionFailure.isNetwork(error))connectionProblem(offline);
                else PhoneNotice.show(host,"Could not refresh Home. Keeping your previous videos.");
            });
    }
    private PhoneFeed.TitleSource titleSource(DeArrowData da){
        return PhoneFeed.TitleSource.choose(MainUIData.instance(host).isUnlocalizedTitlesEnabled(),
                da.isDeArrowEnabled(),da.isReplaceTitlesEnabled());
    }
    private void brand(int start) {
        DeArrowData da=DeArrowData.instance(host);
        boolean originals=titleSource(da)==PhoneFeed.TitleSource.ORIGINAL;
        if(renderers.isEmpty() || (!originals && !da.isDeArrowEnabled()))return;
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        io.reactivex.disposables.CompositeDisposable batch=new io.reactivex.disposables.CompositeDisposable();
        branding.add(pages.current.feed.start,renderedEnd,batch);
        if(originals){
            List<Video> window=visibleFeed.subList(start,renderedEnd);
            batch.add(PhoneFeed.originalTitles(api,window)
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(result->{
                    if(titleSource(da)!=PhoneFeed.TitleSource.ORIGINAL)return;
                    Video v=result.getKey();
                    v.unlocalizedTitle=result.getValue();
                    CardRenderer render=renderers.get(v.videoId);
                    if(render!=null)render.update(false);
                },error->{}));
        }
        if(!da.isDeArrowEnabled())return;
        Map<String,Video> batchVideos=new LinkedHashMap<>();
        for(int i=start;i<renderedEnd;i++){
            Video video=visibleFeed.get(i);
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
                CardRenderer render=renderers.get(v.videoId);
                if(render!=null)render.update(artwork);
            },error->{}));
    }
    private void empty() {
        if(!first)return;
        restore=null;
        feed.setGravity(Gravity.TOP);
        feed.removeAllViews();
        if(page==4 || page==PhonePages.UPLOADS){
            feed.addView(label("Couldn’t load videos for this channel.",15,INK));
            button(feed,"Retry",this::retryFeed);
            return;
        }
        if(page==0 && query.isEmpty()) {
            button(feed,getResources().getString(R.string.yt_offline_retry),this::retryFeed);
            searchButton(feed,"Search",this::search);
        } else button(feed,"Retry",this::retryFeed);
        if(!YouTubeServiceManager.instance().getSignInService().isSigned())accountAction();
        if(page==0 && query.isEmpty())button(feed,"Home filters",this::filtersMenu);
    }
    private final List<Video> visibleFeed=new ArrayList<>();
    private final Runnable refilterHome=()->{
        if(homeFeed() && isAttachedToWindow() && owner.equals(sessionOwner()))redraw();
    };
    private void verifyHomeCard(Video video,String channel,ChannelPicture avatar){
        if(!homeFeed())return;
        PhonePages.Page source=pages.current;
        options.verifyHomeCard(video,channel,avatar,()->{
            if(!homeFeed() || pages.current!=source || !isAttachedToWindow())return;
            removeCallbacks(refilterHome);
            postOnAnimation(refilterHome);
        });
    }
    private View footer;
    private boolean visibleInWindow(Video video,long now,Map<String,VideoStateService.State> history){
        return page!=0 || !query.isEmpty() || ((playback==null || !video.videoId.equals(watchId)) && options.accept(video,now,history));
    }
    private void renderWindow(){
        resizeAnchor=null;
        branding.dispose();
        branding=new PhoneFeed.Branding();
        resetCards();
        first=true;
        feed.removeAllViews();
        int anchor=-1;
        long now=System.currentTimeMillis();
        Map<String,VideoStateService.State> history=page==0 && query.isEmpty()?options.progressSnapshot():null;
        for(Video video:videos){
            if(!visibleInWindow(video,now,history))continue;
            if(restore!=null && video.videoId.equals(restore.id))anchor=visibleFeed.size();
            visibleFeed.add(video);
        }
        PhoneFeed window=pages.current.feed;
        int columns=playback==null?feed.columnsForWidth(feed.getWidth()):1;
        // Scrolling feeds trim complete grid rows so the columns stay aligned.
        window.position(visibleFeed.size(),anchor,scrollingFeed()?columns:1);
        if(visibleFeed.isEmpty()){
            if(playlistFeed() && !window.cursors.isEmpty()){
                restore=null;
                feed.setGravity(Gravity.TOP);
            }else empty();
        }
        else{
            first=false;
            feed.setGravity(Gravity.TOP);
            compactCards=playback!=null && !remotePlayer || flag("compact") || page!=0 || !query.isEmpty();
            if(window.start>0 && !playlistFeed())button(feed,"Previous videos",()->moveWindow(-1));
            // The saved row needs content below it before ScrollView clamps its offset.
            int origin=scrollingFeed()?Math.max(window.start,anchor):window.start;
            renderedEnd=PhoneFeed.pageEnd(origin,visibleFeed.size());
            int eagerEnd=PhoneFeed.eagerEnd(window.start,anchor,restore!=null && restore.y>0,compactCards,columns,renderedEnd);
            for(int i=window.start;i<renderedEnd;i++){
                Video v=visibleFeed.get(i);
                if(i<eagerEnd)card(v,compactCards);
                else{
                    renderers.put(v.videoId,null);
                    pendingCards.addLast(v);
                }
            }
            brand(window.start);
        }
        addFooter();
    }
    private int renderedEnd;
    private boolean retryFeedEnd;
    private boolean homeFeed(){
        return playback==null && page==0 && query.isEmpty() && pages.current!=null;
    }
    private boolean playlistFeed(){
        return playback==null && page==6 && pages.current!=null && pages.current.number==6 && !chatOpen;
    }
    private boolean scrollingFeed(){return homeFeed() || playlistFeed();}
    private final Runnable checkFeedEnd=this::checkFeedEnd;
    private boolean needsNextPage(){
        if(!scrollingFeed() || footer!=null || !pendingCards.isEmpty())return false;
        if(playlistFeed()){
            // Continue through rows already fetched even if the connection drops.
            if(renderedEnd>=visibleFeed.size() && (waitingForNetwork || pages.current.feed.cursors.isEmpty()))return false;
            if(first)return true;
        }else if(waitingForNetwork || retryFeedEnd)return false;
        // A filtered first page has no cards to scroll past, but its shelves can still advance.
        if(first)return !videos.isEmpty() && !pages.current.feed.cursors.isEmpty();
        return PhoneFeed.nearEnd(feed.getBottom(),scroll.getScrollY(),scroll.getHeight());
    }
    private void checkFeedEnd(){
        if(!needsNextPage() || !isShown() || searchPanel.getVisibility()==VISIBLE || expanded || restore!=null)return;
        extendFeed();
    }
    private void extendFeed(){
        if(!scrollingFeed() || !owner.equals(sessionOwner()) || loading!=null && !loading.isDisposed())return;
        if(footer!=null){feed.removeView(footer);footer=null;}
        retryFeedEnd=false;
        if(renderedEnd<visibleFeed.size()){
            appendCards();
            return;
        }
        if(playlistFeed() && pages.current.feed.cursors.isEmpty())return;
        if(PhoneOffline.disconnected(host)){
            feedEndRetry();
            connectionProblem(true);
            return;
        }
        clearConnectionProblem();
        footer=new LoadingLogo(host);
        feed.addView(footer,-1,dp(48));
        loadFeedEnd(pages.current,3,footer);
    }
    private void loadFeedEnd(PhonePages.Page destination,int remaining,View indicator){
        PhoneFeed window=destination.feed;
        MediaGroup cursor=remaining>0?window.cursors.peekFirst():null;
        boolean playlist=destination.number==6;
        // Only Home is allowed to request fresh recommendations after its last cursor.
        if(playlist && cursor==null){
            if(!window.cursors.isEmpty())feedEndRetry();
            else{
                feed.removeView(indicator);
                footer=null;
                if(first)feed.addView(label("No videos in this playlist",15,INK));
            }
            return;
        }
        com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
        // A shelf may return only duplicates. Bound the work before asking for fresh Home rows.
        Observable<List<MediaGroup>> source=cursor!=null?
                Observable.fromCallable(()->Collections.singletonList(api.continueFeed(cursor))):
                HomeRefresh.request(api,false,ids,options).map(batch->batch.groups);
        loading=source.subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(groups->{
                if(destination!=pages.current || footer!=indicator || !owner.equals(sessionOwner()))return;
                if(cursor!=null)window.cursors.removeFirst();
                long now=System.currentTimeMillis();
                int before=videos.size();
                PhoneFeed.Merge incoming=merge(videos,ids);
                for(MediaGroup group:groups){
                    window.offer(group);
                    incoming.collect(group);
                }
                // Each replacement has already passed the current filters.
                if(!incoming.replaced.isEmpty()){
                    Set<String> shown=new HashSet<>();
                    for(Video video:visibleFeed)shown.add(video.videoId);
                    for(Video video:incoming.replaced.values())if(shown.add(video.videoId))visibleFeed.add(video);
                }
                Map<String,VideoStateService.State> history=incoming.history();
                for(int i=before;i<videos.size();i++){
                    Video v=videos.get(i);
                    if(playlist || !v.isUnplayable && visibleInWindow(v,now,history))visibleFeed.add(v);
                }
                if(renderedEnd>=visibleFeed.size()){
                    if(cursor!=null)loadFeedEnd(destination,remaining-1,indicator);
                    else feedEndRetry();
                    return;
                }
                window.extended=true;
                feed.removeView(footer);
                footer=null;
                appendCards();
            },error->{
                if(destination!=pages.current || footer!=indicator || !owner.equals(sessionOwner()))return;
                boolean offline=PhoneOffline.disconnected(host);
                if(!playlist && cursor!=null && !offline && !ConnectionFailure.isNetwork(error)){
                    // An expired shelf token must not trap Home on the same failed page.
                    window.cursors.removeFirst();
                    loadFeedEnd(destination,0,indicator);
                    return;
                }
                feedEndRetry();
                if(offline)connectionProblem(true);
            });
    }
    private void feedEndRetry(){
        if(footer!=null)feed.removeView(footer);
        retryFeedEnd=true;
        button(feed,playlistFeed()?"Retry":"More videos",this::extendFeed);
        footer=feed.getChildAt(feed.getChildCount()-1);
    }
    private void appendHomeShelf(int oldCount){
        long now=System.currentTimeMillis();
        Map<String,VideoStateService.State> history=options.progressSnapshot();
        for(int i=oldCount;i<videos.size();i++){
            Video video=videos.get(i);
            if(visibleInWindow(video,now,history))visibleFeed.add(video);
        }
        int end=PhoneFeed.pageEnd(pages.current.feed.start,visibleFeed.size());
        if(renderedEnd<end)enqueueCards(end);
        else prepareMoreCards();
    }
    private void appendCards(){
        if(first){renderWindow();return;}
        PhoneFeed window=pages.current.feed;
        int trim=PhoneFeed.trimRows(renderedEnd-window.start,feed.columns());
        if(trim>0 && scroll.getScrollY()>0){
            int offset=window.start>0 && !playlistFeed()?1:0;
            // Never recycle the row the user returned to during a slow request.
            if(feed.getChildAt(offset+trim).getTop()<scroll.getScrollY()){
                restore=capturePosition();
                for(int i=window.start;i<window.start+trim;i++)renderers.remove(visibleFeed.get(i).videoId);
                feed.removeViews(offset,trim);
                if(offset==0 && !playlistFeed()){
                    button(feed,"Previous videos",()->moveWindow(-1));
                    View previous=feed.getChildAt(feed.getChildCount()-1);
                    feed.removeView(previous);
                    feed.addView(previous,0);
                }
                window.start+=trim;
            }
        }
        enqueueCards(PhoneFeed.pageEnd(renderedEnd,visibleFeed.size()));
    }
    private final Runnable earlierRows=this::prependPlaylistRows;
    private void prepareEarlierRows(){
        if(!playlistFeed() || pages.current.feed.start==0 || scroll.getScrollY()>=scroll.getHeight())return;
        removeCallbacks(earlierRows);
        postOnAnimation(earlierRows);
    }
    private void prependPlaylistRows(){
        if(!playlistFeed() || first || restore!=null || !isShown() || scroll.getScrollY()>=scroll.getHeight()
                || expanded || !owner.equals(sessionOwner()))return;
        PhoneFeed window=pages.current.feed;
        if(window.start==0)return;
        // Bring back a few cached rows per frame. Keep the visible row at the same pixel.
        int columns=feed.columns();
        int start=Math.max(0,window.start-columns*Math.max(1,4/columns));
        restore=capturePosition();
        while(window.start>start)card(visibleFeed.get(--window.start),compactCards,false,0);
        // Bound the view count on a long reverse scroll, including cards still awaiting inflation.
        if(renderedEnd-start>3*PhoneFeed.SIZE){
            int keep=2*PhoneFeed.SIZE;
            int trim=renderedEnd-start-keep;
            if(footer!=null){
                if(footer instanceof LoadingLogo && loading!=null)loading.dispose();
                feed.removeView(footer);
                footer=null;
                retryFeedEnd=false;
            }
            for(int i=start+keep;i<renderedEnd;i++)renderers.remove(visibleFeed.get(i).videoId);
            while(trim>0 && !pendingCards.isEmpty()){pendingCards.removeLast();trim--;}
            if(trim>0)feed.removeViews(keep,trim);
            renderedEnd=start+keep;
        }
    }
    private void enqueueCards(int end){
        int start=renderedEnd;
        while(renderedEnd<end){
            Video v=visibleFeed.get(renderedEnd++);
            renderers.put(v.videoId,null);
            pendingCards.addLast(v);
        }
        brand(start);
        prepareMoreCards();
    }
    private void addFooter(){
        if(scrollingFeed()){
            if(pendingCards.isEmpty())postOnAnimation(checkFeedEnd);
            return;
        }
        if(footer!=null || !pendingCards.isEmpty() || !pages.current.feed.more(visibleFeed.size()))return;
        button(feed,"More videos",()->moveWindow(1));
        footer=feed.getChildAt(feed.getChildCount()-1);
    }
    private void moveWindow(int direction){
        moveWindow(direction,pages.current.feed.cursors.size());
    }
    private void moveWindow(int direction,int remaining){
        PhonePages.Page current=pages.current;
        PhoneFeed window=current.feed;
        int stride=homeFeed() && direction<0?PhoneFeed.stride(feed.columns()):PhoneFeed.SIZE;
        int target=Math.max(0,window.start+direction*stride);
        if(loading!=null)loading.dispose();
        if(direction<0 || target<visibleFeed.size()){
            window.start=target;
            restore=null;
            scroll.scrollTo(0,0);
            renderWindow();
            return;
        }
        MediaGroup cursor=window.cursors.peekFirst();
        if(cursor==null)return;
        if(PhoneOffline.disconnected(host)){connectionProblem(true);return;}
        feed.removeView(footer);
        footer=new LoadingLogo(host);
        feed.addView(footer,-1,dp(48));
        loading=Observable.fromCallable(()->Collections.singletonList(
                YouTubeServiceManager.instance().getContentService().continueFeed(cursor)))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(result->{
                if(current!=pages.current || !owner.equals(sessionOwner()) || window.cursors.peekFirst()!=cursor)return;
                if(PhoneOffline.disconnected(host)){
                    restorePageButton();
                    connectionProblem(true);
                    return;
                }
                window.cursors.removeFirst();
                MediaGroup next=result.get(0);
                if(next==null){
                    if(!window.cursors.isEmpty()){
                        restorePageButton();
                        if(remaining>1)moveWindow(1,remaining-1);
                        else PhoneNotice.show(host,"Could not load more videos. Tap to retry.");
                    }
                    else {feed.removeView(footer);footer=null;}
                    return;
                }
                window.offer(next);
                window.extended=true;
                merge(videos,ids).collect(next);
                int count=0;
                long now=System.currentTimeMillis();
                for(Video video:videos)if(visibleInWindow(video,now,null) && ++count>target)break;
                if(visibleFeed.size()<target || count<=target){
                    // A short network page can end in the middle of a window.
                    // Fill the gap first or those intervening cards would be skipped.
                    restore=capturePosition();
                }else{
                    window.start=target;
                    restore=null;
                    scroll.scrollTo(0,0);
                }
                renderWindow();
            },error->{
                if(current!=pages.current || !owner.equals(sessionOwner()) || window.cursors.peekFirst()!=cursor)return;
                restorePageButton();
                if(PhoneOffline.disconnected(host))connectionProblem(true);
                else if(!(error instanceof java.io.IOException) && !ConnectionFailure.isNetwork(error)
                        && window.defer(cursor,remaining))
                    moveWindow(1,remaining-1);
                else PhoneNotice.show(host,"Could not load more videos. Tap to retry.");
            });
    }
    private void restorePageButton(){
        feed.removeView(footer);
        footer=null;
        addFooter();
    }
    private final Runnable moreCards=this::renderMoreCards;
    private boolean artworkScheduled;
    private final Runnable updateArtwork=this::updateArtwork;
    private void scheduleArtwork(){
        if(artworkScheduled || !scrollingFeed())return;
        artworkScheduled=true;
        postOnAnimation(updateArtwork);
    }
    private void updateArtwork(){
        artworkScheduled=false;
        if(scrollingFeed() && isAttachedToWindow() && !host.isDestroyed())
            feed.updateArtwork(scroll.getScrollY(),scroll.getHeight());
    }
    private void renderMoreCards(){
        // Leave time for measurement and drawing even on a wide grid.
        long start=System.nanoTime();
        int columns=feed.columns();
        int limit=homeFeed()?2:Math.max(4,columns);
        for(int i=1;i<=limit && !pendingCards.isEmpty();i++){
            card(pendingCards.removeFirst(),compactCards);
            if(System.nanoTime()-start>=4_000_000L)break;
        }
        addFooter();
        // Completing a partial grid row may not change the feed's bounds.
        if(columns>1 && !pendingCards.isEmpty())prepareMoreCards();
    }
    private void prepareMoreCards(){
        if(scroll.getHeight()==0)return;
        if(pendingCards.isEmpty()){
            if(needsNextPage()){
                removeCallbacks(checkFeedEnd);
                postOnAnimation(checkFeedEnd);
            }
            return;
        }
        if(feed.getBottom()-scroll.getScrollY()<3*scroll.getHeight()){
            removeCallbacks(moreCards);
            postOnAnimation(moreCards);
        }
    }
    private void resetCards(){
        removeCallbacks(refilterHome);
        removeCallbacks(earlierRows);
        removeCallbacks(checkFeedEnd);
        if(scrollingFeed() && footer instanceof LoadingLogo && loading!=null)loading.dispose();
        retryFeedEnd=false;
        renderedEnd=0;
        removeCallbacks(moreCards);
        pendingCards.clear();
        visibleFeed.clear();
        footer=null;
        renderers.clear();
    }
    private void thumbnail(ImageView image,String url){thumbnail(image,url,null);}
    private void thumbnail(ImageView image,String url,String original){
        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request=Glide.with(host).load(url).centerCrop();
        if(!TextUtils.isEmpty(original) && !TextUtils.equals(url,original))
            request=request.error(Glide.with(host).load(original).centerCrop());
        if(YourTubeMotion.enabled(image))
            request=request.transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(145));
        else request=request.dontAnimate();
        PhoneThumbnail.cancel(image);
        PhoneThumbnail listener=new PhoneThumbnail(image);
        image.setTag(com.liskovsoft.smartyoutubetv2.tv.R.id.mobile_thumbnail_wait,listener);
        request.listener(listener).into(image);
    }
    private final Set<WatchProgress> progressViews=new HashSet<>();
    private final Runnable updateProgress=new Runnable(){
        public void run(){
            removeCallbacks(this);
            if(progressViews.isEmpty())return;
            PlaybackView player=presenter.getPlayer();
            for(WatchProgress marker:progressViews)marker.refresh(player);
            postDelayed(this,1500);
        }
    };
    private final class WatchProgress extends View {
        private final Video video;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float percent;
        private final Rect visible=new Rect();
        WatchProgress(Video video){
            super(host);
            this.video=video;
            percent=options.progress(video);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas){
            if(percent<=0)return;
            canvas.drawColor(0xff333333);
            paint.setColor(0xffff0033);
            canvas.drawRect(0,0,Math.max(dp(8),getWidth()*percent/100f),getHeight(),paint);
        }
        void refresh(PlaybackView player){
            if(getLocalVisibleRect(visible)){
                float next=options.progress(video);
                if(player!=null && player.getVideo()!=null && video.videoId.equals(player.getVideo().videoId)
                        && player.isEngineInitialized() && player.getDurationMs()>0)
                    next=FeedFilter.progress(next,player.getPositionMs(),player.getDurationMs(),0);
                if(next!=percent){percent=next;invalidate();}
            }
        }
        private void unregister(){
            if(progressViews.remove(this) && progressViews.isEmpty())
                PhoneScreen.this.removeCallbacks(updateProgress);
        }
        @Override protected void onWindowVisibilityChanged(int visibility){
            super.onWindowVisibilityChanged(visibility);
            if(visibility!=VISIBLE)unregister();
            else if(progressViews.add(this) && progressViews.size()==1)
                PhoneScreen.this.postDelayed(updateProgress,1500);
        }
        @Override protected void onDetachedFromWindow(){unregister();super.onDetachedFromWindow();}
    }
    private boolean queueOnCastPage(){
        return castPage!=null && dock.getParent()==castPage.queuePane;
    }
    private void sizeQueue(int width){
        if(expanded && width>0 && (measuredQueueWidth!=width || measuredQueueHeight!=queueHeight())){
            // Resizing a tablet or folding a phone can keep the same queue views alive.
            measuredQueueWidth=width;
            int thumbnailWidth=queueThumbWidth(), rowHeight=measuredQueueHeight=queueHeight();
            for(int i=0;i<queueRows.getChildCount();i++){
                ViewGroup row=(ViewGroup)queueRows.getChildAt(i);
                row.getLayoutParams().height=rowHeight;
                row.getChildAt(1).getLayoutParams().width=thumbnailWidth;
                row.getChildAt(1).getLayoutParams().height=thumbnailWidth*9/16;
                row.getChildAt(1).forceLayout();
                row.forceLayout();
            }
            queueRows.forceLayout();
            queueScroll.forceLayout();
            dock.forceLayout();
        }
    }
    private int measuredQueueWidth,measuredQueueHeight;
    private int queueHeight(){
        int textHeight=Math.round((largeText?69:60)*getResources().getDisplayMetrics().scaledDensity);
        return Math.max(queueThumbWidth()*9/16,textHeight)+dp(10);
    }
    private int queueThumbWidth(){return Math.max(dp(96),Math.min(dp(184),(measuredQueueWidth>0?measuredQueueWidth:getWidth())*37/100));}
    private final List<ImageView> loadedQueueImages=new ArrayList<>();
    private final Map<View,Runnable> queueImages=new IdentityHashMap<>();
    private final Map<View,Runnable> queueDetails=new IdentityHashMap<>();
    private final android.util.LruCache<String,CardMetadata> detailCache=new android.util.LruCache<>(96);
    private final io.reactivex.disposables.CompositeDisposable detailsRequests=new io.reactivex.disposables.CompositeDisposable();
    private void visibleDetails(){
        if(!expanded || !queueScroll.isShown() || (queueDetails.isEmpty() && queueImages.isEmpty()))return;
        int height=Math.max(1,queueHeight());
        int firstRow=Math.max(0,queueScroll.getScrollY()/height);
        int bottom=queueScroll.getScrollY()+queueScroll.getHeight();
        for(int i=firstRow;i<queueRows.getChildCount() && i*height<bottom;i++){
            View row=queueRows.getChildAt(i);
            Runnable image=queueImages.remove(row);
            if(image!=null)image.run();
            Runnable details=queueDetails.remove(row);
            if(details!=null)details.run();
        }
    }
    private void loadDetails(Video video,TextView channel,TextView stats){
        CardMetadata cached=detailCache.get(video.videoId);
        if(cached!=null){
            applyDetails(video,cached,channel,stats);
            return;
        }
        String scope=owner;
        detailsRequests.add(Observable.fromCallable(()->com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.getCardMetadata(video.videoId))
            .firstOrError().subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(meta->{
                if(!scope.equals(sessionOwner()) || !video.videoId.equals(meta.getVideoId()))return;
                CardMetadata data=new CardMetadata(meta.getAuthor(),meta.getViewCount(),meta.getSecondTitle(),"",meta.isAuthorVerified(),meta.getChannelId());
                detailCache.put(video.videoId,data);
                applyDetails(video,data,channel,stats);
            },ignored->{ /* Leave unavailable text empty. */ }));
    }
    private void applyDetails(Video video,CardMetadata data,TextView channel,TextView stats){
        boolean sameOwner=!TextUtils.isEmpty(video.channelId) && video.channelId.equals(data.channelId);
        if(!data.channel.isEmpty() && (sameOwner || TextUtils.isEmpty(channel.getText()) && TextUtils.isEmpty(video.channelId))){
            channel.setText(data.channel);
            VerifiedUploader.bind(channel,data.verified);
        }
        if(!data.views.isEmpty()){stats.setText(data.views);stats.setVisibility(VISIBLE);}
    }
    private final Map<String,Integer> queueRatings=new HashMap<>();
    private final Set<String> pendingVotes=new HashSet<>();
    private void showQueueRating(String id,int state){
        queueRatings.put(id,state);
        if(castPage!=null && castPage.votes!=null && castPage.current(castPage.video)
                && id.equals(castPage.video.videoId)){
            castPage.ratingRevision++;
            paintVotes(castPage.votes,state);
        }
    }
    private void paintVotes(LinearLayout votes,Integer state){
        for(int i=0;i<2;i++){
            ImageView icon=(ImageView)votes.getChildAt(i);
            boolean on=state!=null && state==i+1;
            icon.setAlpha(state==null?.4f:1f);
            icon.setSelected(on);
            icon.setImageResource(on?R.drawable.phone_thumb_filled:i==0?R.drawable.phone_watch_like:R.drawable.phone_watch_dislike);
            icon.setRotation(on && i==1?180:0);
        }
    }
    private void castVote(Video v,boolean up){
        if(!owner.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
        if(renderedRemote()!=NearbyLink.casting()){notice("Casting changed. Please try again.");return;}
        if(!pendingVotes.add(v.videoId))return;
        Integer shown=queueRatings.get(v.videoId);
        java.util.concurrent.atomic.AtomicBoolean refreshed=new java.util.concurrent.atomic.AtomicBoolean();
        String scope=owner;
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        MediaItem item=com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(v);
        io.reactivex.disposables.Disposable request=api.getMetadataObserve(v.videoId).firstOrError()
            .flatMap(meta->{
                if(!scope.equals(sessionOwner()) || !v.videoId.equals(meta.getVideoId()))
                    return io.reactivex.Single.<Integer>error(new IllegalStateException());
                if(shown==null || shown!=meta.getLikeStatus()){
                    refreshed.set(true);
                    return io.reactivex.Single.just(meta.getLikeStatus());
                }
                int desired=up?1:2;
                boolean undo=meta.getLikeStatus()==desired;
                Observable<Void> op=up?(undo?api.removeLikeObserve(item):api.setLikeObserve(item)):
                    (undo?api.removeDislikeObserve(item):api.setDislikeObserve(item));
                return op.ignoreElements().andThen(io.reactivex.Single.just(undo?0:desired));
            }).subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(()->pendingVotes.remove(v.videoId))
            .subscribe(state->{if(scope.equals(sessionOwner())){showQueueRating(v.videoId,state);
                if(refreshed.get())notice("Rating refreshed. Tap again to change it.");}},
                error->notice("Couldn’t update your rating. Check your sign-in."));
        queueRequests.add(request);
    }
    private final io.reactivex.disposables.CompositeDisposable queueRequests=new io.reactivex.disposables.CompositeDisposable();
    private void card(Video v,boolean small) {card(v,small,false);}
    private void card(Video v,boolean small,boolean queued){card(v,small,queued,-1);}
    // QueueDrag calls performClick on tap and the menu provides move actions.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void card(Video v,boolean small,boolean queued,int indexInFeed) {
        LinearLayout box=row();box.setTag(v.videoId);box.setOrientation(small?HORIZONTAL:VERTICAL);
        int pad=dp(10);
        box.setPadding(pad,dp(6),pad,dp(10));
        FrameLayout frame=new FrameLayout(host){
            @Override protected void onMeasure(int w,int h){
                if(small && !queued && MeasureSpec.getMode(w)==MeasureSpec.AT_MOST){
                    // Leave room for the title and the 48 dp menu on the cover display.
                    int thumb=Math.min(dp(120),MeasureSpec.getSize(w)*36/100);
                    w=MeasureSpec.makeMeasureSpec(thumb,MeasureSpec.EXACTLY);
                }
                if(!queued && MeasureSpec.getMode(w)!=MeasureSpec.UNSPECIFIED)
                    h=MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w)*9/16,MeasureSpec.EXACTLY);
                super.onMeasure(w,h);
            }
        };
        ImageView image=new ImageView(host);image.setBackgroundColor(0xff21232a);
        image.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(10));}
        });
        image.setClipToOutline(true);
        frame.addView(image,-1,-1);
        int width=queued?queueThumbWidth():small?LayoutParams.WRAP_CONTENT:LayoutParams.MATCH_PARENT;
        box.addView(frame,width,queued?width*9/16:LayoutParams.WRAP_CONTENT);
        DeArrowData da=DeArrowData.instance(host);
        titleSource(da).retain(v);
        if(!da.isDeArrowEnabled() || !da.isReplaceThumbnailsEnabled())v.altCardImageUrl=null;
        String original=TextUtils.isEmpty(v.cardImageUrl)?"https://i.ytimg.com/vi/"+v.videoId+"/hqdefault.jpg":v.cardImageUrl;
        String fallback=com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover.updateThumbnail(
            v,original,MainUIData.instance(host).getThumbQuality(),false);
        Runnable loadImage=()->{
            if(queued)loadedQueueImages.add(image);
            thumbnail(image,TextUtils.isEmpty(v.altCardImageUrl)?fallback:v.altCardImageUrl,original);
            SponsorBadge.bind(image,v.videoId,v.channelId);
        };
        PhoneFeedLayout.Card cardParams=!queued && (!small || playback==null)?new PhoneFeedLayout.Card():null;
        if(queued)queueImages.put(box,loadImage);
        else if(cardParams!=null && scrollingFeed())cardParams.artwork(loadImage,()->{
            PhoneThumbnail.cancel(image);
            Glide.with(host.getApplicationContext()).clear(image);
        });
        else loadImage.run();
        if(showProgress && !v.isLive && !v.isUpcoming && !TextUtils.isEmpty(v.videoId)){
            frame.setOutlineProvider(image.getOutlineProvider());
            frame.setClipToOutline(true);
            frame.addView(new WatchProgress(v),new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
        }
        String badge=HomeLayoutPolicy.runtimeBadge(v.badge,v.getDurationMs());
        if(!(queued && v==playingRow) && !TextUtils.isEmpty(badge)) {
            TextView t=label(badge,11,-1);
            t.setBackgroundResource(R.drawable.yt_thumbnail_badge);
            t.setPadding(dp(5),dp(2),dp(5),dp(2));
            t.setMaxLines(1);
            t.setIncludeFontPadding(false);
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
            lp.setMargins(0,0,dp(6),dp(6));frame.addView(t,lp);
        }
        TextView text=label(TextUtils.isEmpty(v.title)?v.videoId:v.title,small?14:16,-1);
        LinearLayout details=small || queued?row():new CardDetails(text);
        LinearLayout info=row();info.setOrientation(VERTICAL);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        boolean active=queued && v==playingRow;
        if(queued){
            text.setTextSize(largeText?15:13);
            text.setMaxLines(2);
            text.setTypeface(Typeface.DEFAULT);
            box.setGravity(Gravity.TOP);
            box.setPadding(0,dp(5),0,dp(5));
            info.setGravity(Gravity.TOP);
            if(active){
                box.setBackgroundColor(0xff181818);
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(dp(22),dp(18),Gravity.BOTTOM|Gravity.END);
                pos.setMargins(0,0,dp(6),dp(6));
                bars=new PlayingBars(host);frame.addView(bars,pos);
            }
        }
        CardMetadata meta=new CardMetadata(v);
        info.addView(text);
        if(!queued) {
            if(!TextUtils.isEmpty(v.getTitle()))text.setText(v.getTitle());
            renderers.put(v.videoId,artwork->{
                CharSequence updated=TextUtils.isEmpty(v.getTitle())?v.videoId:v.getTitle();
                if(!TextUtils.equals(updated,text.getText()))text.setText(updated);
                if(artwork && (cardParams==null || cardParams.canUpdateArtwork()))
                    thumbnail(image,TextUtils.isEmpty(v.altCardImageUrl)?fallback:v.altCardImageUrl,original);
            });
        }
        if(queued){
            TextView channel=label(meta.channel,12,INK);
            VerifiedUploader.bind(channel,meta.verified);
            channel.setSingleLine(true);
            TextView stats=label(meta.views,11,INK);
            stats.setSingleLine(true);
            for(TextView line:new TextView[]{text,channel,stats}){
                line.setIncludeFontPadding(false);
                line.setPadding(dp(8),0,0,0);
            }
            info.addView(channel,-1,-2);
            info.addView(stats,-1,-2);
            if(meta.views.isEmpty())stats.setVisibility(GONE);
            if(meta.views.isEmpty() || meta.channel.isEmpty())
                queueDetails.put(box,()->loadDetails(v,channel,stats));
            if(active && NearbyLink.casting())refreshPlayingRow=()->{
                if(queueCurrent!=null && Objects.equals(v.videoId,queueCurrent.videoId)){
                    v.author=queueCurrent.author;v.channelId=queueCurrent.channelId;
                    channel.setText(v.author);
                    v.isAuthorVerified=queueCurrent.isAuthorVerified;
                    VerifiedUploader.bind(channel,v.isAuthorVerified);
                }
            };
            details.setBackgroundColor(Color.TRANSPARENT);
            info.setBackgroundColor(Color.TRANSPARENT);
        }else{
        if(!small){
            ChannelPicture avatar=new ChannelPicture(host);
            avatar.bind(v,meta.channel);
            verifyHomeCard(v,meta.channel,avatar);
            // Preserve the artwork size but keep taps near its edge out of the video card.
            FrameLayout channelTarget=new FrameLayout(host);
            avatar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            LayoutParams position=new LayoutParams(dp(48),dp(48));
            FrameLayout.LayoutParams portrait=new FrameLayout.LayoutParams(dp(34),dp(34),Gravity.CENTER);
            int inset=(position.height-portrait.height)/2;
            info.setPadding(0,inset,0,inset);
            channelTarget.addView(avatar,portrait);
            channelTarget.setContentDescription("Open channel "+meta.channel);
            channelTarget.setFocusable(true);
            channelTarget.setOnClickListener(view->showChannel(v));
            PhoneMotion.responsive(channelTarget);
            details.addView(channelTarget,position);
        }
        if(small)verifyHomeCard(v,meta.channel,null);
        text.setIncludeFontPadding(false);
        text.setPaddingRelative(dp(10),small?dp(1):0,dp(6),0);
        if(!meta.channel.isEmpty() || !meta.stats.isEmpty()){
            TextView creator=label(meta.channel,small?12:13,CardMetadata.CHANNEL);
            creator.setIncludeFontPadding(false);
            TextView stats=label("",12,CardMetadata.VIEWS);
            int gap=meta.channel.isEmpty() || meta.stats.isEmpty()?0:Math.round(stats.getPaint().measureText(" "));
            creator.setPaddingRelative(dp(10),dp(3),gap,0);
            stats.setIncludeFontPadding(false);
            stats.setPaddingRelative(0,dp(3),dp(4),0);
            CardByline byline=new CardByline(creator,stats);
            byline.bind(meta);
            info.addView(byline,-1,-2);
        }
        }
        details.addView(info,new LayoutParams(0,queued?-1:-2,1));
        ImageView more=icon(R.drawable.phone_card_more,active?"Options for current video":"Options for "+v.title,()->more(v));
        if(queued){
            ImageView handle=icon(R.drawable.phone_grip,"Reorder "+v.title,()->more(v));
            boolean cast=renderedRemote();
            long revision=Playlist.instance().orderRevision();
            if(queueItems.containsKey(v)){
                int fixedRows=playingRow!=null && !queueItems.containsKey(playingRow)?1:0;
                handle.setTag(new QueueDrag(queueScroll,queueRows,box,fixedRows,delta->move(v,delta,cast,revision)));
            }
            else handle.setVisibility(INVISIBLE);
            // Keep the grip centre clear of the edge navigation gesture.
            handle.setPaddingRelative(dp(10),dp(14),dp(4),dp(14));
            if(android.os.Build.VERSION.SDK_INT>=29 && handle.getVisibility()==VISIBLE){
                handle.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
                    int centre=(b-t)/2;
                    view.setSystemGestureExclusionRects(Collections.singletonList(
                            new android.graphics.Rect(0,Math.max(0,centre-dp(24)),r-l,Math.min(b-t,centre+dp(24)))));
                });
            }
            box.addView(handle,0,new LayoutParams(dp(32),-1));
            details.setGravity(Gravity.TOP);
        }
        if(queued)more.setPadding(dp(15),0,dp(15),dp(30));
        else if(small)more.setPadding(dp(15),dp(15),dp(15),dp(15));
        details.addView(more,dp(48),dp(48));
        box.addView(details,small?new LayoutParams(0,queued?-1:-2,1):new LayoutParams(-1,-2));
        PhoneMotion.responsive(box);
        boolean wasCasting=queued && renderedRemote();
        long rowRevision=queued?Playlist.instance().orderRevision():-1;
        box.setOnClickListener(z->{
            if(queued && wasCasting!=NearbyLink.casting()){queue();notice("Casting changed. Please try again.");return;}
            if(active){
                if(wasCasting && queueOnCastPage())expandQueue(false);
                else if(wasCasting)castNowPlaying(v);
                else if(playback!=null)returnToVideo();
                else restoreLocalPlayer();
                return;
            }
            if(wasCasting)NearbyLink.openRow(v);
            else if(queued){
                Integer index=queueItems.get(v);
                Video selected=index==null?null:Playlist.instance().selectQueueRow(rowRevision,index,v.videoId);
                if(selected!=null)presenter.openVideo(selected);
                else notice("Queue changed. Choose the video again.");
            }else if(NearbyLink.casting())NearbyLink.queueVideo("open",v);
            else presenter.openVideo(v);
        });
        box.setOnLongClickListener(z->{more(v);return true;});
        if(cardParams!=null)feed.addView(box,indexInFeed,cardParams);
        else (queued?queueRows:feed).addView(box,-1,queued?queueHeight():-2);
    }

    private void rowIcon(TextView row,String name,int size,int gap){
        int icon=0;
        for(int i=0;i<TAB_NAMES.length;i++){
            if(TAB_ICONS[i]!=0 && TAB_NAMES[i].equals(name)){icon=TAB_ICONS[i];break;}
        }
        if(name.equals("Remote"))icon=R.drawable.phone_remote;
        else if(name.equals(host.getString(R.string.yt_channel_about)))icon=R.drawable.yt_pref_info;
        else if(name.equals(host.getString(R.string.yt_channel_share)))icon=R.drawable.yt_action_share;
        else if(name.equals(host.getString(R.string.yt_channel_settings)))icon=R.drawable.yt_settings;
        else if(name.equals("Time watched"))icon=R.drawable.phone_watch_time;
        else if(name.equals("Keep paused"))icon=R.drawable.yt_pause;
        else if(name.equals("Cancel download"))icon=R.drawable.yt_action_close;
        else if(name.equals(getResources().getString(R.string.yt_offline_retry)))icon=R.drawable.yt_action_refresh;
        if(icon!=0)SettingsIcons.attachResource(row,icon,size,gap);
        else MenuIcons.attach(row,name,size,gap);
    }
    private void button(LinearLayout l,String name,Runnable click) {
        TextView text=label(name,16,-1);text.setMinHeight(dp(52));
        if(l==feed || l==lockPanel || l==channelPanel)rowIcon(text,name,dp(22),dp(12));
        PhoneMotion.responsive(text);text.setOnClickListener(v->click.run());l.addView(text,-1,-2);
    }
    private interface Choice {void accept(int index);}
    private void menu(String title,String[] names,Choice callback) {
        menu(title,names,-1,callback);
    }
    private void menu(String title,String[] names,int selected,Choice callback) {
        menu(title,names,selected,null,0,callback);
    }
    private void menu(String title,String[] names,int selected,CastPage origin,int playlistCount,Choice callback) {
        menu(title,names,selected,origin,playlistCount,null,callback);
    }
    private void menu(String title,String[] names,int selected,CastPage origin,int playlistCount,Runnable parent,Choice callback) {
        if(origin==null && settingsPages!=null && settingsPages.render(title,names,callback::accept))return;
        Dialog d=new Dialog(host,android.R.style.Theme_Material_Dialog_NoActionBar){
            @Override public void onBackPressed(){
                if(parent==null){super.onBackPressed();return;}
                dismiss();
                parent.run();
            }
        };
        if(origin!=null){
            origin.videoOptions=d;
            d.setOnDismissListener(ignored->{if(origin.videoOptions==d)origin.videoOptions=null;});
        }
        NearbyLink.routeVolumeKeys(d);
        PhoneMenuSheet view=new PhoneMenuSheet(host,d::dismiss);
        view.setVerticalScrollBarEnabled(false);
        LinearLayout list=row();list.setOrientation(VERTICAL);list.setPadding(dp(12),dp(12),dp(12),dp(20));
        android.graphics.drawable.GradientDrawable sheet=new android.graphics.drawable.GradientDrawable();
        sheet.setColor(0xff212121);
        float radius=dp(20);
        sheet.setCornerRadii(new float[]{radius,radius,radius,radius,0,0,0,0});
        list.setBackground(sheet);
        View grip=new View(host);
        android.graphics.drawable.GradientDrawable line=new android.graphics.drawable.GradientDrawable();
        line.setColor(0xff777777);line.setCornerRadius(dp(3));grip.setBackground(line);
        LayoutParams params=new LayoutParams(dp(44),dp(4));params.gravity=Gravity.CENTER_HORIZONTAL;params.bottomMargin=dp(6);
        list.addView(grip,params);
        if(title!=null){
            TextView heading=label(title,18,-1);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setMinHeight(dp(48));
            heading.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
            list.addView(heading);
        }
        TextView selectedItem=null;
        for(int j=0;j<names.length;j++) {
            int i=j;button(list,names[i],()->{d.dismiss();callback.accept(i);});
            TextView item=(TextView)list.getChildAt(list.getChildCount()-1);
            item.setMaxLines(Integer.MAX_VALUE);
            item.setEllipsize(null);
            if(i<playlistCount){
                // Playlist titles are user data, even when they look like menu actions.
                SettingsIcons.attachResource(item,R.drawable.yt_pref_list,dp(21),dp(12));
                continue;
            }
            if(names[i].endsWith(flag(true)) || names[i].endsWith(flag(false))){
                boolean checked=names[i].endsWith(flag(true));
                String titleOnly=names[i].substring(0,names[i].length()-flag(checked).length());
                item.setContentDescription(titleOnly);
                item.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                    @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo node){
                        super.onInitializeAccessibilityNodeInfo(view,node);
                        node.setClassName(android.widget.Switch.class.getName());
                        node.setCheckable(true);
                        node.setChecked(checked);
                    }
                });
            }
            String key=names[i];
            if(title==null){
                if(key.endsWith("  ›"))key="Choose submenu";
                if(key.equals("Play next"))item.setText(R.string.phone_play_next_queue);
                if(key.equals("Download"))item.setText(R.string.phone_download_video);
                if(key.equals("Clear upcoming videos"))key="Remove from queue";
                if(key.equals("Block channel") || key.equals("Not interested") || key.equals("Don't recommend channel"))key="Ignore";
            }
            rowIcon(item,key,dp(21),dp(title==null?24:12));
            if(item.getCompoundDrawablesRelative()[0]==null && (settingsPages!=null || "Home filters".equals(title) || "Appearance".equals(title) || "SponsorBlock".equals(title)
                    || "Playlist and autoplay".equals(title) || "Import and export".equals(title)
                    || "Player controls".equals(title) || "Search".equals(title) || "Now playing".equals(title)
                    || "Comments and live chat".equals(title) || "Video menu".equals(title)))
                SettingsIcons.attach(item,names[i],dp(21),dp(12));
            item.setFocusable(item.isEnabled());
            if(i==selected){
                selectedItem=item;
                item.setSelected(true);
                android.graphics.drawable.Drawable tickIcon=androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_choice_tick);
                tickIcon.setBounds(0,0,dp(21),dp(21));
                item.setCompoundDrawablesRelative(item.getCompoundDrawablesRelative()[0],null,tickIcon,null);
            }
        }
        view.addView(list);d.setContentView(view);d.getWindow().setWindowAnimations(0);
        d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        d.getWindow().setGravity(Gravity.BOTTOM);
        d.getWindow().setLayout(-1,-2);
        d.show();
        YourTubeMotion.enter(list,dp(16));
        if(selectedItem!=null && !selectedItem.isInTouchMode())selectedItem.requestFocus();
    }
    private void magnifier(TextView field){
        android.graphics.drawable.Drawable icon=androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_search);
        icon.setBounds(0,0,dp(21),dp(21));
        field.setCompoundDrawablesRelative(icon,null,null,null);
        field.setCompoundDrawablePadding(dp(10));
    }
    private TextView searchButton(LinearLayout list,String title,Runnable click){
        TextView button=label(title,16,-1);
        button.setSingleLine();
        button.setMinHeight(dp(54));
        button.setPadding(dp(14),dp(8),dp(14),dp(8));
        magnifier(button);
        PhoneMotion.responsive(button);
        button.setOnClickListener(v->click.run());
        list.addView(button,-1,-2);
        return button;
    }
    private void refreshRecentHistory(PhonePages.Page destination){
        if(loading!=null)loading.dispose();
        loading=Observable.fromCallable(()->HistorySearch.read(YouTubeServiceManager.instance().getContentService(),null,""))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(batch->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                List<Video> recent=new ArrayList<>();
                Set<String> latest=new HashSet<>();
                for(MediaItem item:batch.results){
                    Video v=Video.from(item);
                    if(v.hasVideo() && latest.add(v.videoId))recent.add(v);
                }
                destination.historyLoaded(null,batch.cursor);
                ids.clear();
                ids.addAll(latest);
                videos.clear();
                videos.addAll(recent);
                renderHistory();
                historyFooter(destination);
            },error->{ /* Keep the last successful page while offline. */ });
    }
    private final Map<View,Video> historyRows=new WeakHashMap<>();
    private void showHistorySignIn(){
        feed.addView(label("Sign in to see your YouTube watch history.",16,INK));
        accountAction();
    }
    private void accountAction(){
        if(GeneralData.instance(host).isChildModeEnabled())return;
        if(YouTubeServiceManager.instance().getSignInService().getAccounts().isEmpty())
            button(feed,"Sign in to YouTube",()->YTSignInPresenter.instance(host).start());
        else button(feed,"Switch account",()->AccountSettingsPresenter.instance(host).show());
    }
    private void renderHistory(){
        if(restore==null && scroll.getScrollY()>0)restore=capturePosition();
        // Keep existing images and progress listeners while appending. Remove the old footer.
        int keep=0;
        while(keep<videos.size() && keep<feed.getChildCount()
                && videos.get(keep)==historyRows.get(feed.getChildAt(keep)))keep++;
        feed.removeViews(keep,feed.getChildCount()-keep);
        for(int i=keep;i<videos.size();i++){
            Video video=videos.get(i);
            card(video,true);
            historyRows.put(feed.getChildAt(i),video);
        }
    }
    private void loadHistory(PhonePages.Page destination){
        // A cached footer can be tapped while the first page is refreshing.
        if(loading!=null)loading.dispose();
        MediaGroup cursor=destination.historyCursor;
        View wait=new LoadingLogo(host);
        feed.addView(wait,-1,dp(64));
        loading=Observable.fromCallable(()->HistorySearch.read(YouTubeServiceManager.instance().getContentService(),
                cursor,destination.query))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(batch->{
                feed.removeView(wait);
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                destination.historyLoaded(cursor,batch.cursor);
                for(MediaItem item:batch.results){
                    Video v=Video.from(item);
                    if(v.hasVideo() && ids.add(v.videoId))videos.add(v);
                }
                renderHistory();
                historyFooter(destination);
            },error->{
                feed.removeView(wait);
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                olderButton(destination,query.isEmpty()?"Retry watch history":"Retry history search");
            });
    }
    private void olderButton(PhonePages.Page destination,String label){
        TextView button=searchButton(feed,label,()->{});
        button.setOnClickListener(v->{feed.removeView(v);loadHistory(destination);});
    }
    private void historyFooter(PhonePages.Page destination){
        if(destination.historyCursor!=null)olderButton(destination,query.isEmpty()?"Load older history":"Search older history");
        else if(videos.isEmpty())feed.addView(label(query.isEmpty()?"No watch history":"No matching videos in your history",15,INK));
    }
    private void hideChannels(){
        if(channelStatus!=null)channelStatus.dispose();
        channelHeader=null;
        if(channelRequest!=null)channelRequest.dispose();
        channelPanel.setVisibility(GONE);
        channelPanel.removeAllViews();
        channelPanel.setPadding(0,0,0,0);
        channelStrip=null;
    }
    private void showChannels(PhonePages.Page destination){
        long revision=subscriptionRevision();
        if(channelsRevision!=revision)subscriptions.clear();
        channelsRevision=revision;
        if(!subscriptions.isEmpty()){
            renderChannels(destination);
            if(SystemClock.elapsedRealtime()-channelsFetchedAt<30000 || PhoneOffline.disconnected(host))return;
        }else{
            channelPanel.setVisibility(VISIBLE);
            channelPanel.addView(new LoadingLogo(host),-1,dp(48));
        }
        channelRequest=YouTubeServiceManager.instance().getContentService().getSubscribedChannelsByNameObserve()
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(group->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                if(revision!=subscriptionRevision())return;
                subscriptions.clear();
                if(group.getMediaItems()!=null)for(MediaItem item:group.getMediaItems()){
                    if(item!=null && !TextUtils.isEmpty(item.getTitle()) &&
                        (!TextUtils.isEmpty(item.getReloadPageKey()) || !TextUtils.isEmpty(item.getChannelId())))subscriptions.add(item);
                }
                channelsFetchedAt=SystemClock.elapsedRealtime();
                renderChannels(destination);
            },error->{
                if(destination!=pages.current || !owner.equals(sessionOwner()) || !subscriptions.isEmpty())return;
                channelPanel.removeAllViews();
                button(channelPanel,"Retry channels",()->{hideChannels();showChannels(destination);});
            });
    }
    private void renderChannels(PhonePages.Page destination){
        // The cached strip may already be filtered when its background refresh arrives.
        EditText activeSearch=channelStrip!=null && searchInput!=null && searchInput.getTag()==channelStrip?searchInput:null;
        if(activeSearch!=null && subscriptions.isEmpty()){
            closeSearch(false);
            activeSearch=null;
        }
        channelPanel.removeAllViews();
        channelPanel.setVisibility(subscriptions.isEmpty()?GONE:VISIBLE);
        LinearLayout names=row();
        HorizontalScrollView strip=new HorizontalScrollView(host){
            private int lastLoad=-1;
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(lastLoad<0 || Math.abs(x-lastLoad)>=dp(48)){
                    lastLoad=x;
                    loadChannelPictures(this,names);
                }
            }
        };
        strip.setHorizontalScrollBarEnabled(false);
        names.setPadding(dp(10),0,dp(10),0);
        for(MediaItem channel:subscriptions){
            LinearLayout chip=transparentRow();
            chip.setOrientation(VERTICAL);
            chip.setGravity(Gravity.CENTER);
            chip.setContentDescription(channel.getTitle());
            ImageView portrait=new ImageView(host);
            portrait.setImageResource(R.drawable.phone_profile);
            portrait.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            chip.addView(portrait,dp(48),dp(48));
            TextView caption=label(channel.getTitle(),12,-1);
            caption.setSingleLine(true);
            caption.setGravity(Gravity.CENTER);
            caption.setPadding(dp(2),dp(4),dp(2),0);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            VerifiedUploader.bind(caption,channel.isAuthorVerified());
            chip.addView(caption,-1,-2);
            PhoneMotion.responsive(chip);
            if(!TextUtils.isEmpty(channel.getChannelId()) && !GeneralData.instance(host).isChildModeEnabled()){
                chip.setOnLongClickListener(view->{
                    menu(channel.getTitle(),new String[]{"Block channel"},i->blockHomeChannel(channel.getChannelId(),channel.getTitle()));
                    return true;
                });
            }
            chip.setOnClickListener(v->{
                PhoneChannelHeader.Data info=new PhoneChannelHeader.Data(channel.getChannelId(),channel.getTitle(),
                        channel.getCardImageUrl(),channel.isAuthorVerified());
                info.fromSubscriptions=true;
                if(!TextUtils.isEmpty(channel.getReloadPageKey()))show(PhonePages.UPLOADS,channel.getReloadPageKey(),info);
                else show(4,channel.getChannelId(),info);
            });
            String photo=channel.getCardImageUrl();
            if(!TextUtils.isEmpty(photo))portrait.setTag(photo);
            names.addView(chip,dp(84),-2);
        }
        strip.addView(names,-2,-2);
        TextView noChannel=label("No matching channels",14,INK);
        noChannel.setVisibility(GONE);
        android.text.TextWatcher filter=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);
                int count=0;
                for(int i=0;i<names.getChildCount();i++){
                    View chip=names.getChildAt(i);
                    boolean match=chip.getContentDescription().toString().toLowerCase(Locale.ROOT).contains(term);
                    chip.setVisibility(match?VISIBLE:GONE);
                    if(match)count++;
                }
                noChannel.setVisibility(count==0?VISIBLE:GONE);
                strip.setVisibility(count==0?GONE:VISIBLE);
                strip.scrollTo(0,0);
            }
        };
        strip.setTag(filter);
        if(activeSearch!=null){
            activeSearch.removeTextChangedListener((android.text.TextWatcher)channelStrip.getTag());
            activeSearch.setTag(strip);
            activeSearch.addTextChangedListener(filter);
            filter.afterTextChanged(activeSearch.getText());
        }
        channelStrip=strip;
        action(channelPanel,R.drawable.phone_search,"Find a subscribed channel",()->{
            if(searchInput!=null){closeSearch();return;}
            EditText input=searchField("Search channels");
            searchInput=input;
            input.setTag(strip);
            input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
            input.addTextChangedListener(filter);
            attachSearch(input);
            searchPanel.setVisibility(VISIBLE);
            search();
        });
        channelPanel.addView(noChannel,new LayoutParams(0,dp(54),1));
        channelPanel.addView(strip,new LayoutParams(0,-2,1));
        names.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->loadChannelPictures(strip,names));
        strip.post(()->{
            if(searchInput==null || searchInput.getTag()!=strip)strip.scrollTo(destination.channelOffset,0);
            loadChannelPictures(strip,names);
        });
    }
    // Only fetch visible portraits and one extra on each side.
    private void loadChannelPictures(HorizontalScrollView strip,LinearLayout names){
        if(strip!=channelStrip || strip.getWidth()==0 || host.isDestroyed())return;
        int left=strip.getScrollX()-dp(84),right=left+strip.getWidth()+dp(168);
        for(int i=0;i<names.getChildCount();i++){
            ViewGroup chip=(ViewGroup)names.getChildAt(i);
            if(chip.getVisibility()!=VISIBLE || chip.getRight()<left || chip.getLeft()>right)continue;
            ImageView portrait=(ImageView)chip.getChildAt(0);
            if(!(portrait.getTag() instanceof String))continue;
            String url=(String)portrait.getTag();
            portrait.setTag(null);
            Glide.with(host).load(url.startsWith("//")?"https:"+url:url).circleCrop()
                    .placeholder(R.drawable.phone_profile).error(R.drawable.phone_profile).into(portrait);
        }
    }
    private void playlistNavigation(MediaItem chosenPlaylist){
        channelPanel.setVisibility(VISIBLE);
        channelPanel.setPadding(dp(10),dp(6),dp(10),dp(6));
        if(page==6 && chosenPlaylist!=null){
            action(channelPanel,R.drawable.yt_action_back,"Back to playlists",()->{
                if(pages.hasParent())backToPage(2);else show(PhonePages.PLAYLIST_RESULTS,"");
            });
            PhonePages.Page source=pages.current;
            TextView title=label(source!=null && source.playlistTitle!=null?source.playlistTitle:chosenPlaylist.getTitle(),18,-1);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            channelPanel.addView(title,new LayoutParams(0,-2,1));
            if(PlaylistSave.ordinaryPlaylist(chosenPlaylist.getPlaylistId()) &&
                    !GeneralData.instance(host).isChildModeEnabled() &&
                    YouTubeServiceManager.instance().getSignInService().isSigned()){
                action(channelPanel,R.drawable.yt_action_edit,"Rename playlist",()->{
                    if(source!=pages.current || source==null || !owner.equals(sessionOwner()))return;
                    for(Video video:videos){
                        if(TextUtils.isEmpty(video.videoId) || !video.videoId.matches("[A-Za-z0-9_-]{11}"))continue;
                        PhonePlaylistEdit.rename(host,chosenPlaylist,video.videoId,name->{
                            source.playlistTitle=name;
                            if(source==pages.current)title.setText(name);
                        });
                        return;
                    }
                    notice("Open a playlist with videos to rename it.");
                });
            }
            return;
        }
    }

    private FrameLayout playlistCover(MediaItem item){
        FrameLayout cover=new FrameLayout(host);
        cover.setBackground(pill(0xff252525,9));
        cover.setClipToOutline(true);
        if(!TextUtils.isEmpty(item.getCardImageUrl())){
            ImageView art=new ImageView(host);
            cover.addView(art,-1,-1);
            thumbnail(art,item.getCardImageUrl());
        }
        int icon=PhonePlaylistBadge.icon(item);
        boolean featured=icon==R.drawable.yt_action_later || icon==R.drawable.phone_watch_like;
        String count=PhonePlaylistBadge.count(item);
        TextView badge=label(count,featured?13:11,Color.WHITE);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine();
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setIncludeFontPadding(false);
        badge.setPadding(dp(5),dp(3),dp(5),dp(3));
        android.graphics.drawable.Drawable glyph=androidx.core.content.ContextCompat.getDrawable(host,icon).mutate();
        int size=dp(featured?24:16);
        glyph.setBounds(0,0,size,size);
        badge.setCompoundDrawablePadding(count.isEmpty()?0:dp(4));
        if(featured){
            View shade=new View(host);
            shade.setBackgroundColor(0x99000000);
            cover.addView(shade,-1,-1);
            if(count.isEmpty())badge.setCompoundDrawablesRelative(glyph,null,null,null);
            else badge.setCompoundDrawablesRelative(null,glyph,null,null);
            cover.addView(badge,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        }else{
            badge.setBackgroundResource(R.drawable.yt_thumbnail_badge);
            badge.setCompoundDrawablesRelative(glyph,null,null,null);
            FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.BOTTOM);
            pos.setMarginEnd(dp(6));
            pos.bottomMargin=dp(6);
            cover.addView(badge,pos);
        }
        if(!count.isEmpty()){
            boolean podcast=icon==R.drawable.phone_playlist_podcast;
            badge.setContentDescription(count+(podcast?" episode":" video")+("1".equals(count)?"":"s"));
        }
        return cover;
    }

    private void playlistRow(MediaItem item){
        LinearLayout entry=row();
        entry.setPadding(dp(12),dp(9),dp(12),dp(9));
        if(!TextUtils.isEmpty(item.getPlaylistId()))entry.setTag(item.getPlaylistId());
        entry.addView(playlistCover(item),dp(122),dp(72));
        LinearLayout info=row();info.setOrientation(VERTICAL);
        TextView name=label(item.getTitle(),16,Color.WHITE);name.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(name,-1,-2);
        CharSequence detail=item.getSecondTitle();
        if(TextUtils.isEmpty(detail))detail=item.getAuthor();
        if(!TextUtils.isEmpty(detail) && !TextUtils.equals(item.getTitle(),detail))info.addView(label(detail,13,INK),-1,-2);
        entry.addView(info,new LayoutParams(0,-2,1));
        PhoneMotion.responsive(entry);
        entry.setOnClickListener(v->show(6,"",null,item));
        feed.addView(entry,-1,-2);
    }

    private void profileIcon(ImageView icon){
        com.liskovsoft.mediaserviceinterfaces.oauth.Account account=
            com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        icon.setImageResource(R.drawable.phone_profile);
        if(account!=null && !TextUtils.isEmpty(account.getAvatarImageUrl()))
            Glide.with(host).load(account.getAvatarImageUrl()).circleCrop()
                .placeholder(R.drawable.phone_profile).error(R.drawable.phone_profile).into(icon);
    }
    private void openProfileSection(int target){
        if(page!=PhoneTabs.PROFILE || !owner.equals(sessionOwner()))return;
        rememberPage();
        display(pages.fromProfile(target));
    }
    private void profilePage(PhonePages.Page destination){
        first=false;
        feed.setGravity(Gravity.TOP);
        com.liskovsoft.mediaserviceinterfaces.oauth.Account account=
            com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        LinearLayout head=row();
        head.setPadding(dp(14),dp(16),dp(12),dp(14));
        ImageView photo=new ImageView(host);profileIcon(photo);
        head.addView(photo,dp(70),dp(70));
        TextView name=label(account==null?"YourTube":account.getName(),24,-1);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout identity=transparentRow();
        identity.setOrientation(VERTICAL);
        identity.addView(name,-1,-2);
        head.addView(identity,new LayoutParams(0,-2,1));
        feed.addView(head);
        if(account==null)accountAction();
        else if(!GeneralData.instance(host).isChildModeEnabled()){
            TextView change=watchChip("Switch account",R.drawable.phone_person,
                    ()->com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AccountSelectionPresenter.instance(host).show(true));
            change.setSingleLine(false);
            change.setMaxLines(2);
            LayoutParams lp=new LayoutParams(-2,-2);
            lp.setMarginStart(dp(10));
            identity.addView(change,lp);
        }
        if(account!=null){
            com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
            LinearLayout recent=profileSection("History",3);
            LinearLayout lists=profileSection("Playlists",2);
            loading=api.getHistoryObserve().firstElement().subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(group->profileCards(destination,recent,group.getMediaItems(),false),e->hideProfileCards(recent),()->hideProfileCards(recent));
            playlists=api.getPlaylistsObserve().firstElement().subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(group->profileCards(destination,lists,group.getMediaItems(),true),e->hideProfileCards(lists),()->hideProfileCards(lists));
        }
        if(!GeneralData.instance(host).isChildModeEnabled())
            button(feed,"Account settings",()->AccountSettingsPresenter.instance(host).show());
        button(feed,"Downloads",()->openProfileSection(PhoneTabs.DOWNLOADS));
        button(feed,"Subscriptions",()->openProfileSection(1));
        button(feed,"Shorts",()->openProfileSection(PhoneTabs.SHORTS));
        button(feed,"Time watched",this::openWatchTime);
    }
    private void closeWatchTime(){
        clearReminder();
        if(watchDialog!=null)watchDialog.dismiss();
        watchDialog=null;
        if(watchTime!=null)watchTime.stop();
        watchTime=null;
    }
    private WatchTime watchTime(){
        if(watchTime==null)watchTime=WatchTime.forAccount(host,DownloadStore.owner());
        return watchTime;
    }
    private void openWatchTime(){
        if(!owner.equals(sessionOwner()) || checkLock() || host.isFinishing() || host.isDestroyed())return;
        int mode=options.player.getPlaybackMode();
        boolean autoplay=mode==PlayerConstants.PLAYBACK_MODE_ALL;
        PlayerUIController ui=presenter.getController(PlayerUIController.class);
        WatchTimeSheet.Toggle toggle=enable->{
            if(!owner.equals(sessionOwner()) || ui==null || !ui.canToggleAutoplay())return false;
            if(presenter.getPlayer()==null){
                options.player.setPlaybackMode(enable?PlayerConstants.PLAYBACK_MODE_ALL:PlayerConstants.PLAYBACK_MODE_PAUSE);
            }else if(!ui.setAutoplay(enable))return false;
            controlsState.invalidate();
            return true;
        };
        boolean allowed=ui!=null && ui.canToggleAutoplay();
        clearReminder();
        watchDialog=new WatchTimeSheet(host,watchTime(),autoplay,allowed?toggle:null);
        watchDialog.show();
    }
    private void clearReminder(){
        if(reminderPlayer==null)return;
        reminderPlayer=null;
        reminderVideo=null;
        if(watchDialog!=null)watchDialog.dismiss();
        watchDialog=null;
    }
    private boolean ownsReminder(PlaybackView player){
        return player!=null && reminderPlayer==player && player.isEngineInitialized()
                && player.getVideo()==reminderVideo && !player.getPlayWhenReady()
                && player.transportRevision()==reminderRevision && !NearbyLink.casting();
    }
    private void watchTick(PlaybackView player){
        if(reminderPlayer!=null && (!ownsReminder(player) || !watchDialog.isShowing()))clearReminder();
        Video video=player!=null && player.isEngineInitialized()?player.getVideo():null;
        if(video==null || video.isRemote || video.incognito || !player.isPlaying() || player.isBuffering()
                || NearbyLink.casting() || lockPanel!=null || CastJournal.isPrivatePlayback() || locked(host)
                || getWindowVisibility()!=VISIBLE || playback==null && flag("hideMini") && !inPip
                || GeneralData.instance(host).getHistoryState()==GeneralData.HISTORY_DISABLED
                || !owner.equals(sessionOwner()) || !AccountsData.instance(host).isPasswordAccepted()){
            if(watchTime!=null)watchTime.stop();
            return;
        }
        long now=System.currentTimeMillis();
        watchTime().sample(SystemClock.elapsedRealtime(),now);
        if(inPip || !hasWindowFocus() || host.isFinishing() || host.isDestroyed()
                || watchDialog!=null && watchDialog.isShowing())return;
        String reminder=watchTime.reminder(now);
        if(reminder==null)return;
        if(presenter.getVideo()==video)presenter.onPauseClicked();
        player.setPlayWhenReady(false);
        reminderPlayer=player;
        reminderVideo=video;
        reminderRevision=player.transportRevision();
        watchDialog=new YourTubeDialog.Builder(host).setTitle(reminder)
            .setMessage("Playback paused. You can change reminders in Profile under Time watched.")
            .setNegativeButton("Keep paused",null)
            .setPositiveButton("Continue",(d,i)->{
                if(!isAttachedToWindow() || !owner.equals(sessionOwner()) || lockPanel!=null || NearbyLink.casting()
                        || watchDialog!=d || presenter.getPlayer()!=player || !ownsReminder(player) || locked(host))return;
                if(presenter.getVideo()==video)presenter.onPlayClicked();
                player.setPlayWhenReady(true);
            }).show();
    }
    private LinearLayout profileSection(String title,int target){
        LinearLayout header=row();
        header.setMinimumHeight(dp(52));
        header.setContentDescription("View all "+title);
        TextView heading=label(title,19,Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        MenuIcons.attach(heading,title,dp(21),dp(10));
        header.addView(heading,new LayoutParams(0,-2,1));
        TextView all=label("View all",14,Color.WHITE);
        all.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();
        pill.setColor(0xff292929);
        pill.setCornerRadius(dp(18));
        all.setBackground(pill);
        all.setMinHeight(dp(34));
        all.setPaddingRelative(dp(14),dp(4),dp(14),dp(4));
        LayoutParams buttonParams=new LayoutParams(-2,-2);
        buttonParams.setMarginEnd(dp(12));
        header.addView(all,buttonParams);
        header.setFocusable(true);
        header.setOnClickListener(v->openProfileSection(target));
        PhoneMotion.responsive(header);
        feed.addView(header,-1,-2);
        PhonePages.Page source=pages.current;
        HorizontalScrollView rail=new HorizontalScrollView(host){
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(source==null || source!=pages.current)return;
                if(target==3)source.profileHistoryX=x;
                else source.profileListsX=x;
            }
        };
        rail.setHorizontalScrollBarEnabled(false);
        rail.setPaddingRelative(dp(4),0,dp(12),dp(6));
        rail.setClipToPadding(false);
        LinearLayout cards=row();cards.setGravity(Gravity.TOP);
        // Reserve the last measured rail height so Back can restore the vertical
        // scroll offset before the two independent network responses arrive.
        if(source!=null){
            cards.setMinimumHeight(target==3?source.profileHistoryHeight:source.profileListsHeight);
            cards.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(source!=pages.current || cards.getChildCount()==0)return;
                if(target==3)source.profileHistoryHeight=b-t;
                else source.profileListsHeight=b-t;
            });
        }
        rail.addView(cards,-2,-2);feed.addView(rail,-1,-2);
        return cards;
    }
    private void hideProfileCards(LinearLayout cards){
        if(cards.getParent() instanceof HorizontalScrollView)((HorizontalScrollView)cards.getParent()).setVisibility(GONE);
    }
    private void profileCards(PhonePages.Page dest,LinearLayout rail,List<MediaItem> items,boolean lists){
        if(dest!=pages.current || !owner.equals(sessionOwner()))return;
        if(items==null){hideProfileCards(rail);return;}
        rail.setMinimumHeight(0);
        for(MediaItem item:items){
            if(item==null || !lists && TextUtils.isEmpty(item.getVideoId()))continue;
            Video video=lists?null:Video.from(item);
            LinearLayout tile=row();tile.setOrientation(VERTICAL);
            tile.setPaddingRelative(dp(8),0,0,dp(8));
            tile.setFocusable(true);
            FrameLayout cover;
            if(lists)cover=playlistCover(item);
            else{
                cover=new FrameLayout(host);
                ImageView image=new ImageView(host);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                if(!TextUtils.isEmpty(item.getCardImageUrl()))thumbnail(image,item.getCardImageUrl());
                else image.setImageResource(R.drawable.yt_pref_list);
                SponsorBadge.bind(image,video.videoId,video.channelId);
                cover.addView(image,-1,-1);
                if(showProgress)cover.addView(new WatchProgress(video),new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
            }
            tile.addView(cover,-1,dp(90));tile.addView(label(item.getTitle(),14,-1),-1,-2);
            if(!lists){
                TextView creator=label(item.getAuthor(),12,INK);
                VerifiedUploader.bind(creator,item.isAuthorVerified());
                tile.addView(creator,-1,-2);
                tile.setOnLongClickListener(view->{
                    if(dest==pages.current && owner.equals(sessionOwner()))more(video);
                    return true;
                });
            }
            PhoneMotion.responsive(tile);
            tile.setOnClickListener(view->{
                if(dest!=pages.current || !owner.equals(sessionOwner()))return;
                if(lists)show(6,"",null,item);
                else if(NearbyLink.casting())NearbyLink.queueVideo("open",video);
                else presenter.openVideo(video);
            });
            rail.addView(tile,dp(168),-2);
            if(rail.getChildCount()>=10)break;
        }
        if(rail.getChildCount()==0){hideProfileCards(rail);return;}
        int offset=lists?dest.profileListsX:dest.profileHistoryX;
        if(offset>=0){
            HorizontalScrollView strip=(HorizontalScrollView)rail.getParent();
            strip.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                @Override public void onLayoutChange(View v,int l,int t,int r,int bottom,int oldL,int oldT,int oldR,int oldBottom){
                    v.removeOnLayoutChangeListener(this);
                    if(dest==pages.current)strip.scrollTo(offset,0);
                }
            });
        }
    }
    private void playlistSearch(String text){
        if(playlists!=null)playlists.dispose();
        View wait=new LoadingLogo(host);
        feed.addView(wait,0,new LayoutParams(-1,dp(48)));
        String term=text.trim().toLowerCase(Locale.ROOT);
        com.liskovsoft.mediaserviceinterfaces.ContentService api=YouTubeServiceManager.instance().getContentService();
        PhonePages.Page destination=pages.current;
        playlists=PhoneFeed.playlistResults(api,api.getPlaylistsObserve(),term)
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(()->feed.removeView(wait))
            .subscribe(items->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                for(MediaItem item:items)playlistRow(item);
                if(items.isEmpty())feed.addView(label("No matching playlists",15,INK));
                first=false;
                feed.requestLayout();
            },error->{
                if(destination!=pages.current || !owner.equals(sessionOwner()))return;
                button(feed,"Retry loading playlists",()->{
                    if(destination==pages.current && owner.equals(sessionOwner()))display(destination,true);
                });
            });
    }
    private void notice(String message){
        if(isAttachedToWindow())PhoneNotice.show(host,message);
    }
    private final List<Video> downloads=new ArrayList<>();
    private final List<Video> pausedDownloads=new ArrayList<>();
    private PhoneDownloads.Page downloadSnapshot;
    private PhoneDownloads.Order downloadOrder=PhoneDownloads.Order.MANUAL;
    private final Set<String> selectedDownloads=new HashSet<>();
    private boolean selectingDownloads;
    private TextView downloadTitle;
    private ImageView deleteSelected;
    private CastIcon toolbarCast;
    private void channelToolbar(PhonePages.Page destination){
        header.removeAllViews();
        HorizontalScrollView strip=new HorizontalScrollView(host);
        strip.setFillViewport(true);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout bar=row();
        bar.setMinimumWidth(dp(192));
        strip.addView(bar,-2,-1);
        header.addView(strip,-1,-1);
        action(bar,R.drawable.phone_settings_back,host.getString(R.string.yt_channel_back),()->{
            if(!back(host))host.onBackPressed();
        });
        bar.addView(new Space(host),new LayoutParams(0,0,1));
        toolbarCast=new CastIcon(host);
        bar.addView(castButton(toolbarCast),dp(48),dp(48));
        action(bar,R.drawable.phone_search,host.getString(R.string.yt_channel_search),this::search);
        action(bar,R.drawable.phone_card_more,host.getString(R.string.yt_channel_options),()->{
            PhoneChannelHeader.Data data=destination.channel;
            if(destination!=pages.current || data==null || channelHeader==null)return;
            PhoneChannelHeader bound=channelHeader;
            String id=data.id;
            List<Integer> actions=new ArrayList<>();
            if(bound.hasDescription())actions.add(R.string.yt_channel_about);
            if(id!=null && id.matches("UC[A-Za-z0-9_-]{22}") && !GeneralData.instance(host).isChildModeEnabled())
                actions.add(R.string.yt_channel_share);
            actions.add(R.string.yt_channel_settings);
            String[] labels=new String[actions.size()];
            for(int i=0;i<labels.length;i++)labels[i]=host.getString(actions.get(i));
            menu(null,labels,index->{
                if(destination!=pages.current || bound!=channelHeader || !owner.equals(sessionOwner()))return;
                int action=actions.get(index);
                if(action==R.string.yt_channel_settings)settings();
                else if(action==R.string.yt_channel_about)bound.showDescription();
                else if(action==R.string.yt_channel_share && Objects.equals(id,data.id) && !GeneralData.instance(host).isChildModeEnabled())
                    shareLink(labels[index],"https://www.youtube.com/channel/"+id);
            });
        });
    }
    private void downloadsToolbar(){
        header.removeAllViews();
        if(page!=PhoneTabs.DOWNLOADS){
            header.addView(headerStrip,-1,-1);
            return;
        }
        action(header,R.drawable.phone_settings_back,"Back",()->{
            if(!back(host))host.onBackPressed();
        });
        downloadTitle=label("Downloads",20,-1);
        downloadTitle.setPadding(0,0,0,0);
        downloadTitle.setMaxLines(1);
        downloadTitle.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(downloadTitle,new LayoutParams(0,-1,1));
        if(selectingDownloads){
            deleteSelected=icon(R.drawable.yt_action_remove,"Delete selected downloads",()->{
                List<Video> selected=new ArrayList<>();
                for(Video v:downloads)if(selectedDownloads.contains(v.videoId))selected.add(v);
                confirmDelete(selected,false);
            });
            header.addView(deleteSelected,dp(48),dp(48));
            selectionCount();
        }else{
            toolbarCast=new CastIcon(host);
            header.addView(castButton(toolbarCast),dp(48),dp(48));
            action(header,R.drawable.phone_search,"Search downloads",this::searchDownloads);
            action(header,R.drawable.phone_card_more,"Download options",()->{
                String[] actions=downloads.isEmpty()?new String[]{"Settings"}
                        :new String[]{"Select downloads","Delete all downloads","Settings"};
                menu(null,actions,index->{
                    if(index==actions.length-1)settings();
                    else if(index==0)selectDownloads(true);
                    else confirmDelete(new ArrayList<>(downloads),true);
                });
            });
        }
    }
    private void selectDownloads(boolean enabled){
        selectedDownloads.clear();
        selectingDownloads=enabled;
        downloadsToolbar();
        renderDownloads();
    }
    private void selectionCount(){
        int count=selectedDownloads.size();
        downloadTitle.setText(getResources().getQuantityString(R.plurals.phone_downloads_selected,count,count));
        deleteSelected.setEnabled(count>0);
        deleteSelected.setAlpha(count>0?1f:.35f);
    }
    private void downloadsDeleted(String account,Set<String> ids){
        // A tap before the next progress tick must not rebuild the queue from deleted rows.
        if(page==PhoneTabs.DOWNLOADS && owner.equals(sessionOwner()) && account.equals(DownloadStore.owner())){
            for(Iterator<Video> it=downloads.iterator();it.hasNext();){
                Video item=it.next();
                if(account.equals(item.downloadOwner) && ids.contains(item.videoId))it.remove();
            }
            if(isAttachedToWindow()){
                renderDownloads();
                downloadPage();
            }
        }
        if(!Playlist.instance().removeDeletedDownloads(account,ids,localQueueActive()))return;
        SuggestionsController controller=presenter.getController(SuggestionsController.class);
        if(controller!=null)controller.refreshPlaybackQueue();
    }
    private void confirmDelete(List<Video> items,boolean all){
        if(items.isEmpty())return;
        String prompt=all?"Delete all downloads ("+items.size()+") from this device?":
                items.size()==1?"Delete download from this device?\n"+items.get(0).title:
                "Delete "+items.size()+" selected downloads from this device?";
        menu(prompt,new String[]{"Cancel",all?"Delete all downloads":"Delete download"+(items.size()==1?"":"s")},index->{
            if(index!=1)return;
            PhoneDownloads.removeAll(host,items,this::downloadsDeleted);
            if(selectingDownloads)selectDownloads(false);
        });
    }
    private void searchDownloads(){
        if(searchInput!=null){closeSearch();return;}
        EditText input=searchField("Search downloads");
        searchInput=input;
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                if(!first && input==searchInput){scroll.scrollTo(0,0);filterDownloads();}
            }
        });
        attachSearch(input);
        searchPanel.setVisibility(VISIBLE);
        search();
    }
    private void sortDownloads(){
        PhoneDownloads.Order[] orders=PhoneDownloads.Order.values();
        String[] names=new String[orders.length];
        for(int i=0;i<names.length;i++)names[i]=orders[i].label;
        names[PhoneDownloads.Order.MANUAL.ordinal()]="Custom order · Drag to reorder";
        String scope=owner;
        menu(null,names,downloadOrder.ordinal(),index->{
            if(page!=PhoneTabs.DOWNLOADS || !scope.equals(sessionOwner()) || orders[index]==downloadOrder)return;
            write("downloadOrder",orders[index].name());
            scroll.scrollTo(0,0);
            downloadPage();
        });
    }
    private String storageSize(long bytes){
        return android.text.format.Formatter.formatShortFileSize(host,bytes);
    }
    private void downloadSummary(LinearLayout parent){
        if(downloadSnapshot==null || selectingDownloads)return;
        LinearLayout summary=row();
        summary.setPaddingRelative(dp(12),0,dp(12),0);
        if(downloads.size()>1){
            TextView sort=watchChip(downloadOrder.label,0,this::sortDownloads);
            android.graphics.drawable.Drawable arrow=androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_watch_collapse);
            arrow.setBounds(0,0,dp(18),dp(18));
            sort.setCompoundDrawablesRelative(null,null,arrow,null);
            sort.setCompoundDrawablePadding(dp(4));
            sort.setContentDescription("Sort downloads · "+downloadOrder.label);
            sort.setMaxWidth(dp(160));
            summary.addView(sort,-2,-2);
        }
        String usage=storageSize(downloadSnapshot.used)+" used";
        if(downloadSnapshot.free>=0)usage+=" · "+storageSize(downloadSnapshot.free)+" free";
        TextView storage=label(usage,13,INK);
        storage.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        storage.setPaddingRelative(dp(8),dp(4),0,dp(4));
        storage.setMaxLines(Integer.MAX_VALUE);
        storage.setEllipsize(null);
        summary.addView(storage,new LayoutParams(0,-2,1));
        parent.addView(summary,-1,-2);
    }
    private void downloadPage(){
        if(first){
            feed.removeAllViews();
            feed.setGravity(Gravity.CENTER);
            feed.addView(new LoadingLogo(host),dp(64),dp(64));
        }
        downloadsRevision=PhoneDownloads.revision;
        String scope=owner;
        if(loading!=null)loading.dispose();
        PhoneDownloads.Order order=PhoneDownloads.Order.from(read("downloadOrder",""));
        loading=Observable.fromCallable(()->PhoneDownloads.page(host.getApplicationContext(),order))
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(items->{
                if(!scope.equals(sessionOwner()) || page!=PhoneTabs.DOWNLOADS)return;
                first=false;
                downloads.clear();
                pausedDownloads.clear();
                downloadSnapshot=items;
                downloadOrder=order;
                for(Video v:items.rows)(v.playDownload?downloads:pausedDownloads).add(v);
                if(selectingDownloads){
                    Set<String> live=new HashSet<>();
                    for(Video v:downloads)live.add(v.videoId);
                    selectedDownloads.retainAll(live);
                    selectionCount();
                }
                renderDownloads();
            },error->{
                if(!scope.equals(sessionOwner()) || page!=PhoneTabs.DOWNLOADS)return;
                // Keep filtering from reviving a stale list after an unsuccessful disk read.
                first=true;
                downloads.clear();
                pausedDownloads.clear();
                downloadSnapshot=null;
                downloadRows.clear();
                transfers.clear();
                selectedDownloads.clear();
                selectingDownloads=false;
                downloadsToolbar();
                feed.removeAllViews();
                button(feed,"Retry loading downloads",()->display(pages.current,true));
            });
    }
    private final Map<Video,DownloadOverlay> transfers=new IdentityHashMap<>();
    private final Map<String,DownloadRow> downloadRows=new HashMap<>();
    private void renderDownloads(){
        // Each disk read returns new Video objects. Retain unchanged views and artwork,
        // but route clicks through the latest record, including updated skip segments.
        Map<String,DownloadRow> previous=new HashMap<>(downloadRows);
        downloadRows.clear();
        for(Video video:downloads){
            DownloadRow row=previous.get(video.videoId);
            if(row!=null && row.rebind(video))downloadRows.put(video.videoId,row);
        }
        filterDownloads();
    }
    private void bindDownloadStatus(){
        if(transfer==null)return;
        int message=PhoneDownloads.statusMessage();
        if(message==0){
            transfer.setVisibility(GONE);
            return;
        }
        CharSequence text=getResources().getText(message);
        if(!TextUtils.equals(text,transfer.getText()))transfer.setText(text);
        transfer.setVisibility(VISIBLE);
    }
    private void filterDownloads(){
        feed.removeAllViews();
        transfer=label("",15,RED);
        transfer.setGravity(Gravity.CENTER);
        transfer.setMinHeight(dp(48));
        transfer.setMaxLines(Integer.MAX_VALUE);
        transfer.setEllipsize(null);
        bindDownloadStatus();
        LinearLayout active=row();
        active.setOrientation(VERTICAL);
        downloadSummary(active);
        active.addView(transfer,-1,-2);
        feed.addView(active,-1,-2);
        transfers.clear();
        String term=searchInput==null?"":searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Video> pending=PhoneDownloads.pending();
        Set<String> saved=new HashSet<>();
        for(Video video:downloads)saved.add(video.videoId);
        for(Video v:pending){
            if(saved.contains(v.videoId))continue;
            if(!matchesDownload(v,term))continue;
            PhoneDownloads.Progress progress=PhoneDownloads.status(v);
            if(progress.percent==-3)continue;
            DownloadOverlay overlay=new DownloadOverlay(host,progress);
            transfers.put(v,overlay);
            active.addView(downloadRow(v,overlay),-1,-2);
        }
        List<Video> visible=new ArrayList<>();
        for(Video v:downloads){
            if(matchesDownload(v,term))visible.add(v);
        }
        for(Video v:pending)saved.add(v.videoId);
        boolean hasPaused=false;
        for(Video v:pausedDownloads){
            if(saved.contains(v.videoId) || !matchesDownload(v,term))continue;
            hasPaused=true;
            LinearLayout paused=row();
            TextView retry=label("Retry paused download · "+v.title,16,-1);
            retry.setMinHeight(dp(52));
            SettingsIcons.attachResource(retry,R.drawable.yt_action_refresh,dp(22),dp(12));
            retry.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            retry.setOnClickListener(view->PhoneDownloads.retry(host,v));
            PhoneMotion.responsive(retry);
            paused.addView(retry,new LayoutParams(0,-2,1));
            action(paused,R.drawable.yt_action_close,"Cancel paused download · "+v.title,()->
                menu(v.title,new String[]{"Keep paused","Cancel download"},index->{
                    if(index==1)PhoneDownloads.discardPaused(host,v);
                }));
            active.addView(paused,-1,-2);
        }
        boolean none=visible.isEmpty() && transfers.isEmpty() && !hasPaused;
        feed.setGravity(none?Gravity.CENTER:Gravity.TOP);
        if(none){
            TextView empty=label(term.isEmpty()?"No downloads yet":"No matching downloads",17,-1);
            empty.setGravity(Gravity.CENTER);
            feed.addView(empty,-1,-2);
            if(term.isEmpty()){
                TextView help=label("Long-press a video and choose Download to watch offline.",15,INK);
                help.setGravity(Gravity.CENTER);
                feed.addView(help,-1,-2);
            }
        }
        for(Video video:visible){
            DownloadRow entry=downloadRows.get(video.videoId);
            if(entry==null){
                entry=downloadRow(video,null);
                downloadRows.put(video.videoId,entry);
            }
            if(!selectingDownloads){
                View handle=entry.getChildAt(0);
                if(handle instanceof ImageView){
                    handle.setEnabled(visible.size()>1);
                    handle.setAlpha(visible.size()>1?1f:.55f);
                }
            }
            feed.addView(entry,-1,-2);
        }
    }
    private static boolean matchesDownload(Video v,String term){
        String text=Objects.toString(v.title,"")+" "+Objects.toString(v.author,"");
        return text.toLowerCase(Locale.ROOT).contains(term);
    }
    private void moveDownload(View line,Video video,int delta){
        if(downloadOrder!=PhoneDownloads.Order.MANUAL)return;
        int from=feed.indexOfChild(line);
        // The first child is the transfer status, even while hidden.
        if(from<1 || feed.getChildCount()<3)return;
        int to=Math.max(1,Math.min(feed.getChildCount()-1,from+delta));
        if(from==to)return;
        Object id=feed.getChildAt(to).getTag();
        for(Video target:downloads)if(target.videoId.equals(id)){
            int destination=downloads.indexOf(target);
            downloads.remove(video);
            downloads.add(destination,video);
            feed.removeViewAt(from);
            feed.addView(line,to);
            PhoneDownloads.move(host,video,target);
            return;
        }
    }
    // Downloads and cast recommendations share the same responsive thumbnail and byline.
    private class CompactVideoRow extends LinearLayout {
        final FrameLayout frame;
        final LinearLayout labels;

        CompactVideoRow(){
            super(PhoneScreen.this.host);
            frame=new FrameLayout(host);
            labels=row();
            setGravity(Gravity.TOP);
            setBackgroundColor(BG);
            setPaddingRelative(dp(12),dp(7),0,dp(7));
        }

        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int available=MeasureSpec.getSize(widthSpec);
            int width=Math.min(dp(176),Math.max(dp(104),available*37/100));
            ViewGroup.LayoutParams size=frame.getLayoutParams();
            if(size.width!=width){
                size.width=width;
                size.height=width*9/16;
                labels.setMinimumHeight(size.height);
            }
            super.onMeasure(widthSpec,heightSpec);
        }
    }

    private final class DownloadRow extends CompactVideoRow {
        final boolean selecting=selectingDownloads;
        final PhoneDownloads.Order order=downloadOrder;
        final Long fileBytes;
        final boolean reorder=downloads.size()>1;
        Video bound;

        DownloadRow(Video video){
            bound=video;
            fileBytes=downloadSnapshot==null?null:downloadSnapshot.sizes.get(video.videoId);
        }

        boolean rebind(Video next){
            if(selecting || selectingDownloads || reorder!=(downloads.size()>1) || order!=downloadOrder
                    || order==PhoneDownloads.Order.SIZE && !Objects.equals(fileBytes,downloadSnapshot.sizes.get(next.videoId))
                    || !Objects.equals(bound.downloadOwner,next.downloadOwner)
                    || !TextUtils.equals(bound.title,next.title) || !TextUtils.equals(bound.author,next.author)
                    || !TextUtils.equals(bound.cardImageUrl,next.cardImageUrl) || !TextUtils.equals(bound.badge,next.badge)
                    || !TextUtils.equals(bound.secondTitle,next.secondTitle) || bound.isAuthorVerified!=next.isAuthorVerified
                    || (bound.offlineSegments==null)!=(next.offlineSegments==null))return false;
            bound=next;
            return true;
        }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private DownloadRow downloadRow(Video v,DownloadOverlay overlay){
        DownloadRow line=new DownloadRow(v);
        LinearLayout labels=line.labels;
        line.setTag(v.videoId);
        line.setPadding(0,dp(7),0,dp(7));
        if(overlay!=null){
            line.setPadding(dp(14),dp(7),dp(14),dp(7));
        }else if(selectingDownloads){
            CheckBox check=new CheckBox(host);
            check.setBackground(null);
            PhoneMotion.responsive(check);
            line.setOnClickListener(z->check.toggle());
            line.setOnLongClickListener(z->{check.toggle();return true;});
            check.setContentDescription("Select "+v.title);
            check.setChecked(selectedDownloads.contains(v.videoId));
            check.setOnCheckedChangeListener((button,checked)->{
                if(checked)selectedDownloads.add(v.videoId);else selectedDownloads.remove(v.videoId);
                selectionCount();
            });
            line.addView(check,dp(44),-1);
        }else if(downloadOrder!=PhoneDownloads.Order.MANUAL){
            line.setPaddingRelative(dp(12),dp(7),0,dp(7));
        }else{
            ImageView grip=icon(R.drawable.phone_grip,"Reorder "+v.title,()->{
                int index=feed.indexOfChild(line);
                List<String> moves=new ArrayList<>();
                if(index>1)moves.add("Move up");
                if(index+1<feed.getChildCount())moves.add("Move down");
                if(!moves.isEmpty())menu(null,moves.toArray(new String[0]),i->
                    moveDownload(line,line.bound,moves.get(i).equals("Move up")?-1:1));
            });
            grip.setPaddingRelative(dp(10),dp(14),dp(4),dp(14));
            if(downloads.size()>1){
                grip.setOnTouchListener(new QueueDrag(scroll,feed,line,1,delta->moveDownload(line,line.bound,delta)));
                if(Build.VERSION.SDK_INT>=29)grip.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
                    int centre=(b-t)/2;
                    view.setSystemGestureExclusionRects(Collections.singletonList(
                            new Rect(0,Math.max(0,centre-dp(24)),r-l,Math.min(b-t,centre+dp(24)))));
                });
            }else{
                grip.setAlpha(.55f);
                grip.setEnabled(false);
            }
            line.addView(grip,dp(32),-1);
        }
        java.io.File local=overlay==null && downloadSnapshot!=null && DownloadStore.allowed(host,v)
                ?downloadSnapshot.thumbnailSource(v):null;
        CardMetadata meta=bindCompactRow(line,v,local,overlay);
        if(overlay==null && line.order==PhoneDownloads.Order.SIZE && line.fileBytes!=null){
            TextView size=label(storageSize(line.fileBytes),12,CardMetadata.VIEWS);
            size.setPadding(0,dp(4),0,0);
            labels.addView(size,-1,-2);
        }else if(overlay==null && TextUtils.isEmpty(v.author) && meta.stats.isEmpty() && v.offlineSegments!=null){
            TextView offline=label("Available offline",12,CardMetadata.VIEWS);
            offline.setPadding(0,dp(4),0,0);
            labels.addView(offline,-1,-2);
        }
        if(overlay!=null)return line;
        if(!selectingDownloads){
            line.setOnClickListener(z->playOffline(line.bound));
            line.setOnLongClickListener(z->{downloadOptions(line.bound);return true;});
            ImageView more=icon(R.drawable.phone_card_more,"Options for "+v.title,()->downloadOptions(line.bound));
            LayoutParams pos=new LayoutParams(dp(48),dp(48));pos.gravity=Gravity.TOP;
            more.setPadding(dp(15),0,dp(15),dp(30));line.addView(more,pos);
        }else line.setPadding(0,dp(7),dp(12),dp(7));
        PhoneMotion.responsive(line);
        return line;
    }

    private CardMetadata bindCompactRow(CompactVideoRow line,Video v,java.io.File local,DownloadOverlay overlay){
        FrameLayout frame=line.frame;
        LinearLayout labels=line.labels;
        frame.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(9));}
        });
        frame.setClipToOutline(true);
        ImageView image=new ImageView(host);
        image.setBackgroundColor(0xff21232a);
        frame.addView(image,-1,-1);
        String fallback="https://i.ytimg.com/vi/"+v.videoId+"/hqdefault.jpg";
        if(local==null)thumbnail(image,TextUtils.isEmpty(v.cardImageUrl)?fallback:v.cardImageUrl,fallback);
        else{
            // A saved video still has artwork without a network or a warm image cache.
            com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> backup=
                    Glide.with(host).load(local).centerCrop();
            Glide.with(host).load(TextUtils.isEmpty(v.cardImageUrl)?fallback:v.cardImageUrl)
                .centerCrop().error(backup).listener(new PhoneThumbnail(image)).into(image);
        }
        if(overlay!=null)frame.addView(overlay,-1,-1);
        else{
            SponsorBadge.bind(image,v.videoId,v.channelId);
            if(showProgress)frame.addView(new WatchProgress(v),new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
            String duration=HomeLayoutPolicy.runtimeBadge(v.badge,v.getDurationMs());
            if(!TextUtils.isEmpty(duration)){
                TextView badge=label(duration,11,-1);
                badge.setBackgroundResource(R.drawable.yt_thumbnail_badge);
                badge.setPadding(dp(4),dp(1),dp(4),dp(1));
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
                pos.setMargins(0,0,dp(5),dp(5));frame.addView(badge,pos);
            }
        }
        CardMetadata meta=new CardMetadata(v);
        labels.setOrientation(VERTICAL);
        labels.setGravity(Gravity.TOP);
        labels.setPadding(dp(9),0,0,0);
        TextView title=label(v.title,14,-1);
        title.setPadding(0,0,0,0);
        title.setIncludeFontPadding(false);
        title.setMaxLines(3);
        labels.addView(title,-1,-2);
        if(!meta.channel.isEmpty() || !meta.stats.isEmpty()){
            TextView author=label(meta.channel,12,CardMetadata.VIEWS);
            author.setPadding(0,dp(4),dp(4),0);
            author.setIncludeFontPadding(false);
            TextView stats=label("",12,CardMetadata.VIEWS);
            stats.setPadding(0,dp(4),0,0);
            stats.setIncludeFontPadding(false);
            CardByline byline=new CardByline(author,stats);
            byline.bind(meta);
            labels.addView(byline,-1,-2);
        }
        line.addView(frame,0,0);
        line.addView(labels,new LayoutParams(0,-2,1));
        return meta;
    }

    private void playOffline(Video v){
        if(v.offlineSegments==null){downloadOptions(v);return;}
        if(!DownloadStore.allowed(host,v)){
            notice("Download unavailable for this account");return;
        }
        if(NearbyLink.castDownload(v))return;
        Playlist.instance().openDownloads(downloads,v);
        presenter.openVideo(v);
    }
    private int downloadQuality(){
        try{return Integer.parseInt(read("downloadQuality","0"));}
        catch(NumberFormatException ignored){return 0;}
    }
    private String qualityName(int height){
        return height<0?"Ask every time":height==0?"Best available":height+"p";
    }
    private void downloadSettings(){
        menu("Downloads",new String[]{"Download quality · "+qualityName(downloadQuality()),
                "Mobile data and metered Wi-Fi · "+DownloadNetwork.name(DownloadNetwork.preference(host)),"Manage downloads"},index->{
            if(index==2){
                settingsPages.dismiss();
                show(PhoneTabs.DOWNLOADS,"");
                return;
            }
            if(index==1){
                int[] limits={0,-1,144,240,360,480,720,1080};
                String[] choices=new String[limits.length];
                for(int i=0;i<limits.length;i++)choices[i]=DownloadNetwork.name(limits[i])+
                        (limits[i]==DownloadNetwork.preference(host)?"  ✓":"");
                menu("Mobile data and metered Wi-Fi",choices,i->{
                    write("downloadData",String.valueOf(limits[i]));
                    downloadSettings();
                });
                return;
            }
            int[] heights={0,-1,2160,1440,1080,720,480,360,240,144};
            String[] names=new String[heights.length];
            for(int i=0;i<names.length;i++)names[i]=qualityName(heights[i])+(heights[i]==downloadQuality()?"  ✓":"");
            menu("Download quality",names,i->{
                write("downloadQuality",String.valueOf(heights[i]));
                downloadSettings();
            });
        });
    }
    private void downloadNotifications(){
        if(android.os.Build.VERSION.SDK_INT>=33 &&
                host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED &&
                !flag("downloadNotificationAsked")){
            write("downloadNotificationAsked","1");
            host.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},7361);
        }
    }
    @android.annotation.SuppressLint("ClickableViewAccessibility") // Header drag only. Cancel and Back remain accessible.
    private void requestDownload(Video video){
        if(DownloadNetwork.limit(host)<0){notice("Downloads blocked on mobile data and metered Wi-Fi");return;}
        int quality=downloadQuality();
        if(quality>=0){downloadNotifications();PhoneDownloads.start(host,video,quality);return;}
        String scope=sessionOwner();
        Dialog dialog=new Dialog(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        NearbyLink.routeVolumeKeys(dialog);
        ScrollView scroll=new MenuScrollView(host);
        LinearLayout box=row();
        box.setOrientation(VERTICAL);
        scroll.setPadding(0,0,0,dp(8));
        box.setPadding(0,dp(8),0,dp(14));
        android.graphics.drawable.GradientDrawable panel=new android.graphics.drawable.GradientDrawable();
        panel.setColor(0xff212121);panel.setCornerRadius(dp(18));box.setBackground(panel);
        View grip=new View(host);
        android.graphics.drawable.GradientDrawable handleShape=new android.graphics.drawable.GradientDrawable();
        handleShape.setColor(0xff595959);handleShape.setCornerRadius(dp(2));grip.setBackground(handleShape);
        LayoutParams handle=new LayoutParams(dp(42),dp(4));handle.gravity=Gravity.CENTER_HORIZONTAL;
        box.addView(grip,handle);
        TextView title=label("Download quality",20,-1);
        title.setPadding(dp(18),0,dp(18),0);
        box.addView(title,-1,dp(60));
        View.OnTouchListener drag=PhoneMotion.dragSheet(box,dp(48),160,dialog::dismiss);
        title.setOnTouchListener(drag);grip.setOnTouchListener(drag);
        View loadingIcon=new LoadingLogo(host);
        box.addView(loadingIcon,dp(48),dp(48));
        scroll.addView(box);dialog.setContentView(scroll);
        dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setWindowAnimations(0);
        dialog.getWindow().setGravity(Gravity.BOTTOM);
        dialog.show();dialog.getWindow().setLayout(Math.min(dp(520),getResources().getDisplayMetrics().widthPixels-dp(16)),-2);
        YourTubeMotion.enter(box,dp(22));
        PhoneDownloads.qualities(host,video,choices->{
            if(!dialog.isShowing())return;
            if(choices==null || !isAttachedToWindow() || !scope.equals(sessionOwner())){dialog.dismiss();return;}
            int limit=DownloadNetwork.limit(host);
            if(limit!=0){
                for(int h:new ArrayList<>(choices.keySet()))if(!DownloadNetwork.allowed(limit,h))choices.remove(h);
                if(choices.isEmpty()){dialog.dismiss();notice("No quality allowed by your mobile data limit");return;}
            }
            if(choices.isEmpty()){dialog.dismiss();notice("No download qualities available. Try again later.");return;}
            box.removeView(loadingIcon);
            android.content.res.ColorStateList tint=new android.content.res.ColorStateList(
                    new int[][]{{android.R.attr.state_checked},{}},new int[]{Color.WHITE,0xff969696});
            List<RadioButton> buttons=new ArrayList<>();
            List<Integer> heights=new ArrayList<>(choices.keySet());
            Collections.sort(heights,Collections.reverseOrder());
            int[] selected={heights.get(0)};
            for(int h:heights){
                String name;
                switch(h){
                    case 2160:name="4K";break;
                    case 1440:name="Quad HD";break;
                    case 1080:name="Full HD";break;
                    case 720:name="High";break;
                    case 480:name="Standard";break;
                    case 360:name="Medium";break;
                    case 240:name="Basic";break;
                    case 144:name="Low";break;
                    default:name=null;
                }
                String caption=name==null?qualityName(h):name+" ("+qualityName(h)+")";
                LinearLayout line=row();
                line.setBackgroundColor(Color.TRANSPARENT);
                line.setPadding(dp(16),0,dp(16),0);
                RadioButton item=new RadioButton(host);
                item.setBackground(null);
                item.setText(caption);item.setTextColor(Color.WHITE);item.setTextSize(16);
                item.setButtonTintList(tint);item.setPaddingRelative(dp(10),0,0,0);
                item.setChecked(h==selected[0]);buttons.add(item);
                PhoneMotion.responsive(item);
                item.setOnClickListener(v->{
                    selected[0]=h;
                    for(RadioButton button:buttons)button.setChecked(button==item);
                });
                item.setMinHeight(dp(54));
                line.addView(item,new LayoutParams(0,-2,1));
                long bytes=choices.get(h);
                if(bytes>0){
                    String size=android.text.format.Formatter.formatFileSize(host,bytes);
                    TextView amount=label(size,15,0xffaaaaaa);
                    amount.setPadding(0,0,0,0);
                    amount.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    item.setContentDescription(host.getString(R.string.download_size_choice,caption,size));
                    line.addView(amount,-2,-1);
                }
                line.setOnClickListener(v->item.performClick());
                line.setFocusable(false);
                line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                box.addView(line,-1,-2);
            }
            View above=new View(host);above.setBackgroundColor(0xff484848);box.addView(above,-1,dp(1));
            CheckBox remember=new CheckBox(host);
            remember.setBackground(null);
            PhoneMotion.responsive(remember);
            remember.setText(R.string.download_remember_choice);remember.setTextColor(Color.WHITE);remember.setTextSize(16);
            remember.setButtonTintList(tint);remember.setPaddingRelative(dp(10),0,0,0);
            remember.setMinHeight(dp(62));
            LayoutParams checkLayout=new LayoutParams(-1,-2);checkLayout.setMargins(dp(16),0,dp(16),0);
            box.addView(remember,checkLayout);
            View below=new View(host);below.setBackgroundColor(0xff484848);box.addView(below,-1,dp(1));
            LinearLayout actions=row();actions.setBackgroundColor(Color.TRANSPARENT);actions.setPadding(dp(12),dp(14),dp(12),0);box.addView(actions,-1,-2);
            TextView cancel=label("Cancel",16,-1),save=label("Download",16,-1);
            for(TextView item:new TextView[]{cancel,save}){
                item.setGravity(Gravity.CENTER);
                android.graphics.drawable.GradientDrawable pill=new android.graphics.drawable.GradientDrawable();
                if(item==save){pill.setColor(Color.WHITE);item.setTextColor(0xff171717);}
                else pill.setStroke(dp(1),0xff777777);
                pill.setCornerRadius(dp(24));item.setBackground(pill);
                item.setMinHeight(dp(48));
                LayoutParams lp=new LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);actions.addView(item,lp);
            }
            cancel.setOnClickListener(v->dialog.dismiss());
            save.setOnClickListener(v->{
                dialog.dismiss();
                if(!scope.equals(sessionOwner()))return;
                int height=selected[0];
                if(remember.isChecked())write("downloadQuality",String.valueOf(height));
                downloadNotifications();
                PhoneDownloads.startExact(host,video,height);
            });
        });
    }
    private void downloadOptions(Video v){
        if(v.offlineSegments==null){
            menu("Repair download index? The video stays on your phone. Refresh skips afterwards.",
                new String[]{"Repair index","Remove download","Cancel"},j->{
                    if(j==0)PhoneDownloads.repair(host,v);
                    else if(j==1)menu("Remove download?",new String[]{"Cancel","Remove from phone"},k->{
                        if(k==1)PhoneDownloads.removeAll(host,Collections.singletonList(v),this::downloadsDeleted);
                    });
                });
            return;
        }
        List<String> actions=new ArrayList<>();
        if(!GeneralData.instance(host).isChildModeEnabled()){
            Collections.addAll(actions,"Play next","Add to queue",PlaylistSave.WATCH_LATER,"Save to playlist");
        }
        Collections.addAll(actions,"Delete download","Refresh offline SponsorBlock segments");
        menu(null,actions.toArray(new String[0]),i->{
            switch(actions.get(i)){
                case "Play next":schedule(v,true);break;
                case "Add to queue":schedule(v,false);break;
                case PlaylistSave.WATCH_LATER:PlaylistSave.watchLater(host,v);break;
                case "Save to playlist":savePlaylist(v,false);break;
                case "Delete download":confirmDelete(Collections.singletonList(v),false);break;
                case "Refresh offline SponsorBlock segments":
                    java.lang.ref.WeakReference<PhoneScreen> screen=new java.lang.ref.WeakReference<>(this);
                    PhoneDownloads.refresh(host,v,presenter.getController(SponsorBlockController.class),()->{
                        PhoneScreen target=screen.get();
                        if(target!=null && target.isAttachedToWindow() && target.page==PhoneTabs.DOWNLOADS)
                            target.bindDownloadStatus();
                    });
                    break;
            }
        });
    }
    private void editTabs(){
        PhoneTabs draft=new PhoneTabs(navigation.save());
        LinearLayout panel=row();
        panel.setOrientation(VERTICAL);
        panel.setBackgroundColor(0x00000000);
        Runnable render=new Runnable(){
            public void run(){
                panel.removeAllViews();
                TextView hint=label("Swipe follows this order. The first tab opens at launch.",14,INK);
                hint.setMaxLines(4);
                panel.addView(hint);
                List<Integer> order=new ArrayList<>();
                for(int i=0;i<draft.size();i++)order.add(draft.page(i));
                for(int id:PhoneTabs.ALL)if(draft.index(id)<0)order.add(id);
                for(int id:order){
                    int at=draft.index(id);
                    LinearLayout line=row();
                    line.setBackgroundColor(0x00000000);
                    String name=TAB_NAMES[id];
                    TextView caption=label(at<0?name:(at+1)+"  "+name,14,at<0?0xff9699a4:-1);
                    SettingsIcons.attachResource(caption,TAB_ICONS[id],dp(20),dp(8));
                    caption.setMaxLines(Integer.MAX_VALUE);
                    line.addView(caption,new LayoutParams(0,-2,1));
                    if(at>=0){
                        for(int direction:new int[]{-1,1}){
                            boolean enabled=at+direction>=0 && at+direction<draft.size();
                            TextView move=label(direction<0?"↑":"↓",22,enabled?-1:0xff50525b);
                            move.setGravity(Gravity.CENTER);
                            move.setContentDescription("Move "+name+(direction<0?" earlier":" later"));
                            if(enabled){
                                PhoneMotion.responsive(move);
                                move.setOnClickListener(v->{draft.move(id,direction);run();});
                            }else move.setEnabled(false);
                            line.addView(move,dp(48),dp(48));
                        }
                    }
                    boolean enabled=at<0 || draft.size()>1;
                    TextView toggle=label(at<0?"Show":"Hide",14,enabled?RED:0xff757782);
                    toggle.setContentDescription((at<0?"Show ":"Hide ")+name);
                    toggle.setGravity(Gravity.CENTER);
                    toggle.setPadding(0,0,0,0);
                    if(enabled){
                        PhoneMotion.responsive(toggle);
                        toggle.setOnClickListener(v->{draft.toggle(id);run();});
                    }else toggle.setEnabled(false);
                    line.addView(toggle,dp(56),dp(48));
                    panel.addView(line,-1,-2);
                }
            }
        };
        render.run();
        if(settingsPages!=null){
            MobileSettingsPages pages=settingsPages;
            LinearLayout buttons=row();
            for(String name:new String[]{"Cancel","Save"}){
                TextView action=label(name,16,"Save".equals(name)?RED:-1);action.setGravity(Gravity.CENTER);
                action.setOnClickListener(v->{
                    if("Save".equals(name))applyTabs(draft);
                    pages.onBackPressed();
                });
                PhoneMotion.responsive(action);buttons.addView(action,new LayoutParams(0,dp(54),1));
            }
            LinearLayout content=row();content.setOrientation(VERTICAL);content.addView(panel);content.addView(buttons);
            pages.page("Bottom navigation",content);return;
        }
        new YourTubeDialog.Builder(host).setTitle("Bottom navigation").setView(panel)
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Reset",(d,i)->applyTabs(new PhoneTabs("")))
            .setPositiveButton("Save",(d,i)->applyTabs(draft)).show();
    }
    private void applyTabs(PhoneTabs next){
        boolean removed=navigation.index(page)>=0 && next.index(page)<0;
        navigation=next;
        write("tabs",next.save());
        if(removed && query.isEmpty())show(next.page(0),"");
        else tabs();
    }
    private final LinearLayout searchPanel;
    private EditText searchInput;

    private EditText searchField(String hint){
        EditText field=new EditText(host);
        field.setSingleLine();
        field.setHint(hint);
        applyTypingPreference(field);
        magnifier(field);
        field.setTextColor(-1);
        field.setTextSize(16);
        field.setHintTextColor(0xffb7bcc8);
        field.setPadding(dp(16),0,dp(16),0);
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(0xff272727);
        shape.setCornerRadius(dp(24));
        field.setBackground(shape);
        return field;
    }
    private void attachSearch(EditText input){
        FrameLayout box=new FrameLayout(host);
        input.setPaddingRelative(dp(16),0,dp(48),0);
        box.addView(input,-1,-1);
        ImageView clear=icon(R.drawable.yt_action_close,"Clear search",()->{
            input.setText("");
            if(page==HistorySearch.PAGE && input==searchInput){
                backToPage(3);
                return;
            }
            input.requestFocus();
        });
        clear.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.addView(clear,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.END|Gravity.CENTER_VERTICAL));
        clear.setVisibility(input.length()==0?GONE:VISIBLE);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable text){clear.setVisibility(text.length()==0?GONE:VISIBLE);}
        });
        searchPanel.addView(box,searchParams());
    }
    private LayoutParams searchParams(){
        LayoutParams params=new LayoutParams(-1,dp(48));
        params.setMargins(dp(12),0,dp(12),dp(10));
        return params;
    }
    private boolean historyPage(){return page==3 || page==HistorySearch.PAGE;}
    private boolean searchPage(){
        // Signed-out History can open a temporary global search, just like Home.
        if(historyPage())return YouTubeServiceManager.instance().getSignInService().isSigned();
        return page==2 || page==PhonePages.PLAYLIST_RESULTS || (page==0 && !query.isEmpty());
    }
    private void closeSearch(){closeSearch(true);}
    private void closeSearch(boolean refresh){
        if(searchInput==null)return;
        android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE);
        if(keyboard!=null && searchInput.hasFocus())keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(),0);
        if(channelStrip!=null && searchInput.getTag()==channelStrip)searchInput.setText("");
        searchInput.clearFocus();
        searchPanel.setVisibility(GONE);
        searchPanel.removeAllViews();
        searchInput=null;
        if(refresh && page==PhoneTabs.DOWNLOADS && !first)filterDownloads();
    }
    private void search(){
        if(searchInput==null){
            openSearch();
            YourTubeMotion.enter(searchPanel,dp(6));
        }
        EditText input=searchInput;
        input.requestFocus();
        input.selectAll();
        if(!flag("keyboardOff"))input.post(()->{
            if(input!=searchInput || !input.hasFocus())return;
            android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if(keyboard!=null)keyboard.showSoftInput(input,0);
        });
    }
    private void openSearch(){
        boolean history=historyPage() && searchPage();
        boolean saved=page==2 || page==PhonePages.PLAYLIST_RESULTS;
        EditText input=searchField(history?"Search history":saved?"Search saved playlists":"Search YouTube");
        searchInput=input;
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        if(searchPage())input.setText(query);
        input.setOnEditorActionListener((v,id,event)->{
            if(event!=null && event.getAction()!=android.view.KeyEvent.ACTION_DOWN)return true;
            String term=input.getText().toString().trim();
            if(history && term.isEmpty()){
                if(page==HistorySearch.PAGE)backToPage(3);
                else{
                    android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)host.getSystemService(Activity.INPUT_METHOD_SERVICE);
                    if(keyboard!=null)keyboard.hideSoftInputFromWindow(input.getWindowToken(),0);
                    input.clearFocus();
                }
            }else if(history)show(HistorySearch.PAGE,term);
            else if(saved || !term.isEmpty())show(saved?PhonePages.PLAYLIST_RESULTS:0,term);
            else if(searchPage())show(0,"");
            else closeSearch();
            return true;
        });
        attachSearch(input);
        if(!history){
            LinearLayout actions=row();
            actions.setPadding(dp(12),0,dp(12),0);
            searchAction(actions,saved?"Search YouTube":"Saved playlists",()->{
                String term=input.getText().toString().trim();
                if(saved && term.isEmpty()){show(0,"");search();}
                else show(saved?0:PhonePages.PLAYLIST_RESULTS,term);
            });
            if(!saved){
                searchAction(actions,"Voice",this::voice);
                View mic=actions.getChildAt(actions.getChildCount()-1);
                mic.setTag("searchVoice");
                mic.setVisibility(options.voice?VISIBLE:GONE);
            }
            searchPanel.addView(actions,-1,-2);
            actions.setVisibility(GONE);
            input.setOnFocusChangeListener((v,focused)->{
                if(focused)actions.setVisibility(VISIBLE);
            });
        }
        searchPanel.setVisibility(VISIBLE);
    }
    private void searchAction(LinearLayout actions,String name,Runnable run){
        int icon="Voice".equals(name)?R.drawable.yt_pref_mic:
                "Saved playlists".equals(name)?R.drawable.yt_pref_list:R.drawable.phone_search;
        TextView item=watchChip(name,icon,run);
        item.setSingleLine(false);
        item.setMaxLines(2);
        item.setPadding(dp(6),dp(6),dp(6),dp(6));
        LayoutParams lp=new LayoutParams(0,-2,1);
        lp.setMarginEnd(dp(6));
        actions.addView(item,lp);
    }
    private FrameLayout castButton(CastIcon icon){
        FrameLayout slot=new FrameLayout(host);
        slot.addView(icon,new FrameLayout.LayoutParams(dp(25),dp(20),Gravity.CENTER));
        icon.setOnClickListener(null);
        icon.setClickable(false);
        icon.setFocusable(false);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        slot.setFocusable(true);
        PhoneMotion.responsive(slot);
        slot.setOnClickListener(v->castMenu());
        updateCastButton(icon,NearbyLink.casting());
        return slot;
    }
    private void updateCastButton(CastIcon icon,boolean active){
        icon.update(active && NearbyLink.online());
        String label=NearbyLink.retryPaused()?"Retry TV connection":
                active?(NearbyLink.online()?"Cast controls and remote":"Reconnecting to TV"):
                NearbyLink.hasPeer(host)?"Cast to YourTube":RemoteSetup.SCAN;
        View slot=(View)icon.getParent();
        if(slot!=null && !TextUtils.equals(slot.getContentDescription(),label))slot.setContentDescription(label);
    }
    private PhoneRemote remoteCard;
    private void castMenu() {
        if(RemoteSetup.connecting(host) || NearbyLink.startingCast())return;
        if(GeneralData.instance(host).isChildModeEnabled()){notice("Linking is unavailable in child mode");return;}
        if(!NearbyLink.casting() && !NearbyLink.hasPeer(host)){
            RemoteSetup.scanCode(host);
            return;
        }
        if(!NearbyLink.online() && !NearbyLink.casting()){
            RemoteSetup.connect(host);
            return;
        }
        boolean active=NearbyLink.casting();
        String tv=NearbyLink.linkedTvName();
        Object session=NearbyLink.castSession();
        if(active && NearbyLink.remoteReady(session)){
            if(remoteCard!=null && remoteCard.isShowing())return;
            PhoneRemote card=new PhoneRemote(host,session,tv);
            remoteCard=card;
            card.setOnDismissListener(d->{if(remoteCard==card)remoteCard=null;});
            card.show();
            return;
        }
        menu(!NearbyLink.online()?"Offline · Disconnect pauses the TV on reconnection":tv==null?"Watch on TV":tv,
                active?new String[]{"Disconnect device","Manage TV","Remote"}:
                        new String[]{tv==null?"Cast to linked TV":"Cast to "+tv,"Manage TV",RemoteSetup.SCAN,RemoteSetup.TV_CODE},i->{
            if(active && session!=NearbyLink.castSession())return;
            if(!active && i==0 && NearbyLink.casting()){castMenu();return;}
            if(active && i==2){
                if(NearbyLink.remoteReady(session)){castMenu();return;}
                notice(NearbyLink.online()?"Update YourTube on the TV to use Remote.":"Reconnect the TV to use Remote.");
                return;
            }
            if(i==3) RemoteSetup.connectCode(host);
            else if(i==2) RemoteSetup.scanCode(host);
            else if(i==1) NearbyLink.choose(host);
            else if(active && NearbyLink.casting()) NearbyLink.command("disconnect",null,0);
            else if(!active && !NearbyLink.casting()) RemoteSetup.connect(host);
        });
    }
    private String flag(boolean b) {return b?"  ·  On":"  ·  Off";}
    public static com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView dialog(Activity host) {
        return new PhoneOptions(host);
    }
    private String key(String name) {return "mobile.v1."+name;}
    private String read(String name,String fallback) {
        String value=options.prefs.getProfileData(key(name));
        return value==null?fallback:value;
    }
    private boolean flag(String name) {return "1".equals(read(name,"0"));}
    // These profile preferences are shared by every bound card and label.
    private boolean largeText,showProgress;
    private void readCardOptions(){
        largeText=flag("large");
        showProgress=!flag("hideProgress");
    }
    private void write(String name,String value) {
        options.prefs.setProfileData(key(name),value);
        if("large".equals(name) || "hideProgress".equals(name))readCardOptions();
    }
    private void flip(String name) {write(name,flag(name)?"0":"1");}
    private Map<String,String> availableChannels(){
        Map<String,String> channels=new LinkedHashMap<>();
        List<Video> available=new ArrayList<>(pages.homeItems());
        available.addAll(videos);
        for(Video video:available){
            if(!TextUtils.isEmpty(video.channelId) && !TextUtils.isEmpty(video.getAuthor()))
                channels.put(video.channelId,video.getAuthor());
        }
        return channels;
    }
    private ImageView updateIcon;

    private void appUpdates() {
        String available=RepoUpdates.available(host),ready=RepoUpdates.ready(host);
        boolean auto=RepoUpdates.enabled(host);
        menu(settingsPages==null?"YourTube "+com.liskovsoft.smartyoutubetv2.tv.BuildConfig.VERSION_NAME:"App updates",
                new String[]{!ready.isEmpty()?"Verify online and install · "+ready:available.isEmpty()?"Check for updates":"Download update "+available,
                        "Daily checks on unmetered networks"+flag(auto)},i->{
            if(i==0)RepoUpdates.check(host,true);
            else {RepoUpdates.enable(host,!auto);appUpdates();}
        });
    }

    private MobileSettingsPages settingsPages;
    private void credits(){
        MobileSettingsPages pages=settingsPages;
        if(pages==null)return;
        LinearLayout list=row();list.setOrientation(VERTICAL);list.setPadding(dp(10),0,dp(10),dp(16));
        TextView credits=label("YourTube "+com.liskovsoft.smartyoutubetv2.tv.BuildConfig.VERSION_NAME+
            "\n\nBuilt on SmartTube by yuliskov and contributors. Video labels and segments by the SponsorBlock community. Alternative titles and thumbnails by the DeArrow community.",16,-1);
        credits.setMaxLines(Integer.MAX_VALUE);list.addView(credits);
        for(String file:new String[]{"Credits.txt","SmartTube-MIT.txt","Apache-2.0.txt","DoubleTapPlayerView-MIT.txt","J2V8-EPL-1.0.txt"}){
            String title=file.replace(".txt","").replace('-',' ');
            button(list,title,()->{
                try(java.io.InputStream input=host.getAssets().open(file);
                    java.util.Scanner scanner=new java.util.Scanner(input,"UTF-8").useDelimiter("\\A")){
                    TextView text=label(scanner.hasNext()?scanner.next():"",14,INK);
                    text.setMaxLines(Integer.MAX_VALUE);text.setTextIsSelectable(true);
                    text.setPadding(dp(18),dp(12),dp(18),dp(24));
                    pages.page(title,text);
                }catch(java.io.IOException unavailable){notice("Licence unavailable");}
            });
            SettingsIcons.attach((TextView)list.getChildAt(list.getChildCount()-1),"Licences",dp(21),dp(12));
        }
        pages.page("Version, licences and credits",list);
    }
    private void settings() {
        options.read();
        LinkedHashMap<String,Runnable> actions=new LinkedHashMap<>();
        actions.put("Accounts and sign-in",()->AccountSettingsPresenter.instance(host).show());
        actions.put("Language and region",()->LanguageSettingsPresenter.instance(host).show());
        actions.put("Home filters",this::filtersMenu);
        actions.put("Channel rules",()->options.manage(host,this::isAttachedToWindow,this::redraw,availableChannels()));
        actions.put("Appearance and accessibility",this::appearance);
        actions.put("Search and voice",this::searchOptions);
        actions.put("Bottom navigation",this::editTabs);
        actions.put("Video menu",this::customise);
        actions.put("Playback speed",()->speed(true));
        actions.put("Player, quality and audio",()->PlayerSettingsPresenter.instance(host).showMobile());
        actions.put("Touch controls and miniplayer",this::gestures);
        actions.put("Captions",()->SubtitleSettingsPresenter.instance(host).show());
        actions.put("Playlist and autoplay",this::queueSettings);
        actions.put("Comments and live chat",this::chatSettings);
        actions.put("SponsorBlock",this::sponsorSettings);
        actions.put("DeArrow",()->DeArrowSettingsPresenter.instance(host).show(()->{if(isAttachedToWindow())refreshCurrentPage();}));
        MobileSettingsPages dialog=settingsPages=new MobileSettingsPages(host);
        dialog.setOnDismissListener(d->{if(settingsPages==dialog)settingsPages=null;});
        actions.put("Downloads",this::downloadSettings);
        actions.put("Nearby link",this::watchOnTV);
        actions.put("History, network and background play",()->GeneralSettingsPresenter.instance(host).showMobile());
        actions.put("Backup and sync",()->SyncMenu.open(host));
        actions.put("Import and export",this::files);
        actions.put("Open YouTube links",()->com.liskovsoft.smartyoutubetv2.tv.ui.main.YouTubeLinkActivity.showSettings(host));
        actions.put("App updates",this::appUpdates);
        actions.put("Version, licences and credits",this::credits);
        actions.put("Reset settings",this::resetMenu);
        dialog.resetPage=key->resetPreferences(key,true);
        String[] hints={"Choose a profile or add a YouTube account","App language and content country",
            "Watched percentage, Shorts, live, films, views, mixes and members only","Upload age or hide a channel on Home",
            "Compact feed, text size, contrast and motion","Keyboard, speech and search history",
            "Reorder tabs or add Shorts, Trending and Profile. Swipe in the same order.",
            "Reorder or hide Play next, Download and Share","Default speed, from 0.25× to 3×",
            "Video presets, buffer, zoom, audio language, volume, delay and sleep timer","Double tap, hold to seek, swipe for volume or brightness, mirror video and timeline marker",
            "Subtitle size, position, colour and style","Repeat mode, skip Shorts, save and restore the queue",
            "Show the discussion button and simplify comments","Skip categories, markers, minimum duration, channel profiles and contributor ID",
            "Community titles, thumbnails and fallback images","Download quality, mobile data, metered Wi-Fi and saved videos",
            "Use your phone or tablet as a remote and control TV volume","Watch history, network preferences and background audio",
            "Pair devices, sync settings and schedule backups","YouTube Master Suite channel rules and Home preferences",
            "Choose YourTube as the default app for supported links in Android settings",
            "Check for updates from GitHub and manage automatic checks","Open source software and attribution","Restore one settings page or all preferences"};
        LinearLayout body=row();body.setOrientation(VERTICAL);body.setGravity(Gravity.TOP);body.setFitsSystemWindows(true);
        LinearLayout bar=row();action(bar,R.drawable.phone_settings_back,"Back",dialog::dismiss);
        TextView heading=label("Settings",23,-1);heading.setTypeface(Typeface.DEFAULT_BOLD);bar.addView(heading);
        body.addView(bar,-1,dp(58));
        EditText field=searchField("Search settings");
        dialog.searchField=field;
        body.addView(field,searchParams());
        ScrollView view=new MenuScrollView(host);LinearLayout rows=row();rows.setOrientation(VERTICAL);view.addView(rows);body.addView(view,-1,-1);
        Map<String,String> help=new LinkedHashMap<>();
        int i=0;
        for(String key:actions.keySet()){help.put(key,hints[i]);dialog.describe(key,hints[i++]);}
        Map<View,List<View>> sections=new LinkedHashMap<>();
        PhoneSettingIndex index=new PhoneSettingIndex();
        HorizontalScrollView suggestions=new HorizontalScrollView(host);
        suggestions.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=row();
        suggestions.addView(chips,-2,-2);
        suggestions.setVisibility(GONE);
        rows.addView(suggestions,-1,dp(48));
        for(String[] group:MobileSettingsPages.GROUPS){
            LinearLayout headingRow=row();headingRow.setOrientation(VERTICAL);
            if(!sections.isEmpty()){
                View divider=new View(host);divider.setBackgroundColor(0xff303036);
                headingRow.addView(divider,-1,dp(1));
            }
            TextView header=label(group[0],17,-1);header.setTypeface(Typeface.DEFAULT_BOLD);
            header.setPadding(dp(18),dp(20),dp(12),dp(8));
            androidx.core.view.ViewCompat.setAccessibilityHeading(header,true);
            headingRow.addView(header,-1,-2);rows.addView(headingRow,-1,-2);
            List<View> entries=new ArrayList<>();sections.put(headingRow,entries);
            for(int j=1;j<group.length;j++){
                String key=group[j];
                String name=MobileSettingsPages.title(key);
                TextView setting=label(name,16,-1);
                setting.setPaddingRelative(dp(20),dp(12),dp(18),dp(12));
                setting.setMinHeight(dp(56));setting.setMaxLines(Integer.MAX_VALUE);
                SettingsIcons.attach(setting,key,dp(22),dp(22));
                index.add(key,name+" "+help.get(key));
                setting.setTag(key);
                entries.add(setting);
                PhoneMotion.responsive(setting);
                setting.setOnClickListener(v->{
                    android.view.inputmethod.InputMethodManager input=(android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                    if(input!=null)input.hideSoftInputFromWindow(field.getWindowToken(),0);
                    field.clearFocus();actions.get(key).run();
                });
                rows.addView(setting,-1,-2);
            }
        }
        TextView none=label("No matching settings",15,INK);none.setVisibility(GONE);rows.addView(none);
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                String term=s.toString().trim().toLowerCase(Locale.ROOT);
                int matches=0;
                chips.removeAllViews();
                for(String completion:index.complete(term)){
                    TextView choice=label(completion,14,-1);
                    choice.setSingleLine();
                    choice.setContentDescription("Fill in "+completion);
                    PhoneMotion.responsive(choice);
                    choice.setOnClickListener(v->{
                        field.setText(completion);
                        field.setSelection(completion.length());
                    });
                    chips.addView(choice,-2,dp(48));
                }
                suggestions.scrollTo(0,0);
                suggestions.setVisibility(chips.getChildCount()>0?VISIBLE:GONE);
                for(Map.Entry<View,List<View>> section:sections.entrySet()){
                    boolean visible=false;
                    for(View child:section.getValue()){
                        boolean match=term.isEmpty() || index.matches(child.getTag().toString(),term);
                        child.setVisibility(match?VISIBLE:GONE);
                        if(match){matches++;visible=true;}
                    }
                    section.getKey().setVisibility(visible?VISIBLE:GONE);
                }
                none.setVisibility(matches==0?VISIBLE:GONE);view.scrollTo(0,0);
            }
        });
        dialog.root(body);
    }
    private void watchOnTV(){
        menu("Nearby link",new String[]{RemoteSetup.SCAN,RemoteSetup.TV_CODE,
                NearbyLink.hasPeer(host)?"Manage TV":"Pairing options",
                "Control TV volume with phone buttons"+flag(!flag("localVolumeKeys")),
                "Repeat while held"+flag(!flag("singleVolumeStep"))},i->{
            if(i<3 && GeneralData.instance(host).isChildModeEnabled()){
                android.widget.Toast.makeText(host,"Linking is unavailable in child mode",android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            if(i==0){RemoteSetup.scanForSettings(host);return;}
            if(i==1){RemoteSetup.connectCode(host,false);return;}
            if(i==2){NearbyLink.choose(host);return;}
            flip(i==3?"localVolumeKeys":"singleVolumeStep");
            NearbyLink.volumeChanged.run();
            watchOnTV();
        });
    }
    private void resetMenu(){
        List<String> keys=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        for(String[] group:MobileSettingsPages.GROUPS)for(int i=1;i<group.length;i++){
            String key=group[i];
            if(MobileResets.supports(key)){keys.add(key);labels.add(MobileSettingsPages.title(key));}
        }
        labels.add("Reset all settings");
        menu("Reset settings",labels.toArray(new String[0]),i->resetPreferences(i==keys.size()?null:keys.get(i),false));
    }
    private void resetPreferences(String key,boolean reopen){
        MobileResets.confirm(host,key,()->{
            options.read();readCardOptions();controlsState.invalidate();
            if(key==null || "Bottom navigation".equals(key))applyTabs(new PhoneTabs(read("tabs","")));
            if(key==null || "SponsorBlock".equals(key))refreshSponsor();
            if(key==null || "Watch on TV".equals(MobileSettingsPages.title(key)))NearbyLink.volumeChanged.run();
            if((key==null || "Gestures and miniplayer".equals(MobileSettingsPages.title(key)))
                    && playback!=null && presenter.getPlayer()!=null)
                presenter.getPlayer().setVideoFlipEnabled(options.player.isVideoFlipEnabled());
            if(key==null || "Playback speed".equals(key)){
                if(presenter.getPlayer()!=null)presenter.getPlayer().setSpeed(options.player.getSpeed());
            }
            if(key==null || "Search and voice".equals(MobileSettingsPages.title(key)))refreshSearchControls();
            if(key==null || "Appearance and accessibility".equals(MobileSettingsPages.title(key)))refreshCurrentPage();
            else if("Downloads".equals(key) && page==PhoneTabs.DOWNLOADS)downloadPage();
            else redraw();
            if(!reopen || settingsPages==null)return;
            switch(key){
                case "Home filters":filtersMenu();break;
                case "Player controls":gestures();break;
                case "Appearance":appearance();break;
                case "Search":searchOptions();break;
                case "Playlist and autoplay":queueSettings();break;
                case "Downloads":downloadSettings();break;
                case "Video menu":customise();break;
                case "Comments and live chat":chatSettings();break;
                case "SponsorBlock":sponsorSettings();break;
                case "Bottom navigation":editTabs();break;
                case "Nearby link":watchOnTV();break;
                case "App updates":appUpdates();break;
                default:break;
            }
        });
    }
    private interface SettingRow { void accept(String label,Runnable action); }
    private static String segmentLength(long ms){
        if(ms==0)return "Off";
        return (ms%1000==0?Long.toString(ms/1000):Double.toString(ms/1000.0))+" s";
    }
    private void sponsorSettings(){
        SponsorBlockData sb=SponsorBlockData.instance(host);
        String[] actions={"Skip","Skip with notice","Ask first","Do nothing","Mute"};
        List<String> rows=new ArrayList<>();
        List<Runnable> handlers=new ArrayList<>();
        Map<Integer,String> categories=new HashMap<>(),sections=new HashMap<>();
        SettingRow add=(label,run)->{rows.add(label);handlers.add(run);};
        Runnable update=()->{refreshSponsor();sponsorSettings();};
        add.accept("Enable SponsorBlock"+flag(sb.isSponsorBlockEnabled()),()->{
            sb.setSponsorBlockEnabled(!sb.isSponsorBlockEnabled());update.run();
        });
        add.accept("Channel profiles",()->SponsorPanel.manage(host,this::isAttachedToWindow));
        add.accept("Contributor account",()->SponsorAccount.open(host,this::isAttachedToWindow));
        SponsorOptions prefs=new SponsorOptions(host);
        add.accept("Advanced skip rules and presets",()->RuleSettings.open(host,update));
        sections.put(rows.size(),"Playback");
        add.accept("Skip only once"+flag(sb.isDontSkipSegmentAgainEnabled()),()->{
            sb.setDontSkipSegmentAgainEnabled(!sb.isDontSkipSegmentAgainEnabled());update.run();
        });
        add.accept("Minimum length · "+segmentLength(sb.getIgnoredDurationMs()),()->{
            String[] lengths=new String[41];
            for(int i=0;i<lengths.length;i++)lengths[i]=segmentLength(i*500L);
            menu("Minimum segment length",lengths,i->{sb.setIgnoredDurationMs(i*500L);update.run();});
        });
        add.accept("Paid content notification"+flag(sb.isPaidContentNotificationEnabled()),()->{
            sb.setPaidContentNotificationEnabled(!sb.isPaidContentNotificationEnabled());sponsorSettings();
        });
        sections.put(rows.size(),"Actions and timeline markers");
        for(String key:sb.getAllCategories()){
            categories.put(rows.size(),key);
            boolean marker=sb.isColorMarkerEnabled(key);
            Runnable toggle=()->{
                if(marker)sb.disableColorMarker(key);else sb.enableColorMarker(key);
                update.run();
            };
            if(com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment.CATEGORY_POI_HIGHLIGHT.equals(key)){
                add.accept("Highlight · "+SponsorOptions.HIGHLIGHTS[prefs.highlight(sb)],()->SponsorAdvanced.highlight(host,update));continue;
            }
            Integer res=sb.getLocalizedRes(key);
            String name=res==null?key:host.getString(res);
            int action=sb.getAction(key);
            String state=action>=0 && action<actions.length?actions[action]:"Default";
            add.accept(name+" · "+state+"\nMarker "+(marker?"on":"off"),()->{
                String[] choices=Arrays.copyOf(actions,actions.length+1);
                choices[actions.length]=marker?"Hide timeline marker":"Show timeline marker";
                menu(name,choices,i->{
                    if(i==actions.length)toggle.run();
                    else {sb.setAction(key,i);update.run();}
                });
            });
        }
        add.accept("Category colours",()->SponsorAdvanced.colours(host,update));
        sections.put(rows.size(),"Chapters and labels");
        for(int n=0;n<SponsorOptions.KEYS.length;n++){
            String key=SponsorOptions.KEYS[n];
            add.accept(SponsorOptions.LABELS[n]+flag(prefs.on(key)),()->{prefs.put(key,!prefs.on(key));update.run();});
        }
        sections.put(rows.size(),"Thumbnails");
        add.accept("Thumbnail labels"+flag(!flag("hideSponsorLabels")),()->{flip("hideSponsorLabels");sponsorSettings();});
        sections.put(rows.size(),"Service");
        add.accept("Service and drafts",()->ServiceSettings.open(host,update));
        add.accept("SponsorBlock compatibility",()->CatalogSettings.open(host,update));
        add.accept("SponsorBlock backup",()->BackupSettings.open(host,update));

        add.accept("Service status",()->com.liskovsoft.smartyoutubetv2.common.utils.Utils.openLink(host,host.getString(com.liskovsoft.smartyoutubetv2.common.R.string.content_block_status_url)));
        add.accept("About SponsorBlock",()->com.liskovsoft.smartyoutubetv2.common.utils.Utils.openLink(host,host.getString(com.liskovsoft.smartyoutubetv2.common.R.string.content_block_provider_url)));
        if(settingsPages==null){
            MobileSettingsPages dialog=settingsPages=new MobileSettingsPages(host);
            dialog.setOnDismissListener(d->{if(settingsPages==dialog)settingsPages=null;});
            dialog.show();
        }
        settingsPages.render("SponsorBlock",rows.toArray(new String[0]),i->handlers.get(i).run(),categories,sections);
    }
    private void refreshCurrentPage(){
        if(pages.current==null)return;
        resizeAnchor=null;
        rememberPage();
        display(pages.current!=null?pages.current:pages.visit(navigation.page(0),""));
    }
    private void appearance(){
        menu("Appearance",new String[]{"Compact feed"+flag(flag("compact")),"Larger text"+flag(flag("large")),
            "High contrast"+flag(options.highContrast),"Reduce motion"+flag(options.reduceMotion),
            "Show watch progress"+flag(!flag("hideProgress"))},i->{
            if(i==0)flip("compact");
            if(i==1)flip("large");
            if(i==2)options.highContrast=!options.highContrast;
            if(i==3)options.reduceMotion=!options.reduceMotion;
            if(i==4)flip("hideProgress");
            if(i==2 || i==3)options.save(host);
            refreshCurrentPage();appearance();
        });
    }
    private void searchOptions(){
        SearchData data=SearchData.instance(host);
        menu("Search",new String[]{"Voice search"+flag(options.voice),"Show keyboard automatically"+flag(!flag("keyboardOff")),
            "Typing suggestions"+flag(!data.isTypingCorrectionDisabled()),"Save search history"+flag(!data.isSearchHistoryDisabled())},i->{
            if(i==0){options.voice=!options.voice;options.save(host);}
            if(i==1)flip("keyboardOff");
            if(i==2)data.setTypingCorrectionDisabled(!data.isTypingCorrectionDisabled());
            if(i==3)data.setSearchHistoryDisabled(!data.isSearchHistoryDisabled());
            if(i==0 || i==2)refreshSearchControls();
            searchOptions();
        });
    }
    private void refreshSearchControls(){
        if(settingsPages!=null && settingsPages.searchField!=null)applyTypingPreference(settingsPages.searchField);
        if(searchInput==null)return;
        View mic=searchPanel.findViewWithTag("searchVoice");
        if(mic!=null)mic.setVisibility(options.voice?VISIBLE:GONE);
        applyTypingPreference(searchInput);
    }
    private void applyTypingPreference(EditText input){
        int mask=android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        int type=(input.getInputType() & ~mask) | (SearchData.instance(host).isTypingCorrectionDisabled()?mask:0);
        if(type==input.getInputType())return;
        int start=input.getSelectionStart(),end=input.getSelectionEnd();
        input.setInputType(type);
        if(start>=0 && end>=0)input.setSelection(start,end);
    }
    private void voice(){
        if(!options.voice)return;
        android.content.Intent intent=new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        if(!(host instanceof com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity))return;
        // Our FragmentActivity swallows ActivityNotFoundException in the two-argument overload.
        try{host.startActivityForResult(intent,725,null);}
        catch(android.content.ActivityNotFoundException | SecurityException | IllegalStateException e){
            PhoneNotice.show(host,"Voice search unavailable. Type your search instead.");
            return;
        }
        String scope=sessionOwner();
        java.lang.ref.WeakReference<PhoneScreen> request=new java.lang.ref.WeakReference<>(this);
        ((com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity)host).addOnResult((code,result,data)->{
            PhoneScreen screen=request.get();
            if(code!=725 || result!=Activity.RESULT_OK || data==null || screen==null || !screen.isAttachedToWindow()
                    || !scope.equals(screen.sessionOwner()) || !FeedOptions.voiceAllowed(screen.host))return;
            List<String> matches=data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if(matches!=null)for(String match:matches){
                if(!TextUtils.isEmpty(match) && !match.trim().isEmpty()){screen.show(0,match.trim());return;}
            }
            screen.notice("No speech detected. Try again.");
        });
    }
    private void chooseMarker(){
        android.content.Intent picker=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
            .setType("image/*").addCategory(android.content.Intent.CATEGORY_OPENABLE);
        String scope=options.prefs.activeScope();
        ((com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity)host).addOnResult((request,result,data)->{
            if(request!=812 || result!=Activity.RESULT_OK || data==null || data.getData()==null)return;
            android.net.Uri uri=data.getData();
            if(!"content".equals(uri.getScheme()))return;
            new Thread(()->{
                try{
                    BitmapFactory.Options decode=new BitmapFactory.Options();
                    decode.inJustDecodeBounds=true;
                    try(java.io.InputStream stream=host.getContentResolver().openInputStream(uri)){
                        BitmapFactory.decodeStream(stream,null,decode);
                    }
                    if(decode.outWidth<1 || decode.outHeight<1 || decode.outWidth>16384 || decode.outHeight>16384 ||
                        !Arrays.asList("image/png","image/jpeg","image/webp").contains(decode.outMimeType))throw new java.io.IOException();
                    decode.inJustDecodeBounds=false;decode.inSampleSize=1;
                    while(Math.max(decode.outWidth,decode.outHeight)/decode.inSampleSize>192)decode.inSampleSize*=2;
                    Bitmap loaded;
                    try(java.io.InputStream stream=host.getContentResolver().openInputStream(uri)){
                        loaded=BitmapFactory.decodeStream(stream,null,decode);
                    }
                    if(loaded==null)throw new java.io.IOException();
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                    Bitmap.createScaledBitmap(loaded,64,64,true).compress(Bitmap.CompressFormat.PNG,100,out);
                    String png=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
                    post(()->{
                        if(!isAttachedToWindow() || !scope.equals(options.prefs.activeScope()))return;
                        write("markerImage",png);write("marker","Custom");controlsState.invalidate();gestures();
                    });
                }catch(Exception e){post(()->notice("Choose a PNG, JPEG or WebP image."));}
            },"YourTube marker").start();
        });
        try{host.startActivityForResult(picker,812);}
        catch(android.content.ActivityNotFoundException e){notice("No Android image picker available.");}
    }
    private void gestures(){
        menu("Player controls",new String[]{"Double tap to seek"+flag(!flag("noTap")),"Double-tap interval · "+read("jump","10")+" seconds",
            "Mirror video"+flag(options.player.isVideoFlipEnabled()),"Compact controls"+flag(flag("compactPlayer")),
            "Timeline marker · "+read("marker","Red"),"Previous button"+flag(flag("prev")),"Pause on return to Home"+flag(options.homePlayback==1),"Show miniplayer"+flag(!flag("hideMini")),"Timeline markers"+flag(options.markers),
            "Picture-in-picture on Home"+flag(homeMode(PlayerData.BACKGROUND_MODE_PIP)),"Full screen gestures"},i->{
            if(i==10){PhoneGestures.open(host,this::gestures);return;}
            if(i==0)flip("noTap");
            if(i==1){String[] values={"5","10","15","20","30","60"};menu("Double-tap interval in seconds",values,j->{write("jump",values[j]);gestures();});return;}
            if(i==2){options.player.setVideoFlipEnabled(!options.player.isVideoFlipEnabled());
                if(playback!=null && presenter.getPlayer()!=null)presenter.getPlayer().setVideoFlipEnabled(options.player.isVideoFlipEnabled());}
            if(i==3)flip("compactPlayer");
            if(i==4){String[] values={"Red","White","YourTube","Choose an image"};menu("Timeline marker",values,j->{if(j==3){chooseMarker();return;}write("markerImage","");write("marker",values[j]);controlsState.invalidate();gestures();});return;}
            if(i==5)flip("prev");
            if(i==6){options.homePlayback=options.homePlayback==1?0:1;options.save(host);}
            if(i==7)flip("hideMini");
            if(i==8){options.markers=!options.markers;options.save(host);}
            if(i==9){
                options.player.setHomePip(GeneralData.instance(host),!homeMode(PlayerData.BACKGROUND_MODE_PIP));
            }
            controlsState.invalidate();gestures();
        });
    }
    private void queueSettings(){
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        menu("Playlist and autoplay",new String[]{"Playback and repeat mode","Respect playback mode for playlist"+flag(tweaks.isQueueRespectsPlaybackMode()),
            "Skip Shorts during playback"+flag(options.player.isSkipShortsEnabled()),"Clear upcoming videos on phone","Save upcoming videos to this profile","Restore saved playlist","Remove saved playlist"},i->{
            if(i==0){PlayerSettingsPresenter.instance(host).showPlaybackMode();return;}
            if(i==1)tweaks.setQueueRespectsPlaybackMode(!tweaks.isQueueRespectsPlaybackMode());
            if(i==2)options.player.setSkipShortsEnabled(!options.player.isSkipShortsEnabled());
            if(i>=4){savedQueue(i);return;}
            if(i==3){
                long revision=Playlist.instance().orderRevision();
                boolean live=localQueueActive();
                menu("Clear upcoming videos on this phone?",new String[]{"Cancel","Clear playlist"},j->{
                    if(j==1)clearLocalUpcoming(revision,live);
                });
                return;
            }
            queueSettings();
        });
    }
    private void savedQueue(int action){
        String scope=sessionOwner();
        String account=AppPrefs.accountKey(com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount());
        String saved="saved."+(account==null?"guest":account);
        Playlist list=Playlist.instance();
        if(action==6){menu("Forget the saved playlist?",new String[]{"Cancel","Forget"},i->{if(i==1 && scope.equals(sessionOwner()))write(saved,"[]");});return;}
        try{
            if(action==4){
                JSONArray items=new JSONArray();
                if(NearbyLink.casting()){
                    JSONArray remote=NearbyLink.state().optJSONArray("queue");
                    int start=NearbyLink.state().optBoolean("fullQueue")?
                            Math.max(0,NearbyLink.state().optInt("queuePosition")):0;
                    if(remote!=null)for(int i=start;i<remote.length();i++)items.put(remote.getJSONObject(i));
                }else{
                    List<Video> next=localQueueActive()?list.getAllAfterCurrent():list.getAll();
                    if(next!=null)for(Video v:next)if(v!=null && v.videoId!=null)
                        items.put(new JSONObject().put("id",v.videoId).put("title",v.getTitle()));
                }
                if(items.length()==0){notice("There are no upcoming videos to save.");return;}
                String data=items.toString();
                menu("Save "+items.length()+" videos on this phone?",new String[]{"Cancel","Replace saved playlist"},i->{
                    if(i==1 && scope.equals(sessionOwner()))notice(options.prefs.setProfileData(key(saved),data)?"Playlist saved":"Couldn’t save playlist");
                });
                return;
            }
            JSONArray data=new JSONArray(read(saved,"[]"));
            if(data.length()==0){notice("No playlist saved on this profile.");return;}
            if(NearbyLink.casting()){notice("Disconnect casting to restore the phone playlist.");return;}
            List<Video> next=new ArrayList<>();
            for(int j=0;j<data.length();j++)next.add(unpack(data.getJSONObject(j)));
            long revision=list.orderRevision();
            boolean live=localQueueActive();
            menu("Replace upcoming videos on this phone?",new String[]{"Cancel","Restore "+next.size()+" videos"},i->{
                if(i!=1)return;
                if(!scope.equals(sessionOwner()) || NearbyLink.casting())return;
                if(!sameLocalQueue(revision,live)){notice("Queue changed. Please try again.");return;}
                if(!list.restoreTail(next,live)){notice("Saved playlist is incomplete");return;}
                refreshLocalQueue();
            });
        }catch(JSONException e){notice("Couldn’t read the saved playlist.");}
    }
    private void chatSettings(){
        menu("Comments and live chat",new String[]{"Discussion button"+flag(!flag("hideChat")),"Open live chat automatically"+flag(options.player.isLiveChatEnabled()),
            "Compact comments"+flag(flag("compactComments"))},i->{
            if(i==0)flip("hideChat");
            if(i==1)options.player.setLiveChatEnabled(!options.player.isLiveChatEnabled());
            if(i==2)flip("compactComments");
            controlsState.invalidate();chatSettings();
        });
    }
    private boolean chatOpen;
    private com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver chatReceiver;
    public static void chat(Activity host,com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver receiver){
        PhoneScreen screen=host.findViewById(android.R.id.content).findViewWithTag("mobileRoot");
        if(screen==null)return;
        if(screen.chatReceiver!=null)screen.chatReceiver.setCallback(null);
        screen.chatReceiver=receiver;
        if(receiver!=null)screen.openChat();
        else if(screen.chatOpen)screen.closeChat(true);
    }
    private void closeChat(boolean restorePrevious){
        chatOpen=false;
        if(chatReceiver!=null){
            chatReceiver.setCallback(null);
            chatReceiver=null;
            ChatController live=presenter.getController(ChatController.class);
            if(live!=null)live.closeTemporaryChat();
        }
        if(restorePrevious && pages.current!=null && isAttachedToWindow() && !host.isFinishing())display(pages.current);
    }
    private void openChat(){
        clearConnectionProblem();
        if(loading!=null)loading.dispose();
        branding.dispose();
        if(playlists!=null)playlists.dispose();
        closeSearch(false);
        rememberPage();restore=null;feed.setGravity(Gravity.TOP);
        hideChannels();
        resetCards();chatOpen=true;page=5;query="";tabs();feed.removeAllViews();videos.clear();
        button(feed,"Live chat - Close",()->closeChat(true));
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver activeChat=chatReceiver;
        activeChat.setCallback(new com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver.Callback(){
            @Override public void onChatItem(com.liskovsoft.mediaserviceinterfaces.data.ChatItem item){
                post(()->{
                    if(!chatOpen || item==null || chatReceiver!=activeChat || !isAttachedToWindow())return;
                    boolean follow=!scroll.canScrollVertically(1);
                    if(feed.getChildCount()>120)feed.removeViewAt(1);
                    TextView line=label(item.getAuthorName()+"  ·  "+item.getMessage(),15,INK);
                    line.setMaxLines(8);feed.addView(line,-1,-2);
                    if(follow)scroll.post(()->scroll.fullScroll(FOCUS_DOWN));
                });
            }
            @Override public void onClosed(boolean failed){
                post(()->{
                    if(!chatOpen || chatReceiver!=activeChat || !isAttachedToWindow())return;
                    if(!failed)feed.addView(label("Live chat ended",15,INK),1);
                    else button(feed,"Live chat disconnected - Retry",()->{
                        if(!chatOpen || chatReceiver!=activeChat)return;
                        ChatController live=presenter.getController(ChatController.class);
                        if(live!=null)live.openTemporaryChat();
                    });
                    scroll.post(()->scroll.fullScroll(failed?FOCUS_DOWN:FOCUS_UP));
                });
            }
        });
    }
    private void discuss(){
        if(chatOpen){closeChat(true);return;}
        if(chatReceiver!=null){openChat();return;}
        int chat=com.liskovsoft.smartyoutubetv2.common.R.id.action_chat;
        ChatController live=presenter.getController(ChatController.class);
        CommentsController comments=presenter.getController(CommentsController.class);
        if(live!=null && live.openTemporaryChat())return;
        if(comments!=null)comments.onButtonClicked(chat,0);
    }
    private void files(){
        menu("Import and export",new String[]{"Export Master Suite channel rules","Merge channel rules","Replace channel rules",
            "Export Home preferences","Restore Home preferences"},i->new PhoneFiles(host,options,this::redraw).choose(i));
    }
    private void refreshSponsor() {
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController ctrl=
            presenter.getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
        if(playback!=null && ctrl!=null) ctrl.refresh();
    }
    private YourTubeAppearance lastAppearance;
    private void refreshFiltersIfChanged(){
        // AppPrefs invalidates the profile's appearance on a successful filter
        // write (including sync). Avoid opening its file every half-second.
        YourTubeAppearance appearance=YourTubeAppearance.get(host);
        if(appearance==lastAppearance)return;
        lastAppearance=appearance;
        String raw=options.prefs.getProfileData(FeedOptions.KEY);
        if(Objects.equals(filters,raw))return;
        if(!videos.isEmpty())redraw();
        else {options.read();filters=options.loadedFilters();}
    }
    private void redraw() {
        options.read();
        filters=options.loadedFilters();
        if(page==0 && query.isEmpty()) {
            if(restore==null && scroll.getScrollY()>0)restore=capturePosition();
            renderWindow();
        }
    }
    private void filtersMenu() {
        options.read();
        FeedFilter f=options.f;
        MediaServiceData data=MediaServiceData.instance();
        int upcoming=MediaServiceData.CONTENT_UPCOMING_HOME;
        boolean shared=data.isContentHidden(upcoming);
        String scope=owner;
        List<String> labels=new ArrayList<>(Arrays.asList("Hide watched"+flag(f.hideWatched || f.freshOnly),
            PhoneFeed.threshold(f.freshOnly,f.hideWatched,f.threshold),
            "Only unwatched"+flag(f.freshOnly),"Hide Shorts"+flag(f.shorts),"Hide live"+flag(f.live),"Hide upcoming"+(shared?" \u00b7 On (shared)":flag(f.upcoming)),
            "Films · "+HomeFilters.FILMS[options.home.films],"Minimum views · "+HomeFilters.VIEWS[options.home.views]));
        for(HomeFilters.Rule r:HomeFilters.Rule.values()) labels.add(r.title+flag(options.home.hides(r)));
        menu("Home filters",labels.toArray(new String[0]),i->{
            switch(i) {
                case 0:f.hideWatched=!(f.hideWatched || f.freshOnly);f.freshOnly=false;break;
                case 1:menu("Count as watched",new String[]{"50%","75%","80%","90%","95%","100%"},j->{f.hideWatched=true;f.freshOnly=false;f.threshold=new int[]{50,75,80,90,95,100}[j];save();});return;
                case 2:f.freshOnly=!f.freshOnly;if(f.freshOnly)f.hideWatched=true;break;
                case 3:f.shorts=!f.shorts;break;
                case 4:f.live=!f.live;break;
                case 5:
                    if(!shared){f.upcoming=!f.upcoming;break;}
                    new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Hide upcoming")
                        .setMessage("Turn off the shared Home filter for all profiles and this profile's Home rule?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Turn off",(d,index)->{
                            if(!isAttachedToWindow() || !scope.equals(sessionOwner()))return;
                            f.upcoming=false;
                            if(options.save(host)){
                                data.setContentHidden(upcoming,false);
                                pages.invalidateHome();
                                if(page==0 && query.isEmpty())display(pages.current);
                            }
                            filtersMenu();
                        }).show();
                    return;
                case 6:menu("Films",HomeFilters.FILMS,j->{options.home.films=j;save();});return;
                case 7:menu("Minimum views",HomeFilters.VIEWS,j->{options.home.views=j;save();});return;
                default:HomeFilters.Rule rule=HomeFilters.Rule.values()[i-8];options.home.set(rule,!options.home.hides(rule));
            }
            save();
        });
    }
    private void save() {options.save(host);redraw();filtersMenu();}
    private float playbackSpeed(){
        PlaybackView player=presenter.getPlayer();
        float speed=player==null || !player.isEngineInitialized()?0:player.getSpeed();
        return speed>0?speed:options.player.getSpeed();
    }
    private void speed(boolean setDefault) {
        String[] rates=new String[12];
        float active=setDefault?options.player.getSpeed():playbackSpeed();
        int selected=-1;
        for(int j=0;j<rates.length;j++){
            float rate=.25f+j*.25f;
            rates[j]=rate+"×";
            if(Math.abs(active-rate)<.001f)selected=j;
        }
        menu("Playback speed",rates,selected,i->{
            float rate=.25f+i*.25f;
            if(setDefault)options.player.setAllSpeedEnabled(true);
            if(setDefault || !com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.CastJournal.isPrivatePlayback())
                options.player.setSpeed(rate);
            if(presenter.getPlayer()!=null) presenter.getPlayer().setSpeed(rate);
            controlsState.invalidate();
        });
    }
    static final String[] ACTIONS={"Play next","Add to queue","Channel rule","Download","SponsorBlock channel profile","Share","Open channel","Compare DeArrow","Save to playlist"};
    private static final String AGE_FILTER="Filter by upload age";
    private static final String EXTRA="More options";
    static String defaultGroup(String key){
        return key.equals("SponsorBlock channel profile") || key.equals("Compare DeArrow")?EXTRA:"";
    }
    private String groupFor(String key){return read("group."+key,defaultGroup(key));}
    private static String actionLabel(String key){
        if(key.equals("Channel rule"))return AGE_FILTER;
        return key.equals("Open channel")?"Go to channel":key;
    }
    private List<String> order(){
        List<String> list=new ArrayList<>();
        for(String s:read("order","").split(","))if(Arrays.asList(ACTIONS).contains(s) && !list.contains(s))list.add(s);
        if(list.isEmpty())Collections.addAll(list,"Play next","Add to queue","Open channel");
        if(!list.contains("Save to playlist"))list.add(list.indexOf("Add to queue")+1,"Save to playlist");
        for(String s:ACTIONS)if(!list.contains(s))list.add(s);
        return list;
    }
    private void customise(){
        List<String> names=order();List<String> labels=new ArrayList<>();
        for(String name:names)labels.add(actionLabel(name)+flag(!flag("hide."+name))+(groupFor(name).isEmpty()?"":" · "+groupFor(name)));
        if(settingsPages==null)labels.add("Reset video menu");
        menu("Video menu",labels.toArray(new String[0]),i->{
            if(i==names.size()){write("order","");for(String s:names){write("hide."+s,"0");write("group."+s,defaultGroup(s));}customise();return;}
            String name=names.get(i);
            menu(actionLabel(name),new String[]{flag("hide."+name)?"Show":"Hide","Move up","Move down","Move to top","Choose submenu"},j->{
                if(j==4){groupEditor(name);return;}
                if(j==0)flip("hide."+name);
                else{names.remove(i);names.add(j==3?0:Math.max(0,Math.min(names.size(),i+(j==1?-1:1))),name);write("order",TextUtils.join(",",names));}
                customise();
            });
        });
    }
    private void groupEditor(String name){
        EditText field=new EditText(host);field.setSingleLine();field.setText(groupFor(name));
        field.setHint("For example, Save / Later");
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Submenu for "+actionLabel(name))
            .setMessage("Use / between levels, up to three. Leave blank for the main menu.")
            .setView(field).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,i)->{
                String value=field.getText().toString().trim();
                String[] levels=value.split("/",-1);
                if(levels.length>3){notice("Choose up to three levels");return;}
                for(int j=0;j<levels.length;j++){
                    levels[j]=levels[j].trim();
                    if(levels[j].length()>30 || !value.isEmpty() && levels[j].isEmpty()){notice("Use 1–30 characters for each level");return;}
                }
                write("group."+name,TextUtils.join("/",levels));customise();
            }).show();
    }
    private void reportVideo(Video video){
                    new YourTubeDialog.Builder(host).setTitle("Report on YouTube")
                        .setMessage("Open the video in YouTube, then select More and Report to choose a reason.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Open YouTube",(dialog,which)->{
                            android.content.Intent open=new android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://www.youtube.com/watch?v="+android.net.Uri.encode(video.videoId)));
                            try{host.startActivity(open.setPackage("com.google.android.youtube"));}
                            catch(android.content.ActivityNotFoundException unavailable){
                                try{host.startActivity(open.setPackage(null));}
                                catch(android.content.ActivityNotFoundException missing){notice("YouTube is unavailable");}
                            }
                        }).show();
    }
    private void markCardWatched(Video video){
        if(!owner.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
        long duration=video.getDurationMs();
        if(duration<=0){notice("Video duration unavailable");return;}
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().updateHistory(video,duration);
        video.markFullyViewed();
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.instance(host).save(
                new com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State(video,duration,duration));
        Playlist.instance().sync(video);
        if(page==0 && query.isEmpty())redraw();
        else if(visibleFeed.contains(video))renderWindow();
        notice("Marked as watched");
    }

    private void blockHomeChannel(String id,String name){
        if(TextUtils.isEmpty(id) || !owner.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
        String label=TextUtils.isEmpty(name)?id:name;
        new YourTubeDialog.Builder(host).setTitle("Block "+label+"?")
            .setMessage("Hide this channel from Home only. You can undo this in Settings under Channel rules.")
            .setNegativeButton("Cancel",null).setPositiveButton("Block channel",(dialog,index)->{
                if(!isAttachedToWindow() || !owner.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
                options.read();
                try{
                    org.json.JSONObject rule=options.rules.optJSONObject(id);
                    if(rule==null)rule=new org.json.JSONObject();
                    if(rule.optInt("age")>0)rule.put("blockedAge",rule.optInt("age"));
                    options.rules.put(id,rule.put("enabled",true).put("name",label).put("age",-1));
                    if(options.save(host)){redraw();notice("Channel blocked on Home");}
                }catch(org.json.JSONException error){options.read();notice("Couldn’t save channel rule");}
            }).show();
    }

    private void feedback(Video video,boolean channel){
        if(video.mediaItem==null || !owner.equals(sessionOwner()))return;
        String scope=owner;
        PhonePages.Page origin=pages.current;
        MediaItem item=video.mediaItem;
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        String token=channel?item.getFeedbackToken2():item.getFeedbackToken();
        Observable<String> source=!TextUtils.isEmpty(token)?Observable.just(token):
            api.getFeedbackTokensObserve(item.getFeedbackEndpoint()).map(tokens->{
                if(tokens.size()!=2)throw new IllegalStateException();
                return tokens.get(channel?1:0);
            });
        queueRequests.add(source.firstOrError().flatMapCompletable(value->{
            if(TextUtils.isEmpty(value)||!scope.equals(sessionOwner()))return io.reactivex.Completable.error(new IllegalStateException());
            return api.markAsNotInterestedObserve(value).ignoreElements();
        }).subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
          .subscribe(()->completeFeedback(scope,origin,video,channel),
                  error->notice("Couldn’t send feedback. Try again later.")));
    }
    private void completeFeedback(String scope,PhonePages.Page origin,Video video,boolean channel){
        if(!scope.equals(sessionOwner()))return;
        if(origin!=null)removeFeedbackRows(origin.items,video,channel);
        if(origin!=pages.current || chatOpen)return;
        removeFeedbackRows(videos,video,channel);
        redraw();
        PhoneNotice.show(host,"Feedback sent");
    }
    private static void removeFeedbackRows(List<Video> rows,Video video,boolean channel){
        for(Iterator<Video> it=rows.iterator();it.hasNext();){
            Video entry=it.next();
            if(Objects.equals(video.videoId,entry.videoId) || channel && !TextUtils.isEmpty(video.channelId)
                    && video.channelId.equals(entry.channelId))it.remove();
        }
    }
    private void removePlaylistLike(PhonePages.Page source,Video video,PlaylistSave.Scope owner){
        if(!pendingVotes.add(video.videoId))return;
        PlaylistSave.Scope active=()->owner.valid() && AccountsData.instance(host).isPasswordAccepted() &&
                !GeneralData.instance(host).isChildModeEnabled();
        MediaItem item=com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(video);
        queueRequests.add(PhonePlaylistEdit.removeLike(YouTubeServiceManager.instance().getMediaItemService(),item,active)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .doFinally(()->pendingVotes.remove(video.videoId))
                .subscribe(()->{
                    if(!active.valid())return;
                    showQueueRating(video.videoId,MediaItemMetadata.LIKE_STATUS_INDIFFERENT);
                    playlistRowRemoved(source,"LL",video);
                    PhoneNotice.show(host,"Removed from Liked videos");
                },error->{if(active.valid())notice("Couldn’t remove this like. Refresh Liked videos and try again.");}));
    }
    private void playlistRowRemoved(PhonePages.Page source,String id,Video video){
        removeFeedbackRows(source.items,video,false);
        if(chatOpen || page!=6 || !id.equals(PhonePlaylistEdit.playlistId(pages.current)))return;
        if(source!=pages.current)removeFeedbackRows(pages.current.items,video,false);
        if(!ids.remove(video.videoId))return;
        if(restore==null && scroll.getScrollY()>0)restore=capturePosition();
        removeFeedbackRows(videos,video,false);
        renderWindow();
        if(videos.isEmpty() && pages.current.feed.cursors.isEmpty()){
            feed.removeAllViews();
            feed.addView(label("No videos in this playlist",15,INK));
        }
    }
    private void more(Video v){more(v,"",v==playingRow);}
    private void more(Video v,String path,boolean nowPlaying) {
        CastPage origin=castPage!=null && castPage.owns(v)?castPage:null;
        boolean remote=NearbyLink.casting();
        Object castSession=NearbyLink.castSession();
        Playlist list=Playlist.instance();
        boolean edit=queueItems.containsKey(v);
        if((edit || v==playingRow) && remote!=renderedRemote()){
            queue();notice("Casting changed. Please try again.");return;
        }
        List<String> actions=new ArrayList<>();
        long revision=edit && renderedQueue!=null?renderedQueue.revision:list.orderRevision();
        int count=editableRows;
        int index=edit?queueItems.get(v):-1;
        Map<String,Integer> moves=new LinkedHashMap<>();
        if(edit && path.isEmpty() && index>=0){
            if(!nowPlaying){
                moves.put("Remove from queue",0);
                actions.add("Remove from queue");
            }
            if(index>0)moves.put("Move up",-1);
            if(index<count-1)moves.put("Move down",1);
            if(index>1)moves.put("Move to top",-index);
            if(index<count-2)moves.put("Move to bottom",count-index-1);
        }
        String historyOwner=owner;
        PhonePages.Page historyOrigin=pages.current;
        boolean adult=!GeneralData.instance(host).isChildModeEnabled();
        boolean feedRow=path.isEmpty() && !edit && !nowPlaying && adult;
        String playlistId=feedRow && page==6 && origin==null && !chatOpen && AccountsData.instance(host).isPasswordAccepted()?
                PhonePlaylistEdit.removalId(historyOrigin,v,videos):null;
        String playlistTitle=playlistId!=null?PhonePlaylistEdit.removalTitle(historyOrigin,playlistId):null;
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.Selection selection=playlistId==null?null:
                com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().selection();
        if(feedRow){
            if(origin==null && PhoneHistoryRemoval.available(historyOrigin,v,videos))
                actions.add("Remove from watch history");
            if(!remote && !v.playDownload && !TextUtils.isEmpty(v.videoId) && !v.isLive && !v.isUpcoming){
                if(options.progress(v)>0)actions.add("Play from start");
                actions.add("Play incognito");
            }
        }
        if(path.isEmpty() && adult && !"WL".equals(playlistId))actions.add(PlaylistSave.WATCH_LATER);
        Map<String,String> submenus=new HashMap<>();
        for(String name:order()) {
            if(flag("hide."+name) || (edit || nowPlaying) && (name.equals(ACTIONS[0]) || name.equals(ACTIONS[1])))continue;
            if(name.equals(ACTIONS[2]) && !canFilterUploads(v))continue;
            if(TextUtils.isEmpty(v.channelId) && name.equals(ACTIONS[4]))continue;
            if(name.equals("Download") && (v.isLive || v.isUpcoming ||
                    nowPlaying && castPage!=null && castPage.video==v && !castPage.metadataKnown))continue;
            if(name.equals("Save to playlist") && !adult)continue;
            if(name.equals(ACTIONS[7]) && v.deArrowTitle==null && v.altCardImageUrl==null)continue;
            String group=groupFor(name);
            if(!group.isEmpty())group+="/";
            if(!group.startsWith(path))continue;
            if(!group.equals(path)){
                String part=group.substring(path.length()).split("/")[0], label=part+"  ›";
                if(!submenus.containsKey(label)){actions.add(label);submenus.put(label,path+part+"/");}
            }else actions.add(actionLabel(name));
        }
        if(path.isEmpty() && adult){
            if(!TextUtils.isEmpty(v.videoId) && !v.isLive && !v.isUpcoming && v.getDurationMs()>0)actions.add("Mark as watched");
            if(origin==null && !edit && !nowPlaying && page==0 && query.isEmpty() && v.mediaItem!=null){
                if(v.mediaItem.getFeedbackEndpoint()!=null || !TextUtils.isEmpty(v.mediaItem.getFeedbackToken()))actions.add("Not interested");
                if(v.mediaItem.getFeedbackEndpoint()!=null || !TextUtils.isEmpty(v.mediaItem.getFeedbackToken2()))actions.add("Don't recommend channel");
            }
            String label=EXTRA+"  ›";
            actions.remove(label);
            actions.add(label);
            submenus.put(label,EXTRA+"/");
        }else if(path.equals(EXTRA+"/") && adult){
            if(!TextUtils.isEmpty(v.channelId))actions.add("Block channel");
            actions.add("Report");
        }
        for(String action:moves.keySet())if(!actions.contains(action))actions.add(action);
        if(!path.isEmpty())actions.add("Back");
        if(actions.isEmpty()){customise();return;}
        if(actions.remove(PlaylistSave.WATCH_LATER)){
            int save=actions.indexOf("Save to playlist");
            actions.add(save<0?0:save,PlaylistSave.WATCH_LATER);
        }
        if(playlistId!=null)actions.add(0,"Remove from "+playlistTitle);
        Runnable parent=path.isEmpty()?null:()->{
            if(!historyOwner.equals(sessionOwner()) || castSession!=NearbyLink.castSession()
                    || origin!=null && !origin.currentAction(v))return;
            more(v,path.substring(0,path.lastIndexOf('/',path.length()-2)+1),nowPlaying);
        };
        menu(null,actions.toArray(new String[0]),-1,origin,0,parent,i->{
            if(!historyOwner.equals(sessionOwner()))return;
            if(castSession!=NearbyLink.castSession()){notice("Casting changed. Please try again.");return;}
            if(origin!=null && !origin.currentAction(v)){notice("The TV video changed.");return;}
            if(playlistId!=null && i==0){
                if(historyOrigin!=pages.current || !selection.current() ||
                        !playlistId.equals(PhonePlaylistEdit.removalId(historyOrigin,v,videos)))return;
                if("LL".equals(playlistId))removePlaylistLike(historyOrigin,v,selection::current);
                else PlaylistSave.remove(host,v,playlistId,playlistTitle,selection::current,
                        ()->playlistRowRemoved(historyOrigin,playlistId,v));
                return;
            }
            if(submenus.containsKey(actions.get(i))){more(v,submenus.get(actions.get(i)),nowPlaying);return;}
            Integer delta=moves.get(actions.get(i));
            if(delta!=null){
                move(v,delta,remote,revision);
                return;
            }
            if(parent!=null && actions.get(i).equals("Back")){parent.run();return;}
            switch(actions.get(i)){
                case "Remove from watch history":
                    if(!PhoneHistoryRemoval.available(historyOrigin,v,videos))return;
                    queueRequests.add(PhoneHistoryRemoval.remove(host,pages,historyOrigin,v,historyOwner,this::sessionOwner,()->{
                        if(historyPage() && !chatOpen && ids.contains(v.videoId)){
                            if(loading!=null)loading.dispose();
                            removeFeedbackRows(videos,v,false);
                            ids.remove(v.videoId);
                            renderHistory();
                            historyFooter(pages.current);
                        }
                        notice("Removed from watch history");
                    },()->notice("Couldn’t remove from watch history")));
                    break;
                case "Play from start":
                case "Play incognito":
                    if(NearbyLink.casting() || !historyOwner.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
                    if("Play from start".equals(actions.get(i)))VideoStateController.openFromStart(presenter,v);
                    else{
                        v.incognito=true;
                        presenter.openVideo(v);
                    }
                    break;
                case "Mark as watched":markCardWatched(v);break;
                case "Block channel":blockHomeChannel(v.channelId,v.getAuthor());break;
                case "Not interested":feedback(v,false);break;
                case "Don't recommend channel":feedback(v,true);break;
                case "Report":reportVideo(v);break;
                case PlaylistSave.WATCH_LATER:PlaylistSave.watchLater(host,v);break;
                case "Save to playlist":savePlaylist(v,false);break;
                case "Download":if(v.playDownload)downloadOptions(v);else requestDownload(v);break;
                case AGE_FILTER:filterUploads(v,historyOwner,origin);break;
                case "SponsorBlock channel profile":SponsorPanel.forChannel(host,v);break;
                case "Share":shareVideo(v);break;
                case "Go to channel":
                    if(origin!=null)origin.dismiss();
                    showChannel(v);
                    break;
                case "Compare DeArrow":
                    LinearLayout comparison=row();comparison.setOrientation(VERTICAL);
                    for(int j=0;j<2;j++){
                        FrameLayout preview=new FrameLayout(host);
                        ImageView img=new ImageView(host);preview.addView(img,-1,-1);
                        SponsorBadge.bind(img,v.videoId,v.channelId);
                        thumbnail(img,j==0?v.cardImageUrl:v.getCardImageUrl());
                        comparison.addView(preview,-1,dp(112));comparison.addView(label(j==0?v.title:v.getTitle(),14,-1));
                    }
                    new YourTubeDialog.Builder(host).setTitle("Original and DeArrow").setView(comparison).setNegativeButton("Close",null).show();break;
                case "Play next":case "Add to queue":
                    if(remote!=NearbyLink.casting()){notice("Casting changed. Please try again.");return;}
                    schedule(v,actions.get(i).equals("Play next"));break;
            }
        });
    }
    private void restoreLocalPlayer(){
        if(expanded)expandQueue(false);
        com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(host).startView(PlaybackView.class);
    }
    private void returnToVideo(){
        if(playback!=null && channelHeader!=null)show(0,"");
        resetWatchScroll();
    }
    private void resetWatchScroll(){
        if(fullScreen)fullScreen(false);
        if(expanded)expandQueue(false);
        restore=resizeAnchor=null;
        scroll.scrollTo(0,0);
        scroll.fling(0);
    }

    private void playerTools(Video v){
        List<String> actions=new ArrayList<>();
        actions.add("Back to video details");
        if(!v.playDownload && !v.isUpcoming)actions.add(v.isLive?"Live chat":"Comments");
        int firstSetting=actions.size();
        Collections.addAll(actions,"Video quality","Audio track","Captions","Volume","Playback settings","Video options");
        menu("Now playing",actions.toArray(new String[0]),index->{
            if(index<firstSetting){
                if(NearbyLink.casting() || !TextUtils.equals(watchId,v.videoId))return;
                returnToVideo();
                if(index==1)discuss();
                return;
            }
            int i=index-firstSetting;
            PlaybackView p=presenter.getPlayer();if(p==null)return;
            if(i==5){more(v);return;}
            if(i==4){gestures();return;}
            if(i==3){menu("Player volume",new String[]{"Mute","25%","50%","75%","100%"},j->{p.setVolume(j*.25f);options.player.setPlayerVolume(j*.25f);});return;}
            chooseTrack(v,i);
        });
    }
    private void chooseTrack(Video v,int i){
        PlaybackView p=presenter.getPlayer();
        if(p==null)return;
        List<FormatItem> formats=i==0?p.getVideoFormats():i==1?p.getAudioFormats():p.getSubtitleFormats();
        if(formats==null || formats.isEmpty()){PhoneNotice.show(host,"No tracks available");return;}
        String[] names=new String[formats.size()];
        int selected=-1;
        for(int j=0;j<names.length;j++){
            FormatItem track=formats.get(j);
            CharSequence label=track.getTitle();
            names[j]=(TextUtils.isEmpty(label)?(i==2?"Captions off":i==1?"Audio off":"Video off"):label.toString());
            if(track.isSelected())selected=j;
        }
        menu("Choose track",names,selected,j->{
            if(p!=presenter.getPlayer() || p.getVideo()!=v)return;
            if(i==2)presenter.getController(PlayerUIController.class).selectSubtitle(formats.get(j));
            else p.setFormat(formats.get(j));
        });
    }
    private void applyPlayerInsets(){
        if(inPip || fullScreen)setPadding(0,0,0,0);
        else setPadding(insets.left,insets.top,insets.right,insets.bottom);
        if(mini!=null)mini.sideInsets(getPaddingLeft(),getPaddingRight());
    }

    private void immersive(){
        host.getWindow().getDecorView().setSystemUiVisibility(
                SYSTEM_UI_FLAG_IMMERSIVE_STICKY | SYSTEM_UI_FLAG_FULLSCREEN | SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private java.lang.ref.WeakReference<android.app.Dialog> descriptionSheet;
    private void fullScreen(boolean enter){
        if(playback==null || fullScreen==enter || inPip || (enter && remotePlayer))return;
        android.app.Dialog sheet=descriptionSheet!=null?descriptionSheet.get():null;
        if(enter && sheet!=null && sheet.isShowing())sheet.dismiss();
        View decor=host.getWindow().getDecorView();
        fullScreen=enter;
        belowVideo.setVisibility(enter?GONE:VISIBLE);
        if(enter){
            previousUi=decor.getSystemUiVisibility();
            previousOrientation=host.getRequestedOrientation();
            immersive();
            // An unfolded or multi-window player should fill its current window
            // without rotating the other pane or forcing a square screen sideways.
            if(Math.min(getWidth(),getHeight())<dp(600) && (Build.VERSION.SDK_INT<24 || !host.isInMultiWindowMode()))
                host.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }else{
            decor.setSystemUiVisibility(previousUi);
            if(host.getRequestedOrientation()!=previousOrientation)host.setRequestedOrientation(previousOrientation);
        }
        applyPlayerInsets();
        requestApplyInsets();
        if(fullButton!=null){
            fullButton.setImageResource(enter?R.drawable.phone_watch_exit_full:R.drawable.phone_watch_full);
            fullButton.setContentDescription(enter?"Exit full screen":"Full screen");
        }
        spacer.reveal(true);
        requestLayout();
    }

    private int miniBottomInset(){
        return getPaddingBottom()+dp(NAV_HEIGHT_DP)+(dock.getVisibility()==VISIBLE?dock.getHeight():0);
    }
    private PhoneCollapse transition;
    private boolean prepareCollapse(){
        if(transition!=null)return true;
        PhoneScreen home=browser.get();
        if(playback==null || fullScreen || inPip || remotePlayer || flag("hideMini")
                || home==null || home.mini==null || home.host.isFinishing() || !home.isAttachedToWindow()
                || home.getWidth()!=getWidth() || home.getHeight()!=getHeight() || home.lockPanel!=null
                || !Objects.equals(owner,home.owner)
                || videoSurface==null || videoSurface.getWidth()==0 || videoSurface.getHeight()==0
                || !com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(host).returnsTo(host,BrowseActivity.class))return false;
        Rect target=home.mini.destination(home.getWidth(),home.getHeight(),
                home.getPaddingTop()+home.dp(52),home.miniBottomInset());
        transition=new PhoneCollapse(home,videoSurface,spacer,belowVideo,target,()->{
            playback.minimizeFromPhone();
            playback.overridePendingTransition(0,0);
        },()->transition=null);
        return true;
    }
    private boolean collapse(){
        if(!prepareCollapse())return false;
        transition.finish(true);
        return true;
    }
    private void minimise(){
        if(fullScreen)fullScreen(false);
        else if(!collapse())playback.minimizeFromPhone();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility!=VISIBLE){
            if(watchTime!=null)watchTime.stop();
            PhoneNotice.background(host);
            returningFromCast=false;
        }
        if(transition!=null)transition.reset();
    }
    private abstract class PlayerTaps extends GestureDetector.SimpleOnGestureListener{
        private final PhoneVideoFrame frame;
        private long skipped;
        PlayerTaps(PhoneVideoFrame frame){this.frame=frame;}
        @Override public boolean onDown(MotionEvent event){
            // GestureDetector calls onDoubleTapEvent(DOWN) before onDown, but may
            // consume CANCEL internally. Never carry a canceled pair into the next tap.
            doubleTap=secondDown;
            secondDown=false;
            // Relayout can briefly collapse the frame between DOWN and UP.
            // Resolve each tap on contact and never reinterpret it on release.
            boolean right=event.getX()>=frame.getWidth()/2f;
            secondRight=right;
            boolean continuation=!doubleTap && frame.showingSeek(right) && sameVideo();
            if(!doubleTap){firstRight=right;firstTap();}
            if(!continuation)skipped=0;
            if((continuation || doubleTap && firstRight==right)
                    && !flag("noTap") && !flag("gestureNoHold")){
                int step=PhoneGestures.interval(host)*(right?1:-1);
                frame.armSeek(()->{
                    doubleTap=false; // Lifting after a hold must not add a final jump.
                    return jump(step,true);
                });
            }
            return true;
        }
        abstract void firstTap();
        abstract boolean sameVideo();
        abstract boolean jump(int seconds,boolean repeating);
        boolean feedback(long from,long target,long duration){
            skipped+=target-from;
            frame.showSeek(skipped);
            return target>0 && target<duration;
        }
        private boolean doubleTap,secondDown,firstRight,secondRight;
        private float tapX,tapY;
        @Override public boolean onDoubleTapEvent(MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                secondDown=true;
                tapX=e.getX();
                tapY=e.getY();
                return true;
            }
            if(e.getPointerCount()!=1 || Math.abs(e.getX()-tapX)>dp(12)
                    || Math.abs(e.getY()-tapY)>dp(12) || e.getActionMasked()==MotionEvent.ACTION_CANCEL)
                doubleTap=false;
            if(!doubleTap || e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
            doubleTap=false;
            if(!flag("noTap") && firstRight==secondRight){
                int seconds=PhoneGestures.interval(host);
                jump(secondRight?seconds:-seconds,false);
            }
            return true;
        }
    }

    // GestureDetector calls performClick in onSingleTapConfirmed.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void playerTouch(){
        PhoneGestures fullGestures=new PhoneGestures(host,spacer,presenter,()->fullScreen && !remotePlayer && !inPip);
        GestureDetector detector=new GestureDetector(host,new PlayerTaps(spacer){
            PlaybackView initial;
            Video tapped;
            @Override void firstTap(){
                initial=presenter.getPlayer();
                tapped=presenter.getVideo();
            }
            @Override boolean sameVideo(){
                return !remotePlayer && !inPip && !fullScreen &&
                        initial==presenter.getPlayer() && tapped==presenter.getVideo();
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                return sameVideo() && spacer.hasWindowFocus() && spacer.performClick();
            }
            @Override boolean jump(int seconds,boolean repeating){
                PlaybackView p=presenter.getPlayer();
                if(!sameVideo() || p==null || p.getDurationMs()<=0 || repeating && tapped!=null && tapped.isLive)return false;
                if(!repeating)spacer.reveal(true);
                long from=p.getPositionMs();
                long duration=p.getDurationMs();
                long target=Math.max(0,Math.min(duration,from+seconds*1000L));
                if(target==from)return false;
                p.setPositionMs(target);
                return feedback(from,target,duration);
            }
        });
        spacer.setOnTouchListener((v,e)->fullGestures.handle(e) || detector.onTouchEvent(e));
        spacer.onPull(new PhoneVideoFrame.Pull(){
            private boolean canAnimate;
            public boolean enabled(){
                canAnimate=true;
                return !fullScreen && !inPip && !remotePlayer && !flag("hideMini");
            }
            public void drag(float distance){
                if(canAnimate && (canAnimate=prepareCollapse()))transition.drag(distance);
            }
            public void finish(boolean minimize){
                if(minimize && !fullScreen && !inPip && !remotePlayer)minimise();
                else if(transition!=null)transition.finish(false);
            }
        });
    }
    // Keep the queue's title (including user display overrides) unless a later
    // response supplies a missing title or expands a fragment of the same one.
    static String castTitle(String id,String receiver,String details){
        String current=receiver==null?"":receiver.trim();
        String update=details==null?"":details.trim();
        if(update.isEmpty() || update.equals(id))return current;
        if(current.isEmpty() || current.equals(id))return update;
        if(update.length()<=current.length())return current;
        // An isolated run can be one word. A match inside a different word is unrelated.
        String part=current.toLowerCase(Locale.ROOT),full=update.toLowerCase(Locale.ROOT);
        for(int start=full.indexOf(part);start>=0;start=full.indexOf(part,start+1)){
            int end=start+part.length();
            if((start==0 || !Character.isLetterOrDigit(full.codePointBefore(start))) &&
                    (end==full.length() || !Character.isLetterOrDigit(full.codePointAt(end))))return update;
        }
        return current;
    }

    static Video unpack(JSONObject item) {
        Video v=Video.from(item.optString("id"));
        v.title=item.optString("title");
        v.author=item.optString("author",null);
        v.isAuthorVerified=item.optBoolean("verified");
        v.isLive=item.optBoolean("live");
        v.secondTitle=item.optString("stats",null);
        v.badge=item.optString("badge",null);
        v.channelId=item.optString("channel",null);
        return v;
    }
    private void savePlaylist(Video video,boolean quick){
        PhonePages.Page source=pages.current;
        String opened=PhonePlaylistEdit.playlistId(source);
        PlaylistSave.open(host,video,quick,opened==null?null:(id,added)->{
            if(!opened.equals(id) || !owner.equals(sessionOwner()))return;
            if(!added){playlistRowRemoved(source,id,video);return;}
            if(source!=pages.current || page!=6 || chatOpen || !isAttachedToWindow()){
                source.items.clear();
                return;
            }
            // A loaded page boundary isn't necessarily the end of the playlist.
            if(!source.feed.cursors.isEmpty() || !ids.contains(video.videoId)){
                retryFeed();
                return;
            }
            if(scroll.getScrollY()>0)restore=new PhonePages.Position(scroll.getScrollY(),null,0);
            PhonePlaylistEdit.moveToEnd(videos,video.videoId);
            PhonePlaylistEdit.moveToEnd(source.items,video.videoId);
            renderWindow();
        });
    }
    private void schedule(Video v,boolean first){
        if(NearbyLink.casting())NearbyLink.queueVideo(first?"first":"add",v);
        else {
            Playlist list=Playlist.instance();
            if(!Video.isEmpty(v) && list.getCurrent()!=null && !localQueueActive())list.clearPosition();
            boolean added=list.schedule(v,first);
            SuggestionsController controller=presenter.getController(SuggestionsController.class);
            if(added && controller!=null)controller.refreshPlaybackQueue();
            if(added)PhoneNotice.queue(host,first?"Playing next":"Added to queue");
            else PhoneNotice.show(host,"Already playing");
        }
    }
    private void move(Video video,int delta,boolean remote,long revision){
        if(remote!=NearbyLink.casting()){notice("Casting changed. Please try again.");return;}
        if(remote){NearbyLink.edit(video,delta);return;}
        Playlist list=Playlist.instance();
        Integer index=queueItems.get(video);
        if(index!=null && delta==0 && revision==list.orderRevision() &&
                index==list.currentPosition()-1 && !localQueueActive()){
            list.clearPosition();
            revision=list.orderRevision();
        }
        Playlist.Removal removal=delta==0 && index!=null?list.removeQueueRow(revision,index,video.videoId):null;
        if(index==null || (delta==0?removal==null:!list.editQueueRow(revision,index,video.videoId,delta))){
            notice("Queue changed or item cannot move");return;
        }
        refreshLocalQueue();
        if(removal==null)return;
        String scope=owner;
        boolean active=localQueueActive();
        PhoneNotice.removed(host,()->{
            if(!isAttachedToWindow() || !scope.equals(owner) || NearbyLink.casting() ||
                    !sameLocalQueue(removal.revision,active) || !removal.undo()){
                PhoneNotice.queue(host,"Queue changed. Couldn’t undo.");return;
            }
            refreshLocalQueue();
            PhoneNotice.queue(host,"Restored to queue");
        });
    }
    private void expandQueue(boolean open){
        if(dock.natural!=null){
            dock.finish(open);
            return;
        }
        expanded=open;
        queue();
        if(open && expanded)YourTubeMotion.enter(queueScroll,dp(18));
    }

    private boolean sameLocalQueue(long revision,boolean live){
        Playlist list=Playlist.instance();
        return owner.equals(sessionOwner()) && revision==list.orderRevision()
                && (list.getCurrent()==null || live==localQueueActive());
    }
    private void refreshLocalQueue(){
        SuggestionsController sc=presenter.getController(SuggestionsController.class);
        if(sc!=null)sc.refreshPlaybackQueue();
        queue();
    }
    private void clearLocalUpcoming(long revision,boolean live){
        if(!sameLocalQueue(revision,live)){notice("Queue changed. Please try again.");return;}
        Playlist list=Playlist.instance();
        if(live && list.getCurrent()!=null)list.removeAllAfterCurrent();
        else if(!list.clearQueue(revision,false)){notice("Queue changed. Please try again.");return;}
        refreshLocalQueue();
        PhoneNotice.queue(host,"Upcoming videos cleared");
    }
    private boolean localQueueActive(){
        VideoStateController state=presenter.getController(VideoStateController.class);
        return playback!=null && !playback.isFinishing() && !playback.isDestroyed()
                || presenter.isEngineInitialized() || state!=null && state.isAttaching();
    }
    private PlayingBars bars;
    private void queueControl(String action,boolean remote,String receiver,long revision){
        if(remote!=NearbyLink.casting() || !owner.equals(sessionOwner())){notice("Casting changed. Try again.");return;}
        if(remote){
            if(!NearbyQueue.sameQueue(receiver,revision,NearbyLink.state())){notice("TV queue changed. Try again.");return;}
            if(!NearbyLink.state().optBoolean("queueControls")){notice("Update YourTube on the TV to use queue controls.");return;}
            NearbyLink.command(action,null,revision);
        }else{
            Playlist list=Playlist.instance();
            if("shuffleQueue".equals(action) && revision==list.orderRevision() && !localQueueActive()
                    && list.getCurrent()!=null && list.queueSize()>=2){
                list.clearPosition();
                revision=list.orderRevision();
            }
            if(!list.queueControl(revision,action)){notice("Queue changed. Try again.");return;}
            SuggestionsController sc=presenter.getController(SuggestionsController.class);
            if(sc!=null && presenter.getPlayer()!=null)sc.refreshPlaybackQueue();
            queue();
        }
    }
    private void confirmClearQueue(boolean remote,String receiver,long revision,boolean keepPlaying){
        Object session=NearbyLink.castSession();
        if(remote && !NearbyLink.state().optBoolean("clearQueue")){
            notice("Update YourTube on the TV to clear the entire queue.");
            return;
        }
        new YourTubeDialog.Builder(host).setTitle(remote?"Clear TV queue?":"Clear queue?")
            .setMessage(keepPlaying?"Remove all videos except the one currently playing?":"Remove all videos from this queue?")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",(dialog,index)->{
                if(remote!=NearbyLink.casting() || !owner.equals(sessionOwner())){
                    notice("Playback changed. Please try again.");
                    return;
                }
                if(remote){
                    JSONObject state=NearbyLink.state();
                    if(session!=NearbyLink.castSession() || !NearbyLink.online()
                            || !NearbyQueue.sameQueue(receiver,revision,state) || !state.optBoolean("clearQueue")){
                        notice("TV queue changed or disconnected. Please try again.");
                        return;
                    }
                    NearbyLink.command("clearQueue",null,revision);
                    return;
                }
                if(Playlist.instance().getCurrent()!=null && localQueueActive()!=keepPlaying
                        || !Playlist.instance().clearQueue(revision,keepPlaying)){
                    notice("Queue changed. Please try again.");
                    return;
                }
                refreshLocalQueue();
                PhoneNotice.queue(host,"Queue cleared");
            }).show();
    }

    private void saveQueue(List<Video> snapshot,boolean createNew){
        if(GeneralData.instance(host).isChildModeEnabled() || !owner.equals(sessionOwner()))return;
        Map<String,MediaItem> unique=new LinkedHashMap<>();
        for(Video v:snapshot)if(!TextUtils.isEmpty(v.videoId)){
            unique.remove(v.videoId);
            unique.put(v.videoId,com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(v));
        }
        if(unique.isEmpty())return;
        String scope=owner;
        if(createNew){
            PlaylistSave.createQueue(host,unique.values(),()->scope.equals(sessionOwner()) && isAttachedToWindow(),null);
            return;
        }
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        queueRequests.add(api.getPlaylistsInfoObserve(unique.keySet().iterator().next()).firstOrError()
            .subscribeOn(io.reactivex.schedulers.Schedulers.io()).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(lists->{
                if(!scope.equals(sessionOwner()) || !isAttachedToWindow())return;
                List<String> names=new ArrayList<>(),targets=new ArrayList<>();
                for(com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo item:lists){
                    if(TextUtils.isEmpty(item.getPlaylistId()) || TextUtils.isEmpty(item.getTitle()))continue;
                    targets.add(item.getPlaylistId());names.add(item.getTitle());
                }
                names.add("New private playlist");
                menu("Save "+unique.size()+" videos to playlist",names.toArray(new String[0]),-1,null,targets.size(),index->{
                    if(!scope.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return;
                    if(index==targets.size()){
                        PlaylistSave.createQueue(host,unique.values(),()->scope.equals(sessionOwner()) && isAttachedToWindow(),()->saveQueue(snapshot,false));
                        return;
                    }
                    String id=targets.get(index);
                    queueRequests.add(Observable.fromIterable(unique.values()).concatMapCompletable(item->{
                        if(!scope.equals(sessionOwner()) || GeneralData.instance(host).isChildModeEnabled())return io.reactivex.Completable.error(new IllegalStateException());
                        return "WL".equals(id)?com.liskovsoft.smartyoutubetv2.common.misc.WatchLater.save(
                                api,item.getVideoId(),api.addToPlaylistObserve(id,item),
                                ()->scope.equals(sessionOwner()) && isAttachedToWindow() && !GeneralData.instance(host).isChildModeEnabled()).ignoreElement():
                                api.addToPlaylistObserve(id,item).ignoreElements();
                    }).subscribeOn(io.reactivex.schedulers.Schedulers.io())
                        .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                        .subscribe(()->{
                            if(!scope.equals(sessionOwner()) || !isAttachedToWindow())return;
                            if(!chatOpen && id.equals(PhonePlaylistEdit.playlistId(pages.current)))retryFeed();
                            PhoneNotice.show(host,"Saved to "+names.get(index));
                        },error->{
                            if(scope.equals(sessionOwner()) && isAttachedToWindow())notice("Couldn’t finish saving. Check the playlist before retrying.");
                        }));
                });
            },error->notice("Couldn’t load playlists. Check your sign-in.")));
    }
    private boolean renderedRemote() {
        return renderedQueue != null && renderedQueue.remote;
    }

    private PhonePlaybackState.Queue queueState(JSONObject receiver) {
        return new PhonePlaybackState.Queue(receiver, Playlist.instance(), receiver == null && localQueueActive(), queueCurrent);
    }

    private void queue() {
        renderQueue(queueState(NearbyLink.casting() ? NearbyLink.state() : null));
    }

    private void renderQueue(PhonePlaybackState.Queue queueModel) {
        // The release callback rebuilds the dock with the latest queue.
        if(dock!=null && dock.natural!=null)return;
        // Replacing the touched row cancels Android's gesture before ACTION_UP.
        if(holdingQueueRow && expanded && queueScroll.isAttachedToWindow()){
            queueUpdatePending=true;
            return;
        }
        boolean remote=queueModel.remote;
        long revision=queueModel.revision;
        List<Video> items=new ArrayList<>();
        boolean full=queueModel.full;
        // The collapsed cast bar only displays a count. Avoid constructing every Video
        // and retaining the previous row bindings on every queue revision.
        boolean countOnly=remote && queueCurrent!=null && !expanded;
        int counted=0;
        if(remote){
            if(expanded || renderedRemote() && !queueItems.isEmpty())NearbyLink.resetRows();
            JSONArray data=queueModel.entries;
            if(data!=null)for(int i=0;i<data.length();i++){
                JSONObject entry=data.optJSONObject(i);
                if(entry!=null){
                    if(countOnly){counted++;continue;}
                    Video video=unpack(entry);
                    if(expanded)NearbyLink.bind(video,entry);
                    items.add(video);
                }
            }
        }else{
            items.addAll(Playlist.instance().getAll());
        }
        String receiver=queueModel.receiver;
        boolean sameQueue=queueModel.sameSource(renderedQueue) && queueScroll.getParent()==dock;
        if(!sameQueue)pendingQueueOffset=0;
        else if(pendingQueueOffset<0){
            pendingQueueOffset=queueScroll.getScrollY();
            View firstRow=queueRows.getChildAt(0);
            pendingRowHeight=firstRow==null?0:firstRow.getHeight();
        }
        bars=null;
        dock.removeAllViews();
        for(ImageView image:loadedQueueImages)Glide.with(host.getApplicationContext()).clear(image);
        loadedQueueImages.clear();
        detailsRequests.clear();queueDetails.clear();queueImages.clear();queueRows.removeAllViews();
        queueItems.clear();
        renderedQueue=queueModel;
        playingRow=null;
        refreshPlayingRow=null;
        int rowCount=countOnly?counted:items.size();
        editableRows=rowCount;
        boolean live=queueModel.active;
        int position=queueModel.position;
        Video playing=live?queueCurrent:null;
        if(!countOnly && full && position>0 && position<=rowCount)playing=items.get(position-1);
        else if(playing==null)position=0;
        int nextIndex=full?Math.min(position,rowCount):0;
        boolean hasNext=nextIndex<rowCount;
        boolean watching=playback!=null && !remote;
        if(playback!=null){
            if(scroll.getVisibility()==GONE)scroll.setVisibility(VISIBLE);
            if(!queueOnCastPage())dock.setLayoutParams(new LayoutParams(-1,-2));
        }
        showNav(!watching);
        boolean standalone=playing!=null && (!full || position<=0 || position>rowCount);
        int total=rowCount+(standalone?1:0);
        boolean empty=total==0 || (total==1 && playing!=null);
        if(empty)expanded=false;
        castCount=remote && queueCurrent!=null && !empty
                ?(full && position>0 && position<=total?position+"/"+total:total+" videos"):null;
        if(queueOnCastPage() && (!expanded || castCount==null || !castPage.valid())){
            castPage.restoreDock();
            expanded=false;
        }
        if(castPage!=null)castPage.updateQueueBar();
        if(castBar!=null)castBar.queue(castCount,expanded);
        if(empty || castCount!=null && !expanded){
            dock.setVisibility(GONE);
            return;
        }
        dock.setVisibility(VISIBLE);
        LinearLayout summary=row();
        summary.setPadding(dp(10),0,0,0);
        summary.setBackgroundColor(0xff101010);
        View rule=new View(host);
        rule.setBackgroundColor(0xff343434);
        if(expanded){
            android.graphics.drawable.GradientDrawable grip=new android.graphics.drawable.GradientDrawable();
            grip.setColor(0xff555555);grip.setCornerRadius(dp(2));rule.setBackground(grip);
            LayoutParams gripParams=new LayoutParams(dp(42),dp(4));gripParams.gravity=Gravity.CENTER_HORIZONTAL;
            gripParams.topMargin=dp(5);dock.addView(rule,gripParams);
        }else dock.addView(rule,-1,dp(1));
        boolean looping=queueModel.looping;
        boolean wrap=looping && !hasNext && full && !items.isEmpty();
        Video next=hasNext?items.get(nextIndex):wrap?items.get(0):playing;
        if(!expanded){
            ImageView queueIcon=new ImageView(host);queueIcon.setImageResource(R.drawable.yt_action_next);
            summary.addView(queueIcon,dp(24),dp(24));
        }
        LinearLayout info=row();info.setOrientation(VERTICAL);info.setBackgroundColor(Color.TRANSPARENT);
        String prefix=hasNext || wrap?"Next: ":"Last video: ";
        String name=remote?"TV queue":playing!=null && playing.playDownload?"Downloads":"Queue";
        if(standalone)position=1;
        String count=playing==null?total+(total==1?" video":" videos"):position+"/"+total;
        android.text.SpannableString caption=new android.text.SpannableString(expanded?name:prefix+next.getTitle());
        caption.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,expanded?name.length():prefix.length(),0);
        TextView title=expanded?label(caption,17,Color.WHITE):new QueueTitleView(host,caption,largeText?16:14);
        title.setMaxLines(1);
        if(expanded)info.setOrientation(HORIZONTAL);
        if(expanded && watching)info.addView(title,new LayoutParams(0,-2,1));
        else info.addView(title,expanded?-2:-1,-2);
        info.addView(label(expanded?count:name+"  \u00b7  "+count,12,INK),expanded?-2:-1,-2);
        summary.addView(info,new LayoutParams(0,-2,1));
        summary.setOnClickListener(v->expandQueue(!expanded));
        summary.setContentDescription((expanded?"Collapse":"Expand")+" queue, "+next.getTitle());
        PhoneMotion.responsive(summary);
        Runnable clear=()->{
            Object session=NearbyLink.castSession();
            new YourTubeDialog.Builder(host).setTitle("Clear upcoming videos?").setMessage("Remove all upcoming videos?")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(dialog,index)->{
                    if(remote!=NearbyLink.casting()){notice("Casting changed. Please try again.");return;}
                    if(!owner.equals(sessionOwner()) || remote && (session!=NearbyLink.castSession() || !NearbyLink.online()
                            || !NearbyQueue.sameQueue(receiver,revision,NearbyLink.state()))){
                        notice("Queue changed. Please try again.");return;
                    }
                    if(remote)NearbyLink.clearUpcoming(revision);
                    else clearLocalUpcoming(revision,live);
                }).show();
        };
        ImageView arrow=icon(expanded?R.drawable.phone_mini_close:R.drawable.yt_queue_expand,
                expanded?"Collapse queue":"Expand queue",()->expandQueue(!expanded));

        summary.addView(arrow,dp(48),dp(48));
        dock.addView(summary,-1,dp(56));
        if(!expanded)return;
        List<Video> snapshot=new ArrayList<>(items);
        if(standalone)snapshot.add(0,playing);
        LinearLayout tools=row();tools.setBackgroundColor(0xff101010);
        ImageView loop=icon(R.drawable.phone_loop,looping?"Turn off repeat queue":"Repeat queue",
                ()->queueControl("loopQueue",remote,receiver,revision));
        loop.setEnabled(!full || items.size()>=2);
        if(!loop.isEnabled())loop.setAlpha(.38f);
        loop.setSelected(looping);
        if(looping)loop.setColorFilter(RED);
        tools.addView(loop,dp(52),dp(48));
        ImageView shuffle=icon(R.drawable.phone_shuffle,"Shuffle upcoming videos",()->queueControl("shuffleQueue",remote,receiver,revision));
        shuffle.setEnabled(items.size()-nextIndex>=2);
        if(!shuffle.isEnabled())shuffle.setAlpha(.38f);
        tools.addView(shuffle,dp(52),dp(48));
        tools.addView(new Space(host),new LayoutParams(0,1,1));
        boolean keepPlaying=playing!=null;
        String queueOwner=owner;
        Object queueSession=NearbyLink.castSession();
        action(tools,R.drawable.phone_card_more,"Queue options",()->{
            List<String> choices=new ArrayList<>();
            if((!remote || full) && !GeneralData.instance(host).isChildModeEnabled()){
                choices.add("Save as playlist");
                choices.add("Add to playlist");
            }
            if(hasNext)choices.add("Clear upcoming videos");
            choices.add("Clear queue");
            menu(null,choices.toArray(new String[0]),index->{
                if(!queueOwner.equals(sessionOwner()) || queueSession!=NearbyLink.castSession() || remote!=NearbyLink.casting()
                        || !(remote?NearbyQueue.sameQueue(receiver,revision,NearbyLink.state())
                                   :revision==Playlist.instance().orderRevision())){
                    notice("Queue changed. Please try again.");
                    return;
                }
                String choice=choices.get(index);
                if("Save as playlist".equals(choice))saveQueue(snapshot,true);
                if("Add to playlist".equals(choice))saveQueue(snapshot,false);
                if("Clear upcoming videos".equals(choice))clear.run();
                if("Clear queue".equals(choice))confirmClearQueue(remote,receiver,revision,keepPlaying);
            });
        });
        // The local player needs room for the transport and timeline above the queue.
        if(watching){
            summary.addView(tools,1,new LayoutParams(dp(152),dp(48)));
        }else dock.addView(tools,-1,dp(48));
        if(watching){
            scroll.setVisibility(GONE);
            dock.setLayoutParams(new LayoutParams(-1,0,1));
        }
        // A legacy receiver only supplies upcoming rows. Never send it absolute indices.
        if(standalone){
            playingRow=playing;
            card(playing,true,true);
        }
        for(int i=0;i<items.size();i++){
            Video video=remote?items.get(i):Video.from(items.get(i));
            if(!standalone && i==position-1)playingRow=video;
            queueItems.put(video,remote?NearbyLink.rowIndex(video):i);
            card(video,true,true);
        }
        int height=Math.max(dp(76),Math.min(getHeight()/2,getHeight()-getPaddingTop()-getPaddingBottom()
                -dp((watching?0:NAV_HEIGHT_DP)+112)-(header.isShown()?header.getHeight():0)
                -(watching?0:transport.getHeight())-(spacer==null?0:spacer.getHeight())));
        queueScroll.setVisibility(VISIBLE);
        if(watching || queueOnCastPage())dock.addView(queueScroll,new LayoutParams(-1,0,1));
        else dock.addView(queueScroll,-1,Math.min(height,queueHeight()*Math.min(total,10)));
    }
    private ImageView compactToggle;
    private boolean compactTransport(){
        PlaybackView active=presenter.getPlayer();
        return playback==null && active!=null && active.isEngineBlocked() && active.isEngineInitialized() && flag("hideMini");
    }
    private void shareVideo(Video video){
        if(TextUtils.isEmpty(video.videoId))return;
        shareLink("Share video","https://youtu.be/"+video.videoId);
    }
    private void shareLink(String title,String url){
        try{
            host.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,url),title));
        }catch(android.content.ActivityNotFoundException unavailable){notice("Sharing is unavailable");}
    }

    private TextView watchChip(String text,int drawable,Runnable click){
        TextView chip=label(text,13,Color.WHITE);
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setMinWidth(dp(64));
        chip.setMinHeight(dp(48));
        chip.setBackground(chipBackground(0xff272727));
        if(drawable!=0)SettingsIcons.attachResource(chip,drawable,dp(19),dp(7));
        if(Build.VERSION.SDK_INT>=26)chip.setTooltipText(text);
        chip.setOnClickListener(v->click.run());
        PhoneMotion.responsive(chip);
        chip.setPaddingRelative(dp(12),0,dp(12),0);
        return chip;
    }
    private String watchStats(Video current,MediaItemMetadata data){
        CardMetadata card=new CardMetadata(current);
        if(data!=null){
            String date=TextUtils.isEmpty(data.getRelativeUploadTime())?data.getPublishedDate():data.getRelativeUploadTime();
            CardMetadata fresh=new CardMetadata(current.getAuthor(),data.getViewCount(),data.getSecondTitle(),
                    CardMetadata.upload(0,date,System.currentTimeMillis()));
            if(!TextUtils.isEmpty(fresh.stats))card=fresh;
        }
        String likes=data==null?current.likeCount:data.getLikeCount();
        return card.watchStats(likes);
    }

    // Use one byline for local and TV playback. Keep “more” reachable even on a narrow pane.
    final class WatchInfo extends LinearLayout {
        final TextView heading;
        final TextView creator=label("",13,Color.WHITE);
        final TextView stats=label("",13,0xffaaaaaa);
        final TextView more=label(host.getString(R.string.yt_watch_more),13,Color.WHITE);
        WatchInfo(LinearLayout parent,Video target,Runnable channel){
            super(host);
            heading=watchTitle(parent,target);
            setGravity(Gravity.CENTER_VERTICAL);
            setPaddingRelative(dp(12),0,dp(8),0);
            creator.setTypeface(Typeface.DEFAULT_BOLD);
            creator.setSingleLine(true);
            creator.setPaddingRelative(0,0,dp(5),0);
            creator.setOnClickListener(v->channel.run());
            PhoneMotion.responsive(creator);
            stats.setPadding(0,0,0,0);
            stats.setMaxLines(2);
            stats.setEllipsize(TextUtils.TruncateAt.END);
            more.setTypeface(Typeface.DEFAULT_BOLD);
            more.setPaddingRelative(dp(5),0,dp(6),0);
            more.setVisibility(GONE);
            creator.setMinHeight(dp(34));
            more.setMinHeight(dp(34));
            addView(creator,-2,-2);
            addView(stats,new LayoutParams(-2,-2,1));
            addView(more,-2,-2);
            LinearLayout line=transparentRow();
            line.addView(this,-2,-2);
            parent.addView(line,-1,-2);
            update(target,null);
        }
        void update(Video target,MediaItemMetadata data){
            creator.setText(target.getAuthor());
            creator.setVisibility(TextUtils.isEmpty(target.getAuthor())?GONE:VISIBLE);
            VerifiedUploader.bind(creator,target.isAuthorVerified || data!=null && data.isAuthorVerified());
            stats.setText(watchStats(target,data));
        }
        void description(View.OnClickListener open){
            more.setVisibility(VISIBLE);
            more.setOnClickListener(open);
            setOnClickListener(open);
            heading.setOnClickListener(open);
            PhoneMotion.responsive(heading);
            PhoneMotion.responsive(this);
        }
        @Override protected void onMeasure(int width,int height){
            int limit=Math.max(0,MeasureSpec.getSize(width)-getPaddingStart()-getPaddingEnd());
            int reserve=more.getVisibility()==GONE?0:more.getPaddingLeft()+more.getPaddingRight()+
                    (int)Math.ceil(android.text.Layout.getDesiredWidth(more.getText(),more.getPaint()));
            int cap=Math.min(Math.max(0,limit-reserve),TextUtils.isEmpty(stats.getText())?limit:limit*42/100);
            if(creator.getMaxWidth()!=cap)creator.setMaxWidth(cap);
            super.onMeasure(width,height);
        }
    }

    private TextView watchTitle(LinearLayout parent,Video video){
        TextView heading=label(video.getTitle(),17,Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPaddingRelative(dp(12),dp(13),dp(12),0);
        heading.setMaxLines(2);
        parent.addView(heading,-1,-2);
        return heading;
    }
    private TextView subscription;
    private ImageView like,dislike;
    private void followStyle(TextView button,boolean subscribed){
        button.setSelected(subscribed);
        button.setText(subscribed?R.string.yt_channel_subscribed:R.string.yt_channel_subscribe);
        button.setTextColor(subscribed?Color.WHITE:Color.BLACK);
        button.setBackground(chipBackground(subscribed?0xff272727:Color.WHITE));
        android.graphics.drawable.Drawable mark=subscribed
                ?androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_subscribed):null;
        if(mark!=null)mark.setBounds(0,0,dp(18),dp(18));
        button.setCompoundDrawablesRelative(null,null,mark,null);
        button.setPaddingRelative(dp(12),0,dp(12),0);
        button.setCompoundDrawablePadding(subscribed?dp(6):0);
        button.setMinWidth(dp(86));
        button.setMaxWidth(dp(154));
        button.setMinHeight(dp(48));
        String name=button.getText().toString();
        button.setContentDescription(name);
        if(Build.VERSION.SDK_INT>=26)button.setTooltipText(name);
    }
    private android.graphics.drawable.Drawable chipBackground(int color){
        return new android.graphics.drawable.InsetDrawable(pill(color,22),0,dp(6),0,dp(6));
    }
    private void addFollow(LinearLayout actions,TextView button){
        LayoutParams layout=new LayoutParams(-2,dp(48));
        layout.setMarginStart(dp(8));
        actions.addView(button,layout);
    }
    private LinearLayout watchRail(LinearLayout parent){
        HorizontalScrollView rail=new HorizontalScrollView(host);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setFillViewport(true);
        LinearLayout actions=transparentRow();
        actions.setPaddingRelative(dp(12),0,dp(6),0);
        rail.addView(actions,-2,-2);
        parent.addView(rail,-1,-2);
        return actions;
    }
    private ImageView watchAction(LinearLayout actions,int drawable,String text,Runnable click){
        ImageView button=new ImageView(host);
        button.setImageResource(drawable);
        button.setColorFilter(Color.WHITE);
        button.setContentDescription(text);
        if(Build.VERSION.SDK_INT>=26)button.setTooltipText(text);
        button.setOnClickListener(v->click.run());
        int width=48;
        int inset=dp((width-20)/2);
        button.setPadding(inset,dp(14),inset,dp(14));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        PhoneMotion.responsive(button);
        actions.addView(button,new LayoutParams(dp(width),dp(48)));
        return button;
    }

    private void rate(Video current,int id){
        PlaybackView player=presenter.getPlayer();
        if(player==null || player.getVideo()==null || !TextUtils.equals(current.videoId,player.getVideo().videoId))return;
        int state=player.getButtonState(id);
        if(state==0 || state==1)presenter.onButtonClicked(id,state);
    }

    private void updateRating(ImageView button,boolean active){
        if(button==null || button.isSelected()==active)return;
        button.setSelected(active);
        button.setImageResource(active?R.drawable.phone_thumb_filled:
                button==like?R.drawable.phone_watch_like:R.drawable.phone_watch_dislike);
        button.setRotation(active && button==dislike?180f:0f);
    }

    private FrameLayout channelAvatar(Video current,String author){
        ChannelPicture avatar=new ChannelPicture(host);
        avatar.bind(current,author);
        return avatar;
    }

    private MediaItemMetadata watchMetadata(Video video){
        CommentsController c=presenter.getController(CommentsController.class);
        return c==null || video==null?null:c.previewFor(video.videoId);
    }

    private final io.reactivex.disposables.CompositeDisposable commentPreview=new io.reactivex.disposables.CompositeDisposable();
    private final android.util.LruCache<String,String> channelHandles=new android.util.LruCache<>(80);
    private void bindHandle(TextView creator,Video video,MediaItemMetadata data,
                            io.reactivex.disposables.CompositeDisposable pending){
        String id=data==null || TextUtils.isEmpty(data.getChannelId())?video.channelId:data.getChannelId();
        if(id==null || !id.startsWith("UC"))return;
        String known=video.playDownload && !TextUtils.isEmpty(video.downloadHandle)?video.downloadHandle:channelHandles.get(id);
        if(known!=null){
            creator.setText(known);
            creator.setVisibility(VISIBLE);
            return;
        }
        if(video.playDownload)return;
        pending.add(com.liskovsoft.googleapi.service.YouTubeDataService.getChannelMetadata(id)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .firstOrError().subscribe(items->{
                    if(items.size()!=1)return;
                    String handle=items.get(0).getChannelHandle();
                    if(!TextUtils.isEmpty(handle) && handle.startsWith("@")){
                        channelHandles.put(id,handle);
                        creator.setText(handle);
                        creator.setVisibility(VISIBLE);
                        VerifiedUploader.bind(creator,video.isAuthorVerified || data!=null && data.isAuthorVerified());
                    }
                },ignored->{ /* Keep the supplied creator name when a handle is unavailable. */ }));
    }
    private void clearPreview(){
        commentPreview.clear();
    }
    private void previewComments(LinearLayout box,TextView heading,String videoId,String key){
        previewComments(box,heading,videoId,key,presenter.getController(CommentsController.class),commentPreview);
    }
    private void previewComments(LinearLayout box,TextView heading,String videoId,String key,
                                 CommentsController controller,io.reactivex.disposables.CompositeDisposable pending){
        if(TextUtils.isEmpty(videoId))return;
        pending.add(io.reactivex.Maybe.fromCallable(()->com.liskovsoft.googleapi.service.YouTubeDataService.commentTotal(videoId))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(total->{
                    String n=java.text.NumberFormat.getIntegerInstance().format(total);
                    android.text.SpannableString text=new android.text.SpannableString("Comments  "+n);
                    text.setSpan(new android.text.style.ForegroundColorSpan(0xffaaaaaa),10,text.length(),0);
                    heading.setText(text);
                },ignored->{ /* No count is preferable to a guessed total. */ }));
        if(TextUtils.isEmpty(key))return;
        pending.add(YouTubeServiceManager.instance().getCommentsService().getCommentsObserve(key)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .firstOrError().subscribe(group->{
                    if(group.getComments()==null || box.getParent()==null)return;
                    if(controller!=null)controller.rememberFirstPage(key,group);
                    java.util.Set<String> hiddenIds=PhoneThreads.hidden(host);
                    for(CommentItem comment:group.getComments()){
                        if(comment==null || TextUtils.isEmpty(comment.getMessage()) || hiddenIds.contains(comment.getId()))continue;
                        showCommentPreview(box,comment);
                        break;
                    }
                },ignored->{ /* The full comments list can retry on demand. */ }));
    }

    private void showCommentPreview(LinearLayout box,CommentItem item){
        if(box.getParent()==null)return;
        LinearLayout preview=transparentRow();
        String id=item.getId(),photo=item.getAuthorPhoto();
        preview.setTag(id==null?"":id);
        if(box.isSelected())preview.setVisibility(GONE);
        preview.setPadding(dp(10),0,dp(10),dp(12));
        ImageView image=new ImageView(host);
        preview.addView(image,dp(32),dp(32));
        if(TextUtils.isEmpty(photo))image.setImageResource(R.drawable.phone_person);
        else Glide.with(host).load(photo.startsWith("//")?"https:"+photo:photo).circleCrop().error(R.drawable.phone_person).into(image);
        commentAuthor(image,item);
        TextView message=label(item.getMessage(),13,INK);
        message.setMaxLines(2);
        message.setEllipsize(TextUtils.TruncateAt.END);
        message.setPadding(dp(10),0,0,0);
        preview.addView(message,new LayoutParams(0,-2,1));
        box.addView(preview,-1,-2);
    }

    static void commentAuthor(View portrait,CommentItem item){
        if(!(portrait.getContext() instanceof Activity))return;
        Activity activity=(Activity)portrait.getContext();
        portrait.setContentDescription(TextUtils.isEmpty(item.getAuthorName())?activity.getString(R.string.yt_author_profile):
                activity.getString(R.string.yt_author_named_profile,item.getAuthorName()));
        PhoneMotion.responsive(portrait);
        portrait.setOnClickListener(source->{
            PhoneScreen screen=find(activity);
            // Local comments can live in a separate dialog activity above the player.
            if(screen==null){
                android.content.Context player=PlaybackPresenter.instance(activity).getContext();
                if(player instanceof PlaybackActivity)screen=find((PlaybackActivity)player);
            }
            if(screen==null)screen=browser.get();
            if(screen!=null)screen.showCommentAuthor(activity,source,item);
        });
    }

    private PhoneCommentProfile commenter;
    private void showCommentAuthor(Activity activity,View source,CommentItem item){
        if(commenter!=null && commenter.isShowing() || activity.isFinishing() || activity.isDestroyed())return;
        String scope=owner;
        PhoneCommentProfile.Route route=new PhoneCommentProfile.Route(){
            public boolean active(){
                return source.isAttachedToWindow() && isAttachedToWindow() && !host.isFinishing() && !host.isDestroyed()
                        && lockPanel==null && scope.equals(owner) && scope.equals(sessionOwner()) && AccountsData.instance(host).isPasswordAccepted();
            }
            public void open(PhoneChannelHeader.Data data){
                if(!active())return;
                if(activity!=host)activity.finish();
                if(castPage!=null)castPage.dismiss();
                PhoneScreen home=browser.get();
                if(playback!=null && home!=null && home.isAttachedToWindow() && !home.host.isFinishing()
                        && owner.equals(home.owner) && !NearbyLink.casting()){
                    home.show(4,data.id,data);
                    if(fullScreen)fullScreen(false);
                    // Closing the profile returns focus here and cancels any pending swipe animation.
                    playback.minimizeFromPhone();
                }else show(4,data.id,data);
            }
        };
        if(!route.active())return;
        PhoneCommentProfile sheet=new PhoneCommentProfile(activity,source,item,route);
        commenter=sheet;
        sheet.setOnDismissListener(d->{if(commenter==sheet)commenter=null;});
        sheet.show();
    }

    private String watchId;
    private void watchDetails(Video current){
        if(!TextUtils.equals(watchId,current.videoId)){
            watchId=current.videoId;
            if(!chatOpen && page==0 && restore==null)scroll.scrollTo(0,0);
            if(page==0 && query.isEmpty() && !videos.isEmpty())feed.post(()->{
                if(feed.isAttachedToWindow() && page==0 && query.isEmpty() && !videos.isEmpty())renderWindow();
            });
        }
        MediaItemMetadata data=watchMetadata(current);
        WatchInfo info=new WatchInfo(transport,current,()->showChannel(current));
        title=info.heading;
        if(data!=null)info.update(current,data);
        bindHandle(info.creator,current,data,commentPreview);
        info.description(v->descriptionSheet=new java.lang.ref.WeakReference<>(PhoneDescription.show(host,spacer,current,
                watchMetadata(current),()->showChannel(current),()->subscribe(current),subscription!=null && subscription.isSelected())));

        LinearLayout actions=watchRail(transport);
        String author=current.getAuthor();
        if(!TextUtils.isEmpty(author)){
            FrameLayout avatar=channelAvatar(current,author);
            avatar.setContentDescription("Open channel "+author);
            avatar.setOnClickListener(v->showChannel(current));
            PhoneMotion.responsive(avatar);
            actions.addView(avatar,dp(36),dp(36));
        }
        boolean normal=!GeneralData.instance(host).isChildModeEnabled() && !TextUtils.isEmpty(current.videoId);
        if(!current.playDownload && normal){
            subscription=watchChip("",0,()->subscribe(current));
            followStyle(subscription,false);
            addFollow(actions,subscription);
        }
        actions.addView(new Space(host),new LayoutParams(dp(6),1,1));
        if(!TextUtils.isEmpty(current.videoId)){
            if(!current.playDownload && normal){
                LinearLayout votes=transparentRow();
                like=watchAction(votes,R.drawable.phone_watch_like,"Like",()->rate(current,R.id.action_thumbs_up));
                dislike=watchAction(votes,R.drawable.phone_watch_dislike,"Dislike",()->rate(current,R.id.action_thumbs_down));
                actions.addView(votes,-2,dp(48));
            }
            watchAction(actions,R.drawable.phone_watch_share,"Share",()->shareVideo(current));
            if(normal && !flag("hide.Save to playlist"))
                watchAction(actions,R.drawable.yt_action_save,"Save",()->savePlaylist(current,false));
            ImageView more=watchAction(actions,R.drawable.yt_action_more,"More options",()->watchMenu(current));
            if(normal)more.setOnLongClickListener(v->{savePlaylist(current,true);return true;});
        }
        if(!current.playDownload && !flag("hideChat")){
            TextView comments=label(current.isLive?"Live chat":"Comments",15,Color.WHITE);
            comments.setTypeface(Typeface.DEFAULT_BOLD);
            MenuIcons.attach(comments,"Open comments",dp(19),dp(10));
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(dp(12));bg.setColor(0xff242424);
            LayoutParams lp=new LayoutParams(-1,dp(48));lp.setMargins(dp(12),dp(4),dp(12),dp(12));
            if(current.isLive){
                comments.setBackground(bg);
                comments.setOnClickListener(v->discuss());
                PhoneMotion.responsive(comments);
                transport.addView(comments,lp);
            }else{
                LinearLayout box=row();
                box.setOrientation(VERTICAL);
                comments.setCompoundDrawables(null,null,null,null);
                box.setBackground(bg);
                box.addView(comments,-1,dp(48));
                box.setOnClickListener(v->discuss());
                PhoneMotion.responsive(box);
                lp.height=-2;
                transport.addView(box,lp);
                if(data!=null)previewComments(box,comments,current.videoId,data.getCommentsKey());
            }
        }
    }

    private void showChannel(Video video){
        PhoneChannelHeader.Data info=new PhoneChannelHeader.Data(video.channelId,video.getAuthor(),
                video.authorImageUrl,video.isAuthorVerified);
        info.videoId=video.videoId;
        MediaItemMetadata data=playback==null?null:watchMetadata(video);
        if(data!=null && (TextUtils.isEmpty(info.id) || info.id.equals(data.getChannelId()))){
            info.id=data.getChannelId();
            info.subscribers=data.getSubscriberCount();
            if(!TextUtils.isEmpty(data.getAuthor()))info.name=data.getAuthor();
            if(!TextUtils.isEmpty(data.getAuthorImageUrl()))info.avatar=data.getAuthorImageUrl();
            info.verified|=data.isAuthorVerified();
        }
        show(4,TextUtils.isEmpty(info.id)?"video:"+video.videoId:info.id,info);
    }

    private void subscribe(Video video){
        PlaybackView player=presenter.getPlayer();
        if(player==null || GeneralData.instance(host).isChildModeEnabled())return;
        int state=player.getButtonState(R.id.action_subscribe);
        if((state!=0 && state!=1) || subscription==null || !subscription.isAttachedToWindow())return;
        LinearLayout list=new LinearLayout(host);
        list.setOrientation(VERTICAL);
        android.widget.PopupWindow dropdown=new android.widget.PopupWindow(list,dp(184),-2,true);
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
        surface.setColor(0xff242424);
        surface.setCornerRadius(dp(14));
        list.setBackground(surface);
        dropdown.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dropdown.setOutsideTouchable(true);
        dropdown.setElevation(dp(8));
        for(int target:new int[]{1,0}){
            String name=target==1?"Subscribe":"Unsubscribe";
            TextView item=label(name,15,Color.WHITE);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(16),0,dp(16),0);
            item.setSelected(state==target);
            item.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    target==1?R.drawable.phone_subscribe:R.drawable.phone_unsubscribe,
                    0,state==target?R.drawable.phone_choice_tick:0,0);
            item.setCompoundDrawablePadding(dp(10));
            item.setOnClickListener(view->{
                dropdown.dismiss();
                if(state!=target && presenter.getPlayer()==player && player.getButtonState(R.id.action_subscribe)==state)
                    rate(video,R.id.action_subscribe);
            });
            PhoneMotion.responsive(item);
            list.addView(item,-1,dp(48));
        }
        dropdown.setAnimationStyle(0);
        dropdown.showAsDropDown(subscription,0,0,Gravity.START);
        if(YourTubeMotion.enabled(list)){
            list.setPivotX(dp(24));
            list.setPivotY(dropdown.isAboveAnchor()?dp(96):0);
            list.setAlpha(0f);
            list.setScaleY(.94f);
            list.setTranslationY(dp(6)*(dropdown.isAboveAnchor()?1:-1));
            list.animate().alpha(1f).scaleY(1f).translationY(0f).setDuration(175)
                    .setInterpolator(YourTubeMotion.SETTLE).start();
        }
    }

    private boolean canFilterUploads(Video video){
        return !GeneralData.instance(host).isChildModeEnabled()
                && (!TextUtils.isEmpty(video.channelId) || !TextUtils.isEmpty(video.videoId));
    }
    private void filterUploads(Video video,String scope,CastPage origin){
        PhonePages.Page source=pages.current;
        FeedOptions.Access valid=()->isAttachedToWindow() && scope.equals(sessionOwner()) && canFilterUploads(video)
                && source==pages.current && lockPanel==null && (origin==null || origin.currentAction(video));
        if(!valid.allowed())return;
        options.read();
        options.editChannel(host,video,valid,()->{
            redraw();
            PhoneScreen home=browser.get();
            if(home!=null && home!=this && home.isAttachedToWindow() && scope.equals(home.owner))home.redraw();
            notice("Home upload filter updated");
        });
    }
    private void watchMenu(Video video){
        String scope=owner;
        List<String> actions=new ArrayList<>();
        if(!GeneralData.instance(host).isChildModeEnabled()){
            actions.add(PlaylistSave.WATCH_LATER);
            actions.add("Save to playlist");
            if(!video.isLive && !video.isUpcoming && video.getDurationMs()>0)actions.add("Mark as watched");
            if(canFilterUploads(video) && !flag("hide.Channel rule"))actions.add(AGE_FILTER);
            if(!TextUtils.isEmpty(video.channelId))actions.add("Block channel");
        }
        if(video.playDownload)actions.add("Downloaded");
        else if(!video.isLive && !video.isUpcoming)actions.add("Download");
        actions.add("Report");
        menu(video.getTitle(),actions.toArray(new String[0]),i->{
            switch(actions.get(i)){
                case AGE_FILTER:filterUploads(video,scope,null);break;
                case "Mark as watched":markCardWatched(video);break;
                case "Block channel":blockHomeChannel(video.channelId,video.getAuthor());break;
                case PlaylistSave.WATCH_LATER:PlaylistSave.watchLater(host,video);break;
                case "Save to playlist":savePlaylist(video,false);break;
                case "Download":requestDownload(video);break;
                case "Downloaded":downloadOptions(video);break;
                case "Report":reportVideo(video);
                    break;
            }
        });
    }

    private android.graphics.drawable.GradientDrawable pill(int color,int radius){
        android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
        background.setCornerRadius(dp(radius));
        background.setColor(color);
        return background;
    }
    private LinearLayout transparentRow(){
        LinearLayout row=row();
        row.setBackgroundColor(Color.TRANSPARENT);
        return row;
    }

    private void watchControls(Video current){
        LinearLayout tools=transparentRow();
        action(tools,R.drawable.phone_watch_collapse,"Collapse player",this::minimise);
        // Pin the two exits. In narrow windows the remaining controls scroll between them.
        LinearLayout shortcuts=transparentRow();
        shortcuts.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        HorizontalScrollView strip=new HorizontalScrollView(host){
            @Override public boolean dispatchTouchEvent(MotionEvent event){
                // Pass the empty part of a wide toolbar through to the video.
                if(event.getActionMasked()==MotionEvent.ACTION_DOWN && shortcuts.getWidth()<=getWidth()){
                    for(int i=0;i<shortcuts.getChildCount();i++){
                        View button=shortcuts.getChildAt(i);
                        if(button.getVisibility()==VISIBLE && event.getX()>=button.getLeft()
                                && event.getX()<button.getRight())return super.dispatchTouchEvent(event);
                    }
                    return false;
                }
                return super.dispatchTouchEvent(event);
            }
        };
        strip.setFillViewport(true);
        strip.setHorizontalScrollBarEnabled(false);
        strip.addView(shortcuts,-2,dp(48));
        tools.addView(strip,new LayoutParams(0,dp(48),1));
        PlayerUIController ui=presenter.getController(PlayerUIController.class);
        if(!current.playDownload && !current.isLive && !current.finishOnEnded && ui.canToggleAutoplay()){
            PhoneAutoplay auto=autoplayButton=new PhoneAutoplay(host);
            auto.setContentDescription(PlayerUIController.AUTOPLAY_LABEL);
            int mode=options.player.getPlaybackMode();
            auto.setChecked(mode!=PlayerConstants.PLAYBACK_MODE_PAUSE && mode!=PlayerConstants.PLAYBACK_MODE_CLOSE);
            auto.setOnCheckedChangeListener((button,checked)->{
                if(syncingAutoplay)return;
                if(!ui.setAutoplay(checked)){
                    button.setVisibility(GONE);
                    return;
                }
                boolean queueContinues=!PlayerTweaksData.instance(host).isQueueRespectsPlaybackMode();
                notice(checked?"Autoplay recommendations on":queueContinues?
                        "Autoplay recommendations off. Queued videos still play.":"Autoplay recommendations off");
            });
            shortcuts.addView(auto,dp(52),dp(48));
        }
        if(castSlot.getParent()!=null)((ViewGroup)castSlot.getParent()).removeView(castSlot);
        shortcuts.addView(castSlot,dp(48),dp(48));
        captionsButton=icon(R.drawable.yt_cc,"Closed captions",()->playback.phoneAction(3));
        captionsButton.setOnLongClickListener(v->{chooseTrack(current,2);return true;});
        shortcuts.addView(captionsButton,dp(48),dp(48));
        action(shortcuts,R.drawable.yt_sponsor,"SponsorBlock",()->{if(current.playDownload)sponsorSettings();else playback.phoneAction(4);});
        action(tools,R.drawable.yt_settings,"Player settings",()->playerTools(current));
        LinearLayout centre=transparentRow();
        boolean transportQueue=!current.playDownload || Playlist.instance().queueSize()>1;
        if(transportQueue){
            if(current.playDownload || flag("prev"))action(centre,R.drawable.yt_previous,"Previous",()->playback.phoneAction(0));
            else centre.addView(new Space(host),dp(48),dp(48));
            centre.addView(new Space(host),dp(24),1);
        }
        int size=dp(flag("compactPlayer")?48:56);
        centre.addView(pause,size,size);
        if(transportQueue){
            centre.addView(new Space(host),dp(24),1);
            action(centre,R.drawable.yt_next,"Next",()->playback.phoneAction(2));
        }
        LinearLayout bottom=transparentRow();
        bottom.setOrientation(VERTICAL);
        LinearLayout line=transparentRow();
        time.setSingleLine(true);
        line.addView(time,new LayoutParams(0,-2,1));
        displayedSpeed=playbackSpeed();
        TextView speed=speedButton=label(host.getString(R.string.yt_playback_rate,Float.toString(displayedSpeed)),14,Color.WHITE);
        speed.setGravity(Gravity.CENTER);
        speed.setMinWidth(dp(48));
        speed.setContentDescription("Playback speed "+displayedSpeed);
        speed.setOnClickListener(v->speed(false));
        PhoneMotion.responsive(speed);
        localChapters=chapterButton(null);
        line.addView(localChapters,dp(48),dp(48));
        line.addView(speed,-2,dp(48));
        fullButton=icon(fullScreen?R.drawable.phone_watch_exit_full:R.drawable.phone_watch_full,
                fullScreen?"Exit full screen":"Full screen",()->fullScreen(!fullScreen));
        line.addView(fullButton,dp(48),dp(48));
        bottom.addView(line,-1,-2);
        bottom.addView(seek,-1,dp(flag("compactPlayer")?22:32));
        spacer.bind(tools,centre,bottom);
    }

    private List<ChapterItem> chapters(Video current){
        SuggestionsController suggestions=presenter.getController(SuggestionsController.class);
        return suggestions==null?Collections.emptyList():suggestions.chaptersFor(current);
    }

    private ImageView chapterButton(CastPage origin){
        ImageView button=icon(R.drawable.yt_segment_chapter,"Chapters",()->openChapters(origin));
        button.setVisibility(GONE);
        if(Build.VERSION.SDK_INT>=26)button.setTooltipText("Chapters");
        return button;
    }

    private void openChapters(CastPage origin){
        boolean remote=origin!=null;
        PlaybackView player=presenter.getPlayer();
        Video current=remote?origin.video:player!=null?player.getVideo():null;
        if(current==null || remote && !origin.current(current))return;
        JSONObject snapshot=remote?origin.displayed:null;
        List<ChapterItem> items=remote?NearbyTimeline.from(snapshot).chapters:chapters(current);
        if(items.isEmpty())return;
        long duration=remote?snapshot.optLong("duration"):player.getDurationMs();
        long position=remote?snapshot.optLong("position"):player.getPositionMs();
        String viewer=owner;
        List<String> labels=new ArrayList<>();
        int selected=-1;
        for(ChapterItem item:items){
            long start=item.getStartTimeMs();
            if(start>=duration)break;
            if(start<=position)selected=labels.size();
            String name=item.getTitle();
            if(TextUtils.isEmpty(name))name="Chapter "+(labels.size()+1);
            labels.add(PlaybackTime.compact(start)+"  "+name);
        }
        if(labels.isEmpty())return;
        menu("Chapters",labels.toArray(new String[0]),selected,origin,0,i->{
            if(lockPanel!=null || !viewer.equals(sessionOwner()))return;
            long start=items.get(i).getStartTimeMs();
            if(remote){
                JSONObject state=NearbyLink.state();
                if(origin.current(current) && NearbyQueue.sameOccurrence(snapshot,state) &&
                        NearbyTimeline.known(snapshot)==NearbyTimeline.known(state) && start<state.optLong("duration"))
                    NearbyLink.transport(snapshot,"seek",start);
            }else if(!NearbyLink.casting() && player==presenter.getPlayer() && current==player.getVideo()
                    && items==chapters(current) && start<player.getDurationMs()){
                player.setPositionMs(start);
            }
        });
    }

    // A TV reply can arrive before the next UI tick. Only target the occurrence on screen.
    private CastTransport castTransport;
    private final class CastTransport {
        JSONObject rendered=NearbyLink.state();
        boolean playing;

        void render(JSONObject state){
            rendered=state;
            playing=NearbyLink.displayedPlaying(state);
            if(pause!=null)showPlayPause(playing);
        }

        void toggle(){
            if(this!=castTransport || !NearbyQueue.sameOccurrence(rendered,NearbyLink.state()))return;
            send(playing?"pause":"play",0);
            render(rendered);
        }

        boolean send(String action,long value){
            return this==castTransport && NearbyLink.transport(rendered,action,value);
        }
    }

    private String playbackAction(boolean playing){
        return host.getString(playing?androidx.leanback.R.string.lb_playback_controls_pause:
                androidx.leanback.R.string.lb_playback_controls_play);
    }
    private void showPlayPause(boolean playing){
        String action=playbackAction(playing);
        if(!action.contentEquals(pause.getContentDescription())){
            pause.setImageResource(playing?R.drawable.yt_pause:R.drawable.yt_play);
            pause.setContentDescription(action);
            YourTubeMotion.enter(pause,0);
        }
    }

    private CastPage castPage;
    private void castNowPlaying(Video video){
        if(!NearbyLink.casting() || !owner.equals(sessionOwner()) || lockPanel!=null)return;
        JSONObject item=NearbyLink.state().optJSONObject("current");
        if(item==null || !item.optString("id").equals(video.videoId)){
            notice("The TV video changed. Tap the current video again.");
            return;
        }
        if(castPage!=null && castPage.isShowing())return;
        castPage=new CastPage();
        castPage.setOwnerActivity(host);
        castPage.show();
        YourTubeMotion.page(castPage.content,dp(32));
        PhoneNotice.queueWindow(castPage);
        castPage.refresh(NearbyLink.state());
    }

    // Now Playing borrows the existing queue so row actions always use the same TV session.
    private static final class TimelineSeek extends androidx.appcompat.widget.AppCompatSeekBar {
        boolean cancelled,touching;
        private List<SeekBarSegment> marks=Collections.emptyList();
        private long revision;
        TimelineSeek(Activity host,int thickness){
            super(host,null,android.R.attr.seekBarStyle);
            setMax(10000);
            setProgressDrawable(new PhoneTimeline(thickness,()->marks));
            setSplitTrack(false);
            setContentDescription("Playback position");
        }
        void setMarks(List<SeekBarSegment> source,long version){
            if(marks==source && revision==version)return;
            marks=source;
            revision=version;
            invalidate();
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN)cancelled=false;
            if(action==MotionEvent.ACTION_CANCEL)cancelled=true;
            touching=true;
            try{return super.dispatchTouchEvent(event);}
            finally{touching=false;}
        }
    }

    private final class CastPage extends Dialog {
        private final Object session=NearbyLink.castSession();
        private final String account=owner;
        private final LinearLayout body=row();
        private final LinearLayout queuePane=row();
        private final TextView queueBar=label("",15,Color.WHITE);
        private final List<Video> related=new ArrayList<>();
        private final LinearLayout recommendations=row();
        private final ScrollView content=new ScrollView(host){
            @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
                super.onScrollChanged(x,y,oldX,oldY);
                if(y>oldY)requestRows();
            }
        };
        private final TextView elapsed=label("",12,Color.WHITE);
        private final ImageView toggle,skip;
        private final LoadingLogo tvLoading = new LoadingLogo(host);
        private int tvBufferPercent;
        private final TimelineSeek progress=new TimelineSeek(host,dp(3));
        private final ImageView chapterButton=chapterButton(this);
        private JSONObject displayed,dragStart;
        private CastTransport dragTransport;
        private boolean dragging;
        private LinearLayout votes;
        private TextView castHeading;
        private boolean metadataKnown,shownPlaying;
        private long ratingRevision;
        private final io.reactivex.disposables.CompositeDisposable requests=new io.reactivex.disposables.CompositeDisposable();
        private LinearLayout threads,discussionCard;
        private int returnScroll;
        private int observedHidden=PhoneThreads.hiddenRevision;

        private void updatePreview(){
            if(observedHidden==PhoneThreads.hiddenRevision)return;
            observedHidden=PhoneThreads.hiddenRevision;
            if(discussionCard==null || discussionCard.getChildCount()<2)return;
            View preview=discussionCard.getChildAt(discussionCard.getChildCount()-1);
            if(preview.getTag() instanceof String && PhoneThreads.hidden(host).contains(preview.getTag()))
                discussionCard.removeView(preview);
        }
        private Video video;
        private ImageView artwork;
        private Disposable metadataRequest;
        private CommentsController discussion;
        private Dialog videoOptions;

        private final PhonePlayerOverlay player;
        private final CastIcon sessionIcon=new CastIcon(host);
        private final LinearLayout root;
        private boolean collapsing;
        private PhoneCollapse castCollapse;
        private PhoneCollapse prepareCastCollapse(){
            if(castCollapse!=null)return castCollapse;
            Rect target=castBar==null || expanded?null:castBar.thumbnailIn(root);
            if(target==null || target.top<=player.getTop() || target.bottom>root.getHeight()){
                // The expanded queue borrows the dock until the dialog closes.
                int x=root.getLayoutDirection()==LAYOUT_DIRECTION_RTL
                        ?root.getWidth()-root.getPaddingRight()-dp(82):root.getPaddingLeft()+dp(10);
                int y=Math.max(player.getTop(),root.getHeight()-root.getPaddingBottom()-dp(NAV_HEIGHT_DP+76));
                target=new Rect(x,y,x+dp(72),y+dp(41));
            }
            castCollapse=PhoneCollapse.cast(root,player,queuePane.getVisibility()==VISIBLE?queuePane:content,
                    target,this::finishCastCollapse,()->castCollapse=null);
            return castCollapse;
        }

        private void collapseToMini(){
            if(collapsing || !isShowing())return;
            collapsing=true;
            if(root.getHeight()==0 || !player.isShown() || player.getWidth()==0)finishCastCollapse();
            else prepareCastCollapse().finish(true);
        }

        private void finishCastCollapse(){
            // The queue borrows the dock. Keep it in this dialog until the last animation frame.
            boolean goHome=valid() && !homeFeed();
            if(expanded && !queueOnCastPage())expandQueue(false);
            dismiss();
            if(goHome)selectPage(0);
        }

        private void updateQueueBar(){
            if(castCount==null){
                queueBar.setVisibility(GONE);
                return;
            }
            queueBar.setVisibility(VISIBLE);
            if(!castCount.equals(queueBar.getTag())){
                queueBar.setTag(castCount);
                queueBar.setText(host.getString(R.string.yt_cast_queue_count,castCount));
                queueBar.setContentDescription(host.getString(R.string.yt_cast_queue_open,castCount.replace("/",host.getString(R.string.yt_cast_queue_of))));
            }
        }
        private void openQueue(){
            if(collapsing || !current(video) || castCount==null || queueOnCastPage())return;
            if(dock.natural!=null)dock.finish(true);
            ((ViewGroup)dock.getParent()).removeView(dock);
            queuePane.addView(dock,-1,-1);
            content.setVisibility(GONE);
            queuePane.setVisibility(VISIBLE);
            expandQueue(true);
            if(queueOnCastPage() && NearbyLink.state().optBoolean("fullQueue")){
                int index=NearbyLink.state().optInt("queuePosition")-1;
                if(index>=0 && index<queueRows.getChildCount()){
                    pendingRowHeight=queueHeight();
                    pendingQueueOffset=index*pendingRowHeight;
                }
            }
        }
        private void restoreDock(){
            queuePane.removeView(dock);
            LinearLayout parent=(LinearLayout)navStrip.getParent();
            parent.addView(dock,parent.indexOfChild(navStrip),new LayoutParams(-1,-2));
            queuePane.setVisibility(GONE);
            content.setVisibility(VISIBLE);
        }

        CastPage(){
            super(host,android.R.style.Theme_Material_NoActionBar);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            NearbyLink.routeVolumeKeys(this);
            // Keep the controls and artwork together while the details scroll independently.
            player=new PhonePlayerOverlay(host){
                @Override protected void onMeasure(int w,int h){
                    int width=MeasureSpec.getSize(w);
                    int desired=Math.max(dp(160),width*9/16);
                    int height=MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?desired:Math.min(desired,MeasureSpec.getSize(h));
                    FrameLayout.LayoutParams stamp=(FrameLayout.LayoutParams)elapsed.getLayoutParams();
                    stamp.bottomMargin=Math.min(dp(40),Math.max(dp(24),height/2-dp(51)));
                    super.onMeasure(w,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
                }
            };
            player.setBackgroundColor(Color.BLACK);
            artwork=new ImageView(host);
            artwork.setContentDescription("TV video artwork");
            artwork.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
            player.addView(artwork,0,new FrameLayout.LayoutParams(-1,-1));
            FrameLayout controls=player.castControls(progress);
            LinearLayout bar=transparentRow();
            action(bar,R.drawable.phone_watch_collapse,"Collapse player",this::collapseToMini);
            TextView heading=label("Playing on TV",14,Color.WHITE);
            heading.setSingleLine(true);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setPadding(0,0,0,0);
            tvLoading.setVisibility(GONE);
            tvLoading.setContentDescription("Loading on TV");
            tvLoading.setProgressSource(() -> tvBufferPercent);
            LinearLayout status = transparentRow();
            status.addView(tvLoading,dp(32),dp(32));
            status.addView(heading,new LayoutParams(0,-2,1));
            bar.addView(status,new LayoutParams(0,-2,1));
            bar.addView(chapterButton,dp(48),dp(48));
            bar.addView(castButton(sessionIcon),dp(48),dp(48));
            action(bar,R.drawable.phone_card_more,"Video options",()->{
                if(current(video))more(video,"",true);
            });
            controls.addView(bar,-1,dp(48));
            toggle=icon(R.drawable.yt_play,"Play",()->{
                if(current(video) && castTransport!=null && displayed!=null &&
                        NearbyQueue.sameOccurrence(displayed,NearbyLink.state())){
                    castTransport.send(shownPlaying?"pause":"play",0);
                    refresh(NearbyLink.state());
                }
            });
            FrameLayout.LayoutParams centered=new FrameLayout.LayoutParams(dp(52),dp(52),Gravity.CENTER);
            FrameLayout.LayoutParams compactPlay=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START);
            compactPlay.setMarginStart(dp(48));
            FrameLayout.LayoutParams compactNext=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP|Gravity.START);
            compactNext.setMarginStart(dp(96));
            controls.addView(toggle,centered);
            PhonePlayerOverlay.shadeButton(toggle);
            skip=icon(R.drawable.yt_next,"Next",()->{
                if(current(video) && castTransport!=null && displayed!=null &&
                        NearbyQueue.sameOccurrence(displayed,NearbyLink.state()))castTransport.send("next",0);
            });
            FrameLayout.LayoutParams next=new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.CENTER);
            next.leftMargin=dp(76);
            controls.addView(skip,next);
            PhonePlayerOverlay.shadeButton(skip);
            elapsed.setSingleLine(true);
            elapsed.setIncludeFontPadding(false);
            elapsed.setPadding(dp(14),0,dp(14),0);
            FrameLayout.LayoutParams time=new FrameLayout.LayoutParams(-1,dp(24),Gravity.BOTTOM);
            time.bottomMargin=dp(40);
            controls.addView(elapsed,time);
            progress.setThumbTintList(android.content.res.ColorStateList.valueOf(PhoneTimeline.RED));
            progress.setPadding(dp(12),dp(12),dp(12),0);
            progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){
                    dragging=true;
                    dragStart=displayed;
                    dragTransport=castTransport;
                }
                public void onProgressChanged(SeekBar s,int p,boolean user){
                    // Touch seeks commit on release. Keyboard and accessibility actions
                    // remain available even after a disabled bar lost its last ACTION_UP.
                    if(user && !dragging && !progress.touching)seekTo(displayed,castTransport,p);
                }
                public void onStopTrackingTouch(SeekBar s){
                    if(dragging && !progress.cancelled)seekTo(dragStart,dragTransport,s.getProgress());
                    progress.cancelled=false;
                    dragging=false;
                    dragStart=null;
                    dragTransport=null;
                    if(valid())refresh(NearbyLink.state());
                }
            });
            controls.addView(progress,new FrameLayout.LayoutParams(-1,dp(48),Gravity.BOTTOM));
            attachSeeks(player);
            body.setOrientation(VERTICAL);
            body.setGravity(Gravity.TOP);
            content.addView(body,-1,-2);
            queueBar.setSingleLine();
            queueBar.setTypeface(Typeface.DEFAULT_BOLD);
            queueBar.setMinHeight(dp(48));
            queueBar.setPaddingRelative(dp(12),dp(6),dp(12),dp(6));
            queueBar.setBackground(pill(0xff242424,14));
            queueBar.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.yt_action_next,0,R.drawable.yt_queue_expand,0);
            queueBar.setCompoundDrawablePadding(dp(10));
            queueBar.setOnClickListener(v->openQueue());
            PhoneMotion.responsive(queueBar);
            queuePane.setOrientation(VERTICAL);
            queuePane.setGravity(Gravity.BOTTOM);
            queuePane.setVisibility(GONE);
            recommendations.setOrientation(VERTICAL);
            recommendations.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->requestRows());
            root=new LinearLayout(host){
                @Override protected void onMeasure(int w,int h){
                    int width=MeasureSpec.getSize(w)-getPaddingLeft()-getPaddingRight();
                    int height=MeasureSpec.getSize(h)-getPaddingTop()-getPaddingBottom();
                    boolean compact=height<dp(232);
                    boolean singleRow=compact && width>=dp(240);
                    boolean split=!compact && width>=dp(520) && width>height;
                    setOrientation(split?HORIZONTAL:VERTICAL);
                    // A shallow multi-window viewport must still leave room to scroll the details.
                    elapsed.setVisibility(compact?GONE:VISIBLE);
                    boolean narrow=compact && !singleRow;
                    int controlGravity=(narrow?Gravity.BOTTOM:Gravity.TOP)|Gravity.START;
                    if(compactPlay.gravity!=controlGravity || compact!=(toggle.getLayoutParams()==compactPlay)){
                        status.setVisibility(singleRow?INVISIBLE:VISIBLE);
                        compactPlay.gravity=compactNext.gravity=controlGravity;
                        compactPlay.setMarginStart(narrow?0:dp(48));
                        compactNext.setMarginStart(narrow?dp(48):dp(96));
                        toggle.setLayoutParams(compact?compactPlay:centered);
                        skip.setLayoutParams(compact?compactNext:next);
                        FrameLayout.LayoutParams track=(FrameLayout.LayoutParams)progress.getLayoutParams();
                        track.setMarginStart(narrow?dp(96):0);
                        progress.setLayoutParams(track);
                    }
                    LayoutParams picture=(LayoutParams)player.getLayoutParams();
                    picture.width=split?Math.min(width-dp(240),Math.min(width*57/100,height*16/9)):-1;
                    if(compact)picture.height=dp(96);
                    else picture.height=split?-2:Math.min(Math.max(dp(160),width*9/16),Math.max(dp(152),height/2));
                    picture.gravity=Gravity.CENTER_VERTICAL;
                    boolean inQueue=queuePane.getVisibility()==VISIBLE;
                    // In a very shallow window give the rows the full height until the queue closes.
                    player.setVisibility(inQueue && !split && height-picture.height<dp(162)?GONE:VISIBLE);
                    if(inQueue && split)picture.width=Math.min(picture.width,width-dp(288));
                    if(inQueue)sizeQueue(split?width-picture.width:width);
                    LayoutParams details=(LayoutParams)(inQueue?queuePane:content).getLayoutParams();
                    details.width=split?0:-1;
                    details.height=split?-1:0;
                    super.onMeasure(w,h);
                }
            };
            root.setBackgroundColor(BG);
            root.setFitsSystemWindows(true);
            root.addView(player,new LayoutParams(-1,-2));
            root.addView(content,new LayoutParams(-1,0,1));
            root.addView(queuePane,new LayoutParams(-1,0,1));
            player.onPull(new PhoneVideoFrame.Pull(){
                public boolean enabled(){return !collapsing && isShowing();}
                public void drag(float distance){
                    if(enabled())prepareCastCollapse().drag(distance);
                }
                public void finish(boolean minimize){
                    if(minimize)collapseToMini();
                    else if(castCollapse!=null)castCollapse.finish(false);
                }
            });
            setContentView(root);
        }
        @Override public void onWindowFocusChanged(boolean focused){
            super.onWindowFocusChanged(focused);
            // The dialog can regain focus after Home without the activity receiving focus.
            if(focused && isShowing())PhoneNotice.foreground(host);
        }
        // Buttons and the accessible timeline receive touches first. A pull cancels this detector.
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        private void attachSeeks(PhonePlayerOverlay player){
            GestureDetector taps=new GestureDetector(host,new PlayerTaps(player){
                JSONObject start;
                CastTransport source;
                Video tapped;
                @Override void firstTap(){start=displayed;source=castTransport;tapped=video;}
                @Override public boolean onSingleTapConfirmed(MotionEvent event){
                    return !collapsing && current(tapped) && start!=null && displayed!=null &&
                            start.optInt("queuePosition",-1)==displayed.optInt("queuePosition",-1) &&
                            player.isShown() && player.performClick();
                }
                @Override boolean sameVideo(){
                    return !collapsing && current(video) && start!=null && NearbyLink.online()
                            && source!=null && source==castTransport && NearbyQueue.sameOccurrence(start,NearbyLink.state());
                }
                @Override boolean jump(int seconds,boolean repeating){
                    JSONObject state=NearbyLink.state();
                    long duration=state.optLong("duration");
                    if(!sameVideo() || duration<=0)return false;
                    // The receiver can discover a live stream before the phone gets metadata.
                    if(repeating && (video.isLive || NearbyLink.isLive(state)))return false;
                    long from=NearbyLink.seekOrigin(state);
                    // Wait for the TV to acknowledge the last seek instead of building a backlog.
                    if(repeating && from!=state.optLong("position"))return true;
                    long target=Math.max(0,Math.min(duration,from+seconds*1000L));
                    if(target==from || !source.send("seek",target))return false;
                    if(!repeating)player.reveal(true);
                    return feedback(from,target,duration);
                }
            });
            player.setOnTouchListener((view,event)->taps.onTouchEvent(event));
        }

        private void seekTo(JSONObject start,CastTransport source,int value){
            JSONObject state=NearbyLink.state();
            long duration=state.optLong("duration");
            if(start!=null && source!=null && source==castTransport && duration>0 &&
                    current(video) && NearbyQueue.sameOccurrence(start,state))
                source.send("seek",duration*value/10000);
        }

        private boolean valid(){
            return session!=null && session==NearbyLink.castSession() && lockPanel==null
                    && account.equals(owner) && account.equals(sessionOwner()) && isShowing();
        }
        private boolean current(Video target){
            JSONObject item=NearbyLink.state().optJSONObject("current");
            return target!=null && video==target && valid() && item!=null && target.videoId.equals(item.optString("id"));
        }
        void refresh(JSONObject state){
            JSONObject item=state.optJSONObject("current");
            if(!valid() || item==null || item.optString("id").isEmpty()){dismiss();return;}
            boolean newVideo=video==null || !video.videoId.equals(item.optString("id"));
            if(newVideo)bind(unpack(item));
            else if(castHeading!=null){
                String receiver=item.optString("title");
                JSONObject previous=displayed==null?null:displayed.optJSONObject("current");
                if(!TextUtils.isEmpty(receiver) && (previous==null || !receiver.equals(previous.optString("title")))){
                    String title=castTitle(video.videoId,receiver,video.title);
                    if(!TextUtils.equals(title,video.title)){
                        video.title=title;
                        castHeading.setText(title);
                    }
                }
            }
            updateCastButton(sessionIcon,true);
            updateQueueBar();
            updatePreview();
            skip.setEnabled(PhoneCastBar.canSkip(state));
            skip.setAlpha(skip.isEnabled()?1f:.38f);
            shownPlaying=NearbyLink.displayedPlaying(state);
            boolean loading=state.optBoolean("buffering");
            tvBufferPercent=loading ? state.optInt("bufferPercent",0) : state.optBoolean("moving") ? 100 : 0;
            tvLoading.setVisibility(loading && shownPlaying ? VISIBLE : GONE);
            player.playing(shownPlaying && !loading);
            String label=playbackAction(shownPlaying);
            if(!TextUtils.equals(toggle.getContentDescription(),label)){
                toggle.setImageResource(shownPlaying?R.drawable.yt_pause:R.drawable.yt_play);
                toggle.setContentDescription(label);
            }
            long pos=Math.max(0,state.optLong("position")),total=state.optLong("duration");
            String stamp=total>0?PlaybackTime.compact(pos)+" / "+PlaybackTime.compact(total):PlaybackTime.compact(pos);
            if(!TextUtils.equals(stamp,elapsed.getText()))elapsed.setText(stamp);
            if(displayed!=null && !NearbyQueue.sameOccurrence(displayed,state))player.clearSeek();
            // Queue revisions can change without changing the playing item.
            if(newVideo || displayed!=null && displayed.optInt("queuePosition",-1)!=state.optInt("queuePosition",-1))
                player.reveal(true);
            displayed=state;
            if(dragging && (total<=0 || dragStart==null || !NearbyQueue.sameOccurrence(dragStart,state))){
                // A disabled SeekBar need not deliver onStopTrackingTouch.
                dragging=false;
                dragStart=null;
                dragTransport=null;
                progress.cancelled=true;
            }
            NearbyTimeline timeline=NearbyTimeline.from(state);
            progress.setMarks(options.markers && total>0?timeline.marks:Collections.emptyList(),0);
            chapterButton.setVisibility(total>0 && !timeline.chapters.isEmpty()?VISIBLE:GONE);
            progress.setEnabled(total>0);
            if(!dragging)progress.setProgress(total<=0?0:(int)(10000L*Math.min(pos,total)/total));
        }
        private void clearVideo(){
            if(videoOptions!=null){videoOptions.dismiss();videoOptions=null;}
            if(metadataRequest!=null){metadataRequest.dispose();metadataRequest=null;}
            if(discussion!=null){discussion.onFinish();discussion=null;}
            Glide.with(host.getApplicationContext()).clear(artwork);
            requests.clear();
            content.removeCallbacks(appendRows);
            related.clear();
            recommendations.removeAllViews();
            threads=discussionCard=votes=null;
            castHeading=null;
            metadataKnown=false;
            body.removeAllViews();
            video=null;
        }
        @Override public void dismiss(){
            if(castCollapse!=null)castCollapse.reset();
            if(dock.getParent()==queuePane){
                // A disconnect can close the dialog partway through a pull gesture.
                if(dock.natural!=null)dock.finish(false);
                else expandQueue(false);
            }
            if(castPage==this)castPage=null;
            clearVideo();
            super.dismiss();
        }
        private void bind(Video target){
            clearVideo();
            video=target;
            content.scrollTo(0,0);
            // On short split-screen windows the frame can be shallower than 16:9.
            // Let the view letterbox instead of cutting the title or faces out of the image.
            String base="https://i.ytimg.com/vi/"+target.videoId+"/";
            Glide.with(host).load(base+"hq720.jpg").fitCenter()
                    .error(Glide.with(host).load(base+"mqdefault.jpg").fitCenter()).into(artwork);
            Runnable openChannel=()->{
                if(current(target)){dismiss();showChannel(target);}
            };
            WatchInfo info=new WatchInfo(body,target,openChannel);
            castHeading=info.heading;
            LinearLayout actions=watchRail(body);
            ChannelPicture avatar=new ChannelPicture(host);
            avatar.bind(target,target.getAuthor());
            avatar.setContentDescription("Open channel "+target.getAuthor());
            avatar.setOnClickListener(v->openChannel.run());
            avatar.setVisibility(TextUtils.isEmpty(target.getAuthor())?GONE:VISIBLE);
            PhoneMotion.responsive(avatar);
            actions.addView(avatar,dp(36),dp(36));
            TextView follow=watchChip("",0,()->{});
            follow.setVisibility(GONE);
            addFollow(actions,follow);
            actions.addView(new Space(host),new LayoutParams(dp(6),1,1));
            if(!GeneralData.instance(host).isChildModeEnabled()){
                votes=transparentRow();
                for(boolean up:new boolean[]{true,false}){
                    watchAction(votes,up?R.drawable.phone_watch_like:R.drawable.phone_watch_dislike,
                            up?"Like":"Dislike",()->{
                                if(current(target))castVote(target,up);
                            });
                }
                paintVotes(votes,queueRatings.get(target.videoId));
                actions.addView(votes,-2,dp(48));
            }
            watchAction(actions,R.drawable.phone_watch_share,"Share",()->{
                if(current(target))shareVideo(target);
            });
            if(!GeneralData.instance(host).isChildModeEnabled() && !flag("hide.Save to playlist"))
                watchAction(actions,R.drawable.yt_action_save,"Save",()->{
                    if(current(target) && !GeneralData.instance(host).isChildModeEnabled())savePlaylist(target,false);
                });
            watchAction(actions,R.drawable.yt_action_more,"More options",()->{
                if(current(target))more(target,"",true);
            });
            LayoutParams queueParams=new LayoutParams(-1,-2);
            queueParams.setMargins(dp(12),dp(8),dp(12),dp(4));
            body.addView(queueBar,queueParams);
            updateQueueBar();
            TextView status=label("Loading description and comments…",15,INK);
            body.addView(status,-1,dp(52));
            long initialRating=ratingRevision;
            metadataRequest=YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(target.videoId)
                    .subscribeOn(io.reactivex.schedulers.Schedulers.io()).firstOrError()
                    .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                    .subscribe(data->{
                        if(!current(target))return;
                        if(!TextUtils.isEmpty(data.getVideoId()) && !target.videoId.equals(data.getVideoId())){
                            retry(status,target);return;
                        }
                        body.removeView(status);
                        metadataKnown=true;
                        target.isLive=data.isLive();
                        target.isUpcoming=data.isUpcoming();
                        if(!TextUtils.isEmpty(data.getTitle())){
                            target.title=castTitle(target.videoId,target.title,data.getTitle());
                            info.heading.setText(target.title);
                        }
                        if(!TextUtils.isEmpty(data.getChannelId()))target.channelId=data.getChannelId();
                        if(!TextUtils.isEmpty(data.getAuthor()))target.author=data.getAuthor();
                        if(!TextUtils.isEmpty(data.getAuthorImageUrl()))target.authorImageUrl=data.getAuthorImageUrl();
                        target.isAuthorVerified|=data.isAuthorVerified();
                        if(!TextUtils.isEmpty(target.getAuthor())){
                            avatar.bind(target,target.getAuthor());
                            avatar.setContentDescription("Open channel "+target.getAuthor());
                            avatar.setVisibility(VISIBLE);
                            if(!TextUtils.isEmpty(target.channelId) && !GeneralData.instance(host).isChildModeEnabled()
                                    && YouTubeServiceManager.instance().getSignInService().isSigned()){
                                bindFollow(follow,target,data.isSubscribed());
                                follow.setVisibility(VISIBLE);
                            }
                        }
                        if(votes!=null && ratingRevision==initialRating)showQueueRating(target.videoId,data.getLikeStatus());
                        info.update(target,data);
                        bindHandle(info.creator,target,data,requests);
                        details(data,info);
                    },error->{if(current(target))retry(status,target);});
        }
        private void bindFollow(TextView button,Video target,boolean subscribed){
            followStyle(button,subscribed);
            button.setEnabled(true);
            button.setOnClickListener(v->{
                if(!current(target))return;
                menu(target.getAuthor(),new String[]{subscribed?"Unsubscribe":"Subscribe","Cancel"},-1,this,0,i->{
                    if(i!=0 || !current(target) || GeneralData.instance(host).isChildModeEnabled()
                            || !YouTubeServiceManager.instance().getSignInService().isSigned())return;
                    button.setEnabled(false);
                    com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
                    requests.add((subscribed?api.unsubscribeObserve(target.channelId):api.subscribeObserve(target.channelId))
                            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                            .subscribe(ignore->{},error->{
                                if(current(target)){button.setEnabled(true);notice("Couldn’t update subscription");}
                            },()->{
                                channelsRevision=-1;
                                if(current(target))bindFollow(button,target,!subscribed);
                            }));
                });
            });
        }
        private void retry(TextView status,Video target){
            status.setText(R.string.yt_cast_retry_details);
            status.setOnClickListener(v->{if(current(target))bind(target);});
            PhoneMotion.responsive(status);
        }
        private void details(MediaItemMetadata data,WatchInfo info){
            if(!TextUtils.isEmpty(data.getDescription())){
                LinearLayout panel=transparentRow();
                panel.setOrientation(VERTICAL);
                panel.setVisibility(GONE);
                TextView expand=label(host.getString(R.string.yt_cast_description_less),15,Color.WHITE);
                expand.setTypeface(Typeface.DEFAULT_BOLD);
                expand.setMinHeight(dp(48));
                info.description(v->{
                    if(panel.getParent()!=body)return;
                    boolean open=panel.getVisibility()!=VISIBLE;
                    panel.setVisibility(open?VISIBLE:GONE);
                    if(open)content.post(()->{if(panel.getParent()==body && panel.isShown())scrollToDetail(panel);});
                });
                expand.setOnClickListener(v->panel.setVisibility(GONE));
                PhoneMotion.responsive(expand);
                panel.addView(expand,-1,-2);
                TextView description=label(data.getDescription(),14,INK);
                description.setMaxLines(Integer.MAX_VALUE);
                description.setLineSpacing(0,1.12f);
                description.setPadding(dp(12),0,dp(12),dp(8));
                panel.addView(description,-1,-2);
                body.addView(panel,body.indexOfChild(queueBar),new LayoutParams(-1,-2));
            }
            discussionPreview(data);
            showRelated(data);
        }
        private void discussionPreview(MediaItemMetadata data){
            if(flag("hideChat"))return;
            discussionCard=transparentRow();
            discussionCard.setOrientation(VERTICAL);
            discussionCard.setBackground(pill(0xff242424,14));
            LayoutParams card=new LayoutParams(-1,-2);
            card.setMargins(dp(12),dp(8),dp(12),dp(12));
            body.addView(discussionCard,body.indexOfChild(queueBar),card);
            TextView comments=label("Comments",15,Color.WHITE);
            comments.setTypeface(Typeface.DEFAULT_BOLD);
            comments.setMinHeight(dp(48));
            discussionCard.addView(comments,-1,-2);
            if(TextUtils.isEmpty(data.getCommentsKey())){
                TextView unavailable=label("Comments unavailable for this video",14,INK);
                unavailable.setPadding(dp(10),0,dp(10),dp(14));
                discussionCard.addView(unavailable,-1,-2);
                return;
            }
            Video target=video;
            discussion=new CommentsController(host,data);
            previewComments(discussionCard,comments,target.videoId,data.getCommentsKey(),discussion,requests);
            discussionCard.setOnClickListener(v->{
                if(!current(target))return;
                if(threads==null){
                    threads=row();
                    threads.setOrientation(VERTICAL);
                    threads.setPadding(dp(12),0,dp(12),dp(20));
                    body.addView(threads,body.indexOfChild(discussionCard)+1,new LayoutParams(-1,-2));
                    new PhoneThreads(threads,discussion.inlineComments());
                }
                if(threads.getVisibility()==VISIBLE && discussionCard.isSelected()){
                    collapseDiscussion();
                    return;
                }
                returnScroll=content.getScrollY();
                threads.setVisibility(VISIBLE);
                setDiscussionExpanded(true);
                content.post(()->{
                    if(current(target) && discussionCard.isSelected())scrollToDetail(discussionCard);
                });
            });
            PhoneMotion.responsive(discussionCard);
        }
        private void scrollToDetail(View target){
            if(YourTubeMotion.enabled(content))content.smoothScrollTo(0,target.getTop());
            else content.scrollTo(0,target.getTop());
        }
        private boolean owns(Video item){
            if(item==video)return true;
            if(queueOnCastPage() && (queueItems.containsKey(item) || item==playingRow))return true;
            for(Video suggestion:related)if(item==suggestion)return true;
            return false;
        }
        private boolean currentAction(Video item){
            return current(video) && owns(item);
        }
        private void showRelated(MediaItemMetadata data){
            if(video==null || GeneralData.instance(host).isChildModeEnabled()
                    || PlayerTweaksData.instance(host).isSuggestionsDisabled())return;
            Set<String> seen=new HashSet<>();
            seen.add(video.videoId);
            BlockedChannelData blocked=BlockedChannelData.instance(host);
            List<MediaGroup> groups=data.getSuggestions();
            if(groups!=null)for(MediaGroup group:groups){
                if(group==null || (group.getType()!=MediaGroup.TYPE_SUGGESTIONS
                        && group.getType()!=MediaGroup.TYPE_RECOMMENDED))continue;
                List<MediaItem> items=group.getMediaItems();
                if(items==null)continue;
                for(MediaItem item:items)addRelated(item,seen,blocked);
            }
            if(related.isEmpty())addRelated(data.getNextVideo(),seen,blocked);
            if(related.isEmpty())return;
            body.addView(recommendations,-1,-2);
            appendRows.run();
        }
        private void addRelated(MediaItem item,Set<String> seen,BlockedChannelData blocked){
            // A compact Next card may lack the shelf's Shorts or blocked channel metadata.
            if(item==null || TextUtils.isEmpty(item.getVideoId())
                    || TextUtils.isEmpty(item.getTitle()) || !TextUtils.isEmpty(item.getPlaylistId())
                    || (item.getType()!=MediaItem.TYPE_VIDEO && item.getType()!=MediaItem.TYPE_MUSIC)
                    || !seen.add(item.getVideoId())
                    || item.isUpcoming() || item.isShorts() && options.player.isSkipShortsEnabled())return;
            Video next=Video.from(item);
            if(blocked.containsChannel(next.channelId,next.getAuthor()))return;
            related.add(next);
        }
        private void requestRows(){
            if(recommendations.getChildCount()>=related.size()
                    || body.getHeight()>content.getScrollY()+content.getHeight()+dp(200))return;
            content.removeCallbacks(appendRows);
            content.post(appendRows);
        }
        // Inflate only a few thumbnails ahead of the scroll position.
        private final Runnable appendRows=()->{
            int start=recommendations.getChildCount();
            for(int i=start;i<Math.min(start+5,related.size());i++){
                Video item=related.get(i);
                CompactVideoRow line=new CompactVideoRow();
                line.setTag(item.videoId);
                bindCompactRow(line,item,null,null);
                Runnable options=()->{if(currentAction(item))more(item);};
                ImageView more=icon(R.drawable.phone_card_more,"Options for "+item.title,options);
                more.setPadding(dp(15),dp(15),dp(15),dp(15));
                line.addView(more,dp(48),dp(48));
                PhoneMotion.responsive(line);
                line.setOnClickListener(v->{if(currentAction(item))NearbyLink.queueVideo("open",item);});
                line.setOnLongClickListener(v->{options.run();return true;});
                recommendations.addView(line,-1,-2);
            }
        };
        private void setDiscussionExpanded(boolean expanded){
            discussionCard.setSelected(expanded);
            // The preview is the first row of the full thread, not an additional comment.
            View last=discussionCard.getChildAt(discussionCard.getChildCount()-1);
            if(last!=null && last.getTag() instanceof String)last.setVisibility(expanded?GONE:VISIBLE);
        }
        private boolean collapseDiscussion(){
            if(threads==null || threads.getVisibility()!=VISIBLE)return false;
            updatePreview();
            threads.setVisibility(GONE);
            setDiscussionExpanded(false);
            content.scrollTo(0,returnScroll);
            return true;
        }
        @Override public void onBackPressed(){
            if(queueOnCastPage())expandQueue(false);
            else if(!collapseDiscussion())super.onBackPressed();
        }
    }

    @androidx.annotation.VisibleForTesting
    void updateControls(boolean remote, Video current, JSONObject state) {
        boolean watching=playback!=null && !remote;
        if(controlsState.bind(current, page, remote, compactTransport(), Playlist.instance().queueSize()>1,
                watching?watchMetadata(current):null, watching?PhoneThreads.hiddenRevision:0,
                watching && presenter.getController(PlayerUIController.class).canToggleAutoplay())){
            controls(remote,current);
        }
        if(remote && castTransport!=null){
            // The video can recur with identical metadata. Keep the bar and any in-flight drag.
            castTransport.render(state);
            seek.setMarks(options.markers && state.optLong("duration")>0
                    ?NearbyTimeline.from(state).marks:Collections.emptyList(),0);
        }else if(!remote && playback!=null && seek!=null){
            seek.setMarks(options.markers?playback.phoneMarks():Collections.emptyList(),
                    options.markers?playback.phoneMarksRevision():0);
            if(localChapters!=null){
                PlaybackView player=presenter.getPlayer();
                localChapters.setVisibility(player!=null && player.getDurationMs()>0 &&
                        !chapters(current).isEmpty()?VISIBLE:GONE);
            }
        }
    }

    private void controls(boolean remote,Video current) {
        autoplayButton=null;
        castTransport=null;
        if(remote && !remotePlayer){
            if(playback!=null)resetWatchScroll();
            PlaybackView local=presenter.getPlayer();
            presenter.onPauseClicked();
            if(local!=null && local.getPlayWhenReady())local.setPlayWhenReady(false);
        }
        boolean switching=remotePlayer!=remote;
        remotePlayer=remote;
        if(playback!=null){
            showNav(remote);
            if(switching && pages.current!=null && page==0 && query.isEmpty() && !videos.isEmpty())renderWindow();
            if(remote && fullScreen)fullScreen(false);
            header.setVisibility(remote?VISIBLE:GONE);
            spacer.setVisibility(remote?GONE:VISIBLE);
            if(remote && castSlot.getParent()!=standardHeader){
                if(castSlot.getParent()!=null)((ViewGroup)castSlot.getParent()).removeView(castSlot);
                standardHeader.addView(castSlot,standardHeader.getChildCount()-1,new LayoutParams(dp(48),dp(48)));
            }
        }
        clearPreview();
        like=dislike=null;
        subscription=null;
        compactToggle=null;
        boolean appearing=transport.getChildCount()==0;
        transport.removeAllViews();pause=null;
        castBar=null;
        if(!remote && playback==null){
            if(!compactTransport() || current==null)return;
            LinearLayout bar=row();
            TextView restorePlayer=new QueueTitleView(host,current.getTitle(),largeText?16:14);
            restorePlayer.setContentDescription("Open player: "+current.getTitle());
            restorePlayer.setOnClickListener(v->restoreLocalPlayer());
            PhoneMotion.responsive(restorePlayer);
            bar.addView(restorePlayer,new LayoutParams(0,dp(52),1));
            ImageView toggle=icon(R.drawable.yt_pause,"Pause",()->{
                PlaybackView active=presenter.getPlayer();
                if(active!=null)active.togglePlaybackFromUser();
            });
            compactToggle=toggle;
            bar.addView(toggle,dp(48),dp(48));
            action(bar,R.drawable.phone_mini_close,"Close player",()->{
                PlaybackView active=presenter.getPlayer();
                if(active!=null){active.setPlayWhenReady(false);active.finishReally();}
                transport.removeAllViews();
                controlsState.invalidate();
            });
            transport.addView(bar,-1,-2);
            return;
        }
        if(current==null){
            if(spacer!=null)spacer.clearControls();
            return;
        }
        if(remote){
            if(spacer!=null)spacer.clearControls();
            title=new QueueTitleView(host,current.getTitle(),largeText?16:14);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setMaxLines(1);
        }else watchDetails(current);
        CastTransport bound=remote?new CastTransport():null;
        castTransport=bound;
        pause=icon(R.drawable.yt_pause,"Pause",()->{
            if(remote)bound.toggle();
            else playback.phoneAction(1);
        });
        time=label("",12,remote?INK:Color.WHITE);
        localChapters=null;
        elapsedLabel=null;
        TimelineSeek timeline=new TimelineSeek(host,dp(2));
        seek=timeline;
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            private boolean dragging;
            private JSONObject dragStart;
            private PlaybackView dragPlayer;
            private Video dragVideo;
            private int beforeDrag;
            public void onStartTrackingTouch(SeekBar s){
                dragging=true;
                beforeDrag=s.getProgress();
                dragStart=remote?bound.rendered:null;
                dragPlayer=remote?null:presenter.getPlayer();
                dragVideo=dragPlayer!=null?dragPlayer.getVideo():null;
            }
            public void onProgressChanged(SeekBar s,int p,boolean user){
                if(user && !dragging && !timeline.touching)commit(s);
            }
            public void onStopTrackingTouch(SeekBar s){
                if(dragging && timeline.cancelled)s.setProgress(beforeDrag);
                if(dragging && !timeline.cancelled && (remote || dragPlayer!=null && dragPlayer==presenter.getPlayer()
                        && dragVideo==dragPlayer.getVideo()))commit(s);
                dragging=false;
                dragStart=null;
                dragPlayer=null;
                dragVideo=null;
            }
            private void commit(SeekBar s){
                if(s!=seek || remote!=NearbyLink.casting())return;
                if(remote){
                    JSONObject current=NearbyLink.state();
                    if(dragStart!=null && !NearbyQueue.sameOccurrence(dragStart,current))return;
                    long duration=current.optLong("duration");
                    if(duration>0)bound.send("seek",duration*s.getProgress()/10000);
                }
                else if(presenter.getPlayer()!=null && presenter.getPlayer().getDurationMs()>0) presenter.getPlayer().setPositionMs(presenter.getPlayer().getDurationMs()*s.getProgress()/10000);
            }
        });
        String marker=read("marker","Red");
        if(marker.equals("Custom")){
            byte[] data=android.util.Base64.decode(read("markerImage",""),android.util.Base64.DEFAULT);
            Bitmap thumb=BitmapFactory.decodeByteArray(data,0,data.length);
            if(thumb!=null)seek.setThumb(new android.graphics.drawable.BitmapDrawable(getResources(),Bitmap.createScaledBitmap(thumb,dp(22),dp(22),true)));
        }else if(marker.equals("YourTube")){
            android.graphics.drawable.Drawable icon=host.getPackageManager().getApplicationIcon(host.getApplicationInfo()).mutate();
            Bitmap bmp=Bitmap.createBitmap(dp(22),dp(22),Bitmap.Config.ARGB_8888);icon.setBounds(0,0,bmp.getWidth(),bmp.getHeight());icon.draw(new Canvas(bmp));
            seek.setThumb(new android.graphics.drawable.BitmapDrawable(getResources(),bmp));
        } else seek.setThumbTintList(android.content.res.ColorStateList.valueOf(marker.equals("White")?-1:PhoneTimeline.RED));
        if(remote){
            ImageView thumb=new ImageView(host);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumbnail(thumb,"https://i.ytimg.com/vi/"+current.videoId+"/mqdefault.jpg");
            SponsorBadge.bind(thumb,current.videoId,current.channelId);
            ImageView next=icon(R.drawable.yt_next,"Next",()->bound.send("next",0));
            castBar=new PhoneCastBar(host,dock,thumb,title,time,pause,next,
                    ()->expandQueue(!expanded),()->castNowPlaying(current));
            castBar.queue(castCount,expanded);
            transport.addView(castBar,-1,-2);
            transport.addView(seek,-1,dp(flag("compactPlayer")?22:28));
        }else watchControls(current);
        if(appearing)YourTubeMotion.enter(transport,dp(10));
    }
    private final Runnable tick=new Runnable() {
        public void run() {
            if(!isAttachedToWindow()) return;
            postDelayed(this,500);
            // A cast can be accepted after the phone locks or the app goes into the background.
            PlaybackView local=presenter.getPlayer();
            if(local instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)
                ((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)local).syncPhoneMedia();
            if(getWindowVisibility()!=VISIBLE || !isShown() && !inPip)return;
            watchTick(local);
            if(waitingForNetwork && hasWindowFocus() && SystemClock.elapsedRealtime()>=checkConnectionAt){
                checkConnectionAt=SystemClock.elapsedRealtime()+2000;
                if(!PhoneOffline.disconnected(host))retryFeed();
            }
            if(page==1 && pages.current!=null && pages.current.subscriptionRevision!=subscriptionRevision() && owner.equals(sessionOwner())){
                display(pages.current);
            }
            if(header.isShown())updateIcon.setVisibility(RepoUpdates.available(host).isEmpty()?GONE:VISIBLE);
            if(page==PhoneTabs.DOWNLOADS){
                // A metadata repair can finish while an earlier list read is in flight.
                // Let that read finish, then take the newest revision on the next tick.
                if(downloadsRevision!=PhoneDownloads.revision && (loading==null || loading.isDisposed()))downloadPage();
                for(Map.Entry<Video,DownloadOverlay> entry:transfers.entrySet())
                    entry.getValue().update(PhoneDownloads.status(entry.getKey()));
                bindDownloadStatus();
            }
            refreshFiltersIfChanged();
            boolean remote=NearbyLink.casting();
            Object session=remote?NearbyLink.castSession():null;
            if(!remote || session!=handoffSession){
                handoffSession=session;
                returningFromCast=castFallback=false;
            }
            if(remote && playback!=null && !castFallback && !inPip && lockPanel==null){
                // Never expose the player's compact recommendations as a second Home.
                // Wait for a foreground player, and leave the browser's scroll position intact.
                if(returningFromCast || !hasWindowFocus() || getWindowVisibility()!=VISIBLE)return;
                if(playback.returnToBrowserForCast()){
                    returningFromCast=true;
                    return;
                }
                castFallback=true;
            }
            updateCastButton(cast,remote);
            if(toolbarCast!=null)updateCastButton(toolbarCast,remote);
            JSONObject state=NearbyLink.state();
            JSONObject item=state.optJSONObject("current");
            Video current;
            if(remote)current=item==null?null:unpack(item);
            else current=local!=null && local.getVideo()!=null?local.getVideo():presenter.getVideo();
            if(playback!=null && !remote){
                // Profile can change autoplay while this singleInstance player is minimized.
                // Update the switch without rebuilding controls or interrupting a seek.
                if(autoplayButton!=null){
                    syncingAutoplay=true;
                    try{autoplayButton.setChecked(options.player.getPlaybackMode()==PlayerConstants.PLAYBACK_MODE_ALL);}
                    finally{syncingAutoplay=false;}
                }
            }
            if(playback!=null && !remote && speedButton!=null){
                float rate=playbackSpeed();
                if(rate!=displayedSpeed){
                    displayedSpeed=rate;
                    speedButton.setText(host.getString(R.string.yt_playback_rate,Float.toString(rate)));
                    speedButton.setContentDescription("Playback speed "+rate);
                }
            }
            queueCurrent=(remote || playback!=null) && current!=null && !TextUtils.isEmpty(current.videoId)?current:null;
            PhonePlaybackState.Queue next=queueState(remote?state:null);
            if(!next.matches(renderedQueue))renderQueue(next);
            else if(remote && refreshPlayingRow!=null && queueCurrent!=null && playingRow!=null &&
                    (queueCurrent.isAuthorVerified!=playingRow.isAuthorVerified ||
                    !TextUtils.isEmpty(queueCurrent.author) && !Objects.equals(playingRow.author,queueCurrent.author) ||
                    !TextUtils.isEmpty(queueCurrent.channelId) && !Objects.equals(playingRow.channelId,queueCurrent.channelId))){
                refreshPlayingRow.run();
            }
            if(mini!=null){
                if(!remote && local instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment && !flag("hideMini"))
                    mini.sync((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)local,current,getPaddingTop()+dp(52),miniBottomInset(),options.markers);
                else mini.hide();
            }
            updateControls(remote,current,state);
            if(castPage!=null)castPage.refresh(state);
            PlaybackView player=presenter.getPlayer();
            if(compactToggle!=null && player!=null){
                String action=playbackAction(player.getPlayWhenReady());
                if(!action.contentEquals(compactToggle.getContentDescription())){
                    compactToggle.setImageResource(player.getPlayWhenReady()?R.drawable.yt_pause:R.drawable.yt_play);
                    compactToggle.setContentDescription(action);
                }
            }
            visibleDetails();
            if(bars!=null){
                boolean moving=remote?NearbyLink.displayedPlaying(state) && !state.optBoolean("buffering")
                        && state.optBoolean("moving",true):player!=null && player.isPlaying();
                if(moving!=bars.isActivated()){bars.setActivated(moving);bars.invalidate();}
            }
            if(pause==null || !remote && player==null) return;
            boolean playing=remote?castTransport!=null && castTransport.playing:player.getPlayWhenReady();
            long pos=Math.max(0,remote?state.optLong("position"):player.getPositionMs());
            long total=Math.max(0,remote?state.optLong("duration"):player.getDurationMs());
            if(!remote)showPlayPause(playing);
            if(!remote && spacer!=null){
                spacer.playing(playing);
                if(subscription!=null){
                    boolean subscribed=player.getButtonState(R.id.action_subscribe)==1;
                    if(subscription.isSelected()!=subscribed)followStyle(subscription,subscribed);
                }
                if(like!=null){
                    updateRating(like,player.getButtonState(R.id.action_thumbs_up)==1);
                    updateRating(dislike,player.getButtonState(R.id.action_thumbs_down)==1);
                }
                boolean cc=player.getButtonState(R.id.lb_control_closed_captioning)==1;
                if(captionsButton!=null && !Boolean.valueOf(cc).equals(captionsButton.getTag())){
                    captionsButton.setTag(cc);
                    captionsButton.setImageResource(cc?R.drawable.yt_cc_on:R.drawable.yt_cc);
                    captionsButton.setContentDescription(cc?"Closed captions on":"Closed captions off");
                }
            }
            com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController sb=
                    presenter.getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
            String label=remote || sb==null?"":sb.currentLabel(pos);
            if(elapsedSecond!=pos/1000 || durationSecond!=total/1000 || !label.equals(elapsedLabel)){
                elapsedSecond=pos/1000;
                durationSecond=total/1000;
                elapsedLabel=label;
                String clocks=getContext().getString(R.string.yt_ui_times,PlaybackTime.compact(pos),PlaybackTime.compact(total));
                String elapsed=getContext().getString(R.string.yt_ui_segment_times,clocks,label);
                if(!elapsed.contentEquals(time.getText()))time.setText(elapsed);
            }
            if(remote && !seek.isPressed())seek.setEnabled(total>0);
            if(!seek.isPressed()){
                int progress=total==0?0:(int)(10000*pos/total);
                int step=progress-seek.getProgress();
                if(android.os.Build.VERSION.SDK_INT>=24 && playing && step>0 && step<200 && YourTubeMotion.enabled(seek))
                    seek.setProgress(progress,true);
                else seek.setProgress(progress);
            }
        }
    };
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)castFallback=false;
        if(locked(host))rememberLockedPlayer();
        else if(focused)lockedPlayer=null;
        if(focused){
            if(transition!=null)transition.reset();
            if(fullScreen && !inPip)immersive();
            PhoneNotice.foreground(host);
            readCardOptions();
            String request=host instanceof BrowseActivity?((BrowseActivity)host).takeCastRequest():null;
            if(checkLock())return;
            PhoneCastService.attach(host);
            if(mini!=null){removeCallbacks(tick);post(tick);}
            if(options!=null && ownerChanged())display(pages.visit(navigation.page(0),""));
            else if(historyPage() && pages.current!=null && pages.current.searched && (loading==null || loading.isDisposed())){
                renderHistory();
                historyFooter(pages.current);
                if(pages.current.shouldRefreshHistory(false))refreshRecentHistory(pages.current);
            }
            if(navigation!=null && !navigation.save().equals(new PhoneTabs(read("tabs","")).save())){
                navigation=new PhoneTabs(read("tabs",""));
                tabs();
            }
            if(PhoneCastService.currentRequest(request)){
                JSONObject item=NearbyLink.state().optJSONObject("current");
                if(item!=null && !item.optString("id").isEmpty())castNowPlaying(unpack(item));
            }
        }
    }
    @Override protected void onDetachedFromWindow() {
        closeWatchTime();
        if(commenter!=null)commenter.dismiss();
        clearPreview();
        if(chatReceiver!=null){
            chatReceiver.setCallback(null);
            ChatController live=presenter.getController(ChatController.class);
            if(live!=null)live.detachChat(chatReceiver);
            chatReceiver=null;
        }
        if(settingsPages!=null)settingsPages.dismiss();
        if(remoteCard!=null)remoteCard.dismiss();
        if(castPage!=null)castPage.dismiss();
        queueRequests.clear();detailsRequests.clear();
        if(transition!=null)transition.reset();
        com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().removeAccountListener(accountListener);
        hideChannels();
        removeCallbacks(updateArtwork);artworkScheduled=false;
        removeCallbacks(checkFeedEnd);removeCallbacks(earlierRows);removeCallbacks(moreCards);removeCallbacks(tick);if(playlists!=null)playlists.dispose();branding.dispose();if(loading!=null) loading.dispose();super.onDetachedFromWindow();
    }
}
