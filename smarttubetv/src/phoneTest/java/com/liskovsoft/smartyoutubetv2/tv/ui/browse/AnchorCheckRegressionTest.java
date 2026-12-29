package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.*;
import android.view.*;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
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
    private void call(String name)throws Exception{
        Method method=PhoneScreen.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(screen);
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
        call("tabs");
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
        call("extendFeed");
        layoutHome(width);
        assertTrue(home.feed.start>0);
        assertEquals(0,home.feed.start%columns);
        assertEquals(offset,anchor.getTop()-scroll.getScrollY());
        assertEquals(81,field("renderedEnd"));
        assertEquals(1,((Deque<?>)field("pendingCards")).size());
    }
    @Test public void phoneHomeRetapAndAppend()throws Exception{exerciseHome(400,1);}
    @Test public void tabletHomeRetapAndAppend()throws Exception{exerciseHome(1280,3);}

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
            call("renderWindow");
            layoutHome(400);
            ScrollView scroll=(ScrollView)field("scroll");
            View anchor=feed.findViewWithTag(videos.get(index).videoId);
            assertNotNull(anchor);
            assertEquals("index "+index,27,scroll.getScrollY()-anchor.getTop());
        }
    }
}
