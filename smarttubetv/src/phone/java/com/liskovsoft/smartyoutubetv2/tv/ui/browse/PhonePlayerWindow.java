package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Rect;
import android.os.Build;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Objects;

import static android.view.View.GONE;
import static android.view.View.SYSTEM_UI_FLAG_FULLSCREEN;
import static android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
import static android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
import static android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
import static android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
import static android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
import static android.view.View.VISIBLE;

/** Fullscreen, gestures and transitions to the miniplayer. */
final class PhonePlayerWindow {
    private final PhoneScreen rootScreen;
    PhoneCollapse transition;

    PhonePlayerWindow(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    private int previousOrientation, previousUi;
    void restoreLocalPlayer(){
        if(rootScreen.expanded)rootScreen.queueUi.expandQueue(false);
        com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(rootScreen.host).startView(PlaybackView.class);
    }
    void returnToVideo(){
        if(rootScreen.playback!=null && rootScreen.channelHeader!=null)rootScreen.navigationUi.show(0,"");
        resetWatchScroll();
    }
    void resetWatchScroll(){
        if(rootScreen.fullScreen)fullScreen(false);
        if(rootScreen.expanded)rootScreen.queueUi.expandQueue(false);
        rootScreen.restore=rootScreen.resizeAnchor=null;
        rootScreen.scroll.scrollTo(0,0);
        rootScreen.scroll.fling(0);
    }
    void applyPlayerInsets(){
        if(rootScreen.inPip || rootScreen.fullScreen)rootScreen.setPadding(0,0,0,0);
        else rootScreen.setPadding(rootScreen.insets.left,rootScreen.insets.top,rootScreen.insets.right,rootScreen.insets.bottom);
        if(rootScreen.mini!=null)rootScreen.mini.sideInsets(rootScreen.getPaddingLeft(),rootScreen.getPaddingRight());
    }

    void immersive(){
        rootScreen.host.getWindow().getDecorView().setSystemUiVisibility(
                SYSTEM_UI_FLAG_IMMERSIVE_STICKY | SYSTEM_UI_FLAG_FULLSCREEN | SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    java.lang.ref.WeakReference<android.app.Dialog> descriptionSheet;
    void closeDescription(){
        android.app.Dialog sheet=descriptionSheet!=null?descriptionSheet.get():null;
        descriptionSheet=null;
        if(sheet!=null && sheet.isShowing())sheet.dismiss();
    }

    void fullScreen(boolean enter){
        if(rootScreen.playback==null || rootScreen.fullScreen==enter || rootScreen.inPip || (enter && rootScreen.remotePlayer))return;
        if(enter)closeDescription();
        View decor=rootScreen.host.getWindow().getDecorView();
        rootScreen.fullScreen=enter;
        rootScreen.belowVideo.setVisibility(enter?GONE:VISIBLE);
        if(enter){
            previousUi=decor.getSystemUiVisibility();
            previousOrientation=rootScreen.host.getRequestedOrientation();
            immersive();
            // An unfolded or multi-window player should fill its current window
            // without rotating the other pane or forcing a square screen sideways.
            if(Math.min(rootScreen.getWidth(),rootScreen.getHeight())<rootScreen.dp(600) && (Build.VERSION.SDK_INT<24 || !rootScreen.host.isInMultiWindowMode()))
                rootScreen.host.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }else{
            decor.setSystemUiVisibility(previousUi);
            if(rootScreen.host.getRequestedOrientation()!=previousOrientation)rootScreen.host.setRequestedOrientation(previousOrientation);
        }
        applyPlayerInsets();
        rootScreen.requestApplyInsets();
        if(rootScreen.fullButton!=null){
            rootScreen.fullButton.setImageResource(enter?R.drawable.phone_watch_exit_full:R.drawable.phone_watch_full);
            rootScreen.fullButton.setContentDescription(enter?"Exit full screen":"Full screen");
        }
        rootScreen.spacer.reveal(true);
        rootScreen.requestLayout();
    }

    int miniBottomInset(){
        return rootScreen.getPaddingBottom()+rootScreen.dp(PhoneNavigation.NAV_HEIGHT_DP)+(rootScreen.dock.getVisibility()==VISIBLE?rootScreen.dock.getHeight():0);
    }
    private boolean prepareCollapse(){
        if(transition!=null)return true;
        PhoneScreen home=PhoneScreen.browser.get();
        if(rootScreen.playback==null || rootScreen.fullScreen || rootScreen.inPip || rootScreen.remotePlayer || rootScreen.flag("hideMini")
                || home==null || home.mini==null || home.host.isFinishing() || !home.isAttachedToWindow()
                || home.getWidth()!=rootScreen.getWidth() || home.getHeight()!=rootScreen.getHeight() || home.lockPanel!=null
                || !Objects.equals(rootScreen.owner,home.owner)
                || rootScreen.videoSurface==null || rootScreen.videoSurface.getWidth()==0 || rootScreen.videoSurface.getHeight()==0
                || !com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(rootScreen.host).returnsTo(rootScreen.host,BrowseActivity.class))return false;
        Rect target=home.mini.destination(home.getWidth(),home.getHeight(),
                home.getPaddingTop()+home.dp(52),home.playerWindow.miniBottomInset());
        transition=new PhoneCollapse(home,rootScreen.videoSurface,rootScreen.spacer,rootScreen.belowVideo,target,
                rootScreen.playback::minimizeFromPhone,()->transition=null);
        return true;
    }
    boolean collapse(){
        if(!prepareCollapse())return false;
        transition.finish(true);
        return true;
    }
    void minimise(){
        if(rootScreen.fullScreen)fullScreen(false);
        else if(!collapse())rootScreen.playback.minimizeFromPhone();
    }
    // GestureDetector calls performClick in onSingleTapConfirmed.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void playerTouch(){
        PhoneGestures fullGestures=new PhoneGestures(rootScreen.host,rootScreen.spacer,rootScreen.presenter,()->rootScreen.fullScreen && !rootScreen.remotePlayer && !rootScreen.inPip);
        GestureDetector detector=new GestureDetector(rootScreen.host,new PlayerTaps(rootScreen.spacer,rootScreen::flag){
            PlaybackView initial;
            Video tapped;
            @Override void firstTap(){
                initial=rootScreen.presenter.getPlayer();
                tapped=rootScreen.presenter.getVideo();
            }
            @Override boolean sameVideo(){
                return !rootScreen.remotePlayer && !rootScreen.inPip && !rootScreen.fullScreen &&
                        initial==rootScreen.presenter.getPlayer() && tapped==rootScreen.presenter.getVideo();
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e){
                return sameVideo() && rootScreen.spacer.hasWindowFocus() && rootScreen.spacer.performClick();
            }
            @Override boolean jump(int seconds,boolean repeating){
                PlaybackView p=rootScreen.presenter.getPlayer();
                if(!sameVideo() || p==null || p.getDurationMs()<=0 || repeating && tapped!=null && tapped.isLive)return false;
                if(!repeating)rootScreen.spacer.reveal(true);
                long from=p.getPositionMs();
                long duration=p.getDurationMs();
                long target=Math.max(0,Math.min(duration,from+seconds*1000L));
                if(target==from)return false;
                p.setPositionMs(target);
                return feedback(from,target,duration);
            }
        });
        rootScreen.spacer.setOnTouchListener((v,e)->fullGestures.handle(e) || detector.onTouchEvent(e));
        rootScreen.spacer.onPull(new PhoneVideoFrame.Pull(){
            private boolean canAnimate;
            public boolean enabled(){
                canAnimate=true;
                return !rootScreen.fullScreen && !rootScreen.inPip && !rootScreen.remotePlayer && !rootScreen.flag("hideMini");
            }
            public void drag(float distance){
                if(canAnimate && (canAnimate=prepareCollapse()))transition.drag(distance);
            }
            public void finish(boolean minimize){
                if(minimize && !rootScreen.fullScreen && !rootScreen.inPip && !rootScreen.remotePlayer)minimise();
                else if(transition!=null)transition.finish(false);
            }
        });
    }
}
