package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h780dp-port-mdpi")
public class HomePullTest {
    private ScrollView scroll;
    private HomePull pull;
    private boolean home=true,loading,offline;
    private int requests,tab,offlineNotices;

    @Before public void setup(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        scroll=new ScrollView(a);
        Button button=new Button(a);
        button.setMinimumHeight(2000);
        scroll.addView(button,-1,2000);
        pull=new HomePull(scroll,new HomePull.Home(){
            public boolean visible(){return home;}
            public boolean loading(){return loading;}
            public boolean handleOfflinePull(){
                if(offline)offlineNotices++;
                return offline;
            }
            public void reload(){requests++;}
            public int tab(){return tab;}
            public void selectTab(int target){tab=target;}
        },new HomePull.Cooldown());
        a.setContentView(pull);
        pull.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));
        pull.layout(0,0,360,600);
    }
    private void touch(int action,int y){
        MotionEvent e=MotionEvent.obtain(0,10,action,100,y,0);
        pull.dispatchTouchEvent(e);
        e.recycle();
    }
    private void drag(){
        touch(MotionEvent.ACTION_DOWN,100);
        touch(MotionEvent.ACTION_MOVE,130);
        touch(MotionEvent.ACTION_MOVE,240);
    }
    private void swipe(int from,int to,int end){
        for(int i=0;i<=4;i++){
            MotionEvent event=MotionEvent.obtain(0,10*i,i==0?MotionEvent.ACTION_DOWN:i==4?end:MotionEvent.ACTION_MOVE,
                from+(to-from)*i/4f,120,0);
            pull.dispatchTouchEvent(event);event.recycle();
        }
    }
    @Test public void circularArrowTracksTheDragAndClearsOnCancel(){
        drag();
        View arrow=pull.getChildAt(0);
        assertTrue(arrow instanceof ImageView);
        assertNotNull(((ImageView)arrow).getDrawable());
        assertEquals(View.VISIBLE,arrow.getVisibility());
        touch(MotionEvent.ACTION_CANCEL,240);
        assertEquals(View.GONE,arrow.getVisibility());
        assertEquals(0,requests);
    }
    @Test public void swipeChangesOneTabAtATime(){
        for(int i=1;i<=3;i++){swipe(260,60,MotionEvent.ACTION_UP);assertEquals(i,tab);}
        swipe(260,60,MotionEvent.ACTION_UP);assertEquals(3,tab);
        swipe(60,260,MotionEvent.ACTION_UP);assertEquals(2,tab);
        assertEquals(0,requests);
    }
    @Test public void ignoreEdgesSmallSwipesAndCancellation(){
        tab=1;
        swipe(5,190,MotionEvent.ACTION_UP);
        swipe(240,190,MotionEvent.ACTION_UP);
        swipe(220,40,MotionEvent.ACTION_CANCEL);
        assertEquals(1,tab);
    }
    @Test public void exactBoundaryAndBlockedAttemptsDoNotExtendIt(){
        HomePull.Cooldown gate=new HomePull.Cooldown();
        assertTrue(gate.start(50));
        assertFalse(gate.start(10049));
        assertTrue(gate.start(10050));
    }
    @Test public void secondPullMovesButDoesNotRefresh(){
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,requests);
        assertEquals(View.VISIBLE,pull.getChildAt(0).getVisibility());
        pull.reset();
        scroll.animate().cancel();scroll.setTranslationY(0);
        drag();
        assertTrue(scroll.getTranslationY()>0);
        touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,requests);
        assertEquals(View.GONE,pull.getChildAt(0).getVisibility());
    }
    @Test public void cancellationShortPullAndBusyFeedDoNotConsumeCooldown(){
        drag();touch(MotionEvent.ACTION_CANCEL,240);
        drag();touch(MotionEvent.ACTION_UP,143);
        loading=true;drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(0,requests);
        loading=false;drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,requests);
    }
    @Test public void offlineFeedbackWorksDuringCooldownAndWhileLoading(){
        drag();touch(MotionEvent.ACTION_UP,240);
        pull.reset();
        offline=true;
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,offlineNotices);
        assertEquals(View.GONE,pull.getChildAt(0).getVisibility());
        loading=true;
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(2,offlineNotices);
        assertEquals(1,requests);
    }
    @Test public void offlinePullDoesNotDelayRetryAfterReconnect(){
        offline=true;
        drag();touch(MotionEvent.ACTION_CANCEL,240);
        drag();touch(MotionEvent.ACTION_UP,143);
        assertEquals(0,offlineNotices);
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,offlineNotices);
        assertEquals(0,requests);
        offline=false;
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,requests);
    }
    @Test public void activeRefreshAllowsOfflineFeedbackWithoutInterruptingOnlineRefresh(){
        drag();touch(MotionEvent.ACTION_UP,240);
        loading=true;
        drag();touch(MotionEvent.ACTION_UP,240);
        offline=true;
        drag();touch(MotionEvent.ACTION_CANCEL,240);
        drag();touch(MotionEvent.ACTION_UP,143);
        assertEquals(0,offlineNotices);
        assertEquals(View.VISIBLE,pull.getChildAt(0).getVisibility());
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,offlineNotices);
        assertEquals(1,requests);
        assertEquals(View.GONE,pull.getChildAt(0).getVisibility());
    }
    @Test public void offlineDragCanStartAboveTranslatedContent(){
        drag();touch(MotionEvent.ACTION_UP,240);
        scroll.animate().cancel();
        scroll.setTranslationY(48);
        offline=true;
        touch(MotionEvent.ACTION_DOWN,12);
        touch(MotionEvent.ACTION_MOVE,42);
        touch(MotionEvent.ACTION_MOVE,152);
        touch(MotionEvent.ACTION_UP,152);
        assertEquals(1,offlineNotices);
        assertEquals(1,requests);
    }
    @Test public void finishingRefreshDoesNotCancelNextPull(){
        drag();touch(MotionEvent.ACTION_UP,240);
        drag();
        pull.complete();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(400,java.util.concurrent.TimeUnit.MILLISECONDS);
        offline=true;
        touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,offlineNotices);
        assertEquals(1,requests);
    }
    @Test public void verticalDragInterruptsTabSlideWithoutLeavingFeedShifted(){
        scroll.setTranslationX(32);
        drag();
        assertEquals(0,scroll.getTranslationX(),0);
        touch(MotionEvent.ACTION_CANCEL,240);
    }
    @Test public void horizontalSwipeInterruptsPullReturnWithoutLeavingGap(){
        scroll.setTranslationY(32);
        swipe(260,60,MotionEvent.ACTION_CANCEL);
        assertEquals(0,scroll.getTranslationY(),0);
    }
    @Test public void onlyAtTopOfHome(){
        home=false;drag();touch(MotionEvent.ACTION_UP,240);
        home=true;scroll.scrollTo(0,500);
        assertTrue(scroll.canScrollVertically(-1));
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(0,requests);
    }
}
