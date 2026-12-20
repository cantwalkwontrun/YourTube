package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;

/** Drag feedback is independent of whether a network refresh is allowed. */
final class HomePull extends FrameLayout {
    interface Home {
        boolean visible();
        boolean loading();
        void reload();
        default int tab(){return -1;}
        default int tabCount(){return 4;}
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
    private final LoadingLogo logo;
    private final int slop;
    private final float threshold;
    private float x,y;
    private int startTab=-1;
    private boolean swiping;
    private boolean eligible,dragging,refreshing;
    private long started;
    private final Runnable hide=this::reset;

    HomePull(ScrollView scroll,Home home){this(scroll,home,SESSION);}
    HomePull(ScrollView scroll,Home home,Cooldown cooldown){
        super(scroll.getContext());
        this.home=home;
        this.scroll=scroll;
        this.cooldown=cooldown;
        slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
        float density=getResources().getDisplayMetrics().density;
        threshold=96*density;
        logo=new LoadingLogo(getContext());
        logo.setContentDescription("Refreshing Home");
        logo.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        logo.setVisibility(GONE);
        addView(logo,new LayoutParams(Math.round(34*density),Math.round(48*density),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        addView(scroll,new LayoutParams(-1,-1));
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                eligible=home.visible() && !refreshing && !scroll.canScrollVertically(-1);
                x=event.getX();y=event.getY();
                float edge=threshold/4;
                startTab=x>edge && x<getWidth()-edge && !refreshing?home.tab():-1;
                break;
            case MotionEvent.ACTION_MOVE:
                float dy=event.getY()-y, dx=Math.abs(event.getX()-x);
                if(startTab>=0){
                    if(dx>slop && dx>Math.abs(dy)*1.6f){
                        eligible=false;
                        swiping=true;
                        scroll.animate().cancel();
                        return true;
                    }
                    if(Math.abs(dy)>slop)startTab=-1;
                }
                if(!eligible) break;
                if(dy < -slop || dx>Math.max(slop,dy) || scroll.canScrollVertically(-1) || !home.visible()){
                    eligible=false;
                }else if(dy>slop){
                    dragging=true;
                    scroll.animate().cancel();
                    return true;
                }
                break;
            default: eligible=false;startTab=-1;
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e){
        if(swiping){
            float dx=e.getX()-x;
            int target=startTab+(dx<0?1:-1);
            boolean allowed=target>=0 && target<home.tabCount() && home.tab()==startTab;
            if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1){
                if(allowed && com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(this))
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
            if(com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(this)){
                if(change)scroll.setTranslationX(Math.copySign(threshold*.4f,-dx));
                scroll.animate().translationX(0).setDuration(165)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            }else scroll.setTranslationX(0);
            return true;
        }
        if(!dragging)return super.onTouchEvent(e);
        float distance=Math.max(0,e.getY()-y);
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1){
            scroll.setTranslationY(Math.min(distance*.5f,threshold*.85f));
            return true;
        }
        dragging=eligible=false;
        if(e.getActionMasked()==MotionEvent.ACTION_UP && distance>=threshold && home.visible()
                && !home.loading() && cooldown.start(SystemClock.elapsedRealtime())){
            started=SystemClock.elapsedRealtime();
            refreshing=true;
            logo.setVisibility(VISIBLE);
            settle(threshold*.5f);
            home.reload();
        } else settle(0);
        return true;
    }

    private void settle(float offset){
        scroll.animate().cancel();
        if(scroll.getTranslationY()==offset)return;
        if(com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(this))
            scroll.animate().translationY(offset).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).setDuration(175).start();
        else scroll.setTranslationY(offset);
    }

    void complete(){
        if(refreshing)postDelayed(hide,Math.max(0,350-(SystemClock.elapsedRealtime()-started)));
    }

    void reset(){
        removeCallbacks(hide);
        refreshing=dragging=eligible=swiping=false;
        startTab=-1;
        scroll.setTranslationX(0);
        logo.setVisibility(GONE);
        settle(0);
    }

    @Override protected void onDetachedFromWindow(){
        reset();
        scroll.animate().cancel();
        scroll.setTranslationY(0);
        super.onDetachedFromWindow();
    }
}
