package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsIcons;

import android.app.Activity;
import android.graphics.Color;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons;
import java.util.*;

/** Controls highlight behavior, playback and segment colors. */
public final class SponsorAdvanced {
    private SponsorAdvanced(){}
    public static void highlight(Activity host,Runnable changed){
        SponsorOptions options=new SponsorOptions(host);
        SponsorBlockData base=SponsorBlockData.instance(host);
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Highlight").setMessage("Jump to the marked moment on a fresh start. Resuming or receiving a cast keeps your position.")
            .setSelectedIndex(options.highlight(base)).setItems(SponsorOptions.HIGHLIGHTS,(d,i)->{
                options.highlight(i,base);changed.run();
            }).show();
    }
    public static void playback(Activity host,Runnable changed){
        SponsorOptions options=new SponsorOptions(host);
        List<String> rows=new ArrayList<>();
        rows.add("Highlight  ·  "+SponsorOptions.HIGHLIGHTS[options.highlight(SponsorBlockData.instance(host))]);
        for(int i=0;i<SponsorOptions.KEYS.length;i++)rows.add(SponsorOptions.LABELS[i]+"  ·  "+(options.on(SponsorOptions.KEYS[i])?"On":"Off"));
        AppPrefs prefs=AppPrefs.instance(host);
        rows.add("Thumbnail labels  ·  "+("1".equals(prefs.getProfileData("mobile.v1.hideSponsorLabels"))?"Off":"On"));
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Highlights, chapters and labels").setItems(rows.toArray(new String[0]),(d,i)->{
            Runnable done=()->{changed.run();playback(host,changed);};
            if(i==0){highlight(host,done);return;}
            if(i==rows.size()-1)prefs.setProfileData("mobile.v1.hideSponsorLabels","1".equals(prefs.getProfileData("mobile.v1.hideSponsorLabels"))?"0":"1");
            else {String key=SponsorOptions.KEYS[i-1];options.put(key,!options.on(key));}
            done.run();
        }).show();
    }
    public static void colours(Activity host,Runnable changed){
        List<CharSequence> labels=new ArrayList<>();
        for(String key:SponsorDraft.CATEGORIES)
            labels.add(SponsorCategoryIcons.label(host,key,SponsorDraft.label(key)));
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Category colours").setItems(labels.toArray(new CharSequence[0]),(d,i)->{
            String key=SponsorDraft.CATEGORIES[i];
            new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle(SponsorDraft.label(key)).setItems(new String[]{"Timeline and icons","Unsubmitted drafts"},(dialog,j)->palette(host,key,j==1,changed)).show();
        }).show();
    }
    private static void palette(Activity host,String key,boolean draft,Runnable changed){
        String[] names={"Default","Green","Yellow","Teal","Pink","Cyan","Blue","Indigo","Violet","Orange","Red","White"};
        int[] colors={0,0xff00ff00,0xffffff00,0xff00875e,0xffff1684,0xff00ffff,0xff2793e6,0xff39569a,0xff7300ff,0xffff9900,0xffff564b,Color.WHITE};
        CharSequence[] labels=new CharSequence[names.length];
        int current=SponsorCategoryIcons.color(host,key,draft);
        for(int i=0;i<names.length;i++){
            SpannableString s=new SpannableString(i==0?names[i]:"●   "+names[i]+(current==colors[i]?"   ✓":""));
            if(i>0)s.setSpan(new ForegroundColorSpan(colors[i]),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            labels[i]=s;
        }
        SponsorOptions options=new SponsorOptions(host);
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle(draft?"Draft colour":"Timeline and icons").setItems(labels,(d,i)->{
            options.put((draft?"draft.":"colour.")+key,i==0?null:Integer.valueOf(colors[i]));
            changed.run();colours(host,changed);
        }).show();
    }
    public static void reset(Activity host,Runnable changed){
        AppPrefs prefs=AppPrefs.instance(host);
        String scope=prefs.activeScope();
        new YourTubeDialog.Builder(host).setTitle("Reset SponsorBlock preferences?")
            .setMessage("Reset playback, colours, channel exceptions and active rules. Keep your contributor ID, saved presets, drafts, votes and server.")
            .setNegativeButton("Cancel",null).setPositiveButton("Reset",(d,i)->{
                if(!scope.equals(prefs.activeScope()))return;
                for(String key:new String[]{SponsorOptions.KEY,"yourtube_sponsor_channels_v1",SponsorRules.KEY,"mobile.v1.hideSponsorLabels","yourtube_sponsor_extra_categories"})prefs.setProfileData(key,key.equals(SponsorRules.KEY)?"[]":key.endsWith("_v1")?"{}":"");
                SponsorServiceOptions.track(host,false);SponsorServiceOptions.remember(host,true);
                SponsorBlockData.instance(host).resetPlaybackDefaults();changed.run();
            }).show();
    }
}
