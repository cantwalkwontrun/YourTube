package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.MotionEvent;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneMiniTest {
    private void size(PhoneMini mini,int width,int height){
        mini.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        mini.layout(0,0,width,height);
    }

    @Test public void enteringPipDuringDragFillsWindowAndRestoresCorner(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneMini mini=new PhoneMini(activity,()->{});
        mini.setVisibility(View.VISIBLE);
        size(mini,360,740);
        View panel=mini.getChildAt(0);
        float cornerX=panel.getX(),cornerY=panel.getY();
        MotionEvent down=MotionEvent.obtain(1000,1000,MotionEvent.ACTION_DOWN,130,55,0);
        MotionEvent move=MotionEvent.obtain(1000,1040,MotionEvent.ACTION_MOVE,55,15,0);
        panel.dispatchTouchEvent(down);
        panel.dispatchTouchEvent(move);
        down.recycle();
        move.recycle();
        assertTrue(panel.getX()<cornerX);
        mini.pip(true);
        size(mini,240,135);
        assertEquals(0f,panel.getX(),.01f);
        assertEquals(0f,panel.getY(),.01f);
        assertEquals(240,panel.getWidth());
        assertEquals(135,panel.getHeight());
        mini.pip(false);
        size(mini,360,740);
        assertEquals(cornerX,panel.getX(),.01f);
        assertEquals(cornerY,panel.getY(),.01f);
    }
}
