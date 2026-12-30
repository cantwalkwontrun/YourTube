package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Mobile view primitives. Always use the current window's density and text settings. */
final class PhoneUi {
    static final int BG=0xff0b0c10, INK=0xffdedfe4, RED=0xffff0033;
    static final int SURFACE=0xff212121, CHIP=0xff292929;
    static final int TARGET=48, ROW=52, GUTTER=12, ICON=21;
    private PhoneUi(){}

    /** A short-lived panel takes the host window's text preferences when opened. */
    abstract static class Panel {
        final android.app.Activity host;
        private final boolean large,contrast;

        Panel(android.app.Activity host,boolean large,boolean contrast){
            this.host=host;
            this.large=large;
            this.contrast=contrast;
        }

        final int dp(int value){return PhoneUi.dp(host,value);}
        final TextView label(CharSequence text,int size,int color){
            return PhoneUi.label(host,text,size,color,large,contrast);
        }
    }

    static int dp(Context context,int value){
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(Context context,int color,int radius){
        GradientDrawable background=new GradientDrawable();
        background.setCornerRadius(dp(context,radius));
        background.setColor(color);
        return background;
    }

    static GradientDrawable panel(Context context,int color,int radius){
        GradientDrawable panel=shape(context,color,0);
        float r=dp(context,radius);
        panel.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        return panel;
    }

    static LinearLayout row(Context context,int background){
        LinearLayout row=new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(background);
        return row;
    }

    static TextView label(Context context,CharSequence text,int sp,int color,boolean large,boolean contrast){
        TextView t=new TextView(context);
        t.setText(text);
        t.setTextSize(sp+(large && sp>11?2:0));
        t.setTextColor(contrast && color!=RED?Color.WHITE:color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        int x=dp(context,10),y=dp(context,3);
        t.setPadding(x,y,x,y);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static ImageView icon(Context context,int id,String name,Runnable click){
        ImageView icon=new ImageView(context);
        icon.setImageResource(id);
        icon.setColorFilter(Color.WHITE);
        icon.setContentDescription(name);
        int pad=dp(context,GUTTER);
        icon.setPadding(pad,pad,pad,pad);
        PhoneMotion.responsive(icon);
        icon.setOnClickListener(v->click.run());
        return icon;
    }

    static void actionRow(TextView item,Runnable click){
        item.setMinHeight(dp(item.getContext(),ROW));
        item.setGravity(Gravity.CENTER_VERTICAL);
        PhoneMotion.responsive(item);
        item.setOnClickListener(v->click.run());
    }
}
