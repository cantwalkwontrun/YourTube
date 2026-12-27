package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.view.animation.LinearInterpolator;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Non-interactive status drawn over a pending download's thumbnail. */
final class DownloadOverlay extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final ValueAnimator cycle=ValueAnimator.ofFloat(0,1);
    private int percent=Integer.MIN_VALUE;
    private float phase;
    private String status;

    public DownloadOverlay(Context context){this(context,-1);}
    DownloadOverlay(Context context,int percent){
        this(context,new PhoneDownloads.Progress(PhoneDownloads.Stage.DOWNLOAD,percent));
    }
    DownloadOverlay(Context context,PhoneDownloads.Progress progress){
        super(context);
        dp=getResources().getDisplayMetrics().density;
        paint.setTextSize(14*getResources().getDisplayMetrics().scaledDensity);
        paint.setFakeBoldText(true);
        paint.setStrokeCap(Paint.Cap.ROUND);
        cycle.setInterpolator(new LinearInterpolator());
        cycle.setDuration(1100);
        cycle.setRepeatCount(ValueAnimator.INFINITE);
        cycle.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});
        update(progress);
    }

    private PhoneDownloads.Stage stage;
    void update(int value){update(new PhoneDownloads.Progress(PhoneDownloads.Stage.DOWNLOAD,value));}
    void update(PhoneDownloads.Progress progress){
        int value=progress.percent;
        if((value==percent && stage==progress.stage) || value==-3)return;
        stage=progress.stage;
        percent=value;
        status=value==-1?"Queued":value<0?"Downloading":value+"%";
        if(stage==PhoneDownloads.Stage.COMBINE)status="Combining "+value+"%";
        if(stage==PhoneDownloads.Stage.SAVE)status="Saving…";
        setContentDescription(value<0 || stage!=PhoneDownloads.Stage.DOWNLOAD?status:"Downloading "+status);
        animateIfVisible();
        invalidate();
    }
    private void animateIfVisible(){
        if(isAttachedToWindow() && isShown() && getWindowVisibility()==VISIBLE &&
                percent!=-1 && YourTubeMotion.enabled(this)){
            if(!cycle.isStarted())cycle.start();
        }else{
            cycle.cancel();
            phase=0;
        }
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();animateIfVisible();}
    @Override protected void onDetachedFromWindow(){cycle.cancel();super.onDetachedFromWindow();}
    @Override protected void onVisibilityChanged(View changedView,int visibility){
        super.onVisibilityChanged(changedView,visibility);
        if(cycle!=null)animateIfVisible();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(cycle!=null)animateIfVisible();
    }

    @Override protected void onDraw(Canvas canvas){
        float w=getWidth(),h=getHeight();
        canvas.drawColor(0x99000000);
        float y=h*.46f;
        paint.setColor(Color.WHITE);
        paint.setTextScaleX(1);
        float width=paint.measureText(status);
        paint.setTextScaleX(Math.min(1f,Math.max(1f,w-40*dp)/width));
        float x=(w-paint.measureText(status)-26*dp)/2+10*dp;
        canvas.drawText(status,x+16*dp,y-(paint.ascent()+paint.descent())/2,paint);
        paint.setStrokeWidth(1.8f*dp);
        float tip=y+(2-2.5f*(float)Math.cos(phase*2*Math.PI))*dp;
        canvas.drawLine(x,tip-12*dp,x,tip,paint);
        canvas.drawLine(x-5*dp,tip-5*dp,x,tip,paint);
        canvas.drawLine(x+5*dp,tip-5*dp,x,tip,paint);
        canvas.drawLine(x-8*dp,y+9*dp,x+8*dp,y+9*dp,paint);
        float left=10*dp,span=w-2*left,bar=h-10*dp;
        paint.setStrokeWidth(3*dp);
        paint.setColor(0x66ffffff);
        canvas.drawLine(left,bar,left+span,bar,paint);
        paint.setColor(Color.WHITE);
        if(percent>0)canvas.drawLine(left,bar,left+span*percent/100f,bar,paint);
        else if(percent==-2){
            float offset=span*.35f*(1-(float)Math.cos(phase*2*Math.PI));
            canvas.drawLine(left+offset,bar,left+offset+span*.3f,bar,paint);
        }
    }
}
