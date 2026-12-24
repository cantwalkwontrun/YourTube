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
            for(int i=0;i<getChildCount();i++){
                if(getChildAt(i).getLayoutParams() instanceof Card){
                    columns=Math.max(1,width/Math.round(360*getResources().getDisplayMetrics().density));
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
        int y=0;
        for(int i=0;i<getChildCount();){
            boolean card=getChildAt(i).getLayoutParams() instanceof Card;
            int count=card?columns:1;
            int height=0;
            for(int col=0;col<count && i<getChildCount();col++,i++){
                View child=getChildAt(i);
                if(card && !(child.getLayoutParams() instanceof Card))break;
                int index=getLayoutDirection()==LAYOUT_DIRECTION_RTL?count-1-col:col;
                int left=index*width/count,right=(index+1)*width/count;
                if(measure){
                    int h=child.getLayoutParams().height;
                    child.measure(MeasureSpec.makeMeasureSpec(right-left,MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(Math.max(0,h),h<0?MeasureSpec.UNSPECIFIED:MeasureSpec.EXACTLY));
                }else child.layout(left,y,right,y+child.getMeasuredHeight());
                height=Math.max(height,child.getMeasuredHeight());
            }
            y+=height;
        }
        return y;
    }
}
