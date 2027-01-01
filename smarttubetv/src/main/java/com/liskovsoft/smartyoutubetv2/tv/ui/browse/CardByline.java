package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.text.TextUtils;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Keep channel, view count and age together on one line. */
// Created only in code with required runtime dependencies. No XML inflation.
@android.annotation.SuppressLint("ViewConstructor")
final class CardByline extends LinearLayout {
    private final TextView channel, stats;
    private int measuredWidth=-1;
    private String full="", compact="", shortest="";

    CardByline(TextView channel,TextView stats){
        super(channel.getContext());
        this.channel=channel;
        this.stats=stats;
        setBaselineAligned(true);
        channel.setSingleLine(true);
        channel.setEllipsize(TextUtils.TruncateAt.END);
        stats.setSingleLine(true);
        stats.setEllipsize(TextUtils.TruncateAt.END);
        addView(channel,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
        addView(stats,new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT));
    }

    void bind(CardMetadata meta){
        measuredWidth=-1;
        VerifiedUploader.bind(channel,meta!=null && meta.verified);
        full=meta==null?"":meta.bylineStats(false,false);
        compact=meta==null?"":meta.bylineStats(true,false);
        shortest=meta==null?"":meta.bylineStats(true,true);
        stats.setContentDescription(meta==null?"":meta.stats);
        stats.setVisibility(full.isEmpty()?GONE:VISIBLE);
        stats.setText(full);
        requestLayout();
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int width=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();
        if(width>0 && width!=measuredWidth && MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED){
            measuredWidth=width;
            int statPad=stats.getCompoundPaddingLeft()+stats.getCompoundPaddingRight();
            int channelPad=channel.getCompoundPaddingLeft()+channel.getCompoundPaddingRight();
            int desired=(int)Math.ceil(android.text.Layout.getDesiredWidth(channel.getText(),channel.getPaint()))+channelPad;
            int budget=Math.max(width*2/5,width-desired);
            String label=full;
            float textWidth=stats.getPaint().measureText(label);
            if(textWidth+statPad>budget)textWidth=stats.getPaint().measureText(label=compact);
            if(textWidth+statPad>budget)textWidth=stats.getPaint().measureText(label=shortest);
            if(!TextUtils.equals(label,stats.getText()))stats.setText(label);
            int used=label.isEmpty()?0:Math.min(Math.max(budget,width*3/5),
                    statPad+(int)Math.ceil(textWidth)+1);
            channel.getLayoutParams().width=label.isEmpty()?width:Math.max(1,Math.min(desired+1,width-used));
            stats.getLayoutParams().width=used;
        }
        super.onMeasure(widthSpec,heightSpec);
    }
}
