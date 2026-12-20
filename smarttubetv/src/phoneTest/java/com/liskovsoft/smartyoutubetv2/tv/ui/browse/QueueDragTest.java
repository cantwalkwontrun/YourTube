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
    }
}
