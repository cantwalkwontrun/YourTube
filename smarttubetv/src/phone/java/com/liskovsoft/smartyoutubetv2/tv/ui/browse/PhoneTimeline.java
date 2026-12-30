package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.SeekBarSegment;
import java.util.List;

/** One drawable keeps the seek track and markers aligned beneath the native thumb. */
final class PhoneTimeline extends Drawable {
    static final int RED=PhoneUi.RED;
    interface Marks { List<SeekBarSegment> current(); }
    private final Marks marks;
    private final int thickness;
    private final Paint paint=new Paint();
    private int alpha=255;

    PhoneTimeline(int thickness, Marks marks){
        this.thickness=thickness;
        this.marks=marks;
    }

    @Override public void draw(Canvas canvas){
        Rect bounds=getBounds();
        int top=bounds.top+(bounds.height()-thickness)/2;
        int bottom=top+thickness;
        color(0x55ffffff);
        canvas.drawRect(bounds.left,top,bounds.right,bottom,paint);
        color(RED);
        canvas.drawRect(bounds.left,top,bounds.left+bounds.width()*(getLevel()/10000f),bottom,paint);
        for(SeekBarSegment mark:marks.current()){
            if(!(mark.startProgress>=0 && mark.startProgress<=1))continue;
            float start=Math.min(bounds.right-thickness,bounds.left+bounds.width()*mark.startProgress);
            float end=mark.endProgress>mark.startProgress?bounds.left+bounds.width()*mark.endProgress:start;
            color(mark.color);
            canvas.drawRect(Math.max(bounds.left,start),top,
                    Math.min(bounds.right,Math.max(start+thickness,end)),bottom,paint);
        }
    }

    private void color(int color){
        paint.setColor(color);
        paint.setAlpha((color>>>24)*alpha/255);
    }

    @Override protected boolean onLevelChange(int level){invalidateSelf();return true;}
    @Override public void setAlpha(int alpha){this.alpha=alpha;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @SuppressWarnings("deprecation")
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
