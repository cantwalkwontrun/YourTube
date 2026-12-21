package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.Locale;

final class SettingsIcons {
    private SettingsIcons(){}
    static void attach(TextView label,String name,int size,int gap){
        int icon=resolve(name.toLowerCase(Locale.ROOT));
        if(icon==0)return;
        Drawable glyph=androidx.core.content.ContextCompat.getDrawable(label.getContext(),icon).mutate();
        if(icon==R.drawable.yt_dearrow){
            // Preserve ring contrast in the logo from https://dearrow.ajay.app/icons/icon-96x96.png
            ColorMatrix grey=new ColorMatrix();
            grey.setSaturation(0f);
            ColorMatrix contrast=new ColorMatrix();
            contrast.setScale(1.25f,1.25f,1.25f,1f);
            grey.postConcat(contrast);
            glyph.setColorFilter(new ColorMatrixColorFilter(grey));
        }else glyph.setTint(0xffeeeeee);
        glyph.setBounds(0,0,size,size);
        label.setCompoundDrawablesRelative(glyph,null,null,null);
        label.setCompoundDrawablePadding(gap);
    }
    static int resolve(String name){
        if(name.contains("licences"))return R.drawable.yt_pref_info;
        if(name.equals("nearby link"))return R.drawable.yt_pref_cast;
        if(name.contains("voice search") || name.contains("microphone"))return R.drawable.yt_pref_mic;
        if(name.contains("nearby") || name.contains("bluetooth"))return R.drawable.yt_pref_bluetooth;
        if(name.contains("backup") || name.contains("restore") || name.contains("import") || name.contains("export") || name.equals("yourtube preferences"))return R.drawable.yt_pref_exchange;
        if(name.startsWith("reset"))return R.drawable.ic_refresh_white;
        if(name.contains("gesture"))return R.drawable.yt_pref_nav;
        if(name.contains("repeat while"))return R.drawable.yt_pref_volume;
        if(name.contains("linked devices"))return R.drawable.yt_pref_bluetooth;
        if(name.equals("about sponsorblock"))return R.drawable.yt_pref_info;
        if(name.equals("paid content notification"))return R.drawable.yt_action_bell;
        if(name.equals("skip only once"))return R.drawable.yt_action_next;
        if(name.equals("minimum length"))return R.drawable.yt_pref_history;
        if(name.equals("service and drafts"))return R.drawable.yt_pref_exchange;
        if(name.contains("chapter"))return R.drawable.yt_pref_list;
        if(name.contains("advanced skip"))return R.drawable.yt_pref_filter;
        if(name.contains("exclusive access"))return R.drawable.yt_pref_lock;
        if(name.contains("mute segments"))return R.drawable.yt_pref_volume;
        if(name.contains("ask before skipping"))return R.drawable.yt_action_bell;
        if(name.equals("service status"))return R.drawable.yt_pref_live;
        if(name.contains("sponsorblock"))return R.drawable.yt_sponsor;
        if(name.contains("dearrow"))return R.drawable.yt_dearrow;
        if(name.equals("app updates"))return R.drawable.yt_pref_download;
        if(name.contains("thumbnail") || name.contains("image"))return R.drawable.yt_pref_image;
        if(name.contains("caption") || name.contains("subtitle"))return R.drawable.yt_cc;
        if(name.contains("speed"))return R.drawable.yt_speed;
        if(name.contains("history") || name.contains("clock") || name.contains("time") || name.contains("sleep") || name.contains("delay"))return R.drawable.yt_pref_history;
        if(name.contains("progress") || name.contains("marker") || name.contains("seek") || name.contains("threshold"))return R.drawable.yt_pref_progress;
        if(name.contains("miniplayer") || name.contains("picture-in-picture") || name.contains("compact player"))return R.drawable.yt_pref_mini;
        if(name.contains("sidebar") || name.contains("navigation"))return R.drawable.yt_pref_nav;
        if(name.contains("comment") || name.contains("chat"))return R.drawable.yt_pref_chat;
        if(name.contains("channel"))return R.drawable.yt_pref_channels;
        if(name.contains("grid") || name.contains("tile") || name.contains("card") || name.contains("layout"))return R.drawable.yt_pref_grid;
        if(name.contains("appearance") || name.contains("colour") || name.contains("color") || name.contains("theme"))return R.drawable.yt_pref_palette;
        if(name.contains("account") || name.contains("sign in") || name.contains("sign-in") || name.contains("profile") || name.contains("member") || name.contains("collaboration"))return R.drawable.yt_pref_user;
        if(name.contains("language") || name.contains("region") || name.contains("dubbed"))return R.drawable.yt_pref_language;
        if(name.contains("podcast"))return R.drawable.yt_pref_mic;
        if(name.contains("cast") || name.contains("pairing") || name.contains("remote control"))return R.drawable.yt_pref_cast;
        if(name.contains("live"))return R.drawable.yt_pref_live;
        if(name.contains("mixes") || name.contains("music"))return R.drawable.yt_pref_music;
        if(name.contains("upcoming") || name.contains("date"))return R.drawable.yt_pref_calendar;
        if(name.contains("download") || name.contains("update"))return R.drawable.yt_pref_download;
        if(name.contains("watched") || name.contains("views") || name.contains("visibility"))return R.drawable.yt_pref_eye;
        if(name.contains("password") || name.contains("parental") || name.contains("privacy") || name.contains("paid"))return R.drawable.yt_pref_lock;
        if(name.contains("featured") || name.contains("ai-labelled"))return R.drawable.yt_pref_star;
        if(name.contains("search"))return R.drawable.yt_pref_search;
        if(name.contains("menu") || name.contains("playlist") || name.contains("queue") || name.contains("up next") || name.contains("library"))return R.drawable.yt_pref_list;
        if(name.contains("volume") || name.contains("audio") || name.contains("sound"))return R.drawable.yt_pref_volume;
        if(name.contains("screen") || name.contains("contrast") || name.contains("display") || name.contains("quality") || name.contains("resolution") || name.contains("scale") || name.contains("afr") || name.contains("refresh rate"))return R.drawable.yt_pref_display;
        if(name.contains("about") || name.contains("diagnostic"))return R.drawable.yt_pref_info;
        if(name.contains("filter") || name.contains("hide shorts") || name.contains("hide videos") || name.contains("duration"))return R.drawable.yt_pref_filter;
        if(name.contains("play") || name.contains("films") || name.contains("video"))return R.drawable.yt_pref_play;
        if(name.contains("settings"))return R.drawable.yt_settings;
        return 0;
    }
}
