package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.util.Pair;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.BackupSettings;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Explicit, profile-aware settings only. Never transfer a raw preference file. */
final class SyncPreferences {
    private static final String MOBILE="mobile.v1.";
    private static final String[] APPEARANCE={"menu","menuVersion","pinSidebar","showDate","reduceMotion",
            "highContrast","panel","tile","markers","knob"};
    private static final String[] DEVICE={"layout","margin","text","gridSize"};
    private static final String[] PLAYBACK={"homePlayback","preview","timeoutSeconds"};
    private static final String[] PHONE_STYLE={"compact","large","hideProgress","compactComments","compactPlayer","hideMini","prev"};
    private static final String[] PHONE_DEVICE={"noTap","gestureNoBrightness","gestureNoVolume","gestureSwap",
            "gestureNoHold","gestureNoRepeat","singleVolumeStep","localVolumeKeys"};

    private SyncPreferences() {}

    static JSONObject capture(Context c,String category)throws Exception {
        synchronized(AppPrefs.instance(c)){
            if("sponsor".equals(category)){
                DeArrowData da=DeArrowData.instance(c);
                MainUIData ui=MainUIData.instance(c);
                boolean original=ui.isUnlocalizedTitlesEnabled() && !(da.isDeArrowEnabled() && da.isReplaceTitlesEnabled());
                return new JSONObject().put("sponsorBlock",BackupSettings.captureSync(c))
                        .put("deArrow",da.isDeArrowEnabled()).put("titles",da.isReplaceTitlesEnabled() && !original)
                        .put("thumbnails",da.isReplaceThumbnailsEnabled()).put("originalLanguage",original)
                        .put("thumbQuality",ui.getThumbQuality());
            }
            FeedOptions options=new FeedOptions(c);
            JSONObject out=feed(category,options.snapshot(),null);
            PlayerData p=options.player;
            switch(category){
                case "filters":
                    JSONArray blocked=new JSONArray();
                    for(Pair<String,String> ch:BlockedChannelData.instance(c).getChannelIdsWithNames()){
                        blocked.put(new JSONObject().put("id",ch.first==null?"":ch.first)
                                .put("name",ch.second==null?"":ch.second));
                    }
                    out.put("blocked",blocked);
                    break;
                case "playback":
                    PlayerTweaksData t=PlayerTweaksData.instance(c);
                    out.put("speed",(double)p.getSpeed()).put("speedScope",p.isSpeedPerVideoEnabled()?1:
                            p.isSpeedPerChannelEnabled()?2:p.isAllSpeedEnabled()?3:0)
                        .put("mode",p.getPlaybackMode()).put("skipShorts",p.isSkipShortsEnabled())
                        .put("queueMode",t.isQueueRespectsPlaybackMode()).put("loopShorts",t.isLoopShortsEnabled())
                        .put("resumeLive",t.isRememberPositionOfLiveVideosEnabled())
                        .put("resumeShort",t.isRememberPositionOfShortVideosEnabled())
                        .put("seekMs",p.getSeekIncrementMs()).put("seekPreview",p.getSeekPreviewMode())
                        .put("captionScale",(double)p.getSubtitleScale()).put("captionPosition",(double)p.getSubtitlePosition())
                        .put("captionStyle",p.getSubtitleStyles().indexOf(p.getSubtitleStyle()))
                        .put("captionsByChannel",p.isSubtitlesPerChannelEnabled())
                        .put("liveChat",p.isLiveChatEnabled()).put("chapterAlerts",t.isChapterNotificationEnabled())
                        .put("autoVolume",t.isPlayerAutoVolumeEnabled());
                    break;
                case "device":
                    out.put("buffer",p.getVideoBufferType()).put("audioFocus",PlayerTweaksData.instance(c).isAudioFocusEnabled())
                        .put("ok",p.getOKButtonBehavior()).put("numberSeek",p.isNumberKeySeekEnabled())
                        .put("seekConfirmPlay",p.isSeekConfirmPlayEnabled()).put("seekConfirmPause",p.isSeekConfirmPauseEnabled());
                    break;
            }
            if("appearance".equals(category) || "device".equals(category)){
                boolean style="appearance".equals(category);
                boolean phone="app.yourtube.mobile".equals(c.getPackageName());
                for(String key:style?PHONE_STYLE:PHONE_DEVICE){
                    String value=options.prefs.getProfileData(MOBILE+key);
                    if(phone || value!=null)out.put(key,"1".equals(value));
                }
                String key=style?"tabs":"jump";
                String value=options.prefs.getProfileData(MOBILE+key);
                if(phone || value!=null)out.put(key,value==null || value.isEmpty()?(style?"0,1,2,3,7":"10"):value);
            }
            validate(category,out);
            return out;
        }
    }

    // The categories share a single local file. Overlay only the selected fields,
    // retaining unknown local keys and replacing channel rules including deletions.
    static JSONObject feed(String category,JSONObject snapshot,JSONObject incoming)throws JSONException {
        JSONObject selected=new JSONObject();
        if("filters".equals(category))selected=FilterExchange.select(snapshot);
        else {
            String[] keys;
            switch(category){
                case "appearance": keys=APPEARANCE;break;
                case "playback": keys=PLAYBACK;break;
                case "device": keys=DEVICE;break;
                default: throw new JSONException("Unknown preference category");
            }
            for(String key:keys)selected.put(key,snapshot.get(key));
        }
        if(incoming!=null){
            for(Iterator<String> keys=selected.keys();keys.hasNext();){
                String key=keys.next();
                if(incoming.has(key))snapshot.put(key,incoming.get(key));
            }
        }
        JSONObject clean=SettingsSchema.normalise(snapshot);
        for(Iterator<String> keys=selected.keys();keys.hasNext();){
            String key=keys.next();
            selected.put(key,clean.get(key));
        }
        if("filters".equals(category) && selected.getBoolean("fresh") && !selected.getBoolean("watched"))
            throw new JSONException("Inconsistent watched filter");
        return selected;
    }

    private static void require(boolean valid)throws JSONException {
        if(!valid)throw new JSONException("Invalid sync preference");
    }

    private static void range(JSONObject data,String key,double min,double max)throws JSONException {
        Object n=data.get(key);
        require(n instanceof Number && data.getDouble(key)>=min && data.getDouble(key)<=max);
    }

    // The legacy block list stores these strings with unescaped separators.
    private static String channelField(JSONObject row,String key)throws JSONException {
        require(row.get(key) instanceof String);
        String value=row.getString(key);
        require(value.length()<=320 && !value.contains("&vi;") && !value.contains("%AR%") && !value.contains("%OB%"));
        return value;
    }

    private static String nullable(String value){return value.isEmpty()?null:value;}

    // Called after overlaying known fields onto current values. No string-to-number or boolean coercion.
    static void validate(String category,JSONObject data)throws JSONException {
        switch(category){
            case "filters":
                JSONArray list=data.getJSONArray("blocked");
                for(int i=0;i<list.length();i++){
                    JSONObject row=list.getJSONObject(i);
                    String id=channelField(row,"id"),name=channelField(row,"name");
                    require(row.length()==2 && !(id.isEmpty() && name.isEmpty()));
                }
                break;
            case "sponsor":
                range(data,"thumbQuality",0,3);
                require(!data.getBoolean("titles") || !data.getBoolean("originalLanguage"));
                require(!data.getBoolean("deArrow") || data.getBoolean("titles") || data.getBoolean("thumbnails"));
                break;
            case "playback":
                range(data,"speed",.05,4);
                range(data,"speedScope",0,3);
                range(data,"mode",0,6);
                range(data,"seekMs",1000,60000);
                range(data,"seekPreview",0,3);
                range(data,"captionScale",.1,2);
                range(data,"captionPosition",0,1);
                range(data,"captionStyle",0,6);
                break;
            case "device":
                range(data,"ok",0,3);
                range(data,"buffer",0,3);
                if(data.has("jump"))require(Arrays.asList("5","10","15","20","30","60").contains(data.get("jump")));
                break;
            case "appearance":
                if(data.has("tabs")){
                    Set<String> tabs=new HashSet<>(Arrays.asList("0","1","2","3","7","11","12","13"));
                    for(String tab:data.getString("tabs").split(",",-1))require(tabs.remove(tab));
                }
                break;
        }
    }

    static void overlay(JSONObject current,JSONObject incoming)throws JSONException {
        for(Iterator<String> keys=current.keys();keys.hasNext();){
            String key=keys.next();
            if(!incoming.has(key))continue;
            Object value=incoming.get(key),old=current.get(key);
            require(old instanceof Double ? value instanceof Number : old.getClass().isInstance(value));
            current.put(key,value);
        }
    }

    // Keep an incoming phone's settings on TV for the next backup. A fresh TV
    // has no opinion about them and must not reset a phone to defaults.
    static void includePhone(String category,JSONObject current,JSONObject incoming)throws JSONException {
        if(!"appearance".equals(category) && !"device".equals(category))return;
        boolean style="appearance".equals(category);
        for(String key:style?PHONE_STYLE:PHONE_DEVICE){
            if(!current.has(key) && incoming.has(key))current.put(key,false);
        }
        String key=style?"tabs":"jump";
        if(!current.has(key) && incoming.has(key))current.put(key,"");
    }

    // Replace selected categories, retaining only phone fields missing from this
    // device's snapshot. An explicit false or default value is a reset.
    static void mergeBackup(JSONObject settings,JSONObject local)throws JSONException {
        for(String category:SyncPlan.KEYS)if(local.has(category)){
            JSONObject next=local.getJSONObject(category);
            JSONObject previous=settings.optJSONObject(category);
            if(previous!=null && ("appearance".equals(category) || "device".equals(category))){
                JSONObject merged=new JSONObject();
                includePhone(category,merged,previous);
                for(Iterator<String> keys=next.keys();keys.hasNext();)merged.remove(keys.next());
                overlay(merged,previous);
                for(Iterator<String> keys=next.keys();keys.hasNext();){
                    String key=keys.next();
                    merged.put(key,next.get(key));
                }
                validate(category,merged);
                next=merged;
            }
            settings.put(category,next);
        }
    }

    static void apply(Context c,String category,JSONObject data)throws Exception {
        AppPrefs prefs=AppPrefs.instance(c);
        synchronized(prefs){
            JSONObject values=capture(c,category);
            includePhone(category,values,data);
            overlay(values,data);
            validate(category,values);
            if("sponsor".equals(category)){
                if(data.has("sponsorBlock"))BackupSettings.applySync(c,values.getJSONObject("sponsorBlock"));
                DeArrowData da=DeArrowData.instance(c);
                MainUIData ui=MainUIData.instance(c);
                da.setReplaceTitlesEnabled(values.getBoolean("titles"));
                da.setReplaceThumbnailsEnabled(values.getBoolean("thumbnails"));
                da.setDeArrowEnabled(values.getBoolean("deArrow"));
                ui.setUnlocalizedTitlesEnabled(values.getBoolean("originalLanguage"));
                ui.setThumbQuality(values.getInt("thumbQuality"));
                da.persistNow();
                ui.persistNow();
                return;
            }
            JSONObject selected=feed(category,new FeedOptions(c).snapshot(),values);
            String raw=prefs.getProfileData(FeedOptions.KEY);
            JSONObject stored=raw==null || raw.isEmpty()?new JSONObject():new JSONObject(raw);
            for(Iterator<String> keys=selected.keys();keys.hasNext();){
                String key=keys.next();
                stored.put(key,selected.get(key));
            }
            if("appearance".equals(category))stored.remove("mini");
            if("playback".equals(category))stored.remove("timeout");
            if(!prefs.setProfileData(FeedOptions.KEY,stored.toString()))throw new IOException("Could not save preferences");
            PlayerData p=PlayerData.instance(c);
            if("filters".equals(category) && data.has("blocked")){
                List<Pair<String,String>> blocked=new ArrayList<>();
                JSONArray list=values.getJSONArray("blocked");
                for(int i=0;i<list.length();i++){
                    JSONObject row=list.getJSONObject(i);
                    blocked.add(new Pair<>(nullable(row.getString("id")),nullable(row.getString("name"))));
                }
                BlockedChannelData.instance(c).replaceChannels(blocked);
            } else if("playback".equals(category)){
                PlayerTweaksData t=PlayerTweaksData.instance(c);
                p.setUiHideTimeoutSec(values.getInt("timeoutSeconds"));
                switch(values.getInt("speedScope")){
                    case 1:p.setSpeedPerVideoEnabled(true);break;
                    case 2:p.setSpeedPerChannelEnabled(true);break;
                    default:p.setAllSpeedEnabled(values.getInt("speedScope")==3);
                }
                p.setSpeed((float)values.getDouble("speed"));
                p.setPlaybackMode(values.getInt("mode"));
                p.setSkipShortsEnabled(values.getBoolean("skipShorts"));
                t.setQueueRespectsPlaybackMode(values.getBoolean("queueMode"));
                t.setLoopShortsEnabled(values.getBoolean("loopShorts"));
                t.setRememberPositionOfLiveVideosEnabled(values.getBoolean("resumeLive"));
                t.setRememberPositionOfShortVideosEnabled(values.getBoolean("resumeShort"));
                p.setSeekIncrementMs(values.getInt("seekMs"));
                p.setSeekPreviewMode(values.getInt("seekPreview"));
                p.setSubtitleScale((float)values.getDouble("captionScale"));
                p.setSubtitlePosition((float)values.getDouble("captionPosition"));
                int style=values.getInt("captionStyle");
                if(style<p.getSubtitleStyles().size())p.setSubtitleStyle(p.getSubtitleStyles().get(style));
                p.setSubtitlesPerChannelEnabled(values.getBoolean("captionsByChannel"));
                p.setLiveChatEnabled(values.getBoolean("liveChat"));
                t.setChapterNotificationEnabled(values.getBoolean("chapterAlerts"));
                t.setPlayerAutoVolumeEnabled(values.getBoolean("autoVolume"));
                p.persistNow();
                t.persistNow();
            } else if("device".equals(category)){
                p.setVideoBufferType(values.getInt("buffer"));
                p.setOKButtonBehavior(values.getInt("ok"));
                p.setNumberKeySeekEnabled(values.getBoolean("numberSeek"));
                p.setSeekConfirmPlayEnabled(values.getBoolean("seekConfirmPlay"));
                p.setSeekConfirmPauseEnabled(values.getBoolean("seekConfirmPause"));
                p.persistNow();
                PlayerTweaksData t=PlayerTweaksData.instance(c);
                t.setAudioFocusEnabled(values.getBoolean("audioFocus"));
                t.persistNow();
            }
            if("appearance".equals(category) || "device".equals(category)){
                boolean style="appearance".equals(category);
                for(String key:style?PHONE_STYLE:PHONE_DEVICE){
                    if(values.has(key) && data.has(key))savePhone(prefs,key,values.getBoolean(key)?"1":"0");
                }
                String key=style?"tabs":"jump";
                if(values.has(key) && data.has(key))savePhone(prefs,key,values.getString(key));
            }
        }
    }

    private static void savePhone(AppPrefs prefs,String key,String value)throws IOException {
        if(!value.equals(prefs.getProfileData(MOBILE+key)) && !prefs.setProfileData(MOBILE+key,value))
            throw new IOException("Could not save mobile preference");
    }
}
