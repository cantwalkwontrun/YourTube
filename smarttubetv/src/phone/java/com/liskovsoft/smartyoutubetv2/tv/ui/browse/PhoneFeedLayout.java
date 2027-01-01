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
        private ChannelPicture portrait;
        void portrait(ChannelPicture picture){
            if(!hasArtworkWindow())return;
            portrait=picture;
            picture.useArtworkWindow();
        }
        void artwork(Runnable load,Runnable clear){
            this.load=load;
            this.clear=clear;
        }
        boolean hasArtworkWindow(){return load!=null;}
        boolean canUpdateArtwork(){return load==null || loaded;}
        void release(){
            if(!loaded)return;
            loaded=false;
            if(portrait!=null)portrait.setArtworkActive(false);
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
                if(portrait!=null)portrait.setArtworkActive(true);
            }
        }
    }

    // Index only laid-out cards. A grid row can contain different heights, so
    // search by top and allow for the tallest card crossing the upper edge.
    private final java.util.ArrayList<View> artworkRows=new java.util.ArrayList<>();
    private int tallest,first,last;
    private boolean indexed;

    private int lowerBound(int top){
        int lo=0,hi=artworkRows.size();
        while(lo<hi){
            int mid=(lo+hi)>>>1;
            if(artworkRows.get(mid).getTop()<top)lo=mid+1;
            else hi=mid;
        }
        return lo;
    }

    private void updateRange(int from,int to,int y,int height){
        for(int i=from;i<to;i++){
            View row=artworkRows.get(i);
            ((Card)row.getLayoutParams()).update(row,y,height);
        }
    }

    void updateArtwork(int y,int height){
        if(height<=0)return;
        if(!indexed){
            artworkRows.clear();
            tallest=0;
            for(int i=0,n=getChildCount();i<n;i++){
                View row=getChildAt(i);
                android.view.ViewGroup.LayoutParams params=row.getLayoutParams();
                if(!(params instanceof Card) || !((Card)params).hasArtworkWindow())continue;
                // Reflow can move a previously loaded card anywhere. Reconcile
                // it here, without a second pass over the whole feed.
                ((Card)params).update(row,y,height);
                if(row.getVisibility()==GONE || row.getHeight()==0)continue;
                artworkRows.add(row);
                tallest=Math.max(tallest,row.getHeight());
            }
        }
        int start=lowerBound(y-2*height-tallest+1),end=lowerBound(y+3*height);
        if(indexed){
            updateRange(first,Math.min(last,start),y,height);
            updateRange(Math.max(first,end),last,y,height);
            updateRange(start,end,y,height);
        }
        indexed=true;
        first=start;
        last=end;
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
        setOnHierarchyChangeListener(new OnHierarchyChangeListener(){
            @Override public void onChildViewAdded(View parent,View child){indexed=false;}
            @Override public void onChildViewRemoved(View parent,View child){
                indexed=false;
                artworkRows.clear();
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
        indexed=false;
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
