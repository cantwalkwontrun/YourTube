package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SyncPreferencesTest {
    private JSONObject snapshot()throws Exception {
        JSONObject data=new JSONObject();
        for(String key:new String[]{"watched","shorts","fresh","upcoming","live","voice","markers","subscriptions","search"})
            data.put(key,true);
        return SettingsSchema.normalise(data.put("min",0).put("max",0).put("hours",0).put("knob",1)
                .put("preview",3).put("menu","Options").put("mini",true).put("percent",90)
                .put("channels",new JSONObject().put("123",new JSONObject().put("age",-1).put("name","Blocked"))));
    }

    @Test public void categoriesStaySeparateAndChannelDeletionSurvives()throws Exception {
        JSONObject settings=snapshot();
        JSONObject incoming=new JSONObject().put("channels",new JSONObject()).put("layout",2).put("voice",false);
        JSONObject filters=SyncPreferences.feed("filters",settings,incoming);
        assertEquals(0,filters.getJSONObject("channels").length());
        assertEquals(0,settings.getInt("layout"));
        assertTrue(settings.getBoolean("voice"));
        assertFalse(filters.has("voice"));
        assertTrue(filters.has("mixes"));
        JSONObject appearance=SyncPreferences.feed("appearance",settings,null);
        assertFalse(appearance.has("layout"));
        assertTrue(appearance.has("menu"));
        assertTrue(SyncPreferences.feed("device",settings,null).has("layout"));
        assertTrue(SyncPreferences.feed("playback",settings,null).has("timeoutSeconds"));
    }

    @Test public void noArbitraryKeysOrValueCoercion()throws Exception {
        JSONObject local=new JSONObject().put("mode",2).put("speed",1.5).put("liveChat",true);
        SyncPreferences.overlay(local,new JSONObject().put("speed",1).put("pin","secret").put("token","secret"));
        assertFalse(local.toString().contains("secret"));
        assertTrue(local.getBoolean("liveChat"));
        for(Object bad:new Object[]{"1",1.5,JSONObject.NULL,true,4294967296L}){
            try { SyncPreferences.overlay(local,new JSONObject().put("mode",bad));fail(); }
            catch(JSONException expected){}
        }
    }

    @Test public void phoneTabsSurviveTvAndRejectInvalidIds()throws Exception {
        JSONObject local=new JSONObject();
        JSONObject phone=new JSONObject().put("tabs","0,1,2,3,7").put("compact",true).put("markerImage","private");
        SyncPreferences.includePhone("appearance",local,phone);
        SyncPreferences.overlay(local,phone);
        SyncPreferences.validate("appearance",local);
        assertFalse(local.has("markerImage"));
        assertTrue(local.getBoolean("compact"));
        assertEquals("0,1,2,3,7",local.getString("tabs"));
        for(String bad:new String[]{"0,1,1","7,","0,8",""}){
            try { SyncPreferences.validate("appearance",local.put("tabs",bad));fail(); }
            catch(JSONException expected){}
        }
    }

    @Test public void rejectsOutOfBoundsAndLegacySeparators()throws Exception {
        JSONObject blocked=new JSONObject().put("id","").put("name","Example");
        JSONObject filters=new JSONObject().put("blocked",new JSONArray().put(blocked));
        SyncPreferences.validate("filters",filters);
        blocked.put("name","Example%AR%another");
        try { SyncPreferences.validate("filters",filters);fail(); }catch(JSONException expected){}
        try { SyncPreferences.feed("filters",snapshot(),new JSONObject().put("percent",101));fail(); }
        catch(JSONException expected){}
        try { SyncPreferences.validate("device",new JSONObject().put("ok",0).put("buffer",4));fail(); }
        catch(JSONException expected){}
    }
}
