package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.*;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.session.MediaSession;
import android.os.Build;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaControllerCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import android.text.TextUtils;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import static android.support.v4.media.MediaMetadataCompat.*;

/** Android renders and advances the timeline from the same session used for headset controls. */
final class PhoneMedia extends MediaControllerCompat.Callback {
    private static int pendingFlags(){
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
    }
    static final int ID=64021;
    private static final String CHANNEL="yourtube.playback";
    private final Context app;
    private final MediaSessionCompat session;
    private final MediaControllerCompat controls;
    private final NotificationManager notifications;
    private final PendingIntent open;
    private CustomTarget<Bitmap> target;
    private Bitmap art;
    private String artKey;
    private boolean closed;
    private int retries;
    private final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private final BroadcastReceiver routeLoss=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(!closed && android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())
                    && session.isActive() && !NearbyLink.casting())controls.getTransportControls().pause();
        }
    };

    PhoneMedia(Context context,MediaSessionCompat session){
        app=context.getApplicationContext();
        this.session=session;
        controls=session.getController();
        notifications=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26)notifications.createNotificationChannel(
            new NotificationChannel(CHANNEL,"Playback",NotificationManager.IMPORTANCE_LOW));
        open=PendingIntent.getActivity(app,ID,new Intent(app,PlaybackActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),pendingFlags());
        session.setSessionActivity(open);
        IntentFilter routeFilter=new IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)app.registerReceiver(routeLoss,routeFilter,Context.RECEIVER_NOT_EXPORTED);
        else app.registerReceiver(routeLoss,routeFilter);
        controls.registerCallback(this);
        update();
    }
    @Override public void onMetadataChanged(MediaMetadataCompat metadata){update();}
    @Override public void onPlaybackStateChanged(PlaybackStateCompat state){update();}
    @Override public void onSessionDestroyed(){close();}
    void close(){
        if(closed)return;
        closed=true;
        PhonePlaybackService.end(this,null);
        app.unregisterReceiver(routeLoss);
        main.removeCallbacksAndMessages(null);
        controls.unregisterCallback(this);
        if(target!=null)Glide.with(app).clear(target);
        notifications.cancel(ID);
    }
    private void loadArt(String id,String url){
        String key=id+"|"+url;
        if(key.equals(artKey))return;
        if(artKey!=null)retries=0;
        artKey=key;
        art=null;
        if(target!=null)Glide.with(app).clear(target);
        if(TextUtils.isEmpty(url))return;
        target=new CustomTarget<Bitmap>(512,288){
            @Override public void onLoadCleared(Drawable placeholder){}
            @Override public void onLoadFailed(Drawable error){
                if(closed || target!=this || retries>=3)return;
                main.postDelayed(()->{
                    if(!closed && target==this && key.equals(artKey)){
                        artKey=null;
                        update();
                    }
                },1500L << retries++);
            }
            @Override public void onResourceReady(Bitmap image,Transition<? super Bitmap> transition){
                if(closed || target!=this)return;
                art=image.copy(Bitmap.Config.ARGB_8888,false);
                update();
            }
        };
        Glide.with(app).asBitmap().load(url).centerCrop().into(target);
    }
    private PendingIntent command(int action){
        Intent intent=new Intent(app,PhoneMediaButton.class)
            .putExtra("token",(MediaSession.Token)session.getSessionToken().getToken()).putExtra("action",action);
        return PendingIntent.getBroadcast(app,action,intent,pendingFlags());
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void update(){
        if(closed)return;
        MediaMetadataCompat metadata=controls.getMetadata();
        PlaybackStateCompat state=controls.getPlaybackState();
        if(!session.isActive() || metadata==null || state==null ||
                state.getState()==PlaybackStateCompat.STATE_NONE || state.getState()==PlaybackStateCompat.STATE_STOPPED){
            PhonePlaybackService.end(this,null);
            notifications.cancel(ID);
            return;
        }
        String id=metadata.getString(METADATA_KEY_MEDIA_ID);
        String url=metadata.getString(METADATA_KEY_ALBUM_ART_URI);
        if(TextUtils.isEmpty(url) && id!=null && id.matches("[a-zA-Z0-9_-]{11}"))
            url="https://i.ytimg.com/vi/"+id+"/hqdefault.jpg";
        loadArt(id,url);
        if(art!=null && metadata.getBitmap(METADATA_KEY_ALBUM_ART)==null){
            session.setMetadata(new MediaMetadataCompat.Builder(metadata)
                .putBitmap(METADATA_KEY_ALBUM_ART,art).putBitmap(METADATA_KEY_DISPLAY_ICON,art).build());
        }
        boolean playing=state.getState()==PlaybackStateCompat.STATE_PLAYING || state.getState()==PlaybackStateCompat.STATE_BUFFERING;
        Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(app,CHANNEL):new Notification.Builder(app);
        builder.setSmallIcon(com.liskovsoft.smartyoutubetv2.tv.R.drawable.phone_notification)
            .setContentTitle(metadata.getString(METADATA_KEY_TITLE))
            .setContentText(metadata.getString(METADATA_KEY_ARTIST))
            .setContentIntent(open).setShowWhen(false).setOnlyAlertOnce(true)
            .setOngoing(playing).setCategory(Notification.CATEGORY_TRANSPORT)
            .setLargeIcon(art)
            .addAction(android.R.drawable.ic_media_previous,"Previous",command(0))
            .addAction(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,
                playing?"Pause":"Play",command(playing?1:2))
            .addAction(android.R.drawable.ic_media_next,"Next",command(3))
            .setStyle(new Notification.MediaStyle().setMediaSession((MediaSession.Token)session.getSessionToken().getToken())
                .setShowActionsInCompactView(0,1,2));
        Notification notification=builder.build();
        if(playing)PhonePlaybackService.playing(app,this,notification);
        else PhonePlaybackService.end(this,notification);
        try{notifications.notify(ID,notification);}
        catch(SecurityException denied){ /* Playback can continue with notifications disabled. */ }
    }
}
