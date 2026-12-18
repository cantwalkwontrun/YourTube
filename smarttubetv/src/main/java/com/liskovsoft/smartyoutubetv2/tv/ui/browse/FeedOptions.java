package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import android.text.TextUtils;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import org.json.*;
import java.util.*;

public final class FeedOptions {
    static final int[] AGES = {24,48,72,168,336,720,2160,4320,8760,0};
    static final String[] LABELS = {"Last 24 hours","Last 2 days","Last 3 days","Last 7 days","Last 2 weeks",
        "Last month","Last 3 months","Last 6 months","Last year","Any age"};
    static final String KEY = YourTubeAppearance.KEY;
    final AppPrefs prefs;
    final PlayerData player;
    final VideoStateService history;
    final FeedFilter f = new FeedFilter();
    private String loadedScope, loadedData;
    JSONObject rules;
    boolean markers, mini, voice;
    public static boolean voiceAllowed(Context context) {
        if (context == null) return false;
        String raw=AppPrefs.instance(context).getProfileData(KEY);
        try { return raw==null || new JSONObject(raw).optBoolean("voice",true); }
        catch (JSONException ignored) {return false;}
    }
    int preview;
    public int knob;
    public boolean reduceMotion, highContrast;
    public int layout, panel, tile, text, timeout, margin;
    public float factor(Context host) {
        return YourTubeAppearance.factor(host,layout);
    }
    public float font() {return YourTubeAppearance.font(text);}
    private int index(JSONObject obj,String key,int fallback,int max) {
        int i=obj.optInt(key,fallback);
        return i<0 || i>max ? fallback : i;
    }
    public static int knobStyle(Context context) {
        try { return new JSONObject(AppPrefs.instance(context).getProfileData(KEY)).optInt("knob",1); }
        catch (Exception ignored) { return 1; }
    }
    String menu;
    static final String DEFAULT_MENU = SettingsSchema.MENU;
    public FeedOptions(Context host) {
        prefs = AppPrefs.instance(host);
        player = PlayerData.instance(host);
        history = VideoStateService.instance(host);
        read();
    }
    void read() {
        synchronized (prefs) {
            loadedScope = prefs.activeScope();
            loadedData = prefs.getProfileData(KEY);
        }
        String raw = loadedData;
        JSONObject obj = new JSONObject();
        try { if (raw != null) obj = new JSONObject(raw); } catch (JSONException ignored) {}
        layout=index(obj,"layout",0,3);
        panel=index(obj,"panel",0,2);
        tile=index(obj,"tile",1,2);
        text=index(obj,"text",1,3);
        reduceMotion=obj.optBoolean("reduceMotion",false);
        highContrast=obj.optBoolean("highContrast",false);
        // Earlier builds stored a picker index. Migrate once to the player's shared setting.
        if (!obj.has("timeoutSeconds") && obj.has("timeout") && prefs.getProfileData(KEY+"_timeout_migrated")==null) {
            player.setUiHideTimeoutSec(index(obj,"timeout",3,8)+2);
            prefs.setProfileData(KEY+"_timeout_migrated","1");
        }
        timeout=Math.max(0,Math.min(15,player.getUiHideTimeoutSec()));
        margin=index(obj,"margin",0,4);
        voice=obj.optBoolean("voice",true);
        markers=obj.optBoolean("markers",true);
        if (!obj.optBoolean("mini",true)) panel=2;
        mini=panel!=2;
        knob=index(obj,"knob",1,2);
        preview=index(obj,"preview",3,3);
        menu=SettingsSchema.menu(obj);
        f.age = obj.optInt("hours",168);
        f.hideUndated = obj.optBoolean("hideUndated",false);
        f.hideWatched = obj.optBoolean("watched",true);
        f.freshOnly = obj.optBoolean("fresh",true);
        f.threshold = obj.optInt("percent",90);
        f.shorts = obj.optBoolean("shorts",true);
        f.live = obj.optBoolean("live",false);
        f.upcoming = obj.optBoolean("upcoming",true);
        f.min = index(obj,"min",0,240);
        f.max = index(obj,"max",0,240);
        if (f.max > 0 && f.max < f.min) f.max = 0;
        f.strictMinDuration = f.strictMaxDuration = false;
        setStrictMinDuration(obj.optBoolean("strictMinDuration"));
        setStrictMaxDuration(obj.optBoolean("strictMaxDuration"));
        rules = obj.optJSONObject("channels");
        if (rules == null) rules = new JSONObject();
    }
    boolean strictMinDuration() { return f.strictMinDuration; }
    boolean strictMaxDuration() { return f.strictMaxDuration; }
    void setStrictMinDuration(boolean strict) {
        if (!strict || f.min == 0 || f.min != f.max) f.strictMinDuration = strict;
    }
    void setStrictMaxDuration(boolean strict) {
        if (!strict || f.max == 0 || f.min != f.max) f.strictMaxDuration = strict;
    }
    boolean save(Context context) {
        String data=snapshot().toString();
        boolean stale;
        synchronized (prefs) {
            stale=!Objects.equals(loadedScope,prefs.activeScope()) ||
                    !Objects.equals(loadedData,prefs.getProfileData(KEY));
            if (!stale && prefs.setProfileData(KEY,data)) {
                loadedData=data;
                return true;
            }
        }
        read();
        Toast.makeText(context,stale ? "Profile or settings changed. Review the current options and try again." :
                "Couldn’t save preferences. Check available storage and try again.",Toast.LENGTH_LONG).show();
        return false;
    }
    JSONObject snapshot() {
        try {
            return new JSONObject().put("hours",f.age).put("watched",f.hideWatched)
                .put("hideUndated",f.hideUndated)
                .put("fresh",f.freshOnly).put("percent",f.threshold).put("shorts",f.shorts)
                .put("live",f.live).put("upcoming",f.upcoming).put("min",f.min).put("max",f.max)
                .put("strictMinDuration",strictMinDuration()).put("strictMaxDuration",strictMaxDuration())
                .put("channels",rules).put("search",false).put("subscriptions",false)
                .put("layout",layout).put("panel",panel).put("tile",tile).put("text",text)
                .put("timeoutSeconds",Math.max(0,Math.min(15,player.getUiHideTimeoutSec()))).put("margin",margin)
                .put("reduceMotion",reduceMotion).put("highContrast",highContrast)
                .put("voice",voice).put("knob",knob).put("markers",markers).put("preview",preview)
                .put("menu",menu).put("menuVersion",2);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }
    String ageLabel(int hours) {
        for (int i=0;i<AGES.length;i++) if (hours == AGES[i]) return LABELS[i];
        return hours == -1 ? "Hidden" : hours > 0 ? ageDuration(hours) : "Home default";
    }
    String channelAgeLabel(JSONObject rule) {
        int hours=rule.optInt("age");
        if (hours<=0 || !rule.has("sourceUnit")) return ageLabel(hours);
        String unit=rule.optString("sourceUnit");
        int n=SuiteFiles.unitCount(hours,unit);
        if (n<1) return ageLabel(hours);
        return "Up to "+n+" "+(n==1 ? unit.substring(0,unit.length()-1) : unit);
    }
    static String ageDuration(int hours) {
        if (hours==1) return "1 hour";
        return hours>24 && hours%24==0 ? (hours/24)+" days" : hours+" hours";
    }
    String summary() {
        return (f.hideWatched ? f.freshOnly ? "Unwatched" : "Under "+f.threshold+"% watched" : "All videos")
                + "  ·  " + ageLabel(f.age)
                + (f.min>0 ? (strictMinDuration() ? "  ·  Over " : "  ·  At least ")+f.min+" min" : "")
                + (f.max>0 ? (strictMaxDuration() ? "  ·  Under " : "  ·  At most ")+f.max+" min" : "")
                + (rules.length()>0 ? "  ·  Channel rules" : "");
    }
    float progress(Video v) {
        VideoStateService.State local = history.getByVideoId(v.videoId);
        return FeedFilter.progress(v.percentWatched,local == null ? 0 : local.positionMs,
                local == null ? -1 : local.durationMs,v.getDurationMs());
    }
    static String uploadText(Video v) {
        // BaseMediaItem exposes the dedicated publishedTime via getProductionDate().
        return FeedFilter.uploadText(v.mediaItem == null ? null : v.mediaItem.getProductionDate(),
                v.secondTitle == null ? null : v.secondTitle.toString());
    }
    boolean accept(Video v, long now) {
        float progress = progress(v);
        // A shared Home rule is a fallback. An explicit profile threshold takes precedence.
        if (f.hiddenBySharedProgress(
                com.liskovsoft.youtubeapi.service.internal.MediaServiceData.instance().isContentHidden(
                        com.liskovsoft.youtubeapi.service.internal.MediaServiceData.CONTENT_WATCHED_HOME), progress, v.isLive)) return false;
        JSONObject rule = rules.optJSONObject(key(v));
        if (rule != null && !rule.optBoolean("enabled",true)) rule=null;
        return f.acceptsUpload(uploadText(v),v.mediaItem == null ? -1 : v.mediaItem.getPublishedDate(),now,
                rule == null ? -2 : rule.optInt("age",-2),rule == null ? null : rule.optString("sourceUnit",null),
                progress,v.getDurationMs(),v.isShorts,v.isLive,v.isUpcoming);
    }
    private String key(Video v) {
        if (!TextUtils.isEmpty(v.channelId) && rules.has(v.channelId)) return v.channelId;
        // Edit the same fallback that actually filters this upload, even if an ID became available.
        String name = v.getAuthor();
        if (!TextUtils.isEmpty(name) && (TextUtils.isEmpty(v.channelId) || rules.has("name:"+name))) return "name:"+name;
        return TextUtils.isEmpty(v.channelId) ? "" : v.channelId;
    }
    interface Access { boolean allowed(); }
    void editChannel(Context ctx, Video v, Access access, Runnable done) {
        String name = v.getAuthor();
        if (TextUtils.isEmpty(name) && TextUtils.isEmpty(v.channelId)) {
            Toast.makeText(ctx,"Channel details unavailable for this video",Toast.LENGTH_SHORT).show();
            return;
        }
        edit(ctx,key(v),TextUtils.isEmpty(name) ? v.channelId : name,access,done);
    }
    void manage(Context ctx, Access access, Runnable done) {
        List<String> keys = new ArrayList<>(), labels = new ArrayList<>();
        for (Iterator<String> it=rules.keys();it.hasNext();) {
            String id = it.next();
            JSONObject rule = rules.optJSONObject(id);
            if (rule == null) continue;
            keys.add(id);
            String name=rule.optString("name").trim();
            labels.add((name.isEmpty()?id:name)+"  ·  "+(rule.optBoolean("enabled",true)?channelAgeLabel(rule):"Disabled"));
        }
        YourTubeDialog.Builder dialog = new YourTubeDialog.Builder(ctx).setTitle("Channel rules");
        if (keys.isEmpty()) dialog.setMessage("Hold OK on a Home video and choose Filter channel uploads to add a rule.");
        else dialog.setItems(labels.toArray(new String[0]),(d,i) -> {
            String id=keys.get(i);
            if (!access.allowed() || rules.optJSONObject(id)==null) return;
            String name=rules.optJSONObject(id).optString("name").trim();
            edit(ctx,id,name.isEmpty()?id:name,access,done);
        });
        dialog.setNegativeButton("Close",null).show();
    }
    private void edit(Context ctx,String id,String name,Access access,Runnable done) {
        JSONObject existing=rules.optJSONObject(id);
        String[] choices = new String[LABELS.length+(existing==null?2:3)];
        choices[0]="Use Home default (remove rule)";
        choices[1]="Hide all uploads";
        System.arraycopy(LABELS,0,choices,2,LABELS.length);
        if (existing!=null) choices[choices.length-1]=existing.optBoolean("enabled",true)?"Disable rule":"Enable rule";
        int selected=0;
        if (existing!=null) {
            int age=existing.optInt("age",-1);
            selected=age==-1?1:-1;
            for (int i=0;i<AGES.length;i++) if (age==AGES[i]) selected=i+2;
        }
        boolean scoped=prefs.isMultiProfilesEnabled();
        String previous=prefs.getProfileData(KEY);
        Object owner=com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        String status=existing==null ? "" : " · "+channelAgeLabel(existing);
        if (existing!=null && !existing.optBoolean("enabled",true)) status+=" (disabled)";
        YourTubeDialog.Builder editor=new YourTubeDialog.Builder(ctx).setTitle(name+" · Uploads"+status);
        if (id.startsWith("name:")) editor.setMessage("This rule matches all channels with this name.");
        editor.setSelectedIndex(selected).setItems(choices,(d,i) -> {
            if (!access.allowed() || scoped!=prefs.isMultiProfilesEnabled() || !TextUtils.equals(previous,prefs.getProfileData(KEY)) ||
                    owner!=com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount()) {
                Toast.makeText(ctx,"Settings changed. Reopen channel rules.",Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                if (i==0) rules.remove(id);
                else if (existing!=null && i==choices.length-1) existing.put("enabled",!existing.optBoolean("enabled",true));
                else {
                    JSONObject rule=existing==null ? new JSONObject().put("enabled",true) : existing;
                    if (i==1 && rule.optInt("age")>0) rule.put("blockedAge",rule.optInt("age"));
                    if (i!=1) {rule.remove("blockedAge");rule.remove("sourceUnit");}
                    rules.put(id,rule.put("name",name).put("age",i==1 ? -1 : AGES[i-2]));
                }
                save(ctx);
                done.run();
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }).show();
    }
}
