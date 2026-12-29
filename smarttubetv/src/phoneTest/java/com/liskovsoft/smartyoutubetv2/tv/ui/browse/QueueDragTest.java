package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.*;
import android.widget.*;
import android.app.Application;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class QueueDragTest {
    private static void touch(QueueDrag drag,View handle,int action,int x,int y){
        MotionEvent event=MotionEvent.obtain(0,0,action,x,y,0);
        try{drag.onTouch(handle,event);}
        finally{event.recycle();}
    }

    @Test public void sidewaysSwipeCancelsUntilFreshTapAndVerticalDragAllowsDrift(){
        Application app=RuntimeEnvironment.getApplication();
        ScrollView scroll=new ScrollView(app);
        LinearLayout feed=new LinearLayout(app);
        scroll.addView(feed);
        for(int i=0;i<2;i++){
            View row=new View(app);
            feed.addView(row);
            row.layout(0,i*120,400,i*120+120);
        }
        View first=feed.getChildAt(0);
        List<Integer> moves=new ArrayList<>();
        int[] clicks={0};
        first.setOnClickListener(v->clicks[0]++);
        QueueDrag drag=new QueueDrag(scroll,feed,first,moves::add);

        touch(drag,first,MotionEvent.ACTION_DOWN,10,60);
        touch(drag,first,MotionEvent.ACTION_UP,240,60);
        touch(drag,first,MotionEvent.ACTION_DOWN,10,60);
        touch(drag,first,MotionEvent.ACTION_MOVE,240,60);
        touch(drag,first,MotionEvent.ACTION_UP,10,60);
        touch(drag,first,MotionEvent.ACTION_DOWN,10,60);
        touch(drag,first,MotionEvent.ACTION_MOVE,240,60);
        touch(drag,first,MotionEvent.ACTION_UP,240,180);
        assertEquals(0,clicks[0]);
        assertTrue(moves.isEmpty());

        touch(drag,first,MotionEvent.ACTION_DOWN,10,60);
        touch(drag,first,MotionEvent.ACTION_UP,12,61);
        assertEquals(1,clicks[0]);
        touch(drag,first,MotionEvent.ACTION_DOWN,10,60);
        touch(drag,first,MotionEvent.ACTION_MOVE,15,150);
        touch(drag,first,MotionEvent.ACTION_UP,240,180);
        assertEquals(Collections.singletonList(1),moves);
        assertEquals(1,clicks[0]);
    }

    @Test public void shortViewportScrollsTowardTheCloserEdge(){
        android.app.Activity host=Robolectric.buildActivity(android.app.Activity.class).setup().get();
        ScrollView scroll=new ScrollView(host);
        LinearLayout feed=new LinearLayout(host);
        feed.setOrientation(LinearLayout.VERTICAL);
        for(int i=0;i<5;i++)feed.addView(new View(host),400,120);
        scroll.addView(feed);
        host.setContentView(scroll);
        scroll.measure(View.MeasureSpec.makeMeasureSpec(400,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(60,View.MeasureSpec.EXACTLY));
        scroll.layout(0,0,400,60);
        scroll.scrollTo(0,120);
        int[] location=new int[2];
        scroll.getLocationOnScreen(location);
        View row=feed.getChildAt(1);
        QueueDrag drag=new QueueDrag(scroll,feed,row,delta->fail());
        drag.onTouch(row,MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,10,location[1]+12,0));
        drag.onTouch(row,MotionEvent.obtain(0,80,MotionEvent.ACTION_MOVE,10,location[1]+48,0));
        drag.run();
        assertTrue("bottom drag moved to "+scroll.getScrollY(),scroll.getScrollY()>120);
        drag.onTouch(row,MotionEvent.obtain(0,90,MotionEvent.ACTION_CANCEL,10,0,0));
    }
    @Test public void legacyQueueDragStopsBelowTheFixedPlayingRow(){
        Application app=RuntimeEnvironment.getApplication();
        ScrollView scroll=new ScrollView(app);
        LinearLayout feed=new LinearLayout(app);
        scroll.addView(feed);
        for(int i=0;i<3;i++){
            View row=new View(app);
            feed.addView(row);
            row.layout(0,i*120,400,i*120+120);
        }
        List<Integer> moves=new ArrayList<>();
        View bottom=feed.getChildAt(2);
        QueueDrag drag=new QueueDrag(scroll,feed,bottom,1,moves::add);
        drag.onTouch(bottom,MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,10,300,0));
        drag.onTouch(bottom,MotionEvent.obtain(0,80,MotionEvent.ACTION_UP,10,5,0));
        assertEquals(Collections.singletonList(-1),moves);
    }
    @Test public void dropCommitsOnceAndCancelDoesNothing(){
        Application app=RuntimeEnvironment.getApplication();
        ScrollView scroll=new ScrollView(app);
        LinearLayout feed=new LinearLayout(app);
        scroll.addView(feed);
        for(int i=0;i<4;i++){
            View row=new View(app);
            feed.addView(row);
            row.layout(0,i*120,400,i*120+120);
        }
        List<Integer> moves=new ArrayList<>();
        View first=feed.getChildAt(0);
        QueueDrag listener=new QueueDrag(scroll,feed,first,moves::add);
        for(int finish:new int[]{MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_UP}){
            listener.onTouch(first,MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,10,55,0));
            listener.onTouch(first,MotionEvent.obtain(0,100,MotionEvent.ACTION_MOVE,10,430,0));
            assertTrue(moves.isEmpty());
            listener.onTouch(first,MotionEvent.obtain(0,150,finish,10,430,0));
            for(int i=0;i<4;i++)assertEquals(0,feed.getChildAt(i).getTranslationY(),0);
        }
        assertEquals(Collections.singletonList(3),moves);
        for(int[] move:new int[][]{{0,355},{3,-355},{0,61},{3,-61},{0,58}}){
            View item=feed.getChildAt(move[0]);
            QueueDrag drag=new QueueDrag(scroll,feed,item,moves::add);
            int y=item.getTop()+60;
            drag.onTouch(item,MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,10,y,0));
            drag.onTouch(item,MotionEvent.obtain(0,100,MotionEvent.ACTION_MOVE,10,y+move[1],0));
            drag.onTouch(item,MotionEvent.obtain(0,150,MotionEvent.ACTION_UP,10,y+move[1],0));
        }
        assertEquals(Arrays.asList(3,3,-3,1,-1),moves);
        // A short drag can arrive with no intermediate MOVE before release.
        moves.clear();
        listener.onTouch(first,MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,10,55,0));
        listener.onTouch(first,MotionEvent.obtain(0,16,MotionEvent.ACTION_UP,10,175,0));
        assertEquals(Collections.singletonList(1),moves);
        assertEquals(0,first.getTranslationY(),0);
    }
}
