package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.MotionEvent;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Avoid creating and running scale animators for every off-screen row on each refresh. */
final class PhoneMotion {
    private PhoneMotion() {}

    // A drag can interrupt either the entrance fade or a previous return animation.
    static float grab(View sheet){
        sheet.animate().cancel();
        sheet.setAlpha(1f);
        return sheet.getTranslationY();
    }

    static void settle(View sheet,float target,long duration,Runnable done){
        sheet.animate().cancel();
        if(!YourTubeMotion.enabled(sheet)){
            sheet.setTranslationY(target);
            if(done!=null)done.run();
            return;
        }
        sheet.animate().translationY(target).setDuration(duration)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(done).start();
    }

    static View.OnTouchListener dragSheet(View sheet,int threshold,long duration,Runnable dismiss){
        return new View.OnTouchListener(){
            float down,offset;
            public boolean onTouch(View handle,MotionEvent event){
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        down=event.getRawY();
                        offset=grab(sheet);
                        handle.getParent().requestDisallowInterceptTouchEvent(true);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        sheet.setTranslationY(Math.max(0,offset+event.getRawY()-down));
                        break;
                    case MotionEvent.ACTION_UP:
                        if(Math.abs(event.getRawY()-down)<android.view.ViewConfiguration.get(handle.getContext()).getScaledTouchSlop())
                            handle.performClick();
                        else if(offset+event.getRawY()-down>threshold){dismiss.run();return true;}
                        settle(sheet,0,duration,null);
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        settle(sheet,0,duration,null);
                        break;
                }
                return true;
            }
        };
    }

    // Observer only. Android handles the click because this returns false.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private static View.OnTouchListener press(android.graphics.drawable.StateListDrawable highlight){
        return (view,event)->{
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                // The menu can stay open when Reduce motion changes.
                boolean enabled=YourTubeMotion.enabled(view);
                highlight.setExitFadeDuration(enabled?115:0);
                if(!enabled)highlight.jumpToCurrentState();
                if(enabled!=(view.getStateListAnimator()!=null))YourTubeMotion.responsive(view,true);
            }
            return false; // Leave clicks, scrolling, long presses and cancellation to Android.
        };
    }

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
        view.setOnTouchListener(press(highlight));
    }
}
