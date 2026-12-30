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
    @Test public void customMarkerAcceptsPickerSizeAndRejectsCorruptOrOversizedData(){
        assertNull(TimelineMarker.decode(null));
        assertNull(TimelineMarker.decode(""));
        assertNull(TimelineMarker.decode("A"));
        // Single-colour PNG fixtures keep this test independent of the platform encoder.
        assertNull(TimelineMarker.decode("iVBORw0KGgoAAAANSUhEUgAAAQAAAAEAAQAAAAB0CZXLAAAAH0lEQVR4nO3BAQ0AAADCoPdPbQ43oAAAAAAAAAAAvg0hAAAB8Wch7gAAAABJRU5ErkJggg==")); // 256 x 256
        String png="iVBORw0KGgoAAAANSUhEUgAAAEAAAABAAQAAAACCEkxzAAAAD0lEQVR4nGNgGAWjgHwAAAJAAAFZNqEDAAAAAElFTkSuQmCC"; // 64 x 64
        Bitmap decoded=TimelineMarker.decode(png);
        assertNotNull(decoded);
        assertEquals(64,decoded.getWidth());
        assertEquals(64,decoded.getHeight());
        // Base64 ignores newlines, so only the encoded length changes at the limit.
        char[] padding=new char[65536-png.length()];
        Arrays.fill(padding,'\n');
        String atLimit=png+new String(padding);
        assertNotNull(TimelineMarker.decode(atLimit));
        assertNull(TimelineMarker.decode(atLimit+"\n"));
    }

    @Test public void brokenCustomMarkerFallsBackToRed(){
        android.widget.SeekBar seek=new android.widget.SeekBar(org.robolectric.RuntimeEnvironment.getApplication());
        TimelineMarker.apply(seek,"Custom","A");
        assertEquals(PhoneTimeline.RED,seek.getThumbTintList().getDefaultColor());
    }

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
