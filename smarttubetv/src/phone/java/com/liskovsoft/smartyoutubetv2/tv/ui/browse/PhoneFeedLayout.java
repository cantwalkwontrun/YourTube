package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Keep cards as direct children for paging, focus and scroll anchors. */
final class PhoneFeedLayout extends LinearLayout {
    static final class Card extends LayoutParams {
        Card(){super(MATCH_PARENT,WRAP_CONTENT);}
    }
    private int columns=1;
    int columns(){return columns;}

    PhoneFeedLayout(Context context){
        super(context);
        setOrientation(VERTICAL);
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);
        columns=1;
        if(MeasureSpec.getMode(widthSpec)==MeasureSpec.EXACTLY){
            // Compact feeds have no Card children. Avoid scanning the entire list
            // on every append when the screen cannot fit a grid anyway.
            int capacity=width/Math.max(1,Math.round(360*getResources().getDisplayMetrics().density));
            for(int i=0,n=getChildCount();capacity>1 && i<n;i++){
                View child=getChildAt(i);
                if(child.getVisibility()!=GONE && child.getLayoutParams() instanceof Card){
                    columns=capacity;
                    break;
                }
            }
        }
        if(columns==1){super.onMeasure(widthSpec,heightSpec);return;}
        setMeasuredDimension(width,resolveSize(rows(width,true),heightSpec));
    }

    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        if(columns==1)super.onLayout(changed,l,t,r,b);
        else rows(r-l,false);
    }

    private int rows(int width,boolean measure){
        boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
        int y=0,col=0,height=0;
        for(int i=0,n=getChildCount();i<n;i++){
            View child=getChildAt(i);
            if(child.getVisibility()==GONE)continue;
            android.view.ViewGroup.LayoutParams params=child.getLayoutParams();
            int count=params instanceof Card?columns:1;
            // A full-width action starts a new row even after a partial card row.
            if(count==1 && col>0){
                y+=height;
                col=height=0;
            }
            int index=rtl?count-1-col:col;
            int left=index*width/count,right=(index+1)*width/count;
            if(measure){
                int h=params.height;
                child.measure(MeasureSpec.makeMeasureSpec(right-left,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.max(0,h),h<0?MeasureSpec.UNSPECIFIED:MeasureSpec.EXACTLY));
            }else child.layout(left,y,right,y+child.getMeasuredHeight());
            height=Math.max(height,child.getMeasuredHeight());
            if(++col==count){
                y+=height;
                col=height=0;
            }
        }
        return y+height;
    }
}
