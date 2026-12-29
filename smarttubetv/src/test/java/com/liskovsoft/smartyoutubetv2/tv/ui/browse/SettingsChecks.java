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
    private static boolean shows(HomeFilters home,String label,boolean movie) {
        return home.accepts(label,"12:00",null,"Creator","4 days ago",null,false,movie,false);
    }
    private static void checkHomeFilters() throws JSONException {
        HomeFilters h=new HomeFilters();
        String[] labels={"Mix","Members only","Buy or rent","Featured","Podcast","Playlist","Streamed 3 days ago","Collaboration","Auto-dubbed","Made with AI"};
        int index=0;
        for (HomeFilters.Rule r:HomeFilters.Rule.values()) {
            String label=labels[index++];
            assert shows(h,label,false);
            h.set(r,true);
            assert !shows(h,label,false):r;
            assert shows(h,"1080p",false);
            HomeFilters restored=new HomeFilters();
            restored.read(SettingsSchema.normalise(h.write(sample())));
            assert !shows(restored,label,false);
            h.set(r,false);
        }
        h.set(HomeFilters.Rule.PAID,true);
        assert shows(h,"Paid promotion",false);
        assert shows(h,"Members only",false);
        assert shows(h,"Rent",true);
        h.films=1;
        assert !shows(h,"Rent or buy",true);
        assert shows(h,"Free with ads",true);
        assert shows(h,"",true);
        h.films=2;
        assert shows(h,"Buy",true);
        assert !shows(h,"Free with ads",true);
        h.films=3;
        assert !shows(h,"",true);
        h.views=3;
        assert shows(h,"1K views",false);
        assert !shows(h,"999 views",false);
        assert shows(h,"Unknown views",false);
        // TV tiles can join a count and upload age on one line, with bidi formatting per item.
        for (String details : new String[]{"999 views 2 weeks ago","999 views",
                "\u200f\u202a999 views\u202c\u200f \u200f\u202a2 weeks ago\u202c\u200f"}) {
            assert !h.accepts(null,null,null,"Creator","Creator • "+details,null,false,false,false):details;
        }
        for (String details : new String[]{"1K views 2 weeks ago","Unknown views 2 weeks ago",
                "999 views and counting","999 watching now"}) {
            assert h.accepts(null,null,null,"Creator","Creator • "+details,null,false,false,false):details;
        }
        assert h.accepts(null,null,null,"999 views","999 views • 2 weeks ago",null,false,false,false);
        h.set(HomeFilters.Rule.FEATURED,true);
        assert !h.accepts(null,null,"Featured by YouTube",null,null,null,false,false,false);
        h.set(HomeFilters.Rule.MIXES,true);
        assert !h.accepts(null,null,null,null,null,"RD123",true,false,false);
        assert h.accepts(null,null,null,null,null,"PL123",true,false,false);
        reject(sample().put("members","true"));
        reject(sample().put("films",4));
        reject(sample().put("views",-1));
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
        assert SettingsSearch.matches("upload age","Channel rules","Upload age applies only to channels you choose on Home.");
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
        checkHomeFilters();
        JSONObject legacy=sample();
        JSONObject migrated=SettingsSchema.normalise(legacy);
        assert migrated.getBoolean("showDate");
        assert !SettingsSchema.normalise(sample().put("showDate",false)).getBoolean("showDate");
        reject(sample().put("showDate",1));
        assert migrated.getInt("homePlayback")==0;
        for(int mode=0;mode<=2;mode++) assert SettingsSchema.normalise(sample().put("homePlayback",mode)).getInt("homePlayback")==mode;
        reject(sample().put("homePlayback",3));
        reject(sample().put("homePlayback",-1));
        assert !migrated.getBoolean("pinSidebar");
        assert migrated.getInt("gridSize")==0;
        assert SettingsSchema.normalise(sample().put("gridSize",4)).getInt("gridSize")==4;
        reject(sample().put("gridSize",5));
        assert SettingsSchema.normalise(sample().put("pinSidebar",true)).getBoolean("pinSidebar");
        reject(sample().put("pinSidebar","true"));
        String pinPreview=SettingsSchema.diff(migrated,SettingsSchema.normalise(sample().put("pinSidebar",true).put("members",true)));
        assert pinPreview.contains("Auto-hide sidebar   On \u2192 Off");
        assert pinPreview.contains("Hide members-only videos");
        JSONObject bounds=SettingsSchema.normalise(sample().put("min",2).put("max",7).put("strictMaxDuration",true).put("hideUndated",true));
        assert bounds.getInt("min")==0 && bounds.getInt("max")==0 && bounds.getInt("hours")==0;
        assert !bounds.has("strictMaxDuration") && !bounds.has("hideUndated");
        assert SettingsSchema.diff(migrated,bounds).isEmpty();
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
        JSONObject oldRule=new JSONObject().put("name","Legacy").put("age",24);
        JSONObject oldRules=new JSONObject().put("name:Legacy",oldRule);
        String preview=SettingsSchema.diff(migrated,SettingsSchema.normalise(sample().put("channels",oldRules)));
        assert preview.contains("Needs channel ID") && preview.contains("inactive");
        oldRule.put("age",-1);
        String block=SettingsSchema.diff(migrated,SettingsSchema.normalise(sample().put("channels",oldRules)));
        assert block.contains("blocked") && !block.contains("inactive");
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
