package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,shadows=PhoneMenuHighlightTest.RealStates.class)
public class PhoneMenuHighlightTest {
    // The bundled Robolectric shadow records addState in a map without passing
    // it to Android. Exercise the real drawable state changes for these tests.
    @org.robolectric.annotation.Implements(android.graphics.drawable.StateListDrawable.class)
    public static class RealStates extends org.robolectric.shadows.ShadowDrawable {}
    private int clicks;

    private TextView action(Activity host){
        TextView row=new TextView(host);
        row.setText("Play next");
        row.setBackgroundColor(0xff212121);
        Drawable surface=row.getBackground();
        row.setOnClickListener(v->clicks++);
        PhoneMotion.responsive(row);
        assertSame(surface,row.getBackground());
        return row;
    }

    @Test public void keyboardFocusSurvivesActivationAndFollowsTheNextRow(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        LinearLayout list=new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView first=action(host),next=action(host);
        list.addView(first,-1,100);
        list.addView(next,-1,100);
        host.setContentView(list);
        assertTrue(next.requestFocusFromTouch());
        Drawable idle=first.getForeground().getCurrent();
        assertTrue(first.requestFocus());
        Drawable focused=first.getForeground().getCurrent();
        assertNotSame(idle,focused);
        first.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));
        assertNotSame(focused,first.getForeground().getCurrent());
        assertEquals(0,clicks);
        first.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,clicks);
        assertSame(focused,first.getForeground().getCurrent());
        assertTrue(next.requestFocus());
        assertSame(idle,first.getForeground().getCurrent());
    }

    @Test public void reducedMotionKeepsTouchFeedbackWithoutScalingOrClickingOnCancel(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        AppPrefs prefs=AppPrefs.instance(host);
        String saved=prefs.getProfileData(YourTubeAppearance.KEY);
        try{
            prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":true}");
            TextView row=action(host);
            host.setContentView(row);
            row.layout(0,0,240,100);
            Drawable idle=row.getForeground().getCurrent();
            touch(row,MotionEvent.ACTION_DOWN);
            assertNotSame(idle,row.getForeground().getCurrent());
            assertNull(row.getStateListAnimator());
            DrawableContainer.DrawableContainerState state=
                    (DrawableContainer.DrawableContainerState)row.getForeground().getConstantState();
            assertEquals(0,state.getExitFadeDuration());
            touch(row,MotionEvent.ACTION_CANCEL);
            assertSame(idle,row.getForeground().getCurrent());
            assertEquals(0,clicks);
            touch(row,MotionEvent.ACTION_DOWN);
            touch(row,MotionEvent.ACTION_UP);
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,clicks);
        }finally{
            prefs.setProfileData(YourTubeAppearance.KEY,saved);
        }
    }

    private void touch(TextView row,int action){
        MotionEvent event=MotionEvent.obtain(0,10,action,50,40,0);
        try{row.dispatchTouchEvent(event);}finally{event.recycle();}
    }
}
