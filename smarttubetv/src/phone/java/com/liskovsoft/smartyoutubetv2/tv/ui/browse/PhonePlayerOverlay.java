package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Touch controls above the existing decoder surface. All dimensions are local to the video. */
final class PhonePlayerOverlay extends FrameLayout {
    private final FrameLayout chrome;
    private final AccessibilityManager accessibility;
    private boolean shown, playing, touching;
    private final Runnable hide = () -> {
        if (playing && !touching && (isInTouchMode() || !hasFocus()) && !exploring()) reveal(false);
    };

    PhonePlayerOverlay(Context context) {
        super(context);
        accessibility=(AccessibilityManager)context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        chrome=new FrameLayout(context);
        chrome.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xd9000000,0x66000000,0,0,0x77000000,0xe6000000}));
        addView(chrome,new LayoutParams(-1,-1));
        setOnClickListener(v->reveal(!shown));
        reveal(true);
    }

    private boolean exploring(){return accessibility!=null && accessibility.isTouchExplorationEnabled();}

    void clearControls(){
        chrome.removeAllViews();
        reveal(false);
    }

    void bind(LinearLayout tools, LinearLayout centre, LinearLayout bottom) {
        chrome.removeAllViews();
        for(int i=0;i<centre.getChildCount();i++){
            View button=centre.getChildAt(i);
            if(!button.isClickable()) continue;
            GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xcc000000,0x99000000,0});
            shade.setShape(GradientDrawable.OVAL);
            shade.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            shade.setGradientRadius(button.getLayoutParams().width/2f);
            button.setBackground(shade);
        }
        // Move the labels toward the track while keeping the seek bar above them for touch.
        View info=bottom.getChildAt(0);
        View seek=bottom.getChildAt(1);
        info.setTranslationY(seek.getLayoutParams().height/4f);
        chrome.addView(tools,new LayoutParams(-1,-2,Gravity.TOP));
        chrome.addView(centre,new LayoutParams(-2,-2,Gravity.CENTER));
        chrome.addView(bottom,new LayoutParams(-1,-2,Gravity.BOTTOM));
        reveal(true);
    }

    void playing(boolean value){
        if (playing==value) return;
        playing=value;
        reveal(true);
    }

    void reveal(boolean visible) {
        shown=visible;
        removeCallbacks(hide);
        setContentDescription(shown?"Hide player controls":"Show player controls");
        chrome.animate().cancel();
        if(shown) chrome.setVisibility(VISIBLE);
        if(isLaidOut() && YourTubeMotion.enabled(this)){
            chrome.animate().alpha(shown?1f:0f).setDuration(shown?140:200)
                    .withEndAction(()->{if(!shown)chrome.setVisibility(INVISIBLE);}).start();
        }else{
            chrome.setAlpha(shown?1f:0f);
            chrome.setVisibility(shown?VISIBLE:INVISIBLE);
        }
        schedule();
    }

    private void schedule(){
        removeCallbacks(hide);
        if(shown && playing && !touching && !exploring())postDelayed(hide,3000);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){touching=true;removeCallbacks(hide);}
        boolean handled=super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){touching=false;schedule();}
        return handled;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        // Once hiding starts, a tap belongs to the player, not the fading buttons.
        return !shown || super.onInterceptTouchEvent(event);
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        schedule();
    }

    @Override protected void onDetachedFromWindow(){
        touching=false;
        removeCallbacks(hide);
        chrome.animate().cancel();
        chrome.setAlpha(shown?1f:0f);
        chrome.setVisibility(shown?VISIBLE:INVISIBLE);
        super.onDetachedFromWindow();
    }
}
