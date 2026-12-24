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
