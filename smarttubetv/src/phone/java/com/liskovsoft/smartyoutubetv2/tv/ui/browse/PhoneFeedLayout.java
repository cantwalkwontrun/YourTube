package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/** Keep cards as direct children for paging, focus and scroll anchors. */
final class PhoneFeedLayout extends LinearLayout {
    static final class Card extends LayoutParams {
        Card(){super(MATCH_PARENT,WRAP_CONTENT);}
        private Runnable load,clear;
        private boolean loaded;
        void artwork(Runnable load,Runnable clear){
            this.load=load;
            this.clear=clear;
        }
        boolean canUpdateArtwork(){return load==null || loaded;}
        void release(){
            if(!loaded)return;
            loaded=false;
            clear.run();
        }
        void update(View row,int y,int height){
            if(load==null)return;
            if(row.getHeight()==0 || row.getVisibility()!=VISIBLE){release();return;}
            // Prefetch one viewport in either direction. The wider release
            // boundary avoids churn when a finger reverses near a row edge.
            int top=row.getTop()-y,bottom=row.getBottom()-y;
            if(loaded){
                if(bottom<=-2*height || top>=3*height)release();
            }else if(bottom>-height && top<2*height){
                loaded=true;
                load.run();
            }
        }
    }

    void updateArtwork(int y,int height){
        if(height<=0)return;
        for(int i=0,n=getChildCount();i<n;i++){
            View row=getChildAt(i);
            android.view.ViewGroup.LayoutParams params=row.getLayoutParams();
            if(params instanceof Card)((Card)params).update(row,y,height);
        }
    }

    private final boolean browse;
    private int columns=1;
    int columns(){return columns;}

    PhoneFeedLayout(Context context){this(context,false);}

    PhoneFeedLayout(Context context,boolean browse){
        super(context);
        this.browse=browse;
        setOrientation(VERTICAL);
        // The public onViewRemoved override is only available from API 23.
        if(browse)setOnHierarchyChangeListener(new OnHierarchyChangeListener(){
            @Override public void onChildViewAdded(View parent,View child){}
            @Override public void onChildViewRemoved(View parent,View child){
                if(child.getLayoutParams() instanceof Card)((Card)child.getLayoutParams()).release();
            }
        });
    }

    int columnsForWidth(int width){
        // An unfolded window can fit two 300 dp cards. Keep the usual 360 dp
        // target for additional columns and for feeds embedded in the player.
        float density=getResources().getDisplayMetrics().density;
        int minimum=browse && width>=Math.round(600*density)?2:1;
        return Math.max(minimum,width/Math.max(1,Math.round(360*density)));
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec);
        columns=1;
        if(MeasureSpec.getMode(widthSpec)==MeasureSpec.EXACTLY){
            // Avoid scanning the entire list on narrow windows.
            int capacity=columnsForWidth(width);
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
