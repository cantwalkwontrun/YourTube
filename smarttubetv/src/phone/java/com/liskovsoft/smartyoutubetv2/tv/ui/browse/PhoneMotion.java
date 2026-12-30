package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.animation.StateListAnimator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.StateSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;

/** Avoid creating and running scale animators for every off-screen row on each refresh. */
final class PhoneMotion {
    static void revealIfPending(View view){
        view.setVisibility(View.INVISIBLE);
        view.postDelayed(()->{
            if(view.getParent()==null || view.getVisibility()!=View.INVISIBLE)return;
            view.setVisibility(View.VISIBLE);
            if(YourTubeMotion.enabled(view)){
                view.setAlpha(0f);
                view.animate().alpha(1f).setDuration(120).start();
            }
        },220);
    }


    static int controlsDuration(boolean showing){return showing?140:200;}

    private PhoneMotion() {}

    // A drag can interrupt either the entrance fade or a previous return animation.
    static float grab(View sheet){
        sheet.animate().cancel();
        sheet.setAlpha(1f);
        return sheet.getTranslationY();
    }

    static void settle(View sheet,float target,long duration,Runnable done){
        // A release can arrive before the entrance fade has finished.
        float from=grab(sheet);
        if(Math.abs(from-target)<1f || !YourTubeMotion.enabled(sheet)){
            sheet.setTranslationY(target);
            if(done!=null)done.run();
            return;
        }
        sheet.animate().translationY(target).setDuration(duration)
                .setInterpolator(YourTubeMotion.SETTLE)
                .withEndAction(done).start();
    }

    static View.OnTouchListener dragSheet(ViewGroup sheet,int threshold,long duration,Runnable dismiss){
        // Grip and header share this listener. Splitting turns a second finger
        // on the other handle into a fresh DOWN, replacing the first drag.
        sheet.setMotionEventSplittingEnabled(false);
        return new View.OnTouchListener(){
            float down,offset;
            boolean cancelled;
            public boolean onTouch(View handle,MotionEvent event){
                if(cancelled && event.getActionMasked()!=MotionEvent.ACTION_DOWN)return true;
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        cancelled=false;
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
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL:
                        // A different finger can have a much larger Y without dragging.
                        cancelled=true;
                        settle(sheet,0,duration,null);
                        break;
                }
                return true;
            }
        };
    }

    private static final int[] PRESSED={android.R.attr.state_enabled,android.R.attr.state_pressed};
    private static final int[] FOCUSED={android.R.attr.state_enabled,android.R.attr.state_focused};
    private static final ColorStateList CHOICE_FILL=new ColorStateList(new int[][]{
            {android.R.attr.state_enabled,android.R.attr.state_selected},
            {android.R.attr.state_enabled,android.R.attr.state_checked},
            StateSet.WILD_CARD
    },new int[]{0x1affffff,0x1affffff,Color.TRANSPARENT});

    private static final class Highlight extends StateListDrawable
            implements View.OnTouchListener, View.OnFocusChangeListener {
        private final View.OnFocusChangeListener previousFocus;
        private StateListAnimator scale;

        Highlight(View view){
            previousFocus=view.getOnFocusChangeListener();
            float density=view.getResources().getDisplayMetrics().density;
            GradientDrawable press=new GradientDrawable();
            // A light surface wash follows the finger. Only keyboard focus needs a ring.
            press.setCornerRadius((view instanceof TextView?8:12)*density);
            press.setColor(view instanceof android.widget.ImageView?0x20ffffff:YourTubeAppearance.PRESS_OVERLAY);
            // Leave thumbnails and the Home wordmark unobscured while navigating by keyboard.
            GradientDrawable focus=new GradientDrawable();
            focus.setCornerRadius(12*density);
            focus.setStroke(Math.max(1,Math.round(2*density)),0xff919191);
            Drawable idle;
            if(view instanceof TextView){
                // Keep the chosen menu row visible when focus moves to another option.
                GradientDrawable choice=new GradientDrawable();
                choice.setCornerRadius(12*density);
                choice.setColor(CHOICE_FILL);
                focus.setColor(CHOICE_FILL);
                idle=choice;
            }else{
                focus.setColor(Color.TRANSPARENT);
                idle=new ColorDrawable(Color.TRANSPARENT);
            }
            addState(PRESSED,press);
            addState(FOCUSED,focus);
            addState(StateSet.WILD_CARD,idle);
        }

        private void refreshMotion(View view,boolean touch){
            // Check on interaction instead of for every off-screen row. An open menu
            // can survive a change to Reduce motion.
            boolean enabled=YourTubeMotion.enabled(view);
            setExitFadeDuration(enabled?150:0);
            if(!enabled){
                jumpToCurrentState();
                if(scale!=null && scale==view.getStateListAnimator())YourTubeMotion.responsive(view,true);
                scale=null;
            }else if(touch && !(view instanceof TextView) && previousFocus==null && view.getStateListAnimator()==null){
                // Custom focus handlers (e.g. the Home wordmark) already animate scale.
                YourTubeMotion.responsive(view,true);
                scale=view.getStateListAnimator();
            }
        }

        @Override public void onFocusChange(View view,boolean focused){
            refreshMotion(view,false);
            if(previousFocus!=null)previousFocus.onFocusChange(view,focused);
        }

        @android.annotation.SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouch(View view,MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)refreshMotion(view,true);
            return false; // Android owns clicks, scrolling, long presses and cancellation.
        }
    }

    // Before API 23 the focus highlight shares the background layer.
    static void background(View view,Drawable base){
        if(Build.VERSION.SDK_INT<23 && view.getOnFocusChangeListener() instanceof Highlight){
            Drawable highlight=(Highlight)view.getOnFocusChangeListener();
            view.setBackground(null);
            base=new LayerDrawable(new Drawable[]{base,highlight});
        }
        view.setBackground(base);
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    static void responsive(View view){
        if(view.getOnFocusChangeListener() instanceof Highlight)return;
        Highlight highlight=new Highlight(view);
        Drawable base=Build.VERSION.SDK_INT>=23?view.getForeground():view.getBackground();
        Drawable result=highlight;
        if(base!=null){
            // Detach first so replacing the drawable won't clear the layer's callback.
            if(Build.VERSION.SDK_INT>=23)view.setForeground(null);
            else view.setBackground(null);
            LayerDrawable layers=new LayerDrawable(new Drawable[]{base,highlight});
            if(Build.VERSION.SDK_INT>=23)layers.setPaddingMode(LayerDrawable.PADDING_MODE_STACK);
            result=layers;
        }
        if(Build.VERSION.SDK_INT>=23)view.setForeground(result);
        else view.setBackground(result);
        view.setOnFocusChangeListener(highlight);
        view.setOnTouchListener(highlight);
        view.setFocusable(true);
    }
}
