package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.view.*;
import android.widget.*;

/** Preview a drag locally, then commit a single relative move on release. */
final class QueueDrag implements View.OnTouchListener, Runnable {
    static void styleGrip(ImageView grip,boolean draggable){
        android.content.Context context=grip.getContext();
        int vertical=PhoneUi.dp(context,14);
        grip.setPaddingRelative(PhoneUi.dp(context,10),vertical,PhoneUi.dp(context,4),vertical);
        if(draggable && android.os.Build.VERSION.SDK_INT>=29){
            int radius=PhoneUi.dp(context,24);
            grip.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
                int centre=(b-t)/2;
                view.setSystemGestureExclusionRects(java.util.Collections.singletonList(
                        new android.graphics.Rect(0,Math.max(0,centre-radius),r-l,Math.min(b-t,centre+radius))));
            });
        }
    }

    interface Move { void by(int delta); }
    private final ScrollView scroll;
    private final LinearLayout feed;
    private final View row;
    private final Move move;
    private final int slop,edge,fixedRows;
    private final int[] location=new int[2];
    private float downX,down,y;
    private int start,from,to;
    private boolean dragging, cancelled;
    private android.graphics.drawable.Drawable original;

    QueueDrag(ScrollView scroll,LinearLayout feed,View row,Move move){
        this(scroll,feed,row,0,move);
    }

    QueueDrag(ScrollView scroll,LinearLayout feed,View row,int fixedRows,Move move){
        this.fixedRows=fixedRows;
        this.scroll=scroll;
        this.feed=feed;
        this.row=row;
        this.move=move;
        slop=ViewConfiguration.get(row.getContext()).getScaledTouchSlop();
        edge=Math.round(56*row.getResources().getDisplayMetrics().density);
    }

    @Override public boolean onTouch(View handle,MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)cancelled=false;
        if(cancelled)return true;
        // A sideways swipe can return to the grip or cross slop only on release.
        // Once a vertical drag starts, let the finger drift to either side.
        float dx=Math.abs(event.getRawX()-downX);
        boolean sideways=!dragging && (action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP)
                && dx>slop && dx>=Math.abs(event.getRawY()-down);
        if(event.getPointerCount()>1 || sideways){
            cancelled=true;
            reset();
            return true;
        }
        switch(action){
            case MotionEvent.ACTION_DOWN:
                from=to=feed.indexOfChild(row);
                if(from<fixedRows)return false;
                handle.getParent().requestDisallowInterceptTouchEvent(true);
                start=scroll.getScrollY();
                downX=event.getRawX();
                down=y=event.getRawY();
                return true;
            case MotionEvent.ACTION_MOVE:
                y=event.getRawY();
                if(!dragging && Math.abs(y-down)>slop){
                    dragging=true;
                    row.setTranslationZ(edge/8f);
                    original=row.getBackground();
                    row.setBackground(new android.graphics.drawable.ColorDrawable(0xff303030));
                    row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    scroll.postOnAnimation(this);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                boolean drop=action==MotionEvent.ACTION_UP && row.getParent()==feed;
                if(drop && (dragging || Math.abs(event.getRawY()-down)>slop)){
                    y=event.getRawY();
                    if(!dragging){
                        original=row.getBackground();
                        dragging=true;
                    }
                    preview();
                }
                boolean tap=!dragging;
                reset();
                if(drop && tap)handle.performClick();
                else if(drop && to!=from)move.by(to-from);
                return true;
            default:return true;
        }
    }

    @Override public void run(){
        if(!dragging)return;
        if(row.getParent()!=feed || !row.isAttachedToWindow()){reset();return;}
        scroll.getLocationOnScreen(location);
        float local=y-location[1];
        int zone=Math.min(edge,scroll.getHeight()/2);
        float speed=local<zone?local-zone:Math.max(0,local-scroll.getHeight()+zone);
        scroll.scrollBy(0,Math.round(Math.max(-edge,Math.min(edge,speed))/6f));
        preview();
        scroll.postOnAnimation(this);
    }

    private void preview(){
        float shift=y-down+scroll.getScrollY()-start;
        if(fixedRows>0 && feed.getChildCount()>fixedRows)
            shift=Math.max(shift,feed.getChildAt(fixedRows).getTop()-row.getTop());
        row.setTranslationY(shift);
        float centre=row.getTop()+row.getHeight()/2f+shift;
        to=from;
        for(int i=fixedRows;i<feed.getChildCount();i++){
            View other=feed.getChildAt(i);
            if(other==row)continue;
            // Move as soon as the dragged centre enters the target row.
            boolean before=i<from && centre<other.getBottom();
            boolean after=i>from && centre>=other.getTop();
            if(before)to=Math.min(to,i);
            if(after)to=i;
            other.setTranslationY(before?row.getHeight():after?-row.getHeight():0);
        }
    }

    void reset(){
        scroll.removeCallbacks(this);
        scroll.requestDisallowInterceptTouchEvent(false);
        if(!dragging)return;
        dragging=false;
        row.setTranslationZ(0);
        row.setBackground(original);
        row.setTranslationY(0);
        for(int i=0;i<feed.getChildCount();i++)feed.getChildAt(i).setTranslationY(0);
    }
}
