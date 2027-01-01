package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import java.util.*;
import org.json.*;

/** Merges initial filters and applies explicit channel deletions on later syncs. */
final class FilterExchange {
    private static final Set<String> KEYS=new LinkedHashSet<>(Arrays.asList(
            "watched","fresh","shorts","live","upcoming","percent","films","views","channels"));
    static { for(HomeFilters.Rule rule:HomeFilters.Rule.values()) KEYS.add(rule.key); }

    static JSONObject select(JSONObject data) throws JSONException {
        JSONObject result=new JSONObject();
        for(String key:KEYS) result.put(key,data.get(key));
        return result;
    }

    // An absent channel on first contact is not a deletion. Keep both sets
    // and prefer the phone's saved choices where the same key exists.
    static JSONObject initial(JSONObject tv,JSONObject phone,JSONObject saved) throws JSONException {
        JSONObject result=select(new JSONObject(tv.toString()));
        for(String key:KEYS) {
            if("channels".equals(key)){
                JSONObject local=phone.getJSONObject(key);
                JSONObject combined=result.getJSONObject(key);
                for(Iterator<String> ids=local.keys();ids.hasNext();){
                    String id=ids.next();
                    combined.put(id,local.getJSONObject(id));
                }
            } else if(saved.has(key)) result.put(key,phone.get(key));
        }
        return result;
    }

    // Channel removals use explicit nulls. Unrelated edits made offline survive reconnect.
    static JSONObject diff(JSONObject from,JSONObject to) throws JSONException {
        JSONObject patch=new JSONObject();
        for(String key:KEYS) {
            if ("channels".equals(key)) {
                JSONObject old=from.getJSONObject(key), now=to.getJSONObject(key), edits=new JSONObject();
                Iterator<String> ids=old.keys();
                while(ids.hasNext()) {
                    String id=ids.next();
                    if(!now.has(id)) edits.put(id,JSONObject.NULL);
                }
                ids=now.keys();
                while(ids.hasNext()) {
                    String id=ids.next();
                    if(!now.getJSONObject(id).toString().equals(String.valueOf(old.opt(id)))) edits.put(id,now.get(id));
                }
                if(edits.length()>0) patch.put(key,edits);
            } else if(!to.get(key).equals(from.get(key))) patch.put(key,to.get(key));
        }
        return patch;
    }

    static void apply(JSONObject target,JSONObject changes) throws JSONException {
        for(String key:KEYS) if(changes.has(key)) {
            if(!"channels".equals(key)) target.put(key,changes.get(key));
            else {
                JSONObject map=target.getJSONObject(key), edits=changes.getJSONObject(key);
                Iterator<String> ids=edits.keys();
                while(ids.hasNext()) {
                    String id=ids.next();
                    if(edits.isNull(id)) map.remove(id);
                    else map.put(id,edits.getJSONObject(id));
                }
            }
        }
        // Respect an explicit disable. A fresh-only delta implies its parent switch.
        if(changes.has("watched") && !changes.getBoolean("watched")) target.put("fresh",false);
        else if(changes.optBoolean("fresh",false)) target.put("watched",true);
    }

    static JSONObject read(Context ctx) throws JSONException {
        return select(new FeedOptions(ctx).snapshot());
    }

    static boolean merge(Context ctx,JSONObject patch) throws JSONException {
        if(patch.length()==0) return false;
        FeedOptions options=new FeedOptions(ctx);
        JSONObject complete=options.snapshot();
        String before=complete.toString();
        apply(complete,patch);
        if(before.equals(complete.toString())) return false;
        SettingsSchema.normalise(complete);
        String previous=options.prefs.getProfileData(FeedOptions.KEY);
        JSONObject stored=previous==null ? new JSONObject() : new JSONObject(previous);
        for(String key:KEYS) if(patch.has(key)) stored.put(key,complete.get(key));
        if(patch.has("watched") || patch.has("fresh"))
            stored.put("watched",complete.get("watched")).put("fresh",complete.get("fresh"));
        if(!options.prefs.setProfileData(FeedOptions.KEY,stored.toString())) throw new JSONException("Save failed");
        return true;
    }
}
