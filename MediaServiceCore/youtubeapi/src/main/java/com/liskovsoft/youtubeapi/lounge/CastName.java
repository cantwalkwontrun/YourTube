package com.liskovsoft.youtubeapi.lounge;

import android.content.Context;
import android.content.SharedPreferences;

/** Local to the installation. Never change the receiver ID or sync this with Home filters. */
public final class CastName {
    private static final String FILE="yourtube_local_receiver", KEY="name";
    public static final String DEFAULT="YourTube";
    private CastName(){}

    private static SharedPreferences prefs(Context context){
        return context.getSharedPreferences(FILE,Context.MODE_PRIVATE);
    }
    public static String get(Context context,String fallback){
        if(context==null)return fallback;
        String value=clean(prefs(context).getString(KEY,null));
        return value==null?fallback:value;
    }
    public static String clean(String input){
        if(input==null)return null;
        String value=input.trim();
        if(value.isEmpty() || value.codePointCount(0,value.length())>40)return null;
        boolean visible=false;
        for(int i=0;i<value.length();){
            int cp=value.codePointAt(i);
            if(Character.isISOControl(cp) || Character.getType(cp)==Character.SURROGATE ||
                Character.getType(cp)==Character.LINE_SEPARATOR || Character.getType(cp)==Character.PARAGRAPH_SEPARATOR ||
                (cp>=0x202a && cp<=0x202e) || (cp>=0x2066 && cp<=0x2069))return null;
            if(!Character.isSpaceChar(cp) && Character.getType(cp)!=Character.FORMAT)visible=true;
            i+=Character.charCount(cp);
        }
        return visible?value:null;
    }
    public static boolean save(Context context,String input){
        String value=clean(input);
        if(value==null)return false;
        SharedPreferences.Editor edit=prefs(context).edit();
        if(DEFAULT.equals(value))edit.remove(KEY);
        else edit.putString(KEY,value);
        edit.apply();
        return true;
    }
}
