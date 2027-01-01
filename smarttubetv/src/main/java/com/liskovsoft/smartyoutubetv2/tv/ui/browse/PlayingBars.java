package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Animates the current-video badge when motion is enabled. */
public final class PlayingBars extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    public PlayingBars(Context context){
        super(context);
        setContentDescription("Current video");
        paint.setColor(0xffffffff);
        setBackgroundResource(com.liskovsoft.smartyoutubetv2.tv.R.drawable.yt_thumbnail_badge);
    }
    // Different attack and decay lengths prevent the three bars moving as one wave.
    private static final int[] PERIOD={171,227,139};
    private static final float[] REST={.32f,.72f,.49f};
    static float level(int bar,long millis){
        int period=PERIOD[bar];
        long step=millis/period;
        float fraction=(millis%period)/(float)period;
        float ease=fraction*fraction*(3f-2f*fraction);
        float from=peak(bar,step);
        return from+(peak(bar,step+1)-from)*ease;
    }
    private static float peak(int bar,long step){
        int seed=(int)step*0x45d9f3b+bar*0x119de1f3;
        seed=(seed^(seed>>>16))*0x45d9f3b;
        float variation=((seed>>>8)&255)/255f;
        return ((step+bar)&1)==0 ? .16f+.32f*variation : .58f+.42f*variation;
    }
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth()/10f,h=getHeight()/10f;
        boolean animate=isActivated() && isShown() && YourTubeMotion.enabled(this);
        long now=android.os.SystemClock.uptimeMillis();
        for(int i=0;i<3;i++){
            float level=animate?level(i,now):REST[i];
            canvas.drawRoundRect(w*(1+3*i),(8.5f-7f*level)*h,w*(3+3*i),8.5f*h,
                    .34f*w,.34f*w,paint);
        }
        if(animate)postInvalidateOnAnimation();
    }
}
