package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.*;
import android.view.*;
import android.widget.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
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
public class FilterFlowRegressionTest {
    Activity host;PhoneScreen screen;ViewGroup feed;
    @Before public void init()throws Exception{
        host=Robolectric.buildActivity(Activity.class).get();host.getWindow().setContentView(new FrameLayout(host));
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
    @Test @SuppressWarnings("unchecked")
    public void unchangedFiltersKeepHomeViewsAndExternalChangesApplyOnce() throws Exception {
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        ((PhonePages)field("pages")).visit(0,"");
        ((List<Video>)field("videos")).add(sample(1));
        FeedOptions options=(FeedOptions)field("options");
        FeedOptions external=new FeedOptions(host);
        Method redraw=PhoneScreen.class.getDeclaredMethod("redraw");
        Method poll=PhoneScreen.class.getDeclaredMethod("refreshFiltersIfChanged");
        redraw.setAccessible(true);poll.setAccessible(true);
        options.save(host);
        redraw.invoke(screen);
        View original=feed.getChildAt(0);
        assertNotNull(original);
        poll.invoke(screen);
        assertSame(original,feed.getChildAt(0));
        external.read();
        external.f.shorts=!external.f.shorts;
        external.save(host);
        poll.invoke(screen);
        View updated=feed.getChildAt(0);
        assertNotSame(original,updated);
        assertEquals(external.f.shorts,options.f.shorts);
        poll.invoke(screen);
        assertSame(updated,feed.getChildAt(0));
    }

    @Test @SuppressWarnings("unchecked")
    public void filteredHomeContinuesUntilFirstVisibleCard() throws Exception {
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        PhoneFeed window=((PhonePages)field("pages")).visit(0,"").feed;
        ((FeedOptions)field("options")).f.shorts=true;
        List<Video> raw=(List<Video>)field("videos");
        Video hidden=sample(1);
        hidden.isShorts=true;
        raw.add(hidden);
        Method render=PhoneScreen.class.getDeclaredMethod("renderWindow");
        render.setAccessible(true);render.invoke(screen);
        Method needsPage=PhoneScreen.class.getDeclaredMethod("needsHomePage");
        needsPage.setAccessible(true);
        assertEquals(false,needsPage.invoke(screen));
        MediaGroup shelf=(MediaGroup)Proxy.newProxyInstance(MediaGroup.class.getClassLoader(),
                new Class[]{MediaGroup.class},(o,m,a)->m.getName().equals("getNextPageKey")?"next":null);
        window.offer(shelf);
        assertEquals(true,needsPage.invoke(screen));
        window.cursors.removeFirst();
        window.offer(shelf);
        assertEquals(false,needsPage.invoke(screen));

        Video match=sample(2);
        match.videoId="fixture-2";
        raw.add(match);
        ((List<Video>)field("visibleFeed")).add(match);
        Method append=PhoneScreen.class.getDeclaredMethod("appendHomeCards");
        append.setAccessible(true);append.invoke(screen);
        assertEquals(false,field("first"));
        assertEquals(1,feed.getChildCount());
        assertEquals(match.videoId,feed.getChildAt(0).getTag());
        assertEquals(2,raw.size());
    }

    @Test public void allFilteredDoesNotDropRawPage() throws Exception {
        Field page=PhoneScreen.class.getDeclaredField("page");
        page.setAccessible(true);page.setInt(screen,0);
        PhonePages pages=(PhonePages)field("pages");
        PhonePages.Page home=pages.visit(0,"");
        List<Video> raw=(List<Video>)field("videos");
        FeedOptions options=(FeedOptions)field("options");
        options.f.shorts=true;
        for(int i=0;i<60;i++){
            Video row=sample(i);row.isShorts=true;raw.add(row);if(i<40)home.items.add(row);
        }
        for(String name:new String[]{"renderWindow","rememberPage"}){
            Method method=PhoneScreen.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(screen);
        }
        assertTrue(((List<?>)field("visibleFeed")).isEmpty());
        pages.visit(1,"");
        assertEquals("Tab return should retain the full raw list",60,pages.visit(0,"").items.size());
    }
}
