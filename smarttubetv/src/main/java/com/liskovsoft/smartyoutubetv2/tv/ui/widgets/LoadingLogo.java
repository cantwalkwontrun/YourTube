package com.liskovsoft.smartyoutubetv2.tv.ui.widgets;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** The loading mark breathes. The launch wordmark gets one clipped sweep of light. */
public final class LoadingLogo extends View {
    private static long launchUntil;
    private static final int SWEEP_MS=1250;
    private final Paint shine=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix shift=new Matrix();
    private final RectF bounds=new RectF();
    private final boolean launch;
    private final android.graphics.drawable.Drawable logo;
    private ValueAnimator animator;
    private float phase;

    public LoadingLogo(Context context) { this(context,null,false); }
    public LoadingLogo(Context context,AttributeSet attrs) { this(context,attrs,false); }
    private LoadingLogo(Context context,AttributeSet attrs,boolean launch) {
        super(context,attrs);
        this.launch=launch;
        logo=androidx.core.content.ContextCompat.getDrawable(context,launch?R.mipmap.yourtube_wordmark:R.mipmap.app_logo).mutate();
        setContentDescription(launch?"YourTube":"Loading");
        setFocusable(false);
        if (launch) {
            setBackgroundColor(0xff0b0c10);
            shine.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        }
    }

    public static LoadingLogo launch(Context context) {
        launchUntil=SystemClock.elapsedRealtime()+5000;
        return new LoadingLogo(context,null,true);
    }

    // SplashActivity usually hands off before its first frame. Continue on the first
    // browse window without delaying navigation, loading, pairing or remote inputs.
    public static void continueLaunch(FrameLayout root) {
        if (SystemClock.elapsedRealtime()>=launchUntil) return;
        launchUntil=0;
        LoadingLogo view=new LoadingLogo(root.getContext(),null,true);
        if (!YourTubeMotion.enabled(view)) return;
        root.addView(view,new FrameLayout.LayoutParams(-1,-1));
        view.postDelayed(()->view.animate().alpha(0).setDuration(200).withEndAction(()->{
            if (view.getParent()==root) root.removeView(view);
        }).start(),SWEEP_MS);
    }

    @Override protected void onMeasure(int w,int h) {
        int size=Math.round(80*getResources().getDisplayMetrics().density);
        setMeasuredDimension(resolveSize(size,w),resolveSize(size,h));
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        float aspect=logo.getIntrinsicWidth()/(float)Math.max(1,logo.getIntrinsicHeight());
        float width=launch?Math.min(w*.36f,h*.8f):Math.min(w,h*aspect);
        float height=width/aspect;
        bounds.set((w-width)/2,(h-height)/2,(w+width)/2,(h+height)/2);
        logo.setBounds(Math.round(bounds.left),Math.round(bounds.top),Math.round(bounds.right),Math.round(bounds.bottom));
        if (launch && width>0) shine.setShader(new LinearGradient(0,0,width*.21f,-height*.25f,
                new int[]{0x00ffffff,0xafffffff,0x00ffffff},null,Shader.TileMode.CLAMP));
    }
    @Override protected void onDraw(Canvas canvas) {
        if (!launch || shine.getShader()==null || phase<=0 || phase>=1) { logo.draw(canvas);return; }
        int layer=canvas.saveLayer(bounds,null);
        logo.draw(canvas);
        shift.setTranslate(bounds.left+bounds.width()*(phase*1.45f-.33f),bounds.top);
        shine.getShader().setLocalMatrix(shift);
        canvas.drawRect(bounds,shine);
        canvas.restoreToCount(layer);
    }
    private void refreshMotion() {
        if (logo==null) return;
        if (!isAttachedToWindow() || !isShown() || getWindowVisibility()!=VISIBLE || !YourTubeMotion.enabled(this)) {
            stop();
            return;
        }
        if (animator!=null) return;
        animator=ValueAnimator.ofFloat(0,1);
        animator.setDuration(launch?SWEEP_MS:2100);
        if (!launch) {
            animator.setRepeatMode(ValueAnimator.REVERSE);
            animator.setRepeatCount(ValueAnimator.INFINITE);
        }
        animator.addUpdateListener(a->{
            phase=(float)a.getAnimatedValue();
            logo.setAlpha(launch?Math.round(185+70*phase):Math.round(64+191*phase));
            invalidate();
        });
        animator.start();
    }
    private void stop() {
        if (animator!=null) {animator.cancel();animator=null;}
        phase=0;
        logo.setAlpha(launch?255:205);
        invalidate();
    }
    @Override protected void onAttachedToWindow() {super.onAttachedToWindow();refreshMotion();}
    @Override protected void onVisibilityChanged(View changed,int visibility) {
        super.onVisibilityChanged(changed,visibility);refreshMotion();
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);refreshMotion();
    }
    @Override protected void onDetachedFromWindow() {stop();super.onDetachedFromWindow();}
}
