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
public class PhoneResizeTest {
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
        measure(item,360);assertEquals(frame.getWidth()*9/16,frame.getHeight());
        measure(item,640);assertEquals("resized height for width "+frame.getWidth(),frame.getWidth()*9/16,frame.getHeight());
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
}
