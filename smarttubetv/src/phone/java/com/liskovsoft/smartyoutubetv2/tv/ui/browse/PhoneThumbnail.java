package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.drawable.Drawable;
import android.graphics.Rect;
import android.view.View;
import android.widget.ImageView;
import androidx.core.content.ContextCompat;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

/** Avoid flashing a loader for cached artwork. Keep the original visible during DeArrow swaps. */
final class PhoneThumbnail implements RequestListener<Drawable>,Runnable,View.OnLayoutChangeListener {
    private final ImageView image;
    private Drawable mark;
    private final Rect visible=new Rect();
    private final android.view.ViewTreeObserver.OnScrollChangedListener scroll=this::run;
    private android.view.ViewTreeObserver waiting;
    PhoneThumbnail(ImageView image){
        this.image=image;
        image.postDelayed(this,240);
    }
    @Override public void run(){
        if(mark!=null || image.getDrawable()!=null || !image.isAttachedToWindow() ||
                image.getWindowVisibility()!=View.VISIBLE || !image.isShown())return;
        if(!image.getLocalVisibleRect(visible)){
            // A prefetched row can enter the viewport while Glide is still loading.
            if(waiting==null){
                waiting=image.getViewTreeObserver();
                waiting.addOnScrollChangedListener(scroll);
                image.addOnAttachStateChangeListener(detach);
            }
            return;
        }
        stopWaiting();
        // A static overlay can't remeasure the feed or animate beyond the viewport.
        mark=ContextCompat.getDrawable(image.getContext(),R.mipmap.app_logo).mutate();
        mark.setAlpha(180);
        centerMark();
        image.getOverlay().add(mark);
        image.addOnLayoutChangeListener(this);
    }
    @Override public void onLayoutChange(View view,int l,int t,int r,int b,int ol,int ot,int or,int ob){
        if(mark!=null && (r-l!=or-ol || b-t!=ob-ot))centerMark();
    }
    private void centerMark(){
        int x=image.getWidth()/2,y=image.getHeight()/2;
        int half=Math.min(Math.min(x,y),Math.round(16*image.getResources().getDisplayMetrics().density));
        mark.setBounds(x-half,y-half,x+half,y+half);
    }
    private final View.OnAttachStateChangeListener detach=new View.OnAttachStateChangeListener(){
        @Override public void onViewDetachedFromWindow(View view){stopWaiting();}
        @Override public void onViewAttachedToWindow(View view){}
    };
    private void stopWaiting(){
        if(waiting==null)return;
        if(waiting.isAlive())waiting.removeOnScrollChangedListener(scroll);
        image.removeOnAttachStateChangeListener(detach);
        waiting=null;
    }
    boolean finished(){
        stopWaiting();
        image.removeCallbacks(this);
        if(mark!=null){
            image.removeOnLayoutChangeListener(this);
            image.getOverlay().remove(mark);
            mark=null;
        }
        return false;
    }
    static void cancel(ImageView image){
        Object listener=image.getTag(R.id.mobile_thumbnail_wait);
        if(listener instanceof PhoneThumbnail){
            ((PhoneThumbnail)listener).finished();
            image.setTag(R.id.mobile_thumbnail_wait,null);
        }
    }
    @Override public boolean onLoadFailed(GlideException e,Object model,Target<Drawable> target,boolean first){return finished();}
    @Override public boolean onResourceReady(Drawable d,Object model,Target<Drawable> target,DataSource source,boolean first){return finished();}
}
