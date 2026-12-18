package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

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
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.*;
import static android.view.ViewGroup.LayoutParams.*;

/** Uses the existing section order, data source, playback and menu actions. */
final class YourTubeSurface extends LinearLayout {
    interface Sidebar { List<BrowseSection> items(); }
    static final int WHITE = 0xfff9f9fb, MUTED = 0xffb4b6bf, RED = 0xffff3444, PANEL = 0xff202228;
    final BrowseActivity host;
    final BrowsePresenter presenter;
    final Sidebar sidebar;
    final ViewGroup content;
    final ViewGroup original;
    final int oldFocus, oldAccessibility;
    float scale;
    final LinkedHashMap<String, Video> source = new LinkedHashMap<>();
    final ArrayList<Video> cards = new ArrayList<>();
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
        if (paused || grid==null || !presenter.isHomeSection()) return false;
        if (preferred!=null && groups.contains(preferred) && presenter.loadHomePage(preferred)) return true;
        for (VideoGroup item:groups) if (item!=preferred && presenter.loadHomePage(item)) return true;
        return false;
    }
    private void retryEmpty() {
        if (source.isEmpty() && groups.isEmpty()) {presenter.refresh(false);return;}
        new com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.Builder(host)
            .setTitle("No matching videos")
            .setItems(new String[]{"Load more videos","Change filters"},(dialog,index)->{
                if (index==1) navigate(MediaGroup.TYPE_SETTINGS);
                else if (!requestPage(null)) Toast.makeText(host,"No more pages available",Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Close",null).show();
    }
    private boolean waitingForHome, redrawPending;
    private ErrorFragmentData homeError;
    void homeLoadFinished(ErrorFragmentData error) {
        if (grid==null || !presenter.isHomeSection()) return;
        if (!waitingForHome && error==null) return;
        waitingForHome=false;
        if (error!=null) homeError=error;
        if (source.isEmpty()) updateEmptyAction();
    }
    private void updateEmptyAction() {
        if (waitingForHome && source.isEmpty()) {
            empty.setText("Loading videos…");
            empty.setOnClickListener(v -> presenter.refresh(false));
        } else if (source.isEmpty() && homeError!=null && !TextUtils.isEmpty(homeError.getActionText()) &&
                authorisedSettings()) {
            ErrorFragmentData error=homeError;
            empty.setText(error.getActionText());
            empty.setOnClickListener(v -> {if (authorisedSettings()) error.onAction();});
        } else {
            empty.setText(source.isEmpty() && groups.isEmpty() ? "No videos received. Select to retry" :
                    "No matches. Load more or change filters");
            empty.setOnClickListener(v -> retryEmpty());
        }
    }
    private final Runnable redraw = ()->{redrawPending=false;filter();};
    private final Runnable tick = this::updateCast;
    private boolean settings, paused, casting, backDown;
    private String selectedId;
    private ImageView nowImage;
    private TextView nowTitle, queueButton, upcomingHeading;
    private ScrollView previews;
    private final LinearLayout[] previewRows=new LinearLayout[3];
    private final ImageView[] previewImages=new ImageView[3];
    private final TextView[] previewTitles=new TextView[3];
    private LinearLayout body, queue;
    private TextView currentNav, caption, empty, play, position;
    private CastIcon castLabel;
    private TextClock clock;

    void updateClockFormat() {
        if (clock == null) return;
        String format = GeneralData.instance(host).is24HourLocaleEnabled() ? "HH:mm" : "h:mm a";
        clock.setFormat12Hour(format);
        clock.setFormat24Hour(format);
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
        restoreSection();
    }
    private void restoreSection() {
        post(() -> {
            // The account listener normally selects the new section first. Never revive a
            // previous account’s Home while the new account is on its password screen.
            if (host.surface!=this || paused || getVisibility()==VISIBLE ||
                    !AccountsData.instance(host).isPasswordAccepted() ||
                    (!presenter.isHomeSection() && !presenter.isSettingsSection())) return;
            for (BrowseSection item:sidebar.items()) {
                if (item.getId()==presenter.getCurrentSection().getId()) {
                    presenter.refresh(false);
                    break;
                }
            }
        });
    }

    boolean authorisedSettings() {
        if (!AccountsData.instance(host).isPasswordAccepted()) return false;
        String record = GeneralData.instance(host).getSettingsPassword();
        return access.allowed(record,MediaServiceManager.instance().getSelectedAccount(),
                !paused && settings && getVisibility()==VISIBLE && presenter.isSettingsSection());
    }

    YourTubeSurface(BrowseActivity activity, BrowsePresenter browse, Sidebar items) {
        super(activity);
        host = activity;
        host.surface = this;
        AppPrefs.instance(host).addListener(changedProfile);
        presenter = browse;
        sidebar = items;
        options = new FeedOptions(host);
        tools = new LivingRoom(this);
        scale = options.factor(host);
        content = host.findViewById(android.R.id.content);
        original = (ViewGroup) content.getChildAt(0);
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
    private void sidebarStyle(TextView item, int normal) {
        StateListDrawable fill = new StateListDrawable();
        fill.addState(new int[]{android.R.attr.state_focused},box(0xffc21830,11,0));
        fill.addState(new int[]{},box(normal,11,0));
        item.setBackground(fill);
    }

    void focusStyle(View v, int normal) {
        if (v.getStateListAnimator()==null) YourTubeMotion.responsive(v,false);
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, box(0xff383b44, 11, WHITE));
        d.addState(new int[]{}, box(normal, 11, 0));
        v.setBackground(d);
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
    private final Map<ImageView,String> artworkUrls=new WeakHashMap<>();
    private void load(ImageView image, String url) {
        load(image,url,null);
    }
    private void load(ImageView image, String url, String fallback) {
        if (host.isFinishing() || host.isDestroyed()) return;
        String key=fallback==null ? url : url+"\n"+fallback;
        if (key!=null && TextUtils.equals(artworkUrls.get(image),key) && image.getDrawable()!=null) return;
        artworkUrls.put(image,key);
        com.bumptech.glide.RequestManager manager=Glide.with(host);
        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request=manager.load(url).centerCrop();
        // Tie both loads to the same target so recycling a card also cancels the fallback.
        if (!TextUtils.isEmpty(fallback)) request=request.error(manager.load(fallback).centerCrop());
        request.into(image);
    }
    void reset() {
        leave();
        selectedId = null;
        lastSelection = 0;
        forgetFeed();
    }
    private void forgetFeed() {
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
        access.invalidate();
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
        queue = body = null;
        currentNav = caption = empty = null;
        castLabel = null;
        nowImage = null;
        nowTitle = queueButton = position = play = upcomingHeading = null;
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
        paused = true;
        backDown=false;
        removeCallbacks(redraw);
        redrawPending=false;
        access.invalidate();
        if (settings && settingsGroup!=null && !authorisedSettings()) lock();
        removeCallbacks(tick);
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
        int oldPanel=options.panel, oldText=options.text, oldMargin=options.margin;
        boolean oldVoice=options.voice, oldContrast=options.highContrast, oldMotion=options.reduceMotion;
        options.read();
        if (!settings && (oldPanel!=options.panel || oldText!=options.text || oldMargin!=options.margin ||
                oldVoice!=options.voice || oldContrast!=options.highContrast || oldMotion!=options.reduceMotion ||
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
    boolean consume(KeyEvent e) {
        if (getVisibility() != VISIBLE) return false;
        if (settings && panel!=null && e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0 &&
                !authorisedSettings()) {
            lock();
            return true;
        }
        if (!settings && (e.getKeyCode()==KeyEvent.KEYCODE_VOICE_ASSIST || e.getKeyCode()==KeyEvent.KEYCODE_SEARCH)) {
            if (e.getAction()==KeyEvent.ACTION_DOWN && e.getRepeatCount()==0) host.voiceSearch();
            return true;
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && backDown) { backDown = false; return true; }
            if (e.getAction() == KeyEvent.ACTION_DOWN && (backDown || !currentNav.isFocused() || settings)) {
                if (e.getRepeatCount() == 0) {
                    backDown = true;
                    if (settings && panel!=null && panel.clearSearch()) return true;
                    if (!currentNav.isFocused()) currentNav.requestFocus();
                    else navigate(MediaGroup.TYPE_HOME);
                }
                return true;
            }
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT &&
                grid != null && grid.hasFocus() && grid.getSelectedItemPosition() % Math.max(1,grid.getNumColumns()) == 0) {
            currentNav.requestFocus();
            return true;
        }
        return false;
    }
    void navigate(int id) {
        if (presenter.getCurrentSection() != null && presenter.getCurrentSection().getId() == id) {
            if (first != null) first.requestFocus();
            return;
        }
        leave();
        presenter.selectSection(id);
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
        if (!paused) first.requestFocus();
    }
    private void openSettings() {
        if (!authorisedSettings() || settingsGroup==null) return;
        body.removeAllViews();
        panel=new SettingsPanel(this,settingsGroup.getItems(),body,"");
        first=panel.search;
        first.requestFocus();
    }

    // Stay within the current authenticated settings visit. Recreate all scaled
    // views together so the rail, heading, search button and help follow the list.
    void reflowSettings(SettingsPanel previous) {
        if (previous!=panel || settingsGroup==null || !settings || !authorisedSettings()) return;
        boolean inList=previous.rows.hasFocus();
        removeAllViews();
        layoutSurface(true);
        panel=new SettingsPanel(this,settingsGroup.getItems(),body,previous.query);
        first=panel.search;
        View target=inList ? panel.rows.findViewWithTag(previous.selected) : null;
        if (target==null || !target.requestFocus()) first.requestFocus();
    }
    private boolean lengthLimited() {
        return options.f.min > 0 || options.f.max > 0;
    }
    private boolean matchesHome(Video v,long now) {
        return !v.isUnplayable && (!lengthLimited() || !v.isCollectionCard()) && options.accept(v,now);
    }
    void update(VideoGroup group) {
        if (!presenter.isHomeSection()) { if (!presenter.isSettingsSection()) leave(); return; }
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
            updateCast();
        }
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
                    if (visible) for(int i=0;i<grid.getChildCount();i++) {
                        View child=grid.getChildAt(i);
                        if(child instanceof Tile && child.getTag()==v)
                            ((Tile)child).bind(v,Math.max(1,(grid.getColumnWidth()>0 ? grid.getColumnWidth() : px(280))-px(10)));
                    }
                    return;
                }
            }
        }
        if (group.getSize()>0) for (Video v : group.getVideos()) {
            if (v == null || TextUtils.isEmpty(v.videoId)) continue;
            if (v.isUnplayable && group.getAction()==VideoGroup.ACTION_SYNC) {
                dismissals.video(v.videoId);
                source.remove(v.videoId);
                continue;
            }
            if (v.isUnplayable && group.getAction()!=VideoGroup.ACTION_REMOVE &&
                    group.getAction()!=VideoGroup.ACTION_REMOVE_AUTHOR) continue;
            // A mix and its first upload can share an ID. When filtering by length, let a
            // timed upload replace a placeholder, but never let a replay overwrite it.
            Video existing=source.get(v.videoId);
            if (group.getAction()==VideoGroup.ACTION_APPEND && existing!=null) {
                if (existing==v || !lengthLimited() || v.isLive || v.isUpcoming ||
                        !HomeLayoutPolicy.upgradesRuntime(existing.getDurationMs(),existing.isCollectionCard(),
                                v.getDurationMs(),v.isCollectionCard())) continue;
                if (!existing.isCollectionCard()) v.percentWatched=Math.max(v.percentWatched,existing.percentWatched);
            }
            // Delayed title/thumbnail callbacks also arrive for the discarded placeholder.
            if (group.getAction()==VideoGroup.ACTION_SYNC && existing!=null && existing!=v && lengthLimited()
                    && !v.isSynced && !v.isUpcoming && !v.isLive
                    && HomeLayoutPolicy.upgradesRuntime(v.getDurationMs(),v.isCollectionCard(),
                            existing.getDurationMs(),existing.isCollectionCard())) continue;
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
                    (group.getAction() != VideoGroup.ACTION_SYNC || source.containsKey(v.videoId)))
                source.put(v.videoId, v);
        }
        if (paused) return;
        if (group.getAction()==VideoGroup.ACTION_REPLACE || group.getAction()==VideoGroup.ACTION_REMOVE ||
                group.getAction()==VideoGroup.ACTION_REMOVE_AUTHOR) {
            // Never leave a removed or previous feed item actionable during the batch delay.
            removeCallbacks(redraw);
            redraw.run();
        } else if (!redrawPending) {
            redrawPending=true;
            postDelayed(redraw,90);
        }
    }
    private void build(boolean prefs) { build(prefs,false); }
    private void build(boolean prefs,boolean keepFeed) {
        leave(keepFeed);
        options.read();
        layoutSurface(prefs);
    }
    private void layoutSurface(boolean prefs) {
        scale=options.factor(host);
        int inset=px(10*options.margin);
        setPadding(inset,inset,inset,inset);
        settings = prefs;
        original.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        original.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setVisibility(VISIBLE);
        LinearLayout rail = line(true);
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
        TextView profile = button("  Profile    ›", () -> {
            if (authorisedSettings()) AccountSettingsPresenter.instance(host).show();
            else navigate(MediaGroup.TYPE_SETTINGS);
        });
        sidebarStyle(profile,PANEL);
        if (account != null && account.getName() != null) profile.setText(account.getName() + "   ›");
        profile.setContentDescription(account==null || TextUtils.isEmpty(account.getName()) ?
                "Profile" : "Profile. "+account.getName());
        if (account != null && account.getAvatarImageUrl() != null) {
            LinearLayout row = line(false);
            ImageView avatar = image(22);
            load(avatar, account.getAvatarImageUrl());
            row.addView(avatar, px(42), px(42));
            row.addView(profile, new LayoutParams(0, px(48), 1));
            rail.addView(row, MATCH_PARENT, px(80));
        } else rail.addView(profile, MATCH_PARENT, px(64));
        ScrollView scroll = new ScrollView(host);
        LinearLayout menu = line(true);
        scroll.addView(menu);
        rail.addView(scroll, MATCH_PARENT, MATCH_PARENT);
        currentNav = profile;
        for (BrowseSection item : sidebar.items()) {
            boolean active = item.getId() == (settings ? MediaGroup.TYPE_SETTINGS : MediaGroup.TYPE_HOME);
            TextView nav = button(item.getTitle(), () -> navigate(item.getId()));
            if (item.getResId() > 0) {
                android.graphics.drawable.Drawable glyph = host.getDrawable(item.getResId()).mutate();
                glyph.setBounds(0,0,px(35),px(35));
                glyph.setTint(WHITE);
                nav.setCompoundDrawables(glyph,null,null,null);
                nav.setCompoundDrawablePadding(px(13));
            }
            sidebarStyle(nav, active ? 0xff601b27 : Color.TRANSPARENT);
            nav.setSelected(active);
            if (active) currentNav = nav;
            nav.setOnLongClickListener(x -> {
                if (authorisedSettings() && !GeneralData.instance(host).isOkButtonLongPressDisabled())
                    presenter.onSectionLongPressed(item.getId());
                return true;
            });
            nav.setLongClickable(!GeneralData.instance(host).isOkButtonLongPressDisabled());
            nav.setOnKeyListener((x,key,e) -> {
                if (key != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) navigate(item.getId());
                return true;
            });
            menu.addView(nav, MATCH_PARENT, px(60));
        }
        LinearLayout main = line(true);
        main.setPadding(px(18),px(14),px(20),px(8));
        addView(main,new LayoutParams(0,MATCH_PARENT,1));
        LinearLayout top = line(false);
        top.addView(label(prefs ? "Settings" : "Home",40,WHITE,true),new LayoutParams(WRAP_CONTENT,MATCH_PARENT,1));
        if (!prefs) {
            TextView search = button("Search", () -> SearchPresenter.instance(host).startSearch(null));
            search.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search,0,0,0);
            // Share only spare space so Voice, Cast and the clock retain their widths.
            search.setCompoundDrawablePadding(px(8));
            LayoutParams searchSize = new LayoutParams(WRAP_CONTENT,px(47),.5f);
            searchSize.rightMargin = px(8);
            top.addView(search,searchSize);
            if (options.voice && host.canSpeak()) {
                TextView mic=button("Voice",host::voiceSearch);
                mic.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_btn_speak_now,0,0,0);
                top.addView(mic,WRAP_CONTENT,px(47));
            }
            castLabel = new CastIcon(host);
            focusStyle(castLabel,Color.TRANSPARENT);
            top.addView(castLabel,px(72),px(52));
        }
        GeneralData general=GeneralData.instance(host);
        clock = null;
        if (general.isGlobalClockEnabled()) {
            clock = new TextClock(host);
            updateClockFormat();
            clock.setTextColor(WHITE);
            clock.setPadding(px(22),0,0,0);
            clock.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(25)*options.font());
            top.addView(clock);
        }
        main.addView(top,MATCH_PARENT,px(58));
        body = line(false);
        main.addView(body,new LayoutParams(MATCH_PARENT,0,1));
        currentNav.requestFocus();
        YourTubeMotion.enter(main,px(10));
    }
    private void makeGrid() {
        LinearLayout feed = line(true);
        body.addView(feed, new LayoutParams(0, MATCH_PARENT, 1));
        caption = label("", 19, MUTED, false);
        feed.addView(caption, MATCH_PARENT, px(48));
        empty = button("Loading videos…", () -> presenter.refresh(false));
        empty.setSingleLine(false);
        empty.setMaxLines(2);
        empty.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        feed.addView(empty, MATCH_PARENT, px(65));
        grid = new GridView(host);
        grid.setNumColumns(3);
        grid.setPadding(px(9),px(6),px(9),px(6));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.addOnLayoutChangeListener((view,l,t,r,b,oldL,oldT,oldR,oldB) -> {
            if (grid!=view || r<=l || r-l==oldR-oldL) return;
            int count=HomeLayoutPolicy.columns((r-l-grid.getPaddingLeft()-grid.getPaddingRight())/scale,options.font());
            if (count!=grid.getNumColumns()) grid.setNumColumns(count);
        });
        grid.setOnKeyListener((view,key,event)->{
            if (view!=grid || key!=KeyEvent.KEYCODE_DPAD_DOWN || event.getAction()!=KeyEvent.ACTION_DOWN)
                return false;
            int i=grid.getSelectedItemPosition();
            int target=HomeLayoutPolicy.down(i,grid.getNumColumns(),cards.size());
            if (target<0) return false;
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
        grid.setAdapter(new Videos());
        grid.setOnItemClickListener((a,v,i,id) -> {
            if (currentCard(a,v,i)) presenter.onVideoItemClicked(cards.get(i));
        });
        grid.setOnItemLongClickListener((a,v,i,id) -> {
            if (!currentCard(a,v,i) || GeneralData.instance(host).isOkButtonLongPressDisabled()) return true;
            Video video = cards.get(i);
            tools.menu(video);
            return true;
        });
        grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int i, long id) {
                if (!currentCard(parent,view,i)) return;
                Video v = cards.get(i);
                selectedId = v.videoId;
                lastSelection = i;
                presenter.onVideoItemSelected(v);
                if (cards.size()>=6 && i>=cards.size()-4 && requestedAt!=cards.size()) {
                    requestedAt=cards.size();
                    requestPage(v.getGroup());
                }
            }
        });
        feed.addView(grid, new LayoutParams(MATCH_PARENT,0,1));
        queue = line(true);
        queue.setGravity(Gravity.TOP);
        queue.setPadding(px(14),px(12),px(14),px(12));
        queue.setBackground(box(0xff0b303c,16,0));
        queue.setVisibility(GONE);
        if (options.panel==1) body.addView(queue, px(330), MATCH_PARENT);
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
        if (paused || grid!=parent || i<0 || i>=cards.size() || !presenter.isHomeSection()) return false;
        Video card=cards.get(i);
        return !card.isUnplayable && HomeLayoutPolicy.currentCard(card,source.get(card.videoId),
                tile==null ? card : tile.getTag()) && (!redrawPending || matchesHome(card,System.currentTimeMillis()));
    }
    void filter() {
        if (paused || grid == null || !presenter.isHomeSection()) return;
        boolean initial = (first==null && currentNav.hasFocus()) || empty.hasFocus() || grid.hasFocus();
        cards.clear();
        visibleIds.clear();
        int index = -1;
        long now = System.currentTimeMillis();
        for (Video video : source.values()) {
            if (!matchesHome(video,now)) continue;
            if (video.videoId.equals(selectedId)) index = cards.size();
            cards.add(video);
            visibleIds.add(video.videoId);
        }
        caption.setText(options.summary());
        boolean none = cards.isEmpty();
        if (none) updateEmptyAction();
        empty.setVisibility(none ? VISIBLE : GONE);
        grid.setVisibility(none ? GONE : VISIBLE);
        ((Videos) grid.getAdapter()).notifyDataSetChanged();
        first = none ? empty : grid;
        if (initial) first.requestFocus();
        if (!none) grid.setSelection(index >= 0 ? index : Math.min(lastSelection,cards.size()-1));
        if (!groups.isEmpty() && cards.size()<6 && fillBudget>0) {
            fillBudget--;
            if (!requestPage(null)) fillBudget++;
        }
    }
    private class Tile extends LinearLayout {
        final ProgressBar watched = new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        final ImageView photo = image(10);
        final TextView badge = label("",15,WHITE,true);
        final TextView title = label("",18,WHITE,true);
        final TextView sub = label("",15,MUTED,false);
        final FrameLayout frame = new FrameLayout(host);
        Tile() {
            super(host);
            setOrientation(VERTICAL);
            // Keep GridView's item actions on one node with the full, untruncated text.
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            frame.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            sub.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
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
            corner.setMargins(0,0,px(7),px(7));
            frame.addView(badge,corner);
            watched.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
            frame.addView(watched,new FrameLayout.LayoutParams(MATCH_PARENT,px(8),Gravity.BOTTOM));
            addView(frame,MATCH_PARENT,px(170));
            title.setSingleLine(false);
            title.setMaxLines(2);
            title.setGravity(Gravity.TOP);
            title.setPadding(px(4),px(6),px(4),0);
            addView(title,MATCH_PARENT,Math.max(px(Math.round(52*options.font())),
                    title.getLineHeight()*2+title.getPaddingTop()));
            sub.setPadding(px(4),0,px(4),0);
            addView(sub,MATCH_PARENT,Math.max(px(28),sub.getLineHeight()));
        }
        void bind(Video v, int width) {
            setTag(v);
            frame.getLayoutParams().height = width*9/16;
            DeArrowData da=DeArrowData.instance(host);
            artwork(photo,v,false);
            String replacement = da.isDeArrowEnabled() && da.isReplaceTitlesEnabled() ? v.deArrowTitle :
                    MainUIData.instance(host).isUnlocalizedTitlesEnabled() ? v.unlocalizedTitle : null;
            title.setText(TextUtils.isEmpty(replacement) ? v.title : replacement);
            String age = FeedFilter.ageText(FeedOptions.uploadText(v));
            String author = v.getAuthor();
            sub.setText(age == null ? v.getSecondTitle() : TextUtils.isEmpty(author) ? age : age+"  ·  "+author);
            badge.setText(v.isLive ? "LIVE" : v.isUpcoming ? "Upcoming" :
                    HomeLayoutPolicy.runtimeBadge(v.badge,v.getDurationMs(),lengthLimited()));
            badge.setVisibility(badge.length()>0 ? VISIBLE : GONE);
            float progress = options.progress(v);
            watched.setVisibility(options.markers && progress>0 ? VISIBLE : GONE);
            watched.setProgress(Math.round(progress));
            setContentDescription(HomeLayoutPolicy.describe(title.getText(),sub.getText(),badge.getText(),
                    options.markers ? Math.round(progress) : 0));
        }
    }
    private class Videos extends BaseAdapter {
        public int getCount() { return cards.size(); }
        public Video getItem(int i) { return cards.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View old, ViewGroup parent) {
            Tile tile = old instanceof Tile ? (Tile) old : new Tile();
            tile.bind(cards.get(i), Math.max(1,(grid.getColumnWidth()>0 ? grid.getColumnWidth() : px(280))-px(10)));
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
            player.getPlayer().setPlayWhenReady(!player.getPlayer().getPlayWhenReady());
            updateCast();
        }
    }

    private void buildCastControls() {
        if (!options.mini || options.panel==2) return;
        nowImage=image(8);
        timeline=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
        timeline.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        position=label("",16,MUTED,false);
        play=button("",this::togglePlayback);
        queueButton=button("",tools::queue);
        if (options.panel==0) {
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
            queue.addView(play,WRAP_CONTENT,px(46));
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
        controls.addView(play,WRAP_CONTENT,px(46));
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
        String original=item.cardImageUrl;
        if (TextUtils.isEmpty(original) && !TextUtils.isEmpty(item.videoId))
            original="https://i.ytimg.com/vi/"+item.videoId+"/hqdefault.jpg";
        DeArrowData da=DeArrowData.instance(host);
        String primary=originalOnly ? original : ClickbaitRemover.updateThumbnail(item, original,
                MainUIData.instance(host).getThumbQuality(), da.isDeArrowEnabled() && da.isReplaceThumbnailsEnabled());
        load(target,primary,TextUtils.equals(primary,original) ? null : original);
    }
    private static void textIfChanged(TextView view,String text) {
        if (!TextUtils.equals(view.getText(),text)) view.setText(text);
    }

    private static void describeIfChanged(View view,CharSequence description) {
        if (!TextUtils.equals(view.getContentDescription(),description)) view.setContentDescription(description);
    }

    private void updateCast() {
        removeCallbacks(tick);
        if (paused || grid==null || host.isFinishing() || host.isDestroyed()) return;
        PlaybackPresenter player=PlaybackPresenter.instance(host);
        RemoteController remote=player.getController(RemoteController.class);
        Video video=player.getPlayer()!=null ? player.getPlayer().getVideo() : null;
        boolean connected=remote!=null && remote.isCastConnected();
        castLabel.update(connected);
        boolean active=options.mini && options.panel!=2 && video!=null && player.isEngineInitialized() &&
                ((connected && video.isRemote) || player.isRunningInBackground());
        if (active!=casting) {
            casting=active;
            boolean restore=!active && queue.hasFocus();
            if (active && queue.getVisibility()!=VISIBLE) YourTubeMotion.enter(queue,px(9));
            queue.setVisibility(active ? VISIBLE : GONE);
            if (restore && first!=null) first.requestFocus();
        }
        if (active) {
            // Bind in place. Queue changes must never move focus back to Play.
            List<Video> next=Playlist.instance().getAllAfterCurrent();
            int size=next==null ? 0 : next.size();
            int count=Math.min(previewRows.length,Math.min(options.preview,size));
            String title=video.getTitle();
            if (TextUtils.isEmpty(title) && remote!=null) title=remote.currentTitle(video.videoId);
            Video current=Playlist.instance().getCurrent();
            if (TextUtils.isEmpty(title) && current!=null && TextUtils.equals(current.videoId,video.videoId))
                title=current.getTitle();
            if (TextUtils.isEmpty(title)) title="Return to player";
            artwork(nowImage,video);
            textIfChanged(nowTitle,title);
            describeIfChanged(options.panel==0 ? nowTitle : nowImage,"Return to player. "+title);
            textIfChanged(queueButton,(options.panel==0 ? "Queue  " : "View queue  ")+size);
            if (previews!=null) {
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
            long ms=player.getPlayer().getPositionMs(), duration=player.getPlayer().getDurationMs();
            boolean wanted=player.getPlayer().getPlayWhenReady();
            timeline.setVisibility(duration>0 ? VISIBLE : INVISIBLE);
            timeline.setProgress(HomeLayoutPolicy.progress(ms,duration));
            textIfChanged(play,wanted ? "Pause" : "Play");
            describeIfChanged(play,wanted && !player.getPlayer().isPlaying() ? "Pause while buffering" : play.getText());
            textIfChanged(position,HomeLayoutPolicy.position(ms,duration,video.isLive));
        }
        postDelayed(tick,1500);
    }
}

// VideoGroup continuations replay earlier pages. Keep explicit dismissals until refresh.
final class HomeDismissals {
    private final Set<String> videos=new HashSet<>(), channels=new HashSet<>();
    void video(String id) { videos.add(id); }
    void channel(String id) { channels.add(id); }
    boolean contains(String video,String channel) {
        return videos.contains(video) || channels.contains(channel);
    }
    void clear() {
        videos.clear();
        channels.clear();
    }
}

final class HomeLayoutPolicy {
    private HomeLayoutPolicy() {}
    static boolean upgradesRuntime(long previous,boolean previousCollection,long candidate,boolean candidateCollection) {
        return (previousCollection || previous<=0) && candidate>0 && !candidateCollection;
    }
    static String runtimeBadge(String badge,long duration,boolean limited) {
        if (duration>0 && (limited || badge==null || badge.trim().isEmpty())) return time(duration);
        return badge==null ? "" : badge;
    }
    static int columns(float width,float font) {
        return Math.min(3,Math.max(1,(int)(width/(270*Math.max(1f,font)))));
    }
    // size is the pagination sentinel. Invalid selection leaves key handling to Android.
    static int down(int index,int columns,int size) {
        if (index<0 || index>=size || columns<=0) return -1;
        if (index/columns==(size-1)/columns) return size;
        return index+Math.min(columns,size-1-index);
    }
    static boolean currentCard(Object card,Object source,Object bound) {
        return card!=null && card==source && card==bound;
    }
    static String describe(CharSequence title,CharSequence sub,CharSequence badge,int watched) {
        StringBuilder result=new StringBuilder(title==null || title.length()==0 ? "Video" : title);
        if (sub!=null && sub.length()>0) result.append(". ").append(sub);
        if (badge!=null && badge.length()>0) result.append(". ").append(badge);
        if (watched>0) result.append(". ").append(Math.min(watched,100)).append("% watched");
        return result.toString();
    }
    static int progress(long ms,long duration) {
        return duration<=0 ? 0 : (int)Math.min(100,100d*Math.max(0L,ms)/duration);
    }
    static String position(long ms,long duration,boolean live) {
        if (duration<=0) return live ? "Live" : ms<0 ? "—" : time(ms);
        return time(ms)+" / "+time(duration);
    }
    static String time(long ms) {
        long s = Math.max(0, ms/1000);
        return s>=3600 ? String.format(Locale.UK,"%d:%02d:%02d",s/3600,s/60%60,s%60)
                : String.format(Locale.UK,"%02d:%02d",s/60,s%60);
    }
}

/** A successful challenge grants one visit to one profile's settings only. */
final class SettingsAccess {
    private long generation;
    private String record;
    private Object account;
    long invalidate() {
        record=null;
        account=null;
        return ++generation;
    }
    boolean accept(long challenge,String verifiedRecord,Object verifiedAccount) {
        if (challenge!=generation) return false;
        generation++;
        record=verifiedRecord;
        account=verifiedAccount;
        return true;
    }
    boolean allowed(String password,Object currentAccount,boolean inSettings) {
        return password==null || (inSettings && currentAccount==account && password.equals(record));
    }
}
