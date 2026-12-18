package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.RecyclerView;

public final class PanelStyle {
    private PanelStyle() {}
    private static int px(View v,int p) {
        return Math.round(v.getResources().getDisplayMetrics().widthPixels*p/1280f);
    }
    private static GradientDrawable surface(View v,int color,int border,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(v,radius));
        if(border!=0)d.setStroke(px(v,2),border);
        return d;
    }
    public static void field(View v) {
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},surface(v,0xff252732,0xfff5f5f8,10));
        d.addState(new int[]{},surface(v,0xff191b22,0xff414550,10));
        v.setBackgroundTintList(null);
        v.setBackground(d);
        v.setPadding(px(v,12),0,px(v,12),0);
    }
    public static void apply(View root) {
        if(root==null)return;
        root.setBackgroundColor(0xff15161d);
        TextView title=root.findViewById(androidx.leanback.preference.R.id.decor_title);
        if(title!=null) {
            GradientDrawable mark=surface(title,0xffff3348,0,4);
            mark.setBounds(0,0,px(title,6),px(title,23));
            title.setCompoundDrawables(mark,null,null,null);
            title.setCompoundDrawablePadding(px(title,10));
            title.setTextColor(0xfffafaff);
        }
        root.post(()->decorate(root));
    }
    private static void decorate(View v) {
        if(v instanceof RecyclerView) {
            RecyclerView list=(RecyclerView)v;
            for(int n=0;n<list.getChildCount();n++) row(list.getChildAt(n));
            list.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
                public void onChildViewAttachedToWindow(View child){row(child);}
                public void onChildViewDetachedFromWindow(View child){}
            });
        } else if(v instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++) decorate(group.getChildAt(i));
        }
    }
    private static void row(View item) {
        StateListDrawable d=new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused},surface(item,0xff50232d,0xffff6676,10));
        d.addState(new int[]{android.R.attr.state_selected},surface(item,0xff38232d,0,10));
        d.addState(new int[]{},surface(item,0xff191a22,0,10));
        item.setBackground(d);
    }
}
