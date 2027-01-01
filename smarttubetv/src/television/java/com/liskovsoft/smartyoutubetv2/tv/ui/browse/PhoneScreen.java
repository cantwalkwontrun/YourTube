package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.Activity;
/** TV builds use local playback. Mobile-only dialog and listener hooks may return null. */
public final class PhoneScreen {
    public static com.liskovsoft.smartyoutubetv2.common.app.views.AppDialogView dialog(Activity a) { return null; }
    public static void chat(Activity host,com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver chat) {}
    public static boolean localMediaAllowed(){return true;}
    public static Runnable listenForRouteLoss(android.content.Context context,Runnable pause){return null;}
    public static Runnable media(android.content.Context context,android.support.v4.media.session.MediaSessionCompat session) {
        return null;
    }
    public static boolean open(Activity host) { return false; }
    public static boolean leave(Activity host){return false;}
    public static void pip(Activity host,boolean active){}
    public static boolean keepOnLock(Activity host){return false;}
    public static void resumed(Activity host){}
    public static void stopped(Activity host,boolean externalLeave){}
    public static boolean back(Activity host) { return false; }
}