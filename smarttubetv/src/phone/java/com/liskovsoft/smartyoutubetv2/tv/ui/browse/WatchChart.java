package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Each day has a full-height touch target and a separate accessibility node, even at zero. */
final class WatchChart extends LinearLayout {
    private static final long MINUTE=60_000L;
    private static final int DAYS=7;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final long[] values=new long[DAYS];
    private final String[] names=new String[DAYS];
    private final float dp, textSize;
    private int selected=-1;
    private long scale;
    private String high, middle;

    WatchChart(Context context){
        super(context);
        dp=getResources().getDisplayMetrics().density;
        textSize=Math.min(16*dp,TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,12,
                getResources().getDisplayMetrics()));
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setOrientation(HORIZONTAL);
        setWillNotDraw(false);
        for(int i=0;i<DAYS;i++){
            final int index=i;
            View day=new View(context);
            PhoneMotion.responsive(day);
            day.setOnClickListener(v->{
                if(selected>=0)getChildAt(selected).setSelected(false);
                selected=selected==index?-1:index;
                v.setSelected(selected==index);
                invalidate();
            });
            addView(day,new LayoutParams(0,LayoutParams.MATCH_PARENT,1));
        }
        bind(null);
    }

    void bind(long[] days){
        Calendar date=Calendar.getInstance();
        SimpleDateFormat weekday=new SimpleDateFormat("EEEE",Locale.US);
        long peak=0;
        for(int i=DAYS-1;i>=0;i--){
            values[i]=days!=null && i<days.length?Math.max(0,days[i]):0;
            peak=Math.max(peak,values[i]);
            String name=i==DAYS-1?"Today":weekday.format(date.getTime());
            names[i]=i==DAYS-1?name:name.substring(0,3);
            getChildAt(i).setContentDescription(name+", "+WatchTime.duration(values[i]));
            date.add(Calendar.DAY_OF_MONTH,-1);
        }
        scale=scaleMinutes(peak);
        high=label(scale);
        middle=label(scale/2);
        paint.setTextSize(textSize);
        setPadding(0,0,(int)Math.ceil(Math.max(paint.measureText(high),paint.measureText(middle))+10*dp),0);
        invalidate();
    }

    // Use whole units at both ticks. A local day can exceed 24 hours when clocks change.
    static long scaleMinutes(long peak){
        if(peak==0)return 120;
        for(int minutes:new int[]{2,6,10,20,30,60,120,240,360,480,720,960,1200,1440})
            if(peak<=minutes*MINUTE)return minutes;
        return ((peak-1)/(120*MINUTE)+1)*120;
    }

    private static String label(long minutes){
        return minutes%60==0?minutes/60+" hr":minutes+" min";
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float width=getWidth()-getPaddingRight();
        if(width<=0)return;
        float slot=width/DAYS;
        paint.setTextSize(textSize);
        float top=2*dp-paint.ascent();
        float bottom=getHeight()-textSize-15*dp;
        float half=(top+bottom)/2;
        paint.setColor(0xff484848);
        paint.setStrokeWidth(Math.max(1,dp*.8f));
        canvas.drawLine(0,top,width,top,paint);
        canvas.drawLine(0,half,width,half,paint);
        canvas.drawLine(0,bottom,width,bottom,paint);
        paint.setColor(0xffbcbcbc);
        paint.setTextAlign(Paint.Align.LEFT);
        float center=-(paint.ascent()+paint.descent())/2;
        canvas.drawText(high,width+8*dp,top+center,paint);
        canvas.drawText(middle,width+8*dp,half+center,paint);

        // Let Today use the empty space under the scale. Shorten weekdays first on narrow phones.
        paint.setTextAlign(Paint.Align.CENTER);
        boolean compact=paint.measureText("Wed")+3*dp>slot;
        float longest=paint.measureText(compact?"We":"Wed");
        float size=textSize*Math.min(1,(slot-3*dp)/longest);
        paint.setTextSize(Math.max(1,size));
        float baseline=getHeight()-paint.descent()-2*dp;
        float radius=Math.min(23*dp,slot*.335f);
        for(int i=0;i<DAYS;i++){
            View day=getChildAt(i);
            float x=(day.getLeft()+day.getRight())*.5f;
            float height=(float)((bottom-top)*values[i]/(scale*(double)MINUTE));
            if(values[i]>0){
                paint.setColor(0xff40a9ff);
                canvas.drawRoundRect(x-radius,bottom-Math.max(dp*2,height),x+radius,bottom,3*dp,3*dp,paint);
            }
            String name=names[i];
            if(i==DAYS-1)x=Math.max(x,day.getLeft()+paint.measureText(name)/2+dp);
            else if(compact)name=name.substring(0,2);
            paint.setColor(i==selected?0xffffffff:0xffbcbcbc);
            canvas.drawText(name,x,baseline,paint);
        }
        if(selected>=0)drawValue(canvas,top,bottom,width);
    }

    private void drawValue(Canvas canvas,float top,float bottom,float width){
        View day=getChildAt(selected);
        String value=names[selected]+"  ·  "+WatchTime.duration(values[selected]);
        paint.setTextSize(textSize+dp);
        float available=width-20*dp;
        if(paint.measureText(value)>available)paint.setTextSize(paint.getTextSize()*available/paint.measureText(value));
        float radius=paint.measureText(value)/2+9*dp;
        float x=Math.max(radius,Math.min(width-radius,(day.getLeft()+day.getRight())*.5f));
        float height=paint.descent()-paint.ascent()+12*dp;
        float y=Math.max(top,bottom-(float)((bottom-top)*values[selected]/(scale*(double)MINUTE))-height-6*dp);
        paint.setColor(0xfff0f0f0);
        canvas.drawRoundRect(x-radius,y,x+radius,y+height,8*dp,8*dp,paint);
        paint.setColor(0xff161616);
        canvas.drawText(value,x,y+6*dp-paint.ascent(),paint);
    }
}
