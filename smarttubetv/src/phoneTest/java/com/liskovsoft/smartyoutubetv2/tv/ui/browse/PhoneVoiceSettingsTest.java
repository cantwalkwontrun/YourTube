package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.lang.reflect.Constructor;
import org.json.JSONObject;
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

        @Override public void startActivityForResult(Intent intent,int code,android.os.Bundle options){
            assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH,intent.getAction());
            launches++;
            if(refusal!=null)throw refusal;
        }

        @Override public void addOnResult(OnResult callback){
            registrations++;
        }
    }

    @Test public void missingRecognizerOpensRemoteKeyboardWithoutRegisteringForResults() throws Exception {
        VoiceHost host=Robolectric.buildActivity(VoiceHost.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        host.refusal=new ActivityNotFoundException();
        GlobalPreferences.instance(host);
        AppPrefs prefs=AppPrefs.instance(host);
        NearbyLink old=NearbyLink.current();
        PhoneRemote card=null;
        try{
            NearbyLink.wifiPrefs(host).edit().putString("peer","test")
                    .putString("scope",prefs.activeScope()).putString("viewer",prefs.castScope()).apply();
            NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                    ReflectionHelpers.ClassParameter.from(Context.class,host));
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
            for(String flag:new String[]{"online","casting","compatible","phone"})ReflectionHelpers.setField(phone,flag,true);
            Object session=new Object();
            ReflectionHelpers.setField(phone,"castSession",session);
            ReflectionHelpers.setField(phone,"state",new JSONObject().put("tvRemote",true));
            card=new PhoneRemote(host,session,"Living room");
            card.show();
            ReflectionHelpers.callInstanceMethod(card,"search");
            assertEquals(1,host.launches);
            assertEquals(0,host.registrations);
            android.app.Dialog editor=ReflectionHelpers.getField(card,"editor");
            assertNotNull(editor);
            assertTrue(editor.isShowing());
        }finally{
            if(card!=null)card.dismiss();
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",old);
            NearbyLink.wifiPrefs(host).edit().clear().apply();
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
