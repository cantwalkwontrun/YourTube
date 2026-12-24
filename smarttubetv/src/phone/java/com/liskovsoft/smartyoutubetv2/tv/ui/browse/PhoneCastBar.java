package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** The cast transport is also the collapsed queue. The seek bar stays outside its drag area. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneCastBar extends LinearLayout {
    private final PhoneScreen.QueueDock dock;
    private final LinearLayout info;
    private final TextView title, count;
    private boolean forward, captured;

    PhoneCastBar(Context context, PhoneScreen.QueueDock dock, ImageView thumb, TextView title,
                 TextView time, ImageView pause, ImageView next, Runnable toggle) {
        super(context);
        this.dock=dock;
        this.title=title;
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(54));
        setPaddingRelative(dp(10),0,dp(4),0);
        addView(thumb,dp(72),dp(41));
        thumb.setOnClickListener(v->toggle.run());
        thumb.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        info=new LinearLayout(context);
        info.setOrientation(VERTICAL);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setMinimumHeight(dp(48));
        info.setPaddingRelative(dp(9),dp(3),dp(3),dp(3));
        title.setMaxLines(1);
        title.setIncludeFontPadding(false);
        time.setIncludeFontPadding(false);
        title.setPadding(0,0,0,dp(3));
        time.setPadding(0,0,0,0);
        info.addView(title,-1,-2);

        count=new TextView(context);
        count.setTextColor(Color.WHITE);
        count.setTextSize(12);
        count.setIncludeFontPadding(false);
        count.setSingleLine();
        count.setGravity(Gravity.CENTER_VERTICAL);
        count.setCompoundDrawablesRelative(glyph(R.drawable.yt_action_next),null,glyph(R.drawable.yt_queue_expand),null);
        count.setCompoundDrawablePadding(dp(3));
        LinearLayout details=new LinearLayout(context){
            @Override protected void onMeasure(int w,int h){
                // Keep long runtimes and large text legible on narrow phones.
                int available=MeasureSpec.getSize(w);
                boolean visible=count.getVisibility()==VISIBLE;
                boolean wrap=false;
                if(visible){
                    int free=MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED);
                    time.measure(free,free);
                    count.measure(free,free);
                    int clock=time.getMeasuredWidth()-time.getPaddingEnd();
                    wrap=clock+dp(8)+count.getMeasuredWidth()>available;
                }
                setOrientation(wrap?VERTICAL:HORIZONTAL);
                int gap=visible && !wrap?dp(8):0;
                if(time.getPaddingEnd()!=gap)time.setPaddingRelative(0,0,gap,0);
                super.onMeasure(w,h);
            }
        };
        details.setGravity(Gravity.CENTER_VERTICAL);
        details.addView(time,-2,-2);
        details.addView(count,-2,-2);
        info.addView(details,-1,-2);
        info.setOnClickListener(v->toggle.run());
        PhoneMotion.responsive(info);
        addView(info,new LayoutParams(0,-2,1));
        addView(pause,dp(48),dp(48));
        addView(next,dp(48),dp(48));
    }

    void queue(String position,boolean expanded){
        count.setVisibility(position!=null && !expanded?VISIBLE:GONE);
        count.setText(position);
        String action=expanded?"Collapse TV queue":position!=null?"Expand TV queue":"Open queue";
        info.setContentDescription(action+(position==null?"":", "+position)+", "+title.getText());
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private Drawable glyph(int id){
        Drawable icon=androidx.core.content.ContextCompat.getDrawable(getContext(),id).mutate();
        icon.setBounds(0,0,dp(16),dp(16));
        icon.setTint(Color.WHITE);
        return icon;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
            forward=count.getVisibility()==VISIBLE && dock.getVisibility()==GONE;
            captured=false;
        }
        // The empty dock still handles the existing swipe-up animation. Keep ordinary
        // taps with the original target until the dock actually claims this drag.
        if(forward){
            dock.dispatchTouchEvent(event);
            if(!captured && dock.ownsDrag()){
                captured=true;
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            if(captured)return true;
        }
        return super.dispatchTouchEvent(event) || forward;
    }
}
