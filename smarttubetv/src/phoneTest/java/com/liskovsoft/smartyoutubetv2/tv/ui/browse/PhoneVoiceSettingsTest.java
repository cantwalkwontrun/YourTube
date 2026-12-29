package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import java.lang.reflect.Constructor;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneVoiceSettingsTest {
    public static class VoiceHost extends MotherActivity {
        RuntimeException refusal;
        int launches, registrations;

        @Override public void startActivityForResult(Intent intent,int code){
            assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH,intent.getAction());
            launches++;
            if(refusal!=null)throw refusal;
        }

        @Override public void addOnResult(OnResult callback){
            registrations++;
        }
    }

    @Test public void rejectedVoiceLaunchKeepsTypedQueryAndRegistersOnlyOnSuccessfulRetry() throws Exception {
        VoiceHost host=Robolectric.buildActivity(VoiceHost.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        PhoneScreen screen=ctor.newInstance(host);
        ReflectionHelpers.callInstanceMethod(screen,"openSearch");
        EditText input=ReflectionHelpers.getField(screen,"searchInput");
        input.setText("my draft");
        View mic=screen.findViewWithTag("searchVoice");
        assertNotNull(mic);
        for(RuntimeException refusal:new RuntimeException[]{new SecurityException(),new ActivityNotFoundException(),
                new IllegalStateException()}){
            host.refusal=refusal;
            assertTrue(mic.performClick());
            assertEquals(0,host.registrations);
            assertSame(input,ReflectionHelpers.getField(screen,"searchInput"));
            assertEquals("my draft",input.getText().toString());
        }
        host.refusal=null;
        assertTrue(mic.performClick());
        assertEquals(4,host.launches);
        assertEquals(1,host.registrations);
    }
}
