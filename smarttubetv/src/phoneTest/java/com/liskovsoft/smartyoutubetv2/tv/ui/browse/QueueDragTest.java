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
