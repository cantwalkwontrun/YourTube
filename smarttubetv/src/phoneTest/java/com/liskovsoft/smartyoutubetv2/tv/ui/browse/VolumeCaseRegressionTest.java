package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.Application;
import android.media.AudioManager;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,shadows=VolumeCaseRegressionTest.Recorder.class)
public class VolumeCaseRegressionTest {
    @Implements(AudioManager.class)
    public static class Recorder {
        static int max,level;
        static List<Integer> writes=new ArrayList<>();
        @Implementation public int getStreamMaxVolume(int stream) { return max; }
        @Implementation public int getStreamVolume(int stream) { return level; }
        @Implementation public void setStreamVolume(int stream,int target,int flags){ writes.add(target);level=target; }
    }
    private void check(int max,int level) throws Exception {
        java.lang.reflect.Field f=Utils.class.getDeclaredField("sGlobalVolumeFixed");
        f.setAccessible(true);f.set(null,null);
        Recorder.writes.clear();Recorder.max=max;Recorder.level=level;
        int result=Utils.getVolume(RuntimeEnvironment.getApplication(),null);
        assertEquals("Reading "+level+" of "+max+" returned "+result+"% and changed level to "+Recorder.level, Collections.emptyList(),Recorder.writes);
    }
    @Test public void silent() throws Exception {check(15,0);}
    @Test public void fine() throws Exception {check(150,1);}
}
