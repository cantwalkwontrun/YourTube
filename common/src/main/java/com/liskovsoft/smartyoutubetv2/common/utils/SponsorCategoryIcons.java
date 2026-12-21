package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ImageSpan;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;

/** Category shapes remain distinguishable even when timeline colours coincide. */
public final class SponsorCategoryIcons {
    private SponsorCategoryIcons(){}
    public static int resource(String key){
        switch(key){
            case "sponsor": return R.drawable.yt_segment_sponsor;
            case "selfpromo": return R.drawable.yt_segment_selfpromo;
            case "intro": return R.drawable.yt_segment_intro;
            case "outro": return R.drawable.yt_segment_outro;
            case "interaction": return R.drawable.yt_segment_interaction;
            case "music_offtopic": return R.drawable.yt_segment_music_offtopic;
            case "preview": return R.drawable.yt_segment_preview;
            case "poi_highlight": return R.drawable.yt_segment_poi_highlight;
            case "filler": return R.drawable.yt_segment_filler;
            case "hook": return R.drawable.yt_segment_hook;
            case "chapter": return R.drawable.yt_segment_chapter;
            case "exclusive_access": return R.drawable.yt_segment_exclusive_access;
            default:return 0;
        }
    }
    public static int color(Context context,String key){
        return color(context,key,false);
    }
    public static int color(Context context,String key,boolean draft){
        Integer res=SponsorBlockData.instance(context).getColorRes(key);
        int fallback=res!=null?ContextCompat.getColor(context,res):"exclusive_access".equals(key)?0xff00875e:Color.WHITE;
        fallback=com.liskovsoft.smartyoutubetv2.common.prefs.SponsorCatalog.defaultColor(context,key,false,fallback);
        return new com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions(context).colour(key,draft,fallback);
    }
    public static Drawable icon(Context context,String key,int size){
        int colour=color(context,key);
        GradientDrawable tile=new GradientDrawable();
        tile.setColor(colour);tile.setCornerRadius(size*.29f);
        Drawable line=ContextCompat.getDrawable(context,resource(key)).mutate();
        line=androidx.core.graphics.drawable.DrawableCompat.wrap(line);
        androidx.core.graphics.drawable.DrawableCompat.setTint(line,ColorUtils.calculateLuminance(colour)>.19?0xff090b10:Color.WHITE);
        LayerDrawable icon=new LayerDrawable(new Drawable[]{tile,line});
        int inset=Math.round(size*.13f);
        icon.setLayerInset(1,inset,inset,inset,inset);
        icon.setBounds(0,0,size,size);
        return icon;
    }
    public static CharSequence label(Context context,String key,String title){
        SpannableString label=new SpannableString("\uFFFC   "+title);
        int size=Math.round(context.getResources().getDisplayMetrics().density*22);
        label.setSpan(new ImageSpan(icon(context,key,size),ImageSpan.ALIGN_BOTTOM),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return label;
    }
}
