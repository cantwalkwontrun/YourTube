package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.content.Context;
import com.liskovsoft.youtubeapi.block.SponsorBlockService;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Keeps SponsorBlock service choices separate from individual category actions. */
public final class SponsorServiceOptions {
    private SponsorServiceOptions(){}
    private static final String TRACK="sb.count", REMEMBER="sb.remember", HIDDEN="sb.hidden";
    private static final ExecutorService COUNTS=new ThreadPoolExecutor(0,1,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(16),new ThreadPoolExecutor.DiscardPolicy());
    public static String base(Context c){return SponsorBlockService.base(c);}
    public static boolean beta(Context c){return SponsorBlockService.BETA.equals(base(c));}
    public static boolean custom(Context c){
        String server=base(c);
        return !(SponsorBlockService.MAIN.equals(server)||SponsorBlockService.ALT.equals(server)||SponsorBlockService.BETA.equals(server));
    }
    public static boolean tracking(Context c){return "1".equals(AppPrefs.instance(c).getProfileData(TRACK));}
    public static boolean remember(Context c){return !"0".equals(AppPrefs.instance(c).getProfileData(REMEMBER));}
    public static void track(Context c,boolean value){AppPrefs.instance(c).setProfileData(TRACK,value?"1":"0");}
    public static void remember(Context c,boolean value){AppPrefs.instance(c).setProfileData(REMEMBER,value?"1":"0");}
    private static String key(Context c){return HIDDEN+(beta(c)?".beta":"");}
    private static boolean valid(String uuid){return uuid!=null && uuid.matches("[a-zA-Z0-9_-]{6,128}");}
    public static boolean hidden(Context c,String uuid){
        if(!valid(uuid)||!remember(c)||custom(c))return false;
        String raw=AppPrefs.instance(c).getProfileData(key(c));
        return raw!=null && (","+raw+",").contains(","+uuid+",");
    }
    public static synchronized void vote(Context c,String uuid,int type){
        if(!valid(uuid)||custom(c))return;
        String key=key(c);
        AppPrefs prefs=AppPrefs.instance(c);
        String raw=prefs.getProfileData(key);
        Set<String> ids=new LinkedHashSet<>();
        if(raw!=null && !raw.isEmpty())Collections.addAll(ids,raw.split(","));
        ids.remove(uuid);
        if(type==0 && remember(c))ids.add(uuid);
        while(ids.size()>500)ids.remove(ids.iterator().next());
        prefs.setProfileData(key,android.text.TextUtils.join(",",ids));
    }
    public static void report(Context context,String uuid,String videoId){
        Context c=context.getApplicationContext();
        if(!valid(uuid)||videoId==null||!videoId.matches("[a-zA-Z0-9_-]{11}")||!tracking(c)||custom(c)||beta(c))return;
        String scope=AppPrefs.instance(c).activeScope();
        COUNTS.execute(()->{
            HttpsURLConnection request=null;
            try{
                if(!scope.equals(AppPrefs.instance(c).activeScope())||!tracking(c)||custom(c)||beta(c))return;
                request=(HttpsURLConnection)new URL(SponsorBlockService.MAIN+
                    "/api/viewedVideoSponsorTime?UUID="+uuid+"&videoID="+videoId).openConnection();
                request.setInstanceFollowRedirects(false);
                request.setRequestMethod("POST");request.setConnectTimeout(4000);request.setReadTimeout(4000);
                request.setDoOutput(true);request.setFixedLengthStreamingMode(0);
                request.getOutputStream().close();request.getResponseCode();
            }catch(Exception ignored){/* optional, anonymous and never retried */}
            finally{if(request!=null)request.disconnect();}
        });
    }
}
