package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import static com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.FOCUS_FILL;
import static com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.PRESS_FILL;
import static com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.FOCUSED_PRESS_FILL;
import com.liskovsoft.smartyoutubetv2.common.utils.MenuScrollView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.RemoteController;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.*;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;

/** Uses the existing section order, data source, playback and menu actions. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class YourTubeSurface extends LinearLayout {
    interface Sidebar { List<BrowseSection> items(); }
    static final int WHITE = 0xfff9f9fb, MUTED = 0xffb4b6bf, RED = 0xffff0033, PANEL = 0xff202228;
    final BrowseActivity host;
    final BrowsePresenter presenter;
    final Sidebar sidebar;
    final ViewGroup content;
    final ViewGroup original;
    final int oldFocus, oldAccessibility;
    float scale;
    final LinkedHashMap<String, Video> source = new LinkedHashMap<>();
    final ArrayList<Video> cards = new ArrayList<>();
    private final LibraryFeed library=new LibraryFeed();
    private int sectionId=Integer.MIN_VALUE;
    private Video selectedLibrary;
    private final Map<Integer,String> libraryPositions=new HashMap<>();
    private String libraryOwner;
    private boolean remembersLibrary() {
        GeneralData prefs=GeneralData.instance(host);
        return presenter.isSubscriptionsSection() && prefs.isRememberSubscriptionsPositionEnabled() ||
                presenter.isPinnedSection() && prefs.isRememberPinnedPositionEnabled();
    }
    private int restoredLibraryIndex() {
        if (!remembersLibrary() || !options.prefs.castScope().equals(libraryOwner)) return -1;
        String id=libraryPositions.get(sectionId);
        // GeneralData is shared unless separate profiles are enabled. Never use an
        // unowned saved item, or add a saved card to the freshly loaded feed.
        if (id==null && options.prefs.isMultiProfilesEnabled() && libraryOwner.equals(options.prefs.activeScope())) {
            Video saved=GeneralData.instance(host).getSelectedItem(sectionId);
            if (saved!=null && !saved.isCollectionCard()) id=saved.videoId;
        }
        if (!TextUtils.isEmpty(id)) for (int i=0;i<cards.size();i++) {
            Video item=cards.get(i);
            if (id.equals(item.videoId) && !item.isCollectionCard()) return i;
        }
        return -1;
    }
    private boolean libraryPage() {
        return !settings && presenter.getCurrentSection()!=null && !presenter.isHomeSection() && !presenter.isSettingsSection();
    }
    private final Set<String> visibleIds = new HashSet<>();
    final FeedOptions options;
    final LivingRoom tools;
    private ProgressBar timeline;
    private final List<VideoGroup> groups=new ArrayList<>();
    private final HomeDismissals dismissals=new HomeDismissals();
    private int fillBudget, requestedAt;
    private void clearPages() {
        groups.clear();
        dismissals.clear();
        fillBudget=3;
        requestedAt=-1;
    }
    private boolean requestPage(VideoGroup preferred) {
        if (paused || grid==null) return false;
        if (libraryPage()) {
            int i=grid.getSelectedItemPosition();
            if (i<0 || i>=cards.size() || presenter.isPlaybackQueueSection()) return false;
            presenter.onScrollEnd(cards.get(i));
            return true;
        }
        if (!presenter.isHomeSection()) return false;
        if (preferred!=null && groups.contains(preferred) && presenter.loadHomePage(preferred)) return true;
        for (VideoGroup item:groups) if (item!=preferred && presenter.loadHomePage(item)) return true;
        return false;
    }
    private void retryEmpty() {
        if (source.isEmpty() && groups.isEmpty()) {presenter.refresh(false);return;}
        GridView target=grid;
        String[] actions=hasNextPage()?new String[]{"Load more videos","Refresh Home","Change filters"}:
                new String[]{"Refresh Home","Change filters"};
        new com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.Builder(host)
            .setTitle("No matching videos")
            .setItems(actions,(dialog,index)->{
                if (paused || changingSection || target!=grid || !presenter.isHomeSection() || !cards.isEmpty()) return;
                if ("Change filters".equals(actions[index])) navigate(MediaGroup.TYPE_SETTINGS);
                else if ("Refresh Home".equals(actions[index])) presenter.refresh(false);
                else if (!requestPage(null)) Toast.makeText(host,"No more pages available",Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Close",null).show();
    }
    private boolean hasNextPage() {
        for (VideoGroup group:groups) if (presenter.canLoadHomePage(group)) return true;
        return false;
    }
    private boolean waitingForHome, redrawPending, revealing, changingSection;
    private void stageFeed() {
        if (body==null || settings) return;
        revealing=false;
        body.animate().cancel();
        body.setVisibility(INVISIBLE);
        updateRefreshEdges();
        body.setAlpha(0f);
        if (queue!=null) queue.setVisibility(GONE);
        casting=false;
        removeCallbacks(tick);
    }
    private void revealFeed() {
        if (body==null || settings || changingSection || waitingForHome || body.getVisibility()==VISIBLE) return;
        // Measure the complete layout, including any background player, before
        // the first frame. No queue-only frame and no second shift of the grid.
        revealing=true;
        body.setVisibility(VISIBLE);
        updateCast();
        revealing=false;
        body.animate().cancel();
        if (YourTubeMotion.enabled(body)) {
            body.setAlpha(0f);
            body.animate().alpha(1f).setDuration(200).setInterpolator(YourTubeMotion.SETTLE).start();
        } else body.setAlpha(1f);
    }
    private ErrorFragmentData homeError;
    private View offline;

    void ensureSection() {
        if (presenter.getCurrentSection()!=null && presenter.isPlaybackQueueSection()) {
            removeCallbacks(queueReveal);
            post(queueReveal);
            return;
        }
        if (getVisibility()==VISIBLE || presenter.getCurrentSection()==null || presenter.isSettingsSection() ||
                !AccountsData.instance(host).isPasswordAccepted()) return;
        updateEmptySection();
    }
    private void updateEmptySection() {
        waitingForHome=true;
        build(false);
        makeGrid();
        filter();
        updateCast();
    }
    void homeLoadFinished(ErrorFragmentData error) {
        if (error!=null) ensureSection();
        if (grid==null || settings) return;
        if (!waitingForHome && error==null) return;
        waitingForHome=false;
        if (error!=null) homeError=error;
        if (libraryPage()?cards.isEmpty() && !redrawPending:source.isEmpty()) {
            updateEmptyAction();
            first=empty;
            empty.setVisibility(VISIBLE);
            revealFeed();
            if (currentNav.hasFocus() && !previewSection) empty.requestFocus();
        }
    }
    private void updateEmptyAction() {
        boolean disconnected=!waitingForHome && source.isEmpty() && cards.isEmpty() &&
                homeError instanceof com.liskovsoft.smartyoutubetv2.common.app.models.errors.CategoryEmptyError &&
                ((com.liskovsoft.smartyoutubetv2.common.app.models.errors.CategoryEmptyError)homeError).isNetworkFailure();
        offline.setVisibility(disconnected ? VISIBLE : GONE);
        if (disconnected) {
            empty.setText(R.string.yt_offline_retry);
            empty.setOnClickListener(v -> presenter.refresh(false));
            return;
        }
        if (waitingForHome && source.isEmpty()) {
            empty.setText(getContext().getString(R.string.yt_ui_loading));
            empty.setOnClickListener(v -> presenter.refresh(false));
        } else if (source.isEmpty() && homeError!=null && !TextUtils.isEmpty(homeError.getActionText()) &&
                authorisedSettings()) {
            ErrorFragmentData error=homeError;
            empty.setText(error.getActionText());
            empty.setOnClickListener(v -> {if (authorisedSettings()) error.onAction();});
        } else if (libraryPage()) {
            empty.setText(presenter.isPlaybackQueueSection()?"Queue empty":"No items · Retry");
            empty.setOnClickListener(v->presenter.refresh(false));
        } else {
            empty.setText(source.isEmpty() && groups.isEmpty() ? "No videos received. Select to retry" :
                    hasNextPage() ? "No matches. Load more or change filters" : getContext().getString(R.string.yt_ui_no_matches));
            empty.setOnClickListener(v -> retryEmpty());
        }
    }
    private final Runnable redraw = ()->{redrawPending=false;filter();};
    private void scheduleHomeRedraw(boolean append) {
        int delay = HomeLayoutPolicy.appendDelay(append, grid.getNumColumns(),
                grid.getLastVisiblePosition(), cards.size());
        // Additional shelves arrive continuously. Coalesce only offscreen additions.
        // A sync or a user approaching the end must never wait behind that batch.
        if (redrawPending) {
            if (!offscreenBatch || delay > 90) return;
            removeCallbacks(redraw);
        }
        redrawPending=true;
        offscreenBatch=delay>90;
        postDelayed(redraw,delay);
    }
    private boolean offscreenBatch;
    private final Runnable tick = this::updateCast;
    private boolean settings, paused, casting, backDown;
    private String selectedId;
    private ImageView nowImage;
    private TextView nowTitle, queueButton, upcomingHeading;
    private ScrollView previews;
    private final LinearLayout[] previewRows=new LinearLayout[3];
    private final ImageView[] previewImages=new ImageView[3];
    private final TextView[] previewTitles=new TextView[3];
    private LinearLayout body, queue, rail, main;
    private int panelMode;
    private boolean railHidden, openAccounts, previewSection;
    void previewFromLibrary(boolean preview) { previewSection=preview; }
    final java.util.Map<String,String> homeChannels=new java.util.LinkedHashMap<>();
    private View lastContent;
    interface HeaderMode { void pin(boolean pinned); }
    private final HeaderMode headerMode;
    private TextView currentNav, empty, position;
    private ImageButton play,next;
    private CastIcon castLabel;
    private ImageView voiceButton;
    private TextClock clock,date;

    void updateClockFormat() {
        if (clock == null) return;
        String format = GeneralData.instance(host).is24HourLocaleEnabled() ? "HH:mm" : "h:mm a";
        clock.setFormat12Hour(format);
        clock.setFormat24Hour(format);
        if (date!=null) date.setVisibility(options.showDate?VISIBLE:GONE);
    }

    private GridView grid;
    private View first;
    private int lastSelection;
    private SettingsPanel panel;
    private SettingsGroup settingsGroup;
    private final SettingsAccess access=new SettingsAccess();
    private final AppPrefs.ProfileChangeListener changedProfile = this::profileChanged;
    private void profileChanged() {
        if (android.os.Looper.myLooper()!=android.os.Looper.getMainLooper()) {
            post(this::profileChanged);
            return;
        }
        if (host.surface!=this) return;
        reset();
        options.read();
        headerMode.pin(options.pinSidebar);
        restoreSection();
    }
    private void restoreSection() {
        post(() -> {
            // The account listener normally selects the new section first. Never revive a
            // previous account’s Home while the new account is on its password screen.
            if (host.surface!=this || paused || getVisibility()==VISIBLE ||
                    !AccountsData.instance(host).isPasswordAccepted() ||
                    presenter.getCurrentSection()==null) return;
            for (BrowseSection item:sidebar.items()) {
                if (item.getId()==presenter.getCurrentSection().getId()) {
                    presenter.refresh(false);
                    break;
                }
            }
        });
    }

    void editHomeChannel(Video video) {
        if (paused || settings || !presenter.isHomeSection()) return;
        // A Home edit must never unlock the whole Settings panel.
        long visit=access.invalidate();
        Object owner=MediaServiceManager.instance().getSelectedAccount();
        String record=GeneralData.instance(host).getSettingsPassword();
        FeedOptions.Access valid=()->access.sameVisit(visit,record,GeneralData.instance(host).getSettingsPassword(),
                owner,MediaServiceManager.instance().getSelectedAccount()) &&
                !paused && !settings && getVisibility()==VISIBLE && presenter.isHomeSection() &&
                !host.isFinishing() && !host.isDestroyed() && AccountsData.instance(host).isPasswordAccepted() &&
                !GeneralData.instance(host).isChildModeEnabled();
        if (!valid.allowed()) return;
        com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment.requestUnlock(host,()->{
            if (valid.allowed()) options.editChannel(host,video,valid,this::filter);
        });
    }

    boolean authorisedSettings() {
        if (!AccountsData.instance(host).isPasswordAccepted()) return false;
        String record = GeneralData.instance(host).getSettingsPassword();
        return access.allowed(record,MediaServiceManager.instance().getSelectedAccount(),
                !paused && settings && getVisibility()==VISIBLE && presenter.isSettingsSection());
    }

    YourTubeSurface(BrowseActivity activity, BrowsePresenter browse, Sidebar items, HeaderMode mode) {
        super(activity);
        host = activity;
        host.surface = this;
        AppPrefs.instance(host).addListener(changedProfile);
        presenter = browse;
        sidebar = items;
        headerMode = mode;
        options = new FeedOptions(host);
        headerMode.pin(options.pinSidebar);
        tools = new LivingRoom(this);
        scale = options.factor(host);
        content = host.findViewById(android.R.id.content);
        original = (ViewGroup) content.getChildAt(0);
        // Leanback still delivers section data, but never paints a second navigation UI.
        original.setAlpha(0f);
        oldFocus = original.getDescendantFocusability();
        oldAccessibility = original.getImportantForAccessibility();
        setVisibility(GONE);
        setBackgroundColor(0xff0b0c10);
        setClickable(true);
        content.addView(this, MATCH_PARENT, MATCH_PARENT);
    }

    int px(int n) { return Math.round(scale * n); }
    GradientDrawable box(int color, int radius, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(radius));
        if (border != 0) d.setStroke(px(options.highContrast ? 5 : 3), border);
        return d;
    }
    void filledFocus(View item, int normal) {
        StateListDrawable fill = new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_focused},box(FOCUSED_PRESS_FILL,11,0));
        fill.addState(new int[]{android.R.attr.state_pressed},box(PRESS_FILL,11,0));
        fill.addState(new int[]{android.R.attr.state_focused},box(FOCUS_FILL,11,0));
        fill.addState(new int[]{},box(normal,11,0));
        item.setBackground(fill);
    }

    void focusStyle(View v, int normal) {
        if (v.getStateListAnimator()==null) YourTubeMotion.responsive(v,false);
        filledFocus(v,normal);
        v.setFocusable(true);
    }
    TextView label(CharSequence text, int size, int colour, boolean bold) {
        TextView v = new TextView(host);
        v.setText(text);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size)*options.font());
        v.setTextColor(options.highContrast && colour==MUTED ? Color.WHITE : colour);
        v.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    TextView button(String text, Runnable action) {
        TextView v = label(text, 18, WHITE, true);
        v.setPadding(px(14),0,px(14),0);
        focusStyle(v, PANEL);
        v.setOnClickListener(x -> action.run());
        return v;
    }
    LinearLayout line(boolean vertical) {
        LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(vertical ? VERTICAL : HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    ImageView image(int radius) {
        ImageView view = new ImageView(host);
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        view.setBackground(box(PANEL, radius, 0));
        view.setClipToOutline(true);
        return view;
    }
    // A cast panel rebinds the same views every 1.5 seconds, even when the image failed.
    static final class ArtworkAttempt {
        String url,fallback;
        int width,attempts;
        long retryAt;
        boolean shouldLoad(String next,String original,int tileWidth,boolean displayed,long now){
            if(attempts>0 && width==tileWidth && TextUtils.equals(url,next) && TextUtils.equals(fallback,original)){
                if(displayed || attempts>=3 || now<retryAt)return false;
            }else{
                url=next;
                fallback=original;
                width=tileWidth;
                attempts=0;
            }
            retryAt=now+(attempts==0?5000:15000);
            attempts++;
            return true;
        }
    }
    private final Map<ImageView,ArtworkAttempt> artworkUrls=new WeakHashMap<>();
    private void load(ImageView image, String url, String fallback, String preview, int tileWidth) {
        if (host.isFinishing() || host.isDestroyed()) return;
        ArtworkAttempt attempt=artworkUrls.get(image);
        if(attempt==null){attempt=new ArtworkAttempt();artworkUrls.put(image,attempt);}
        if(!attempt.shouldLoad(url,fallback,tileWidth,image.getDrawable()!=null,android.os.SystemClock.elapsedRealtime()))return;
        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request=
                CardArtwork.request(Glide.with(host),image,url,fallback,preview,165);
        // GridView can hand us an image still measured for the previous column width.
        if(tileWidth>0)request.override(tileWidth,Math.max(1,tileWidth*9/16));
        CardArtwork.timed(request,"card").into(image);
    }
    void reset() {
        leave();
        selectedId = null;
        openAccounts=false;
        homeChannels.clear();
        libraryPositions.clear();
        previewSection=false;
        lastSelection = 0;
        forgetFeed();
    }
    private void forgetFeed() {
        library.clear();
        selectedLibrary=null;
        source.clear();
        cards.clear();
        visibleIds.clear();
        clearPages();
    }
    private void releasePages() {
        // Keep a single DeArrow comparison when leaving Home, including for other sections.
        Video example=null;
        for (Video candidate:source.values()) {
            if (candidate.deArrowTitle!=null || candidate.altCardImageUrl!=null) {
                example=candidate;
                break;
            }
        }
        forgetFeed();
        if (example!=null) source.put(example.videoId,example);
    }
    void leave() { leave(false); }
    private void leave(boolean keepFeed) {
        stopWarmup();
        metadata.evictAll();
        cancelReload();
        removeCallbacks(refreshEdges);
        refreshTop=null;refreshEnd=null;searchTarget=null;
        changingSection=false;
        access.invalidate();
        if (panel!=null) panel.pages.dispose();
        settingsGroup=null;
        if (!keepFeed) homeError=null;
        removeCallbacks(redraw);
        redrawPending=false;
        removeCallbacks(tick);
        if (getVisibility() != VISIBLE) return;
        artworkUrls.clear();
        setVisibility(GONE);
        original.setDescendantFocusability(oldFocus);
        original.setImportantForAccessibility(oldAccessibility);
        removeAllViews();
        if (!keepFeed && grid!=null) releasePages();
        grid = null;
        lastContent=null;
        rail = main = null;
        queue = body = null;
        currentNav = empty = null;
        castLabel = null;
        voiceButton = null;
        nowImage = null;
        nowTitle = queueButton = position = upcomingHeading = null;
        play=next=null;
        timeline = null;
        previews = null;
        Arrays.fill(previewRows,null);
        Arrays.fill(previewImages,null);
        Arrays.fill(previewTitles,null);
        panel = null;
        first = null;
    }
    void dispose() {
        AppPrefs.instance(host).removeListener(changedProfile);
        reset();
        content.removeView(this);
        host.surface = null;
    }
    void pause() {
        stopWarmup();
        cancelReload();
        paused = true;
        if(rail!=null && main!=null)finishSidebarSlide();
        updateRefreshEdges();
        backDown=false;
        removeCallbacks(redraw);
        redrawPending=false;
        access.invalidate();
        if (settings && settingsGroup!=null && !authorisedSettings()) lock();
        removeCallbacks(tick);
    }
    private boolean showSearchButton() {
        return !GeneralData.instance(host).isChildModeEnabled() &&
                MainUIData.instance(host).isTopButtonEnabled(MainUIData.TOP_BUTTON_SEARCH);
    }
    private boolean showVoiceButton() {
        return options.voice && showSearchButton() && host.canSpeak();
    }
    void resume() {
        paused = false;
        if (getVisibility()!=VISIBLE) {
            restoreSection();
            return;
        }
        if (!AccountsData.instance(host).isPasswordAccepted()) {
            reset();
            presenter.updateSections();
            return;
        }
        int oldGridSize=options.gridSize, oldPanel=options.panel, oldText=options.text, oldMargin=options.margin;
        boolean oldContrast=options.highContrast, oldMotion=options.reduceMotion;
        options.read();
        updateClockFormat();
        applySidebar();
        if (!settings && (oldGridSize!=options.gridSize || oldPanel!=options.panel || oldText!=options.text || oldMargin!=options.margin ||
                (searchTarget!=null)!=showSearchButton() || (voiceButton!=null)!=showVoiceButton() ||
                oldContrast!=options.highContrast || oldMotion!=options.reduceMotion ||
                scale!=options.factor(host))) {
            build(false,true);
            makeGrid();
        }
        if (settings) {
            if (!authorisedSettings()) lock();
            else if (panel==null) openSettings();
            else panel.refresh();
        }
        else {
            filter();
            updateCast();
        }
    }
    @Override public void requestChildFocus(View child,View focused) {
        super.requestChildFocus(child,focused);
        if (child==main && main!=null) previewSection=false;
        if (rail!=null && main!=null && (child==rail || child==main))
            slideSidebar(child==main && !options.pinSidebar);
    }
    void applySidebar() {
        headerMode.pin(options.pinSidebar);
        if (rail!=null && main!=null) slideSidebar(!options.pinSidebar && !rail.hasFocus());
    }
    private void finishSidebarSlide() {
        rail.animate().cancel();
        main.animate().cancel();
        rail.setTranslationX(0f);
        main.setTranslationX(0f);
    }
    private void slideSidebar(boolean hide) {
        // Offsetting the end margin keeps grid and queue widths fixed throughout a temporary slide.
        LayoutParams contentParams=(LayoutParams)main.getLayoutParams();
        int end=hide || options.pinSidebar ? 0 : -rail.getLayoutParams().width;
        if (contentParams.getMarginEnd()!=end) {
            contentParams.setMarginEnd(end);
            main.setLayoutParams(contentParams);
        }
        if (railHidden==hide) {
            // A pause or a motion preference change may interrupt a slide without
            // changing its destination. The layout already has the final margins.
            if ((rail.getTranslationX()!=0f || main.getTranslationX()!=0f) &&
                    (paused || !YourTubeMotion.enabled(this))) {
                finishSidebarSlide();
            }
            return;
        }
        railHidden=hide;
        LayoutParams lp=(LayoutParams)rail.getLayoutParams();
        int old=lp.getMarginStart();
        lp.setMarginStart(hide ? -lp.width : 0);
        rail.setLayoutParams(lp);
        // Reflow once. Translate only the rendered panes, including on quick reversals.
        float shift=(old-lp.getMarginStart())*(getLayoutDirection()==LAYOUT_DIRECTION_RTL ? -1 : 1);
        boolean animate=isLaidOut() && rail.isLaidOut() && !paused && YourTubeMotion.enabled(this);
        for (View pane:new View[]{rail,main}) {
            pane.animate().cancel();
            pane.setTranslationX(animate ? pane.getTranslationX()+shift : 0);
            if (animate) pane.animate().translationX(0)
                    .setDuration(210).setInterpolator(YourTubeMotion.SETTLE).start();
        }
    }
    boolean rtl() { return getLayoutDirection()==LAYOUT_DIRECTION_RTL; }
    int inwardKey() { return rtl()?KeyEvent.KEYCODE_DPAD_LEFT:KeyEvent.KEYCODE_DPAD_RIGHT; }
    private void showSidebar() {
        if (main!=null && main.hasFocus()) lastContent=main.findFocus();
        currentNav.requestFocus();
    }
    private boolean atSidebarEdge() {
        if (main==null || !main.hasFocus()) return false;
        if (grid!=null && grid.hasFocus())
            return HomeLayoutPolicy.firstColumn(grid.getSelectedItemPosition(),grid.getNumColumns());
        if (settings && panel!=null && panel.jump.hasFocus()) return false;
        if (settings || (empty!=null && empty.hasFocus())) return true;
        View focused=main.findFocus();
        return focused!=null && FocusFinder.getInstance().findNextFocus(main,focused,rtl()?FOCUS_RIGHT:FOCUS_LEFT)==null;
    }
    boolean consume(KeyEvent e) {
        if (getVisibility() != VISIBLE) return false;
        if (settings && panel!=null && e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0 &&
                !authorisedSettings()) {
            lock();
            return true;
        }
        if (!settings && (e.getKeyCode()==KeyEvent.KEYCODE_VOICE_ASSIST || e.getKeyCode()==KeyEvent.KEYCODE_SEARCH)) {
            if (!GeneralData.instance(host).isChildModeEnabled() && e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0) host.voiceSearch();
            return true;
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && backDown) { backDown = false; return true; }
            if (e.getAction() == KeyEvent.ACTION_DOWN && (backDown || !currentNav.isFocused() || settings)) {
                if (e.getRepeatCount() == 0) {
                    backDown = true;
                    if (settings && panel!=null && panel.clearSearch()) return true;
                    if (settings && panel!=null && panel.pages.opened() && !rail.hasFocus()) {
                        panel.pages.goBack();
                        return true;
                    }
                    if (!currentNav.isFocused()) showSidebar();
                    else {
                        int destination=MediaGroup.TYPE_SETTINGS;
                        for (BrowseSection item:sidebar.items()) {
                            if (item.getId()==MediaGroup.TYPE_HOME) {destination=MediaGroup.TYPE_HOME;break;}
                            if (destination==MediaGroup.TYPE_SETTINGS) destination=item.getId();
                        }
                        if (destination==MediaGroup.TYPE_SETTINGS) {backDown=false;return false;}
                        navigate(destination);
                    }
                }
                return true;
            }
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getKeyCode() == (rtl()?KeyEvent.KEYCODE_DPAD_RIGHT:KeyEvent.KEYCODE_DPAD_LEFT) &&
                atSidebarEdge()) {
            showSidebar();
            return true;
        }
        return false;
    }
    void navigate(int id) {
        previewSection=false;
        if (presenter.getCurrentSection() != null && presenter.getCurrentSection().getId() == id) {
            View returnTo=lastContent;
            lastContent=null;
            // Never re-arm Confirm after a detour through the sidebar, even if
            // the original confirmation row is still attached.
            if (panel!=null && panel.active() && panel.pages.confirmation()) {
                if (panel.preferredRow!=null) panel.preferredRow.requestFocus();
                return;
            }
            if (returnTo!=null && returnTo.isAttachedToWindow() && returnTo.isShown() && returnTo.requestFocus()) return;
            // Resuming on the sidebar rebuilds the rows. Restore by tag.
            if (panel!=null && panel.active() && returnTo!=null && returnTo.getTag()!=null) {
                View row=panel.rows.findViewWithTag(returnTo.getTag());
                if (row!=null && row.requestFocus()) return;
            }
            if (first != null) first.requestFocus();
            return;
        }
        // Keep the current header and navigation painted while Leanback resolves
        // the destination. The previous grid and its controls can no longer act.
        if (!settings && grid!=null) {
            changingSection=true;
            removeCallbacks(redraw);
            redrawPending=false;
            stageFeed();
        } else leave();
        presenter.selectSection(id);
        if (id==MediaGroup.TYPE_PLAYBACK_QUEUE) post(queueReveal);
    }
    private final Runnable queueReveal=this::showLocalQueue;
    private void showLocalQueue() {
        if (paused || !isAttachedToWindow() || presenter.getCurrentSection()==null ||
                !presenter.isPlaybackQueueSection() || !AccountsData.instance(host).isPasswordAccepted()) return;
        if (sectionId!=presenter.getCurrentSection().getId() || grid==null) {
            build(false);
            makeGrid();
        }
        changingSection=false;
        bindPlaylist();
    }
    private long boundOrder=Long.MIN_VALUE;
    private void bindPlaylist() {
        Playlist playlist=Playlist.instance();
        boundOrder=playlist.orderRevision();
        VideoGroup snapshot=VideoGroup.from(playlist.getAll(),presenter.getCurrentSection());
        snapshot.setAction(VideoGroup.ACTION_REPLACE);
        library.update(snapshot,false);
        waitingForHome=false;
        filter();
    }
    void update(SettingsGroup group) {
        if (!presenter.isSettingsSection() || group == null || group.isEmpty() ||
                !AccountsData.instance(host).isPasswordAccepted()) {
            leave();
            return;
        }
        build(true);
        settingsGroup=group;
        if (authorisedSettings()) openSettings();
        else lock();
    }
    private void lock() {
        if (panel!=null) panel.pages.dispose();
        lastContent=null;
        body.removeAllViews();
        panel=null;
        first=button("Unlock settings", () -> {
            final long challenge=access.invalidate();
            com.liskovsoft.smartyoutubetv2.tv.ui.browse.settings.SettingsGridFragment.requestUnlock(host, () -> {
                if (paused || settingsGroup==null || !presenter.isSettingsSection()) return;
                if (access.accept(challenge,GeneralData.instance(host).getSettingsPassword(),
                        MediaServiceManager.instance().getSelectedAccount())) openSettings();
            });
        });
        body.addView(first,WRAP_CONTENT,px(60));
        if (!paused && !previewSection) first.requestFocus();
    }
    private void openSettings() {
        if (!authorisedSettings() || settingsGroup==null) return;
        body.removeAllViews();
        panel=new SettingsPanel(this,settingsGroup.getItems(),body,"");
        first=panel.search;
        if (!previewSection) first.requestFocus();
        if (openAccounts) {
            openAccounts=false;
            panel.openAccounts();
        }
    }

    // Stay within the current authenticated settings visit. Recreate all scaled
    // views together so the rail, heading, search button and help follow the list.
    void reflowSettings(SettingsPanel previous) {
        if (previous!=panel || settingsGroup==null || !settings || !authorisedSettings()) return;
        boolean inList=previous.rows.hasFocus();
        previous.pages.dispose();
        removeAllViews();
        layoutSurface(true);
        panel=new SettingsPanel(this,settingsGroup.getItems(),body,previous.query);
        first=panel.search;
        View target=inList ? panel.rows.findViewWithTag(previous.selected) : null;
        if (target==null || !target.requestFocus()) first.requestFocus();
    }
    boolean homeEmpty() {
        return grid==null || sectionId!=MediaGroup.TYPE_HOME || source.isEmpty();
    }
    private boolean matchesHome(Video v,long now) {
        return !v.isUnplayable && options.accept(v,now);
    }
    void update(VideoGroup group) {
        if (group==null || presenter.getCurrentSection()==null || presenter.isSettingsSection()) return;
        if (group.getSection()!=null && group.getSection().getId()!=presenter.getCurrentSection().getId()) return;
        if (sectionId!=presenter.getCurrentSection().getId()) {
            leave(); forgetFeed(); lastSelection=0; selectedId=null;
        }
        if (!presenter.isHomeSection()) {
            if (!AccountsData.instance(host).isPasswordAccepted()) { reset();return; }
            if (grid==null) { build(false); makeGrid(); }
            if (group.getAction()==VideoGroup.ACTION_REPLACE && group.getPosition()!=1) {
                homeError=null;
                waitingForHome=group.getSize()==0;
                requestedAt=-1;
            }
            if (group.getSize()>0) waitingForHome=false;
            if (presenter.isPlaybackQueueSection()) {
                waitingForHome=false;
                boundOrder=Playlist.instance().orderRevision();
            }
            library.update(group,presenter.isMultiGridChannelUploadsSection());
            if (group.getAction()==VideoGroup.ACTION_APPEND || group.getAction()==VideoGroup.ACTION_SYNC) {
                // Playlists and channel rows frequently arrive in one burst.
                if (!redrawPending) {
                    redrawPending=true;
                    postOnAnimation(redraw);
                }
            } else {
                removeCallbacks(redraw);
                redraw.run();
            }
            return;
        }
        if (!AccountsData.instance(host).isPasswordAccepted()) { reset(); return; }
        if (group == null || (group.getSection() != null && group.getSection().getId() != MediaGroup.TYPE_HOME)) return;
        if (grid==null && (group.getAction()==VideoGroup.ACTION_SYNC ||
                group.getAction()==VideoGroup.ACTION_REMOVE || group.getAction()==VideoGroup.ACTION_REMOVE_AUTHOR)) return;
        if (grid==null || group.getAction() == VideoGroup.ACTION_REPLACE) {

            clearPages();
            source.clear();
            homeError=null;
            waitingForHome=group.getAction()==VideoGroup.ACTION_REPLACE && group.getSize()<=0;
        }
        if (grid == null) {
            build(false);
            makeGrid();
        }
        if (group.getSize()>0) waitingForHome=false;
        if ((group.getAction()==VideoGroup.ACTION_APPEND || group.getAction()==VideoGroup.ACTION_PREPEND ||
                group.getAction()==VideoGroup.ACTION_REPLACE) && group.getMediaGroup()!=null && !groups.contains(group))
            groups.add(group);
        // Most DeArrow callbacks merely replace metadata on the exact object we
        // already hold. Rebind the affected tile without scrolling or refiltering.
        if (!paused && group.getAction()==VideoGroup.ACTION_SYNC && group.getSize()==1) {
            Video v=group.getVideos().get(0);
            if (v!=null && source.get(v.videoId)==v && !v.isUnplayable) {
                boolean visible=matchesHome(v,System.currentTimeMillis());
                boolean included=visibleIds.contains(v.videoId);
                if (visible==included) {
                    cardRevision++;
                    metadata.remove(v);
                    if (visible) for(int i=0;i<grid.getChildCount();i++) {
                        View child=grid.getChildAt(i);
                        if(child instanceof Tile && child.getTag()==v)
                            ((Tile)child).bind(v,Math.max(1,(grid.getColumnWidth()>0 ? grid.getColumnWidth() : px(280))-px(10)));
                    }
                    return;
                }
            }
        }
        boolean appended=group.consumeHomeProgressChange();
        HomeLayoutPolicy.CardFilter appendFilter=null;
        if (group.getSize()>0) for (Video v : group.getVideos()) {
            if (v == null || TextUtils.isEmpty(v.videoId)) continue;
            if (v.isUnplayable && group.getAction()==VideoGroup.ACTION_SYNC) {
                dismissals.video(v.videoId);
                source.remove(v.videoId);
                continue;
            }
            if (v.isUnplayable && group.getAction()!=VideoGroup.ACTION_REMOVE &&
                    group.getAction()!=VideoGroup.ACTION_REMOVE_AUTHOR) continue;
            if (group.getAction()==VideoGroup.ACTION_APPEND) {
                Video existing=source.get(v.videoId);
                if (existing==v) continue;
                // Keep the preferred metadata, but never lose a stronger reading on another shelf.
                if (existing!=null && appendFilter==null) {
                    Map<String, VideoStateService.State> snapshot=options.progressSnapshot();
                    appendFilter=(card,now)->!card.isUnplayable && options.accept(card,now,snapshot);
                }
                if (!HomeLayoutPolicy.acceptAppend(existing,v,appendFilter)) {
                    appended |= existing.mergeFeedProgress(v);
                    continue;
                }
                if (existing!=null) v.mergeFeedProgress(existing);
            }
            if (group.getAction() == VideoGroup.ACTION_REMOVE) {
                dismissals.video(v.videoId);
                source.remove(v.videoId);
            }
            else if (group.getAction() == VideoGroup.ACTION_REMOVE_AUTHOR) {
                if (TextUtils.isEmpty(v.channelId)) continue;
                dismissals.channel(v.channelId);
                for (Iterator<Video> it = source.values().iterator(); it.hasNext();) {
                    if (v.channelId.equals(it.next().channelId)) it.remove();
                }
            }
            else if (!dismissals.contains(v.videoId,v.channelId) &&
                    (group.getAction() != VideoGroup.ACTION_SYNC || source.containsKey(v.videoId))) {
                // A queue entry can lack Home's channel, shelf and continuation group.
                // Keep the Home card, including its pending artwork and title callbacks.
                Video previous=source.get(v.videoId);
                if (previous!=null && previous!=v && group.getAction()==VideoGroup.ACTION_SYNC) {
                    previous.mergeFeedProgress(v);
                    if (v.percentWatched>=0 && v.percentWatched<=100) previous.sync(v);
                    if (TextUtils.isEmpty(previous.channelId)) previous.channelId=v.channelId;
                    // A duplicate shelf may receive the first successful metadata response.
                    if (TextUtils.isEmpty(previous.deArrowTitle)) previous.deArrowTitle=v.deArrowTitle;
                    if (TextUtils.isEmpty(previous.altCardImageUrl)) previous.altCardImageUrl=v.altCardImageUrl;
                    if (TextUtils.isEmpty(previous.unlocalizedTitle)) previous.unlocalizedTitle=v.unlocalizedTitle;
                    continue;
                }
                source.put(v.videoId, v);
                appended=true;
            }
        }
        if (paused) return;
        if (group.getAction()==VideoGroup.ACTION_REPLACE || group.getAction()==VideoGroup.ACTION_REMOVE ||
                group.getAction()==VideoGroup.ACTION_REMOVE_AUTHOR) {
            // Never leave a removed or previous feed item actionable during the batch delay.
            removeCallbacks(redraw);
            redraw.run();
        } else {
            boolean append=group.getAction()==VideoGroup.ACTION_APPEND;
            // Keep the short-feed continuation path even for wholly filtered pages.
            if (append && !appended && cards.size()>=2*Math.max(3,grid.getNumColumns())) return;
            scheduleHomeRedraw(append);
        }
    }
    private void build(boolean prefs) { build(prefs,false); }
    private void build(boolean prefs,boolean keepFeed) {
        int previous=sectionId;
        leave(keepFeed);
        options.read();
        layoutSurface(prefs);
        if (previous!=Integer.MIN_VALUE && previous!=sectionId) YourTubeMotion.page(body,0);
    }
    private void layoutSurface(boolean prefs) {
        scale=options.factor(host);
        String owner=options.prefs.castScope();
        if (!owner.equals(libraryOwner)) libraryPositions.clear();
        libraryOwner=owner;
        int inset=px(10*options.margin);
        setPadding(inset,inset,inset,inset);
        settings = prefs;
        sectionId=presenter.getCurrentSection()!=null?presenter.getCurrentSection().getId():
                (prefs?MediaGroup.TYPE_SETTINGS:MediaGroup.TYPE_HOME);
        original.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        original.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setVisibility(VISIBLE);
        railHidden=false;
        rail = line(true);
        rail.setGravity(Gravity.TOP);
        rail.setBackgroundColor(0xff131419);
        rail.setPadding(px(12), px(16), px(12), px(10));
        addView(rail, px(Math.round(255*Math.max(1f,options.font()))), MATCH_PARENT);
        LinearLayout logo = line(false);
        ImageView icon = new ImageView(host);
        icon.setImageResource(R.mipmap.yourtube_wordmark);
        icon.setContentDescription("YourTube");
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.addView(icon, px(194), px(50));
        rail.addView(logo, MATCH_PARENT, px(58));
        Account account = MediaServiceManager.instance().getSelectedAccount();
        int glyphSize=px(35),glyphGap=px(13),glyphInset=px(14);
        TextView profile = button("Profile    ›", () -> {
            if (settings && panel!=null && authorisedSettings()) panel.openAccounts();
            else {
                openAccounts=true;
                navigate(MediaGroup.TYPE_SETTINGS);
            }
        });
        filledFocus(profile,PANEL);
        if (account != null && account.getName() != null) profile.setText(getContext().getString(R.string.yt_ui_profile,account.getName()));
        profile.setContentDescription(account==null || TextUtils.isEmpty(account.getName()) ?
                "Profile" : "Profile. "+account.getName());
        FrameLayout profileRow=new FrameLayout(host);
        profile.setPaddingRelative(glyphInset+glyphSize+glyphGap,0,glyphInset,0);
        profileRow.addView(profile,new FrameLayout.LayoutParams(MATCH_PARENT,px(58),Gravity.CENTER_VERTICAL));
        ImageView avatar=image(18);
        avatar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        android.graphics.drawable.Drawable fallback=androidx.core.content.ContextCompat.getDrawable(host,android.R.drawable.ic_menu_myplaces).mutate();
        fallback.setTint(WHITE);
        if (account!=null && !TextUtils.isEmpty(account.getAvatarImageUrl())) {
            Glide.with(host).load(account.getAvatarImageUrl()).centerCrop().placeholder(fallback).error(fallback).into(avatar);
        } else avatar.setImageDrawable(fallback);
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(glyphSize,glyphSize,Gravity.START|Gravity.CENTER_VERTICAL);
        pos.setMarginStart(glyphInset);
        profileRow.addView(avatar,pos);
        rail.addView(profileRow,MATCH_PARENT,px(80));
        ScrollView scroll = new MenuScrollView(host);
        LinearLayout menu = line(true);
        scroll.addView(menu);
        rail.addView(scroll, MATCH_PARENT, MATCH_PARENT);
        currentNav = profile;
        for (BrowseSection item : sidebar.items()) {
            boolean active = item.getId()==sectionId;
            TextView nav = button(item.getTitle(), () -> {
                boolean refresh=active && canRefreshHome();
                navigate(item.getId());
                if(refresh && canRefreshHome())reloadHome(true);
            });
            if (item.getResId() > 0) {
                android.graphics.drawable.Drawable glyph = androidx.core.content.ContextCompat.getDrawable(host,item.getResId()).mutate();
                glyph.setBounds(0,0,glyphSize,glyphSize);
                glyph.setTint(WHITE);
                nav.setCompoundDrawablesRelative(glyph,null,null,null);
                nav.setCompoundDrawablePadding(glyphGap);
            }
            filledFocus(nav, active ? 0xff41151b : Color.TRANSPARENT);
            nav.setSelected(active);
            if (active) currentNav = nav;
            nav.setOnLongClickListener(x -> {
                if (authorisedSettings() && !GeneralData.instance(host).isOkButtonLongPressDisabled())
                    presenter.onSectionLongPressed(item.getId());
                return true;
            });
            nav.setLongClickable(!GeneralData.instance(host).isOkButtonLongPressDisabled());
            nav.setOnKeyListener((x,key,e) -> {
                if (key != inwardKey()) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) navigate(item.getId());
                return true;
            });
            menu.addView(nav, MATCH_PARENT, px(60));
        }
        main = line(true);
        main.setPadding(px(18),px(14),px(20),px(8));
        addView(main,new LayoutParams(0,MATCH_PARENT,1));
        LinearLayout top = line(false);
        LinearLayout heading=line(false);
        top.addView(heading,new LayoutParams(WRAP_CONTENT,MATCH_PARENT,1));
        heading.addView(label(prefs ? "Settings" : libraryPage()?presenter.getCurrentSection().getTitle():"Home",40,WHITE,true),new LayoutParams(WRAP_CONTENT,MATCH_PARENT,1));
        if(!prefs && presenter.isHomeSection()){
            refreshTop=new PullIndicator();
            heading.addView(refreshTop,px(42),px(36));
        }
        if (!prefs) {
            TextView search = button("Search", () -> SearchPresenter.instance(host).startSearch(null));
            search.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search,0,0,0);
            // Share only spare space so Voice, Cast and the clock retain their widths.
            search.setCompoundDrawablePadding(px(8));
            LayoutParams searchSize = new LayoutParams(WRAP_CONTENT,px(47),.5f);
            searchSize.rightMargin = px(8);
            boolean searchable=showSearchButton();
            if(searchable){top.addView(search,searchSize);searchTarget=search;}
            else searchTarget=null;
            if (searchable && showVoiceButton()) {
                ImageView mic=voiceButton=new ImageView(host);
                mic.setImageResource(R.drawable.yt_pref_mic);
                mic.setContentDescription("Voice search");
                mic.setPadding(px(12),px(9),px(12),px(9));
                mic.setScaleType(ImageView.ScaleType.FIT_CENTER);
                mic.setOnClickListener(v->host.voiceSearch());
                focusStyle(mic,PANEL);
                top.addView(mic,px(58),px(52));
                search.setId(View.generateViewId());
                mic.setId(View.generateViewId());
                if(rtl()){
                    search.setNextFocusLeftId(mic.getId());
                    mic.setNextFocusRightId(search.getId());
                }else{
                    search.setNextFocusRightId(mic.getId());
                    mic.setNextFocusLeftId(search.getId());
                }
            }
            castLabel = new CastIcon(host);
            focusStyle(castLabel,Color.TRANSPARENT);
            top.addView(castLabel,px(72),searchSize.height);
        }
        GeneralData general=GeneralData.instance(host);
        clock = date = null;
        if (general.isGlobalClockEnabled()) {
            LinearLayout timeBlock=line(true);
            timeBlock.setGravity(Gravity.CENTER);
            timeBlock.setPadding(px(16),0,0,0);
            date=new TextClock(host);
            date.setFormat12Hour("EEE d MMM");
            date.setFormat24Hour("EEE d MMM");
            date.setTextColor(WHITE);
            date.setIncludeFontPadding(false);
            date.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(15)*Math.min(1.12f,options.font()));
            clock = new TextClock(host);
            updateClockFormat();
            clock.setTextColor(WHITE);
            clock.setIncludeFontPadding(false);
            clock.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(25)*options.font());
            timeBlock.addView(clock);
            timeBlock.addView(date);
            top.addView(timeBlock,WRAP_CONTENT,MATCH_PARENT);
        }
        main.addView(top,MATCH_PARENT,px(58));
        body = line(false);
        main.addView(body,new LayoutParams(MATCH_PARENT,0,1));
        slideSidebar(false);
        currentNav.requestFocus();
    }
    private io.reactivex.disposables.Disposable homeReload;
    private PullIndicator refreshTop;
    private TextView refreshEnd,searchTarget;
    private long upSince=-1;
    private boolean fired;
    private boolean canRefreshHome(){
        return refreshEnd!=null && grid!=null && !paused && !changingSection && !waitingForHome &&
            grid.isShown() && presenter.isHomeSection() && (homeReload==null || homeReload.isDisposed());
    }
    private final class PullIndicator extends View {
        private final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        float progress;
        boolean loading;
        PullIndicator(){super(host);setVisibility(INVISIBLE);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void drawProgress(float amount,boolean busy){
            progress=amount;loading=busy;
            setVisibility(busy || amount>0 ? VISIBLE:INVISIBLE);invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas c){
            boolean animate=loading && YourTubeMotion.enabled(this);
            float radius=Math.min(getWidth(),getHeight())*.29f;
            c.translate(getWidth()/2f,getHeight()/2f);
            pen.setStyle(android.graphics.Paint.Style.STROKE);pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            pen.setStrokeWidth(Math.max(2,px(2)));pen.setColor(0x44ffffff);c.drawCircle(0,0,radius,pen);
            float sweep=loading?275:Math.max(12,progress*330);
            if(animate)c.rotate(android.os.SystemClock.uptimeMillis()%900*.4f);
            pen.setColor(WHITE);
            c.drawArc(-radius,-radius,radius,radius,-90,sweep,false,pen);
            c.rotate(sweep);c.drawLine(0,-radius,-px(4),-radius-px(4),pen);c.drawLine(0,-radius,-px(4),-radius+px(4),pen);
            if(animate)postInvalidateOnAnimation();
        }
    }
    private void stopPull(){
        removeCallbacks(pullTick);upSince=-1;fired=false;
        if(refreshTop!=null && !refreshTop.loading)refreshTop.drawProgress(0,false);
    }
    private final Runnable pullTick=this::advancePull;
    private boolean pullEligible(){
        return canRefreshHome() && grid.hasFocus() && hasWindowFocus();
    }
    private void advancePull(){
        if(upSince<0 || fired)return;
        if(!pullEligible()){stopPull();return;}
        long held=android.os.SystemClock.uptimeMillis()-upSince;
        if(held>=FeedExposure.HOLD_MS){fired=true;reloadHome();return;}
        refreshTop.drawProgress(FeedExposure.progress(held),false);
        postOnAnimation(pullTick);
    }
    private boolean pullKey(KeyEvent e){
        if(e.getKeyCode()!=KeyEvent.KEYCODE_DPAD_UP){if(upSince>=0)stopPull();return false;}
        if(e.getAction()==KeyEvent.ACTION_UP && upSince>=0){
            // Key-up can arrive before the frame that would complete the hold.
            long held=e.getEventTime()-upSince;
            boolean pending=!fired && !e.isCanceled() && pullEligible();
            stopPull();
            if(pending && held>=FeedExposure.HOLD_MS)reloadHome();
            else if(pending && FeedExposure.tap(held)){
                View target=voiceButton!=null?voiceButton:searchTarget!=null?searchTarget:castLabel;
                if(target!=null)target.requestFocus();
            }
            return true;
        }
        if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
        if(upSince>=0)return true;
        if(e.getRepeatCount()!=0 || !canRefreshHome() || grid.getSelectedItemPosition()<0 ||
            grid.getSelectedItemPosition()>=grid.getNumColumns() || grid.canScrollVertically(-1) ||
            panelMode==0 && queue!=null && queue.isShown())return false;
        upSince=e.getEventTime();postDelayed(pullTick,120);return true;
    }
    private void cancelReload() {
        stopPull();
        if (homeReload!=null) homeReload.dispose();
        homeReload=null;
    }
    private void reloadHome() { reloadHome(false); }
    private void reloadHome(boolean keepSelection) {
        if (homeReload!=null && !homeReload.isDisposed()) return;
        Account account=MediaServiceManager.instance().getSelectedAccount();
        String profile=AppPrefs.accountKey(account);
        String scope=options.prefs.activeScope();
        Set<String> previous=new HashSet<>(visibleIds);
        GridView target=grid;
        refreshTop.drawProgress(1,true);
        refreshEnd.setText(R.string.yt_ui_refreshing);
        homeReload=HomeRefresh.request(com.liskovsoft.youtubeapi.service.YouTubeServiceManager.instance().getContentService(),
                account!=null,previous,options,VideoGroup::canAdd)
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doFinally(()->{
                if (grid==target && refreshTop!=null && refreshEnd!=null) {
                    refreshTop.drawProgress(0,false);
                    refreshEnd.setText(R.string.yt_ui_refresh);
                }
            })
            .subscribe(batch->{
                if (paused || changingSection || grid!=target || !presenter.isHomeSection() ||
                    !Objects.equals(profile,AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount())) ||
                    !scope.equals(options.prefs.activeScope()) || !AccountsData.instance(host).isPasswordAccepted()) return;
                if (!batch.hasRecommendation(options,VideoGroup::canAdd)) {
                    Toast.makeText(host,batch.groups.isEmpty()?"Could not refresh Home. Keeping your previous videos.":
                            "No matching recommendations. Keeping your previous videos.",Toast.LENGTH_SHORT).show();
                    return;
                }
                // A request can finish after the user has moved back into navigation.
                View previousFocus=findFocus();
                boolean returnToGrid=grid.hasFocus() || refreshEnd.hasFocus();
                if(returnToGrid && !keepSelection){selectedId=null;lastSelection=0;}
                presenter.replaceHomeRows(batch.groups);
                if (grid!=target || !presenter.isHomeSection()) return;
                List<Video> ordered=batch.rank(source.values(),previous,v->v.videoId);
                source.clear();
                for (Video video:ordered) source.put(video.videoId,video);
                removeCallbacks(redraw);
                redraw.run();
                if(returnToGrid && !cards.isEmpty()){
                    grid.requestFocus();
                    if(!keepSelection)grid.setSelection(0);
                }else if(previousFocus!=null && previousFocus.isShown() && !previousFocus.hasFocus()){
                    previousFocus.requestFocus();
                }
            },error->Toast.makeText(host,"Could not refresh Home. Keeping your previous videos.",Toast.LENGTH_SHORT).show());
    }
    private final Runnable refreshEdges=this::updateRefreshEdges;

    private TextView refreshButton(LinearLayout feed) {
        TextView chip=label("refresh feed",14,MUTED,false);
        chip.setPadding(px(11),0,px(11),0);
        focusStyle(chip,Color.TRANSPARENT);
        chip.setOnFocusChangeListener((view,focused)->{
            chip.setTextColor(focused || options.highContrast ? WHITE : MUTED);
            chip.setTypeface(Typeface.create("sans-serif",focused?Typeface.BOLD:Typeface.NORMAL));
        });
        chip.setOnClickListener(view->{
            if (paused || changingSection || waitingForHome || !presenter.isHomeSection() || grid==null) return;
            reloadHome();
        });
        android.graphics.drawable.Drawable icon=androidx.core.content.ContextCompat.getDrawable(host,R.drawable.ic_refresh_white);
        int size=px(16);
        icon.setBounds(0,0,size,size);
        chip.setCompoundDrawablesRelative(icon,null,null,null);
        chip.setCompoundDrawablePadding(px(6));
        chip.setGravity(Gravity.CENTER);
        chip.setVisibility(GONE);
        chip.setOnKeyListener((v,key,event)->{
            if (key!=KeyEvent.KEYCODE_DPAD_UP || grid==null) return false;
            if (event.getAction()==KeyEvent.ACTION_DOWN) {
                grid.requestFocus();
                grid.setSelection(Math.min(lastSelection,cards.size()-1));
            }
            return true;
        });
        LayoutParams lp=new LayoutParams(WRAP_CONTENT,px(Math.round(28*Math.max(1f,options.font()))));
        lp.gravity=Gravity.CENTER_HORIZONTAL;
        feed.addView(chip,lp);
        return chip;
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if(!focused)stopPull();
        if (refreshTop!=null) updateRefreshEdges();
    }

    private void updateRefreshEdges() {
        removeCallbacks(refreshEdges);
        if (refreshTop==null || grid==null) return;
        boolean visible=!paused && !changingSection && !waitingForHome && !cards.isEmpty()
                && grid.isShown() && hasWindowFocus() && presenter.isHomeSection();
        if(!visible)return;
        boolean last=HomeLayoutPolicy.down(grid.getSelectedItemPosition(),grid.getNumColumns(),cards.size())==cards.size();
        boolean end=last || (grid.getLastVisiblePosition()==cards.size()-1 &&
                (!grid.canScrollVertically(1) || refreshEnd.getVisibility()==VISIBLE));
        if (!end && refreshEnd.hasFocus()) grid.requestFocus();
        if(end!=(refreshEnd.getVisibility()==VISIBLE)){
            refreshEnd.animate().cancel();
            refreshEnd.setVisibility(end ? VISIBLE : GONE);
            boolean fade=end && YourTubeMotion.enabled(refreshEnd);
            refreshEnd.setAlpha(fade?0f:1f);
            if(fade)refreshEnd.animate().alpha(1f).setDuration(180).start();
        }
    }

    private void makeGrid() {
        stageFeed();
        LinearLayout feed = line(true);
        feed.setGravity(Gravity.TOP);
        body.addView(feed, new LayoutParams(0, MATCH_PARENT, 1));
        empty = button("Loading videos…", () -> presenter.refresh(false));
        empty.setSingleLine(false);
        empty.setMaxLines(2);
        empty.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        offline=new com.liskovsoft.smartyoutubetv2.tv.ui.widgets.OfflineView(host);
        offline.setVisibility(GONE);
        feed.addView(offline,new LayoutParams(MATCH_PARENT,0,1));
        feed.addView(empty, MATCH_PARENT, px(65));

        grid = new GridView(host) {
            @Override protected void layoutChildren(){
                // A layout can bind a whole row. Read history once for those
                // cards, then drop the snapshot before playback/profile changes.
                bindingGrid=true;
                try {super.layoutChildren();}
                finally {bindingGrid=false; rowProgress=null;}
                if(this==grid && getChildCount()>0)scheduleWarmup();
            }
            @Override protected void onMeasure(int width, int height) {
                measuringGrid = true;
                try {
                    super.onMeasure(width, height);
                } finally {
                    measuringGrid = false;
                }
            }
        };
        grid.setNumColumns(3);
        grid.setVerticalScrollBarEnabled(false);
        grid.setPadding(px(9),px(6),px(9),px(6));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.addOnLayoutChangeListener((view,l,t,r,b,oldL,oldT,oldR,oldB) -> {
            if (grid!=view || r<=l || r-l==oldR-oldL) return;
            float available=(r-l-grid.getPaddingLeft()-grid.getPaddingRight())/scale;
            int count=libraryPage()?Math.max(1,Math.min(6,(int)(available/(265*Math.max(.6f,MainUIData.instance(host).getVideoGridScale())*Math.max(1,options.font()))))):
                    HomeLayoutPolicy.columns(available,options.font(),options.gridSize);
            if (count!=grid.getNumColumns()) grid.setNumColumns(count);
        });
        grid.setOnKeyListener((view,key,event)->{
            if(view!=grid)return false;
            if(pullKey(event))return true;
            if(event.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if (key==KeyEvent.KEYCODE_DPAD_UP && voiceButton!=null && presenter.isHomeSection()
                    && grid.getSelectedItemPosition()<grid.getNumColumns()
                    && (panelMode!=0 || queue==null || !queue.isShown())) return voiceButton.requestFocus();
            if (key!=KeyEvent.KEYCODE_DPAD_DOWN) return false;
            int i=grid.getSelectedItemPosition();
            int target=HomeLayoutPolicy.down(i,grid.getNumColumns(),cards.size());
            if (target<0) return false;
            // A failed page leaves the card count unchanged. Retry only on a fresh Down press.
            if (refreshEnd!=null && !paused && !changingSection &&
                    HomeLayoutPolicy.retryOnDown(target,grid.getNumColumns(),cards.size(),requestedAt,event.getRepeatCount()))
                presenter.retryHomePage(groups);
            if (target==cards.size() && refreshEnd!=null) {
                refreshEnd.setVisibility(VISIBLE);
                return refreshEnd.requestFocus();
            }
            if (target==cards.size()) return event.getRepeatCount()==0 && requestPage(cards.get(i).getGroup());
            if (target==i+grid.getNumColumns()) return false;
            // A short last row still has a reachable item even if this column is empty.
            grid.setSelection(target);
            return true;
        });
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(px(10));
        grid.setVerticalSpacing(px(14));
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        Videos adapter=new Videos();
        grid.setAdapter(adapter);
        if (presenter.isHomeSection() && waitingForHome)
            android.os.Looper.myQueue().addIdleHandler(adapter::prepareTile);
        grid.setOnItemClickListener((a,v,i,id) -> {
            if (!currentCard(a,v,i)) return;
            Video selected=cards.get(i);
            if (presenter.isPlaybackQueueSection()) {
                selected=Playlist.instance().selectQueueRow(boundOrder,i,selected.videoId);
                if (selected==null) {
                    bindPlaylist();
                    return;
                }
            }
            presenter.onVideoItemClicked(selected);
        });
        grid.setOnItemLongClickListener((a,v,i,id) -> {
            if (!currentCard(a,v,i) || GeneralData.instance(host).isOkButtonLongPressDisabled()) return true;
            Video video = cards.get(i);
            if (libraryPage()) presenter.onVideoItemLongClicked(video); else tools.menu(video);
            return true;
        });
        grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int i, long id) {
                if (!currentCard(parent,view,i)) return;
                Video v = cards.get(i);
                if (libraryPage()) {
                    if (selectedLibrary==v && lastSelection==i) return;
                    selectedLibrary=v;
                    if (remembersLibrary() && v.hasVideo() && !v.isCollectionCard())
                        libraryPositions.put(sectionId,v.videoId);
                    else libraryPositions.remove(sectionId);
                }
                selectedId = v.videoId;
                lastSelection = i;
                if (refreshTop!=null) updateRefreshEdges();
                if (!libraryPage() && redrawPending && offscreenBatch &&
                        i + 2*Math.max(1,grid.getNumColumns()) >= cards.size()) {
                    removeCallbacks(redraw);
                    offscreenBatch=false;
                    postOnAnimation(redraw);
                }
                presenter.onVideoItemSelected(v);
                if ((cards.size()>=6 && i>=cards.size()-4 ||
                        refreshEnd!=null && HomeLayoutPolicy.down(i,grid.getNumColumns(),cards.size())==cards.size())
                        && requestedAt!=cards.size()) {
                    requestedAt=cards.size();
                    requestPage(v.getGroup());
                }
            }
        });
        feed.addView(grid, new LayoutParams(MATCH_PARENT,0,1));
        if (refreshTop!=null) {
            refreshEnd=refreshButton(feed);
            grid.setOnScrollListener(new AbsListView.OnScrollListener() {
                public void onScrollStateChanged(AbsListView v,int state) {}
                public void onScroll(AbsListView v,int first,int count,int total) {
                    if (grid==v) {
                        removeCallbacks(refreshEdges);
                        post(refreshEdges);
                    }
                }
            });
        }
        buildPanel(feed,0);
    }
    private void buildPanel(LinearLayout feed,int mode) {
        if (queue!=null && queue.getParent() instanceof ViewGroup) ((ViewGroup)queue.getParent()).removeView(queue);
        previews=null;
        Arrays.fill(previewRows,null);
        Arrays.fill(previewImages,null);
        Arrays.fill(previewTitles,null);
        panelMode=mode;
        queue = line(true);
        queue.setGravity(Gravity.TOP);
        queue.setPadding(px(14),px(12),px(14),px(12));
        queue.setBackground(box(0xff0b303c,16,0));
        queue.setVisibility(GONE);
        if (panelMode==1) body.addView(queue, px(330), MATCH_PARENT);
        else {
            queue.setOrientation(HORIZONTAL);
            queue.setGravity(Gravity.CENTER_VERTICAL);
            queue.setPadding(px(10),px(6),px(10),px(6));
            queue.setBackground(box(PANEL,14,0));
            feed.addView(queue,0,new LayoutParams(MATCH_PARENT,px(74)));
        }
        casting = false;
        buildCastControls();
    }
    private boolean currentCard(AdapterView<?> parent, View tile, int i) {
        if (paused || changingSection || grid!=parent || i<0 || i>=cards.size() || presenter.getCurrentSection()==null ||
                presenter.getCurrentSection().getId()!=sectionId) return false;
        if (libraryPage()) return tile==null || tile.getTag()==cards.get(i);
        Video card=cards.get(i);
        return !card.isUnplayable && HomeLayoutPolicy.currentCard(card,source.get(card.videoId),
                tile==null ? card : tile.getTag()) && (!redrawPending || matchesHome(card,System.currentTimeMillis()));
    }
    void syncFilters() {
        options.read();
        if (!settings) filter();
        else if (panel!=null && panel.active() && !panel.pages.opened()) panel.refresh();
    }
    void filter() {
        if (paused || changingSection || grid==null || presenter.getCurrentSection()==null || sectionId!=presenter.getCurrentSection().getId()) return;
        cardRevision++;
        stopWarmup();
        metadata.evictAll();
        boolean initial = (!previewSection && first==null && currentNav.hasFocus()) || empty.hasFocus() || grid.hasFocus();
        cards.clear();
        visibleIds.clear();
        int index=-1;
        if (libraryPage()) {
            library.copyInto(cards);
            for (int i=0;i<cards.size();i++) if (cards.get(i)==selectedLibrary) {
                if (index<0 || i==lastSelection) index=i;
            }
            // A same-section refresh can rebuild every Video. Prefer the exact
            // occurrence, then the remembered ID when the section allows it.
            if (index<0 && !cards.isEmpty()) index=restoredLibraryIndex();
        } else {
        homeChannels.clear();
        // Use one history snapshot for this pass, never across playback or profile changes.
        Map<String, VideoStateService.State> states = options.progressSnapshot();
        long now = System.currentTimeMillis();
        for (Video video : source.values()) {
            if (!TextUtils.isEmpty(video.channelId)) {
                String author=video.getAuthor();
                if (!TextUtils.isEmpty(author)) homeChannels.put(video.channelId,author);
            }
            if (video.isUnplayable || !options.accept(video,now,states)) continue;
            if (video.videoId.equals(selectedId)) index = cards.size();
            cards.add(video);
            visibleIds.add(video.videoId);
        }
        }
        boolean none = cards.isEmpty();
        // Removing the last card hides the footer as well as the grid.
        if (none && refreshEnd!=null && refreshEnd.hasFocus()) initial=true;
        if (none && waitingForHome) stageFeed();
        if (none) updateEmptyAction(); else offline.setVisibility(GONE);
        empty.setVisibility(none ? (waitingForHome ? INVISIBLE : VISIBLE) : GONE);
        grid.setVisibility(none ? GONE : VISIBLE);
        if (presenter.isPlaybackQueueSection()) {
            // Local replace can happen during GridView layout, before the adapter
            // observes its first count. Attach after the complete snapshot is ready.
            grid.setAdapter(new Videos());
        } else ((Videos) grid.getAdapter()).notifyDataSetChanged();
        first = none ? (waitingForHome?null:empty) : grid;
        if (first!=null) revealFeed();
        if (none && refreshTop!=null) {
            refreshTop.drawProgress(0,false);
            refreshEnd.setVisibility(GONE);
        }
        updateRefreshEdges();
        if (initial && first!=null) first.requestFocus();
        if (!none) grid.setSelection(index >= 0 ? index : Math.min(lastSelection,cards.size()-1));
        if (!libraryPage() && !groups.isEmpty() && cards.size()<2*Math.max(3,grid.getNumColumns()) && fillBudget>0) {
            fillBudget--;
            if (!requestPage(null)) fillBudget++;
        }
    }
    private boolean bindingGrid;
    private Map<String,VideoStateService.State> rowProgress;
    private float tileProgress(Video video,boolean library){
        if(!options.markers || TextUtils.isEmpty(video.videoId))return 0;
        if(library)return options.progress(video);
        if(bindingGrid && rowProgress==null)rowProgress=options.progressSnapshot();
        return options.homeProgress(video,rowProgress);
    }

    private static final class PreparedText {
        final Video video;
        final CardMetadata text;
        final long created=android.os.SystemClock.elapsedRealtime();
        PreparedText(Video video){this.video=video;text=new CardMetadata(video);}
    }
    private final android.util.LruCache<Video,PreparedText> metadata=new android.util.LruCache<>(24);
    private CardMetadata homeText(Video video){
        PreparedText entry=metadata.get(video);
        if(entry==null || entry.video!=video || android.os.SystemClock.elapsedRealtime()-entry.created>=30000){
            entry=new PreparedText(video);
            metadata.put(video,entry);
        }
        return entry.text;
    }

    private int warmStart=-1,warmIndex,warmWidth;
    private final ArrayDeque<Video> pendingPortraits=new ArrayDeque<>();
    private final Runnable warmPortraits=this::warmPortraits;
    private final Runnable warmStep=this::warmOne;
    private void stopWarmup(){
        removeCallbacks(warmStep);
        ChannelPicture.cancelPrefetch(warmPortraits);
        pendingPortraits.clear();
        warmStart=-1;
    }
    private void scheduleWarmup(){
        if(grid==null || paused || libraryPage() || !presenter.isHomeSection())return;
        int start=HomeLayoutPolicy.nextRow(grid.getFirstVisiblePosition(),grid.getChildCount(),
                grid.getNumColumns(),cards.size());
        int width=grid.getColumnWidth()-px(10);
        if(start==warmStart && width==warmWidth)return;
        stopWarmup();
        if(start<0 || width<=0)return;
        warmStart=warmIndex=start;
        warmWidth=width;
        postDelayed(warmStep,100);
    }
    // Only the next row, one card per frame after focus settles.
    private void warmOne(){
        if(grid==null || paused || changingSection || !isShown() || host.isDestroyed() ||
                host.isFinishing() || libraryPage() || !presenter.isHomeSection() ||
                warmIndex>=cards.size() || warmIndex>=warmStart+grid.getNumColumns())return;
        Video video=cards.get(warmIndex++);
        homeText(video);
        artwork(null,video,false,warmWidth);
        // Known URLs can start immediately even when an earlier logo needs a lookup.
        if(video.hasVideo() && !ChannelPicture.prefetch(host,video,px(36),warmPortraits))
            pendingPortraits.addLast(video);
        if(warmIndex<warmStart+grid.getNumColumns())postOnAnimation(warmStep);
    }

    private void warmPortraits(){
        if(grid==null || paused || changingSection || !isShown() || warmStart<0 || !presenter.isHomeSection())return;
        while(!pendingPortraits.isEmpty()){
            if(!ChannelPicture.prefetch(host,pendingPortraits.peekFirst(),px(36),warmPortraits))return;
            pendingPortraits.removeFirst();
        }
    }

    private class Tile extends LinearLayout {
        final ProgressBar watched = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        final ImageView photo = image(10);
        final ChannelPicture creator = new ChannelPicture(host);
        final TextView badge = label("",15,WHITE,true);
        final TextView title = label("",18,Color.WHITE,true);
        final CardDetails details = new CardDetails(title);
        final TextView channel = label("",15,options.highContrast ? Color.WHITE : CardMetadata.CHANNEL,false);
        final TextView views = label("",15,options.highContrast?WHITE:CardMetadata.VIEWS,false);
        final CardByline byline=new CardByline(channel,views);
        final FrameLayout frame = new FrameLayout(host);
        Tile() {
            super(host);
            setOrientation(VERTICAL);
            // Keep GridView's item actions on one node with the full, untruncated text.
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            frame.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            channel.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            views.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setPadding(px(5),px(5),px(5),0);
            StateListDrawable selection = new StateListDrawable();
            selection.addState(new int[]{android.R.attr.state_selected}, box(0xff24262c,13,WHITE));
            selection.addState(new int[]{},box(Color.TRANSPARENT,13,0));
            setBackground(selection);
            YourTubeMotion.responsive(this,true);
            frame.addView(photo,MATCH_PARENT,MATCH_PARENT);
            badge.setBackground(box(0xdf080808,5,0));
            badge.setPadding(px(5),px(2),px(5),px(2));
            FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT,Gravity.BOTTOM|Gravity.END);
            corner.setMargins(0,0,px(7),px(11));
            frame.addView(badge,corner);
            watched.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
            frame.addView(watched,new FrameLayout.LayoutParams(MATCH_PARENT,px(8),Gravity.BOTTOM));
            addView(frame,MATCH_PARENT,px(170));
            details.setPadding(0,px(6),0,px(2));
            LayoutParams portrait=new LayoutParams(px(36),px(36));
            portrait.setMarginStart(px(4));
            portrait.setMarginEnd(px(6));
            details.addView(creator,portrait);
            LinearLayout lines=new LinearLayout(host);
            lines.setOrientation(VERTICAL);
            title.setGravity(Gravity.TOP|Gravity.START);
            title.setPadding(px(4),0,px(4),0);
            lines.addView(title,MATCH_PARENT,WRAP_CONTENT);
            channel.setPaddingRelative(px(4),0,0,0);
            views.setPaddingRelative(px(5),0,px(4),0);
            lines.addView(byline,MATCH_PARENT,WRAP_CONTENT);
            details.addView(lines,new LayoutParams(0,WRAP_CONTENT,1));
            addView(details,MATCH_PARENT,WRAP_CONTENT);
            setPadding(px(5),px(5),px(5),px(5));
        }
        private void formatLine(TextView line,int count,int pad,boolean scroll){
            TextUtils.TruncateAt mode=scroll && count==1?TextUtils.TruncateAt.MARQUEE:TextUtils.TruncateAt.END;
            int height=line==title?WRAP_CONTENT:line.getLineHeight()*count+px(pad);
            if (line.getMaxLines()==count && line.getEllipsize()==mode && line.getLayoutParams().height==height) return;
            line.setSingleLine(count==1);
            line.setMaxLines(count);
            line.setEllipsize(mode);
            line.getLayoutParams().height=height;
        }
        private int boundRevision = -1;
        private int boundWidth;
        void bind(Video v, int width) {
            boundRevision = cardRevision;
            boundWidth = width;
            setTag(v);
            MainUIData style=MainUIData.instance(host);
            boolean library=libraryPage();
            boolean scroll=library && style.isCardTextAutoScrollEnabled() && YourTubeMotion.enabled(this);
            int titleLines=library && style.isCardMultilineTitleEnabled()?Math.max(2,Math.min(5,style.getCardTitleLinesNum())):1;
            if (!library && presenter.isHomeSection()) titleLines=2;
            int infoLines=library && !v.hasVideo() && style.isCardMultilineSubtitleEnabled()?2:1;
            formatLine(title,titleLines,8,scroll);
            formatLine(channel,infoLines,3,scroll);
            formatLine(views,1,3,false);
            // Reserve grid height outside the title so a short title stays beside its byline.
            details.setMinimumHeight(title.getLineHeight()*titleLines+px(8)+channel.getLayoutParams().height);
            frame.getLayoutParams().height = width*9/16;
            DeArrowData da=DeArrowData.instance(host);
            artwork(photo,v,false,width);
            String replacement = da.isDeArrowEnabled() && da.isReplaceTitlesEnabled() ? v.deArrowTitle :
                    MainUIData.instance(host).isUnlocalizedTitlesEnabled() ? v.unlocalizedTitle : null;
            title.setText(TextUtils.isEmpty(replacement) ? v.title : replacement);
            VerifiedUploader.bind(title,v.isChannel() && v.isAuthorVerified);
            CardMetadata meta = library?new CardMetadata(v):homeText(v);
            creator.bind(v.hasVideo()?v:null,meta.channel);
            if (!library && presenter.isHomeSection()) options.verifyHomeCard(v,meta.channel,creator,()->{
                if (!paused && !settings && grid!=null && presenter.isHomeSection() && source.get(v.videoId)==v)
                    scheduleHomeRedraw(false);
            });
            channel.setText(v.hasVideo() ? meta.channel : v.getSecondTitle());
            byline.bind(v.hasVideo()?meta:null);
            badge.setText(v.isLive ? "LIVE" : v.isUpcoming ? "Upcoming" :
                    HomeLayoutPolicy.runtimeBadge(v.badge,v.getDurationMs()));
            badge.setVisibility(badge.length()>0 ? VISIBLE : GONE);
            float progress = tileProgress(v,library);
            // Never round a visible Home card up to the exclusion threshold.
            int percent = library ? Math.round(progress) : (int)progress;
            watched.setVisibility(progress>0 ? VISIBLE : GONE);
            watched.setProgress(percent);
            setContentDescription(HomeLayoutPolicy.describe(title.getText(),v.hasVideo() ? meta.description() : channel.getText(),badge.getText(),percent));
        }
    }
    private boolean measuringGrid;
    private int cardRevision;
    private class Videos extends BaseAdapter {
        private final ArrayDeque<Tile> prepared=new ArrayDeque<>();
        // Use idle opportunities during the first network request. Never post
        // extra frames or keep allocating after a section change or first result.
        private boolean prepareTile() {
            if (paused || !waitingForHome || changingSection || grid==null ||
                    grid.getAdapter()!=this || !isAttachedToWindow()) return false;
            prepared.addLast(new Tile());
            return prepared.size()<6;
        }
        public int getCount() { return cards.size(); }
        // Keep the position-zero measurement probe out of the scrolling scrap pool.
        @Override public int getViewTypeCount(){return 2;}
        @Override public int getItemViewType(int position){return position==0?1:0;}
        public Video getItem(int i) { return cards.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, ViewGroup parent) {
            Tile tile = old instanceof Tile ? (Tile) old : prepared.pollFirst();
            if (tile==null) tile=new Tile();
            // GridView repeatedly measures position zero as artwork arrives.
            int width=Math.max(1,(grid.getColumnWidth()>0 ? grid.getColumnWidth() : px(280))-px(10));
            Video video=cards.get(i);
            if (!measuringGrid || libraryPage() || tile.getTag()!=video ||
                    tile.boundRevision!=cardRevision || tile.boundWidth!=width)
                tile.bind(video,width);
            return tile;
        }
    }
    private void returnToPlayer() {
        com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(host).startView(
                com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView.class);
    }

    private void togglePlayback() {
        PlaybackPresenter player=PlaybackPresenter.instance(host);
        if (player.getPlayer()!=null && player.isEngineInitialized()) {
            // The engine reports isPlaying=false while buffering even when playback was requested.
            player.getPlayer().togglePlaybackFromUser();
            updateCast();
        }
    }

    private ImageButton transportButton(int icon,String description,Runnable action) {
        ImageButton button=new ImageButton(host);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(px(10),px(9),px(10),px(9));
        button.setImageResource(icon);
        button.setColorFilter(Color.WHITE);
        button.setContentDescription(description);
        focusStyle(button,PANEL);
        button.setOnClickListener(v->{
            if (!paused && !changingSection && v.isShown() && queue!=null && queue.getVisibility()==VISIBLE) action.run();
        });
        return button;
    }
    private void nextVideo() {
        PlaybackPresenter player=PlaybackPresenter.instance(host);
        if (!player.isEngineInitialized() || !(player.getPlayer() instanceof
                com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)) return;
        ((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)player.getPlayer()).skipToNext();
        updateCast();
    }
    private void addTransport(LinearLayout parent) {
        parent.addView(play,px(50),px(46));
        LayoutParams space=new LayoutParams(px(50),px(46));
        space.setMarginStart(px(4));
        space.setMarginEnd(px(4));
        parent.addView(next,space);
    }
    private void buildCastControls() {
        if (panelMode==2) return;
        nowImage=image(8);
        timeline=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
        timeline.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        position=label("",16,MUTED,false);
        play=transportButton(R.drawable.yt_play,"Play",this::togglePlayback);
        next=transportButton(R.drawable.yt_next,"Next video",this::nextVideo);
        queueButton=button("",tools::queue);
        if (panelMode==0) {
            queue.addView(nowImage,px(104),px(58));
            LinearLayout info=line(true);
            info.setPadding(px(10),0,px(10),0);
            nowTitle=button("",this::returnToPlayer);
            info.addView(nowTitle,MATCH_PARENT,px(44));
            info.addView(timeline,MATCH_PARENT,px(12));
            queue.addView(info,new LayoutParams(0,MATCH_PARENT,1));
            position.setPadding(0,0,px(10),0);
            position.setSingleLine(false);
            position.setMaxLines(2);
            position.setMaxWidth(px(225));
            queue.addView(position);
            addTransport(queue);
            queue.addView(queueButton,WRAP_CONTENT,px(46));
            return;
        }
        queue.addView(label("Now playing",22,WHITE,true),MATCH_PARENT,px(38));
        focusStyle(nowImage,PANEL);
        nowImage.setPadding(px(4),px(4),px(4),px(4));
        nowImage.setOnClickListener(v -> returnToPlayer());
        queue.addView(nowImage,MATCH_PARENT,px(145));
        queue.addView(timeline,MATCH_PARENT,px(10));
        nowTitle=label("",19,WHITE,true);
        nowTitle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        queue.addView(nowTitle,MATCH_PARENT,px(38));
        LinearLayout controls=line(false);
        position.setSingleLine(false);
        position.setMaxLines(2);
        controls.addView(position,new LayoutParams(0,MATCH_PARENT,1));
        addTransport(controls);
        queue.addView(controls,MATCH_PARENT,px(50));
        upcomingHeading=label("Up next",21,WHITE,true);
        queue.addView(upcomingHeading,MATCH_PARENT,px(40));
        // Scroll only previews. The queue action remains reachable at any zoom.
        previews=new ScrollView(host);
        previews.setFocusable(false);
        LinearLayout list=line(true);
        previews.addView(list);
        for (int i=0;i<previewRows.length;i++) {
            LinearLayout row=previewRows[i]=line(false);
            focusStyle(row,Color.TRANSPARENT);
            row.setOnClickListener(v -> tools.queue());
            row.setPadding(px(5),0,px(5),0);
            ImageView thumb=previewImages[i]=image(7);
            row.addView(thumb,px(95),px(54));
            TextView title=previewTitles[i]=label("",16,WHITE,true);
            title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            title.setPadding(px(10),0,0,0);
            title.setSingleLine(false);
            title.setMaxLines(2);
            row.addView(title,new LayoutParams(0,MATCH_PARENT,1));
            list.addView(row,MATCH_PARENT,px(66));
        }
        queue.addView(previews,new LayoutParams(MATCH_PARENT,0,1));
        queue.addView(queueButton,MATCH_PARENT,px(48));
    }

    private void artwork(ImageView target,Video item) {
        artwork(target,item,false);
    }
    void artwork(ImageView target,Video item,boolean originalOnly) {
        artwork(target,item,originalOnly,0);
    }
    private void artwork(ImageView target,Video item,boolean originalOnly,int tileWidth) {
        if(target!=null)SponsorBadge.bind(target,item.videoId,item.channelId);
        String original=item.cardImageUrl;
        if (TextUtils.isEmpty(original) && !TextUtils.isEmpty(item.videoId))
            original="https://i.ytimg.com/vi/"+item.videoId+"/hqdefault.jpg";
        DeArrowData da=DeArrowData.instance(host);
        String primary=originalOnly ? original : ClickbaitRemover.updateThumbnail(item, original,
                MainUIData.instance(host).getThumbQuality(), da.isDeArrowEnabled() && da.isReplaceThumbnailsEnabled());
        if(target==null){
            if(!TextUtils.isEmpty(primary))CardArtwork.timed(Glide.with(host).load(primary).centerCrop()
                    .priority(com.bumptech.glide.Priority.LOW),"ahead").preload(tileWidth,Math.max(1,tileWidth*9/16));
            return;
        }
        String preview=!TextUtils.isEmpty(item.altCardImageUrl) && TextUtils.equals(primary,item.altCardImageUrl)
                ? ClickbaitRemover.updateThumbnail(item,original,MainUIData.instance(host).getThumbQuality(),false) : null;
        load(target,primary,TextUtils.equals(primary,original) ? null : original,preview,tileWidth);
    }
    private static void textIfChanged(TextView view,String text) {
        if (!TextUtils.equals(view.getText(),text)) view.setText(text);
    }

    private static void describeIfChanged(View view,CharSequence description) {
        if (!TextUtils.equals(view.getContentDescription(),description)) view.setContentDescription(description);
    }

    // Update existing views so queue changes preserve the focused control.
    private void bindQueue(Video video,RemoteController remote) {
        // Bind in place. Queue changes must never move focus back to Play.
        String title=video.getTitle();
        if (TextUtils.isEmpty(title) && remote!=null) title=remote.currentTitle(video.videoId);
        Video current=Playlist.instance().getCurrent();
        if (TextUtils.isEmpty(title) && current!=null && TextUtils.equals(current.videoId,video.videoId))
            title=current.getTitle();
        if (TextUtils.isEmpty(title)) title="Return to player";
        artwork(nowImage,video);
        textIfChanged(nowTitle,title);
        describeIfChanged(panelMode==0 ? nowTitle : nowImage,"Return to player. "+title);
        boolean phone=remote!=null && remote.ownsCastQueue();
        int size=Playlist.instance().queueSize();
        textIfChanged(queueButton,(phone?"Phone queue  ":panelMode==0 ? "Queue  " : "View queue  ")+size);
        describeIfChanged(queueButton,(phone?"Phone queue, read only. Edit on phone. ":"Queue. ")+size);
        if (previews!=null) bindPreviews();
    }

    private void bindPreviews() {
        List<Video> next=Playlist.instance().getAllAfterCurrent();
        int size=next==null ? 0 : next.size();
        int count=Math.min(previewRows.length,Math.min(options.preview,size));
        upcomingHeading.setVisibility(count>0 ? VISIBLE : GONE);
        for (int i=0;i<previewRows.length;i++) {
            LinearLayout row=previewRows[i];
            if (i>=count && row.hasFocus()) queueButton.requestFocus();
            row.setVisibility(i<count ? VISIBLE : GONE);
            if (i>=count) continue;
            Video item=next.get(i);
            artwork(previewImages[i],item);
            String label=item.getTitle();
            textIfChanged(previewTitles[i],TextUtils.isEmpty(label) ? "Video "+(i+1) : label);
            describeIfChanged(row,"Open queue. "+previewTitles[i].getText());
        }
    }

    private void bindTransport(PlaybackPresenter player,Video video) {
        long ms=player.getPlayer().getPositionMs(), duration=player.getPlayer().getDurationMs();
        // The toggle acts on pending intent when the engine is still loading.
        boolean wanted=player.getPlayer() instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment
                ? ((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)player.getPlayer()).playRequested()
                : player.getPlayer().getPlayWhenReady();
        timeline.setVisibility(duration>0 ? VISIBLE : INVISIBLE);
        timeline.setProgress(HomeLayoutPolicy.progress(ms,duration));
        if (!Boolean.valueOf(wanted).equals(play.getTag())) {
            play.setTag(wanted);
            play.setImageResource(wanted?R.drawable.yt_pause:R.drawable.yt_play);
        }
        describeIfChanged(play,wanted ? player.getPlayer().isPlaying()?"Pause":"Pause while buffering" : "Play");
        textIfChanged(position,HomeLayoutPolicy.position(ms,duration,video.isLive));
    }

    private void updateCast() {
        removeCallbacks(tick);
        if (paused || grid==null || host.isFinishing() || host.isDestroyed()) return;
        if (!changingSection && !revealing && presenter.getCurrentSection()!=null &&
                presenter.isPlaybackQueueSection() && sectionId==presenter.getCurrentSection().getId() &&
                AccountsData.instance(host).isPasswordAccepted() && boundOrder!=Playlist.instance().orderRevision()) {
            bindPlaylist();
        }
        PlaybackPresenter player=PlaybackPresenter.instance(host);
        RemoteController remote=player.getController(RemoteController.class);
        Video video=player.getPlayer()!=null ? player.getPlayer().getVideo() : null;
        boolean connected=remote!=null && remote.isCastConnected();
        castLabel.updateReceiver(remote);
        if (changingSection || waitingForHome || body.getVisibility()!=VISIBLE || first==null) return;
        boolean phoneQueue=video!=null && (NearbyLink.casting() || video.isRemote && (connected || remote!=null && remote.ownsCastQueue()));
        int mode=phoneQueue?options.panel:0;
        if (panelMode!=mode) {
            boolean focused=queue.hasFocus();
            buildPanel((LinearLayout)grid.getParent(),mode);
            if (focused && first!=null) first.requestFocus();
        }
        boolean active=panelMode!=2 && video!=null && player.isEngineInitialized() &&
                (phoneQueue || player.isRunningInBackground());
        if (active!=casting) {
            casting=active;
            boolean restore=!active && queue.hasFocus();
            if (active && !revealing && queue.getVisibility()!=VISIBLE) YourTubeMotion.enter(queue,px(9));
            queue.setVisibility(active ? VISIBLE : GONE);
            if (restore && first!=null) first.requestFocus();
        }
        if (active) {
            bindQueue(video,remote);
            bindTransport(player,video);
        }
        // Background playback can stop without another window focus change.
        RepoUpdates.retryOffer(host);
        postDelayed(tick,1500);
    }
}
