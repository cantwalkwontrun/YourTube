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
public class GripCaseRegressionTest {
    @Test public void twoStationaryFingersDoNotMoveRows(){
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
        event(listener, first, 0, MotionEvent.ACTION_DOWN,0);
        event(listener, first, 50, MotionEvent.ACTION_POINTER_DOWN|(1<<8),0,1);
        event(listener, first, 80, MotionEvent.ACTION_POINTER_UP,0,1);
        event(listener, first, 160, MotionEvent.ACTION_UP,1);
        assertEquals("Two stationary contacts changed order",Collections.emptyList(),moves);
    }
    private void event(QueueDrag listener,View row,long time,int action,int... ids){
        MotionEvent.PointerProperties[] p=new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] c=new MotionEvent.PointerCoords[ids.length];
        for(int i=0;i<ids.length;i++){
            p[i]=new MotionEvent.PointerProperties();
            p[i].id=ids[i];p[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            c[i]=new MotionEvent.PointerCoords();
            c[i].x=10;c[i].y=ids[i]==0?55:430;c[i].pressure=1;c[i].size=1;
        }
        MotionEvent e=MotionEvent.obtain(0,time,action,ids.length,p,c,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        listener.onTouch(row,e);e.recycle();
    }
}
