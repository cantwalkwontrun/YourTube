package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

/** Move local video or cast artwork to its mini-player without handing off playback mid-gesture. */
final class PhoneCollapse {
    private final View surface,controls,details,backdrop;
    private final Drawable dialogBackground;
    private final Rect target;
    private final Runnable commit,cleanup;
    private ValueAnimator animator;
    private float progress,dragOrigin;
    private boolean finished, minimising, resetDone;
    private final float pivotX,pivotY;
    private final boolean animated;

    PhoneCollapse(View home,View surface,View controls,View details,Rect target,Runnable commit,Runnable cleanup){
        this(home,surface,controls,details,null,target,commit,cleanup);
    }

    static PhoneCollapse cast(View root,PhonePlayerOverlay player,View details,Rect target,Runnable dismiss,Runnable cleanup){
        return new PhoneCollapse(null,player,player.controlsForPull(),details,root.getBackground(),target,dismiss,cleanup);
    }

    private PhoneCollapse(View home,View surface,View controls,View details,Drawable background,
                          Rect target,Runnable commit,Runnable cleanup){
        this.surface=surface;
        this.controls=controls;
        this.details=details;
        dialogBackground=background;
        this.target=target;
        this.commit=commit;
        this.cleanup=cleanup;
        pivotX=surface.getPivotX();
        pivotY=surface.getPivotY();
        animated=YourTubeMotion.enabled(surface);
        if(animated){
            surface.setPivotX(0);
            surface.setPivotY(0);
        }
        // The browser is already visible through the transparent cast window.
        if(!animated || home==null){backdrop=null;return;}
        backdrop=new View(surface.getContext()){
            @Override protected void onDraw(Canvas canvas){
                if(home.isAttachedToWindow())home.draw(canvas);
            }
        };
        backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ((ViewGroup)surface.getParent()).addView(backdrop,0,new ViewGroup.LayoutParams(-1,-1));
    }

    private void apply(float fraction){
        progress=fraction;
        if(!animated)return;
        float scale=1+(target.width()/(float)Math.max(1,surface.getWidth())-1)*fraction;
        surface.setScaleX(scale);
        surface.setScaleY(scale);
        surface.setTranslationX((target.left-surface.getLeft())*fraction);
        surface.setTranslationY((target.top-surface.getTop())*fraction);
        controls.setAlpha(Math.max(0,1-5*fraction));
        details.setTranslationY(details.getHeight()*fraction);
        details.setAlpha(Math.max(0,1-2*fraction));
        if(backdrop!=null)backdrop.setAlpha(Math.min(1,4*fraction));
        if(dialogBackground!=null)dialogBackground.setAlpha(Math.round(255*Math.max(0,1-2*fraction)));
    }

    private void stopAnimation(){
        animator.removeAllListeners();
        animator.removeAllUpdateListeners();
        animator.cancel();
        animator=null;
    }

    void drag(float distance){
        if(finished || minimising)return;
        if(animator!=null){
            // The new gesture measures distance from its own Down, not the full-size player.
            stopAnimation();
            dragOrigin=progress;
        }
        float travel=target.top-surface.getTop();
        if(travel<=0)travel=Math.max(1,surface.getHeight());
        apply(Math.max(0,Math.min(1,dragOrigin+distance/travel)));
    }
    void finish(boolean minimise){
        if(finished || minimising)return;
        if(animator!=null){
            if(!minimise)return;
            // Back can arrive while a short swipe is animating back to full size.
            stopAnimation();
        }
        minimising=minimise;
        // Motion may have been switched off after the drag created its backdrop.
        if(!animated || !YourTubeMotion.enabled(surface)){
            reset();
            if(minimise)commit.run();
            return;
        }
        float end=minimise?1:0;
        animator=ValueAnimator.ofFloat(progress,end);
        animator.setInterpolator(YourTubeMotion.SETTLE);
        animator.setDuration(Math.round(110+160*Math.abs(end-progress)));
        animator.addUpdateListener(a->apply((float)a.getAnimatedValue()));
        animator.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator a){
                if(minimise){
                    finished=true;
                    commit.run();
                    if(!resetDone && backdrop!=null)surface.postDelayed(PhoneCollapse.this::reset,650);
                }else reset();
            }
        });
        animator.start();
    }
    void reset(){
        if(!animated){
            if(finished)return;
            finished=true;
            cleanup.run();
            return;
        }
        if(resetDone)return;
        resetDone=true;
        finished=true;
        if(animator!=null)stopAnimation();
        apply(0);
        surface.setPivotX(pivotX);
        surface.setPivotY(pivotY);
        // Android may still be walking this parent's children for visibility, focus
        // or detach. Hide immediately, then remove only this transition's backdrop.
        ViewGroup parent=backdrop==null?null:(ViewGroup)backdrop.getParent();
        if(parent!=null)new Handler(Looper.getMainLooper()).post(()->{
            if(backdrop.getParent()==parent)parent.removeView(backdrop);
        });
        cleanup.run();
    }
}
