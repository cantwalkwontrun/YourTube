package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneWatchTest {
    private PhoneScreen screen;
    private PlaybackActivity host;
    private PhonePlayerOverlay player;
    private Method controls;
    private FrameLayout surface;

    @Before public void create() throws Exception {
        host=Robolectric.buildActivity(PlaybackActivity.class).get();
        surface=new FrameLayout(host);
        host.getWindow().setContentView(surface);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        screen=ctor.newInstance(host);
        Field video=PhoneScreen.class.getDeclaredField("videoSurface");
        video.setAccessible(true);
        video.set(screen,surface);
        host.addContentView(screen,new FrameLayout.LayoutParams(-1,-1));
        player=(PhonePlayerOverlay)screen.getChildAt(1);
        controls=PhoneScreen.class.getDeclaredMethod("controls",boolean.class,Video.class);
        controls.setAccessible(true);
        bind(false,false);
    }

    @Test public void historyAppendsWithoutRecreatingOriginalRow() throws Exception {
        Field items=PhoneScreen.class.getDeclaredField("videos"),container=PhoneScreen.class.getDeclaredField("feed");
        items.setAccessible(true);
        container.setAccessible(true);
        java.util.List<Video> videos=(java.util.List<Video>)items.get(screen);
        ViewGroup list=(ViewGroup)container.get(screen);
        Method render=PhoneScreen.class.getDeclaredMethod("renderHistory");
        render.setAccessible(true);
        View first=null;
        for(int i=0;i<3;i++) {
            Video v=Video.from("abcdefghij"+i);
            v.title="Sample";
            v.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            videos.add(v);
            render.invoke(screen);
            assertEquals(i+1,list.getChildCount());
            if(i==0)first=list.getChildAt(0);
            else assertSame(first,list.getChildAt(0));
        }
    }

    private void bind(boolean live, boolean offline) throws Exception {
        Video video=Video.from("abcdefghijk");
        video.title="Test title";
        video.author="Channel";
        video.isLive=live;
        video.playDownload=offline;
        controls.invoke(screen,false,video);
        layout(360,740);
    }

    private void layout(int w,int h){
        screen.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        screen.layout(0,0,w,h);
    }

    private View find(View view,String name){
        if(name.contentEquals(String.valueOf(view.getContentDescription())) ||
                view instanceof TextView && name.contentEquals(((TextView)view).getText()))return view;
        if(view instanceof ViewGroup){
            ViewGroup parent=(ViewGroup)view;
            for(int i=0;i<parent.getChildCount();i++){
                View child=find(parent.getChildAt(i),name);
                if(child!=null)return child;
            }
        }
        return null;
    }

    @Test public void watchLayoutKeepsVideoClearAndMetadataBelow(){
        assertEquals(0,player.getTop());
        assertEquals(202,player.getHeight());
        assertEquals(player.getHeight(),surface.getLayoutParams().height);
        for(String label:new String[]{"Pause","Next","Full screen","Closed captions","Player settings","Playback position","SponsorBlock"})
            assertNotNull(label,find(player,label));
        for(String label:new String[]{"Test title","Channel","Share","Subscribe","Comments","Like","Dislike","More options"}){
            assertNotNull(label,find(screen.getChildAt(2),label));
            assertNull(find(player,label));
        }
    }

    @Test public void creatorAndActionsUseCompactTouchTargets(){
        View details=screen.getChildAt(2);
        assertNull(find(details,"Settings"));
        View identity=find(details,"Open channel Channel");
        assertTrue(identity.isClickable());
        assertTrue(identity.getClipToOutline());
        assertEquals(34,identity.getWidth());
        assertNull(find(details,"Join"));
        assertNull(find(details,"Download"));
        assertTrue(find(details,"Comments").isClickable());
        int previous=identity.getLeft();
        for(String name:new String[]{"Subscribe","Like","Dislike","Share","More options"}){
            View action=find(details,name);
            assertSame(identity.getParent(),action.getParent());
            assertTrue(action.getLeft()>previous);
            if(name.equals("Dislike"))assertEquals(48,action.getLeft()-previous);
            previous=action.getLeft();
            assertTrue(name,action instanceof android.widget.ImageView);
            assertTrue(name,action.getWidth()>=48 && action.getHeight()>=48);
            assertEquals(name,action.getTooltipText());
        }
    }

    @Test public void completeQueueSharesRowLayoutAndCanMovePlayingVideo() throws Exception {
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist list=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        list.clear();
        try{
            for(int i=0;i<6;i++){
                Video v=Video.from("abcdefghij"+i);
                v.title="Video "+i;
                list.schedule(v,false);
            }
            Video playing=list.getAll().get(3);
            list.setCurrent(playing);
            Method expand=PhoneScreen.class.getDeclaredMethod("expandQueue",boolean.class);
            expand.setAccessible(true);
            expand.invoke(screen,true);
            layout(360,740);
            Field field=PhoneScreen.class.getDeclaredField("queueRows");
            field.setAccessible(true);
            ViewGroup rows=(ViewGroup)field.get(screen);
            assertEquals(6,rows.getChildCount());
            assertNotNull(find(screen,"4/6"));
            for(int i=0;i<6;i++){
                ViewGroup row=(ViewGroup)rows.getChildAt(i);
                assertEquals(rows.getChildAt(0).getHeight(),row.getHeight());
                assertTrue(row.getHeight()>=110);
                assertEquals(36,row.getChildAt(0).getWidth());
                assertTrue(row.getChildAt(1).getWidth()>=96);
                assertNotNull(find(row,"Like Video "+i));
                assertNotNull(find(row,"Dislike Video "+i));
                assertNotNull(find(row,"Reorder Video "+i));
                assertTrue(row.getChildAt(1).getLeft()>row.getChildAt(0).getLeft());
            }
            assertNotNull(find(screen,"Current video"));
            assertNotNull(find(screen,"Repeat queue"));
            assertNotNull(find(screen,"Shuffle upcoming videos"));
            find(screen,"Queue options").performClick();
            android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotNull(find(menu.getWindow().getDecorView(),"Save to playlist"));
            assertFalse(find(menu.getWindow().getDecorView(),"Sharing unavailable").isEnabled());
            menu.dismiss();
            find(screen,"Options for current video").performClick();
            View sheet=org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
            assertNotNull(find(sheet,"Add to Watch later"));
            find(sheet,"Move to top").performClick();
            assertSame(playing,list.getCurrent());
            assertEquals(1,list.currentPosition());
            assertEquals("abcdefghij0",list.getNext().videoId);
        }finally{list.clear();}
    }

    @Test public void finalVideoQueueIsPinnedAndExpandsUnderVideo() throws Exception {
        Video playing=Video.from("abcdefghijk");
        playing.title="Test title";
        Field current=PhoneScreen.class.getDeclaredField("queueCurrent");
        current.setAccessible(true);
        current.set(screen,playing);
        Method queue=PhoneScreen.class.getDeclaredMethod("queue");
        queue.setAccessible(true);
        queue.invoke(screen);
        layout(360,740);
        assertNull(find(screen,"Expand queue"));
        Field nav=PhoneScreen.class.getDeclaredField("nav");nav.setAccessible(true);
        assertEquals(View.GONE,((View)nav.get(screen)).getVisibility());
        com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist queueList=
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist.instance();
        queueList.clear();
        try {
        queueList.schedule(Video.from("zyxwvutsrqp"),false);
        queueList.schedule(playing,false);
        queueList.setCurrent(playing);
        queue.invoke(screen);
        layout(360,740);
        assertNotNull(find(screen,"Last video: Test title"));
        Field field=PhoneScreen.class.getDeclaredField("dock");
        field.setAccessible(true);
        View dock=(View)field.get(screen);
        assertEquals(740, dock.getBottom()+((View)dock.getParent()).getTop());
        find(screen,"Expand queue").performClick();
        layout(360,740);
        assertEquals(player.getBottom(),dock.getTop()+((View)dock.getParent()).getTop());
        assertNotNull(find(screen,"Collapse queue"));
        find(screen,"Options for current video").performClick();
        android.app.Dialog options=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View sheet=options.getWindow().getDecorView();
        for(String action:new String[]{"Save to playlist","Download video","Share"})assertNotNull(action,find(sheet,action));
        assertNotNull(find(sheet,"Move up"));
        assertNull(find(sheet,"Remove from queue"));
        options.dismiss();
        View grip=((ViewGroup)dock).getChildAt(0);
        assertEquals(5,grip.getTop());
        assertEquals(4,grip.getHeight());
        assertEquals(dock.getWidth()/2,grip.getLeft()+grip.getWidth()/2);
        assertTrue(PhoneScreen.back(host));
        layout(360,740);
        assertNotNull(find(screen,"Expand queue"));
        }finally{queueList.clear();}
    }

    @Test public void bottomBarIsHiddenInPlayer() throws Exception {
        Method tabs=PhoneScreen.class.getDeclaredMethod("tabs");
        tabs.setAccessible(true);
        tabs.invoke(screen);
        layout(360,740);
        Field field=PhoneScreen.class.getDeclaredField("nav");
        field.setAccessible(true);
        ViewGroup bar=(ViewGroup)field.get(screen);
        assertEquals(5,bar.getChildCount());
        assertEquals(View.GONE,bar.getVisibility());
        for(String name:new String[]{"Home","Subscriptions","Playlist","History","Downloads"}){
            ViewGroup target=(ViewGroup)find(bar,name);
            assertNotNull(name,target);
            assertEquals(name,target.getTooltipText());
            assertEquals(1,target.getChildCount());
            assertTrue(target.getChildAt(0) instanceof android.widget.ImageView);
            assertTrue(target.isClickable());
        }
    }

    @Test public void fullScreenAndBackRestoreOriginalWindowAndOrientation(){
        int original=host.getRequestedOrientation();
        find(player,"Full screen").performClick();
        layout(740,360);
        assertEquals(360,player.getHeight());
        assertEquals(View.GONE,screen.getChildAt(2).getVisibility());
        assertNotNull(find(player,"Exit full screen"));
        assertTrue(PhoneScreen.back(host));
        layout(360,740);
        assertEquals(original,host.getRequestedOrientation());
        assertEquals(202,player.getHeight());
        assertEquals(View.VISIBLE,screen.getChildAt(2).getVisibility());
        assertNotNull(find(player,"Full screen"));
    }

    @Test public void heldTimelineDefersAutoHideAndPauseRevealsControls(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhonePlayerOverlay overlay=new PhonePlayerOverlay(activity);
        activity.setContentView(overlay);
        overlay.playing(true);
        android.view.MotionEvent down=android.view.MotionEvent.obtain(0,0,android.view.MotionEvent.ACTION_DOWN,10,10,0);
        overlay.dispatchTouchEvent(down);
        down.recycle();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(4,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals("Hide player controls",overlay.getContentDescription());
        android.view.MotionEvent cancel=android.view.MotionEvent.obtain(0,4000,android.view.MotionEvent.ACTION_CANCEL,10,10,0);
        overlay.dispatchTouchEvent(cancel);
        cancel.recycle();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(4,java.util.concurrent.TimeUnit.SECONDS);
        assertEquals("Show player controls",overlay.getContentDescription());
        overlay.playing(false);
        assertEquals("Hide player controls",overlay.getContentDescription());
    }

    @Test public void downloadsAndLiveStreamsOnlyOfferApplicableActions() throws Exception {
        bind(true,false);
        assertNull(find(screen,"Download"));
        assertNotNull(find(screen,"Live chat"));
        find(screen,"More options").performClick();
        android.app.Dialog menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View sheet=menu.getWindow().getDecorView();
        assertNull(find(sheet,"Download"));
        assertNotNull(find(sheet,"Save to playlist"));
        assertNotNull(find(sheet,"Report"));
        menu.dismiss();
        bind(false,true);
        find(screen,"More options").performClick();
        menu=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(find(menu.getWindow().getDecorView(),"Downloaded"));
        menu.dismiss();
        assertNull(find(player,"Next"));
        assertNull(find(screen,"Comments"));
    }
}
