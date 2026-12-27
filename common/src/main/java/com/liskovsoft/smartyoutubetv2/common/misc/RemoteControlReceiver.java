package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

public class RemoteControlReceiver extends BroadcastReceiver {
    private static final String TAG = RemoteControlReceiver.class.getSimpleName();

    static boolean restoresListener(String action) {
        return Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) ||
                Intent.ACTION_BOOT_COMPLETED.equals(action) ||
                (android.os.Build.VERSION.SDK_INT >= 24 && Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) ||
                Intent.ACTION_SCREEN_ON.equals(action) ||
                Intent.ACTION_TIME_CHANGED.equals(action) ||
                Intent.ACTION_TIMEZONE_CHANGED.equals(action) ||
                Intent.ACTION_POWER_CONNECTED.equals(action) ||
                Intent.ACTION_SHUTDOWN.equals(action) ||
                Intent.ACTION_REBOOT.equals(action) ||
                "android.intent.action.QUICKBOOT_POWERON".equals(action) ||
                "com.htc.intent.action.QUICKBOOT_POWERON".equals(action) ||
                "android.intent.action.ACTION_BOOT_COMPLETED".equals(action);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !restoresListener(intent.getAction())) return;
        Log.d(TAG, "Initializing remote control listener...");

        // Fix unload from the memory on some devices?
        // NOTE: Starting from Android 12 (api 31) foreground service with type 'connectedDevice' not supported
        // Use 'mediaPlayback' type instead
        try {
            Utils.updateRemoteControlService(context);
        } catch (Exception e) {
            // ForegroundServiceStartNotAllowedException: startForegroundService() not allowed due to mAllowStartForeground false (Android 12)
            e.printStackTrace();
        }
    }
}
