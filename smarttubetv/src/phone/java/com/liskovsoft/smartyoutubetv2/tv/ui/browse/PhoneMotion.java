package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.MotionEvent;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Avoid creating and running scale animators for every off-screen row on each refresh. */
final class PhoneMotion {
    private PhoneMotion() {}

    // Observer only. Android handles the click because this returns false.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private static final View.OnTouchListener PRESS=(view,event)->{
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
            // Recheck on the next press even for menus already open when Reduce motion changed.
            if(YourTubeMotion.enabled(view)!=(view.getStateListAnimator()!=null))
                YourTubeMotion.responsive(view,true);
        }
        return false; // Leave clicks, scrolling, long presses and cancellation to Android.
    };

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    static void responsive(View view){
        android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();
        fill.setCornerRadius(12*view.getResources().getDisplayMetrics().density);
        fill.setColor(0x1fffffff); // 12% white over the current surface, including thumbnails.
        android.graphics.drawable.StateListDrawable highlight=new android.graphics.drawable.StateListDrawable();
        highlight.addState(new int[]{android.R.attr.state_pressed},fill);
        highlight.addState(new int[0],new android.graphics.drawable.ColorDrawable(0));
        if(YourTubeMotion.enabled(view))highlight.setExitFadeDuration(115);
        if(android.os.Build.VERSION.SDK_INT>=23)view.setForeground(highlight);
        else {
            android.graphics.drawable.Drawable base=view.getBackground();
            if(base==null)view.setBackground(highlight);
            else view.setBackground(new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{base,highlight}));
        }
        view.setOnTouchListener(PRESS);
    }
}
