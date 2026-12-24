package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.animation.ValueAnimator;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.widget.CompoundButton;

/** Compact player switch with a full-size touch target and native checked semantics. */
final class PhoneAutoplay extends CompoundButton {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path play = new Path();
    private ValueAnimator motion;
    private float position;

    PhoneAutoplay(Context context) {
        super(context, null, 0);
        setButtonDrawable(null);
        setBackground(null);
        setClickable(true);
        setFocusable(true);
        play.moveTo(-2.5f, -5);
        play.lineTo(5, 0);
        play.lineTo(-2.5f, 5);
        play.close();
    }

    @Override public CharSequence getAccessibilityClassName() {
        return android.widget.Switch.class.getName();
    }

    @Override public void setChecked(boolean checked) {
        if (checked == isChecked()) return;
        super.setChecked(checked);
        if (motion != null) motion.cancel();
        float target = isChecked() ? 1 : 0;
        if (!isLaidOut() || !isShown() || !YourTubeMotion.enabled(this)) {
            position = target;
            invalidate();
            return;
        }
        motion = ValueAnimator.ofFloat(position, target);
        motion.setDuration(150);
        motion.addUpdateListener(a -> {
            position = (float) a.getAnimatedValue();
            invalidate();
        });
        motion.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (motion != null) motion.cancel();
        position = isChecked() ? 1 : 0;
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        int save = canvas.save();
        canvas.translate(getWidth()/2f, getHeight()/2f);
        float density = getResources().getDisplayMetrics().density;
        canvas.scale(density, density);
        if (isPressed() || isFocused()) {
            paint.setColor(0x33ffffff);
            canvas.drawCircle(0, 0, 22, paint);
        }
        paint.setColor(0x66ffffff);
        canvas.drawRoundRect(-18, -7, 18, 7, 7, 7, paint);
        canvas.translate(position * 16 - 8, 0);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(0, 0, 10, paint);
        paint.setColor(0xff101010);
        if (isChecked()) canvas.drawPath(play, paint);
        else {
            canvas.drawRect(-4, -4.5f, -1, 4.5f, paint);
            canvas.drawRect(1, -4.5f, 4, 4.5f, paint);
        }
        canvas.restoreToCount(save);
    }
}
