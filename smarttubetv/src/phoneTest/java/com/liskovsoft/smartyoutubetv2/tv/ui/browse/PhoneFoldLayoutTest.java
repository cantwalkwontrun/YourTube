package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Deque;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w280dp-h720dp-port-mdpi")
public class PhoneFoldLayoutTest {
    private Activity host;
    private PhoneScreen screen;
    private PhoneFeedLayout feed;
    private ScrollView scroll;

    @Before public void create() throws Exception {
        host=Robolectric.buildActivity(Activity.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        screen=ctor.newInstance(host);
        feed=ReflectionHelpers.getField(screen,"feed");
        scroll=ReflectionHelpers.getField(screen,"scroll");
        ReflectionHelpers.setField(screen,"page",1);
    }

    private void layout(int width,int height){
        screen.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        screen.layout(0,0,width,height);
    }

    private void cards(int count){
        for(int i=0;i<count;i++){
            View card=new View(host);
            card.setTag("item-"+feed.getChildCount());
            card.setMinimumHeight(110);
            feed.addView(card,new PhoneFeedLayout.Card());
        }
    }

    @Test public void unfoldRotateAndRefoldRetainTheSameSubscriptionAndOffset(){
        cards(48);
        layout(280,720);
        View anchor=feed.getChildAt(11);
        scroll.scrollTo(0,anchor.getTop()+19);
        for(int[] size:new int[][]{{600,780,2},{880,600,2},{1080,720,3},{599,810,1},{280,720,1}}){
            layout(size[0],size[1]);
            assertEquals(size[2],feed.columns());
            assertSame(anchor,feed.getChildAt(11));
            assertEquals(19,scroll.getScrollY()-anchor.getTop());
        }
    }

    @Test public void heightOnlyClampDuringUnfoldKeepsTheOriginalRowOnRefold(){
        cards(20);
        layout(280,510);
        View anchor=feed.getChildAt(11);
        scroll.scrollTo(0,anchor.getTop()+19);
        layout(640,510);
        assertEquals(anchor.getTop()+19,scroll.getScrollY());
        layout(640,900);
        assertTrue(scroll.getScrollY()<anchor.getTop()+19);
        layout(280,510);
        assertEquals(anchor.getTop()+19,scroll.getScrollY());
    }

    @Test public void resizeKeepsTheSecondOfTwoSameTitlePlaylists() throws Exception {
        ReflectionHelpers.setField(screen,"page",2);
        Method row=PhoneScreen.class.getDeclaredMethod("playlistRow",MediaItem.class);
        row.setAccessible(true);
        for(int i=0;i<16;i++){
            Video list=Video.from("abcdefghijk");
            list.title=i==1 || i==7?"Music":"Playlist "+i;
            list.playlistId="PL"+i;
            list.cardImageUrl=null;
            row.invoke(screen,SimpleMediaItem.from(list));
        }
        layout(280,510);
        View second=feed.getChildAt(7);
        scroll.scrollTo(0,second.getTop()+17);
        layout(640,510);
        assertEquals(second.getTop()+17,scroll.getScrollY());
    }

    @Test public void widthUsesTheWindowInsideInsetsAndKeepsActionsFullWidth(){
        cards(3);
        View action=new View(host);
        feed.addView(action,-1,48);
        screen.setPadding(20,0,20,0);
        layout(639,840);
        assertEquals(1,feed.columns());
        layout(640,840);
        assertEquals(2,feed.columns());
        assertEquals(300,feed.getChildAt(0).getWidth());
        assertEquals(600,action.getWidth());
        assertEquals(220,action.getTop());
    }

    @Test public void unloadedRowsDoNotPermanentlyClampTheAnchor(){
        cards(12);
        layout(280,510);
        View anchor=feed.getChildAt(7);
        scroll.scrollTo(0,anchor.getTop()+17);
        Deque<Video> pending=ReflectionHelpers.getField(screen,"pendingCards");
        pending.add(Video.from("abcdefghijk"));
        layout(640,850);
        assertTrue(scroll.getScrollY()<anchor.getTop()+17);
        pending.clear();
        cards(16);
        layout(640,850);
        assertEquals(anchor.getTop()+17,scroll.getScrollY());
    }

    @Test public void compactCardsReflowAndLeaveSpaceForTitlesOnTheCover() throws Exception {
        Method card=PhoneScreen.class.getDeclaredMethod("card",Video.class,boolean.class);
        card.setAccessible(true);
        for(String id:new String[]{"abcdefghijk","12345678901"}){
            Video video=Video.from(id);
            video.title="A long title on a cover display";
            video.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            card.invoke(screen,video,true);
        }
        layout(280,720);
        ViewGroup row=(ViewGroup)feed.getChildAt(0);
        View thumbnail=row.getChildAt(0);
        assertTrue(thumbnail.getWidth()>0 && thumbnail.getWidth()<120);
        assertEquals(thumbnail.getWidth()*9/16,thumbnail.getHeight());
        assertTrue(row.getChildAt(1).getWidth()>=150);
        layout(800,600);
        assertEquals(2,feed.columns());
        assertEquals(400,row.getWidth());
        assertEquals(120,thumbnail.getWidth());
        assertEquals(row.getTop(),feed.getChildAt(1).getTop());
    }

    @Test public void narrowHeaderCanReachSettingsWithEveryOptionalActionVisible(){
        ViewGroup bar=ReflectionHelpers.getField(screen,"standardHeader");
        for(int i=0;i<bar.getChildCount();i++)bar.getChildAt(i).setVisibility(View.VISIBLE);
        HorizontalScrollView strip=(HorizontalScrollView)bar.getParent();
        layout(220,740);
        for(int i=0;i<bar.getChildCount();i++)assertTrue(bar.getChildAt(i).getWidth()>=48);
        assertTrue(strip.canScrollHorizontally(1));
        strip.scrollTo(bar.getWidth(),0);
        assertEquals(bar.getWidth(),strip.getScrollX()+strip.getWidth());
        layout(720,680);
        assertEquals(0,strip.getScrollX());
        assertEquals(720,bar.getWidth());
    }
}
