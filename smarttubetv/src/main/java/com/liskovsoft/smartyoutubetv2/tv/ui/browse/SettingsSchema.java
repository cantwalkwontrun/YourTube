package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.json.*;
import java.util.*;

/** JSON compatibility, validation and preview operate on detached data only. */
final class SettingsSchema {
    static final String[] PLAYBACK={"Keep playing · Compact bar","Pause on Home","Pause on clock or screensaver"};
    static final String[] GRIDS={"Automatic","Up to 2 across","Up to 3 across","Up to 4 across","Up to 5 across"};
    static final String MENU="Next,Last,Later,Save,Channel,Queue,Sponsor,Original,Options";
    private static final String PREVIOUS_MENU="Next,Last,Save,Later,Channel,Queue,Sponsor,Original,Options";
    // Only an intentional return to the old default needs a new format.
    static int menuVersion(String order){return PREVIOUS_MENU.equals(order)?4:3;}
    private static final String[] BOOL={"watched","fresh","shorts","live","upcoming","search","subscriptions","voice","markers"};
    private static final String[] DISPLAY={"layout","panel","tile","text","margin"};
    private static final int[] MAX={3,2,2,3,4};
    private static final int[] FALLBACK={0,0,1,1,0};

    static String menu(JSONObject value) {
        String order=value.optString("menu",MENU);
        if (!validMenu(order)) return MENU;
        if (!value.has("menuVersion")) {
            for (String id:new String[]{"Sponsor","Original"}) {
                if (!Arrays.asList(order.split(",")).contains(id)) order+=","+id;
            }
        }
        if(value.optInt("menuVersion",0)<3 && Arrays.asList(order.split(",")).contains("Later")
                && !Arrays.asList(order.split(",")).contains("Save"))
            order=order.replace("Later","Later,Save");
        // Upgrade only the former default. Custom shortcut order belongs to the user.
        return value.optInt("menuVersion",0)<4 && order.equals(PREVIOUS_MENU) ? MENU : order;
    }

    static boolean validMenu(String order) {
        Set<String> available=new HashSet<>(Arrays.asList(MENU.split(",")));
        for (String item:order.split(",",-1)) if (!available.remove(item)) return false;
        return true;
    }

    private static void require(boolean condition) throws JSONException {
        if (!condition) throw new JSONException("Invalid YourTube settings");
    }
    private static int integer(JSONObject value,String key,int min,int max) throws JSONException {
        require(value.get(key) instanceof Integer);
        int i=value.getInt(key);
        require(i>=min && i<=max);
        return i;
    }
    static JSONObject normalise(JSONObject input) throws JSONException {
        JSONObject value=new JSONObject(input.toString());
        Set<String> known=new HashSet<>(Arrays.asList("menu","menuVersion","hours","knob","preview","min","max",
                "percent","timeout","timeoutSeconds","mini","channels"));
        // Older profiles used inclusive bounds and default accessibility preferences.
        for (String key:new String[]{"pinSidebar","reduceMotion","highContrast","strictMinDuration","strictMaxDuration","hideUndated"}) {
            known.add(key);
            if (!value.has(key)) value.put(key,false);
            else require(value.get(key) instanceof Boolean);
        }
        for (HomeFilters.Rule rule:HomeFilters.Rule.values()) {
            known.add(rule.key);
            if (!value.has(rule.key)) value.put(rule.key,false);
            else require(value.get(rule.key) instanceof Boolean);
        }
        for (String key:new String[]{"films","views"}) {
            known.add(key);
            if (!value.has(key)) value.put(key,0);
            integer(value,key,0,("films".equals(key)?HomeFilters.FILMS:HomeFilters.VIEWS).length-1);
        }
        known.add("showDate");
        if (!value.has("showDate")) value.put("showDate",true);
        require(value.get("showDate") instanceof Boolean);
        known.add("homePlayback");
        if (!value.has("homePlayback")) value.put("homePlayback",0);
        integer(value,"homePlayback",0,PLAYBACK.length-1);
        known.add("gridSize");
        if (!value.has("gridSize")) value.put("gridSize",0);
        integer(value,"gridSize",0,GRIDS.length-1);
        Collections.addAll(known,BOOL);
        Collections.addAll(known,DISPLAY);
        for(Iterator<String> it=value.keys();it.hasNext();) require(known.contains(it.next()));
        for (String key:BOOL) require(value.get(key) instanceof Boolean);
        // Keep old backup keys readable without allowing imports to extend Home filters.
        value.put("search",false).put("subscriptions",false);
        int min=integer(value,"min",0,240);
        int max=integer(value,"max",0,240);
        require(max==0 || min<max || (min==max && !value.getBoolean("strictMinDuration")
                && !value.getBoolean("strictMaxDuration")));
        integer(value,"hours",0,8760);
        // Keep v1 backups readable without restoring retired Home filters.
        value.put("hours",0).put("min",0).put("max",0);
        value.remove("strictMinDuration");
        value.remove("strictMaxDuration");
        value.remove("hideUndated");
        integer(value,"knob",0,2);
        integer(value,"preview",0,3);
        integer(value,"percent",1,100);
        require(value.get("menu") instanceof String && validMenu(value.getString("menu")));
        require(value.has("menuVersion")==value.has("timeoutSeconds"));
        require(value.has("mini")!=value.has("timeoutSeconds"));
        if (value.has("menuVersion")) integer(value,"menuVersion",2,4);
        String order=menu(value);
        value.put("menu",order).put("menuVersion",menuVersion(order));

        // v1 predates display preferences. Only complete v1 or complete player schemas are valid.
        boolean display=value.has("timeout") || value.has("timeoutSeconds");
        require(!value.has("timeout") || !value.has("timeoutSeconds"));
        for (int i=0;i<DISPLAY.length;i++) {
            if (display) integer(value,DISPLAY[i],0,MAX[i]);
            else {require(!value.has(DISPLAY[i]));value.put(DISPLAY[i],FALLBACK[i]);}
        }
        if (value.has("timeoutSeconds")) integer(value,"timeoutSeconds",0,15);
        else value.put("timeoutSeconds",display?integer(value,"timeout",0,8)+2:5);
        value.remove("timeout");
        if (value.has("mini")) {
            require(value.get("mini") instanceof Boolean);
            if (!value.getBoolean("mini")) value.put("panel",2);
            value.remove("mini");
        }

        JSONObject channels=value.getJSONObject("channels");
        validateChannels(channels);
        return value;
    }

    static void validateChannels(JSONObject channels) throws JSONException {
        for (Iterator<String> it=channels.keys();it.hasNext();) {
            String key=it.next();
            require(!key.trim().isEmpty() && key.length()<=320);
            JSONObject rule=channels.getJSONObject(key);
            require(rule.get("name") instanceof String && rule.getString("name").length()<=256);
            int age=integer(rule,"age",-1,8760000);
            if (rule.has("enabled")) require(rule.get("enabled") instanceof Boolean);
            if (rule.has("blockedAge")) { require(age==-1);integer(rule,"blockedAge",1,8760000); }
            if (rule.has("sourceUnit")) {
                int hours=age==-1?rule.optInt("blockedAge",0):age;
                require(SuiteFiles.unitCount(hours,rule.getString("sourceUnit"))>0);
            }
            for (Iterator<String> keys=rule.keys();keys.hasNext();)
                require(Arrays.asList("name","age","enabled","blockedAge","sourceUnit").contains(keys.next()));
        }
    }

    private static String label(String key) {
        for (HomeFilters.Rule rule:HomeFilters.Rule.values()) if (rule.key.equals(key)) return rule.title;
        switch(key) {
            case "films":return "Films to show";
            case "views":return "Minimum views";
            case "layout":return "Interface size";
            case "panel":return "Casting panel";
            case "tile":return "Queue thumbnails";
            case "text":return "Text size";
            case "margin":return "Screen margins";
            case "knob":return "Playhead marker";
            case "timeoutSeconds":return "Controls timeout (s)";
            case "percent":return "Count as watched (%)";
            case "fresh":return "Count any progress";
            case "watched":return "Hide watched videos";
            case "shorts":return "Hide Shorts";
            case "live":return "Hide live streams";
            case "upcoming":return "Hide upcoming streams";
            case "markers":return "Watch progress";
            case "showDate":return "Show date under clock";
            case "homePlayback":return "Playback on Home";
            case "gridSize":return "Grid size";
            case "pinSidebar":return "Auto-hide sidebar";
            case "reduceMotion":return "Reduce motion";
            case "highContrast":return "High contrast";
            case "menu":return "Hold OK menu";
            default:return Character.toUpperCase(key.charAt(0))+key.substring(1);
        }
    }
    private static String display(String key,Object raw) {
        if ("pinSidebar".equals(key) && raw instanceof Boolean) return (Boolean)raw?"Off":"On";
        if (raw instanceof Boolean) return (Boolean)raw?"On":"Off";
        if (!(raw instanceof Integer)) return String.valueOf(raw);
        int i=(Integer)raw;
        switch (key) {
            case "homePlayback":return PLAYBACK[i];
            case "gridSize":return GRIDS[i];
            case "films":return HomeFilters.FILMS[i];
            case "views":return HomeFilters.VIEWS[i];
            case "layout":return new String[]{"Automatic","Compact","Standard","Large"}[i];
            case "panel":return new String[]{"Compact bar","Sidebar","Hidden"}[i];
            case "tile":return new String[]{"Small","Medium","Large"}[i];
            case "text":return new String[]{"85%","100%","115%","130%"}[i];
            case "margin":return new String[]{"None","Small","Medium","Wide","Extra wide"}[i];
            case "knob":return new String[]{"White dot","Red ring","Large ring"}[i];
            case "timeoutSeconds":return i==0?"Never":String.valueOf(i);
            default:return String.valueOf(i);
        }
    }
    private static String describe(String id,JSONObject rule) {
        if (rule==null) return "No rule";
        int age=rule.optInt("age");
        if (id.startsWith("name:") && age>0)
            return JSONObject.quote(rule.optString("name"))+" · inactive · "+age+" h · Needs channel ID. Hold OK on a Home video to add the rule again."+
                    (rule.optBoolean("enabled",true)?"":" (disabled)");
        return JSONObject.quote(rule.optString("name"))+" · "+(rule.optBoolean("enabled",true)?"enabled · ":"disabled · ")+
                (age==-1?"blocked ("+rule.optInt("blockedAge",24)+" h)":age==0?"any age":age+" h")+(rule.has("sourceUnit")?" · "+rule.optString("sourceUnit"):"");
    }
    interface Translation { String text(String key,String fallback); }
    static String diff(JSONObject before,JSONObject after) throws JSONException {
        return diff(before,after,(key,value)->value);
    }
    static String diff(JSONObject before,JSONObject after,Translation translation) throws JSONException {
        StringBuilder result=new StringBuilder();
        for (Iterator<String> keys=after.keys();keys.hasNext();) {
            String key=keys.next();
            if (key.equals("channels") || key.equals("menuVersion")) continue;
            Object from=before.opt(key),to=after.get(key);
            if (!to.equals(from)) result.append(translation.text(key,label(key))).append("   ").append(translation.text(key,display(key,from)))
                .append(" → ").append(translation.text(key,display(key,to))).append('\n');
        }
        Set<String> all=new TreeSet<>();
        JSONObject a=before.getJSONObject("channels"), b=after.getJSONObject("channels");
        for (Iterator<String> i=a.keys();i.hasNext();) all.add(i.next());
        for (Iterator<String> i=b.keys();i.hasNext();) all.add(i.next());
        for (String id:all) {
            String from=describe(id,a.optJSONObject(id)),to=describe(id,b.optJSONObject(id));
            if (!from.equals(to)) result.append(from).append(" → ").append(to).append('\n');
        }
        return result.toString();
    }
}
