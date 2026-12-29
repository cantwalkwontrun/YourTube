package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.animation.ObjectAnimator;
import android.widget.ImageView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Drag feedback is independent of whether a network refresh is allowed. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class HomePull extends FrameLayout {
    interface Home {
        boolean visible();
        boolean loading();
        default boolean handleOfflinePull(){return false;}
        void reload();
        default int tab(){return -1;}
        int tabCount();
        default void selectTab(int target){}
    }

    static final class Cooldown {
        private long next;
        boolean start(long now) {
            if(now<next) return false;
            next=now+10_000L;
            return true;
        }
    }

    // Keep the cooldown across rotations and navigation. Accessed only on the UI thread.
    private static final Cooldown SESSION=new Cooldown();
    private final Cooldown cooldown;
    private final ScrollView scroll;
    private final Home home;
    private final ImageView arrow;
    private final ObjectAnimator spin;
    private final int slop;
    private final float threshold;
    private float x,y;
    private int startTab=-1;
    private boolean swiping,checkingRail;
    private boolean eligible,dragging,refreshing;
    private long started;
    private final Runnable hide=this::finishRefresh;

    HomePull(ScrollView scroll,Home home){this(scroll,home,SESSION);}
    HomePull(ScrollView scroll,Home home,Cooldown cooldown){
        super(scroll.getContext());
        this.home=home;
        this.scroll=scroll;
        this.cooldown=cooldown;
        slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
        float density=getResources().getDisplayMetrics().density;
        threshold=96*density;
        arrow=new ImageView(getContext());
        arrow.setImageResource(R.drawable.yt_action_refresh);
        arrow.setContentDescription("Pull to refresh Home");
        arrow.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        arrow.setVisibility(GONE);
        int inset=Math.round(11*density);
        arrow.setPadding(inset,inset,inset,inset);
        int size=Math.round(48*density);
        addView(arrow,new LayoutParams(size,size,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        spin=ObjectAnimator.ofFloat(arrow,View.ROTATION,0f,360f);
        spin.setDuration(850);
        spin.setRepeatCount(ObjectAnimator.INFINITE);
        spin.setInterpolator(new android.view.animation.LinearInterpolator());
        addView(scroll,new LayoutParams(-1,-1));
    }

    // Follow the initial touch through translated and scrolled containers. A
    // Profile row can move in the physical scroll direction regardless of RTL.
    private static boolean railCanScroll(ViewGroup parent,float x,float y,int direction){
        x+=parent.getScrollX();
        y+=parent.getScrollY();
        for(int i=parent.getChildCount()-1;i>=0;i--){
            View child=parent.getChildAt(i);
            if(child.getVisibility()!=VISIBLE)continue;
            float localX=x-child.getX(),localY=y-child.getY();
            if(localX<0 || localY<0 || localX>=child.getWidth() || localY>=child.getHeight())continue;
            if(child instanceof HorizontalScrollView)return child.canScrollHorizontally(direction);
            return child instanceof ViewGroup && railCanScroll((ViewGroup)child,localX,localY,direction);
        }
        return false;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                eligible=home.visible() && !scroll.canScrollVertically(-1);
                x=event.getX();y=event.getY();
                checkingRail=true;
                float edge=threshold/4;
                startTab=x>edge && x<getWidth()-edge && !refreshing && home.tabCount()>1?home.tab():-1;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy=event.getY()-y, dx=Math.abs(event.getX()-x);
                if(checkingRail){
                    if(dx>slop && dx>Math.abs(dy)*1.6f){
                        checkingRail=eligible=false;
                        if(railCanScroll(this,x,y,event.getX()<x?1:-1)){
                            // Keep this gesture on the row, including a diagonal
                            // first move that the vertical ScrollView could claim.
                            startTab=-1;
                            scroll.requestDisallowInterceptTouchEvent(true);
                            return false;
                        }
                        // A Profile opened from the header has no tab index.
                        // Its horizontal lists still own diagonal swipes.
                        if(startTab<0)return false;
                        swiping=true;
                        scroll.animate().cancel();
                        scroll.setTranslationY(0);
                        return true;
                    }
                    if(Math.abs(dy)>slop){checkingRail=false;startTab=-1;}
                }
                if(!eligible) break;
                if(dy < -slop || dx>Math.max(slop,dy) || scroll.canScrollVertically(-1) || !home.visible()){
                    eligible=false;
                }else if(dy>slop){
                    dragging=true;
                    if(!refreshing)scroll.animate().cancel();
                    scroll.setTranslationX(0);
                    return true;
                }
                break;
            default: checkingRail=eligible=false;startTab=-1;
        }
        return false;
    }

    // Intercepted scroll gestures only. Taps go to the child controls.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e){
        if(swiping){
            float dx=e.getX()-x;
            int step=dx<0?1:-1;
            int count=home.tabCount();
            boolean allowed=count>1 && startTab>=0 && startTab<count && home.tab()==startTab;
            // Wrap visible positions so hidden and reordered tabs follow the navigation bar.
            int delta=getLayoutDirection()==LAYOUT_DIRECTION_RTL?-step:step;
            int target=allowed?(startTab+delta+count)%count:-1;
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1){
                if(allowed && YourTubeMotion.enabled(this))
                    scroll.setTranslationX(dx*.25f);
                else scroll.setTranslationX(0);
                return true;
            }
            swiping=false;
            startTab=-1;
            boolean change=allowed && e.getActionMasked()==MotionEvent.ACTION_UP
                && Math.abs(dx)>=threshold*.75f && Math.abs(dx)>Math.abs(e.getY()-y)*1.4f;
            if(change)home.selectTab(target);
            scroll.animate().cancel();
            if(YourTubeMotion.enabled(this)){
                if(change)scroll.setTranslationX(Math.copySign(threshold*.4f,-dx));
                scroll.animate().translationX(0).setDuration(185)
                    .setInterpolator(YourTubeMotion.SETTLE).start();
            }else scroll.setTranslationX(0);
            return true;
        }
        // The spinner exposes a strip above the translated ScrollView with no touch target.
        if(!dragging && eligible){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)return true;
            onInterceptTouchEvent(e);
            return true;
        }
        if(!dragging)return super.onTouchEvent(e);
        float distance=Math.max(0,e.getY()-y);
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1){
            if(refreshing)return true;
            float progress=Math.min(1f,distance/threshold);
            float offset=Math.min(distance*.5f,threshold*.85f);
            scroll.setTranslationY(offset);
            arrow.setVisibility(VISIBLE);
            arrow.setAlpha(progress);
            arrow.setTranslationY((offset-threshold*.5f)*.5f);
            if(YourTubeMotion.enabled(this))arrow.setRotation((progress-1f)*250);

            return true;
        }
        dragging=eligible=false;
        boolean released=e.getActionMasked()==MotionEvent.ACTION_UP && distance>=threshold && home.visible();
        if(released && home.handleOfflinePull()){
            reset();
            return true;
        }
        if(refreshing)return true;
        if(released && !home.loading() && cooldown.start(SystemClock.elapsedRealtime())){
            started=SystemClock.elapsedRealtime();
            refreshing=true;
            arrow.setVisibility(VISIBLE);
            arrow.setContentDescription("Refreshing Home");
            arrow.setAlpha(1f);
            if(YourTubeMotion.enabled(this)){
                arrow.animate().translationY(0).setDuration(175).start();
                spin.start();
            }else arrow.setTranslationY(0);
            settle(threshold*.5f);
            home.reload();
        } else reset();
        return true;
    }

    private void settle(float offset){
        scroll.animate().cancel();
        if(scroll.getTranslationY()==offset)return;
        if(YourTubeMotion.enabled(this))
            scroll.animate().translationY(offset).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).setDuration(175).start();
        else scroll.setTranslationY(offset);
    }

    void complete(){
        if(refreshing)postDelayed(hide,Math.max(0,350-(SystemClock.elapsedRealtime()-started)));
    }

    void reset(){
        checkingRail=dragging=eligible=swiping=false;
        startTab=-1;
        scroll.setTranslationX(0);
        finishRefresh();
    }

    // A second drag can already be in progress when the previous refresh finishes.
    private void finishRefresh(){
        removeCallbacks(hide);
        refreshing=false;
        spin.cancel();
        arrow.animate().cancel();
        arrow.setVisibility(GONE);
        arrow.setRotation(0);
        arrow.setContentDescription("Pull to refresh Home");
        if(dragging){
            scroll.animate().cancel();
            scroll.setTranslationY(0);
        }else settle(0);
    }

    @Override protected void onDetachedFromWindow(){
        reset();
        scroll.animate().cancel();
        scroll.setTranslationY(0);
        super.onDetachedFromWindow();
    }
}
