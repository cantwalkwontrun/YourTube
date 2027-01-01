package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.*;
import java.util.concurrent.TimeUnit;

/** Schedules profile backups with network constraints chosen for the destination. */
public final class SettingsBackupWorker extends Worker {
    public SettingsBackupWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}

    static Constraints constraints(BackupDestination destination){
        // A document provider can work offline. Only WebDAV always needs a connection.
        return new Constraints.Builder().setRequiredNetworkType(
            destination.needsNetwork()?NetworkType.CONNECTED:NetworkType.NOT_REQUIRED).build();
    }

    static void schedule(DeviceSync sync,int days){
        WorkManager manager=WorkManager.getInstance(sync.context);
        String name="settings_backup_"+sync.owner;
        if(days==0)manager.cancelUniqueWork(name);
        else manager.enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.UPDATE,
            new PeriodicWorkRequest.Builder(SettingsBackupWorker.class,days,TimeUnit.DAYS)
                .setInitialDelay(days,TimeUnit.DAYS)
                .setConstraints(constraints(new BackupDestination(sync.context,sync.owner)))
                .setInputData(new Data.Builder().putString("profile",sync.owner).build()).build());
        sync.prefs.edit().putInt("days",days).apply();
    }

    @NonNull @Override public Result doWork(){
        try{
            DeviceSync sync=DeviceSync.main(()->new DeviceSync(getApplicationContext()));
            if(!sync.owner.equals(getInputData().getString("profile")))return Result.retry();
            if(sync.prefs.getInt("days",0)==0)return Result.success();
            if(!new BackupDestination(sync.context,sync.owner).configured())return Result.failure();
            try{
                sync.backup(true);
                return Result.success();
            }catch(Exception unavailable){
                sync.prefs.edit().putBoolean("backupError",true).apply();
                return getRunAttemptCount()<3?Result.retry():Result.failure();
            }
        }catch(Exception unavailable){return Result.retry();}
    }
}
