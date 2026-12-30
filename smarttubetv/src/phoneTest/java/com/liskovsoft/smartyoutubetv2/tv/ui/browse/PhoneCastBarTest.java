package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, qualifiers="w360dp-h780dp-port-mdpi")
public class PhoneCastBarTest {
    private PhoneCastBar bar;
    private TextView clock;
    private ImageView pause,next;
    private int taps,pauses,skips,opens;
    private boolean open;
    private QueueDock dock;

    @Before public void setup(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        LinearLayout root=new LinearLayout(host);
        root.setOrientation(LinearLayout.VERTICAL);
        dock=new QueueDock(host){
            boolean isOpen(){return open;}
            boolean canSwipe(float y){return true;}
            void showQueue(boolean value){open=value;setVisibility(open?VISIBLE:GONE);}
            int collapsedHeight(){return 0;}
            int expandedHeight(){return 400;}
            void settle(boolean value){finish(value);}
        };
        dock.setVisibility(View.GONE);
        TextView title=new QueueTitleView(host,"Current video",14);
        clock=new TextView(host);
        clock.setTextSize(12);
        clock.setText("14:15 / 28:09");
        pause=new ImageView(host);
        pause.setOnClickListener(v->pauses++);
        next=new ImageView(host);
        next.setOnClickListener(v->skips++);
        bar=new PhoneCastBar(host,dock,new ImageView(host),title,clock,pause,next,()->taps++,()->opens++);
        bar.queue("28/28",false);
        root.addView(bar,-1,-2);
        root.addView(dock,-1,-2);
        host.setContentView(root);
        layout(360);
    }
    private void layout(int width){
        bar.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        bar.layout(0,0,width,bar.getMeasuredHeight());
    }
    private PhoneQueueBar count(){return (PhoneQueueBar)((LinearLayout)clock.getParent()).getChildAt(1);}
    private String countLabel(){return ((TextView)count().getChildAt(1)).getText().toString();}
    private void touch(int action,int x,int y){
        MotionEvent event=MotionEvent.obtain(0,20,action,x,y,0);
        bar.dispatchTouchEvent(event);
        event.recycle();
    }
    private void tap(int x){
        touch(MotionEvent.ACTION_DOWN,x,25);
        touch(MotionEvent.ACTION_UP,x,25);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void skipTracksTheActualQueueEvenWhenTheCountIsHidden() throws Exception {
        org.json.JSONArray rows=new org.json.JSONArray().put("a").put("b");
        org.json.JSONObject state=new org.json.JSONObject().put("queue",rows).put("queuePosition",2);
        assertTrue(PhoneCastBar.canSkip(state));
        state.put("fullQueue",true);
        bar.queue("2/2",true);
        bar.updateNext(state);
        assertFalse(next.isEnabled());
        tap(330);
        assertEquals(0,skips);
        bar.updateNext(state.put("loopQueue",true));
        assertTrue(next.isEnabled());
        tap(330);
        assertEquals(1,skips);
        state.put("loopQueue",false);
        rows.put("c");
        bar.updateNext(state);
        assertTrue(next.isEnabled());
        assertFalse(PhoneCastBar.canSkip(state.put("queuePosition",0)));
    }
    @Test public void lastVideoUsesOneRowAndCountUpdatesWithoutReplacingTransport(){
        for(int width:new int[]{360,800}){
            layout(width);
            int combined=bar.getHeight();
            assertEquals(LinearLayout.HORIZONTAL,((LinearLayout)clock.getParent()).getOrientation());
            bar.queue(null,false);
            layout(width);
            assertEquals("The count must not add height to the player",bar.getHeight(),combined);
            bar.queue("28/28",false);
            layout(width);
            assertEquals("28/28",countLabel());
            assertEquals(View.VISIBLE,count().getVisibility());
            assertEquals(48,pause.getWidth());
            assertEquals(48,next.getWidth());
            assertTrue(count().getRight()<=((View)count().getParent()).getWidth());
        }
        bar.queue("28/29",false);
        assertEquals("28/29",countLabel());
        assertSame(pause,bar.getChildAt(2));
        bar.queue("28/29",true);
        assertEquals(View.GONE,count().getVisibility());
        bar.queue(null,false);
        assertEquals(View.GONE,count().getVisibility());
    }
    @Test public void titleAndArtworkOpenNowPlayingEvenWithQueueExpanded(){
        for(boolean expanded:new boolean[]{false,true}){
            bar.queue("28/28",expanded);
            bar.getChildAt(0).performClick();
            bar.getChildAt(1).performClick();
        }
        assertEquals(4,opens);
        assertEquals(0,taps);
        bar.queue(null,false);
        assertEquals("Now playing, Current video",bar.getChildAt(1).getContentDescription());
        bar.getChildAt(1).performClick();
        assertEquals(5,opens);
        assertEquals(0,taps);
    }
    @Test public void countOpensQueueWithoutOpeningVideo(){
        android.graphics.Rect bounds=new android.graphics.Rect();
        count().getDrawingRect(bounds);
        bar.offsetDescendantRectToMyCoords(count(),bounds);
        touch(MotionEvent.ACTION_DOWN,bounds.centerX(),bounds.centerY());
        touch(MotionEvent.ACTION_UP,bounds.centerX(),bounds.centerY());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,taps);
        assertEquals(0,opens);
    }
    @Test public void accessibleTargetsAreDistinct(){
        assertFalse(bar.getChildAt(0).isFocusable());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,bar.getChildAt(0).getImportantForAccessibility());
        assertTrue(bar.getChildAt(1).isFocusable());
        assertTrue(count().isFocusable());
        assertEquals("Expand TV queue, 28 of 28",count().getContentDescription());
        assertTrue(count().getHeight()>=24);
        assertEquals(((View)count().getParent()).getWidth(),count().getRight());
    }
    @Test public void expandedBarCanCollapseQueueWithoutTappingControlsBehindIt(){
        dock.showQueue(true);
        View button=new View(bar.getContext());
        button.setOnClickListener(v->taps++);
        dock.addView(button,-1,-1);
        dock.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.EXACTLY));
        dock.layout(0,0,360,400);
        bar.queue("28/28",true);
        layout(360);
        tap(330);
        assertEquals(1,skips);
        assertEquals(0,taps);
        assertTrue(open);
        int before=dock.getHeight();
        touch(MotionEvent.ACTION_DOWN,330,10);
        touch(MotionEvent.ACTION_MOVE,330,80);
        assertEquals(before-70,dock.getLayoutParams().height);
        touch(MotionEvent.ACTION_UP,330,90);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse(open);
        assertEquals(1,skips);
        assertEquals(0,taps);
    }
    @Test public void narrowBarCanWrapTheCount(){
        clock.setText("1:23:45 / 2:34:56");
        clock.setTextSize(20);
        // Legacy Robolectric measures each character as one pixel. Give the clock a
        // realistic minimum width so that the two labels cannot fit horizontally.
        clock.setMinWidth(100);
        bar.queue("123/300",false);
        layout(280);
        assertEquals(LinearLayout.VERTICAL,((LinearLayout)clock.getParent()).getOrientation());
        assertTrue(count().getTop()>=clock.getBottom());
    }
    @Test public void watchFeedCannotInterceptTheQueueDrag(){
        boolean[] blocked={false};
        LinearLayout watch=new LinearLayout(bar.getContext()){
            @Override public void requestDisallowInterceptTouchEvent(boolean disallow){
                blocked[0]=disallow;
                super.requestDisallowInterceptTouchEvent(disallow);
            }
        };
        ((LinearLayout)bar.getParent()).removeView(bar);
        watch.addView(bar);
        touch(MotionEvent.ACTION_DOWN,100,25);
        assertTrue(blocked[0]);
        touch(MotionEvent.ACTION_CANCEL,100,25);
        assertFalse(blocked[0]);
        bar.queue(null,false);
        touch(MotionEvent.ACTION_DOWN,100,25);
        assertFalse(blocked[0]);
        touch(MotionEvent.ACTION_CANCEL,100,25);
    }
    @Test public void swipeOpensFromZeroHeightAndDoesNotSkip(){
        tap(100);
        tap(280);
        tap(330);
        assertEquals(0,taps);
        assertEquals(1,opens);
        assertEquals(1,pauses);
        assertEquals(1,skips);
        touch(MotionEvent.ACTION_DOWN,330,40);
        touch(MotionEvent.ACTION_MOVE,330,-30);
        assertEquals(70,dock.getLayoutParams().height);
        touch(MotionEvent.ACTION_UP,330,-40);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(open);
        assertEquals(1,skips);
    }
}
