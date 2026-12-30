package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.*;
import android.widget.LinearLayout;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Owns drag interception, height restoration and settling for the mobile queue. */
@android.annotation.SuppressLint("ViewConstructor")
abstract class QueueDock extends LinearLayout {
    private final int slop,threshold;
    private float startX,startY;
    private boolean tracking,wasOpen,claimed,waitingForTop;
    private float downY;
    private int low,high,current,originHeight;
    private boolean snapTarget;
    private LayoutParams natural;
    private android.animation.ValueAnimator snap;

    QueueDock(android.content.Context context){
        super(context);
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        threshold=Math.max(slop*2,Math.round(40*getResources().getDisplayMetrics().density));
    }
    abstract boolean isOpen();
    abstract boolean canSwipe(float y);
    abstract void showQueue(boolean open);
    abstract int collapsedHeight();
    boolean isResizing(){return natural!=null;}
    boolean ownsDrag(){return claimed;}
    abstract int expandedHeight();
    void revealFeed(){}

    private void resize(int height){
        current=Math.max(low,Math.min(high,height));
        setLayoutParams(new LayoutParams(-1,current));
    }

    private void cancelSnap(){
        if(snap!=null){
            snap.removeAllUpdateListeners();
            snap.removeAllListeners();
            snap.cancel();
            snap=null;
        }
    }

    void finish(boolean open){
        tracking=false;
        cancelSnap();
        if(natural!=null){
            setLayoutParams(natural);
            natural=null;
            showQueue(open);
        }
    }

    void settle(boolean open){
        if(!YourTubeMotion.enabled(this)){finish(open);return;}
        snapTarget=open;
        snap=android.animation.ValueAnimator.ofInt(current,open?high:low);
        snap.setDuration(180);
        snap.setInterpolator(YourTubeMotion.SETTLE);
        snap.addUpdateListener(a->resize((int)a.getAnimatedValue()));
        snap.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator animation){finish(open);}
        });
        snap.start();
    }

    @Override protected void onDetachedFromWindow(){
        finish(wasOpen);
        super.onDetachedFromWindow();
    }

    // Raw coordinates stay stable as resizing moves the dock under the finger.
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            startX=event.getRawX();startY=event.getRawY();
            if(snap!=null){
                // Re-grab at the displayed height. A tap resumes the pending snap.
                cancelSnap();
                originHeight=current;
                wasOpen=snapTarget;
                tracking=claimed=true;
                return true;
            }
            claimed=false;
            wasOpen=isOpen();
            super.dispatchTouchEvent(event);
            downY=event.getY();
            tracking=canSwipe(downY);
            waitingForTop=wasOpen && !tracking;
            return true;
        }
        if(snap!=null || (claimed && !tracking))return true;
        if(action==MotionEvent.ACTION_POINTER_DOWN || action==MotionEvent.ACTION_CANCEL){
            tracking=waitingForTop=false;
            if(claimed){
                settle(wasOpen);
                return true;
            }
        }
        if(tracking && (action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP)){
            float dx=Math.abs(event.getRawX()-startX);
            float dy=event.getRawY()-startY;
            float travel=wasOpen?dy:-dy;
            if(!claimed && (travel<=-slop || (dx>=slop && dx>=Math.abs(dy))))tracking=false;
            if(!claimed && tracking && travel>=slop && travel>dx){
                claimed=true;
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                low=wasOpen?collapsedHeight():getVisibility()==GONE?0:getHeight();
                if(!wasOpen)showQueue(true);
                if(!isOpen()){tracking=false;return true;}
                high=Math.max(low,wasOpen?getHeight():expandedHeight());
                originHeight=wasOpen?high:low;
                natural=(LayoutParams)getLayoutParams();
                revealFeed();
            }
            if(claimed){
                resize(originHeight-Math.round(dy));
                if(action==MotionEvent.ACTION_UP){
                    tracking=false;
                    settle(travel>=threshold?!wasOpen:wasOpen);
                }
                return true;
            }
        }
        super.dispatchTouchEvent(event);
        // The list consumes the drag up to its first row. Only travel after that
        // point counts towards collapse. A reorder handle keeps its own gesture.
        if(waitingForTop && action==MotionEvent.ACTION_MOVE && canSwipe(downY)){
            waitingForTop=false;
            tracking=true;
            startX=event.getRawX();
            startY=event.getRawY();
        }
        return true;
    }
}
