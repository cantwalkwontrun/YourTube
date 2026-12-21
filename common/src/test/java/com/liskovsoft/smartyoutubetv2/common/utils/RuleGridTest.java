package com.liskovsoft.smartyoutubetv2.common.utils;

import android.app.Activity;
import android.content.ContextWrapper;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,manifest=Config.NONE)
public class RuleGridTest {
    @Test public void largeTextAndOddRowsStack(){
        assertTrue(YourTubeDialog.pairedChoices(300,150,2));
        assertFalse(YourTubeDialog.pairedChoices(299,150,2));
        assertFalse(YourTubeDialog.pairedChoices(300,180,2));
        assertFalse(YourTubeDialog.pairedChoices(300,150,1));
    }
    @Test public void resizeAndFocusPreserveChoiceAndCancellation(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        ContextWrapper mobile=new ContextWrapper(host){
            @Override public String getPackageName(){return "app.yourtube.mobile";}
        };
        int[] selected={-1};
        YourTubeDialog.Builder builder=new YourTubeDialog.Builder(mobile).setCompactChoices(true)
            .setInitialFocus(1).setItems(new String[]{"Sponsor","Interaction reminder (subscribe)","Category"},
                (d,i)->selected[0]=i);
        YourTubeDialog dialog=builder.show();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Button focused=(Button)dialog.getCurrentFocus();
        LinearLayout pair=(LinearLayout)focused.getParent();
        assertEquals(2,pair.getChildCount());
        pair.measure(View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.EXACTLY),0);
        assertEquals(LinearLayout.HORIZONTAL,pair.getOrientation());
        assertTrue(focused.getMeasuredHeight()>0);
        pair.layout(0,0,720,pair.getMeasuredHeight());
        assertTrue(pair.getChildAt(1).getLeft()>pair.getChildAt(0).getRight());
        pair.measure(View.MeasureSpec.makeMeasureSpec(120,View.MeasureSpec.EXACTLY),0);
        assertEquals(LinearLayout.VERTICAL,pair.getOrientation());
        focused.performClick();
        assertEquals(1,selected[0]);
        selected[0]=-1;
        builder.show().cancel();
        assertEquals(-1,selected[0]);
        host.finish();
    }
}
