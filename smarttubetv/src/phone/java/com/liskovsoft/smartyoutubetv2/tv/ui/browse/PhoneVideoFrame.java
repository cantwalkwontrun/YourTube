package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.SystemClock;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Watch-page swipe shared by the local player and the TV artwork. */
class PhoneVideoFrame extends FrameLayout {
    interface Pull {
        boolean enabled();
        void drag(float distance);
        void finish(boolean minimize);
    }
    private final Rect track=new Rect();
    private final int slop;
    private final float density;
    private Pull pull;
    private View timeline;
    private float x,y,furthestPull,firstPullDistance;
    private long lastStill,firstPullTime;
    private boolean tracking,pulling;

    PhoneVideoFrame(Context context){
        super(context);
        density=getResources().getDisplayMetrics().density;
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
    }

    private final Paint cuePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private String seekLabel;
    private boolean forward,animateCue;
    private long cueStart;
    private final Runnable hideCue=()->{seekLabel=null;invalidate();};
    interface SeekHold { boolean step(); }
    private SeekHold seekHold;
    private final Runnable repeatSeek=new Runnable(){
        @Override public void run(){
            SeekHold hold=seekHold;
            if(hold!=null && isShown() && hasWindowFocus() && hold.step() && seekHold==hold)
                postDelayed(this,PhoneGestures.HOLD_INTERVAL_MS);
            else seekHold=null;
        }
    };

    boolean showingSeek(boolean right){return seekLabel!=null && forward==right;}
    void armSeek(SeekHold hold){
        seekHold=hold;
        postDelayed(repeatSeek,ViewConfiguration.getLongPressTimeout());
    }
    private void stopSeek(){
        if(seekHold!=null)removeCallbacks(repeatSeek);
        seekHold=null;
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused)stopSeek();
    }

    void showSeek(long deltaMs){
        if(deltaMs==0)return;
        forward=deltaMs>0;
        int seconds=Math.max(1,Math.round(Math.abs(deltaMs)/1000f));
        seekLabel=getResources().getQuantityString(
                com.liskovsoft.smartyoutubetv2.common.R.plurals.seconds,seconds,seconds);
        cueStart=SystemClock.uptimeMillis();
        animateCue=YourTubeMotion.enabled(this);
        removeCallbacks(hideCue);
        postDelayed(hideCue,820);
        invalidate();
    }

    // Draw over the controls without adding a touch target or changing the player layout.
    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(seekLabel==null)return;
        long elapsed=SystemClock.uptimeMillis()-cueStart;
        float opacity=animateCue?Math.min(1f,Math.max(0f,(820-elapsed)/170f)):1f;
        float side=getWidth()*.42f, height=getHeight();
        float x=forward?getWidth()-side/2:side/2, y=height/2;
        cuePaint.setColor(0xff000000);
        cuePaint.setAlpha(Math.round(125*opacity));
        float edge=forward?getWidth():0;
        canvas.drawOval(edge-side,-height*.35f,edge+side,height*1.35f,cuePaint);
        cuePaint.setColor(0xffffffff);
        float size=Math.min(10*density,Math.min(side/8,height/8));
        int direction=forward?1:-1;
        for(int i=0;i<3;i++){
            float left=x+direction*(i-1.5f)*size;
            arrow.rewind();
            arrow.moveTo(left,y-1.6f*size);
            arrow.lineTo(left+direction*size*.86f,y-size);
            arrow.lineTo(left,y-.4f*size);
            arrow.close();
            boolean bright=!animateCue || elapsed>=540 || elapsed/90%3==i;
            cuePaint.setAlpha(Math.round((bright?255:145)*opacity));
            canvas.drawPath(arrow,cuePaint);
        }
        cuePaint.setAlpha(Math.round(255*opacity));
        cuePaint.setTextAlign(Paint.Align.CENTER);
        cuePaint.setFakeBoldText(true);
        cuePaint.setTextSize(Math.min(14*getResources().getDisplayMetrics().scaledDensity,height*.21f));
        float width=cuePaint.measureText(seekLabel);
        if(width>side*.9f)cuePaint.setTextSize(cuePaint.getTextSize()*side*.9f/width);
        canvas.drawText(seekLabel,x,y+cuePaint.getTextSize(),cuePaint);
        if(animateCue && elapsed<820)postInvalidateOnAnimation();
    }

    void clearSeek(){
        stopSeek();
        removeCallbacks(hideCue);
        if(seekLabel!=null)hideCue.run();
    }

    @Override protected void onDetachedFromWindow(){
        clearSeek();
        super.onDetachedFromWindow();
    }

    void onPull(Pull listener){pull=listener;}
    void timeline(View view){timeline=view;}

    private boolean onTimeline(MotionEvent event){
        if(timeline==null || !timeline.isShown())return false;
        timeline.getDrawingRect(track);
        offsetDescendantRectToMyCoords(timeline,track);
        return track.contains((int)event.getX(),(int)event.getY());
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(seekHold!=null && (action!=MotionEvent.ACTION_MOVE || event.getPointerCount()!=1 ||
                Math.max(Math.abs(event.getRawX()-x),Math.abs(event.getRawY()-y))>slop))stopSeek();
        if(action==MotionEvent.ACTION_DOWN){
            x=event.getRawX();
            y=event.getRawY();
            lastStill=event.getEventTime();
            furthestPull=0;
            pulling=false;
            tracking=pull!=null && pull.enabled() && !onTimeline(event);
        }
        if(!tracking)return super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_CANCEL || event.getPointerCount()!=1){
            tracking=false;
            if(!pulling)return super.dispatchTouchEvent(event);
            pulling=false;
            pull.finish(false);
            return true;
        }
        float dx=Math.abs(event.getRawX()-x);
        float dy=event.getRawY()-y;
        if(!pulling && (action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP)){
            if(Math.max(dx,Math.abs(dy))<=slop){
                lastStill=event.getEventTime();
            }else if(dy < -slop || dx > dy*1.35f){
                tracking=false;
                return super.dispatchTouchEvent(event);
            }else if(dy>slop && dy>=dx){
                // Let a slightly diagonal start settle before cancelling a button or tap.
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                pulling=true;
                firstPullDistance=dy;
                firstPullTime=event.getEventTime();
            }
        }
        if(action==MotionEvent.ACTION_UP)tracking=false;
        if(!pulling){
            super.dispatchTouchEvent(event);
            return true;
        }
        furthestPull=Math.max(furthestPull,dy);
        pull.drag(Math.max(0,dy));
        if(action==MotionEvent.ACTION_UP){
            pulling=false;
            float threshold=Math.max(32*density,Math.min(46*density,getHeight()*.20f));
            // A stationary hold may send no MOVE events. Also consider velocity after crossing slop.
            long now=event.getEventTime();
            float speed=.45f*density;
            boolean flick=dy>=24*density && (dy>=speed*(now-lastStill) ||
                    (now>firstPullTime && dy-firstPullDistance>=speed*(now-firstPullTime)));
            boolean reversed=furthestPull-dy>Math.max(16*density,furthestPull*.25f);
            pull.finish(!reversed && dy>=dx && (dy>=threshold || flick));
        }
        return true;
    }
}
