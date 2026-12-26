package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import com.liskovsoft.googlecommon.service.oauth.YouTubeAccount;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class NearbyProfileTest {
    private static void accept(NearbyLink phone,String receiver,String video) throws Exception {
        JSONObject reply=new JSONObject().put("protocol",2).put("receiver",receiver)
                .put("casting",video!=null).put("queue",new JSONArray());
        if(video!=null)reply.put("current",new JSONObject().put("id",video));
        ReflectionHelpers.callInstanceMethod(phone,"accept",
                ReflectionHelpers.ClassParameter.from(JSONObject.class,reply),
                ReflectionHelpers.ClassParameter.from(JSONObject.class,null));
    }

    @Test public void phoneSessionTracksTheCastRatherThanIndividualVideosOrReplies() throws Exception {
        NearbyLink previous=NearbyLink.current();
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(Context.class,RuntimeEnvironment.getApplication()));
        // Inject replies directly without launching a worker or opening a socket.
        ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
        try{
            accept(phone,"tv",null);
            assertNull(NearbyLink.castSession());
            accept(phone,"tv","video1");
            Object first=NearbyLink.castSession();
            assertNotNull(first);
            accept(phone,"tv","video1");
            assertSame(first,NearbyLink.castSession());
            accept(phone,"tv","video2");
            assertSame(first,NearbyLink.castSession());
            accept(phone,"restarted","video2");
            Object replacement=NearbyLink.castSession();
            assertNotNull(replacement);
            assertNotSame(first,replacement);
            accept(phone,"restarted",null);
            assertNull(NearbyLink.castSession());
            accept(phone,"restarted","video2");
            assertNotNull(NearbyLink.castSession());
            assertNotSame(replacement,NearbyLink.castSession());
        }finally{
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
        }
    }

    @Test public void tvRestoresPairingAndDropsOldCastWithoutActivityResume(){
        Application app=RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(app);
        AppPrefs profiles=AppPrefs.instance(app);
        profiles.enableMultiProfiles(false);
        YouTubeAccount other=YouTubeAccount.from(Helpers.mergeData(
                0,"Other",null,false,"test","example",true,"other","handle"));
        // Simulate a stale saved profile before startup resolves to the guest.
        profiles.onAccountChanged(other);
        ReflectionHelpers.setField(profiles,"profileReady",false);
        // No endpoint or credentials, so the worker cannot open a socket.
        NearbyLink.wifiPrefs(app).edit().putString("peer","fixture")
                .putString("scope",profiles.activeScope()).putString("viewer","anonymous_yt_scope").apply();
        try{
            NearbyLink.watchTvProfile(app);
            NearbyLink.start(app);
            assertNull(NearbyLink.current());
            profiles.reconcileStartupProfile();
            NearbyLink first=NearbyLink.current();
            assertNotNull(first);
            ReflectionHelpers.setField(first,"casting",true);
            assertTrue(NearbyLink.casting());
            profiles.onAccountChanged(null);
            assertSame(first,NearbyLink.current());
            profiles.onAccountChanged(other);
            assertNull(NearbyLink.current());
            assertTrue(ReflectionHelpers.<Boolean>getStaticField(NearbyLink.class,"requiresConnect"));
            assertFalse(NearbyLink.casting());
            profiles.onAccountChanged(null);
            assertNotNull(NearbyLink.current());
            assertNotSame(first,NearbyLink.current());
            assertFalse(NearbyLink.casting());
            assertTrue(ReflectionHelpers.<Boolean>getStaticField(NearbyLink.class,"requiresConnect"));
        }finally{
            NearbyLink.stop();
            ReflectionHelpers.setStaticField(NearbyLink.class,"requiresConnect",false);
            profiles.removeListener(ReflectionHelpers.getStaticField(NearbyLink.class,"tvProfile"));
            ReflectionHelpers.setStaticField(NearbyLink.class,"tvProfile",null);
            NearbyLink.wifiPrefs(app).edit().clear().apply();
        }
    }
}
