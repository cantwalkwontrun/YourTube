package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BackupSettingsTest {
    @Test public void syncWhitelistsChannelOverridesAndRejectsInvalidActions()throws Exception {
        JSONObject item=new JSONObject().put("name","Example").put("userID","secret")
                .put("serverAddress","secret").put("sponsor",5).put("minimum",20000);
        JSONObject input=new JSONObject().put("id",item);
        JSONObject clean=BackupSettings.channels(input);
        assertFalse(clean.toString().contains("secret"));
        assertEquals(5,clean.getJSONObject("id").getInt("sponsor"));
        for(Object value:new Object[]{6,"0",4294967296L}){
            item.put("sponsor",value);
            try{BackupSettings.channels(input);fail();}catch(JSONException expected){}
        }
    }
    private JSONObject desktop()throws Exception{
        return new JSONObject().put("userID","secret").put("serverAddress","https://secret.example")
            .put("minDuration",2.5).put("categorySelections",new JSONArray()
                .put(new JSONObject().put("name","sponsor").put("option",2))
                .put(new JSONObject().put("name","poi_highlight").put("option",1)))
            .put("barTypes",new JSONObject().put("preview-sponsor",new JSONObject().put("color","#00d400")));
    }
    @Test public void desktopMappingDoesNotCopyPrivateFields()throws Exception{
        JSONObject out=BackupSettings.decode(desktop().toString());
        assertFalse(out.toString().contains("secret"));
        assertEquals(2500,out.getInt("min"));
        assertEquals(0,out.getJSONObject("actions").getJSONArray("sponsor").getInt(0));
        assertEquals(2,out.getJSONObject("display").getInt("highlight"));
        assertEquals(0xff00d400,out.getJSONObject("display").getInt("draft.sponsor"));
        assertFalse(out.getJSONObject("actions").getJSONArray("intro").getBoolean(1));
        assertFalse(out.has("rules"));
    }
    @Test public void rejectUnknownOrCorruptFiles()throws Exception{
        for(String input:new String[]{"{}",desktop().put("minDuration",-1).toString(),desktop().put("format","v2").toString(),
            desktop().toString()+" trailing",desktop().toString().replace("#00d400","bad")}){
            try{BackupSettings.decode(input);fail();}catch(JSONException expected){}
        }
    }
    @Test public void preserveNativeSettingsAndWhitelistProfiles()throws Exception{
        JSONObject src=desktop().put("format","yourtube-sponsor-v1").put("badges",true).put("once",false)
            .put("enabled",true).put("paid",false).put("rules",new JSONArray()).put("profiles",new JSONObject()
                .put("study",new JSONObject().put("min",2000).put("once",true).put("rules",new JSONArray()).put("token","secret")));
        JSONObject display=new JSONObject(),actions=new JSONObject();
        for(String key:com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions.KEYS)display.put(key,true);
        for(String key:SponsorDraft.CATEGORIES)actions.put(key,new JSONArray().put(4).put(false));
        JSONObject out=BackupSettings.decode(src.put("display",display).put("actions",actions).toString());
        assertTrue(out.getBoolean("enabled"));
        assertEquals(4,out.getJSONObject("actions").getJSONArray("sponsor").getInt(0));
        assertEquals(2000,out.getJSONObject("profiles").getJSONObject("study").getInt("min"));
        assertFalse(out.toString().contains("secret"));
    }
}
