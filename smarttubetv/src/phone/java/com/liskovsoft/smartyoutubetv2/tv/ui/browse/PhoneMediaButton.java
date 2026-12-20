package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.MediaSession;

/** Explicit, non-exported fallback for Android versions that display notification actions. */
public final class PhoneMediaButton extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        MediaSession.Token token=intent.getParcelableExtra("token");
        if(token==null)return;
        MediaController.TransportControls controls=new MediaController(context,token).getTransportControls();
        switch(intent.getIntExtra("action",-1)){
            case 0: controls.skipToPrevious();break;
            case 1: controls.pause();break;
            case 2: controls.play();break;
            case 3: controls.skipToNext();break;
        }
    }
}
