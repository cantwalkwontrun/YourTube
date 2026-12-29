package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.MediaMetadata;
import android.media.VolumeProvider;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.*;
import android.util.Log;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.json.JSONObject;

/** Android owns the media-key choice outside our windows. No audio focus or local player. */
public final class PhoneCastService extends Service {
    private static final int ID=64022;
    private static final String CHANNEL="yourtube.cast";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static PhoneCastService running;
    private static Route route;
    private static boolean requested;
    private static NearbyLink failedOwner;
    private static final Runnable expire=()->NearbyLink.volumeChanged.run();

    static void attach(Context context){
        Context app=context.getApplicationContext();
        NearbyLink.volumeChanged=()->sync(app);
        failedOwner=null;
        if(running==null && route!=null)requested=false;
        sync(app);
    }

    // All session changes and command validation run on the NearbyLink main thread.
    private static void sync(Context app){
        NearbyLink owner=NearbyLink.mediaOwner();
        if(failedOwner!=null && failedOwner==owner)return;
        failedOwner=null;
        long grace=owner==null && running!=null && route!=null ? NearbyLink.mediaGraceRemaining(route.owner) : 0;
        if(route!=null && route.owner!=owner && grace==0){
            MAIN.removeCallbacks(expire);
            route.close();
            route=null;
            requested=false;
            if(running!=null)running.stop();
        }
        if(owner==null && grace==0)return;
        try{
            if(grace>0){
                if(route.suspendControls())running.refresh();
                MAIN.removeCallbacks(expire);
                MAIN.postDelayed(expire,grace);
                return;
            }
            if(route==null)route=new Route(app,owner);
            if(route.update(NearbyLink.state()) && running!=null)running.refresh();
            if(route.target==null && route.id.matches("[a-zA-Z0-9_-]{11}"))route.loadArt(Glide.with(app));
        }catch(RuntimeException unavailable){
            // A platform media error must never tear down the remote connection.
            failedOwner=owner;
            if(route!=null)route.close();
            route=null;
            requested=false;
            if(running!=null)running.stop();
            Log.w("YourTubeCast","Remote volume unavailable",unavailable);
            return;
        }
        MAIN.removeCallbacks(expire);
        // Optimistic play/pause updates must not restart the TV reply timeout.
        MAIN.postDelayed(expire,owner.mediaFreshnessRemaining());
        if(requested || running!=null)return;
        requested=true;
        Intent intent=new Intent(app,PhoneCastService.class);
        try{
            if(Build.VERSION.SDK_INT>=26)app.startForegroundService(intent);
            else app.startService(intent);
        }catch(IllegalStateException | SecurityException denied){
            // Android may reject a reconnect in the background. Retry on UI resume only.
            Log.w("YourTubeCast","Cast service unavailable",denied);
        }
    }

    static boolean currentRequest(String action){
        return route!=null && route.matches(action) && route.owner==NearbyLink.mediaOwner();
    }

    static final class Route {
        private final Context app;
        final NearbyVolume.Target owner;
        // PendingIntent matching ignores the token extra. Keep each route distinct from
        // local playback and from replacement sessions, even after process restart.
        private final String buttonIdentity=CHANNEL+"."+java.util.UUID.randomUUID();
        private int button;
        private PendingIntent buttonTap;
        private int queuePosition=-1;
        private long queueRevision=-1;
        final MediaSession session;
        private final PendingIntent details;
        private final String detailsAction=BrowseActivity.CAST_DETAILS+buttonIdentity;

        boolean matches(String action){return !closed && detailsAction.equals(action);}
        VolumeProvider provider;
        private RequestManager images;
        private JSONObject snapshot;
        private String id="", title="", author="";
        private long duration;
        private CustomTarget<Bitmap> target;
        private Bitmap art;
        MediaMetadata metadata;
        PlaybackState playback;
        private boolean closed;

        Route(Context app,NearbyVolume.Target owner){
            this.app=app.getApplicationContext();
            this.owner=owner;
            session=new MediaSession(app,"YourTube TV");
            // Both the media session card and older notifications enter the same existing task.
            Intent open=new Intent(app,BrowseActivity.class).setAction(detailsAction)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            details=PendingIntent.getActivity(app,ID,open,Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
            session.setSessionActivity(details);
            // This handler also delivers remote volume adjustments without a window.
            session.setCallback(new MediaSession.Callback(){
                @Override public void onPlay(){send("play",0);}
                @Override public void onPause(){send("pause",0);}
                @Override public void onSkipToNext(){if(snapshot!=null && PhoneCastBar.canSkip(snapshot))send("next",0);}
                @Override public void onSeekTo(long ms){
                    if(duration>0)send("seek",Math.max(0,Math.min(duration,ms)));
                }
            },MAIN);
        }

        private void send(String action,long value){
            if(!closed && snapshot!=null && owner==NearbyLink.mediaOwner() &&
                    NearbyQueue.sameOccurrence(snapshot,NearbyLink.state())){
                NearbyLink.command(action,null,value);
            }
        }

        // Android 13+ draws its own controls from PlaybackState. Older versions
        // display the explicit pause (1) or play (2) action handled by PhoneMediaButton.
        static int legacyButton(int sdk,int state){
            if(sdk>=33 || state==PlaybackState.STATE_NONE)return 0;
            return state==PlaybackState.STATE_PAUSED?2:1;
        }

        private boolean suspendControls(){
            if(snapshot==null)return false;
            snapshot=null;
            updateVolume(null);
            cancelButton();
            button=0;
            playback=new PlaybackState.Builder().setState(PlaybackState.STATE_CONNECTING,playback.getPosition(),0f).build();
            session.setPlaybackState(playback);
            return true;
        }

        private void updateVolume(JSONObject reply){
            if(reply==null || !NearbyLink.useRemoteVolume(app,reply)){
                // Sessions default to local media volume. Revoke any prior TV provider.
                if(provider!=null){
                    provider=null;
                    session.setPlaybackToLocal(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
                }
                return;
            }
            // Older TVs expose only relative up/down steps, without a readable level.
            int max=Math.max(1,reply.optInt("volumeMax",2));
            int level=Math.max(0,Math.min(max,reply.optInt("volumeLevel",1)));
            if(provider==null || provider.getMaxVolume()!=max){
                provider=new VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE,max,level){
                    @Override public void onAdjustVolume(int direction){
                        MAIN.post(()->{
                            if(!closed && provider==this && (direction==1 || direction==-1))owner.remoteStep(direction);
                        });
                    }
                };
                session.setPlaybackToRemote(provider);
            }else if(provider.getCurrentVolume()!=level)provider.setCurrentVolume(level);
        }

        // Always update the session clock. Only republish the card when its content changes.
        boolean update(JSONObject reply){
            if(closed)return false;
            updateVolume(reply);
            snapshot=reply;
            JSONObject video=reply.optJSONObject("current");
            String key=video==null?"":video.optString("id");
            String name=video==null?"":video.optString("title");
            String channel=video==null?"":video.optString("author");
            long length=key.isEmpty()?0:Math.max(0,reply.optLong("duration"));
            boolean changed=!key.equals(id);
            boolean refresh=changed || !name.equals(title) || !channel.equals(author) || length!=duration || metadata==null;
            if(changed)clearArt();
            id=key;
            title=name;
            author=channel;
            duration=length;
            if(refresh)publishMetadata();

            // Pending pause can be acknowledged before the last decoded frame stops moving.
            boolean moving=reply.optBoolean("moving") && !reply.optBoolean("buffering");
            boolean playRequested=NearbyLink.displayedPlaying(reply);
            int next=id.isEmpty()?PlaybackState.STATE_NONE:!playRequested?PlaybackState.STATE_PAUSED:
                    moving?PlaybackState.STATE_PLAYING:PlaybackState.STATE_BUFFERING;
            long actions=id.isEmpty()?0:PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE;
            if(!id.isEmpty() && PhoneCastBar.canSkip(reply))actions|=PlaybackState.ACTION_SKIP_TO_NEXT;
            long position=PlaybackState.PLAYBACK_POSITION_UNKNOWN;
            if(duration>0){
                actions|=PlaybackState.ACTION_SEEK_TO;
                position=Math.max(0,Math.min(duration,reply.optLong("position")));
            }
            // Android extrapolates between TV updates. Correct seeks even when play/pause hasn't changed.
            float speed=(float)reply.optDouble("speed",1d);
            if(!(speed>0) || Float.isInfinite(speed))speed=1f;
            playback=new PlaybackState.Builder().setActions(actions)
                    .setState(next,position,next==PlaybackState.STATE_PLAYING?speed:0f).build();
            session.setPlaybackState(playback);
            if(!session.isActive())session.setActive(true);
            int action=legacyButton(Build.VERSION.SDK_INT,next);
            int positionInQueue=reply.optInt("queuePosition",-1);
            long revision=reply.optLong("revision",-1);
            boolean changedButton=button!=action || action!=0 &&
                    (changed || positionInQueue!=queuePosition || revision!=queueRevision);
            queueRevision=revision;
            if(changedButton)cancelButton();
            queuePosition=positionInQueue;
            button=action;
            return refresh || changedButton;
        }

        private void publishMetadata(){
            MediaMetadata.Builder data=new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_MEDIA_ID,id)
                    .putString(MediaMetadata.METADATA_KEY_TITLE,title.isEmpty()?"YourTube":title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST,author.isEmpty()?"Connected to TV":author);
            if(duration>0)data.putLong(MediaMetadata.METADATA_KEY_DURATION,duration);
            if(art!=null)data.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,art);
            metadata=data.build();
            session.setMetadata(metadata);
        }

        private void clearArt(){
            if(target!=null)images.clear(target);
            images=null;
            target=null;
            art=null;
        }

        private void loadArt(RequestManager images){
            this.images=images;
            target=new CustomTarget<Bitmap>(320,180){
                @Override public void onLoadCleared(Drawable placeholder){}
                @Override public void onResourceReady(Bitmap image,Transition<? super Bitmap> transition){
                    if(closed || target!=this)return;
                    art=image.copy(Bitmap.Config.ARGB_8888,false);
                    publishMetadata();
                    if(running!=null && route==Route.this)running.refresh();
                }
            };
            images.asBitmap().load("https://i.ytimg.com/vi/"+id+"/mqdefault.jpg").centerCrop().into(target);
        }

        @SuppressWarnings("deprecation")
        void decorate(Context app,Notification.Builder builder){
            Notification.MediaStyle style=new Notification.MediaStyle().setMediaSession(session.getSessionToken());
            if(button!=0){
                if(buttonTap==null){
                    Intent intent=new Intent(app,PhoneMediaButton.class).setAction(buttonIdentity)
                            .putExtra("token",session.getSessionToken()).putExtra("action",button);
                    buttonTap=PendingIntent.getBroadcast(app,ID+button,intent,
                            Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
                }
                boolean pause=button==1;
                builder.addAction(pause?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,
                        pause?"Pause":"Play",buttonTap);
                style.setShowActionsInCompactView(0);
            }
            builder.setContentIntent(details).setStyle(style)
                    .setContentTitle(metadata.getString(MediaMetadata.METADATA_KEY_TITLE))
                    .setContentText(metadata.getString(MediaMetadata.METADATA_KEY_ARTIST))
                    .setLargeIcon(art);
        }

        // A previously displayed play/pause button must not control a different
        // queue item that happens to share this Android media session.
        private void cancelButton(){
            if(buttonTap!=null)buttonTap.cancel();
            buttonTap=null;
        }

        void close(){
            if(closed)return;
            closed=true;
            cancelButton();
            clearArt();
            session.setActive(false);
            session.release();
            details.cancel();
        }
    }

    private Notification notification(){
        Notification.Builder builder;
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"TV controls",NotificationManager.IMPORTANCE_LOW));
            builder=new Notification.Builder(this,CHANNEL);
        }else builder=new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.yt_pref_cast).setContentTitle("YourTube")
                .setShowWhen(false).setOngoing(true).setOnlyAlertOnce(true);
        if(route!=null)route.decorate(this,builder);
        return builder.build();
    }

    private void refresh(){
        try{
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID,notification());
        }catch(SecurityException denied){
            Log.w("YourTubeCast","Cast notification update unavailable",denied);
        }
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        running=this;
        try{
            startForeground(ID,notification());
        }catch(IllegalStateException | SecurityException denied){
            Log.w("YourTubeCast","Cast notification unavailable",denied);
            stop();
            return START_NOT_STICKY;
        }
        // A disconnect can win the race with the service start.
        if(route==null || route.owner!=NearbyLink.mediaOwner())stop();
        return START_NOT_STICKY;
    }

    @SuppressWarnings("deprecation")
    private void stop(){
        running=null;
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy(){
        if(running==this)running=null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent){return null;}
}
