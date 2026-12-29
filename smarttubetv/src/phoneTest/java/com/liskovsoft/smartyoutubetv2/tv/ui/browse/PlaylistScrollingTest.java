package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.widget.ScrollView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import io.reactivex.plugins.RxJavaPlugins;
import io.reactivex.schedulers.TestScheduler;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi",
        shadows={PlaylistScrollingTest.Pages.class,PlaylistScrollingTest.Network.class})
@LooperMode(LooperMode.Mode.PAUSED)
public class PlaylistScrollingTest {
    @Implements(className="com.liskovsoft.youtubeapi.service.YouTubeContentService",isInAndroidSdk=false)
    public static class Pages {
        static final List<String> requests=new ArrayList<>();
        static final Map<String,MediaGroup> results=new HashMap<>();
        @Implementation public MediaGroup continueFeed(MediaGroup group){
            String key=group.getNextPageKey();
            requests.add(key);
            if(!results.containsKey(key))throw new IllegalStateException("Page unavailable");
            return results.get(key);
        }
    }
    @Implements(PhoneOffline.class)
    public static class Network {
        @Implementation public static boolean disconnected(Context context){return false;}
    }

    private PhoneScreen screen;
    private PhoneFeedLayout feed;
    private ScrollView scroll;
    private PhonePages.Page playlist;
    private final TestScheduler io=new TestScheduler();
    private final io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler>
            original=RxJavaPlugins.getIoSchedulerHandler();

    @Before public void setUp(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        GlobalPreferences.instance(host);
        screen=ReflectionHelpers.callConstructor(PhoneScreen.class,ReflectionHelpers.ClassParameter.from(Activity.class,host));
        host.setContentView(screen);
        feed=ReflectionHelpers.getField(screen,"feed");
        scroll=ReflectionHelpers.getField(screen,"scroll");
        ReflectionHelpers.setField(screen,"page",6);
        playlist=ReflectionHelpers.<PhonePages>getField(screen,"pages").visit(6,"");
        playlist.playlist=SimpleMediaItem.from(video(0));
        RxJavaPlugins.setIoSchedulerHandler(scheduler->io);
        Pages.requests.clear();
        Pages.results.clear();
    }
    @After public void tearDown(){RxJavaPlugins.setIoSchedulerHandler(original);}

    private static Video video(int i){
        Video v=Video.from(String.format(Locale.ROOT,"v%010d",i));
        v.title="Video "+i;
        v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
        return v;
    }
    private static MediaGroup page(String cursor,int... numbers){
        List<MediaItem> items=new ArrayList<>();
        for(int i:numbers)items.add(SimpleMediaItem.from(video(i)));
        return (MediaGroup)Proxy.newProxyInstance(MediaGroup.class.getClassLoader(),new Class[]{MediaGroup.class},(o,m,args)->{
            switch(m.getName()){
                case "getNextPageKey":return cursor;
                case "getMediaItems":return items;
                default:return null;
            }
        });
    }
    private void open(int count,String cursor){
        List<Video> videos=ReflectionHelpers.getField(screen,"videos");
        Set<String> ids=ReflectionHelpers.getField(screen,"ids");
        for(int i=0;i<count;i++){
            Video v=video(i);
            videos.add(v);
            ids.add(v.videoId);
        }
        if(cursor!=null)playlist.feed.offer(page(cursor));
        ReflectionHelpers.callInstanceMethod(screen,"renderWindow");
        frame();
    }
    private void frame(){
        int width=screen.getResources().getDisplayMetrics().widthPixels;
        screen.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(740,View.MeasureSpec.EXACTLY));
        screen.layout(0,0,width,740);
        shadowOf(Looper.getMainLooper()).idleFor(100,TimeUnit.MILLISECONDS);
    }
    private void down(){scrollTo(feed.getHeight());}
    private void scrollTo(int y){
        int before=scroll.getScrollY();
        scroll.scrollTo(0,y);
        // Robolectric's ScrollView can update its stored offset without a traversal.
        if(before!=scroll.getScrollY())ReflectionHelpers.callInstanceMethod(scroll,"onScrollChanged",
                ReflectionHelpers.ClassParameter.from(int.class,0),ReflectionHelpers.ClassParameter.from(int.class,scroll.getScrollY()),
                ReflectionHelpers.ClassParameter.from(int.class,0),ReflectionHelpers.ClassParameter.from(int.class,before));
        frame();
    }
    @Test public void scrollAppendsCachedVideosWithoutRebuildingTheVisibleRow(){
        open(45,null);
        assertNotNull(feed.findViewWithTag(video(0).videoId));
        assertNull(feed.findViewWithTag(video(40).videoId));
        for(int i=0;i<60 && feed.findViewWithTag(video(39).videoId)==null;i++)down();
        View anchor=feed.findViewWithTag(video(39).videoId);
        assertNotNull("Height "+scroll.getHeight()+", content "+feed.getHeight()+", scroll "+scroll.getScrollY()
                +", cards "+feed.getChildCount()+", shown "+screen.isShown(),anchor);
        for(int i=0;i<12 && feed.findViewWithTag(video(44).videoId)==null;i++)down();
        assertNotNull("Scroll past row 40 without a button",feed.findViewWithTag(video(40).videoId));
        assertSame(anchor,feed.findViewWithTag(video(39).videoId));
        assertTrue(scroll.getScrollY()>0);
        assertNull(ReflectionHelpers.getField(screen,"footer"));
        assertTrue(Pages.requests.isEmpty());
    }
    @Test public void shortPageAutomaticallyAdvancesOnceAndStopsAtTheLastVideo(){
        Pages.results.put("next",page(null,0,1,2));
        open(1,"next");
        frame();
        io.triggerActions();
        frame();
        io.triggerActions();
        frame();
        assertEquals(Collections.singletonList("next"),Pages.requests);
        assertEquals(3,feed.getChildCount());
        assertEquals(video(2).videoId,feed.getChildAt(2).getTag());
        assertNull(ReflectionHelpers.getField(screen,"footer"));
    }
    @Test public void failedPageKeepsRowsAndOnlyRetriesOnDemand(){
        open(1,"later");
        io.triggerActions();
        frame();
        View retry=ReflectionHelpers.getField(screen,"footer");
        assertNotNull(retry);
        View first=feed.getChildAt(0);
        assertEquals(video(0).videoId,first.getTag());
        frame();
        io.triggerActions();
        assertEquals(Collections.singletonList("later"),Pages.requests);
        Pages.results.put("later",page(null,1));
        retry.performClick();
        io.triggerActions();
        frame();
        assertEquals(Arrays.asList("later","later"),Pages.requests);
        assertSame(first,feed.getChildAt(0));
        assertEquals(video(1).videoId,feed.getChildAt(1).getTag());
        assertNull(ReflectionHelpers.getField(screen,"footer"));
    }

    @Test public void duplicatePagesAreSkippedAndRepeatedCursorStops(){
        Pages.results.put("a",page("b",0));
        Pages.results.put("b",page("a",1));
        open(1,"a");
        for(int i=0;i<4;i++){io.triggerActions();frame();}
        assertEquals(Arrays.asList("a","b"),Pages.requests);
        assertEquals(2,feed.getChildCount());
        assertNull(ReflectionHelpers.getField(screen,"footer"));
    }

    @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi")
    public void tabletRetainsGridRowsWhenGoingBackUp(){
        open(125,null);
        for(int i=0;i<120 && feed.findViewWithTag(video(124).videoId)==null;i++)down();
        assertNotNull(feed.findViewWithTag(video(124).videoId));
        assertEquals(3,feed.columns());
        assertTrue(playlist.feed.start>0);
        assertEquals(0,playlist.feed.start%feed.columns());
        for(int i=0;i<80 && playlist.feed.start>0;i++){
            scrollTo(0);
            frame();
        }
        assertEquals(0,playlist.feed.start);
        assertEquals(video(0).videoId,feed.getChildAt(0).getTag());
        assertEquals(feed.getChildAt(0).getTop(),feed.getChildAt(2).getTop());
    }

    @Test public void longPlaylistRecyclesInBothDirectionsWithoutLosingVideos(){
        open(172,null);
        for(int i=0;i<120 && feed.findViewWithTag(video(171).videoId)==null;i++)down();
        assertNotNull(feed.findViewWithTag(video(171).videoId));
        assertTrue(playlist.feed.start>0);
        for(int i=0;i<100 && playlist.feed.start>0;i++){
            scrollTo(0);
            frame();
        }
        assertEquals(0,playlist.feed.start);
        assertTrue(feed.getChildCount()<=3*PhoneFeed.SIZE);
        for(int i=0;i<feed.getChildCount();i++)assertEquals(video(i).videoId,feed.getChildAt(i).getTag());
        for(int i=0;i<120 && feed.findViewWithTag(video(171).videoId)==null;i++)down();
        assertNotNull(feed.findViewWithTag(video(171).videoId));
        assertNull(ReflectionHelpers.getField(screen,"footer"));
        assertTrue(Pages.requests.isEmpty());
    }
}
