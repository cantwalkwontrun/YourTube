package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="mdpi")
public class PhoneCastLayoutTest {
    private static void resize(View view,int width,int height){
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        view.layout(0,0,width,height);
    }

    @Test public void foldAndExpandQueueRestoresPlayerAndTrack(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout watch=new FrameLayout(host);
        LinearLayout queue=new LinearLayout(host);
        queue.setVisibility(View.GONE);
        int[] measured={0};
        TextView elapsed=new TextView(host);
        TimelineSeek track=new TimelineSeek(host,3);
        PhoneCastLayout layout=new PhoneCastLayout(host,watch,queue,width->measured[0]=width,
                elapsed,track,new ImageView(host),new ImageView(host));
        resize(layout,220,200);
        assertEquals(View.GONE,elapsed.getVisibility());
        assertEquals(96,((FrameLayout.LayoutParams)track.getLayoutParams()).getMarginStart());
        watch.setVisibility(View.GONE);
        queue.setVisibility(View.VISIBLE);
        resize(layout,220,200);
        assertEquals(View.GONE,layout.player.getVisibility());
        assertEquals(220,measured[0]);
        resize(layout,800,400);
        assertEquals(LinearLayout.HORIZONTAL,layout.getOrientation());
        assertEquals(View.VISIBLE,layout.player.getVisibility());
        assertEquals(800-layout.player.getWidth(),measured[0]);
        assertEquals(0,((FrameLayout.LayoutParams)track.getLayoutParams()).getMarginStart());
        queue.setVisibility(View.GONE);
        watch.setVisibility(View.VISIBLE);
        resize(layout,360,740);
        assertEquals(LinearLayout.VERTICAL,layout.getOrientation());
        assertEquals(View.VISIBLE,elapsed.getVisibility());
        assertEquals(360,layout.player.getWidth());
        assertEquals(layout.player.getBottom(),watch.getTop());
    }
}
