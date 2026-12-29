package com.liskovsoft.smartyoutubetv2.common.utils;

import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** Render-only transitions. Focus and D-pad actions are always applied immediately. */
public final class YourTubeMotion {
    // The same curve as the player collapse. Reuse it for focus, slides and sheet returns.
    public static final Interpolator SETTLE=Build.VERSION.SDK_INT>=21
            ? new PathInterpolator(.2f,0f,.15f,1f) : new DecelerateInterpolator(1.5f);
    private static final float ENTRY_ALPHA=.70f, SELECTION_SCALE=.96f;
    private YourTubeMotion() {}

    public static boolean enabled(View view) {
        if (YourTubeAppearance.get(view.getContext()).reduceMotion) return false;
        if (Build.VERSION.SDK_INT>=26) return ValueAnimator.areAnimatorsEnabled();
        return Settings.Global.getFloat(view.getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f;
    }

    private static ObjectAnimator scale(float target,long duration) {
        ObjectAnimator animation=ObjectAnimator.ofPropertyValuesHolder((Object)null,
                PropertyValuesHolder.ofFloat(View.SCALE_X,target),
                PropertyValuesHolder.ofFloat(View.SCALE_Y,target));
        animation.setInterpolator(SETTLE);
        animation.setDuration(duration);
        return animation;
    }

    public static void responsive(View view,boolean card) {
        if (Build.VERSION.SDK_INT<21) return;
        if (!enabled(view)) {
            view.setStateListAnimator(null);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        StateListAnimator states=new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_enabled,android.R.attr.state_pressed},scale(.985f,80));
        states.addState(new int[]{android.R.attr.state_enabled,card?android.R.attr.state_selected:android.R.attr.state_focused},
                scale(card?1.022f:1.012f,150));
        states.addState(new int[0],scale(1f,120));
        view.setStateListAnimator(states);
    }

    public static void enter(View view,int liftPx) {
        view.animate().cancel();
        if (!enabled(view)) {
            view.setTranslationY(0);
            view.setAlpha(1f);
            return;
        }
        // A second bind can land halfway through the lift. Continue from the rendered
        // frame instead of dimming the content and jumping back to the starting offset.
        float alpha=view.getAlpha();
        if (alpha<ENTRY_ALPHA || alpha>=1f) {
            view.setAlpha(ENTRY_ALPHA);
            view.setTranslationY(liftPx);
        }
        view.animate().alpha(1f).translationY(0f)
                .setDuration(remainingDuration(view.getAlpha(),ENTRY_ALPHA,180)).setInterpolator(SETTLE).start();
    }

    /** Positive distance enters from the end, negative returns from the start. Tabs fade in place. */
    public static void page(View view,int distancePx) {
        view.animate().cancel();
        if (!enabled(view)) {
            view.setTranslationX(0);
            view.setAlpha(1f);
            return;
        }
        boolean rtl=view.getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        view.setTranslationX(rtl ? -distancePx : distancePx);
        view.setAlpha(distancePx==0 ? .78f : .56f);
        view.animate().translationX(0).alpha(1f).setDuration(distancePx==0 ? 145 : 215)
                .setInterpolator(SETTLE).start();
    }

    public static void select(View chip) {
        if (!enabled(chip)) {
            chip.animate().cancel();
            chip.setScaleX(1f);
            chip.setScaleY(1f);
            return;
        }
        float scale=chip.getScaleX();
        if (scale<SELECTION_SCALE || scale>=1f) {
            chip.setScaleX(SELECTION_SCALE);
            chip.setScaleY(SELECTION_SCALE);
        }
        chip.animate().scaleX(1f).scaleY(1f)
                .setDuration(remainingDuration(chip.getScaleX(),SELECTION_SCALE,140)).setInterpolator(SETTLE).start();
    }

    private static long remainingDuration(float current,float start,int duration) {
        return Math.round(duration*Math.sqrt((1f-current)/(1f-start)));
    }
}
