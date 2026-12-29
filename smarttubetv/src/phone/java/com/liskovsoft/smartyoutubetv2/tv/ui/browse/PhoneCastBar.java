package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.json.JSONArray;
import org.json.JSONObject;

/** The cast transport is also the collapsed queue. The seek bar stays outside its drag area. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneCastBar extends LinearLayout {
    private final PhoneScreen.QueueDock dock;
    private final LinearLayout info;
    private final TextView title, count;
    private final ImageView next;
    private final ImageView thumbnail;
    private boolean queueAvailable, forward, captured;

    PhoneCastBar(Context context, PhoneScreen.QueueDock dock, ImageView thumb, TextView title,
                 TextView time, ImageView pause, ImageView next, Runnable toggle, Runnable nowPlaying) {
        super(context);
        this.dock=dock;
        this.title=title;
        this.next=next;
        thumbnail=thumb;
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(54));
        setPaddingRelative(dp(10),0,dp(4),0);
        thumb.setPadding(0,dp(3),0,dp(4));
        thumb.setCropToPadding(true);
        addView(thumb,dp(72),dp(48));
        thumb.setOnClickListener(v->nowPlaying.run());
        // The title already exposes the same action to TalkBack and keyboards.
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
        count.setMinWidth(dp(48));
        count.setMinHeight(dp(24));
        count.setPaddingRelative(dp(4),0,dp(4),0);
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
                    wrap=clock+dp(4)+count.getMeasuredWidth()>available;
                }
                setOrientation(wrap?VERTICAL:HORIZONTAL);
                int gap=visible && !wrap?dp(4):0;
                if(time.getPaddingEnd()!=gap)time.setPaddingRelative(0,0,gap,0);
                super.onMeasure(w,h);
            }
        };
        details.setGravity(Gravity.CENTER_VERTICAL);
        details.addView(time,-2,-2);
        // Give the count the rest of its line as a tap target without covering the title.
        details.addView(count,-1,-2);
        info.addView(details,-1,-2);
        info.setOnClickListener(v->nowPlaying.run());
        count.setOnClickListener(v->toggle.run());
        PhoneMotion.responsive(count);
        PhoneMotion.responsive(thumb);
        thumb.setFocusable(false);
        PhoneMotion.responsive(info);
        addView(info,new LayoutParams(0,-2,1));
        addView(pause,dp(48),dp(48));
        addView(next,dp(48),dp(48));
    }

    static boolean canSkip(JSONObject state){
        // A legacy receiver may omit the queue or send only its upcoming rows.
        JSONArray rows=state.optJSONArray("queue");
        if(rows==null || !state.optBoolean("fullQueue"))return true;
        int position=state.optInt("queuePosition",-1);
        if(position<0)return true;
        return position>0 && (position<rows.length() ||
                position==rows.length() && rows.length()>1 && state.optBoolean("loopQueue"));
    }

    void updateNext(JSONObject state){
        boolean enabled=canSkip(state);
        next.setEnabled(enabled);
        next.setAlpha(enabled?1f:.38f);
    }

    void queue(String position,boolean expanded){
        updateNext(NearbyLink.state());
        queueAvailable=position!=null;
        count.setVisibility(queueAvailable && !expanded?VISIBLE:GONE);
        count.setText(position);
        count.setContentDescription(position==null?null:"Expand TV queue, "+position.replace("/", " of "));
        info.setContentDescription("Now playing, "+title.getText());
    }

    Rect thumbnailIn(View container){
        if(!thumbnail.isShown() || thumbnail.getWidth()==0 || thumbnail.getHeight()==0)return null;
        // Now playing is a separate dialog window. Compare both origins in screen coordinates.
        int[] xy=new int[2];
        thumbnail.getLocationOnScreen(xy);
        int x=xy[0],y=xy[1];
        container.getLocationOnScreen(xy);
        x-=xy[0];
        y-=xy[1];
        return new Rect(x,y+thumbnail.getPaddingTop(),x+thumbnail.getWidth(),
                y+thumbnail.getHeight()-thumbnail.getPaddingBottom());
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
            forward=queueAvailable && (dock.getVisibility()==GONE || dock.isOpen());
            captured=false;
            // On the watch screen the transport sits inside a scrolling feed.
            // Let the dock see the first vertical move before the feed takes it.
            if(forward && getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
        }
        // Share the dock's drag threshold and animation in both directions. The bar
        // sits above the dock, so never start a tap on the dock's own buttons.
        if(forward){
            if((event.getActionMasked()==MotionEvent.ACTION_UP || event.getActionMasked()==MotionEvent.ACTION_CANCEL)
                    && getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN && dock.isOpen()){
                MotionEvent down=MotionEvent.obtain(event);
                down.offsetLocation(0,-getHeight());
                dock.dispatchTouchEvent(down);
                down.recycle();
            }else dock.dispatchTouchEvent(event);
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
