package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/** Keeps the current media session alive. No second player or duplicate notification. */
public final class PhonePlaybackService extends Service {
    // Service lifecycle and PhoneMedia callbacks run on the main thread.
    private static PhonePlaybackService running;
    private static Object owner, pendingPauseOwner;
    private static boolean removeOnStop;
    private static Notification latest;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private final Runnable renew=new Runnable(){
        @Override public void run(){
            if(running!=PhonePlaybackService.this || owner==null)return;
            wake.acquire(10*60_000L);
            handler.postDelayed(this,8*60_000L);
        }
    };

    static void replacePublisher(Object session){
        // A new session can publish its first notification already paused.
        if(owner!=null && owner!=session)end(owner,null);
        if(pendingPauseOwner!=null && pendingPauseOwner!=session)end(pendingPauseOwner,null);
    }

    static void playing(Context app,Object session,Notification notification){
        pendingPauseOwner=null;
        removeOnStop=false;
        latest=notification;
        if(owner==session)return;
        owner=session;
        if(running!=null){
            running.promote();
            return;
        }
        Intent intent=new Intent(app,PhonePlaybackService.class);
        try{
            if(Build.VERSION.SDK_INT>=26)app.startForegroundService(intent);
            else app.startService(intent);
        }catch(IllegalStateException | SecurityException denied){
            // A late callback from a backgrounded app may not start a new service.
            owner=null;
            latest=null;
            android.util.Log.w("YourTubePlayback","Background playback unavailable",denied);
        }
    }

    static void end(Object session,Notification paused){
        // A replacement can publish a paused session before Android delivers
        // the previous foreground start. Use its notification for that start.
        boolean replacing=paused!=null && owner==null && running==null && latest!=null;
        if(!replacing && owner!=session && (owner!=null || session!=pendingPauseOwner || paused!=null))return;
        pendingPauseOwner=paused!=null && running==null ? session : null;
        removeOnStop=paused==null;
        if(paused!=null)latest=paused;
        owner=null;
        if(running!=null)running.detach();
        // A start already in flight must enter the foreground before stopping.
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        running=this;
        // Before Android 7 a late start must not take ownership of an already posted paused card.
        if(latest!=null && (owner!=null || Build.VERSION.SDK_INT>=24))promote();
        if(running==this && owner==null)detach();
        return START_NOT_STICKY;
    }

    private void promote(){
        try{
            startForeground(PhoneMedia.ID,latest);
        }catch(IllegalStateException | SecurityException denied){
            // Android can revoke foreground eligibility between the request and delivery.
            android.util.Log.w("YourTubePlayback","Background playback unavailable",denied);
            detach();
            return;
        }
        if(owner==null || wake!=null)return;
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"YourTube:playback");
        wake.setReferenceCounted(false);
        renew.run();
    }

    boolean holdsCpu(){return wake!=null && wake.isHeld();}
    static boolean ownsPlayback(Object session){return owner==session;}

    private void release(){
        handler.removeCallbacks(renew);
        if(wake!=null && wake.isHeld())wake.release();
        wake=null;
        if(running==this){running=null;owner=null;pendingPauseOwner=null;latest=null;}
    }

    @SuppressWarnings("deprecation")
    private void detach(){
        release();
        // Legacy false still cancels the paused card when Android destroys this service.
        // On older releases PhoneMedia posts the replacement immediately after end().
        if(Build.VERSION.SDK_INT>=24)stopForeground(removeOnStop?STOP_FOREGROUND_REMOVE:STOP_FOREGROUND_DETACH);
        else stopForeground(true);
        stopSelf();
    }
    @Override public void onDestroy(){release();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
