package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.view.MotionEvent;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="mdpi")
public class QueueDockTest {
    private boolean open,blocked;
    private int taps,toggles;

    @Test public void childTapsAndVerticalSwipesAreExclusive(){
        Application app=RuntimeEnvironment.getApplication();
        PhoneScreen.QueueDock dock=new PhoneScreen.QueueDock(app){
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
