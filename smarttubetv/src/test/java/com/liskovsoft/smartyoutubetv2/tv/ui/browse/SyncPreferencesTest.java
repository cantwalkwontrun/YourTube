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

    @Test public void freshTvBackupRetainsOnlyMissingPhoneFields()throws Exception {
        JSONObject settings=new JSONObject()
                .put("appearance",new JSONObject().put("tabs","7,0").put("compact",true)
                        .put("menu","Options").put("unknown","private"))
                .put("device",new JSONObject().put("jump","30").put("noTap",true).put("buffer",1))
                .put("filters",new JSONObject().put("channels",new JSONObject().put("old",true)))
                .put("playback",new JSONObject().put("speed",1.5));
        JSONObject tv=new JSONObject()
                .put("appearance",new JSONObject().put("menu","Home"))
                .put("device",new JSONObject().put("ok",0).put("buffer",2))
                .put("filters",new JSONObject().put("channels",new JSONObject()));
        SyncPreferences.mergeBackup(settings,tv);
        JSONObject appearance=settings.getJSONObject("appearance"),device=settings.getJSONObject("device");
        assertEquals("7,0",appearance.getString("tabs"));
        assertTrue(appearance.getBoolean("compact"));
        assertEquals("Home",appearance.getString("menu"));
        assertFalse(appearance.has("unknown"));
        assertEquals("30",device.getString("jump"));
        assertTrue(device.getBoolean("noTap"));
        assertEquals(2,device.getInt("buffer"));
        assertEquals(0,settings.getJSONObject("filters").getJSONObject("channels").length());
        assertEquals(1.5,settings.getJSONObject("playback").getDouble("speed"),0);
    }

    @Test public void explicitPhoneResetsOverrideBackupWithoutClearingAbsentFields()throws Exception {
        JSONObject settings=new JSONObject()
                .put("appearance",new JSONObject().put("tabs","7,0").put("compact",true).put("large",true))
                .put("device",new JSONObject().put("jump","30").put("noTap",true));
        JSONObject reset=new JSONObject()
                .put("appearance",new JSONObject().put("tabs","0,1,2,3,7").put("compact",false))
                .put("device",new JSONObject().put("ok",0).put("buffer",1).put("jump","10").put("noTap",false));
        SyncPreferences.mergeBackup(settings,reset);
        JSONObject appearance=settings.getJSONObject("appearance"),device=settings.getJSONObject("device");
        assertEquals("0,1,2,3,7",appearance.getString("tabs"));
        assertFalse(appearance.getBoolean("compact"));
        assertTrue(appearance.getBoolean("large"));
        assertEquals("10",device.getString("jump"));
        assertFalse(device.getBoolean("noTap"));
    }

    @Test public void retainedPhoneFieldsMustMatchSchema()throws Exception {
        for(JSONObject bad:new JSONObject[]{new JSONObject().put("tabs","0,0"),new JSONObject().put("compact","true")}){
            try{
                SyncPreferences.mergeBackup(new JSONObject().put("appearance",bad),
                        new JSONObject().put("appearance",new JSONObject()));
                fail();
            }catch(JSONException expected){}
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
