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
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment;
import java.io.*;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Owns Bluetooth and Wi-Fi sessions, command delivery and remote volume routing. */
@SuppressLint("MissingPermission")
public final class NearbyLink implements Runnable, NearbyVolume.Target {
    static final UUID SERVICE=UUID.fromString("e9cd58ec-81d5-40d7-8c30-95854550815b");
    static final String CONNECT="android.permission.BLUETOOTH_CONNECT";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static WeakReference<BrowseActivity> browse=new WeakReference<>(null);
    private static volatile NearbyLink link;
    private final Context ctx;
    private final String peer;
    private final boolean phone;
    private final BlockingQueue<JSONObject> commands=new ArrayBlockingQueue<>(25);
    private volatile BluetoothServerSocket server;
    private volatile BluetoothSocket socket;
    private final boolean wifi;
    private volatile RemoteWifi network;
    private volatile boolean online;
    private volatile boolean paused;
    private final Object wakeSender=new Object();
    private final CountDownLatch stopped=new CountDownLatch(1);
    private volatile boolean casting;
    private Object castSession;
    // TV process state. A locked viewer may become eligible only after the next start().
    private static boolean requiresConnect;
    private final NearbyQueue receipts=new NearbyQueue();
    private final NearbyTimeline.Sender timeline=new NearbyTimeline.Sender();
    // The receiver retains the full row. Only the matching removal receipt can restore it.
    private Playlist.Removal lastRemoval;
    private String removalOp;
    private final NearbyVolume volume=new NearbyVolume();
    private long lastReply;
    private boolean disconnectPending;
    private boolean localDownload;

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
        boolean handled=current.volume.key(key==KeyEvent.KEYCODE_VOLUME_UP?1:-1,action==KeyEvent.ACTION_DOWN,
                event.getDownTime(),now,event.getRepeatCount(),active,hold)!=NearbyVolume.LOCAL;
        if(handled && current.volume.ready())current.wake();
        return handled;
    }
    // The mobile UI installs an application-only listener. Never keep an Activity alive.
    static Runnable volumeChanged=()->{};
    static NearbyLink mediaOwner(){
        NearbyLink current=link;
        return current!=null && current.phone && current.mediaActive(SystemClock.elapsedRealtime())?current:null;
    }
    static NearbyLink volumeOwner(){
        NearbyLink current=link;
        return current!=null && current.phone && current.volumeActive(SystemClock.elapsedRealtime())?current:null;
    }
    @Override public void remoteStep(int direction){
        if(this!=volumeOwner())return;
        boolean hold=!"1".equals(AppPrefs.instance(ctx).getProfileData("mobile.v1.singleVolumeStep"));
        volume.remote(direction,SystemClock.elapsedRealtime(),hold);
        if(volume.ready())wake();
    }
    private boolean mediaEligible(){
        return online && casting && compatible && !disconnectPending && enabled(ctx) && permitted(ctx);
    }
    private boolean mediaActive(long now){
        return NearbyVolume.fresh(now,lastReply) && mediaEligible();
    }
    long mediaFreshnessRemaining(){
        return NearbyVolume.freshnessRemaining(SystemClock.elapsedRealtime(),lastReply);
    }
    // Keep an existing card through one short stall. Never extend command or volume freshness.
    static long mediaGraceRemaining(NearbyVolume.Target owner){
        NearbyLink current=link;
        if(current==null || current!=owner || !current.phone || !current.mediaEligible())return 0;
        long age=SystemClock.elapsedRealtime()-current.lastReply;
        return current.lastReply>0 && age>=0 ? Math.max(0L,5000L-age) : 0;
    }
    private boolean volumeActive(long now){
        return mediaActive(now) && useRemoteVolume(ctx,state);
    }
    static boolean useRemoteVolume(Context ctx,JSONObject reply){
        return reply.optBoolean("volumeKeys")
                && !"1".equals(AppPrefs.instance(ctx).getProfileData("mobile.v1.localVolumeKeys"));
    }
    private void wake(){
        synchronized(wakeSender){wakeSender.notifyAll();}
    }

    // Keep the idle state refresh, but wake immediately for input. Never dequeue until receipt.
    private void waitForInput()throws InterruptedException{
        synchronized(wakeSender){
            if(link==this && commands.isEmpty() && !volume.ready())wakeSender.wait(900);
        }
    }

    private JSONObject nextCommand() throws JSONException {
        // Serialize expiration with enqueue on the main thread, before the handshake.
        if(!online){
            NearbyQueue.expirePlayback(commands);
            return null;
        }
        long now=SystemClock.elapsedRealtime();
        JSONObject cmd=NearbyQueue.nextPending(commands,now,casting && compatible &&
                !disconnectPending && state.optBoolean("tvRemote"));
        if(cmd!=null)cmd.remove("queuedAt");
        if(cmd!=null || !volume.ready())return cmd;
        if(!volumeActive(now)){volume.clear();return null;}
        int step=volume.poll(now);
        return step==0?null:new JSONObject().put("action","volume").put("value",step).put("op",UUID.randomUUID().toString());
    }
    // Use the TV's reported scale for the slider, independent of the hardware-key preference.
    private boolean setRemoteVolume(long level,PlaybackView player,boolean gainScale){
        if(phone || level<0 || level>1000)return false;
        return applyTvVolume(ctx,player,(int)level,0,gainScale);
    }

    private boolean adjustVolume(long step,PlaybackView player){
        if(phone || (step!=-1 && step!=1))return false;
        return applyTvVolume(ctx,player,0,(int)step,false);
    }

    static boolean applyTvVolume(Context ctx,PlaybackView player,int level,int step,boolean gainScale){
        AudioManager audio=(AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
        if(audio==null)return false;
        boolean denied=false;
        try{
            if(!Utils.hasVolumeFallback(player) && !audio.isVolumeFixed()){
                if(gainScale)return false;
                if(step==0){
                    int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC,Math.round(max*level/1000f),AudioManager.FLAG_SHOW_UI);
                }else audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,step>0?AudioManager.ADJUST_RAISE:
                        AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI);
                return true;
            }
        }catch(SecurityException | IllegalArgumentException rejected){
            denied=true;
        }catch(IllegalStateException unavailable){return false;}
        try{
            if(player==null || !player.isEngineInitialized())return false;
            if(denied)Utils.usePlayerVolumeAfterDenial(player);
            if(step==0){
                // Several stream-scale drags may already be in flight when a write is denied.
                boolean stale=Utils.hasVolumeFallback(player) && !gainScale;
                player.setVolume(stale?Math.min(player.getVolume(),level/1000f):level/1000f);
            }else{
                int gain=Math.round(player.getVolume()*100);
                int target=Math.max(0,Math.min(100,gain+step*5));
                player.setVolume(target/100f);
                com.liskovsoft.sharedutils.helpers.MessageHelpers.showMessage(ctx,"Volume "+target+"%");
            }
            return true;
        }catch(SecurityException | IllegalStateException unavailable){return false;}
    }

    static void appendVolume(Context ctx,PlaybackView player,JSONObject reply) throws JSONException {
        AudioManager audio=(AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
        try{
            if(audio!=null && !Utils.hasVolumeFallback(player) && !audio.isVolumeFixed()){
                int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int level=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                reply.put("volumeMax",max).put("volumeLevel",level).put("volumeGain",false);
                return;
            }
        }catch(SecurityException | IllegalArgumentException rejected){
            if(player!=null && player.isEngineInitialized())Utils.usePlayerVolumeAfterDenial(player);
        }catch(IllegalStateException unavailable){return;}
        if(player!=null && player.isEngineInitialized()){
            reply.put("volumeMax",20).put("volumeLevel",Math.round(player.getVolume()*20))
                    .put("volumeGain",Utils.hasVolumeFallback(player));
        }
    }
    private final String instance=UUID.randomUUID().toString();
    private String receiver;
    private boolean compatible,peerSync,filterWarning;
    private final boolean sync;
    private final IdentityHashMap<Video,JSONObject> visibleRows=new IdentityHashMap<>();
    private JSONObject state=new JSONObject(), sent, base;

    // Keep the existing Bluetooth link and its filter preferences intact when using Wi-Fi.
    static SharedPreferences wifiPrefs(Context c){return c.getSharedPreferences("yt_remote_wifi",0);}
    static boolean wifi(Context c){return wifiPrefs(c).contains("peer");}
    static SharedPreferences prefs(Context c){return wifi(c)?wifiPrefs(c):c.getSharedPreferences("yt_nearby",0);}
    static boolean permitted(Context c) {
        return wifi(c) || Build.VERSION.SDK_INT<31 || c.checkSelfPermission(CONNECT)==android.content.pm.PackageManager.PERMISSION_GRANTED;
    }
    static boolean enabled(Context c) {
        return prefs(c).contains("peer") && AppPrefs.instance(c).activeScope().equals(prefs(c).getString("scope",""))
                && (!wifi(c) || AppPrefs.instance(c).castScope().equals(prefs(c).getString("viewer","")))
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
    // A saved file must remain playable during the reconnect window. A late TV
    // status update must not pull the user back out of the local player.
    static boolean castDownload(Video video){
        NearbyLink current=link;
        if(current==null || !current.phone)return false;
        if(current.casting && current.online && current.compatible && !current.disconnectPending &&
                NearbyVolume.fresh(SystemClock.elapsedRealtime(),current.lastReply)){
            queueVideo("open",video);
            return true;
        }
        current.localDownload=true;
        current.casting=false;
        current.castSession=null;
        current.volume.clear();
        NearbyQueue.discardConnect(current.commands);
        volumeChanged.run();
        return false;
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
    static boolean isLive(JSONObject snapshot){
        JSONObject item=snapshot.optJSONObject("current");
        return item!=null && item.optBoolean("live");
    }
    // Acknowledged seeks leave the queue after the receiver snapshot has been updated.
    static long seekOrigin(JSONObject snapshot){
        long position=snapshot.optLong("position");
        NearbyLink current=link;
        if(current==null || !NearbyQueue.sameOccurrence(snapshot,current.state))return position;
        String video=snapshot.optJSONObject("current").optString("id");
        for(JSONObject cmd:current.commands){
            if("seek".equals(cmd.optString("action")) && cmd.has("target") &&
                    NearbyQueue.matches(cmd,video,snapshot.optInt("queuePosition"),snapshot.optLong("revision")))
                position=cmd.optLong("value",position);
        }
        return position;
    }

    static boolean transport(JSONObject rendered,String action,long value){
        NearbyLink current=link;
        return current!=null && !current.disconnectPending && NearbyQueue.sameOccurrence(rendered,state())
                && enqueue(action,null,value,null,null,null);
    }

    // Keep local play/pause intent through older replies without editing the TV snapshot.
    static boolean displayedPlaying(JSONObject snapshot){
        boolean playing=snapshot.optBoolean("playing",snapshot.optBoolean("moving"));
        NearbyLink current=link;
        if(current==null || !current.online || current.commands.isEmpty() ||
                !NearbyQueue.sameOccurrence(snapshot,current.state))return playing;
        String video=snapshot.optJSONObject("current").optString("id");
        for(JSONObject cmd:current.commands){
            String action=cmd.optString("action");
            if(("play".equals(action) || "pause".equals(action)) &&
                    NearbyQueue.matches(cmd,video,snapshot.optInt("queuePosition"),snapshot.optLong("revision")))
                playing="play".equals(action);
        }
        return playing;
    }

    // Use the TV's indexed queue selection so duplicate video IDs remain distinct.
    static JSONObject previousRow(JSONObject state){
        JSONArray rows=state.optJSONArray("queue");
        int position=state.optInt("queuePosition");
        if(!state.optBoolean("fullQueue") || rows==null || position<1 || position>rows.length())return null;
        int index=position==1 && state.optBoolean("loopQueue")?rows.length()-1:position-2;
        JSONObject row=rows.optJSONObject(index);
        return row!=null && row.optBoolean("absolute") && row.optInt("index",-1)==index &&
                row.optLong("revision",-1)==state.optLong("revision",-2) && !row.optString("id").isEmpty()?row:null;
    }
    static boolean remotePlayback(JSONObject rendered,String action,long value){
        return link!=null && NearbyQueue.sameOccurrence(rendered,state()) &&
                enqueue(action,null,value,null,null,null,true);
    }
    static void openPrevious(JSONObject rendered){
        JSONObject row=previousRow(rendered);
        if(row!=null && NearbyQueue.sameOccurrence(rendered,state()))
            enqueue("openRow",row.optString("id"),0,null,row,null,true);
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
    private static boolean enqueue(String action,String id,long value,String title,JSONObject row,Video video) {
        return enqueue(action,id,value,title,row,video,false);
    }
    private static boolean enqueue(String action,String id,long value,String title,JSONObject row,Video video,boolean pad) {
        if(link==null)return false;
        if(!link.compatible){toast(link.ctx,"Update YourTube on both devices to cast.");return false;}
        if(!online() && !("add".equals(action)||"first".equals(action)||"disconnect".equals(action))) {
            toast(link.ctx,"Waiting for the TV. Try again when connected.");return false;
        }
        try {
            JSONObject cmd=new JSONObject().put("action",action).put("id",id).put("value",value).put("title",title)
                .put("op",UUID.randomUUID().toString());
            if(pad && !NearbyVolume.fresh(SystemClock.elapsedRealtime(),link.lastReply))return false;
            if(pad || "remote".equals(action))cmd.put("queuedAt",SystemClock.elapsedRealtime());
            // Automatic session renewal in accept() must never take over the TV screen.
            if("connect".equals(action)){
                for(JSONObject queued:link.commands)if("connect".equals(queued.optString("action")))return false;
                cmd.put("showTv",true);
            }
            if(NearbyQueue.transport(action)){
                JSONObject snapshot=link.state;
                JSONObject current=snapshot.optJSONObject("current");
                if(current==null){toast(link.ctx,"Waiting for the TV player");return false;}
                cmd.put("target",current.optString("id")).put("at",snapshot.optInt("queuePosition"))
                        .put("order",snapshot.optLong("revision",-1));
            }
            if(video!=null)cmd.put("creator",card(video));
            if(row!=null)cmd.put("index",row.getInt("index")).put("revision",row.getLong("revision"));
            if(link.disconnectPending){
                if(!"disconnect".equals(action))toast(link.ctx,"Disconnecting from the TV. Try again in a moment.");
                return false;
            }
            if(!"disconnect".equals(action) && link.commands.remainingCapacity()<=1){
                toast(link.ctx,"Please wait for the TV");return false;
            }
            if(!online())toast(link.ctx,"Waiting to send to the TV");
            if(!link.commands.offer(cmd)) toast(link.ctx,"Please wait for the TV");
            else{
                if("disconnect".equals(action)){link.disconnectPending=true;link.volume.clear();volumeChanged.run();}
                link.wake();
                // Update media controls while a slow receiver is still handling the command.
                if ("play".equals(action) || "pause".equals(action)) volumeChanged.run();
                return true;
            }
        } catch(JSONException ignored) {}
        return false;
    }
    private static void toast(Context c,String message) {
        NearbyLink current=link;
        if(current!=null && current.phone && Looper.myLooper()==Looper.getMainLooper()
                && PhoneNotice.queue(c,message))return;
        Toast.makeText(c,message,Toast.LENGTH_LONG).show();
    }
    static boolean remoteSession(Object session){
        NearbyLink current=link;
        return current!=null && current.phone && session!=null && session==castSession() &&
                !current.disconnectPending && current.compatible &&
                current.state.optBoolean("tvRemote") && enabled(current.ctx);
    }

    static boolean remoteReady(Object session){
        NearbyLink current=link;
        return current!=null && current.online && remoteSession(session);
    }

    static void repeatDirection(Object session,String key){
        // Do not build up a backlog of automatic repeats on a slow connection.
        if(remoteReady(session) && link.commands.isEmpty())command("remote",key,0);
    }

    static void remote(Object session,String key,long value,String text){
        if(!remoteReady(session))return;
        command("remote",key,value,text);
    }

    static boolean retryPaused(){return link!=null && link.paused;}

    static boolean startingCast(){
        NearbyLink current=link;
        if(current==null || !current.online || current.casting || current.paused)return false;
        for(JSONObject cmd:current.commands)if("connect".equals(cmd.optString("action")))return true;
        return false;
    }
    static boolean pendingChanges(){return link!=null && !link.commands.isEmpty();}

    static boolean hasPeer(Context c){return prefs(c).contains("peer");}

    static String status(Context c){
        if(!hasPeer(c))return "Set up  ›";
        if(!enabled(c))return "Inactive";
        if(!permitted(c))return "Allow access";
        if(retryPaused())return "Retry";
        return !online()?"Waiting":casting()?"Connected":"Ready";
    }

    static void choose(Activity host){ RemoteSetup.manage(host); }

    static NearbyLink current(){return link;}

    static void retry(Activity host){
        if(!enabled(host) || !permitted(host))return;
        NearbyLink current=link;
        if(current==null){start(host);return;}
        if(!current.paused)return;
        // After the retry limit the phone has returned to local playback. Reclaim
        // it only if a fresh TV reply confirms a cast or the user asks to cast.
        if(current.phone){
            current.casting=false;
            NearbyQueue.discardConnect(current.commands);
        }
        current.paused=false;
        new Thread(current,"YourTube nearby").start();
    }

    static void pair(Activity host,String address){
        // Remote control and two-way Home filter sync are independent choices.
        prefs(host).edit().clear().putString("scope",AppPrefs.instance(host).activeScope())
            .putBoolean("sync",false).putString("peer",address).apply();
        start(host);
        refreshLinkSetting(host);
    }

    static void activateSavedWifi(Context host){
        stop();
        start(host);
        if(host instanceof Activity)refreshLinkSetting((Activity)host);
    }

    // Main-thread pairing callbacks can straddle a worker commit, even for the same peer ID.
    private static long forgetRevision;
    static long forgetRevision(){return forgetRevision;}

    static void forget(Activity host){
        forgetRevision++;
        boolean restoreTv=wifi(host) && "app.yourtube.tv".equals(host.getPackageName());
        stop();
        prefs(host).edit().clear().apply();
        if(restoreTv && enabled(host) && permitted(host)){
            BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
            try{if(adapter!=null && adapter.isEnabled())start(host);}
            catch(SecurityException ignored){/* Permission was revoked. Retry from Settings. */}
        }
        refreshLinkSetting(host);
    }

    static void changeSync(Activity host,boolean allow){
        if(casting()){toast(host,"Disconnect casting before changing sync");return;}
        if(pendingChanges()){toast(host,"Reconnect to send pending TV actions before changing sync.");return;}
        stop();
        prefs(host).edit().putBoolean("sync",allow).apply();
        start(host);
    }

    boolean compatible(){return compatible;}
    boolean available(){return state.optBoolean("available");}

    static void refreshLinkSetting(Activity a){
        if(a instanceof BrowseActivity){
            YourTubeSurface surface=((BrowseActivity)a).surface;
            if(surface!=null)surface.syncFilters();
        }
    }
    // AppPrefs holds listeners weakly. Keep watching even when no link can start yet.
    private static AppPrefs.ProfileChangeListener tvProfile;

    static void watchTvProfile(Context a){
        if(tvProfile==null){
            Context app=a.getApplicationContext();
            AppPrefs profiles=AppPrefs.instance(app);
            tvProfile=new AppPrefs.ProfileChangeListener(){
                private String viewer=profiles.castScope();
                @Override public void onProfileChanged(){
                    String next=profiles.castScope();
                    // Even a shared Bluetooth pairing must start a fresh cast session.
                    boolean changed=!viewer.equals(next);
                    if(changed){
                        // A shared Bluetooth address is not consent to resume another viewer's cast.
                        requiresConnect=true;
                        stop();
                    }
                    viewer=next;
                    start(app);
                }
            };
            profiles.addListener(tvProfile);
        }
    }

    public static void start(Context a) {
        if(a instanceof BrowseActivity) browse=new WeakReference<>((BrowseActivity)a);
        if("app.yourtube.tv".equals(a.getPackageName()))watchTvProfile(a);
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
        if(old!=null){old.stopped.countDown();old.wake();}
        if(old!=null) new Thread(()->{close(old.network);close(old.server);close(old.socket);}).start();
    }
    private NearbyLink(Context a) {
        ctx=a.getApplicationContext();
        wifi=wifi(ctx);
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
    private Runnable watchdog(Closeable active){
        Runnable expire=()->new Thread(()->close(active),"Nearby timeout").start();
        MAIN.postDelayed(expire,15000);
        return expire;
    }

    private void openBluetooth()throws IOException{
        BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
        if(adapter==null || !adapter.isEnabled())throw new IOException();
        BluetoothDevice device=adapter.getRemoteDevice(peer);
        if(device.getBondState()!=BluetoothDevice.BOND_BONDED)throw new IOException();
        if(phone){
            socket=device.createRfcommSocketToServiceRecord(SERVICE);
            if(link!=this)throw new IOException();
            Runnable timeout=watchdog(socket);
            try{socket.connect();}finally{MAIN.removeCallbacks(timeout);}
            return;
        }
        server=adapter.listenUsingRfcommWithServiceRecord("YourTube",SERVICE);
        while(link==this){
            socket=server.accept();
            if(device.equals(socket.getRemoteDevice())){
                close(server);
                return;
            }
            close(socket);
        }
        throw new IOException();
    }

    @Override public void run() {
        NearbyRetry retry=new NearbyRetry();
        String role=phone?"phone":"TV";
        String discovered=null;
        while(link==this) {
            String phase="setup";
            String failure="closed";
            RemoteWifi.Peer saved=null;
            try {
                Closeable active;
                DataInputStream in;
                DataOutputStream out;
                if(wifi){
                    phase=phone?"Wi-Fi connect":"Wi-Fi listen";
                    network=new RemoteWifi();
                    if(link!=this)break;
                    saved=RemoteWifi.Peer.load(wifiPrefs(ctx));
                    if(!peer.equals(saved.id()))throw new IOException("Link replaced");
                    RemoteWifi.Peer selected=saved.at(discovered);
                    java.net.Socket secure=network.open(ctx,phone,selected);
                    if(selected!=saved){
                        main(()->{selected.rememberAddress(wifiPrefs(ctx));return null;});
                        saved=selected;
                        discovered=null;
                    }
                    active=secure;
                    in=new DataInputStream(secure.getInputStream());
                    // Send the length and small command body together in one TLS write.
                    out=new DataOutputStream(new BufferedOutputStream(secure.getOutputStream()));
                }else{
                    phase=phone?"connect":"listen";
                    openBluetooth();
                    active=socket;
                    in=new DataInputStream(socket.getInputStream());
                    out=new DataOutputStream(socket.getOutputStream());
                }
                if(link!=this)break;
                phase="handshake";
                while(link==this) {
                    Runnable expire=watchdog(active);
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
                                if(cmd!=null && commands.remove(cmd) && casting && link==this){
                                    String message=NearbyQueue.confirmation(cmd,reply);
                                    if(message!=null && reply.optBoolean("undoRemoval"))offerUndo(cmd,reply);
                                    else if(message!=null)PhoneNotice.queue(ctx,message);
                                }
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
                    if(phone)waitForInput();
                }
            } catch(Exception e) {
                failure=e.getClass().getSimpleName();
            } finally {
                boolean lost=online && phone && casting;
                online=false;
                volume.clear();
                if(phone)MAIN.post(()->volumeChanged.run());
                if(lost)MAIN.post(()->{if(link==this && !online)toast(ctx,"TV link interrupted. Retrying pending changes.");});
                close(network);close(socket);close(server);
            }
            if(link!=this)return;
            int delay=retry.failed();
            android.util.Log.w("NearbyLink",role+" "+phase+" "+failure+" retryMs="+delay);
            if(delay<0){
                paused=true;
                MAIN.post(()->{
                    if(link==this && paused)toast(ctx,phone?
                            "Connection paused. Tap Cast to try again.":
                            "Remote connection paused. Select Cast to retry.");
                });
                return;
            }
            // Discover during the existing backoff, never extending the retry budget.
            // A failed discovered endpoint always yields to the saved address.
            try(RemoteWifiDiscovery search=phone && saved!=null && discovered==null?
                    RemoteWifiDiscovery.start(ctx,saved):null){
                if(stopped.await(delay,TimeUnit.MILLISECONDS))return;
                discovered=search==null?null:search.address();
            }
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();return;}
        }
    }
    private void offerUndo(JSONObject cmd,JSONObject reply){
        Object session=castSession;
        String removal=cmd.optString("op"),target=reply.optString("receiver");
        long revision=reply.optLong("revision",-1);
        PhoneNotice.removed(ctx,()->{
            if(link!=this || !remoteReady(session) || !NearbyQueue.sameQueue(target,revision,state)){
                PhoneNotice.queue(ctx,"TV queue changed. Couldn’t undo.");return;
            }
            command("undoRemoval",removal,revision);
        });
    }
    private JSONObject request(JSONObject cmd) throws JSONException {
        JSONObject request=new JSONObject().put("protocol",2).put("sync",sync).put("cmd",cmd)
            .put("fullQueue",true).put("known",state.optLong("revision",-1)).put("receiver",receiver)
            .put("knownTimeline",casting?NearbyTimeline.known(state):-1);
        if(sync) {
            sent=FilterExchange.read(ctx);
            if(base==null && prefs(ctx).contains("base")) base=new JSONObject(prefs(ctx).getString("base","{}"));
        }
        return request.put("filters",!sync || !online || !peerSync || base==null?new JSONObject():FilterExchange.diff(base,sent));
    }
    private void accept(JSONObject reply,JSONObject cmd) throws Exception {
        compatible=reply.optInt("protocol")==2;
        String nextReceiver=reply.optString("receiver");
        boolean resume=!online && compatible && !reply.optBoolean("casting") && !reply.optBoolean("requiresConnect") &&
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
            row.put("live",active.optBoolean("live"));
            for(String field:new String[]{"title","author","channel"}){
                String value=active.optString(field);
                if(!value.isEmpty())row.put(field,value);
            }
        }
        lastReply=SystemClock.elapsedRealtime();
        if(!nextReceiver.equals(state.optString("receiver")) || !reply.optBoolean("casting"))volume.clear();
        if(!nextReceiver.equals(state.optString("receiver")) || (cmd!=null && "disconnect".equals(cmd.optString("action"))))
            disconnectPending=false;
        // Phone dialogs follow the cast across polls, queue advances and brief connection gaps.
        if(localDownload && cmd!=null && "connect".equals(cmd.optString("action")) &&
                commands.contains(cmd) && compatible && reply.optBoolean("casting") && !reply.has("error"))
            localDownload=false;
        boolean nextCasting=!localDownload && compatible && reply.optBoolean("casting");
        if(nextCasting && casting)NearbyTimeline.accept(state,reply);
        if(!nextCasting){castSession=null;visibleRows.clear();}
        else if(!casting || !nextReceiver.equals(state.optString("receiver")))castSession=new Object();
        state=reply;
        casting=nextCasting;
        // Only renew control after a clean handshake. Never replay playback or old queue edits.
        if(resume){
            commands.offer(new JSONObject().put("action","connect").put("op",UUID.randomUUID().toString()));
        }
        if(reply.has("error"))toast(ctx,reply.getString("error"));
    }
    private void acceptFilters(JSONObject reply) throws JSONException {
        JSONObject next=reply.getJSONObject("filters");
        String snapshot=next.toString();
        JSONObject local=FilterExchange.read(ctx);
        JSONObject merged;
        if(base==null){
            String raw=AppPrefs.instance(ctx).getProfileData(FeedOptions.KEY);
            merged=FilterExchange.initial(next,sent,raw==null?new JSONObject():new JSONObject(raw));
        } else merged=new JSONObject(snapshot);
        // Store the actual receiver snapshot as base. The next authenticated
        // exchange pushes phone-only rules and edits made during this request.
        FilterExchange.apply(merged,FilterExchange.diff(sent,local));
        if(FilterExchange.merge(ctx,FilterExchange.diff(local,merged))) refresh();
        if(base==null || !snapshot.equals(base.toString())) prefs(ctx).edit().putString("base",snapshot).apply();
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
        if(v.isLive)row.put("live",true);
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
        lastRemoval=null;
        PlaybackPresenter p=PlaybackPresenter.instance(ctx);
        if(!ownsNearby(p.getController(RemoteController.class)))return;
        VideoStateController state=p.getController(VideoStateController.class);
        if(state!=null)state.deferNearbyPlay(false);
        if(p.getPlayer()!=null) p.getPlayer().setPlayWhenReady(false);
        casting=false;
    }
    static Object castSession() { return casting() ? link.castSession : null; }
    static void endCast() { if(casting()) link.disconnect(); }
    private static void refreshQueue(PlaybackPresenter presenter){
        SuggestionsController controller=presenter.getController(SuggestionsController.class);
        if(controller!=null)controller.refreshPlaybackQueue();
    }

    private static Video playbackTarget(PlaybackPresenter presenter, PlaybackView player, VideoStateController state) {
        if (state != null && state.isAttaching()) return presenter.getVideo();
        return player != null && player.getVideo() != null ? player.getVideo() : presenter.getVideo();
    }

    // Keep the requested state, decoder movement and buffer separate. A pending item
    // must never inherit the previous video's duration, position or speed.
    static void appendPlayback(JSONObject reply, PlaybackView player, Video video, VideoStateController state)
            throws JSONException {
        boolean attached = player != null && video != null && player.getVideo() == video && player.isEngineInitialized();
        boolean loading = state != null && state.isAttaching() || attached && player.isBuffering();
        boolean playing = attached && player.getPlayWhenReady();
        if (state != null) playing = state.requestedPlayback(playing);
        reply.put("playing", playing).put("buffering", loading)
                .put("moving", playing && !loading && attached && player.isPlaying());
        if (!attached) return;

        reply.put("position", player.getPositionMs()).put("duration", player.getDurationMs());
        float speed = player.getSpeed();
        if (speed > 0 && !Float.isInfinite(speed)) reply.put("speed", speed);
        if (loading && player instanceof PlaybackFragment) {
            int percent = ((PlaybackFragment) player).bufferPercent();
            if (percent >= 0) reply.put("bufferPercent", percent);
        }
    }

    private JSONObject respond(JSONObject request) throws JSONException {
        compatible=request.optInt("protocol")==2;
        boolean exchange=sync && request.optBoolean("sync");
        boolean tooLarge=request.optBoolean("filtersTooLarge");
        JSONObject filters=null;
        if(exchange){
            JSONObject patch=request.getJSONObject("filters");
            JSONObject proposed=FilterExchange.read(ctx);
            FilterExchange.apply(proposed,patch);
            if(!NearbyQueue.fitsFilters(proposed)){
                tooLarge=true;
                exchange=false;
            } else if(patch.length()==0){
                filters=proposed;
            } else {
                if(FilterExchange.merge(ctx,patch))refresh();
                filters=FilterExchange.read(ctx);
            }
        }
        JSONObject reply=new JSONObject().put("protocol",2).put("receiver",instance).put("sync",exchange)
            .put("requiresConnect",requiresConnect)
            .put("castName",com.liskovsoft.youtubeapi.lounge.CastName.get(ctx,null))
            .put("filtersTooLarge",tooLarge)
            .put("filters",filters!=null?filters:new JSONObject());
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
        PlaybackView player=p.getPlayer();
        if(cmd!=null) {
            String action=cmd.optString("action");
            if("connect".equals(action) && (!requiresConnect || cmd.optBoolean("showTv"))) {
                lastRemoval=null;
                requiresConnect=false;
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
                else if("remote".equals(action)){
                    if(!enabled(ctx))reply.put("error","TV remote unavailable.");
                    else if("volume".equals(id) || "volumeGain".equals(id)){
                        if(!setRemoteVolume(value,player,"volumeGain".equals(id)))reply.put("error","TV volume control unavailable.");
                    }else if(!TvRemote.dispatch(id,cmd.optString("title")))
                        reply.put("error","Open YourTube on the TV to use the remote.");
                }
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
                        refreshQueue(p);
                    }
                } else if(("loopQueue".equals(action)||"shuffleQueue".equals(action)) && request.optBoolean("fullQueue")){
                    if(cmd.has("value") && queue.queueControl(value,action)){
                        refreshQueue(p);
                    }else reply.put("error","Queue changed or too few upcoming videos.");
                } else if("openRow".equals(action) && request.optBoolean("fullQueue")){
                    Video selected=queue.selectQueueRow(cmd.optLong("revision",-1),cmd.optInt("index",-1),id);
                    if(selected!=null)p.openVideo(selected);
                    else reply.put("error","Queue changed. Choose the video again.");
                } else if("clearQueue".equals(action)){
                    if(!request.optBoolean("fullQueue") || !queue.clearQueue(cmd.optLong("value",-1),true)){
                        reply.put("error","Queue changed. Check it before clearing.");
                    }else{
                        refreshQueue(p);
                    }
                } else if("clearUpcoming".equals(action)){
                    if(cmd.optLong("value",-1)!=queue.orderRevision())reply.put("error","Queue changed. Check it before clearing.");
                    else{
                        if(queue.getCurrent()==null)queue.clearQueue(queue.orderRevision(),false);
                        else queue.removeAllAfterCurrent();
                        refreshQueue(p);
                    }
                } else if("undoRemoval".equals(action) && request.optBoolean("fullQueue")){
                    if(lastRemoval!=null && id.equals(removalOp) && lastRemoval.revision==value && lastRemoval.undo()){
                        lastRemoval=null;
                        refreshQueue(p);
                    }else reply.put("error","TV queue changed. Couldn’t undo.");
                } else if("editRow".equals(action) && request.optBoolean("fullQueue") && cmd.optLong("value",-1)==0){
                    Playlist.Removal removed=queue.removeQueueRow(cmd.optLong("revision",-1),cmd.optInt("index",-1),id);
                    if(removed==null)reply.put("error","Queue changed or item cannot move. Check the queue.");
                    else{
                        lastRemoval=removed;
                        removalOp=op;
                        refreshQueue(p);
                    }
                } else if(("edit".equals(action) || "editRow".equals(action) && request.optBoolean("fullQueue")) && value>=Integer.MIN_VALUE && value<=Integer.MAX_VALUE && cmd.has("value")) {
                    long expected=cmd.optLong("revision",-1);
                    int index=cmd.optInt("index",-1);
                    if("editRow".equals(action)?queue.editQueueRow(expected,index,id,(int)value)
                            :queue.editOccurrence(expected,index,id,(int)value)){
                        refreshQueue(p);
                    }else reply.put("error","Queue changed or item cannot move. Check the queue.");
                } else if(!"connect".equals(action)) {
                    VideoStateController state=p.getController(VideoStateController.class);
                    boolean transport="pause".equals(action) || "play".equals(action);
                    Video target=playbackTarget(p, player, state);
                    if(!NearbyQueue.matches(cmd,target==null?null:target.videoId,queue.currentPosition(),queue.orderRevision())){
                        reply.put("error","The TV video changed. Try again.");
                    }else if(transport && state!=null && state.deferNearbyPlay("play".equals(action))){
                        // A pause also stops any frames already available. Never start the old
                        // decoder on Play while the new item is waiting for its tracks.
                        if ("pause".equals(action) && player != null && player.getVideo() == target &&
                                player.isEngineInitialized()) player.setPlayWhenReady(false);
                    } else if(player==null || !p.isEngineInitialized() || state!=null && state.isAttaching()){
                        reply.put("error","Player is loading. Please try again.");
                    } else if(transport)player.setPlayWhenReady("play".equals(action));
                    else if("seek".equals(action)){
                        long duration=player.getDurationMs();
                        if(duration>0 && value>=0 && value<=duration)player.setPositionMs(value);
                        else reply.put("error","Cannot seek to that position.");
                    }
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
        reply.put("volumeKeys",true).put("tvRemote",true);
        reply.put("queueControls",true).put("loopQueue",queue.isLoopingQueue()).put("casting",casting).put("queuePosition",queue.currentPosition()).put("queueMove",true).put("clearUpcoming",true).put("clearQueue",true);
        if(!casting) return reply;
        appendVolume(ctx,player,reply);
        VideoStateController state = p.getController(VideoStateController.class);
        Video v = playbackTarget(p, player, state);
        if (v != null) reply.put("current", card(v));
        appendPlayback(reply, player, v, state);
        long revision=queue.orderRevision();
        if(lastRemoval!=null && lastRemoval.revision!=revision)lastRemoval=null;
        if(lastRemoval!=null && op.equals(removalOp))reply.put("undoRemoval",true);
        boolean full=request.optBoolean("fullQueue");
        reply.put("revision",revision).put("fullQueue",full);
        if(request.has("knownTimeline") && player instanceof PlaybackFragment && player.isEngineInitialized()
                && v!=null && v==player.getVideo() && reply.optLong("duration")>0 && (state==null || !state.isAttaching())){
            PlaybackFragment fragment=(PlaybackFragment)player;
            SuggestionsController suggestions=p.getController(SuggestionsController.class);
            timeline.append(request,reply,fragment.timelineRevision(),fragment.timelineMarks(),
                    suggestions==null?Collections.emptyList():suggestions.chaptersFor(v));
        }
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
