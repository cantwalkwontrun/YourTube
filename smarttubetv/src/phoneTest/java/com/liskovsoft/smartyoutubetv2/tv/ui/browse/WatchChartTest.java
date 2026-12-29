package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class WatchChartTest {
    private static final long MINUTE=60_000L;

    @Test public void scaleCoversEmptyShortAndLongDays(){
        assertTrue(WatchChart.scaleMinutes(0)>0);
        assertEquals(2,WatchChart.scaleMinutes(1));
        assertEquals(16*60,WatchChart.scaleMinutes(12*60*MINUTE+1));
        assertEquals(16*60,WatchChart.scaleMinutes(16*60*MINUTE));
        assertTrue(WatchChart.scaleMinutes(25*60*MINUTE)>=25*60);
    }

    @Test public void allDaysCanBeReadAndSelectedEvenWhenEmpty(){
        WatchChart chart=new WatchChart(RuntimeEnvironment.getApplication());
        long[] days={MINUTE,2*MINUTE,0,4*MINUTE,5*MINUTE,6*MINUTE,67*MINUTE};
        chart.bind(days);
        assertEquals(7,chart.getChildCount());
        for(int i=0;i<days.length;i++){
            View day=chart.getChildAt(i);
            assertTrue(day.isFocusable());
            assertTrue(day.getContentDescription().toString().endsWith(", "+WatchTime.duration(days[i])));
            assertTrue(day.performClick());
            assertTrue(day.isSelected());
            if(i>0)assertFalse(chart.getChildAt(i-1).isSelected());
        }
        View today=chart.getChildAt(6);
        assertEquals("Today, 1 hr 7 min",today.getContentDescription());
        today.performClick();
        assertFalse(today.isSelected());
        chart.bind(new long[7]);
        assertEquals("Today, 0 min",today.getContentDescription());
    }

    @Test public void scaleLabelsAndLastDayValueFitPhoneAndTablet(){
        WatchChart chart=new WatchChart(RuntimeEnvironment.getApplication());
        float density=chart.getResources().getDisplayMetrics().density;
        chart.bind(new long[]{16*60*MINUTE,0,0,0,0,0,67*MINUTE});
        chart.getChildAt(6).performClick();
        for(int dp:new int[]{240,540}){
            int width=Math.round(dp*density),height=Math.round(174*density);
            chart.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
            chart.layout(0,0,width,height);
            List<String> labels=new ArrayList<>();
            chart.onDraw(new Canvas(){
                @Override public void drawText(String text,float x,float y,Paint paint){
                    labels.add(text);
                    float length=paint.measureText(text);
                    float left=paint.getTextAlign()==Paint.Align.CENTER?x-length/2:x;
                    assertTrue(text,left>=0 && left+length<=width);
                    assertTrue(text,y+paint.ascent()>=0 && y+paint.descent()<=height);
                }
            });
            assertTrue(labels.contains("16 hr"));
            assertTrue(labels.contains("8 hr"));
            assertTrue(labels.contains("Today"));
            assertTrue(labels.get(labels.size()-1).contains("1 hr 7 min"));
        }
    }
}
