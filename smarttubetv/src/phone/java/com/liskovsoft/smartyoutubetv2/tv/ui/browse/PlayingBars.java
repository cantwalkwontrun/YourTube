package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

final class PlayingBars extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    PlayingBars(Context context){
        super(context);
        setContentDescription("Current video");
        paint.setColor(0xffffffff);
        setBackgroundResource(com.liskovsoft.smartyoutubetv2.tv.R.drawable.yt_thumbnail_badge);
    }
    @Override protected void onDraw(Canvas canvas){
        float w=getWidth()/10f,h=getHeight()/10f;
        boolean animate=isActivated() && YourTubeMotion.enabled(this);
        double phase=animate?android.os.SystemClock.uptimeMillis()/120d:0;
        for(int i=0;i<3;i++){
            float top=animate?4f+2.5f*(float)Math.sin(phase+i*2):3f;
            canvas.drawRect(w*(1+3*i),top*h,w*(3+3*i),8.5f*h,paint);
        }
        if(animate)postInvalidateDelayed(48);
    }
}
