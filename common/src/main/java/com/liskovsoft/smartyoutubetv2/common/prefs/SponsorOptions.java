package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import org.json.JSONObject;
import java.util.*;

/** Stores chapter visibility, highlight behavior and segment display preferences. */
public final class SponsorOptions {
    public static final String KEY="yourtube_sponsor_display_v1";
    public static final String POINT="poi_highlight";
    public static final String[] HIGHLIGHTS={"Disabled","Show in seek bar","Ask when video loads","Auto jump to highlight"};
    public static final String[] KEYS={"chapter","segments","label","creator","auto","exclusive","manualFull","mute"};
    public static final String[] LABELS={"SponsorBlock chapters","Show segments as chapters","Current segment beside time","Creator chapters","Automatic YouTube chapters","Exclusive Access badges","Ask before skipping in fully sponsored videos","Allow community mute segments"};
    public static final List<String> DEFAULT_ON=Arrays.asList("chapter","creator","auto","exclusive","mute");
    private final Context context;
    private final AppPrefs prefs;
    private final String scope;
    private final JSONObject data;
    public SponsorOptions(Context context){
        this.context=context; prefs=AppPrefs.instance(context);scope=prefs.activeScope();
        JSONObject raw;
        try{raw=new JSONObject(prefs.getProfileData(KEY));}catch(Exception e){raw=new JSONObject();}
        data=raw;
    }
    public boolean on(String key){return data.optBoolean(key,DEFAULT_ON.contains(key));}
    public int highlight(SponsorBlockData base){
        if(!base.isColorMarkerEnabled(POINT))return 0;
        int v=data.optInt("highlight",1);
        return v==2 || v==3?v:1;
    }
    public void highlight(int index,SponsorBlockData base){
        if(index<0||index>3||!scope.equals(prefs.activeScope()))return;
        if(index==0)base.disableColorMarker(POINT);else base.enableColorMarker(POINT);
        put("highlight",index);
    }
    public void put(String key,Object value){
        if(!scope.equals(prefs.activeScope()))return;
        try{data.put(key,value);prefs.setProfileData(KEY,data.toString());}catch(org.json.JSONException ignored){}
    }
    public int colour(String category,boolean draft,int fallback){
        int normal=data.optInt("colour."+category,fallback);
        int dim=android.graphics.Color.rgb(android.graphics.Color.red(normal)*2/3,android.graphics.Color.green(normal)*2/3,android.graphics.Color.blue(normal)*2/3);
        return draft?data.optInt("draft."+category,SponsorCatalog.defaultColor(context,category,true,dim)):normal;
    }
    public static boolean canJump(long position,long target,long duration,boolean resume){
        return !resume && position>=0 && position<5000 && target>position && target<duration;
    }
}
