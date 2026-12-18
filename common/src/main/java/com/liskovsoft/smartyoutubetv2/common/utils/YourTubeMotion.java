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

/** Render-only transitions. Focus and D-pad actions are always applied immediately. */
public final class YourTubeMotion {
    private static final DecelerateInterpolator EASE=new DecelerateInterpolator(1.5f);
    private YourTubeMotion() {}

    private static boolean enabled(View view) {
        if (YourTubeAppearance.get(view.getContext()).reduceMotion) return false;
        if (Build.VERSION.SDK_INT>=26) return ValueAnimator.areAnimatorsEnabled();
        return Settings.Global.getFloat(view.getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f;
    }

    private static ObjectAnimator scale(float target,long duration) {
        ObjectAnimator animation=ObjectAnimator.ofPropertyValuesHolder((Object)null,
                PropertyValuesHolder.ofFloat(View.SCALE_X,target),
                PropertyValuesHolder.ofFloat(View.SCALE_Y,target));
        animation.setInterpolator(EASE);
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
        states.addState(new int[]{android.R.attr.state_pressed},scale(.982f,65));
        states.addState(new int[]{card?android.R.attr.state_selected:android.R.attr.state_focused},
                scale(card?1.022f:1.012f,135));
        states.addState(new int[0],scale(1f,105));
        view.setStateListAnimator(states);
    }

    public static void enter(View view,int liftPx) {
        view.animate().cancel();
        if (!enabled(view)) {
            view.setTranslationY(0);
            view.setAlpha(1f);
            return;
        }
        view.setAlpha(.55f);
        view.setTranslationY(liftPx);
        view.animate().alpha(1f).translationY(0f).setDuration(155).setInterpolator(EASE).start();
    }

    public static void select(View chip) {
        if (!enabled(chip)) {
            chip.animate().cancel();
            chip.setScaleX(1f);
            chip.setScaleY(1f);
            return;
        }
        chip.setScaleX(.93f);
        chip.setScaleY(.93f);
        chip.animate().scaleX(1f).scaleY(1f).setDuration(120).setInterpolator(EASE).start();
    }
}
