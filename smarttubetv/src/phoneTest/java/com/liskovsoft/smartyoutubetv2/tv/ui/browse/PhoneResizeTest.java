package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import android.view.*;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneResizeTest {
    Activity host;PhoneScreen screen;ViewGroup feed;
    @Before public void init()throws Exception{
        host=Robolectric.buildActivity(Activity.class).get();host.getWindow().setContentView(new FrameLayout(host));
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);screen=ctor.newInstance(host);feed=(ViewGroup)field("feed");
    }
    Object field(String name)throws Exception{Field f=PhoneScreen.class.getDeclaredField(name);f.setAccessible(true);return f.get(screen);}
    @Test public void unlockingDuringFocusDispatchKeepsSiblingTraversalIntact() throws Exception {
        FrameLayout root=new FrameLayout(host);
        root.addView(screen);
        root.addView(new View(host));
        LinearLayout oldPanel=new LinearLayout(host);
        root.addView(oldPanel);
        host.setContentView(root);
        org.robolectric.util.ReflectionHelpers.setField(screen,"lockPanel",oldPanel);
        assertTrue(com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData.instance(host).isPasswordAccepted());
        root.dispatchWindowFocusChanged(true);
        assertEquals(View.GONE,oldPanel.getVisibility());
        assertNull(field("lockPanel"));
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertNull(oldPanel.getParent());
    }
    @Test public void notificationUnlockKeepsPlaybackUntilRealForegroundReturn() {
        host.setContentView(screen);
        android.os.PowerManager power=host.getSystemService(android.os.PowerManager.class);
        KeyguardManager guard=host.getSystemService(KeyguardManager.class);
        boolean[] ready={true};
        PlaybackView view=(PlaybackView)Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
            new Class[]{PlaybackView.class},(proxy,method,args)->{
                switch(method.getName()){
                    case "getPlayWhenReady": return ready[0];
                    case "setPlayWhenReady": ready[0]=(Boolean)args[0];return null;
                    case "isEngineInitialized": case "isEngineBlocked": return true;
                    default: return method.getReturnType()==boolean.class?false:null;
                }
            });
        PlaybackPresenter presenter=PlaybackPresenter.instance(host);
        presenter.setView(view);
        try{
            Shadows.shadowOf(power).setIsInteractive(false);
            assertTrue(PhoneScreen.keepOnLock(host));
            Shadows.shadowOf(power).setIsInteractive(true);
            Shadows.shadowOf(guard).setKeyguardLocked(true);
            assertTrue(PhoneScreen.keepOnLock(host));
            Shadows.shadowOf(guard).setKeyguardLocked(false);
            PhoneScreen.resumed(host);
            assertTrue("unfocused stop after unlock",PhoneScreen.keepOnLock(host));
            assertFalse("one transition only",PhoneScreen.keepOnLock(host));

            Shadows.shadowOf(guard).setKeyguardLocked(true);
            assertTrue(PhoneScreen.keepOnLock(host));
            view.setPlayWhenReady(false);
            Shadows.shadowOf(guard).setKeyguardLocked(false);
            PhoneScreen.resumed(host);
            assertFalse(PhoneScreen.keepOnLock(host));
            assertFalse(view.getPlayWhenReady());
            view.setPlayWhenReady(true);

            org.robolectric.util.ReflectionHelpers.setField(screen,"mini",new PhoneMini(host,()->{}));
            Shadows.shadowOf(guard).setKeyguardLocked(true);
            screen.onWindowFocusChanged(false);
            Shadows.shadowOf(guard).setKeyguardLocked(false);
            PhoneScreen.stopped(host,true);
            assertTrue(view.getPlayWhenReady());

            Shadows.shadowOf(guard).setKeyguardLocked(true);
            PhoneScreen.stopped(host,false);
            Shadows.shadowOf(guard).setKeyguardLocked(false);
            screen.onWindowFocusChanged(true);
            PhoneScreen.stopped(host,true);
            assertFalse("normal Home still pauses",view.getPlayWhenReady());
            PhoneScreen.resumed(host);
            assertFalse("never restart paused audio",view.getPlayWhenReady());
        }finally{
            presenter.setView(null);
            Shadows.shadowOf(power).setIsInteractive(true);
            Shadows.shadowOf(guard).setKeyguardLocked(false);
        }
    }
    @Test public void emptyLibraryShowsAvailableStorageBeforeFirstDownload()throws Exception{
        java.io.File volume=host.getNoBackupFilesDir();
        org.robolectric.shadows.ShadowStatFs.registerStats(volume,100,27,27);
        PhoneDownloads.Page page=PhoneDownloads.page(host,PhoneDownloads.Order.MANUAL);
        assertTrue(page.rows.isEmpty());
        assertEquals(0L,page.used);
        assertEquals(27L*org.robolectric.shadows.ShadowStatFs.BLOCK_SIZE,page.free);
    }
    @Test public void downloadsRootBackNeverOpensHiddenHome() throws Exception {
        host.setContentView(screen);
        PhoneTabs tabs=new PhoneTabs("7");
        org.robolectric.util.ReflectionHelpers.setField(screen,"navigation",tabs);
        org.robolectric.util.ReflectionHelpers.setField(screen,"page",PhoneTabs.DOWNLOADS);
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page origin=pages.visit(PhoneTabs.DOWNLOADS,"");
        Method toolbar=PhoneScreen.class.getDeclaredMethod("downloadsToolbar");
        toolbar.setAccessible(true);
        toolbar.invoke(screen);
        ViewGroup header=(ViewGroup)field("header");
        header.getChildAt(header.getChildCount()-1).performClick();
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        java.util.ArrayList<View> options=new java.util.ArrayList<>();
        menu.getWindow().getDecorView().findViewsWithText(options,"Settings",View.FIND_VIEWS_WITH_TEXT);
        assertFalse(options.isEmpty());
        menu.dismiss();
        assertFalse(PhoneScreen.back(host));
        ((ViewGroup)field("header")).getChildAt(0).performClick();
        assertSame(origin,pages.current);
        assertFalse(pages.hasParent());
    }

    Video sample(int i){
        Video v=Video.from(String.format(Locale.ROOT,"v%010d",i));
        v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
        v.title="Synthetic "+i;
        return v;
    }
    void measure(View item,int width){
        item.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        item.layout(0,0,width,item.getMeasuredHeight());
    }
    @Test public void sponsorRefreshSurvivesDownloadListRebuilds() throws Exception {
        Map<String,PhoneDownloads.Job> jobs=org.robolectric.util.ReflectionHelpers.getStaticField(PhoneDownloads.class,"active");
        String owner=com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore.owner()+":";
        Method render=PhoneScreen.class.getDeclaredMethod("filterDownloads");
        render.setAccessible(true);
        try{
            jobs.put(owner+"repair",PhoneDownloads.Job.REPAIR);
            jobs.put(owner+"refresh1",PhoneDownloads.Job.SPONSOR);
            jobs.put(owner+"refresh2",PhoneDownloads.Job.SPONSOR);
            jobs.put(owner+"automatic",PhoneDownloads.Job.DETAILS);
            jobs.put(owner+"transfer",PhoneDownloads.Job.DOWNLOAD);
            jobs.put("foreign:refresh",PhoneDownloads.Job.SPONSOR);
            for(String key:new String[]{"refresh1","refresh2"}){
                render.invoke(screen);
                TextView status=(TextView)field("transfer");
                assertEquals("Active refresh must be visible before the next poll",View.VISIBLE,status.getVisibility());
                assertEquals("Updating SponsorBlock…",status.getText().toString());
                jobs.remove(owner+key);
            }
            render.invoke(screen);
            assertEquals("Repairing download…",((TextView)field("transfer")).getText().toString());
            jobs.remove(owner+"repair");
            render.invoke(screen);
            assertEquals(View.GONE,((TextView)field("transfer")).getVisibility());
            jobs.remove(owner+"automatic");
            render.invoke(screen);
            assertEquals(View.GONE,((TextView)field("transfer")).getVisibility());
        }finally{
            for(String key:new String[]{"refresh1","refresh2","automatic","transfer","repair"})jobs.remove(owner+key);
            jobs.remove("foreign:refresh");
        }
    }

    @Test @Config(qualifiers="de-w280dp-h570dp-port-mdpi")
    public void germanSponsorRefreshFitsLargeText() throws Exception {
        verifyRefreshLabel("SponsorBlock wird aktualisiert…");
    }
    @Test @Config(qualifiers="ar-w280dp-h570dp-port-mdpi")
    public void arabicSponsorRefreshFitsLargeText() throws Exception {
        verifyRefreshLabel("جارٍ تحديث SponsorBlock…");
    }
    private void verifyRefreshLabel(String expected) throws Exception {
        Map<String,PhoneDownloads.Job> jobs=org.robolectric.util.ReflectionHelpers.getStaticField(PhoneDownloads.class,"active");
        String key=com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.DownloadStore.owner()+":refreshTest";
        jobs.put(key,PhoneDownloads.Job.SPONSOR);
        try{
            Method render=PhoneScreen.class.getDeclaredMethod("filterDownloads");
            render.setAccessible(true);
            render.invoke(screen);
            TextView status=(TextView)field("transfer");
            status.setTextSize(34);
            measure((View)status.getParent(),260);
            assertEquals(expected,status.getText().toString());
            assertTrue(status.getHeight()>=48);
            assertTrue(status.getLayout().getHeight()<=status.getHeight()-status.getPaddingTop()-status.getPaddingBottom());
            assertNull(status.getEllipsize());
            Method bind=PhoneScreen.class.getDeclaredMethod("bindDownloadStatus");
            bind.setAccessible(true);
            bind.invoke(screen);
            assertFalse(status.isLayoutRequested());
            jobs.remove(key);
            bind.invoke(screen);
            assertEquals(View.GONE,status.getVisibility());
        }finally{jobs.remove(key);}
    }

    @Test public void browseTabsKeepTouchTargetsWithOptionalDestinations()throws Exception{
        Field navigation=PhoneScreen.class.getDeclaredField("navigation");
        navigation.setAccessible(true);navigation.set(screen,new PhoneTabs("0,11,1,13,12"));
        Method tabs=PhoneScreen.class.getDeclaredMethod("tabs");tabs.setAccessible(true);tabs.invoke(screen);
        ViewGroup nav=(ViewGroup)field("nav");
        nav.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(56,View.MeasureSpec.EXACTLY));
        nav.layout(0,0,360,56);
        assertEquals(View.VISIBLE,nav.getVisibility());
        assertEquals("Shorts",nav.getChildAt(1).getContentDescription());
        assertEquals("Trending",nav.getChildAt(3).getContentDescription());
        assertEquals("Profile",nav.getChildAt(4).getContentDescription());
        for(int i=0;i<nav.getChildCount();i++){
            assertTrue(nav.getChildAt(i).getWidth()>=48 && nav.getChildAt(i).getHeight()>=48);
        }
    }
    @Test public void optionalTabsHighlightOnlyTheActiveIcon() throws Exception {
        org.robolectric.util.ReflectionHelpers.setField(screen,"navigation",new PhoneTabs("11,12,13"));
        Method tabs=PhoneScreen.class.getDeclaredMethod("tabs");
        tabs.setAccessible(true);
        ViewGroup nav=(ViewGroup)field("nav");
        for(int selected=0;selected<3;selected++){
            org.robolectric.util.ReflectionHelpers.setField(screen,"page",11+selected);
            tabs.invoke(screen);
            for(int i=0;i<3;i++){
                ViewGroup button=(ViewGroup)nav.getChildAt(i);
                View icon=button.getChildAt(0);
                assertEquals(i==selected,button.isSelected());
                assertEquals(i==selected,icon.getBackground()!=null);
                assertEquals(24,icon.getLayoutParams().width-icon.getPaddingLeft()-icon.getPaddingRight());
            }
        }
    }
    @Test public void allEightTabsKeepTouchTargetsAndRevealSelection()throws Exception{
        Field navigation=PhoneScreen.class.getDeclaredField("navigation");
        navigation.setAccessible(true);
        navigation.set(screen,new PhoneTabs("0,1,2,3,7,11,12,13"));
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);
        page.setInt(screen,PhoneTabs.TRENDING);
        Method tabs=PhoneScreen.class.getDeclaredMethod("tabs");tabs.setAccessible(true);tabs.invoke(screen);
        HorizontalScrollView strip=(HorizontalScrollView)field("navStrip");
        ViewGroup nav=(ViewGroup)field("nav");
        for(int width:new int[]{320,720,360}){
            strip.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(52,View.MeasureSpec.EXACTLY));
            strip.layout(0,0,width,52);
            assertEquals(8,nav.getChildCount());
            for(int i=0;i<8;i++)assertTrue(nav.getChildAt(i).getWidth()>=48);
            assertTrue(nav.getChildAt(7).isSelected());
            assertTrue(nav.getChildAt(7).getBackground() instanceof android.graphics.drawable.ColorDrawable);
            assertTrue(nav.getChildAt(7).getRight()<=strip.getScrollX()+width);
        }
    }

    @Test public void watchOnTvGivesDirectCodeEntryAndTracksPairing()throws Exception{
        MobileSettingsPages panel=new MobileSettingsPages(host);
        Field settings=PhoneScreen.class.getDeclaredField("settingsPages");
        settings.setAccessible(true);
        settings.set(screen,panel);
        panel.root(new FrameLayout(host));
        try{
            Method tv=PhoneScreen.class.getDeclaredMethod("watchOnTV");tv.setAccessible(true);
            tv.invoke(screen);
            View decor=panel.getWindow().getDecorView();
            TextView options=decor.findViewWithTag("pairing-options");
            assertEquals("Pairing options",options.getText());
            ArrayList<View> rows=new ArrayList<>();
            decor.findViewsWithText(rows,RemoteSetup.TV_CODE,View.FIND_VIEWS_WITH_TEXT);
            assertEquals(1,rows.size());
            ((View)rows.get(0).getParent()).performClick();
            Dialog number=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotSame(panel,number);
            assertTrue(number.isShowing());
            number.dismiss();
            NearbyLink.wifiPrefs(host).edit().putString("peer","fixture").apply();
            panel.onWindowFocusChanged(true);
            assertEquals("Manage TV",options.getText());
            NearbyLink.wifiPrefs(host).edit().remove("peer").apply();
            panel.onWindowFocusChanged(true);
            assertEquals("Pairing options",options.getText());
        }finally{
            NearbyLink.wifiPrefs(host).edit().remove("peer").apply();
            panel.dismiss();
        }
    }

    @Test public void narrowChannelLineKeepsViewsAndAgeTogether(){
        TextView channel=new TextView(host), stats=new TextView(host);
        channel.setText("A very long channel name that would otherwise hide the stats");
        channel.setTextSize(13);stats.setTextSize(12);
        CardByline line=new CardByline(channel,stats);
        line.bind(new CardMetadata("Creator","14K views","","5 hours ago"));
        measure(line,190);
        assertEquals(channel.getTop()+channel.getBaseline(),stats.getTop()+stats.getBaseline());
        assertTrue(channel.getRight()<=stats.getLeft());
        assertTrue(stats.getRight()<=190);
        assertTrue(stats.getText().toString().contains("∙ 14K views ∙ 5"));
        assertEquals(1,stats.getLineCount());
        line.bind(new CardMetadata("Creator",null,null));
        measure(line,190);
        assertEquals(View.GONE,stats.getVisibility());
        assertTrue(channel.getWidth()>=189);
    }
    @Test public void homeReflowsAroundVisibleVideoWithoutReplacingCards() throws Exception {
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        for(int i=0;i<24;i++){
            View item=new View(host);
            item.setTag("video"+i);
            item.setMinimumHeight(270);
            feed.addView(item,new PhoneFeedLayout.Card());
        }
        ScrollView scroll=(ScrollView)field("scroll");
        View anchor=feed.getChildAt(6);
        boolean initial=true;
        for(int width:new int[]{400,800,1280,400}){
            screen.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
            screen.layout(0,0,width,800);
            if(initial){scroll.scrollTo(0,anchor.getTop()+27);initial=false;}
            int columns=width==400?1:width==800?2:3;
            assertEquals(width/columns,feed.getChildAt(0).getWidth());
            assertEquals(270,feed.getChildAt(columns).getTop());
            assertEquals(27,scroll.getScrollY()-anchor.getTop());
        }
    }

    @Test public void homeAspectAfterResize()throws Exception{
        Method card=PhoneScreen.class.getDeclaredMethod("card",Video.class,boolean.class);
        card.setAccessible(true);card.invoke(screen,sample(1),false);
        ViewGroup item=(ViewGroup)feed.getChildAt(0);View frame=item.getChildAt(0);
        ArrayList<View> buttons=new ArrayList<>();
        item.findViewsWithText(buttons,"Add to queue",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertTrue(buttons.isEmpty());
        item.findViewsWithText(buttons,"Options for",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertEquals(1,buttons.size());
        measure(item,360);assertEquals(frame.getWidth()*9/16,frame.getHeight());
        measure(item,640);assertEquals("resized height for width "+frame.getWidth(),frame.getWidth()*9/16,frame.getHeight());
    }
    @Test public void downloadRefreshOnlyRebuildsChangedCards() throws Exception {
        java.util.List<Video> saved=(java.util.List<Video>)field("downloads");
        Method render=PhoneScreen.class.getDeclaredMethod("renderDownloads");
        render.setAccessible(true);
        for(int i=0;i<20;i++)saved.add(sample(i));
        render.invoke(screen);
        List<View> original=new ArrayList<>();
        for(int i=0;i<20;i++)original.add(feed.findViewWithTag(saved.get(i).videoId));
        saved.clear();
        for(int i=0;i<20;i++)saved.add(sample(i));
        saved.get(5).title="Updated title";
        render.invoke(screen);
        int reused=0;
        for(int i=0;i<20;i++){
            View after=feed.findViewWithTag(saved.get(i).videoId);
            assertNotNull(after);
            if(i==5)assertNotSame(original.get(i),after);
            if(after==original.get(i))reused++;
        }
        assertEquals(19,reused);
    }

    @Test public void clearSearchKeepsTheFieldAndDestination() throws Exception {
        Method open=PhoneScreen.class.getDeclaredMethod("openSearch");
        open.setAccessible(true);
        open.invoke(screen);
        EditText input=(EditText)field("searchInput");
        ViewGroup box=(ViewGroup)input.getParent();
        View clear=box.getChildAt(1);
        input.setText("dogs");
        assertEquals(View.VISIBLE,clear.getVisibility());
        clear.performClick();
        assertEquals("",input.getText().toString());
        assertSame(input,field("searchInput"));
        assertEquals(View.GONE,clear.getVisibility());
    }

    @Test public void profileLinksHaveLeadingIconsAndTouchTargets()throws Exception{
        PhonePages pages=(PhonePages)field("pages");
        Method profile=PhoneScreen.class.getDeclaredMethod("profilePage",PhonePages.Page.class);
        profile.setAccessible(true);
        profile.invoke(screen,pages.visit(PhoneTabs.PROFILE,""));
        Set<String> links=new HashSet<>(Arrays.asList("Account settings","Downloads","Subscriptions","Shorts"));
        for(int i=0;i<feed.getChildCount();i++){
            if(!(feed.getChildAt(i) instanceof TextView))continue;
            TextView row=(TextView)feed.getChildAt(i);
            if(!links.remove(row.getText().toString()))continue;
            assertNotNull(row.getText().toString(),row.getCompoundDrawablesRelative()[0]);
            assertTrue(row.isClickable() && row.getMinHeight()>=48);
        }
        assertTrue(links.toString(),links.isEmpty());
        assertEquals("YourTube",host.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.app_name));
    }

    @Test public void castOneClickTarget()throws Exception{
        View icon=(View)field("cast"),slot=(View)field("castSlot");
        assertSame(slot,icon.getParent());
        assertEquals(1,(slot.isClickable()?1:0)+(icon.isClickable()?1:0));
    }
    @Test public void nearbyButtonsFitSmallWindowAtLargeText(){
        assertEquals("app.yourtube.mobile",host.getPackageName());
        float scale=host.getResources().getConfiguration().fontScale;
        host.getResources().getConfiguration().fontScale=2f;
        try {
        YourTubeDialog d=new YourTubeDialog.Builder(host).setTitle("Link TV?")
             .setNeutralButton("Cast only",null).setNegativeButton("Cancel",null).setPositiveButton("Enable link",null).show();
        Button button=d.getButton(Dialog.BUTTON_POSITIVE);
        ViewGroup row=(ViewGroup)button.getParent();
        measure(row,260);
        int w=button.getWidth(),h=button.getHeight();
        d.dismiss();assertTrue("Enable link measured "+w+" by "+h,w>=48 && h>=48);
        }finally{host.getResources().getConfiguration().fontScale=scale;}
    }

    @Test public void browseQueueLeavesRoomForTabsAfterResize()throws Exception{
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queue=com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        queue.clear();
        try{
            for(int i=0;i<10;i++)queue.schedule(sample(i),false);
            queue.setCurrent(queue.getAll().get(3));
            int width=View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY);
            screen.measure(width,View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));screen.layout(0,0,360,800);
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);expand.invoke(screen,true);
            View nav=(View)field("nav");
            screen.measure(width,View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));screen.layout(0,0,360,800);
            assertTrue(nav.getBottom()<=800 && nav.getHeight()>=48);
            screen.measure(width,View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY));screen.layout(0,0,360,360);
            assertTrue("nav top "+nav.getTop()+" bottom "+nav.getBottom()+" in height 360",nav.getBottom()<=360 && nav.getHeight()>=48);
        }finally{queue.clear();}
    }

    @Test @SuppressWarnings("unchecked")
    public void retryFilteredHomeBypassesFreshCache() throws Exception {
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);
        page.setInt(screen,0);
        PhonePages.Page home=((PhonePages)field("pages")).visit(0,"");
        ((FeedOptions)field("options")).f.shorts=true;
        Video row=sample(0);
        row.isShorts=true;
        ((List<Video>)field("videos")).add(row);
        Method render=PhoneScreen.class.getDeclaredMethod("renderWindow");
        render.setAccessible(true);
        render.invoke(screen);
        assertTrue(((List<?>)field("visibleFeed")).isEmpty());

        android.net.ConnectivityManager cm=host.getSystemService(android.net.ConnectivityManager.class);
        org.robolectric.shadows.ShadowConnectivityManager manager=Shadows.shadowOf(cm);
        manager.setActiveNetworkInfo(org.robolectric.shadows.ShadowNetworkInfo.newInstance(
                android.net.NetworkInfo.DetailedState.CONNECTED,android.net.ConnectivityManager.TYPE_WIFI,0,true,true));
        android.net.NetworkCapabilities wifi=org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
        Shadows.shadowOf(wifi).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI);
        Shadows.shadowOf(wifi).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        manager.setNetworkCapabilities(cm.getActiveNetwork(),wifi);
        assertFalse(PhoneOffline.disconnected(host));

        io.reactivex.schedulers.TestScheduler paused=new io.reactivex.schedulers.TestScheduler();
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previous=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        try {
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->paused);
            home.feed.fetchedAt=android.os.SystemClock.elapsedRealtime();
            assertNull(field("loading"));
            assertTrue(feed.getChildAt(0).performClick());
            assertEquals(1,home.items.size());
            assertNotNull("Explicit Retry must schedule a fresh load",field("loading"));
        } finally {
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous);
            io.reactivex.disposables.Disposable d=(io.reactivex.disposables.Disposable)field("loading");
            if(d!=null)d.dispose();
        }
    }

    @Test public void offlineHomeOpensSavedVideosEvenWithDownloadsTabHidden() throws Exception {
        Shadows.shadowOf(host.getSystemService(android.net.ConnectivityManager.class)).clearAllNetworks();
        org.robolectric.util.ReflectionHelpers.setField(screen,"navigation",new PhoneTabs("0,1"));
        String owner=DownloadStore.owner(), id="offline0001";
        java.io.File dir=DownloadStore.directory(host,owner);
        assertTrue(dir.isDirectory() || dir.mkdirs());
        assertTrue(new java.io.File(dir,id+".mp4").createNewFile());
        try(java.io.FileWriter index=new java.io.FileWriter(new java.io.File(dir,id+".json"))){
            index.write(new org.json.JSONObject().put("scope",owner).put("title","Saved offline")
                    .put("segments",new org.json.JSONArray()).toString());
        }

        PhonePages pages=(PhonePages)field("pages");
        Method display=PhoneScreen.class.getDeclaredMethod("display",PhonePages.Page.class,boolean.class);
        display.setAccessible(true);
        display.invoke(screen,pages.visit(0,""),false);
        ArrayList<View> actions=new ArrayList<>();
        feed.findViewsWithText(actions,host.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.yt_offline_downloads),
                View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1,actions.size());
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previous=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        try{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->io.reactivex.schedulers.Schedulers.trampoline());
            assertTrue(actions.get(0).performClick());
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(PhoneTabs.DOWNLOADS,pages.current.number);
            assertNotNull(feed.findViewWithTag(id));
            Video item=(Video)((List<?>)field("downloads")).get(0);
            assertTrue(item.playDownload);
            assertEquals("Saved offline",item.title);
            assertNotNull(item.offlineSegments);
        }finally{io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous);}
    }

    @Test public void retryKeepsTheSearchDraftUntilNavigation() throws Exception {
        Shadows.shadowOf(host.getSystemService(android.net.ConnectivityManager.class)).clearAllNetworks();
        PhonePages pages=(PhonePages)field("pages");
        Method display=PhoneScreen.class.getDeclaredMethod("display",PhonePages.Page.class,boolean.class);
        display.setAccessible(true);
        PhonePages.Page page=pages.visit(0,"submitted");
        display.invoke(screen,page,false);
        assertEquals(Boolean.TRUE,field("waitingForNetwork"));
        EditText draft=(EditText)field("searchInput");
        draft.setText("draft query");
        draft.setSelection(3);
        display.invoke(screen,page,true);
        assertSame(draft,field("searchInput"));
        assertEquals("draft query",draft.getText().toString());
        assertEquals(3,draft.getSelectionStart());
        assertEquals("submitted",field("query"));
        display.invoke(screen,pages.visit(0,""),false);
        assertNull(field("searchInput"));
    }

    private MediaItem libraryItem(String id,String browse,String title,String badge,String subtitle){
        Video item=sample(0);
        item.playlistId=id;
        item.channelId=browse;
        item.title=title;
        item.badge=badge;
        item.secondTitle=subtitle;
        return SimpleMediaItem.from(item);
    }

    @Test public void playlistCoversUseLibraryIdsAndNeverGuessTotalsFromDatesOrViews(){
        assertEquals(R.drawable.phone_watch_like,PhonePlaylistBadge.icon(libraryItem("LL",null,"Likes",null,null)));
        assertEquals(R.drawable.yt_action_later,PhonePlaylistBadge.icon(libraryItem(null,"VLWL","Later",null,null)));
        assertEquals(R.drawable.yt_action_next,PhonePlaylistBadge.icon(libraryItem("PLcustom",null,"Watch Later","76",null)));
        assertEquals(R.drawable.phone_playlist_podcast,PhonePlaylistBadge.icon(libraryItem("PLshow",null,"Show","432 episodes",null)));
        assertEquals(R.drawable.yt_action_next,PhonePlaylistBadge.icon(libraryItem("PLclips",null,"Podcast clips","76 videos",null)));
        assertEquals("1,234",PhonePlaylistBadge.count(libraryItem("LL",null,"Likes","1,234 videos",null)));
        assertEquals("76",PhonePlaylistBadge.count(libraryItem("PL",null,"Sleep",null,"Private \u00b7 76 videos")));
        assertEquals("",PhonePlaylistBadge.count(libraryItem("PL",null,"2025 Mix","4:01","2025 \u00b7 432 views")));
    }

    @Test public void localizedPlaylistTotalsRequireVideoUnitsOutsideTheNumericBadge(){
        assertEquals("42",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","42\u00a0vidéos",null)));
        assertEquals("٣٢",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","\u200f٣٢ فيديو",null)));
        assertEquals("٢٣",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","\u200f٢٣\u200f",null)));
        MediaItem episodes=libraryItem("PL",null,"Mix","12 Folgen",null);
        assertEquals("12",PhonePlaylistBadge.count(episodes));
        assertEquals(R.drawable.phone_playlist_podcast,PhonePlaylistBadge.icon(episodes));
        assertEquals("1.245",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix",null,"Privado · 1.245 vídeos")));
        assertEquals("17",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","17 本の動画",null)));
        assertEquals("",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","1:42","2025 · 42 vues")));
        assertEquals("",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","٢٣ مشاهدة","٣٢")));
        assertEquals("",PhonePlaylistBadge.count(libraryItem("PL",null,"Mix","15:42 vidéos","42 views")));
    }

    @Test public void profileAndAllPlaylistsShareCentredAndCornerCounts()throws Exception{
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"");
        LinearLayout cards=new LinearLayout(host);
        new HorizontalScrollView(host).addView(cards);
        List<MediaItem> items=Arrays.asList(libraryItem(null,"VLLL","Liked videos","257",null),
                libraryItem("WL",null,"Watch Later",null,"116 videos"),
                libraryItem("PL1",null,"Sleep","76",null),
                libraryItem("PL2",null,"History Podcast","432 episodes",null));
        Method show=PhoneScreen.class.getDeclaredMethod("profileCards",PhonePages.Page.class,LinearLayout.class,List.class,boolean.class);
        show.setAccessible(true);
        show.invoke(screen,profile,cards,items,true);
        Method row=PhoneScreen.class.getDeclaredMethod("playlistRow",MediaItem.class);
        row.setAccessible(true);
        for(MediaItem item:items)row.invoke(screen,item);
        assertEquals(4,cards.getChildCount());
        String[] counts={"257","116","76","432"};
        for(ViewGroup list:new ViewGroup[]{cards,feed}){
            for(int i=0;i<4;i++){
                ViewGroup tile=(ViewGroup)list.getChildAt(i);
                measure(tile,list==cards?168:360);
                ViewGroup cover=(ViewGroup)tile.getChildAt(0);
                TextView badge=(TextView)cover.getChildAt(cover.getChildCount()-1);
                assertEquals(counts[i],badge.getText().toString());
                assertNotNull(badge.getCompoundDrawablesRelative()[i<2?1:0]);
                assertTrue(badge.getWidth()>0 && badge.getHeight()<=cover.getHeight());
                if(i<2){
                    assertEquals(cover.getWidth()/2,badge.getLeft()+badge.getWidth()/2,1);
                    assertEquals(cover.getHeight()/2,badge.getTop()+badge.getHeight()/2,1);
                }else{
                    assertEquals(6,cover.getWidth()-badge.getRight());
                    assertEquals(6,cover.getHeight()-badge.getBottom());
                }
            }
        }
    }

    @Test public void sameTitlePlaylistsKeepTheirOwnHeaderOnBack() throws Exception {
        Shadows.shadowOf(host.getSystemService(android.net.ConnectivityManager.class)).clearAllNetworks();
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page results=pages.visit(2,"");
        Method row=PhoneScreen.class.getDeclaredMethod("playlistRow",com.liskovsoft.mediaserviceinterfaces.data.MediaItem.class);
        row.setAccessible(true);
        for(int i=0;i<3;i++){
            Video list=sample(i);
            list.cardImageUrl=null;
            list.title=i<2?"Mix":"Other";
            list.playlistId="PL"+i;
            row.invoke(screen,com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem.from(list));
        }
        View first=feed.getChildAt(0),second=feed.getChildAt(1),third=feed.getChildAt(2);
        first.performClick();
        PhonePages.Page one=pages.current;
        second.performClick();
        PhonePages.Page two=pages.current;
        assertNotSame(one,two);
        third.performClick();
        ViewGroup panel=(ViewGroup)field("channelPanel");
        assertEquals("Other",((TextView)panel.getChildAt(1)).getText().toString());
        assertTrue(panel.getChildAt(0).performClick());
        assertSame(two,pages.current);
        assertEquals("Mix",((TextView)panel.getChildAt(1)).getText().toString());
        assertTrue(panel.getChildAt(0).performClick());
        assertSame(one,pages.current);
        assertSame(results,pages.back(2));
    }

    @Test public void earlyUnsubscribeIsNotCancelledWhenFirstUploadsArrive() throws Exception {
        PhonePages.Page page=((PhonePages)field("pages")).visit(PhonePages.UPLOADS,"cursor");
        page.channel=new PhoneChannelHeader.Data("UCoriginal","Creator",null,false);
        page.channel.fromSubscriptions=true;
        PhoneChannelHeader header=new PhoneChannelHeader(host,false,false);
        header.subscription(true,v->{});
        header.getChildAt(3).setEnabled(false);
        org.robolectric.util.ReflectionHelpers.setField(screen,"channelHeader",header);
        io.reactivex.disposables.Disposable pending=io.reactivex.disposables.Disposables.empty();
        org.robolectric.util.ReflectionHelpers.setField(screen,"channelStatus",pending);
        Video item=sample(5);
        item.channelId="UCoriginal";
        item.author="Creator";
        ((List<Video>)field("videos")).add(item);
        Method resolve=PhoneScreen.class.getDeclaredMethod("resolveSubscriptionChannel",PhonePages.Page.class);
        resolve.setAccessible(true);
        resolve.invoke(screen,page);
        assertFalse(pending.isDisposed());
        assertNull(page.channel.videoId);
        assertEquals("UCoriginal",page.channel.id);
        assertTrue(header.changingSubscription());
        pending.dispose();
        header.getChildAt(3).setEnabled(true);
        item.channelId="UCdifferent";
        resolve.invoke(screen,page);
        assertEquals("UCoriginal",page.channel.id);
        assertNull(page.channel.videoId);
    }

    @Test public void restoringVideoResolvedChannelRefreshesSubscriptionWithoutReloadingCards() throws Exception {
        android.net.ConnectivityManager cm=host.getSystemService(android.net.ConnectivityManager.class);
        org.robolectric.shadows.ShadowConnectivityManager manager=Shadows.shadowOf(cm);
        manager.setActiveNetworkInfo(org.robolectric.shadows.ShadowNetworkInfo.newInstance(
                android.net.NetworkInfo.DetailedState.CONNECTED,android.net.ConnectivityManager.TYPE_WIFI,0,true,true));
        android.net.NetworkCapabilities wifi=org.robolectric.shadows.ShadowNetworkCapabilities.newInstance();
        Shadows.shadowOf(wifi).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI);
        Shadows.shadowOf(wifi).addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
        manager.setNetworkCapabilities(cm.getActiveNetwork(),wifi);
        assertFalse(PhoneOffline.disconnected(host));
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page channel=pages.visit(4,"video:abcdefghijk");
        channel.channel=new PhoneChannelHeader.Data("UCcreator","Creator",null,false);
        channel.channel.videoId="abcdefghijk";
        channel.items.add(sample(0));
        pages.visit(4,"UCother");
        Method display=PhoneScreen.class.getDeclaredMethod("display",PhonePages.Page.class);
        display.setAccessible(true);
        io.reactivex.schedulers.TestScheduler paused=new io.reactivex.schedulers.TestScheduler();
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previous=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        try {
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->paused);
            display.invoke(screen,pages.back(0));
            assertSame(channel,pages.current);
            assertEquals("video:abcdefghijk",channel.query);
            assertNull(field("loading"));
            assertNotNull("The new header needs the current subscription state",field("channelStatus"));
        } finally {
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous);
            for(String name:new String[]{"channelStatus","channelRequest","branding","loading"}){
                io.reactivex.disposables.Disposable d=(io.reactivex.disposables.Disposable)field(name);
                if(d!=null)d.dispose();
            }
        }
    }

    @Test public void expandedQueueKeepsRowsReachableWithCastTransportAfterRotation() throws Exception {
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queue=
                com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        queue.clear();
        try {
            for(int i=0;i<6;i++)queue.schedule(sample(i),false);
            // Hold the space used by the 54dp cast controls and the 28dp timeline.
            ViewGroup transport=(ViewGroup)field("transport");
            transport.addView(new View(host),-1,54);
            transport.addView(new View(host),-1,28);
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);
            expand.invoke(screen,true);
            View nav=(View)field("nav"),header=(View)field("header");
            ScrollView rows=(ScrollView)field("queueScroll");
            ViewGroup channels=(ViewGroup)field("channelPanel");
            channels.addView(new View(host),-1,54);
            ViewGroup search=(ViewGroup)field("searchPanel");
            EditText draft=new EditText(host);
            draft.setText("search draft");
            search.addView(draft,-1,58);
            for(int h:new int[]{800,360,336,800,336,800,336,800}){
                // 336dp models a 360dp landscape display with a 24dp status bar.
                if(h==800 && rows.getHeight()>0){
                    if(channels.getVisibility()==View.VISIBLE)search.setVisibility(View.VISIBLE);
                    channels.setVisibility(View.VISIBLE);
                }
                int w=h<=360?800:360;
                screen.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                screen.layout(0,0,w,h);
                assertEquals(View.VISIBLE,rows.getVisibility());
                assertEquals(h==336?View.GONE:View.VISIBLE,header.getVisibility());
                if(channels.getVisibility()==View.VISIBLE)
                    assertEquals(h==336?0:54,channels.getHeight());
                if(search.getVisibility()==View.VISIBLE){
                    assertEquals(h==336?0:58,search.getHeight());
                    assertEquals("search draft",draft.getText().toString());
                }
                assertTrue(rows.getHeight()>=48);
                assertTrue(rows.canScrollVertically(1));
                assertTrue(nav.getBottom()<=h && nav.getHeight()>=48);
            }
            for(int h:new int[]{240,800}){
                screen.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                screen.layout(0,0,800,h);
                assertEquals(View.VISIBLE,rows.getVisibility());
                assertTrue(rows.getHeight()>=48);
                assertEquals(h==240?0:82,transport.getHeight());
            }
        } finally {queue.clear();}
    }

    @Test @SuppressWarnings("unchecked")
    public void delayedHomeFeedbackUpdatesCachedHomeWithoutChangingTheOpenChannel() throws Exception {
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page home=pages.visit(0,"");
        Video rejected=sample(1),sibling=sample(2),other=sample(3);
        rejected.channelId=sibling.channelId="UCcreator";
        other.channelId="UCother";
        Collections.addAll(home.items,rejected,sibling,other);
        PhonePages.Page channel=pages.visit(4,"UCcreator");
        List<Video> live=(List<Video>)field("videos");
        Collections.addAll(live,rejected,sibling);
        Method done=PhoneScreen.class.getDeclaredMethod("completeFeedback",
                String.class,PhonePages.Page.class,Video.class,boolean.class);
        done.setAccessible(true);
        done.invoke(screen,"different-account",home,rejected,true);
        assertEquals(3,home.items.size());
        done.invoke(screen,field("owner"),home,rejected,false);
        assertEquals(Arrays.asList(sibling,other),home.items);
        done.invoke(screen,field("owner"),home,rejected,true);
        assertEquals(Arrays.asList(rejected,sibling),live);
        assertSame(channel,pages.current);
        assertEquals(Collections.singletonList(other),pages.back(0).items);
    }

    @Test public void avatarHasAnIndependentTouchTargetInsideTheVideo() throws Exception {
        Method card=PhoneScreen.class.getDeclaredMethod("card",Video.class,boolean.class);
        card.setAccessible(true);
        card.invoke(screen,sample(1),false);
        ViewGroup item=(ViewGroup)feed.getChildAt(0);
        // Android posts clicks to the window's handler. Detached cards retain them until attach.
        feed.removeView(item);
        Activity window=Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout content=new FrameLayout(window);
        window.setContentView(content);
        content.addView(item,new FrameLayout.LayoutParams(-1,-2));
        for(int width:new int[]{320,360}){
            item.setLayoutParams(new FrameLayout.LayoutParams(width,-2));
            measure(item,width);
            ArrayList<View> buttons=new ArrayList<>();
            item.findViewsWithText(buttons,"Open channel",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertEquals(1,buttons.size());
            View target=buttons.get(0);
            assertTrue(target.isClickable() && target.getHeight()>=48 && target.getWidth()>=48);
            int[] hits=new int[2];
            target.setOnClickListener(v->hits[0]++);
            item.setOnClickListener(v->hits[1]++);
            android.graphics.Rect r=new android.graphics.Rect(0,0,target.getWidth(),target.getHeight());
            item.offsetDescendantRectToMyCoords(target,r);
            for(int y:new int[]{r.centerY(),r.centerY()-21,24}){
                for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                    MotionEvent e=MotionEvent.obtain(1,2,action,r.centerX(),y,0);
                    assertTrue(item.dispatchTouchEvent(e));
                    e.recycle();
                }
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            }
            assertArrayEquals(new int[]{2,1},hits);
        }
    }

    @Test public void queueKeepsTheSameRowThroughSplitScreenResize()throws Exception{
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queue=com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        queue.clear();
        try{
            for(int i=0;i<32;i++)queue.schedule(sample(i),false);
            queue.setCurrent(queue.getAll().get(0));
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);
            expand.invoke(screen,true);
            ViewGroup rows=(ViewGroup)field("queueRows");
            ScrollView scroll=(ScrollView)field("queueScroll");
            int initialHeight=0;
            for(int width:new int[]{800,360,800,800}){
                screen.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(740,View.MeasureSpec.EXACTLY));
                screen.layout(0,0,width,740);
                int rowHeight=rows.getChildAt(0).getHeight();
                assertTrue(rowHeight>0);
                if(initialHeight==0){
                    scroll.scrollTo(0,20*rowHeight+8);
                    initialHeight=rowHeight;
                    Method refresh=PhoneScreen.class.getDeclaredMethod("queue");
                    refresh.setAccessible(true);
                    refresh.invoke(screen);
                }
                if(width==360)assertEquals(20*rowHeight+Math.round(8f*rowHeight/initialHeight),scroll.getScrollY());
                assertEquals(20,scroll.getScrollY()/rowHeight);
            }
        }finally{queue.clear();}
    }

    @Test public void guestHistorySearchUsesGeneralSearch()throws Exception{
        Method show=PhoneScreen.class.getDeclaredMethod("show",int.class,String.class);
        show.setAccessible(true);
        show.invoke(screen,3,"");
        Method search=PhoneScreen.class.getDeclaredMethod("search");
        search.setAccessible(true);
        search.invoke(screen);
        assertEquals("Search YouTube",((EditText)field("searchInput")).getHint().toString());
        host.setContentView(screen);
        assertTrue(PhoneScreen.back(host));
        assertNull(field("searchInput"));
        assertEquals(3,field("page"));
        search.invoke(screen);
        ((EditText)field("searchInput")).onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        assertNull(field("searchInput"));
        assertEquals(3,field("page"));
    }
}
