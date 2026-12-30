package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.*;
import android.view.*;
import android.widget.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import io.reactivex.Observable;
import io.reactivex.plugins.RxJavaPlugins;
import io.reactivex.schedulers.TestScheduler;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.LooperMode;
import java.util.*;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class AnchorCheckRegressionTest {
    Activity host;PhoneScreen screen;ViewGroup feed;
    @Before public void init()throws Exception{
        host=Robolectric.buildActivity(Activity.class).get();host.getWindow().setContentView(new FrameLayout(host));
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);screen=ctor.newInstance(host);feed=(ViewGroup)field("feed");
    }
    Object field(String name)throws Exception{Field f=PhoneScreen.class.getDeclaredField(name);f.setAccessible(true);return f.get(screen);}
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
    private void set(String name,Object value)throws Exception{
        Field f=PhoneScreen.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(screen,value);
    }
    private void layoutHome(int width){
        screen.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY));
        screen.layout(0,0,width,800);
    }
    @SuppressWarnings("unchecked")
    private void exerciseHome(int width,int columns)throws Exception{
        set("page",0);
        PhonePages.Page home=((PhonePages)field("pages")).visit(0,"");
        screen.navigationUi.tabs();
        List<Video> visible=(List<Video>)field("visibleFeed");
        for(int i=0;i<81;i++){
            Video video=sample(i);
            visible.add(video);
            if(i==80)break;
            View item=new View(host);
            item.setTag(video.videoId);
            item.setMinimumHeight(270);
            feed.addView(item,new PhoneFeedLayout.Card());
        }
        set("renderedEnd",80);
        layoutHome(width);
        assertEquals(columns,((PhoneFeedLayout)feed).columns());
        ScrollView scroll=(ScrollView)field("scroll");
        View first=feed.getChildAt(0);
        scroll.scrollTo(0,700);
        home.position=PhonePages.Position.capture((LinearLayout)feed,700);
        set("restore",home.position);
        ((ViewGroup)field("nav")).getChildAt(0).performClick();
        scroll.computeScroll();
        layoutHome(width);
        assertEquals(0,scroll.getScrollY());
        assertNull(home.position);
        assertSame(first,feed.getChildAt(0));
        scroll.scrollTo(0,feed.getHeight()-scroll.getHeight());
        View anchor=feed.getChildAt(78);
        int offset=anchor.getTop()-scroll.getScrollY();
        screen.feedWindow.extendFeed();
        layoutHome(width);
        assertTrue(home.feed.start>0);
        assertEquals(0,home.feed.start%columns);
        assertEquals(offset,anchor.getTop()-scroll.getScrollY());
        assertEquals(81,field("renderedEnd"));
        assertEquals(1,((Deque<?>)field("pendingCards")).size());
    }
    @Test public void phoneHomeRetapAndAppend()throws Exception{exerciseHome(400,1);}
    @Test public void tabletHomeRetapAndAppend()throws Exception{exerciseHome(1280,3);}

    private void openHome(int count){
        screen.page=0;
        screen.pages.visit(0,"");
        screen.options.f.hideWatched=true;
        screen.options.f.freshOnly=false;
        screen.options.f.threshold=90;
        for(int i=0;i<count;i++){
            Video video=sample(i);
            video.percentWatched=10;
            screen.videos.add(video);
            screen.ids.add(video.videoId);
        }
    }

    @Test public void watchedAnchorKeepsNextSurvivingCardAtSameOffset(){
        openHome(80);
        screen.restore=new PhonePages.Position(20000,sample(77).videoId,27);
        PhoneFeed.Merge page=screen.feedLoader.merge(screen.videos,screen.ids);
        for(int i=77;i<79;i++){
            Video watched=sample(i);
            watched.percentWatched=99;
            page.add(watched);
        }
        for(int i=80;i<90;i++)page.add(sample(i));
        assertTrue(page.visibilityChanged);
        screen.feedWindow.renderWindow();
        layoutHome(400);
        View next=feed.findViewWithTag(sample(79).videoId);
        assertNotNull(next);
        assertEquals(27,screen.scroll.getScrollY()-next.getTop());
        assertNull(feed.findViewWithTag(sample(77).videoId));
    }

    @Test public void watchedReplacementKeepsDisplayedSuccessorOnThreeColumnHome(){
        openHome(82);
        screen.options.f.shorts=true;
        screen.videos.get(0).isShorts=true;
        layoutHome(1280);
        screen.feedWindow.renderWindow();
        assertEquals(81,screen.visibleFeed.size());

        // The ordinary copy of the hidden first item arrives after 27 displayed rows.
        PhoneFeed.Merge next=screen.feedLoader.merge(screen.videos,screen.ids);
        next.add(sample(0));
        assertEquals(Collections.singleton(0),next.replaced.keySet());
        screen.visibleFeed.addAll(next.replaced.values());
        for(int i=82;i<100;i++){
            Video video=sample(i);
            next.add(video);
            screen.visibleFeed.add(video);
        }
        screen.restore=new PhonePages.Position(8000,screen.visibleFeed.get(81).videoId,27);
        PhoneFeed.Merge progress=screen.feedLoader.merge(screen.videos,screen.ids);
        for(int i:new int[]{0,82,83}){
            Video watched=sample(i);
            watched.percentWatched=99;
            progress.add(watched);
        }
        assertTrue(progress.visibilityChanged);
        screen.feedWindow.renderWindow();
        layoutHome(1280);
        assertEquals(3,screen.feed.columns());
        assertEquals(78,screen.pages.current.feed.start);
        View successor=feed.findViewWithTag(sample(84).videoId);
        assertNotNull(successor);
        assertEquals(27,screen.scroll.getScrollY()-successor.getTop());
    }

    @Implements(className="com.liskovsoft.youtubeapi.service.YouTubeContentService",isInAndroidSdk=false)
    public static class HomePages {
        static int continuations,refreshes;
        static MediaGroup terminal,fresh;
        @Implementation public MediaGroup continueFeed(MediaGroup group){continuations++;return terminal;}
        @Implementation public Observable<List<MediaGroup>> getHomeObserve(){
            refreshes++;
            return Observable.just(Collections.singletonList(fresh));
        }
    }

    private MediaGroup shelf(String key,Video video){
        return (MediaGroup)Proxy.newProxyInstance(MediaGroup.class.getClassLoader(),new Class[]{MediaGroup.class},(o,m,args)->{
            switch(m.getName()){
                case "getNextPageKey":return key;
                case "getMediaItems":return Collections.singletonList(SimpleMediaItem.from(video));
                case "isEmpty":return false;
                default:return null;
            }
        });
    }

    @Test @Config(shadows={HomePages.class,PlaylistScrollingTest.Network.class})
    @LooperMode(LooperMode.Mode.PAUSED)
    public void terminalDuplicateHidingLastCardFetchesFreshHomeOnce(){
        openHome(1);
        screen.pages.current.feed.offer(shelf("last",screen.videos.get(0)));
        Video watched=sample(0);
        watched.percentWatched=99;
        HomePages.continuations=HomePages.refreshes=0;
        HomePages.terminal=shelf(null,watched);
        HomePages.fresh=shelf("again",sample(1));
        TestScheduler scheduler=new TestScheduler();
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> original=
                RxJavaPlugins.getIoSchedulerHandler();
        try{
            RxJavaPlugins.setIoSchedulerHandler(s->scheduler);
            screen.feedWindow.renderWindow();
            screen.feedWindow.extendFeed();
            for(int i=0;i<3;i++){
                scheduler.triggerActions();
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            }
            assertEquals(1,HomePages.continuations);
            assertEquals(1,HomePages.refreshes);
            assertEquals(1,screen.visibleFeed.size());
            assertEquals(sample(1).videoId,screen.visibleFeed.get(0).videoId);
            assertNotNull(feed.findViewWithTag(sample(1).videoId));
            assertNull(screen.footer);

            Video alsoWatched=sample(1);
            alsoWatched.percentWatched=99;
            HomePages.terminal=shelf(null,alsoWatched);
            HomePages.fresh=shelf(null,sample(2));
            screen.feedWindow.extendFeed();
            scheduler.triggerActions();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(2,HomePages.continuations);
            assertEquals(1,HomePages.refreshes);
            assertTrue(screen.feedWindow.retryFeedEnd);
            assertFalse(screen.feedWindow.needsNextPage());
            assertTrue(screen.footer.performClick());
            scheduler.triggerActions();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(2,HomePages.refreshes);
            assertNotNull(feed.findViewWithTag(sample(2).videoId));
        }finally{
            if(screen.loading!=null)screen.loading.dispose();
            RxJavaPlugins.setIoSchedulerHandler(original);
        }
    }

    @Test public void homeReflowsAroundVisibleVideoWithoutReplacingCards() throws Exception {
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        for(int i=0;i<36;i++){
            View item=new View(host);
            item.setTag("video"+i);
            item.setMinimumHeight(270);
            feed.addView(item,new PhoneFeedLayout.Card());
        }
        ScrollView scroll=(ScrollView)field("scroll");
        View anchor=feed.getChildAt(15);
        boolean initial=true;
        for(int width:new int[]{1280,800,1280,400}){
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

    @Test @SuppressWarnings("unchecked")
    public void restoreHomeRendersPastSavedRow() throws Exception {
        set("page",0);
        ((PhonePages)field("pages")).visit(0,"");
        List<Video> videos=(List<Video>)field("videos");
        for(int i=0;i<81;i++){
            Video v=sample(i);
            v.videoId="fixture-"+i;
            videos.add(v);
        }
        for(int index:new int[]{15,39}){
            set("restore",new PhonePages.Position(5000,videos.get(index).videoId,27));
            screen.feedWindow.renderWindow();
            layoutHome(400);
            ScrollView scroll=(ScrollView)field("scroll");
            View anchor=feed.findViewWithTag(videos.get(index).videoId);
            assertNotNull(anchor);
            assertEquals("index "+index,27,scroll.getScrollY()-anchor.getTop());
        }
    }
}
