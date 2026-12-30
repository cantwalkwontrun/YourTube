package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.GestureDetector;
import android.view.MotionEvent;

/** Local and cast taps share seek accumulation and hold cancellation. */
abstract class PlayerTaps extends GestureDetector.SimpleOnGestureListener{
    private final PhoneVideoFrame frame;
    private long skipped;
    interface Preferences {boolean enabled(String key);}
    private final Preferences preferences;

    PlayerTaps(PhoneVideoFrame frame,Preferences preferences){
        this.frame=frame;
        this.preferences=preferences;
    }
    @Override public boolean onDown(MotionEvent event){
        // GestureDetector calls onDoubleTapEvent(DOWN) before onDown, but may
        // consume CANCEL internally. Never carry a canceled pair into the next tap.
        doubleTap=secondDown;
        secondDown=false;
        // Relayout can briefly collapse the frame between DOWN and UP.
        // Resolve each tap on contact and never reinterpret it on release.
        boolean right=event.getX()>=frame.getWidth()/2f;
        secondRight=right;
        boolean continuation=!doubleTap && frame.showingSeek(right) && sameVideo();
        if(!doubleTap){firstRight=right;firstTap();}
        if(!continuation)skipped=0;
        if((continuation || doubleTap && firstRight==right)
                && !preferences.enabled("noTap") && !preferences.enabled("gestureNoHold")){
            int step=PhoneGestures.interval(frame.getContext())*(right?1:-1);
            frame.armSeek(()->{
                doubleTap=false; // Lifting after a hold must not add a final jump.
                return jump(step,true);
            });
        }
        return true;
    }
    abstract void firstTap();
    abstract boolean sameVideo();
    abstract boolean jump(int seconds,boolean repeating);
    boolean feedback(long from,long target,long duration){
        skipped+=target-from;
        frame.showSeek(skipped);
        return target>0 && target<duration;
    }
    private boolean doubleTap,secondDown,firstRight,secondRight;
    private float tapX,tapY;
    @Override public boolean onDoubleTapEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            secondDown=true;
            tapX=e.getX();
            tapY=e.getY();
            return true;
        }
        if(e.getPointerCount()!=1 || Math.abs(e.getX()-tapX)>PhoneUi.dp(frame.getContext(),12)
                || Math.abs(e.getY()-tapY)>PhoneUi.dp(frame.getContext(),12) || e.getActionMasked()==MotionEvent.ACTION_CANCEL)
            doubleTap=false;
        if(!doubleTap || e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
        doubleTap=false;
        if(!preferences.enabled("noTap") && firstRight==secondRight){
            int seconds=PhoneGestures.interval(frame.getContext());
            jump(secondRight?seconds:-seconds,false);
        }
        return true;
    }
}
