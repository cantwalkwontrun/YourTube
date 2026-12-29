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
    private int requests,tab,offlineNotices,tabCount=4,selections;

    @Before public void setup(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        scroll=new ScrollView(a){
            // ShadowViewGroup only records this call. Exercise Android's real
            // intercept flags so the outer scroll cannot steal a diagonal drag.
            @Override public void requestDisallowInterceptTouchEvent(boolean disallow){
                org.robolectric.shadow.api.Shadow.directlyOn(this,ViewGroup.class,
                        "requestDisallowInterceptTouchEvent",
                        org.robolectric.util.ReflectionHelpers.ClassParameter.from(boolean.class,disallow));
            }
        };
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
            public int tabCount(){return tabCount;}
            public void selectTab(int target){tab=target;selections++;}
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
        swipe(from,to,end,120);
    }
    private void swipe(int from,int to,int end,int endY){
        for(int i=0;i<=4;i++){
            MotionEvent event=MotionEvent.obtain(0,10*i,i==0?MotionEvent.ACTION_DOWN:i==4?end:MotionEvent.ACTION_MOVE,
                from+(to-from)*i/4f,120+(endY-120)*i/4f,0);
            pull.dispatchTouchEvent(event);event.recycle();
        }
    }
    private HorizontalScrollView[] profile(int history,int playlists){
        home=false;
        tab=1;
        scroll.removeAllViews();
        android.content.Context context=scroll.getContext();
        PhoneFeedLayout feed=new PhoneFeedLayout(context);
        scroll.addView(feed,-1,-2);
        feed.addView(new Button(context),-1,280);
        HorizontalScrollView[] rails={new HorizontalScrollView(context),new HorizontalScrollView(context)};
        for(int i=0;i<rails.length;i++){
            LinearLayout cards=new LinearLayout(context);
            int count=i==0?history:playlists;
            for(int j=0;j<count;j++)cards.addView(new Button(context),168,130);
            rails[i].addView(cards,-2,-2);
            feed.addView(rails[i],-1,130);
            feed.addView(new Button(context),-1,50);
        }
        feed.addView(new View(context),-1,900);
        pull.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));
        pull.layout(0,0,360,600);
        scroll.scrollTo(0,200);
        return rails;
    }
    @Test
    public void horizontalProfileSwipeStaysOnTheTouchedRow(){
        HorizontalScrollView[] rails=profile(7,7);
        swipe(260,60,MotionEvent.ACTION_UP,40);
        assertTrue(rails[0].getScrollX()>0);
        assertEquals(0,rails[1].getScrollX());
        assertEquals(200,scroll.getScrollY());
        assertEquals(1,tab);
        scroll.scrollTo(0,380);
        swipe(260,60,MotionEvent.ACTION_UP);
        assertTrue(rails[1].getScrollX()>0);
        assertEquals(1,tab);
        assertEquals(0,requests);
    }
    @Test public void profileOpenedFromHeaderKeepsDiagonalSwipesOnTheRow(){
        HorizontalScrollView row=profile(7,7)[0];
        tab=-1;
        swipe(260,60,MotionEvent.ACTION_UP,40);
        assertTrue(row.getScrollX()>0);
        assertEquals(200,scroll.getScrollY());
        assertEquals(-1,tab);
    }
    @Test public void rtlProfileRowScrollsInPhysicalDirectionBeforeSwitchingTabs(){
        pull.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        HorizontalScrollView row=profile(7,7)[0];
        row.scrollTo(row.getChildAt(0).getWidth(),0);
        // Robolectric caches getScrollX separately from the framework's RTL layout offset.
        int right=row.getChildAt(0).getWidth()-row.getWidth();
        assertTrue(row.canScrollHorizontally(-1));
        assertFalse(row.canScrollHorizontally(1));
        swipe(60,260,MotionEvent.ACTION_UP);
        assertTrue(row.canScrollHorizontally(1));
        assertTrue(row.getScrollX()<right);
        assertEquals(1,tab);
    }
    @Test public void profileRowEdgeShortRowAndHeaderStillAllowTabSwipes(){
        profile(7,1);
        swipe(60,260,MotionEvent.ACTION_UP);
        assertEquals(0,tab);
        pull.reset();
        scroll.scrollTo(0,380);
        swipe(260,60,MotionEvent.ACTION_UP);
        assertEquals(1,tab);
        pull.reset();
        scroll.scrollTo(0,0);
        swipe(260,60,MotionEvent.ACTION_UP);
        assertEquals(2,tab);
    }
    @Test public void verticalSwipeOnProfileRowScrollsThePage(){
        HorizontalScrollView row=profile(7,7)[0];
        touch(MotionEvent.ACTION_DOWN,120);
        touch(MotionEvent.ACTION_MOVE,90);
        touch(MotionEvent.ACTION_MOVE,25);
        touch(MotionEvent.ACTION_UP,25);
        assertTrue(scroll.getScrollY()>200);
        assertEquals(0,row.getScrollX());
        assertEquals(1,tab);
        assertEquals(0,requests);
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
    @Test public void swipesLoopInBothDirectionsThroughVisibleTabs(){
        for(int count:new int[]{2,4,5,8}){
            tabCount=count;
            for(int i=1;i<=count*2;i++){
                swipe(260,60,MotionEvent.ACTION_UP);
                assertEquals(i%count,tab);
            }
            for(int i=count-1;i>=0;i--){
                swipe(60,260,MotionEvent.ACTION_UP);
                assertEquals(i,tab);
            }
        }
        assertEquals(0,requests);
    }
    @Test public void singleTabAndNonTabPagesDoNotLoop(){
        tabCount=1;
        swipe(260,60,MotionEvent.ACTION_UP);
        swipe(60,260,MotionEvent.ACTION_UP);
        assertEquals(0,selections);
        tabCount=5;
        tab=-1;
        swipe(60,260,MotionEvent.ACTION_UP);
        assertEquals(0,selections);
    }
    @Test public void lastTabScrollsProfileRailBeforeWrapping(){
        HorizontalScrollView rail=profile(7,7)[0];
        tab=tabCount-1;
        swipe(260,60,MotionEvent.ACTION_UP);
        assertTrue(rail.getScrollX()>0);
        assertEquals(tabCount-1,tab);
        rail.scrollTo(rail.getChildAt(0).getWidth(),0);
        swipe(260,60,MotionEvent.ACTION_UP);
        assertEquals(0,tab);
    }
    @Test public void rtlSwipesFollowMirroredTabsAndKeepPullToRefresh(){
        pull.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        assertEquals(View.LAYOUT_DIRECTION_RTL,pull.getLayoutDirection());
        swipe(260,60,MotionEvent.ACTION_UP);
        assertEquals(tabCount-1,tab);
        swipe(60,260,MotionEvent.ACTION_UP);
        assertEquals(0,tab);
        swipe(60,260,MotionEvent.ACTION_UP);
        assertEquals(1,tab);
        swipe(60,260,MotionEvent.ACTION_CANCEL);
        assertEquals(1,tab);
        swipe(260,60,MotionEvent.ACTION_UP);
        assertEquals(0,tab);
        assertEquals(0,requests);
        drag();touch(MotionEvent.ACTION_UP,240);
        assertEquals(1,requests);
        assertEquals(0,tab);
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
