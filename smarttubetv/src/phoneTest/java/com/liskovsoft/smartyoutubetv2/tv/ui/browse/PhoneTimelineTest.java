package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.graphics.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneTimelineTest {
    @Test public void spansAndPointMarkersUseTheExactProgressTrack(){
        SeekBarSegment span=new SeekBarSegment(),point=new SeekBarSegment();
        span.startProgress=.25f;
        span.endProgress=.5f;
        point.startProgress=1;
        PhoneTimeline track=new PhoneTimeline(2,()->Arrays.asList(span,point));
        List<RectF> bars=new ArrayList<>();
        track.setBounds(10,4,110,26);
        track.setLevel(7500);
        track.draw(new Canvas(){
            @Override public void drawRect(float l,float t,float r,float b,Paint paint){
                bars.add(new RectF(l,t,r,b));
            }
        });
        assertEquals(Arrays.asList(new RectF(10,14,110,16),new RectF(10,14,85,16),
                new RectF(35,14,60,16),new RectF(108,14,110,16)),bars);
    }
}
