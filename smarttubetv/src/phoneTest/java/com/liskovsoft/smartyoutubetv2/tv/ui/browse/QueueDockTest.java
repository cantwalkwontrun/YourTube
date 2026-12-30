package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.view.MotionEvent;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="mdpi")
public class QueueDockTest {
    private boolean open,blocked;
    private int taps,toggles;

    @Test public void settlingLocalQueueKeepsRowsUnlessTheQueueChangedOrRequestedRefresh(){
        PlaybackActivity host=Robolectric.buildActivity(PlaybackActivity.class).get();
        host.getWindow().setContentView(new android.widget.FrameLayout(host));
        PhoneScreen screen=ReflectionHelpers.callConstructor(PhoneScreen.class,
                ReflectionHelpers.ClassParameter.from(android.app.Activity.class,host));
        Playlist list=Playlist.instance();
        list.clear();
        try{
            list.schedule(Video.from("abcdefghij1"),false);
            list.schedule(Video.from("abcdefghij2"),false);
            View first=startOpening(screen);
            assertEquals(View.VISIBLE,screen.scroll.getVisibility());
            screen.dock.finish(true);
            assertSame(first,screen.queueRows.getChildAt(0));
            assertEquals(View.GONE,screen.scroll.getVisibility());

            startOpening(screen);
            list.schedule(Video.from("abcdefghij3"),false);
            screen.dock.finish(true);
            assertEquals(3,screen.queueRows.getChildCount());

            first=startOpening(screen);
            screen.queue();
            assertSame(first,screen.queueRows.getChildAt(0));
            screen.dock.finish(true);
            assertNotSame(first,screen.queueRows.getChildAt(0));
        }finally{list.clear();}
    }

    private View startOpening(PhoneScreen screen){
        screen.queueUi.expandQueue(false);
        QueueDock dock=screen.dock;
        dock.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(60,View.MeasureSpec.EXACTLY));
        dock.layout(0,0,360,60);
        dispatch(dock,MotionEvent.ACTION_DOWN,40);
        dispatch(dock,MotionEvent.ACTION_MOVE,-40);
        assertTrue(dock.isResizing());
        assertTrue(screen.queueRows.getChildCount()>0);
        return screen.queueRows.getChildAt(0);
    }

    @Test public void continuousPullFromVideoScrollsToTopThenCollapses(){
        android.app.Activity host=Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.widget.ScrollView list=new android.widget.ScrollView(host);
        View row=new View(host);
        row.setMinimumHeight(900);
        row.setOnClickListener(v->taps++);
        list.addView(row,300,900);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        open=true;
        QueueDock dock=new QueueDock(host){
            @Override boolean isOpen(){return open;}
            @Override boolean canSwipe(float y){return !blocked && (y<25 || !list.canScrollVertically(-1));}
            @Override void showQueue(boolean value){open=value;}
            @Override int collapsedHeight(){return 60;}
            @Override int expandedHeight(){return 300;}
            @Override void settle(boolean value){finish(value);toggles++;}
        };
        android.widget.LinearLayout content=new android.widget.LinearLayout(host);
        content.addView(dock,300,300);
        dock.addView(list,300,300);
        host.setContentView(content);
        int size=View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY);
        dock.measure(size,size);
        dock.layout(0,0,300,300);
        list.scrollTo(0,250);
        dispatch(dock,MotionEvent.ACTION_DOWN,135);
        dispatch(dock,MotionEvent.ACTION_MOVE,10);
        dispatch(dock,MotionEvent.ACTION_MOVE,90);
        assertTrue(list.getScrollY()>0);
        assertEquals(300,dock.getLayoutParams().height);
        dispatch(dock,MotionEvent.ACTION_CANCEL,90);
        list.scrollTo(0,100);
        assertEquals(100,list.getScrollY());
        dispatch(dock,MotionEvent.ACTION_DOWN,30);
        dispatch(dock,MotionEvent.ACTION_MOVE,60);
        dispatch(dock,MotionEvent.ACTION_MOVE,120);
        assertTrue(list.getScrollY()>0);
        dispatch(dock,MotionEvent.ACTION_MOVE,175);
        assertEquals(0,list.getScrollY());
        assertEquals(300,dock.getLayoutParams().height);
        dispatch(dock,MotionEvent.ACTION_MOVE,245);
        assertEquals(230,dock.getLayoutParams().height);
        dispatch(dock,MotionEvent.ACTION_UP,245);
        assertFalse(open);
        assertEquals(0,taps);
        assertEquals(1,toggles);
    }

    @Test public void childTapsAndVerticalSwipesAreExclusive(){
        Application app=RuntimeEnvironment.getApplication();
        QueueDock dock=new QueueDock(app){
            @Override boolean isOpen(){return open;}
            @Override boolean canSwipe(float y){return !blocked;}
            @Override void showQueue(boolean value){open=value;}
            @Override int collapsedHeight(){return 100;}
            @Override int expandedHeight(){return 300;}
            @Override void settle(boolean value){finish(value);toggles++;}
        };
        dock.setLayoutParams(new android.widget.LinearLayout.LayoutParams(300,100));
        View button=new View(app);
        button.setOnClickListener(v->taps++);
        dock.addView(button,300,300);
        android.app.Activity activity=Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.widget.LinearLayout content=new android.widget.LinearLayout(activity);
        content.addView(dock);
        activity.setContentView(content);
        dock.measure(View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY));
        dock.layout(0,0,300,100);
        button.layout(0,0,300,300);
        gesture(dock,1,2);
        assertEquals(1,taps);
        gesture(dock,0,-100);
        assertTrue(open);
        dock.layout(0,0,300,300);
        gesture(dock,100,50);
        assertTrue(open);
        blocked=true;
        gesture(dock,0,100);
        assertTrue(open);
        blocked=false;
        int before=taps;
        gesture(dock,0,100);
        assertFalse(open);
        assertEquals(before,taps);
        assertEquals(2,toggles);
        dock.layout(0,0,300,100);
        gesture(dock,0,-25);
        assertFalse(open);
        dispatch(dock,MotionEvent.ACTION_DOWN,50);
        dispatch(dock,MotionEvent.ACTION_MOVE,-30);
        assertEquals(180,dock.getLayoutParams().height);
        dispatch(dock,MotionEvent.ACTION_CANCEL,-30);
        assertFalse(open);
    }

    @Test public void explicitCloseOverridesActiveGestureAndItsRelease(){
        QueueDock dock=animatedDock();
        android.view.ViewGroup.LayoutParams original=dock.getLayoutParams();
        dispatch(dock,MotionEvent.ACTION_DOWN,50);
        dispatch(dock,MotionEvent.ACTION_MOVE,-30);
        assertTrue(open);
        dock.finish(false);
        dispatch(dock,MotionEvent.ACTION_UP,-80);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(300,java.util.concurrent.TimeUnit.MILLISECONDS);
        assertFalse(open);
        assertSame(original,dock.getLayoutParams());
    }

    @Test public void explicitCloseCancelsRunningSnap(){
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs=com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(org.robolectric.RuntimeEnvironment.getApplication());
        String key=com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.KEY;
        String saved=prefs.getProfileData(key);
        float scale=android.animation.ValueAnimator.getDurationScale();
        try{
            prefs.setProfileData(key,"{\"reduceMotion\":false}");
            QueueDock dock=animatedDock();
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(1f);
            assertTrue(com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(dock));
            android.view.ViewGroup.LayoutParams original=dock.getLayoutParams();
            dispatch(dock,MotionEvent.ACTION_DOWN,50);
            dispatch(dock,MotionEvent.ACTION_MOVE,-30);
            dispatch(dock,MotionEvent.ACTION_UP,-30);
            assertNotSame(original,dock.getLayoutParams());
            int height=dock.getLayoutParams().height;
            dispatch(dock,MotionEvent.ACTION_DOWN,50);
            dispatch(dock,MotionEvent.ACTION_MOVE,65);
            assertEquals(height-15,dock.getLayoutParams().height);
            dispatch(dock,MotionEvent.ACTION_UP,65);
            dock.finish(false);
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(300,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertFalse(open);
            assertSame(original,dock.getLayoutParams());
        }finally{
            prefs.setProfileData(key,saved);
            org.robolectric.shadows.ShadowValueAnimator.setDurationScale(scale);
        }
    }

    private QueueDock animatedDock(){
        Application app=RuntimeEnvironment.getApplication();
        QueueDock dock=new QueueDock(app){
            @Override boolean isOpen(){return open;}
            @Override boolean canSwipe(float y){return !blocked;}
            @Override void showQueue(boolean value){open=value;}
            @Override int collapsedHeight(){return 100;}
            @Override int expandedHeight(){return 300;}
        };
        dock.setLayoutParams(new android.widget.LinearLayout.LayoutParams(300,100));
        View button=new View(app);
        button.setOnClickListener(v->taps++);
        dock.addView(button,300,300);
        android.app.Activity activity=Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.widget.LinearLayout content=new android.widget.LinearLayout(activity);
        content.addView(dock);
        activity.setContentView(content);
        dock.measure(View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY));
        dock.layout(0,0,300,100);
        button.layout(0,0,300,300);
        return dock;
    }

    @Test public void reducedMotionSettlesSynchronously(){
        Application app=RuntimeEnvironment.getApplication();
        QueueDock dock=animatedDock();
        android.view.ViewGroup.LayoutParams original=dock.getLayoutParams();
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs=
            com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(app);
        String key=com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.KEY;
        String before=prefs.getProfileData(key);
        try{
            prefs.setProfileData(key,"{\"reduceMotion\":true}");
            dispatch(dock,MotionEvent.ACTION_DOWN,50);
            dispatch(dock,MotionEvent.ACTION_MOVE,-30);
            dispatch(dock,MotionEvent.ACTION_UP,-30);
            assertTrue(open);
            assertSame(original,dock.getLayoutParams());
        }finally{prefs.setProfileData(key,before);}
    }

    private void dispatch(View dock,int action,int y){
        MotionEvent event=MotionEvent.obtain(0,0,action,50,y,0);
        dock.dispatchTouchEvent(event);
        event.recycle();
    }

    private void gesture(View dock,int dx,int dy){
        long time=0;
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
            boolean down=action==MotionEvent.ACTION_DOWN;
            MotionEvent event=MotionEvent.obtain(0,time,action,150+(down?0:dx),50+(down?0:dy),0);
            dock.dispatchTouchEvent(event);
            event.recycle();
            time+=20;
        }
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
}
