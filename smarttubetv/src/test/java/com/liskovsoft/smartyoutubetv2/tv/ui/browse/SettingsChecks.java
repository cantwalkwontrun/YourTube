package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.json.*;

/** Android-free checks, run with assertions enabled and the extracted channel codec. */
public final class SettingsChecks {
    private static JSONObject sample() throws JSONException {
        JSONObject settings=new JSONObject();
        for (String key:new String[]{"watched","fresh","shorts","live","upcoming","search","subscriptions","voice","markers"})
            settings.put(key,true);
        return settings.put("hours",168).put("knob",1).put("preview",3).put("min",0).put("max",0)
                .put("percent",90).put("channels",new JSONObject()).put("mini",true).put("menu","Last,Next");
    }
    private static void reject(JSONObject input) {
        try { SettingsSchema.normalise(input); throw new AssertionError("Accepted invalid settings"); }
        catch (JSONException expected) {}
    }
    public static void main(String[] args) throws Exception {
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("export-check");
        java.io.File base=dir.resolve("channels.json").toFile();
        java.nio.file.Path backup=dir.resolve("channels.json.bak");
        try {
            assert !SuiteFiles.hasExistingExport(base);
            java.nio.file.Files.createFile(backup);
            assert SuiteFiles.hasExistingExport(base);
            java.nio.file.Files.delete(backup);
            java.nio.file.Files.createFile(base.toPath());
            assert SuiteFiles.hasExistingExport(base);
        } finally {
            java.nio.file.Files.deleteIfExists(backup);
            java.nio.file.Files.deleteIfExists(base.toPath());
            java.nio.file.Files.delete(dir);
        }
        assert SettingsSearch.matches("duration",SettingsSearch.durationTerms(true));
        assert SettingsSearch.matches("duration",SettingsSearch.durationTerms(false));
        assert SettingsSearch.matches("Under 7 min",SettingsSearch.durationTerms(false));
        assert SettingsSearch.matches("over 239 minutes",SettingsSearch.durationTerms(true));
        assert !SettingsSearch.matches("Under 7 min",SettingsSearch.durationTerms(true));
        assert SettingsSearch.matches("cast sidebar","Casting panel","Compact bar, Sidebar, Hidden");
        assert SettingsSearch.matches("130%", "Text size", "85%,100%,115%,130%");
        assert SettingsSearch.matches("D pad","Video player","D-pad controls");
        assert SettingsSearch.matches("dpad","Video player","D-pad controls");
        assert SettingsSearch.matches("autohide","Auto-hide the controls");
        assert SettingsSearch.matches("0.25x","Playback speed","0.25×");
        assert SettingsSearch.matches("０，２５Ｘ","Playback speed","0.25×");
        assert SettingsSearch.matches("٠٫٢٥×","Playback speed","0.25x");
        assert SettingsSearch.matches("dpad","D–pad buttons");
        assert SettingsSearch.matches("  ","Controls");
        assert !SettingsSearch.matches("???","Controls");
        assert !SettingsSearch.matches("Privacy","Controls timeout");
        JSONObject legacy=sample();
        JSONObject migrated=SettingsSchema.normalise(legacy);
        assert !migrated.getBoolean("strictMinDuration") && !migrated.getBoolean("strictMaxDuration");
        JSONObject bounds=SettingsSchema.normalise(sample().put("max",7).put("strictMaxDuration",true));
        assert SettingsSchema.normalise(bounds).getBoolean("strictMaxDuration");
        assert SettingsSchema.diff(migrated,bounds).contains("Strict maximum");
        assert SettingsSchema.normalise(sample().put("min",7).put("max",7)).getInt("max")==7;
        reject(sample().put("min",7).put("max",7).put("strictMinDuration",true));
        reject(sample().put("min",7).put("max",7).put("strictMaxDuration",true));
        reject(sample().put("strictMinDuration","true"));
        JSONObject timed=new JSONObject().put("name","Example").put("age",48).put("sourceUnit","years");
        JSONObject imported=sample().put("channels",new JSONObject().put("channel",timed));
        reject(imported);
        timed.put("sourceUnit","days");
        SettingsSchema.normalise(imported);
        timed.put("age",-1).put("blockedAge",24024);
        reject(imported);
        timed.put("blockedAge",24000);
        SettingsSchema.normalise(imported);
        assert !migrated.getBoolean("reduceMotion") && !migrated.getBoolean("highContrast");
        JSONObject accessible=SettingsSchema.normalise(sample().put("reduceMotion",true).put("highContrast",true));
        String newOptions=SettingsSchema.diff(migrated,accessible);
        assert newOptions.contains("Reduce motion") && newOptions.contains("High contrast");
        assert SettingsSchema.normalise(accessible).getBoolean("reduceMotion");
        reject(sample().put("reduceMotion",1));
        reject(sample().put("highContrast","true"));
        assert migrated.getString("menu").equals("Last,Next,Sponsor,Original");
        assert migrated.getInt("timeoutSeconds")==5 && !legacy.has("menuVersion");
        assert SettingsSchema.normalise(sample().put("mini",false)).getInt("panel")==2;
        JSONObject player=sample().put("layout",0).put("text",1).put("panel",1).put("tile",0).put("margin",1).put("timeout",8);
        assert SettingsSchema.normalise(player).getInt("timeoutSeconds")==10;
        JSONObject revised=SettingsSchema.normalise(migrated).put("timeoutSeconds",0).put("menu","Last");
        assert SettingsSchema.normalise(revised).getString("menu").equals("Last");
        String diff=SettingsSchema.diff(migrated,revised);
        assert diff.contains("Never") && diff.contains("Hold OK menu");
        assert SettingsSchema.diff(migrated,SettingsSchema.normalise(migrated)).isEmpty();
        reject(new JSONObject());
        reject(sample().put("preview",4));
        reject(sample().put("watched","false"));
        reject(sample().put("layout",0));
        reject(sample().put("min",120).put("max",60));
        reject(sample().put("unknown",42));
        reject(sample().put("menu","Last,Last"));
        reject(sample().put("menu","Next,"));
        reject(sample().put("menu","Unknown"));
        reject(sample().put("menuVersion",2));
        reject(sample().put("channels",new JSONObject().put("UC",new JSONObject())));
        reject(revised.put("timeoutSeconds",16));
        reject(revised.put("timeoutSeconds",-1));
        reject(player.put("margin",5));
        String id="UCabcdefghijklmnopqrstuv";
        JSONObject item=new JSONObject().put("name","Example").put("channelId",id).put("unit","weeks")
                .put("maxAge",4).put("blocked",true).put("enabled",false);
        JSONObject external=new JSONObject().put("format",SuiteFiles.FORMAT).put("version",1).put("language","en-GB")
                .put("channelFilters",new JSONArray().put(item));
        JSONObject rules=SuiteFiles.decode(external,new JSONObject());
        JSONObject rule=rules.getJSONObject(id);
        assert rule.getInt("age")==-1 && rule.getInt("blockedAge")==672 && !rule.getBoolean("enabled");
        JSONObject roundTrip=SuiteFiles.encode(rules).getJSONArray("channelFilters").getJSONObject(0);
        assert roundTrip.getInt("maxAge")==4 && roundTrip.getString("unit").equals("weeks");
        assert roundTrip.getBoolean("blocked") && !roundTrip.getBoolean("enabled");
        assert SettingsSchema.diff(migrated,SettingsSchema.normalise(sample().put("channels",rules))).contains("disabled");
        JSONObject previous=SettingsSchema.normalise(sample().put("channels",rules));
        JSONObject renamed=new JSONObject(previous.toString());
        renamed.getJSONObject("channels").getJSONObject(id).put("name","Example · disabled").put("enabled",true);
        assert !SettingsSchema.diff(previous,renamed).isEmpty();
        for (String invalid:new String[]{"two  spaces","<tag>","a\nb","a\u2028b",new String(new char[101]).replace('\0','x')}) {
            JSONObject local=new JSONObject(rules.toString());
            local.getJSONObject(id).put("name",invalid);
            try { SuiteFiles.encode(local); throw new AssertionError(); }
            catch (JSONException expected) {}
        }
        item.remove("blocked");
        try { SuiteFiles.decode(external,rules); throw new AssertionError(); }
        catch (JSONException expected) {}
        item.put("blocked",true).put("unknown",false);
        try { SuiteFiles.decode(external,rules); throw new AssertionError(); }
        catch (JSONException expected) {}
        item.remove("unknown");
        item.put("maxAge",2.5);
        try { SuiteFiles.decode(external,rules); throw new AssertionError(); }
        catch (JSONException expected) {}
        assert rule.getInt("blockedAge")==672;
        System.out.println("Settings search, restore validation, migration, change preview and blocked rules passed");
    }
}
