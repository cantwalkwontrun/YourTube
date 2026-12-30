package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;
import org.json.JSONException;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** A two-sided checkpoint per category. No timestamp ordering between devices. */
final class SyncPlan {
    static final String[] KEYS={"sponsor","playback","filters","appearance","progress","queue","device"};
    static final String[] LABELS={"SponsorBlock and DeArrow","Playback preferences","Home filters and blocked channels",
            "Appearance and navigation","Watch progress","Upcoming queue","Device preferences"};
    enum Mode {CHECK, BACKUP, RESTORE, ENABLE, AUTO}
    final JSONObject cloud;
    final Map<String,JSONObject> imports=new LinkedHashMap<>();
    final Map<String,String> revisions=new LinkedHashMap<>();
    boolean write;

    static JSONObject decode(byte[] bytes,String owner) throws JSONException {
        if(bytes==null)return new JSONObject().put("format",1).put("profile",owner).put("settings",new JSONObject());
        if(bytes.length>4194304)throw new JSONException("Oversized backup");
        JSONObject json=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        if(json.getInt("format")!=1 || !owner.equals(json.getString("profile")) ||
                json.getLong("updated")<=0 || json.getJSONObject("settings").length()==0)
            throw new JSONException("Incompatible backup");
        return json;
    }

    static String fingerprint(JSONObject data){
        return data==null?"":Account.profileHash(data.toString());
    }

    // The active player intentionally defers local updates. Its stale position must
    // never displace a newer remote one while we publish other changes.
    static JSONObject progress(JSONObject remote,JSONObject local)throws JSONException{
        Map<String,JSONObject> rows=new LinkedHashMap<>();
        for(JSONObject source:new JSONObject[]{remote,local}){
            org.json.JSONArray data=source.getJSONArray("progress");
            for(int i=0;i<data.length();i++){
                JSONObject row=data.getJSONObject(i);
                String id=row.getString("id");
                JSONObject old=rows.get(id);
                if(old==null || old.getLong("updatedAtMs")<row.getLong("updatedAtMs"))rows.put(id,row);
                else if(fillsMissingMeasurement(old,row)){
                    // Keep the peer's title and the original snapshot used for the conflict check.
                    rows.put(id,new JSONObject(old.toString()).put("measuredPositionMs",row.getLong("measuredPositionMs")));
                }
            }
        }
        java.util.List<JSONObject> sorted=new java.util.ArrayList<>(rows.values());
        java.util.Collections.sort(sorted,(a,b)->Long.compare(b.optLong("updatedAtMs"),a.optLong("updatedAtMs")));
        return new JSONObject().put("progress",new org.json.JSONArray(sorted.subList(0,Math.min(300,sorted.size()))));
    }

    private static boolean fillsMissingMeasurement(JSONObject old,JSONObject row)throws JSONException{
        if(old.has("measuredPositionMs") || !row.has("measuredPositionMs"))return false;
        long revision=row.getLong("updatedAtMs");
        if(revision<=0 || revision!=old.getLong("updatedAtMs"))return false;
        long position=row.getLong("positionMs"),duration=row.getLong("durationMs");
        return position==old.getLong("positionMs") && duration==old.getLong("durationMs")
                && State.isCompletionMeasurement(position,duration,row.getLong("measuredPositionMs"));
    }

    static final class Conflict extends Exception {}
    SyncPlan(Mode mode,JSONObject remote,Map<String,JSONObject> local,Map<String,String> base,String device,long now)
            throws JSONException,Conflict {
        cloud=new JSONObject(remote.toString());
        JSONObject sections=cloud.getJSONObject("settings");
        for(Map.Entry<String,JSONObject> entry:local.entrySet()){
            String key=entry.getKey();
            JSONObject here=entry.getValue();
            if(here==null)continue;
            JSONObject there=sections.has(key)?sections.getJSONObject(key):null;
            String mine=fingerprint(here), theirs=fingerprint(there);
            String checkpoint=base.get(key);
            boolean different=!mine.equals(theirs);
            boolean pull=mode==Mode.RESTORE || mode==Mode.ENABLE;
            boolean push=mode==Mode.BACKUP;
            if(mode==Mode.AUTO && different && here instanceof SyncPlayback.EmptySession && there!=null){
                pull=true;
            }else if(mode==Mode.AUTO && different){
                boolean localChange=checkpoint==null || !checkpoint.startsWith(mine+"/");
                boolean remoteChange=checkpoint==null || !checkpoint.endsWith("/"+theirs);
                if(localChange && remoteChange && there!=null && !"progress".equals(key))throw new Conflict();
                pull=remoteChange || "progress".equals(key);
                push=localChange && !remoteChange && !"progress".equals(key);
            }
            if(pull && there!=null && different)imports.put(key,there);
            if((mode==Mode.ENABLE || mode==Mode.AUTO) && there==null)push=true;
            if(push && different){
                sections.put(key,here);
                write=true;
                theirs=mine;
            }
            if(!theirs.isEmpty())revisions.put(key,theirs);
        }
        if(write)cloud.put("updated",now).put("device",device);
    }
}
