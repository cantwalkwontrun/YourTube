package com.liskovsoft.smartyoutubetv2.tv.ui.widgets;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.animation.LinearInterpolator;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Playback and launch share the same clockwise rim and rising core. */
public final class LoadingLogo extends View {
    private static final int LAUNCH_MS = 1100;
    private static long pendingLaunchEnd;
    private final RectF bounds=new RectF();
    private final long launchEnd;
    private boolean browseLaunch;
    private boolean launchMotion;
    public interface ProgressSource {
        /** 0..100 for a measured buffer, or -1 when the amount is unknown. */
        int percent();
    }

    // The unfilled mark is graphite. Keep white unchanged so the triangle never moves or dims.
    private static final ColorMatrixColorFilter GRAPHITE = new ColorMatrixColorFilter(new float[] {
            -.06f, .727f, 0, 0, 85,
            -.06f, .719f, 0, 0, 87,
            -.06f, .692f, 0, 0, 94,
            0, 0, 0, 1, 0
    });
    private static final ColorMatrixColorFilter EMPTY = new ColorMatrixColorFilter(new float[] {
            .28f, .54f, 0, 0, 46,
            0, .82f, 0, 0, 46,
            0, 0, .80f, 0, 51,
            0, 0, 0, 1, 0
    });
    private final Drawable logo;
    private final Drawable track;
    private FrameFill frameFill;
    private ProgressSource progress;
    private int percent = -1;
    private int measured = -1;
    private boolean visible;
    private int targetVisibility;
    static final int STEPS = 100;
    // The 512 px YourTube mark has 28 px of transparent padding on either side.
    private static final float MARK_INSET = 28f / 512f;
    private static final int FADE_IN_MS = 160;
    private static final int FADE_OUT_MS = 200;
    private final Runnable sample = this::sampleProgress;
    private ValueAnimator animator;
    private float phase;

    public LoadingLogo(Context context) { this(context,null); }
    public LoadingLogo(Context context,AttributeSet attrs) { this(context,attrs,0); }
    private LoadingLogo(Context context,AttributeSet attrs,long launchEnd) {
        super(context,attrs);
        this.launchEnd = launchEnd;
        logo = androidx.core.content.ContextCompat.getDrawable(context, R.mipmap.app_logo).mutate();
        track = logo.getConstantState().newDrawable(getResources()).mutate();
        configureFill(launchEnd != 0);
        setContentDescription(launchEnd != 0 ? "YourTube" : "Loading");
        setFocusable(false);
        if (launchEnd != 0) {
            setBackgroundColor(0xff0b0c10);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
    }

    public static LoadingLogo launch(Context context) {
        pendingLaunchEnd = SystemClock.elapsedRealtime() + LAUNCH_MS;
        return new LoadingLogo(context, null, pendingLaunchEnd);
    }

    // SplashActivity usually hands off before its first frame. Continue on the first
    // browse window without delaying navigation, loading, pairing or remote inputs.
    public static LoadingLogo continueLaunch(FrameLayout root) {
        long end = pendingLaunchEnd;
        pendingLaunchEnd = 0;
        if (end <= SystemClock.elapsedRealtime() || !YourTubeMotion.enabled(root)) return null;
        LoadingLogo view = new LoadingLogo(root.getContext(), null, end);
        view.browseLaunch = true;
        // The TV surface can be added after the browse activity's content.
        androidx.core.view.ViewCompat.setTranslationZ(view, 1f);
        root.addView(view, new FrameLayout.LayoutParams(-1, -1));
        return view;
    }

    private final Runnable fadeLaunch = () -> {
        if (getVisibility() == GONE) dismissLaunch();
        else animate().alpha(0f).setDuration(FADE_OUT_MS).withEndAction(this::dismissLaunch).start();
    };

    public void dismissLaunch() {
        if (launchEnd != 0 && getParent() instanceof FrameLayout) {
            ((FrameLayout) getParent()).removeView(this);
        }
    }

    @Override protected void onMeasure(int w,int h) {
        int size=Math.round(80*getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(size,w),resolveSize(size,h));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        float aspect=logo.getIntrinsicWidth()/(float)Math.max(1,logo.getIntrinsicHeight());
        float width = Math.min(w, h * aspect);
        if (launchEnd != 0) width = Math.min(width * .36f, 152 * getResources().getDisplayMetrics().density);
        float height=width/aspect;
        bounds.set((w-width)/2,(h-height)/2,(w+width)/2,(h+height)/2);
        logo.setBounds(Math.round(bounds.left),Math.round(bounds.top),Math.round(bounds.right),Math.round(bounds.bottom));
        track.setBounds(logo.getBounds());
        if (frameFill != null) frameFill.resize(logo.getBounds());
    }
    @Override protected void onDraw(Canvas canvas) {
        if (launchMotion) {
            // Both windows use the same clock. A slow first frame must not restart
            // the fill or leave the launch screen up for another full cycle.
            long elapsed = LAUNCH_MS - Math.max(0, launchEnd - SystemClock.elapsedRealtime());
            percent = Math.round(STEPS * elapsed / (float) LAUNCH_MS);
            if (elapsed < LAUNCH_MS) postInvalidateOnAnimation();
            if (elapsed < FADE_IN_MS) {
                int layer = canvas.saveLayerAlpha(bounds, (int) (255 * elapsed / FADE_IN_MS), Canvas.ALL_SAVE_FLAG);
                drawFill(canvas);
                canvas.restoreToCount(layer);
                return;
            }
        }
        drawFill(canvas);
    }
    public void setProgressSource(ProgressSource source) {
        cancelAnimation();
        progress = source;
        configureFill(source != null);
        targetVisibility = getVisibility();
        if (visible) sampleProgress();
    }

    private void configureFill(boolean stepped) {
        if (stepped && frameFill == null
                && logo.getIntrinsicWidth() == 512 && logo.getIntrinsicHeight() == 512) {
            frameFill = new FrameFill();
            if (!logo.getBounds().isEmpty()) frameFill.resize(logo.getBounds());
        }
        track.setColorFilter(stepped && frameFill != null ? GRAPHITE : EMPTY);
    }

    // Leanback toggles the custom progress view directly. Delay only its visual removal,
    // and reverse from the current alpha if a second seek arrives during the fade.
    @Override public void setVisibility(int visibility) {
        if (progress == null) {
            super.setVisibility(visibility);
            return;
        }
        if (visibility == targetVisibility) return;
        targetVisibility = visibility;
        animate().cancel();
        if (!isAttachedToWindow() || getWindowVisibility() != VISIBLE ||
                !(getParent() instanceof View) || !((View) getParent()).isShown() || !YourTubeMotion.enabled(this)) {
            finishVisibility();
        } else if (visibility == VISIBLE) {
            if (getVisibility() != VISIBLE) setAlpha(0f);
            super.setVisibility(VISIBLE);
            sampleProgress();
            animate().alpha(1f).setDuration(FADE_IN_MS).setInterpolator(YourTubeMotion.SETTLE).start();
        } else if (getVisibility() == VISIBLE && getAlpha() > 0f) {
            removeCallbacks(sample);
            // Draw the final filled frame on READY. A cancellation or an error retains
            // the last measured amount instead of claiming that playback started.
            if (progress.percent() >= STEPS) moveFill(STEPS);
            animate().alpha(0f).setDuration(FADE_OUT_MS).setInterpolator(new LinearInterpolator())
                    .withEndAction(this::finishVisibility).start();
        } else {
            finishVisibility();
        }
    }

    private void finishVisibility() {
        super.setVisibility(targetVisibility);
        setAlpha(1f);
    }

    static float fillEdge(float left, float right, int step) {
        return left + (right - left) * Math.max(0, Math.min(STEPS, step)) / STEPS;
    }

    private void drawFill(Canvas canvas) {
        if (percent == STEPS || (progress == null && animator == null && !launchMotion)) {
            logo.draw(canvas);
            return;
        }
        track.draw(canvas);
        boolean stepped = progress != null || launchMotion;
        if (stepped && percent <= 0) return;
        if (stepped && frameFill != null) {
            frameFill.draw(canvas, logo, percent);
            return;
        }
        float inset = logo.getIntrinsicWidth() == 512 ? bounds.width() * MARK_INSET : 0;
        float left = bounds.left + inset;
        float right = bounds.right - inset;
        // One clip reveals whole percentage steps across both colours. No gaps or
        // overlaid lines cross the triangle, even on a small cast header.
        float start = left;
        float end = fillEdge(left, right, percent);
        if (!stepped) {
            // Browsing and menu requests have no media buffer to measure.
            float head = phase * 1.48f;
            start = left + (right - left) * Math.max(0, head - .48f);
            end = left + (right - left) * Math.min(1, head);
        }
        int save = canvas.save();
        canvas.clipRect(start, bounds.top, end, bounds.bottom);
        logo.draw(canvas);
        canvas.restoreToCount(save);
    }

    /** The cut corners and curves match branding/mark.svg in its original 1024 unit space. */
    private static final class FrameFill {
        private final Path core = new Path();
        private final Path rim = new Path();
        private final Path sweep = new Path();
        private final RectF dial = new RectF();
        private final RectF centre = new RectF();

        void resize(Rect bounds) {
            core.rewind();
            core.moveTo(277, 310);
            core.lineTo(756, 310);
            core.lineTo(824, 378);
            core.lineTo(824, 638);
            core.quadTo(824, 714, 746, 714);
            core.lineTo(266, 714);
            core.lineTo(200, 648);
            core.lineTo(200, 386);
            core.quadTo(200, 310, 277, 310);
            core.close();
            Matrix scale = new Matrix();
            scale.setScale(bounds.width() / 1024f, bounds.height() / 1024f);
            scale.postTranslate(bounds.left, bounds.top);
            core.transform(scale);
            centre.set(200, 310, 824, 714);
            scale.mapRect(centre);
            rim.set(core);
            rim.addRect(bounds.left, bounds.top, bounds.right, bounds.bottom, Path.Direction.CW);
            rim.setFillType(Path.FillType.EVEN_ODD);

            // Use the visible frame aspect ratio and extend the sweep beyond all four corners.
            float x = bounds.exactCenterX(), y = bounds.exactCenterY();
            float rx = bounds.width() * (912f / 1024), ry = bounds.height() * (748f / 1024);
            dial.set(x - rx, y - ry, x + rx, y + ry);
        }

        void draw(Canvas canvas, Drawable logo, int step) {
            sweep.rewind();
            sweep.moveTo(dial.centerX(), dial.centerY());
            sweep.arcTo(dial, -90f, 360f * step / STEPS);
            sweep.close();
            int save = canvas.save();
            canvas.clipPath(rim);
            canvas.clipPath(sweep);
            logo.draw(canvas);
            canvas.restoreToCount(save);

            float top = centre.bottom - centre.height() * step / STEPS;
            save = canvas.save();
            canvas.clipPath(core);
            canvas.clipRect(centre.left, top, centre.right, centre.bottom);
            logo.draw(canvas);
            canvas.restoreToCount(save);
        }
    }

    private void sampleProgress() {
        removeCallbacks(sample);
        if (!visible || progress == null || targetVisibility != VISIBLE) return;
        moveFill(Math.max(0, Math.min(STEPS, progress.percent())));
        // Sample only the visible playback mark, independently of the frame rate.
        postDelayed(sample, 100);
    }

    // A network chunk can add many steps at once. Only advance to a measured target.
    private void moveFill(int next) {
        if (measured == next) return;
        measured = next;
        cancelAnimation();
        if (next <= percent + 1 || !YourTubeMotion.enabled(this)) {
            percent = next;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofInt(Math.max(0, percent), next);
        animator.setDuration(100);
        animator.addUpdateListener(a -> {
            percent = (int) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void refreshMotion() {
        if (logo == null) return;
        if (!isAttachedToWindow() || !isShown() || getWindowVisibility() != VISIBLE) {
            stop();
            return;
        }
        if (visible) return;
        visible = true;
        if (progress != null) sampleProgress();
        else if (YourTubeMotion.enabled(this)) {
            if (launchEnd != 0) {
                launchMotion = true;
                invalidate();
            } else startAnimation();
        }
    }

    private void startAnimation() {
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(1350);
        animator.setInterpolator(new LinearInterpolator());
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void cancelAnimation() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        phase = 0;
    }

    private void stop() {
        visible = false;
        launchMotion = false;
        removeCallbacks(sample);
        cancelAnimation();
        measured = percent = -1;
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (browseLaunch) {
            // View.postDelayed starts counting only after attachment. Use the splash deadline
            // here, and defer removal until the parent finishes attaching its children.
            long remaining = launchEnd - SystemClock.elapsedRealtime();
            if (remaining <= 0) setVisibility(GONE);
            postDelayed(fadeLaunch, Math.max(0, remaining));
        }
        refreshMotion();
    }
    @Override protected void onVisibilityChanged(View changed,int visibility) {
        super.onVisibilityChanged(changed,visibility);refreshMotion();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);refreshMotion();
    }
    @Override protected void onDetachedFromWindow() {
        if (launchEnd != 0) {
            removeCallbacks(fadeLaunch);
            animate().cancel();
        }
        if (progress != null) {
            animate().cancel();
            finishVisibility();
        }
        stop();
        super.onDetachedFromWindow();
    }
}
