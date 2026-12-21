package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Color;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.atomic.AtomicBoolean;

/** A read-only compatibility catalogue. Never imports servers, permissions, executable code or skip decisions. */
public final class SponsorCatalog {
    private SponsorCatalog() {}
    private static final String BASE="https://raw.githubusercontent.com/ajayyy/";
    private static final String EXT=BASE+"SponsorBlock/master/";
    private static final String WIKI="https://wiki.sponsor.ajay.app/w/";
    private static final String KEY="yourtube_sponsor_extra_categories";
    private static final AtomicBoolean busy=new AtomicBoolean();
    private static final Set<String> TIMED=new HashSet<>(Arrays.asList("skip","mute","poi","chapter"));
    private static final Map<String,Set<String>> BUILTIN=new LinkedHashMap<>();
    static {
        for(String k:new String[]{"sponsor","selfpromo"}) known(k,"skip","mute","full");
        for(String k:new String[]{"interaction","intro","outro","preview","hook","filler"}) known(k,"skip","mute");
        known("exclusive_access","full");known("poi_highlight","poi");known("music_offtopic","skip");known("chapter","chapter");
    }
    private static void known(String k,String... actions){BUILTIN.put(k,new HashSet<>(Arrays.asList(actions)));}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("sponsor_catalog_v1",Context.MODE_PRIVATE);}
    private static String identifier(Object value) throws IOException {
        if(!(value instanceof String) || !((String)value).matches("[a-z][a-z0-9_]{0,47}"))throw new IOException();
        return (String)value;
    }
    static final class Snapshot {
        final Set<String> extra=new LinkedHashSet<>(), review=new LinkedHashSet<>(), all=new LinkedHashSet<>();
        final Map<String,String> links=new HashMap<>();
    }
    static Snapshot parse(JSONObject config)throws Exception{
        Snapshot result=new Snapshot();
        JSONArray categories=config.getJSONArray("categoryList");
        JSONObject support=config.getJSONObject("categorySupport"), links=config.getJSONObject("wikiLinks");
        if(categories.length()>64 || categories.length()!=support.length())throw new IOException();
        for(int i=0;i<categories.length();i++){
            String name=identifier(categories.get(i));
            if(!result.all.add(name))throw new IOException();
            JSONArray actions=support.getJSONArray(name);
            if(actions.length()==0 || actions.length()>12)throw new IOException();
            Set<String> types=new HashSet<>();
            for(int j=0;j<actions.length();j++)if(!types.add(identifier(actions.get(j))))throw new IOException();
            if(!BUILTIN.containsKey(name) && TIMED.containsAll(types))result.extra.add(name);
            else if(!types.equals(BUILTIN.get(name)))result.review.add(name);
        }
        if(!result.all.contains("sponsor"))throw new IOException();
        for(String name:BUILTIN.keySet())if(!result.all.contains(name))result.review.add(name);
        for(Iterator<String> it=links.keys();it.hasNext();){
            String key=it.next();
            if(!result.all.contains(key) && !"guidelines".equals(key))continue;
            String url=links.getString(key);
            if(!url.startsWith(WIKI) || !url.substring(WIKI.length()).matches("[A-Za-z0-9_:/()-]{1,160}"))throw new IOException();
            result.links.put(key,url);
        }
        if(!result.links.containsKey("guidelines"))throw new IOException();
        return result;
    }
    private static String read(String url,int max)throws IOException{
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(6000);conn.setReadTimeout(7000);conn.setInstanceFollowRedirects(false);
        try{
            if(conn.getResponseCode()!=200)throw new IOException();
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){
                    if(bytes.size()+n>max)throw new IOException();
                    bytes.write(buf,0,n);
                }
                return bytes.toString("UTF-8");
            }
        }finally{conn.disconnect();}
    }
    static String clean(JSONObject messages,String key,int max){
        JSONObject row=messages.optJSONObject(key);
        String text=row==null?"":row.optString("message","");
        return text.length()<=max && !text.matches("(?s).*[\\p{Cc}\\p{Cf}<>].*")?text:"";
    }
    private static String join(Set<String> values){return android.text.TextUtils.join(",",values);}
    private static Set<String> split(String value){
        Set<String> keys=new LinkedHashSet<>(Arrays.asList((value==null?"":value).split(",")));
        keys.remove("");return keys;
    }
    private static final Pattern COLOURS=Pattern.compile("\"((?:preview-)?[a-z][a-z0-9_]{0,47})\"\\s*:\\s*\\{\\s*color:\\s*\"(#[A-Fa-f0-9]{6})\"");
    private static void refresh(SharedPreferences store)throws Exception{
        Snapshot result=parse(new JSONObject(read(EXT+"config.json.example",65536)));
        SharedPreferences.Editor write=store.edit().putString("extra",join(result.extra)).putString("review",join(result.review))
                .putString("categories",join(result.all));
        for(Map.Entry<String,String> e:result.links.entrySet())write.putString("link."+e.getKey(),e.getValue());
        boolean partial=false;
        try{
            JSONObject messages=new JSONObject(read(BASE+"ExtensionTranslations/master/en/messages.json",524288));
            for(String key:result.all){
                String name=clean(messages,"category_"+key,80);
                String description=clean(messages,"category_"+key+"_description",600);
                if(!name.isEmpty())write.putString("name."+key,name);
                if(!description.isEmpty())write.putString("description."+key,description);
            }
        }catch(Exception ignored){partial=true;}
        try{
            Matcher m=COLOURS.matcher(read(EXT+"src/config.ts",262144));
            int count=0;
            while(m.find()){
                if(!result.all.contains(m.group(1).replaceFirst("^preview-","")))continue;
                write.putInt("colour."+m.group(1),Color.parseColor(m.group(2)));count++;
            }
            if(count==0)partial=true;
        }catch(Exception ignored){partial=true;}
        write.putBoolean("partial",partial).putLong("ok",System.currentTimeMillis()).apply();
    }
    public static void check(Context context){
        SharedPreferences store=prefs(context);
        long now=System.currentTimeMillis(),last=store.getLong("attempt",0);
        long delay=store.getLong("ok",0)>=last && !store.getBoolean("partial",false)?604800000L:86400000L;
        if(store.getBoolean("auto",true) && (now<last || now-last>=delay))checkNow(context,null);
    }
    public static boolean checkNow(Context context,Runnable callback){
        if(!busy.compareAndSet(false,true))return false;
        SharedPreferences store=prefs(context);
        store.edit().putLong("attempt",System.currentTimeMillis()).apply();
        new Thread(()->{
            try{refresh(store);}catch(Exception ignored){/* Keep the last validated metadata. */}
            finally{
                busy.set(false);
                if(callback!=null)new Handler(Looper.getMainLooper()).post(callback);
            }
        },"SponsorCatalog").start();
        return true;
    }
    public static boolean automatic(Context c){return prefs(c).getBoolean("auto",true);}
    public static void automatic(Context c,boolean enable){prefs(c).edit().putBoolean("auto",enable).apply();}
    public static String status(Context c){
        SharedPreferences store=prefs(c);
        long last=store.getLong("ok",0);
        String message=last==0?"Using built-in categories.":"Last checked "+java.text.DateFormat.getDateInstance().format(new Date(last))+".";
        if(busy.get())message+=" Checking…";
        else if(store.getLong("attempt",0)>last)message+=" Check failed. Saved catalogue retained.";
        else if(store.getBoolean("partial",false))message+=" Some names or colours could not be refreshed.";
        String review=store.getString("review","");
        if(!review.isEmpty())message+=" Changes needing app review: "+review.replace(",",", ")+".";
        return message;
    }
    public static Set<String> available(Context c){return split(prefs(c).getString("extra",""));}
    public static Set<String> categories(Context c){return split(prefs(c).getString("categories",join(BUILTIN.keySet())));}
    public static Set<String> extraCategories(Context c){
        Set<String> keys=available(c);
        if(!keys.isEmpty())keys.retainAll(split(AppPrefs.instance(c).getProfileData(KEY)));
        return keys;
    }
    public static boolean toggle(Context c,String key){
        if(!available(c).contains(key))return false;
        Set<String> enabled=extraCategories(c);
        if(!enabled.remove(key))enabled.add(key);
        return AppPrefs.instance(c).setProfileData(KEY,join(enabled));
    }
    public static String guidelines(Context c){return prefs(c).getString("link.guidelines",WIKI+"Guidelines");}
    public static String link(Context c,String key){return prefs(c).getString("link."+key,guidelines(c));}
    public static int defaultColor(Context c,String key,boolean draft,int fallback){
        return prefs(c).getInt("colour."+(draft?"preview-":"")+key,fallback);
    }
    public static String label(Context c,String key,String fallback){return prefs(c).getString("name."+key,fallback);}
    public static String description(Context c,String key){return prefs(c).getString("description."+key,"");}
}