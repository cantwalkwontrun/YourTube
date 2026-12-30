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
class PhonePlayerOverlay extends PhoneVideoFrame {
    private final FrameLayout chrome;
    private final AccessibilityManager accessibility;
    private int centreHeight;
    private View seekBar;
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
        seekBar=null;
        centreHeight=0;
        reveal(false);
    }

    FrameLayout castControls(View timeline) {
        seekBar=timeline;
        reveal(true);
        return chrome;
    }

    View controlsForPull() {
        chrome.animate().cancel();
        chrome.setVisibility(shown?VISIBLE:INVISIBLE);
        chrome.setAlpha(1f);
        return chrome;
    }

    static void shadeButton(View button) {
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xcc000000,0x99000000,0});
        shade.setShape(GradientDrawable.OVAL);
        shade.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        shade.setGradientRadius(button.getLayoutParams().width/2f);
        PhoneMotion.background(button,shade);
    }

    void bind(LinearLayout tools, LinearLayout centre, LinearLayout bottom) {
        seekBar=bottom.getChildAt(1);
        chrome.removeAllViews();
        centreHeight=0;
        for(int i=0;i<centre.getChildCount();i++){
            View button=centre.getChildAt(i);
            centreHeight=Math.max(centreHeight,button.getLayoutParams().height);
            if(button.isClickable())shadeButton(button);
        }
        chrome.addView(tools,new LayoutParams(-1,-2,Gravity.TOP));
        chrome.addView(centre,new LayoutParams(-2,-2,Gravity.CENTER));
        chrome.addView(bottom,new LayoutParams(-1,-2,Gravity.BOTTOM));
        reveal(true);
    }

    @Override protected void onMeasure(int width,int height){
        if(centreHeight>0 && MeasureSpec.getMode(height)==MeasureSpec.EXACTLY){
            // Reserve both 48 dp action rows. Grow the timeline target when space permits.
            float density=getResources().getDisplayMetrics().density;
            int target=Math.round(48*density);
            int available=MeasureSpec.getSize(height)-2*target-centreHeight;
            LinearLayout bottom=(LinearLayout)chrome.getChildAt(2);
            int minTrack=Math.round(22*density);
            // A short split pane with the queue open can fit one action row and the seek bar.
            // Restore the shortcuts as soon as there is room for both rows.
            boolean singleRow=MeasureSpec.getSize(height)<target+centreHeight+minTrack;
            chrome.getChildAt(0).setVisibility(singleRow?GONE:VISIBLE);
            boolean compact=available<minTrack;
            // In split screen the transport shares a row with the clock and actions.
            LinearLayout transport=(LinearLayout)chrome.getChildAt(1);
            ((LayoutParams)transport.getLayoutParams()).gravity=compact?Gravity.START:Gravity.CENTER;
            int occupied=0;
            for(int i=0;i<transport.getChildCount();i++){
                View child=transport.getChildAt(i);
                if(child instanceof android.widget.Space)child.setVisibility(compact?GONE:INVISIBLE);
                if(compact && child.getVisibility()!=GONE)occupied+=child.getLayoutParams().width;
            }
            bottom.getChildAt(0).setPaddingRelative(occupied,0,0,0);
            bottom.getChildAt(1).getLayoutParams().height=Math.min(target,Math.max(minTrack,available));
        }
        super.onMeasure(width,height);
    }

    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        if(centreHeight==0)return;
        // Avoid pushing Next underneath Speed on a short portrait video.
        View centre=chrome.getChildAt(1);
        int ideal=(chrome.getHeight()-centre.getHeight())/2;
        View bottomRow=chrome.getChildAt(2);
        int limit=bottomRow.getTop()-centre.getHeight();
        View tools=chrome.getChildAt(0);
        int y=Math.max(tools.getVisibility()==GONE?0:tools.getBottom(),Math.min(ideal,limit));
        centre.offsetTopAndBottom(y-centre.getTop());
    }

    void playing(boolean value){
        if (playing==value) return;
        playing=value;
        reveal(true);
    }

    void reveal(boolean visible) {
        shown=visible;
        // Fading controls no longer own touches, including the seek bar area.
        timeline(shown?seekBar:null);
        removeCallbacks(hide);
        setContentDescription(shown?"Hide player controls":"Show player controls");
        chrome.animate().cancel();
        if(shown) chrome.setVisibility(VISIBLE);
        if(isLaidOut() && YourTubeMotion.enabled(this)){
            chrome.animate().alpha(shown?1f:0f).setDuration(PhoneMotion.controlsDuration(shown))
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
