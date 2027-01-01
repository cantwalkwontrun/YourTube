package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.Build;
import android.text.format.DateUtils;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Coordinates backup and synchronization prompts for the active account. */
public final class SyncMenu {
    private static final String TITLE="Backup and sync";
    private static long welcomeUntil;
    private static String scanning;
    private static volatile java.lang.ref.WeakReference<Activity> resumed=new java.lang.ref.WeakReference<>(null);
    private static Dialog invitation;
    private static String invited;
    private final Activity host;
    private final DeviceSync s;

    private SyncMenu(Activity activity){
        host=activity;
        s=new DeviceSync(host);
    }
    static boolean pending(){return welcomeUntil>android.os.SystemClock.elapsedRealtime();}
    public static void signedIn(){welcomeUntil=android.os.SystemClock.elapsedRealtime()+120000;}
    private boolean alive(){return !host.isFinishing()&&!host.isDestroyed() && s.valid();}
    private YourTubeDialog.Builder dialog(String title){return BackupDestination.dialog(host,title);}
    private void info(String message){
        if(!host.isFinishing()&&!host.isDestroyed())dialog(TITLE).setMessage(message).setPositiveButton("OK",null).show();
    }
    private interface Task { Runnable work()throws Exception; }
    private void run(String message,Task action){
        YourTubeDialog wait=dialog(TITLE).setMessage(message).create();
        wait.setCancelable(false);
        wait.show();
        DeviceSync.WORK.execute(()->{
            Runnable callback;
            try{
                DeviceSync.main(()->{s.guard();return null;});
                callback=action.work();
            }catch(SyncPlan.Conflict changed){
                callback=()->info("Both copies changed. Check your settings, then choose Send or Receive to resolve differences.");
            }catch(Exception failure){
                android.util.Log.w("YourTubeSync",failure.getClass().getSimpleName());
                callback=()->info(message.contains("backup")?
                    "Check that the location is writable and the backup is for this profile. Try again.":
                    "Couldn’t connect. Keep YourTube open on both devices on the same network. Check the selected categories or pair again.");
            }
            Runnable done=callback;
            DeviceSync.MAIN.post(()->{
                if(wait.isShowing())wait.dismiss();
                if(alive())done.run();
            });
        });
    }

    static void pause(Activity a){
        if(resumed.get()==a){
            resumed.clear();
            invited=null;
            NearbyPair.stop();
            if(invitation!=null)invitation.dismiss();
            invitation=null;
        }
    }
    static void resume(Activity a){resumed=new java.lang.ref.WeakReference<>(a);}
    static void tick(BrowseActivity a){
        if(resumed.get()!=a||a.isFinishing()||a.isDestroyed())return;
        SyncMenu menu=new SyncMenu(a);
        DeviceSync sync=menu.s;
        if(!sync.valid()){NearbyPair.stop();return;}
        if(pending()&&a.hasWindowFocus()){
            welcomeUntil=0;
            menu.dialog("Transfer settings").setMessage("Bring your settings from another YourTube device or restore a backup. Your YouTube login stays on this device.")
                .setPositiveButton("Backup and sync",(d,i)->open(a)).setNegativeButton("Not now",null).show();
        }
        if(!sync.prefs.getBoolean("paired",false))return;
        DeviceSync.WORK.execute(()->{
            try{
                menu.start();
                if(!sync.automatic() || System.currentTimeMillis()-sync.prefs.getLong("lastSync",0)<60000)return;
                for(String peer:NearbyPair.peers()){
                    if(resumed.get()!=a||!sync.automatic())return;
                    try{sync.sync(peer,SyncPlan.Mode.AUTO,true);}
                    catch(SyncPlan.Conflict conflict){
                        sync.prefs.edit().putBoolean("auto",false).putString("syncError","Sync paused. Both devices changed. Choose Send or Receive.").apply();
                        return;
                    }catch(Exception offline){sync.prefs.edit().putString("syncError","Waiting for a paired device.").apply();}
                }
            }catch(Exception ignored){ /* Offline. The next foreground check retries. */ }
        });
    }
    private void start()throws Exception{
        if(resumed.get()!=host)throw new IllegalStateException();
        NearbyPair.start(host,s.owner,this::reply);
        if(resumed.get()!=host){NearbyPair.stop();throw new IllegalStateException();}
    }
    private void trust(String id,JSONObject local,JSONObject remote)throws Exception{
        s.checkpoint(id,local,remote);
        s.prefs.edit().putBoolean("trusted_"+id,true).putBoolean("paired",true).apply();
    }
    private byte[] reply(String id,boolean first,byte[] bytes)throws Exception{
        JSONObject request=DeviceSync.parse(bytes);
        if(!first)return DeviceSync.main(()->{
            if(resumed.get()!=host||!alive())return null;
            return DeviceSync.encode(s.respond(id,request));
        });
        BlockingQueue<Boolean> confirm=new ArrayBlockingQueue<>(1);
        DeviceSync.main(()->{
            if(resumed.get()!=host||!alive()||!id.equals(invited))throw new IllegalStateException();
            invited=null;
            if(invitation!=null)invitation.dismiss();
            invitation=null;
            String model=request.optString("device","device").replaceAll("[^a-zA-Z0-9 ._-]","").trim();
            YourTubeDialog prompt=dialog("Pair with "+model.substring(0,Math.min(48,model.length()))+"?")
                .setMessage("Check that "+id.substring(0,6)+" matches the other screen. This device can read and change the settings you both select while YourTube is open. Pairing alone keeps current settings.")
                .setNegativeButton("Cancel",(d,i)->confirm.offer(false))
                .setPositiveButton("Pair",(d,i)->confirm.offer(true)).create();
            prompt.setOnCancelListener(d->confirm.offer(false));
            prompt.show();
            DeviceSync.MAIN.postDelayed(()->{if(confirm.offer(false)&&prompt.isShowing())prompt.dismiss();},50000);
            return null;
        });
        if(!Boolean.TRUE.equals(confirm.poll(55,TimeUnit.SECONDS)))return null;
        return DeviceSync.main(()->{
            if(!alive()||resumed.get()!=host)return null;
            JSONObject local=s.snapshot(true);
            trust(id,local,request.getJSONObject("revision"));
            return DeviceSync.encode(DeviceSync.revisions(local));
        });
    }
    static void result(Activity a,int request,int result,Intent data){
        if(BackupDestination.onActivityResult(a,request,result,data))return;
        if(request!=PairScanner.REQUEST)return;
        String scope=scanning;
        scanning=null;
        if(result!=Activity.RESULT_OK||data==null)return;
        String token=data.getStringExtra(PairScanner.TOKEN);
        DeviceSync.MAIN.post(()->{
            SyncMenu m=new SyncMenu(a);
            if(!m.alive()||!m.s.owner.equals(scope)||resumed.get()!=a)return;
            try{m.pair(token,NearbyPair.peerId(token));}
            catch(Exception bad){m.info("Invalid pairing code. Display a new code and try again.");}
        });
    }
    private void pair(String token,String id){
        run("Confirm "+id.substring(0,6)+" on the other device…",()->{
            start();
            JSONObject here=DeviceSync.main(()->s.snapshot(true));
            JSONObject request=new JSONObject().put("device",Build.MODEL).put("revision",DeviceSync.revisions(here));
            JSONObject remote=DeviceSync.parse(NearbyPair.exchange(token,DeviceSync.encode(request)));
            DeviceSync.main(()->{trust(id,here,remote);return null;});
            return ()->peer(id);
        });
    }
    private void invite(){
        run("Preparing pairing code…",()->{
            start();
            String token=NearbyPair.invite(),id=NearbyPair.peerId(token);
            return ()->{
                invited=id;
                invitation=PairScanner.show(host,token,180000,()->{invited=null;NearbyPair.cancelInvite();});
            };
        });
    }

    static void open(Activity a){
        welcomeUntil=0;
        SyncMenu m=new SyncMenu(a);
        if(!m.alive()){m.info("Unlock the profile and disable Child mode or settings protection to use backup and sync.");return;}
        m.menu();
    }
    private String time(String key){
        long value=s.prefs.getLong(key,0);
        return value==0?"Never":System.currentTimeMillis()-value<60000?"Just now":DateUtils.getRelativeTimeSpanString(value,System.currentTimeMillis(),DateUtils.MINUTE_IN_MILLIS).toString();
    }
    private BackupDestination destination(){return new BackupDestination(host,s.owner);}
    private void menu(){
        if(!alive())return;
        String detail="Last sync   "+time("lastSync")+"     Last backup   "+time("lastBackup");
        if(s.prefs.contains("syncError"))detail+="\n"+s.prefs.getString("syncError","");
        if(s.prefs.getBoolean("backupError",false))detail+="\nScheduled backup failed. Check the location.";
        dialog(TITLE).setMessage(detail).setItems(new String[]{"Pair a device","Paired devices","Choose what to sync",
            "Automatic sync   ·   "+(s.automatic()?"On":"Off"),"Backups"},(d,i)->{
            if(!alive())return;
            switch(i){
                case 0:pairMenu();break;
                case 1:devices();break;
                case 2:categories(0);break;
                case 3:
                    if(s.automatic())automatic(false);
                    else dialog("Automatic sync").setMessage("Enable on both devices. YourTube checks for changes every five minutes while browsing on the same network. Conflicting edits pause sync.")
                        .setPositiveButton("Enable",(v,j)->automatic(true)).setNegativeButton("Cancel",(v,j)->menu()).show();
                    break;
                case 4:backups();break;
                default:break;
            }
        }).setNegativeButton("Done",null).show();
    }
    private void pairMenu(){
        boolean tv=!host.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN);
        dialog("Pair a device").setMessage("Open YourTube on both devices on the same network. Show a code here and scan it with the other device. Pairing keeps your current settings.")
            .setItems(tv?new String[]{"Show QR code"}:new String[]{"Show QR code","Scan QR code"},(d,i)->{
                if(!alive())return;
                if(i==0)invite();
                else {scanning=s.owner;PairScanner.scan(host);}
            }).setBackAction(this::menu).setNegativeButton("Back",(d,i)->menu()).show();
    }
    private void backups(){
        if(!alive())return;
        int days=s.prefs.getInt("days",0);
        String[] items={"Back up now","Restore settings","Backup location   ·   "+destination().label(),
            "Scheduled backups   ·   "+(days==0?"Off":days==1?"Daily":"Weekly")};
        dialog("Backups").setMessage("Last backup   "+time("lastBackup")).setItems(items,(d,i)->{
            if(!alive())return;
            switch(i){
                case 0:backup();break;
                case 1:restore();break;
                case 2:choose(this::backups);break;
                case 3:schedule();break;
                default:break;
            }
        }).setBackAction(this::menu).setNegativeButton("Back",(d,i)->menu()).show();
    }
    private void automatic(boolean enabled){
        s.prefs.edit().putBoolean("auto",enabled).remove("syncError").apply();
        menu();
    }
    private void choose(Runnable next){
        destination().choose(host,()->{
            if(!alive())return;
            if(s.prefs.getInt("days",0)!=0)SettingsBackupWorker.schedule(s,0);
            s.prefs.edit().remove("lastBackup").remove("backupError").apply();
            next.run();
        });
    }
    private void schedule(){
        if(!destination().configured()){choose(this::schedule);return;}
        dialog("Scheduled backups").setMessage(destination().label()+"\nSelected settings and viewing data are readable by anyone with access. Android may delay a backup while offline or asleep.")
            .setItems(new String[]{"Off","Daily","Weekly"},(d,i)->{
                if(!alive())return;
                try{SettingsBackupWorker.schedule(s,i==2?7:i);backups();}
                catch(Exception unavailable){info("Background scheduling is unavailable on this device.");}
            }).show();
    }
    private void backup(){
        if(!destination().configured()){choose(this::backup);return;}
        dialog("Back up now").setMessage("Update selected settings in "+destination().label()+"? Use a private location. Anyone with access can read this file. Logins, PINs, downloads and logs stay on this device.")
            .setPositiveButton("Back up",(d,i)->run("Saving backup…",()->{
                s.backup(false);return ()->info("Backup saved and verified.");
            })).setNegativeButton("Cancel",null).show();
    }
    static String restoreDetails(JSONObject selected){
        StringBuilder details=new StringBuilder();
        for(int i=0;i<SyncPlan.KEYS.length;i++)if(selected.has(SyncPlan.KEYS[i])){
            details.append("\n• ").append(SyncPlan.LABELS[i]);
            details.append("progress".equals(SyncPlan.KEYS[i])?" (merge)":" (replace)");
        }
        return details.toString();
    }
    private void restore(){
        if(!destination().configured()){choose(this::restore);return;}
        run("Reading backup…",()->{
            JSONObject file=s.load();
            if(file==null)return ()->info("No backup found at this location.");
            String date=java.text.DateFormat.getDateTimeInstance().format(new Date(file.getLong("updated")));
            JSONObject settings=file.getJSONObject("settings");
            JSONObject before=DeviceSync.main(()->s.incoming(settings));
            if(before.length()==0)return ()->info("No selected categories are available to restore from this backup.");
            String message="Restore from "+file.optString("device")+" · "+date+"?"+restoreDetails(before);
            return ()->dialog("Restore settings").setMessage(message)
                .setPositiveButton("Restore",(d,i)->{
                    try{s.replace(before,settings);info("Settings restored. Reopen YourTube to refresh all screens.");}
                    catch(SyncPlan.Conflict changed){info("Settings changed. Review the backup again before restoring.");}
                    catch(Exception invalid){info("Couldn’t restore this backup. Check the file and profile.");}
                }).setNegativeButton("Cancel",null).show();
        });
    }
    private void categories(int focus){
        String[] options=SyncPlan.LABELS.clone();
        for(int i=0;i<options.length;i++)options[i]+="   ·   "+(s.selected(i)?"On":"Off");
        dialog("Choose what to sync").setMessage("Applies to transfers and backups. Paired devices share only categories enabled on both. Downloaded files stay local.")
            .setInitialFocus(focus).setItems(options,(d,i)->{
                if(!alive())return;
                s.prefs.edit().putBoolean(SyncPlan.KEYS[i],!s.selected(i)).apply();
                categories(i);
            }).setBackAction(this::menu).setPositiveButton("Done",(d,i)->menu()).show();
    }
    private void devices(){
        run("Checking paired devices…",()->{
            start();
            List<String> ids=NearbyPair.peers();
            if(ids.isEmpty())return this::pairMenu;
            String[] names=new String[ids.size()];
            for(int i=0;i<ids.size();i++)names[i]=deviceLabel(ids.get(i));
            return ()->dialog("Paired devices").setItems(names,(d,i)->peer(ids.get(i))).setBackAction(this::menu).show();
        });
    }
    private static String deviceLabel(String id){
        return NearbyPair.label(id)+"   ·   "+id.substring(0,6);
    }
    private void peer(String id){
        String name=deviceLabel(id);
        String[] actions={"Send settings","Receive settings","Sync changes","Choose what to sync","Forget device"};
        dialog(name).setMessage("Paired. Send or receive to copy current settings. Sync changes transfers edits since pairing.")
            .setItems(actions,(d,i)->{
                if(!alive())return;
                if(i==3){categories(0);return;}
                if(i==4){
                    dialog("Forget "+name+"?").setPositiveButton("Forget",(v,j)->run("Removing device…",()->{
                        s.prefs.edit().remove("trusted_"+id).remove(DeviceSync.checkpoint(id)).apply();
                        NearbyPair.forget(id);
                        if(NearbyPair.peers().isEmpty())s.prefs.edit().remove("paired").remove("auto").apply();
                        return this::menu;
                    })).setNegativeButton("Cancel",null).show();
                    return;
                }
                SyncPlan.Mode mode=i==0?SyncPlan.Mode.BACKUP:i==1?SyncPlan.Mode.RESTORE:SyncPlan.Mode.AUTO;
                String detail=i==0?"Replace selected settings on "+name+"?":i==1?"Replace selected settings here with those from "+name+"?":"Exchange changes with "+name+"? Existing differences from before pairing are kept.";
                dialog(actions[i]).setMessage(detail+" Only shared categories are included. Some settings affect all profiles.")
                    .setNegativeButton("Cancel",null).setPositiveButton(actions[i],(v,j)->run("Connecting to "+name+"…",()->{
                        start();
                        s.sync(id,mode,false);
                        return ()->info("Sync complete. Reopen YourTube to refresh all screens.");
                    })).show();
            }).setBackAction(this::menu).setNegativeButton("Done",null).show();
    }
}
