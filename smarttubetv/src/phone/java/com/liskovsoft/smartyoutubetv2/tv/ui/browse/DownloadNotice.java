package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import com.liskovsoft.smartyoutubetv2.tv.R;


/** A silent status notification for a running download. Never prompts for permission. */
final class DownloadNotice {
    private static final String CHANNEL="yourtube.downloads";
    // Transfers are serial. A stable tagged ID also lets us clean up after process death.
    private static final int ID=1;
    private final Context app;
    private final NotificationManager manager;
    private final String title;
    private Notification.Builder builder;
    private PhoneDownloads.Stage previous;
    private int last=Integer.MIN_VALUE;
    private long posted, retryAfter;
    private boolean finished;

    static void clearPrevious(Context app){
        NotificationManager manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager==null)return;
        try{
            manager.cancel(CHANNEL,ID);
            if(Build.VERSION.SDK_INT>=23){
                for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications()){
                    if(CHANNEL.equals(n.getTag()))manager.cancel(CHANNEL,n.getId());
                }
            }
        }catch(RuntimeException ignored){/* Notification service unavailable. */}
    }

    DownloadNotice(Context context,String title){
        app=context;
        manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        this.title=title;
    }

    synchronized void update(PhoneDownloads.Stage stage,int percent){
        int value=Math.max(-1,Math.min(100,percent));
        if(finished || manager==null || (stage==previous && value==last))return;
        long now=SystemClock.elapsedRealtime();
        if(now<retryAfter)return;
        if(stage==previous && last>=0 && value>=0 && value<99 && now-posted<500)return;
        try{
            if(Build.VERSION.SDK_INT>=33 && app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    !=PackageManager.PERMISSION_GRANTED){retryAfter=now+2000;return;}
            if(Build.VERSION.SDK_INT>=24 && !manager.areNotificationsEnabled()){retryAfter=now+2000;return;}
            if(builder==null){
                if(Build.VERSION.SDK_INT>=26){
                    NotificationChannel channel=new NotificationChannel(CHANNEL,"Downloads",NotificationManager.IMPORTANCE_LOW);
                    channel.setSound(null,null);
                    channel.enableVibration(false);
                    channel.setShowBadge(false);
                    manager.createNotificationChannel(channel);
                    builder=new Notification.Builder(app,CHANNEL);
                }else{
                    builder=new Notification.Builder(app).setPriority(Notification.PRIORITY_LOW).setDefaults(0);
                }
                builder.setSmallIcon(R.drawable.phone_notification)
                        .setContentTitle("Downloading...").setContentText(title)
                        .setCategory(Notification.CATEGORY_PROGRESS).setOngoing(true)
                        .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setShowWhen(false);
            }
            builder.setContentTitle(stage==PhoneDownloads.Stage.COMBINE?"Combining audio and video…":
                    stage==PhoneDownloads.Stage.SAVE?"Saving video…":"Downloading...");
            builder.setProgress(100,Math.max(value,0),value<0).setSubText(value<0?null:value+"%");
            manager.notify(CHANNEL,ID,builder.build());
            previous=stage;last=value;
            posted=now;
        }catch(RuntimeException ignored){
            // A blocked or unavailable notification service must not interrupt the transfer.
            finish();
        }
    }

    synchronized void finish(){
        if(finished)return;
        finished=true;
        if(manager!=null && last!=Integer.MIN_VALUE){
            try{manager.cancel(CHANNEL,ID);}catch(RuntimeException ignored){}
        }
    }
}
