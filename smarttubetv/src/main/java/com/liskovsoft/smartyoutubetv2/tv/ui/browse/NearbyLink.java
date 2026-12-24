package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.bluetooth.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.*;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.*;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

@SuppressLint("MissingPermission")
public final class NearbyLink implements Runnable, NearbyVolume.Target {
    private static final UUID SERVICE=UUID.fromString("e9cd58ec-81d5-40d7-8c30-95854550815b");
    private static final String CONNECT="android.permission.BLUETOOTH_CONNECT";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static WeakReference<BrowseActivity> browse=new WeakReference<>(null);
    private static volatile NearbyLink link;
    private final Context ctx;
    private final String peer;
    private final boolean phone;
    private final BlockingQueue<JSONObject> commands=new ArrayBlockingQueue<>(25);
    private volatile BluetoothServerSocket server;
    private volatile BluetoothSocket socket;
    private volatile boolean online;
    private volatile boolean paused;
    private final CountDownLatch stopped=new CountDownLatch(1);
    private volatile boolean casting;
    private Object castSession;
    private final NearbyQueue receipts=new NearbyQueue();
    private final NearbyVolume volume=new NearbyVolume();
    private long lastReply;
    private boolean disconnectPending;

    // Dialog windows have their own volume target. Give the active cast first refusal.
    static void routeVolumeKeys(android.app.Dialog dialog){
        if(!"app.yourtube.mobile".equals(dialog.getContext().getPackageName()))return;
        dialog.setVolumeControlStream(AudioManager.STREAM_MUSIC);
        dialog.setOnKeyListener((d,key,event)->volumeKey(event));
    }

    public static boolean volumeKey(KeyEvent event){
        NearbyLink current=link;
        if(current==null || !current.phone || event==null)return false;
        int key=event.getKeyCode(),action=event.getAction();
        if((key!=KeyEvent.KEYCODE_VOLUME_UP && key!=KeyEvent.KEYCODE_VOLUME_DOWN) ||
                (action!=KeyEvent.ACTION_DOWN && action!=KeyEvent.ACTION_UP))return false;
        long now=SystemClock.elapsedRealtime();
        boolean active=current.volumeActive(now);
        boolean hold=active && !"1".equals(AppPrefs.instance(current.ctx).getProfileData("mobile.v1.singleVolumeStep"));
        return current.volume.key(key==KeyEvent.KEYCODE_VOLUME_UP?1:-1,action==KeyEvent.ACTION_DOWN,
                event.getDownTime(),now,event.getRepeatCount(),active,hold)!=NearbyVolume.LOCAL;
    }
    // The mobile UI installs an application-only listener. Never keep an Activity alive.
    static Runnable volumeChanged=()->{};
    static NearbyLink volumeOwner(){
        NearbyLink current=link;
        return current!=null && current.phone && current.volumeActive(SystemClock.elapsedRealtime())?current:null;
    }
    @Override public void remoteStep(int direction){
        if(this!=volumeOwner())return;
        boolean hold=!"1".equals(AppPrefs.instance(ctx).getProfileData("mobile.v1.singleVolumeStep"));
        volume.remote(direction,SystemClock.elapsedRealtime(),hold);
    }
    private boolean volumeActive(long now){
        return online && casting && compatible && !disconnectPending && state.optBoolean("volumeKeys")
                && NearbyVolume.fresh(now,lastReply) && enabled(ctx) && permitted(ctx)
                && !"1".equals(AppPrefs.instance(ctx).getProfileData("mobile.v1.localVolumeKeys"));
    }
    private JSONObject nextCommand() throws JSONException {
        // Serialize expiration with enqueue on the main thread, before the handshake.
        if(!online){
            NearbyQueue.expirePlayback(commands);
            return null;
        }
        JSONObject cmd=commands.peek();
        if(cmd!=null || !volume.ready())return cmd;
        long now=SystemClock.elapsedRealtime();
        if(!volumeActive(now)){volume.clear();return null;}
        int step=volume.poll(now);
        return step==0?null:new JSONObject().put("action","volume").put("value",step).put("op",UUID.randomUUID().toString());
    }
    private boolean adjustVolume(long step,com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView player){
        if(phone || (step!=-1 && step!=1))return false;
        AudioManager audio=(AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
        if(audio==null)return false;
        try{
            if(!audio.isVolumeFixed()){
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,step>0?AudioManager.ADJUST_RAISE:
                        AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);
            }else{
                if(player==null || !player.isEngineInitialized())return false;
                int level=Math.round(player.getVolume()*100);
                int target=Math.max(0,Math.min(100,level+(int)step*5));
                player.setVolume(target/100f);
                com.liskovsoft.sharedutils.helpers.MessageHelpers.showMessage(ctx,"Volume "+target+"%");
            }
            return true;
        }catch(SecurityException | IllegalStateException unavailable){return false;}
    }
    private final String instance=UUID.randomUUID().toString();
    private String receiver;
    private boolean compatible,peerSync,filterWarning;
    private final boolean sync;
    private final IdentityHashMap<Video,JSONObject> visibleRows=new IdentityHashMap<>();
    private JSONObject state=new JSONObject(), sent, base;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("yt_nearby",0); }
    private static boolean permitted(Context c) {
        return Build.VERSION.SDK_INT<31 || c.checkSelfPermission(CONNECT)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    static boolean enabled(Context c) {
        return prefs(c).contains("peer") && AppPrefs.instance(c).activeScope().equals(prefs(c).getString("scope",""))
                && !GeneralData.instance(c).isChildModeEnabled() && AccountsData.instance(c).isPasswordAccepted();
    }
    static String linkedTvName(){
        NearbyLink current=link;
        if(current==null || !current.online)return null;
        return com.liskovsoft.youtubeapi.lounge.CastName.clean(current.state.optString("castName",null));
    }
    static boolean online() { return link!=null && link.online; }
    public static boolean casting() {
        NearbyLink current=link;
        return current!=null && NearbyRetry.routesToTv(current.phone,current.casting,current.paused);
    }
    static void resetRows() { if(link!=null)link.visibleRows.clear(); }
    static void bind(Video video,JSONObject row) { if(link!=null)link.visibleRows.put(video,row); }
    static int rowIndex(Video video){
        JSONObject row=link==null?null:link.visibleRows.get(video);
        return row==null?-1:row.optInt("index",-1);
    }
    static void clearUpcoming(long revision){
        if(!casting() || !link.state.optBoolean("clearUpcoming")){
            if(link!=null)toast(link.ctx,"Update YourTube on the TV to clear the queue.");
            return;
        }
        command("clearUpcoming",null,revision);
    }
    static void edit(Video video,int delta) {
        if(link==null)return;
        JSONObject row=link.visibleRows.get(video);
        if(row==null){toast(link.ctx,"Queue changed. Choose the video again.");return;}
        if((delta>1 || delta< -1) && !link.state.optBoolean("queueMove")){
            toast(link.ctx,"Update YourTube on the TV to move several places at once.");return;
        }
        enqueue(row.optBoolean("absolute")?"editRow":"edit",video.videoId,delta,null,row);
    }
    static JSONObject state() { return casting()?link.state:new JSONObject(); }
    static void command(String action,String id,long value) {
        command(action,id,value,null);
    }
    static void command(String action,String id,long value,String title) {
        enqueue(action,id,value,title,null);
    }
    static void openRow(Video video){
        JSONObject row=link==null?null:link.visibleRows.get(video);
        if(row==null){if(link!=null)toast(link.ctx,"Queue changed. Choose the video again.");return;}
        if(row.optBoolean("absolute"))enqueue("openRow",video.videoId,0,null,row);
        else queueVideo("open",video);
    }
    static void queueVideo(String action,Video v){
        enqueue(action,v.videoId,0,v.getTitle(),null,v);
    }
    private static void enqueue(String action,String id,long value,String title,JSONObject row) {
        enqueue(action,id,value,title,row,null);
    }
    private static void enqueue(String action,String id,long value,String title,JSONObject row,Video video) {
        if(link==null)return;
        if(!link.compatible){toast(link.ctx,"Update YourTube on both devices to cast.");return;}
        if(!online() && !("add".equals(action)||"first".equals(action)||"disconnect".equals(action))) {
            toast(link.ctx,"Waiting for the TV. Try again when connected.");return;
        }
        try {
            JSONObject cmd=new JSONObject().put("action",action).put("id",id).put("value",value).put("title",title)
                .put("op",UUID.randomUUID().toString());
            // Automatic session renewal in accept() must never take over the TV screen.
            if("connect".equals(action))cmd.put("showTv",true);
            if(NearbyQueue.transport(action)){
                JSONObject snapshot=link.state;
                JSONObject current=snapshot.optJSONObject("current");
                if(current==null){toast(link.ctx,"Waiting for the TV player");return;}
                cmd.put("target",current.optString("id")).put("at",snapshot.optInt("queuePosition"))
                        .put("order",snapshot.optLong("revision",-1));
            }
            if(video!=null)cmd.put("creator",card(video));
            if(row!=null)cmd.put("index",row.getInt("index")).put("revision",row.getLong("revision"));
            if("disconnect".equals(action) && link.disconnectPending)return;
            if(!"disconnect".equals(action) && link.commands.remainingCapacity()<=1){
                toast(link.ctx,"Please wait for the TV");return;
            }
            if(!online())toast(link.ctx,"Waiting to send to the TV");
            if(!link.commands.offer(cmd)) toast(link.ctx,"Please wait for the TV");
            else if("disconnect".equals(action)){link.disconnectPending=true;link.volume.clear();volumeChanged.run();}
        } catch(JSONException ignored) {}
    }
    private static void toast(Context c,String message) { Toast.makeText(c,message,Toast.LENGTH_LONG).show(); }
    static boolean retryPaused(){return link!=null && link.paused;}

    private static void requestAccess(Activity host){
        if(Build.VERSION.SDK_INT<31)return;
        host.requestPermissions(new String[]{CONNECT},827);
        toast(host,"After allowing Nearby devices, select Nearby link again.");
    }

    static void retry(Activity host){
        if(!enabled(host)){
            toast(host,"Check the account used for Nearby link.");
            return;
        }
        if(!permitted(host)){requestAccess(host);return;}
        NearbyLink current=link;
        if(current==null){start(host);return;}
        if(!current.paused)return;
        current.paused=false;
        new Thread(current,"YourTube nearby").start();
        toast(host,"Retrying nearby link…");
    }

    static void choose(Activity a) {
        if(GeneralData.instance(a).isChildModeEnabled()) return;
        if(prefs(a).contains("peer")) {
            NearbyRetry.Recovery recovery=NearbyRetry.recovery(enabled(a),permitted(a),link!=null,retryPaused());
            YourTubeDialog.Builder linkDialog=new YourTubeDialog.Builder(a)
                .setPositiveButton("Turn off",(d,i)->{prefs(a).edit().clear().apply(); stop(); refreshLinkSetting(a);});
            if(recovery==NearbyRetry.Recovery.INACTIVE){
                linkDialog.setTitle("Nearby link inactive")
                    .setMessage("Open the account used to pair this device to resume the link.")
                    .setNegativeButton("Close",null).show();
                return;
            }
            if(recovery==NearbyRetry.Recovery.PERMISSION){
                linkDialog.setTitle("Nearby devices access required")
                    .setMessage("Allow access to reconnect. If Android doesn't ask, allow Nearby devices in app settings.")
                    .setNeutralButton("Allow access",(d,i)->retry(a))
                    .setNegativeButton("Close",null).show();
                return;
            }
            boolean paused=recovery==NearbyRetry.Recovery.RETRY;
            linkDialog.setTitle(paused?"Nearby link paused":online()?"Nearby link connected":"Waiting for paired device")
                .setMessage(prefs(a).getBoolean("sync",true)?"Filters sync when both devices allow it. Turning off keeps your current filters.":"Cast only. Home filters stay on each device.")
                .setNeutralButton(prefs(a).getBoolean("sync",true)?"Cast only":"Allow sync",(d,i)->{
                    if(casting()){toast(a,"Disconnect casting before changing sync");return;}
                    boolean allow=!prefs(a).getBoolean("sync",true);
                    Runnable change=()->{
                        stop();
                        prefs(a).edit().putBoolean("sync",allow).apply();
                        start(a);
                    };
                    if(!allow)change.run();
                    else new YourTubeDialog.Builder(a).setTitle("Allow filter sync?")
                        .setMessage("When both devices allow sync, channel rules merge. Saved phone settings win conflicts on first link. Later edits sync both ways.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Allow sync",(dialog,which)->change.run()).show();
                })
                .setNegativeButton(paused?"Retry":"Close",(d,i)->{if(paused)retry(a);}).show();
            return;
        }
        if(!permitted(a)){requestAccess(a);return;}
        try {
            BluetoothAdapter bt=BluetoothAdapter.getDefaultAdapter();
            if(bt==null || !bt.isEnabled()) {toast(a,"Enable Bluetooth and pair the devices in Android settings first.");return;}
            showDevices(a,bt);
        } catch(SecurityException denied){
            toast(a,"Allow Nearby devices to connect.");
        }
    }

    private static boolean advertisesYourTube(BluetoothDevice device){
        ParcelUuid[] services=device.getUuids();
        if(services!=null)for(ParcelUuid service:services)
            if(service!=null && SERVICE.equals(service.getUuid()))return true;
        return false;
    }

    private static void showDevices(Activity a,BluetoothAdapter bt){
        boolean mobile="app.yourtube.mobile".equals(a.getPackageName());
        List<BluetoothDevice> devices=new ArrayList<>(),unknown=new ArrayList<>();
        Map<BluetoothDevice,String> labels=new HashMap<>();
        for(BluetoothDevice device:bt.getBondedDevices()){
            String name=device.getName();
            String alias=Build.VERSION.SDK_INT>=30?device.getAlias():null;
            String label=NearbyTargets.label(alias,NearbyTargets.label(name,mobile?"TV":"Phone"));
            if(mobile){
                BluetoothClass info=device.getBluetoothClass();
                int kind=info==null?0:info.getDeviceClass();
                boolean ble=device.getType()==BluetoothDevice.DEVICE_TYPE_LE;
                if(!NearbyTargets.television(kind,label,ble,advertisesYourTube(device)) &&
                   !NearbyTargets.television(kind,name,ble,false)){
                    if(!ble && NearbyTargets.generic(kind))unknown.add(device);
                    continue;
                }
            }
            devices.add(device);
            labels.put(device,label);
        }
        Collections.sort(devices,(x,y)->{
            int result=labels.get(x).compareToIgnoreCase(labels.get(y));
            return result!=0?result:x.getAddress().compareTo(y.getAddress());
        });
        List<String> ordered=new ArrayList<>();
        for(BluetoothDevice device:devices)ordered.add(labels.get(device));
        String[] names=NearbyTargets.distinctLabels(ordered);
        YourTubeDialog.Builder picker=new YourTubeDialog.Builder(a).setItemIcon(SettingsIcons::attach).setTitle(mobile?"Connect to a TV":"Connect to a phone");
        if(mobile && !unknown.isEmpty() && !devices.isEmpty())picker.setNeutralButton("Check again",(d,i)->checkServices(a,unknown));
        if(devices.isEmpty()){
            picker.setMessage(mobile?"No paired TV found. Pair your TV or Android box in Bluetooth settings, then open Nearby link in YourTube on the TV and select this phone.":"Pair your phone in Android Bluetooth settings first.")
                .setPositiveButton("Retry",(d,i)->{if(unknown.isEmpty())choose(a);else checkServices(a,unknown);}).setNegativeButton("Cancel",null).show();
            return;
        }
        picker
            .setItems(names,(d,i)->new YourTubeDialog.Builder(a).setTitle("Link "+names[i]+"?")
                .setMessage("Select this device on the other screen too. Enable link merges channel rules and syncs future edits both ways. Saved phone filters win conflicts on first link. Cast only leaves filters unchanged.")
                .setNeutralButton("Cast only",(dialog,which)->pair(a,devices.get(i),false))
                .setPositiveButton("Enable link",(dialog,which)->pair(a,devices.get(i),true))
                .setNegativeButton("Cancel",null).show()).setNegativeButton("Cancel",null).show();
    }
    // Some boxes report a generic class. Only query already bonded candidates on explicit request.
    private static void checkServices(Activity a,List<BluetoothDevice> unknown){
        YourTubeDialog progress=new YourTubeDialog.Builder(a).setTitle("Connect to a TV")
            .setMessage("Checking paired devices for YourTube. Open Nearby link on the TV and select this phone.")
            .setNegativeButton("Cancel",null).show();
        Runnable finish=()->{
            if(!progress.isShowing() || a.isFinishing() || a.isDestroyed())return;
            progress.dismiss();
            choose(a);
        };
        progress.setOnDismissListener(d->MAIN.removeCallbacks(finish));
        try{
            for(BluetoothDevice device:unknown)device.fetchUuidsWithSdp();
            MAIN.postDelayed(finish,6000);
        }catch(SecurityException denied){
            progress.dismiss();
            toast(a,"Allow Nearby devices to connect.");
        }
    }
    private static void pair(Activity a,BluetoothDevice device,boolean sync){
        prefs(a).edit().clear().putString("scope",AppPrefs.instance(a).activeScope())
            .putBoolean("sync",sync).putString("peer",device.getAddress()).apply();
        start(a);
        refreshLinkSetting(a);
    }
    private static void refreshLinkSetting(Activity a){
        if(a instanceof BrowseActivity){
            YourTubeSurface surface=((BrowseActivity)a).surface;
            if(surface!=null)surface.syncFilters();
        }
    }
    public static void start(Context a) {
        if(a instanceof BrowseActivity) browse=new WeakReference<>((BrowseActivity)a);
        if(!enabled(a) || !permitted(a)) {stop();return;}
        if(link!=null) return;
        link=new NearbyLink(a);
        if(link.phone)YourTubeDialog.setVolumeHandler(NearbyLink::volumeKey);
        new Thread(link,"YourTube nearby").start();
    }
    static void stop() {
        NearbyLink old=link;
        link=null;
        if(old!=null && old.phone)volumeChanged.run();
        if(old!=null)old.stopped.countDown();
        if(old!=null) new Thread(()->{close(old.server);close(old.socket);}).start();
    }
    private NearbyLink(Context a) {
        ctx=a.getApplicationContext();
        peer=prefs(ctx).getString("peer","");
        sync=prefs(ctx).getBoolean("sync",true);
        phone="app.yourtube.mobile".equals(ctx.getPackageName());
    }
    private static void close(Closeable stream) {
        if(stream!=null) try {stream.close();} catch(IOException ignored) {}
    }
    private JSONObject main(Callable<JSONObject> work) throws Exception {
        FutureTask<JSONObject> task=new FutureTask<>(()->{
            if(link!=this || !enabled(ctx) || !permitted(ctx)) throw new IOException();
            return work.call();
        });
        MAIN.post(task);
        try{return task.get(6,TimeUnit.SECONDS);} finally{task.cancel(false);}
    }
    private Runnable watchdog(BluetoothSocket active){
        Runnable expire=()->new Thread(()->close(active),"Nearby timeout").start();
        MAIN.postDelayed(expire,15000);
        return expire;
    }

    @Override public void run() {
        NearbyRetry retry=new NearbyRetry();
        String role=phone?"phone":"TV";
        while(link==this) {
            String phase="setup";
            String failure="closed";
            try {
                BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
                if(adapter==null || !adapter.isEnabled()) throw new IOException();
                BluetoothDevice device=adapter.getRemoteDevice(peer);
                if(device.getBondState()!=BluetoothDevice.BOND_BONDED) throw new IOException();
                if(phone) {
                    socket=device.createRfcommSocketToServiceRecord(SERVICE);
                    if(link!=this) break;
                    phase="connect";
                    Runnable timeout=watchdog(socket);
                    try{socket.connect();}finally{MAIN.removeCallbacks(timeout);}
                } else {
                    phase="listen";
                    server=adapter.listenUsingRfcommWithServiceRecord("YourTube",SERVICE);
                    // Passive listening costs no connection attempts. stop() closes the server.
                    while(link==this){
                        socket=server.accept();
                        if(device.equals(socket.getRemoteDevice()))break;
                        close(socket);
                    }
                    if(link!=this)break;
                    close(server);
                }
                if(link!=this)break;
                phase="handshake";
                DataInputStream in=new DataInputStream(socket.getInputStream());
                DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                while(link==this) {
                    Runnable expire=watchdog(socket);
                    try {
                        if(phone) {
                            // Start every socket with a read-only handshake. Keep the head until its receipt arrives.
                            JSONObject packet=main(()->request(nextCommand()));
                            JSONObject cmd=packet.optJSONObject("cmd");
                            NearbyQueue.write(out,packet);
                            out.flush();
                            JSONObject reply=NearbyQueue.receive(in);
                            main(()->{
                                accept(reply,cmd);
                                if(cmd!=null)commands.remove(cmd);
                                return null;
                            });
                        } else {
                            JSONObject request=NearbyQueue.read(in);
                            NearbyQueue.send(out,main(()->respond(request)));
                        }
                        if(!online)android.util.Log.i("NearbyLink",role+" exchange established");
                        online=true;
                        if(phone)MAIN.post(()->volumeChanged.run());
                        phase="exchange";
                        retry.exchanged(SystemClock.elapsedRealtime());
                    } finally {MAIN.removeCallbacks(expire);}
                    if(phone)for(int i=0;i<18 && commands.isEmpty() && !volume.ready() && link==this;i++)SystemClock.sleep(50);
                }
            } catch(Exception e) {
                failure=e.getClass().getSimpleName();
            } finally {
                boolean lost=online && phone && casting;
                online=false;
                volume.clear();
                if(phone)MAIN.post(()->volumeChanged.run());
                if(lost)MAIN.post(()->{if(link==this && !online)toast(ctx,"TV link interrupted. Retrying pending changes.");});
                close(socket);close(server);
            }
            if(link!=this)return;
            int delay=retry.failed();
            android.util.Log.w("NearbyLink",role+" "+phase+" "+failure+" retryMs="+delay);
            if(delay<0){
                paused=true;
                MAIN.post(()->{
                    if(link==this && paused)toast(ctx,phone?
                            "Connection paused. Open YourTube on TV, then tap Cast and Retry.":
                            "Nearby link paused. Choose Retry in Nearby link.");
                });
                return;
            }
            try{if(stopped.await(delay,TimeUnit.MILLISECONDS))return;}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();return;}
        }
    }
    private JSONObject request(JSONObject cmd) throws JSONException {
        JSONObject request=new JSONObject().put("protocol",2).put("sync",sync).put("cmd",cmd)
            .put("fullQueue",true).put("known",state.optLong("revision",-1)).put("receiver",receiver);
        if(sync) {
            sent=FilterExchange.read(ctx);
            if(base==null && prefs(ctx).contains("base")) base=new JSONObject(prefs(ctx).getString("base","{}"));
        }
        return request.put("filters",!sync || !online || !peerSync || base==null?new JSONObject():FilterExchange.diff(base,sent));
    }
    private void accept(JSONObject reply,JSONObject cmd) throws Exception {
        compatible=reply.optInt("protocol")==2;
        String nextReceiver=reply.optString("receiver");
        boolean resume=!online && compatible && !reply.optBoolean("casting") &&
                NearbyRetry.resumeCast(casting,disconnectPending,receiver,nextReceiver,reply.optBoolean("available"));
        if(receiver!=null && !receiver.equals(nextReceiver) && !commands.isEmpty()){
            commands.clear();
            toast(ctx,"TV restarted. Check the queue before resending pending changes.");
        }
        if(!nextReceiver.equals(receiver))visibleRows.clear();
        receiver=nextReceiver;
        if(cmd!=null && !cmd.getString("op").equals(reply.optString("ack")))throw new IOException("No receipt");
        boolean sentChanges=online && peerSync;
        peerSync=compatible && reply.optBoolean("sync");
        if(reply.optBoolean("filtersTooLarge") && !filterWarning){
            filterWarning=true;
            toast(ctx,"Filter sync paused. Reduce the number of channel rules to resume.");
        }
        // On reconnect apply offline edits only after both sides opted in.
        if(sync && peerSync && (sentChanges || base==null))acceptFilters(reply);
        if(reply.optBoolean("casting") && !reply.has("queue")){
            if(!state.has("queue") || !nextReceiver.equals(state.optString("receiver")) ||
                    reply.optBoolean("fullQueue")!=state.optBoolean("fullQueue") ||
                    reply.getLong("revision")!=state.optLong("revision",-1))throw new IOException("Missing queue");
            reply.put("queue",state.getJSONArray("queue"));
        }
        // The current card can acquire its creator after the queue snapshot arrived.
        // Patch just the matching occurrence, even when several rows share an ID.
        JSONArray entries=reply.optJSONArray("queue");
        JSONObject active=reply.optJSONObject("current");
        int index=reply.optInt("queuePosition")-1;
        JSONObject row=entries!=null && reply.optBoolean("fullQueue") ? entries.optJSONObject(index) : null;
        if(row!=null && active!=null && row.optString("id").equals(active.optString("id"))){
            row.put("verified",active.optBoolean("verified"));
            for(String field:new String[]{"title","author","channel"}){
                String value=active.optString(field);
                if(!value.isEmpty())row.put(field,value);
            }
        }
        lastReply=SystemClock.elapsedRealtime();
        if(!nextReceiver.equals(state.optString("receiver")) || !reply.optBoolean("casting"))volume.clear();
        if(!nextReceiver.equals(state.optString("receiver")) || (cmd!=null && "disconnect".equals(cmd.optString("action"))))
            disconnectPending=false;
        state=reply;
        casting=compatible && reply.optBoolean("casting");
        // Only renew control after a clean handshake. Never replay playback or old queue edits.
        if(resume){
            commands.offer(new JSONObject().put("action","connect").put("op",UUID.randomUUID().toString()));
        }
        if(reply.has("error"))toast(ctx,reply.getString("error"));
    }
    private void acceptFilters(JSONObject reply) throws JSONException {
        JSONObject next=reply.getJSONObject("filters");
        JSONObject local=FilterExchange.read(ctx);
        JSONObject merged;
        if(base==null){
            String raw=AppPrefs.instance(ctx).getProfileData(FeedOptions.KEY);
            merged=FilterExchange.initial(next,sent,raw==null?new JSONObject():new JSONObject(raw));
        } else merged=new JSONObject(next.toString());
        // Store the actual receiver snapshot as base. The next authenticated
        // exchange pushes phone-only rules and edits made during this request.
        FilterExchange.apply(merged,FilterExchange.diff(sent,local));
        if(FilterExchange.merge(ctx,FilterExchange.diff(local,merged))) refresh();
        if(base==null || !next.toString().equals(base.toString())) prefs(ctx).edit().putString("base",next.toString()).apply();
        base=next;
    }
    private void refresh() {
        BrowseActivity a=browse.get();
        if(a!=null && a.surface!=null) a.surface.syncFilters();
    }

    private static JSONObject card(Video v) throws JSONException {
        String title=v.getTitle();
        if(title!=null && title.length()>512)title=title.substring(0,512);
        JSONObject row=new JSONObject().put("id",v.videoId).put("title",title);
        String author=v.getAuthor();
        if(author!=null && author.length()<=100)row.put("author",author);
        if(v.channelId!=null && v.channelId.length()<=64)row.put("channel",v.channelId);
        if(v.isAuthorVerified)row.put("verified",true);
        String stats=new CardMetadata(v).stats;
        if(!stats.isEmpty() && stats.length()<=96)row.put("stats",stats);
        if(v.badge!=null && v.badge.length()<=16)row.put("badge",v.badge);
        return row;
    }
    static boolean ownsNearby(RemoteController remote) {
        if(!casting())return false;
        if(remote==null || !remote.ownsReceiver())return true;
        link.casting=false;
        return false;
    }
    void disconnect() {
        PlaybackPresenter p=PlaybackPresenter.instance(ctx);
        if(!ownsNearby(p.getController(RemoteController.class)))return;
        VideoStateController state=p.getController(VideoStateController.class);
        if(state!=null)state.deferNearbyPlay(false);
        if(p.getPlayer()!=null) p.getPlayer().setPlayWhenReady(false);
        casting=false;
    }
    static Object castSession() { return casting() ? link.castSession : null; }
    static void endCast() { if(casting()) link.disconnect(); }
    private JSONObject respond(JSONObject request) throws JSONException {
        boolean exchange=sync && request.optBoolean("sync");
        boolean tooLarge=request.optBoolean("filtersTooLarge");
        if(exchange){
            JSONObject patch=request.getJSONObject("filters");
            JSONObject proposed=FilterExchange.read(ctx);
            FilterExchange.apply(proposed,patch);
            if(!NearbyQueue.fitsFilters(proposed)){
                tooLarge=true;
                exchange=false;
            } else if(FilterExchange.merge(ctx,patch))refresh();
        }
        JSONObject reply=new JSONObject().put("protocol",2).put("receiver",instance).put("sync",exchange)
            .put("castName",com.liskovsoft.youtubeapi.lounge.CastName.get(ctx,null))
            .put("filtersTooLarge",tooLarge)
            .put("filters",exchange?FilterExchange.read(ctx):new JSONObject());
        JSONObject cmd=request.optJSONObject("cmd");
        String op=cmd==null?"":cmd.optString("op");
        if(cmd!=null && (op.isEmpty() || !instance.equals(request.optString("receiver"))))
            return reply.put("error","Reconnect with an updated phone app.").put("ack",op);
        if(receipts.alreadyApplied(op,reply))cmd=null;
        PlaybackPresenter p=PlaybackPresenter.instance(ctx);
        RemoteController other=p.getController(RemoteController.class);
        if(other!=null && other.ownsReceiver()) {
            casting=false;
            if(cmd!=null) {
                reply.put("error","Disconnect the other casting app first.");
                receipts.remember(op,reply);
            }
            return reply;
        }
        Playlist queue=Playlist.instance();
        com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView player=p.getPlayer();
        if(cmd!=null) {
            String action=cmd.optString("action");
            if("connect".equals(action)) {
                castSession=new Object();
                casting=true;
                if(cmd.optBoolean("showTv")){
                    com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(ctx).moveAppToForeground();
                }
            }
            if(casting) {
                String id=cmd.optString("id");
                long value=cmd.optLong("value");
                if("disconnect".equals(action)) disconnect();
                else if("volume".equals(action)){
                    if(!adjustVolume(value,player))reply.put("error","TV volume control unavailable.");
                }
                else if(id.matches("[a-zA-Z0-9_-]{11}") && ("open".equals(action)||"add".equals(action)||"first".equals(action))) {
                    Video v=Video.from(id);
                    String title=cmd.optString("title");
                    if(title.length()>0 && title.length()<=512) v.title=title;
                    JSONObject creator=cmd.optJSONObject("creator");
                    if(creator!=null){
                        String stats=creator.optString("stats");
                        if(!stats.isEmpty() && stats.length()<=96)v.secondTitle=stats;
                        String badge=creator.optString("badge");
                        if(!badge.isEmpty() && badge.length()<=16)v.badge=badge;
                        String channel=creator.optString("channel");
                        if(channel.matches("UC[a-zA-Z0-9_-]{22}"))v.channelId=channel;
                        v.isAuthorVerified=creator.optBoolean("verified");
                        String author=creator.optString("author");
                        if(!author.isEmpty() && author.length()<=100)v.author=author;
                    }
                    if("open".equals(action)) p.openVideo(v);
                    else if(!queue.schedule(v,"first".equals(action))) reply.put("error","Cannot queue the current video.");
                    else {
                        SuggestionsController sc=p.getController(SuggestionsController.class);
                        if(sc!=null) sc.refreshPlaybackQueue();
                    }
                } else if(("loopQueue".equals(action)||"shuffleQueue".equals(action)) && request.optBoolean("fullQueue")){
                    if(cmd.has("value") && queue.queueControl(value,action)){
                        SuggestionsController sc=p.getController(SuggestionsController.class);
                        if(sc!=null)sc.refreshPlaybackQueue();
                    }else reply.put("error","Queue changed or too few upcoming videos.");
                } else if("openRow".equals(action) && request.optBoolean("fullQueue")){
                    Video selected=queue.selectQueueRow(cmd.optLong("revision",-1),cmd.optInt("index",-1),id);
                    if(selected!=null)p.openVideo(selected);
                    else reply.put("error","Queue changed. Choose the video again.");
                } else if("clearQueue".equals(action)){
                    if(!request.optBoolean("fullQueue") || !queue.clearQueue(cmd.optLong("value",-1),true)){
                        reply.put("error","Queue changed. Check it before clearing.");
                    }else{
                        SuggestionsController sc=p.getController(SuggestionsController.class);
                        if(sc!=null)sc.refreshPlaybackQueue();
                    }
                } else if("clearUpcoming".equals(action)){
                    if(cmd.optLong("value",-1)!=queue.orderRevision())reply.put("error","Queue changed. Check it before clearing.");
                    else{
                        if(queue.getCurrent()==null)queue.clearQueue(queue.orderRevision(),false);
                        else queue.removeAllAfterCurrent();
                        SuggestionsController sc=p.getController(SuggestionsController.class);
                        if(sc!=null)sc.refreshPlaybackQueue();
                    }
                } else if(("edit".equals(action) || "editRow".equals(action) && request.optBoolean("fullQueue")) && value>=Integer.MIN_VALUE && value<=Integer.MAX_VALUE && cmd.has("value")) {
                    long expected=cmd.optLong("revision",-1);
                    int index=cmd.optInt("index",-1);
                    if("editRow".equals(action)?queue.editQueueRow(expected,index,id,(int)value)
                            :queue.editOccurrence(expected,index,id,(int)value)){
                        SuggestionsController sc=p.getController(SuggestionsController.class);
                        if(sc!=null)sc.refreshPlaybackQueue();
                    }else reply.put("error","Queue changed or item cannot move. Check the queue.");
                } else if(!"connect".equals(action)) {
                    VideoStateController state=p.getController(VideoStateController.class);
                    boolean transport="pause".equals(action) || "play".equals(action);
                    Video target=player!=null && player.getVideo()!=null?player.getVideo():p.getVideo();
                    if(!NearbyQueue.matches(cmd,target==null?null:target.videoId,queue.currentPosition(),queue.orderRevision())){
                        reply.put("error","The TV video changed. Try again.");
                    }else if(transport && state!=null && state.deferNearbyPlay("play".equals(action))){
                        // The receiver owns this intent for the pending occurrence.
                    } else if(player==null || !p.isEngineInitialized() || state!=null && state.isAttaching()){
                        reply.put("error","Player is loading. Please try again.");
                    } else if(transport)player.setPlayWhenReady("play".equals(action));
                    else if("seek".equals(action) && value>=0 && value<=player.getDurationMs())player.setPositionMs(value);
                    else if("next".equals(action)){
                        Video next=queue.selectNextQueueRow();
                        if(next!=null)p.openVideo(next);
                        else reply.put("error","That action is no longer available.");
                    }
                    else reply.put("error","That action is no longer available.");
                }
            }else reply.put("error","TV disconnected. The change was not applied.");
            receipts.remember(op,reply);
        }
        reply.put("available",true);
        reply.put("volumeKeys",true);
        reply.put("queueControls",true).put("loopQueue",queue.isLoopingQueue()).put("casting",casting).put("queuePosition",queue.currentPosition()).put("queueMove",true).put("clearUpcoming",true).put("clearQueue",true);
        if(!casting) return reply;
        AudioManager audio=(AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
        if(audio!=null && !audio.isVolumeFixed()){
            reply.put("volumeMax",audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                 .put("volumeLevel",audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        }else if(player!=null && player.isEngineInitialized()){
            reply.put("volumeMax",20).put("volumeLevel",Math.round(player.getVolume()*20));
        }
        Video v=player!=null && player.getVideo()!=null?player.getVideo():p.getVideo();
        if(v!=null) reply.put("current",card(v));
        if(player!=null && player.isEngineInitialized()){
            float speed=player.getSpeed();
            if(speed>0 && !Float.isInfinite(speed))reply.put("speed",speed);
        }
        if(player!=null) reply.put("moving",player.isPlaying()).put("playing",player.getPlayWhenReady()).put("position",player.getPositionMs()).put("duration",player.getDurationMs());
        long revision=queue.orderRevision();
        boolean full=request.optBoolean("fullQueue");
        reply.put("revision",revision).put("fullQueue",full);
        if(instance.equals(request.optString("receiver")) && request.optLong("known",-1)==revision)return reply;
        JSONArray items=new JSONArray();
        List<Video> rows=full?queue.getAll():queue.getAllAfterCurrent();
        if(rows!=null)for(int i=0;i<rows.size();i++){
            Video item=rows.get(i);
            if(item!=null && item.videoId!=null)items.put(card(item).put("absolute",full).put("index",i).put("revision",revision));
        }
        return reply.put("queue",items);
    }
}
