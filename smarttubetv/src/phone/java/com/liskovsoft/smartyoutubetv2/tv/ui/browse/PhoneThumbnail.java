package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.liskovsoft.smartyoutubetv2.tv.ui.widgets.LoadingLogo;

/** Avoid flashing a loader for cached artwork. Keep the original visible during DeArrow swaps. */
final class PhoneThumbnail implements RequestListener<Drawable>,Runnable {
    private final ImageView image;
    private LoadingLogo mark;
    PhoneThumbnail(ImageView image){
        this.image=image;
        image.postDelayed(this,240);
    }
    @Override public void run(){
        if(image.getDrawable()!=null || !image.isAttachedToWindow() || !(image.getParent() instanceof FrameLayout))return;
        FrameLayout parent=(FrameLayout)image.getParent();
        int size=Math.round(32*image.getResources().getDisplayMetrics().density);
        mark=new LoadingLogo(image.getContext());
        parent.addView(mark,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
    }
    boolean finished(){
        image.removeCallbacks(this);
        if(mark!=null && mark.getParent() instanceof FrameLayout)((FrameLayout)mark.getParent()).removeView(mark);
        mark=null;
        return false;
    }
    @Override public boolean onLoadFailed(GlideException e,Object model,Target<Drawable> target,boolean first){return finished();}
    @Override public boolean onResourceReady(Drawable d,Object model,Target<Drawable> target,DataSource source,boolean first){return finished();}
}
