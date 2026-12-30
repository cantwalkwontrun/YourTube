package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneComponentsTest {
    @Test @Config(qualifiers="mdpi")
    public void floatingQueueReversedDragDoesNotBecomeATap(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        int[] opens={0};
        PhoneQueueBar bar=new PhoneQueueBar(host,PhoneQueueBar.Placement.FLOATING,false,()->opens[0]++);
        host.setContentView(bar);
        bar.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(56,View.MeasureSpec.EXACTLY));
        bar.layout(0,0,320,56);
        int slop=ViewConfiguration.get(host).getScaledTouchSlop();
        queueGesture(bar,2*slop,0);
        queueGesture(bar,slop,slop);
        assertEquals(0,opens[0]);
        queueGesture(bar,slop-1,0);
        assertEquals(1,opens[0]);
        queueGesture(bar,2*slop,80);
        assertEquals(2,opens[0]);
    }

    @Test @Config(qualifiers="mdpi")
    public void slidingSidewaysAcrossAnyQueueBarDoesNotOpenIt(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        int slop=ViewConfiguration.get(host).getScaledTouchSlop();
        for(PhoneQueueBar.Placement placement:PhoneQueueBar.Placement.values()){
            int[] opens={0};
            PhoneQueueBar bar=new PhoneQueueBar(host,placement,false,()->opens[0]++);
            host.setContentView(bar);
            bar.layout(0,0,320,56);
            queueGesture(bar,2*slop,0,true);
            assertEquals(placement.name(),0,opens[0]);
            queueGesture(bar,slop-1,0,true);
            assertEquals(placement.name(),1,opens[0]);
        }
    }

    private static void queueGesture(View bar,int travel,int release){
        queueGesture(bar,travel,release,false);
    }

    private static void queueGesture(View bar,int travel,int release,boolean horizontal){
        int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP};
        int[] offsets={0,travel,release};
        for(int i=0;i<actions.length;i++){
            MotionEvent event=MotionEvent.obtain(0,20L*i,actions[i],horizontal?100+offsets[i]:100,horizontal?28:48-offsets[i],0);
            try{bar.dispatchTouchEvent(event);}finally{event.recycle();}
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void queueAccessibilityFollowsThePreviewAfterReordering(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneQueueBar bar=new PhoneQueueBar(host,PhoneQueueBar.Placement.DOCK,false,()->{});
        host.setContentView(bar);
        bar.bindLocal("Queue","1/3","Second",false);
        assertEquals("Expand queue, Next: Second",bar.createAccessibilityNodeInfo().getContentDescription());
        bar.bindLocal("Queue","1/3","Third",false);
        assertEquals("Expand queue, Next: Third",bar.createAccessibilityNodeInfo().getContentDescription());
        bar.bindLocal("Queue","3/3","Second",true);
        assertEquals("Expand queue, Last video: Second",bar.createAccessibilityNodeInfo().getContentDescription());
        bar.bindLocal("Queue","1 video",null,false);
        assertEquals("Expand queue",bar.createAccessibilityNodeInfo().getContentDescription());
    }

    @Test public void subscriptionReuseClearsPendingAndTrailingIcon(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        TextView button=new TextView(host);
        SubscriptionButton.bind(button,true,false);
        assertTrue(button.isSelected());
        assertNotNull(button.getCompoundDrawablesRelative()[2]);
        SubscriptionButton.bind(button,true,true);
        assertEquals(host.getString(R.string.yt_channel_unsubscribing),button.getText().toString());
        assertNull(button.getCompoundDrawablesRelative()[2]);
        SubscriptionButton.bind(button,false,false);
        assertFalse(button.isSelected());
        assertNull(button.getCompoundDrawablesRelative()[2]);
        assertEquals(0,button.getCompoundDrawablePadding());
        assertEquals(host.getString(R.string.yt_channel_subscribe),button.getContentDescription());
    }

    @Test public void searchFieldsKeepIndependentQueriesAndStartIcons(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        EditText downloads=PhoneSearch.field(host,"Search downloads");
        downloads.setText("music");
        EditText remote=PhoneSearch.field(host,"Search on TV");
        assertEquals("",remote.getText().toString());
        assertEquals("music",downloads.getText().toString());
        assertNotNull(remote.getCompoundDrawablesRelative()[0]);
        assertEquals(1,remote.getMaxLines());
    }

    @Test public void closeButtonCallsOnlyItsOwnPanel(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        LinearLayout first=new LinearLayout(host),second=new LinearLayout(host);
        int[] calls=new int[2];
        CommentHeader.attach(first,false,()->calls[0]++);
        CommentHeader.attach(second,true,()->calls[1]++);
        java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
        second.findViewsWithText(matches,"Close comments",android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertEquals(1,matches.size());
        assertTrue(matches.get(0).performClick());
        assertArrayEquals(new int[]{0,1},calls);
    }
}
