package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** One queue entry point. Transport buttons and the seek track stay with the player. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneQueueBar extends LinearLayout {
    enum Placement { DOCK, FLOATING, INLINE }
    private final Placement placement;
    private final TextView preview, position;
    private final android.view.View details;
    private final ImageView chevron;
    private final int slop;
    private float startX, startY;
    private boolean cancelled,dragged;

    PhoneQueueBar(Context context, Placement placement, boolean largeText, Runnable open) {
        super(context);
        this.placement=placement;
        slop=ViewConfiguration.get(context).getScaledTouchSlop();
        boolean inline=placement==Placement.INLINE;
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(inline?24:56));
        if(inline){
            setMinimumWidth(dp(48));
            setPaddingRelative(dp(4),0,dp(4),0);
        }else{
            setPaddingRelative(dp(12),dp(4),dp(12),dp(4));
            GradientDrawable background=new GradientDrawable();
            background.setColor(0xf0101010);
            background.setCornerRadius(dp(8));
            setBackground(background);
        }
        glyph(R.drawable.yt_action_next,inline?16:24);
        position=new TextView(context);
        position.setTextColor(inline?Color.WHITE:PhoneUi.INK);
        position.setTextSize(!inline && largeText?14:12);
        position.setSingleLine();
        position.setEllipsize(TextUtils.TruncateAt.END);
        position.setIncludeFontPadding(false);
        int gap=dp(inline?3:10);
        position.setPaddingRelative(gap,0,gap,0);
        if(inline){
            preview=null;
            details=position;
            addView(position,new LayoutParams(0,-2,1));
        }else{
            LinearLayout labels=new LinearLayout(context);
            details=labels;
            labels.setOrientation(VERTICAL);
            preview=new QueueTitleView(context,"",largeText?16:14);
            labels.addView(preview,-1,-2);
            labels.addView(position,-1,-2);
            addView(labels,new LayoutParams(0,-2,1));
        }
        chevron=glyph(R.drawable.yt_queue_expand,inline?16:22);
        setOnClickListener(v->open.run());
        PhoneMotion.responsive(this);
    }

    void showIconOnly(boolean iconOnly){
        if(placement!=Placement.FLOATING)return;
        details.setVisibility(iconOnly?GONE:VISIBLE);
        chevron.setVisibility(iconOnly?GONE:VISIBLE);
    }

    private int dp(int value){return PhoneUi.dp(getContext(),value);}

    private ImageView glyph(int resource,int size){
        ImageView icon=new ImageView(getContext());
        icon.setImageResource(resource);
        icon.setColorFilter(Color.WHITE);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(icon,dp(size),dp(size));
        return icon;
    }

    void bindCast(String count,PhonePlaybackState.Queue queue){
        bind(true,"",count,queue==null?"":queue.previewTitle(),queue!=null && queue.atLastVideo());
    }

    void bindLocal(String name,String count,String title,boolean last){
        bind(false,name,count,title,last);
    }

    private void bind(boolean cast,String name,String count,String title,boolean last){
        String detail=placement==Placement.INLINE?count:cast?
                getContext().getString(R.string.yt_cast_queue_count,count):name+"  ·  "+count;
        if(!TextUtils.equals(position.getText(),detail))position.setText(detail);
        if(preview!=null){
            String text=TextUtils.isEmpty(title)?"":(last?"Last video: ":"Next: ")+title;
            if(!TextUtils.equals(preview.getText(),text))preview.setText(text);
            preview.setVisibility(text.isEmpty()?GONE:VISIBLE);
        }
        String action=cast?getContext().getString(R.string.yt_cast_queue_open,
                count.replace("/",getContext().getString(R.string.yt_cast_queue_of))):"Expand queue";
        if(!TextUtils.equals(getContentDescription(),action))setContentDescription(action);
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo node){
        super.onInitializeAccessibilityNodeInfo(node);
        // TalkBack focuses the whole button, so include the visible next or last title.
        if(preview!=null && !TextUtils.isEmpty(preview.getText()))
            node.setContentDescription(getContentDescription()+", "+preview.getText());
    }

    // QueueDock claims vertical resizes before they reach its children. All placements
    // still need to distinguish a tap from a horizontal or cancelled gesture.
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            startX=event.getRawX();
            startY=event.getRawY();
            cancelled=dragged=false;
        }else if(action==MotionEvent.ACTION_POINTER_DOWN){
            cancelled=true;
        }else if(action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP){
            float dx=Math.abs(event.getRawX()-startX), up=startY-event.getRawY();
            if(dx>=slop && dx>=Math.abs(up) || up<=-slop)cancelled=true;
            // Returning to the starting point after a drag must not turn it into a tap.
            if(up>=slop)dragged=true;
            if(action==MotionEvent.ACTION_UP && (cancelled || dragged)){
                MotionEvent cancel=MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                if(placement==Placement.FLOATING && !cancelled && up>=Math.max(2*slop,dp(40)))performClick();
                return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }
}
