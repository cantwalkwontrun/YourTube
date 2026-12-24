package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AccountsData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

final class DeviceSync {
    static final Handler MAIN=new Handler(Looper.getMainLooper());
    static final Executor WORK=Executors.newSingleThreadExecutor();
    final Context context;
    final String owner;
    final SharedPreferences prefs;
    private final String scope;

    DeviceSync(Context c){
        context=c.getApplicationContext();
        owner=profile();
        scope=AppPrefs.instance(context).activeScope();
        prefs=context.getSharedPreferences("portable_sync_"+owner,Context.MODE_PRIVATE);
    }
    private static String profile(){
        String key=AppPrefs.accountKey(MediaServiceManager.instance().getSelectedAccount());
        return key==null?"guest":key;
    }
    boolean valid(){
        return owner.equals(profile()) && scope.equals(AppPrefs.instance(context).activeScope())
            && AccountsData.instance(context).isPasswordAccepted()
            && !GeneralData.instance(context).isChildModeEnabled()
            && GeneralData.instance(context).getSettingsPassword()==null;
    }
    void guard(){
        if(!valid())throw new IllegalStateException("Profile unavailable");
    }
    boolean selected(int i){return prefs.getBoolean(SyncPlan.KEYS[i],i<5);}
    boolean automatic(){return prefs.getBoolean("auto",false);}
    static <T> T main(Callable<T> action)throws Exception{
        if(Looper.myLooper()==Looper.getMainLooper())return action.call();
        FutureTask<T> task=new FutureTask<>(action);
        MAIN.post(task);
        return task.get();
    }
    private boolean playback(String key){return "progress".equals(key)||"queue".equals(key);}
    JSONObject snapshot()throws Exception{
        return snapshot(false);
    }
    JSONObject snapshot(boolean receive)throws Exception{
        JSONObject out=snapshot(null,receive);
        if(out.length()==0)throw new IllegalStateException("No categories");
        return out;
    }
    // A fresh queue can receive items, but must never publish an implicit clear.
    private JSONObject snapshot(JSONArray categories,boolean receive)throws Exception{
        guard();
        Set<String> requested=new HashSet<>();
        if(categories!=null)for(int i=0;i<categories.length();i++)requested.add(categories.getString(i));
        JSONObject out=new JSONObject();
        for(int i=0;i<SyncPlan.KEYS.length;i++)if(selected(i)){
            String k=SyncPlan.KEYS[i];
            if(categories!=null&&!requested.contains(k))continue;
            JSONObject value=playback(k)?SyncPlayback.capture(context,k):SyncPreferences.capture(context,k);
            if(value!=null && (receive || !(value instanceof SyncPlayback.EmptySession)))out.put(k,value);
        }
        return out;
    }
    JSONObject incoming(JSONObject settings)throws Exception{
        return settings.length()==0?new JSONObject():snapshot(settings.names(),true);
    }
    private void apply(String key,JSONObject value)throws Exception{
        guard();
        if(playback(key))SyncPlayback.apply(context,key,value);
        else SyncPreferences.apply(context,key,value);
    }
    // Changes from storage and from paired devices share the same whitelist and rollback.
    JSONObject replace(JSONObject original,JSONObject patch)throws Exception{
        synchronized(AppPrefs.instance(context)){
            if(original.length()==0)throw new IllegalStateException("No matching categories");
            JSONObject before=incoming(original);
            if(!SyncPlan.fingerprint(before).equals(SyncPlan.fingerprint(original)))throw new SyncPlan.Conflict();
            List<String> applied=new ArrayList<>();
            Runnable undoQueue=before.has("queue") && patch.has("queue") ? Playlist.instance().captureTailRollback() : null;
            try{
                for(String key:SyncPlan.KEYS)if(before.has(key)&&patch.has(key)&&!"progress".equals(key)){
                    applied.add(key);
                    apply(key,patch.getJSONObject(key));
                }
                if(before.has("progress")&&patch.has("progress"))apply("progress",patch.getJSONObject("progress"));
                return incoming(original);
            }catch(Exception failure){
                Collections.reverse(applied);
                for(String key:applied)try{
                    if("queue".equals(key) && undoQueue!=null)undoQueue.run();
                    else apply(key,before.getJSONObject(key));
                }catch(Exception ignored){}
                throw failure;
            }
        }
    }
    static byte[] encode(JSONObject json){
        byte[] bytes=json.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>4194304)throw new IllegalArgumentException("File too large");
        return bytes;
    }
    static JSONObject parse(byte[] bytes)throws Exception{
        if(bytes==null || bytes.length>4194304)throw new IllegalArgumentException();
        return new JSONObject(new String(bytes,StandardCharsets.UTF_8));
    }
    void backup(boolean scheduled)throws Exception{
        BackupDestination dst=new BackupDestination(context,owner);
        byte[] previous=dst.read();
        JSONObject file=SyncPlan.decode(previous,owner);
        JSONObject local=main(this::snapshot);
        JSONObject settings=file.getJSONObject("settings");
        for(String key:SyncPlan.KEYS)if(local.has(key))settings.put(key,local.get(key));
        file.put("device",Build.MODEL).put("updated",System.currentTimeMillis());
        main(()->{guard();return null;});
        if(scheduled&&prefs.getInt("days",0)==0)return;
        dst.write(encode(file));
        prefs.edit().putLong("lastBackup",System.currentTimeMillis()).remove("backupError").apply();
    }
    JSONObject load()throws Exception{
        BackupDestination dst=new BackupDestination(context,owner);
        byte[] bytes=dst.read();
        if(bytes==null)return null;
        return SyncPlan.decode(bytes,owner);
    }
    static JSONObject revisions(JSONObject values)throws Exception{
        JSONObject hashes=new JSONObject();
        for(String key:SyncPlan.KEYS)if(values.has(key))hashes.put(key,SyncPlan.fingerprint(values.getJSONObject(key)));
        return hashes;
    }
    static String checkpoint(String peer){return "revision_"+peer;}
    void checkpoint(String peer,JSONObject here,JSONObject remoteHashes)throws Exception{
        guard();
        // Keep the last common baseline for temporarily unshared categories.
        JSONObject local=revisions(here),both=new JSONObject(prefs.getString(checkpoint(peer),"{}"));
        for(String key:SyncPlan.KEYS)if(local.has(key)&&remoteHashes.has(key))
            both.put(key,local.getString(key)+"/"+remoteHashes.getString(key));
        prefs.edit().putString(checkpoint(peer),both.toString()).apply();
    }
    JSONObject respond(String peer,JSONObject request)throws Exception{
        guard();
        if(!prefs.getBoolean("trusted_"+peer,false))throw new IllegalStateException();
        if(request.getBoolean("auto")&&!automatic())return new JSONObject().put("paused",true);
        // Earlier clients omit categories and compare the full selected snapshot.
        JSONArray categories=request.has("categories")?request.getJSONArray("categories"):null;
        JSONObject local=snapshot(categories,request.optBoolean("send",false));
        if(request.has("patch")){
            if(!SyncPlan.fingerprint(local).equals(request.getString("expected")))return new JSONObject().put("conflict",true);
            local=replace(local,request.getJSONObject("patch"));
            checkpoint(peer,local,request.getJSONObject("revision"));
            prefs.edit().putLong("lastSync",System.currentTimeMillis()).apply();
        }
        return new JSONObject().put("settings",local);
    }
    static JSONObject exchange(String peer,JSONObject request)throws Exception{
        JSONObject result=parse(NearbyPair.exchange(peer,encode(request)));
        if(result.has("conflict"))throw new SyncPlan.Conflict();
        if(result.has("paused"))throw new IllegalStateException();
        return result.getJSONObject("settings");
    }
    void sync(String peer,SyncPlan.Mode mode,boolean background)throws Exception{
        if(!prefs.getBoolean("trusted_"+peer,false))throw new IllegalStateException();
        boolean send=mode==SyncPlan.Mode.BACKUP;
        JSONObject offered=main(()->snapshot(!send));
        JSONObject request=new JSONObject().put("auto",background).put("send",send).put("categories",offered.names());
        JSONObject there=exchange(peer,request);
        JSONObject before=new JSONObject(prefs.getString(checkpoint(peer),"{}"));
        Map<String,JSONObject> local=new LinkedHashMap<>();
        Map<String,String> base=new LinkedHashMap<>();
        JSONObject here=new JSONObject();
        for(String key:SyncPlan.KEYS)if(offered.has(key)&&there.has(key)){
            here.put(key,offered.getJSONObject(key));
            local.put(key,here.getJSONObject(key));
            if(before.has(key))base.put(key,before.getString(key));
        }
        if(local.isEmpty())throw new IllegalStateException();
        SyncPlan plan=new SyncPlan(mode,new JSONObject().put("settings",there),local,base,Build.MODEL,System.currentTimeMillis());
        JSONObject patch=new JSONObject(),pull=new JSONObject();
        for(String key:local.keySet()){
            if(plan.imports.containsKey(key))pull.put(key,plan.imports.get(key));
            JSONObject proposed=plan.cloud.getJSONObject("settings").getJSONObject(key);
            if(!SyncPlan.fingerprint(proposed).equals(SyncPlan.fingerprint(there.getJSONObject(key))))patch.put(key,proposed);
        }
        if(local.containsKey("progress")&&mode!=SyncPlan.Mode.RESTORE){
            JSONObject merged=SyncPlan.progress(there.getJSONObject("progress"),local.get("progress"));
            if(!merged.toString().equals(there.getJSONObject("progress").toString()))patch.put("progress",merged);
        }
        JSONObject predicted=new JSONObject(here.toString());
        for(String key:local.keySet())if(pull.has(key))predicted.put(key,pull.get(key));
        main(()->{
            if(!incoming(here).toString().equals(here.toString()) || background&&!automatic() ||
                !prefs.getBoolean("trusted_"+peer,false))throw new SyncPlan.Conflict();
            return null;
        });
        JSONObject remote=exchange(peer,request.put("patch",patch).put("expected",SyncPlan.fingerprint(there))
                .put("revision",revisions(predicted)));
        main(()->{
            checkpoint(peer,replace(here,pull),revisions(remote));
            prefs.edit().putLong("lastSync",System.currentTimeMillis()).remove("syncError").apply();
            return null;
        });
    }
}
