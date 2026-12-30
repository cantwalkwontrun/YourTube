package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.KeyguardManager;
import android.graphics.Rect;
import android.os.Build;
import android.os.PowerManager;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;

import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;

/** Coordinates picture-in-picture, keyguard interruptions and background playback. */
final class PhonePlaybackLifecycle {
    private final PhoneScreen rootScreen;
    private java.lang.ref.WeakReference<PlaybackView> lockedPlayer;
    private final PhoneMini.MiniPipSession miniPip=new PhoneMini.MiniPipSession();

    PhonePlaybackLifecycle(PhoneScreen screen){
        rootScreen=screen;
    }

    void focusChanged(boolean focused){
        if(locked(rootScreen.host))rememberLockedPlayer();
        else if(focused)lockedPlayer=null;
    }

    boolean homeMode(int mode){
        return rootScreen.options.player.effectiveBackgroundMode()==mode &&
                rootScreen.options.player.effectiveShortcut(GeneralData.instance(rootScreen.host))!=GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK;
    }
    static boolean leave(Activity host){
        // Changing focus to the other pane is not a request to collapse this one.
        if(Build.VERSION.SDK_INT>=24 && host.isInMultiWindowMode() && !host.isInPictureInPictureMode())return false;
        PhoneScreen screen=PhoneScreen.find(host);
        if(screen!=null && screen.playbackLifecycle.retainingPlayer())return false;
        if(screen!=null && locked(host)){
            screen.playbackLifecycle.rememberLockedPlayer();
            return false;
        }
        if(screen==null || Build.VERSION.SDK_INT<26 || screen.inPip || NearbyLink.casting()
            || !host.getPackageManager().hasSystemFeature("android.software.picture_in_picture"))return false;
        if(!screen.playbackLifecycle.homeMode(PlayerData.BACKGROUND_MODE_PIP))return false;
        PlaybackView player=screen.presenter.getPlayer();
        if(player==null || !player.isEngineInitialized() || !player.getPlayWhenReady()
            || screen.mini!=null && screen.mini.getVisibility()!=VISIBLE)return false;
        try{
            android.app.PictureInPictureParams.Builder params=new android.app.PictureInPictureParams.Builder()
                .setAspectRatio(new android.util.Rational(16,9));
            Rect bounds=new Rect();
            View source=screen.mini!=null?screen.mini.pictureView():screen.videoSurface;
            if(source!=null && source.getGlobalVisibleRect(bounds))params.setSourceRectHint(bounds);
            boolean entered=host.enterPictureInPictureMode(params.build());
            if(entered)pip(host,true);
            return entered;
        }catch(IllegalStateException|IllegalArgumentException|SecurityException ignored){return false;}
    }
    static void pip(Activity host,boolean enabled){
        PhoneScreen screen=PhoneScreen.find(host);
        if(screen==null)return;
        screen.playbackLifecycle.lockedPlayer=null;
        screen.inPip=enabled;
        if(screen.mini!=null){
            screen.playbackLifecycle.miniPip.changed(enabled);
            screen.mini.pip(enabled);
        }
        else {
            screen.playerWindow.applyPlayerInsets();
            if(!enabled && screen.fullScreen)screen.playerWindow.immersive();
            screen.requestLayout();
        }
        screen.setVisibility(enabled?INVISIBLE:VISIBLE);
    }
    static boolean locked(Activity host){
        PowerManager power=(PowerManager)host.getSystemService(Activity.POWER_SERVICE);
        KeyguardManager guard=(KeyguardManager)host.getSystemService(Activity.KEYGUARD_SERVICE);
        return power!=null && !power.isInteractive() || guard!=null && guard.isKeyguardLocked();
    }
    private PlaybackView playingLocal(){
        if(rootScreen.inPip || miniPip.isPending() || NearbyLink.casting())return null;
        PlaybackView player=rootScreen.presenter.getPlayer();
        return player!=null && player.isEngineInitialized() && player.getPlayWhenReady()?player:null;
    }
    private void rememberLockedPlayer(){
        PlaybackView player=playingLocal();
        lockedPlayer=player==null?null:new java.lang.ref.WeakReference<>(player);
    }
    private boolean retainingPlayer(){
        PlaybackView previous=lockedPlayer==null?null:lockedPlayer.get();
        return previous!=null && previous==playingLocal();
    }
    // A notification can briefly resume us behind the keyguard and stop us after unlock.
    // Carry the lock across that one stop, only for the same still-playing local player.
    static boolean keepOnLock(Activity host){
        if(host==null || host.isFinishing() || host.isChangingConfigurations() || NearbyLink.casting())return false;
        PhoneScreen screen=PhoneScreen.find(host);
        if(locked(host)){
            if(screen!=null)screen.playbackLifecycle.rememberLockedPlayer();
            return true;
        }
        if(screen==null || screen.playbackLifecycle.lockedPlayer==null)return false;
        boolean keep=screen.playbackLifecycle.retainingPlayer();
        screen.playbackLifecycle.lockedPlayer=null;
        return keep;
    }
    static void resumed(Activity host){
        PhoneScreen screen=PhoneScreen.find(host);
        if(screen!=null){
            screen.playbackLifecycle.miniPip.resumed();
            audioOnly(screen.presenter.getPlayer(),false);
        }
    }
    private static void audioOnly(PlaybackView player,boolean hidden){
        if(player instanceof com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)
            ((com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackFragment)player).soundOnly(hidden);
    }
    static void stopped(Activity host,boolean externalLeave){
        PhoneScreen screen=PhoneScreen.find(host);
        if(screen==null || screen.mini==null || host.isChangingConfigurations() || keepOnLock(host))return;
        if(screen.playbackLifecycle.miniPip.stopped() || screen.inPip){
            screen.mini.dismissPip();
            pip(host,false);
        }else if(externalLeave && !NearbyLink.casting()){
            PlaybackView player=screen.presenter.getPlayer();
            if(player==null || !player.isEngineInitialized() || !player.isEngineBlocked())return;
            if(screen.playbackLifecycle.homeMode(PlayerData.BACKGROUND_MODE_SOUND))audioOnly(player,true);
            else {
                if(player.getVideo()!=null && player.getVideo()==screen.presenter.getVideo())screen.presenter.onPauseClicked();
                player.setPlayWhenReady(false);
            }
        }
    }
}
