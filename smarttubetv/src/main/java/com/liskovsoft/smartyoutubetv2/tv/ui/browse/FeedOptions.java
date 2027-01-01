package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.content.Context;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import android.text.TextUtils;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.youtubeapi.next.v2.CardChannels;
import org.json.*;
import java.util.*;

/** Stores presentation preferences and feed filter choices. */
public final class FeedOptions {
    static final int[] AGES = {24,48,72,168,336,720,2160,4320,8760};
    static final String[] LABELS = {"Last 24 hours","Last 2 days","Last 3 days","Last 7 days","Last 2 weeks",
        "Last month","Last 3 months","Last 6 months","Last year"};
    static final String KEY = YourTubeAppearance.KEY;
    final AppPrefs prefs;
    final PlayerData player;
    final VideoStateService history;
    final HomeFilters home=new HomeFilters();
    final FeedFilter f = new FeedFilter();
    private String loadedScope, loadedData;
    JSONObject rules;
    boolean pinSidebar;
    int gridSize,homePlayback;
    boolean markers, mini, voice,showDate;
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
        showDate=obj.optBoolean("showDate",true);
        voice=obj.optBoolean("voice",true);
        markers=obj.optBoolean("markers",true);
        if (!obj.optBoolean("mini",true)) panel=2;
        mini=panel!=2;
        knob=index(obj,"knob",1,2);
        preview=index(obj,"preview",3,3);
        menu=SettingsSchema.menu(obj);
        home.read(obj);
        pinSidebar=obj.optBoolean("pinSidebar",false);
        homePlayback=index(obj,"homePlayback",0,2);
        gridSize=index(obj,"gridSize",0,SettingsSchema.GRIDS.length-1);
        f.hideWatched = obj.optBoolean("watched",true);
        previouslyHiding = f.hideWatched;
        f.freshOnly = f.hideWatched && obj.optBoolean("fresh",true);
        f.threshold = obj.optInt("percent",90);
        if (f.threshold < 1 || f.threshold > 100) f.threshold = 90;
        f.shorts = obj.optBoolean("shorts",true);
        f.live = obj.optBoolean("live",false);
        f.upcoming = obj.optBoolean("upcoming",true);
        rules = obj.optJSONObject("channels");
        if (rules == null) rules = new JSONObject();
    }
    private boolean previouslyHiding;

    boolean save(Context context) {
        // Turning off the parent disables both. Selecting only unwatched enables both.
        if (!f.hideWatched && f.freshOnly) {
            if (previouslyHiding) f.freshOnly = false;
            else f.hideWatched = true;
        }
        String data=snapshot().toString();
        boolean stale;
        synchronized (prefs) {
            stale=!Objects.equals(loadedScope,prefs.activeScope()) ||
                    !Objects.equals(loadedData,prefs.getProfileData(KEY));
            if (!stale && prefs.setProfileData(KEY,data)) {
                loadedData=data;
                previouslyHiding=f.hideWatched;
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
            return home.write(new JSONObject()).put("homePlayback",homePlayback).put("gridSize",gridSize).put("pinSidebar",pinSidebar).put("hours",0).put("watched",f.hideWatched)
                .put("fresh",f.freshOnly).put("percent",f.threshold).put("shorts",f.shorts)
                .put("live",f.live).put("upcoming",f.upcoming).put("min",0).put("max",0)
                .put("channels",rules).put("search",false).put("subscriptions",false)
                .put("layout",layout).put("panel",panel).put("tile",tile).put("text",text)
                .put("timeoutSeconds",Math.max(0,Math.min(15,player.getUiHideTimeoutSec()))).put("margin",margin)
                .put("reduceMotion",reduceMotion).put("highContrast",highContrast)
                .put("showDate",showDate).put("voice",voice).put("knob",knob).put("markers",markers).put("preview",preview)
                .put("menu",menu).put("menuVersion",SettingsSchema.menuVersion(menu));
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }
    String ageLabel(int hours) {
        for (int i=0;i<AGES.length;i++) if (hours == AGES[i]) return LABELS[i];
        return hours == -1 ? "Hidden" : hours > 0 ? ageDuration(hours) : "Any age";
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
    int activeFilters() {
        MediaServiceData shared=MediaServiceData.instance();
        return activeFilters(shared.isContentHidden(MediaServiceData.CONTENT_WATCHED_HOME),
                shared.isContentHidden(MediaServiceData.CONTENT_SHORTS_HOME),
                shared.isContentHidden(MediaServiceData.CONTENT_UPCOMING_HOME),
                shared.isContentHidden(MediaServiceData.CONTENT_MIXES));
    }
    int activeFilters(boolean watched,boolean shorts,boolean upcoming,boolean mixes) {
        int count=(watched || f.hideWatched?1:0)+(shorts || f.shorts?1:0)+(f.live?1:0)+(upcoming || f.upcoming?1:0)+
                (home.films>0?1:0)+(home.views>0?1:0);
        for (HomeFilters.Rule r:HomeFilters.Rule.values()) if (home.hides(r) || mixes && r==HomeFilters.Rule.MIXES) count++;
        for (Iterator<String> it=rules.keys();it.hasNext();) {
            String id=it.next();
            JSONObject rule=rules.optJSONObject(id);
            if (rule==null || !rule.optBoolean("enabled",true)) continue;
            int age=rule.optInt("age");
            if (age==-1 || age>0 && !id.startsWith("name:")) count++;
        }
        return count;
    }
    float progress(Video v) {
        VideoStateService.State local = history.getByVideoId(v.videoId);
        return FeedFilter.progress(v.percentWatched,local == null ? 0 : local.positionMs,
                local == null ? -1 : local.durationMs,v.getDurationMs());
    }
    float homeProgress(Video v, Map<String, VideoStateService.State> states) {
        VideoStateService.State local = states == null ? history.getByVideoId(v.videoId) : states.get(v.videoId);
        return FeedFilter.progress(v.getFeedProgress(),local == null ? 0 : local.measuredPositionMs,
                local == null ? -1 : local.durationMs,v.getDurationMs());
    }
    static String uploadText(Video v) {
        // BaseMediaItem exposes the dedicated publishedTime via getProductionDate().
        return FeedFilter.uploadText(v.mediaItem == null ? null : v.mediaItem.getProductionDate(),
                v.secondTitle == null ? null : v.secondTitle.toString());
    }
    String loadedFilters() { return loadedData; }
    Map<String, VideoStateService.State> progressSnapshot() {
        Map<String, VideoStateService.State> states = new HashMap<>();
        for (VideoStateService.State state : history.getStates()) {
            // Match getByVideoId when cards and links share an ID.
            states.put(state.video.videoId,state);
        }
        return states;
    }
    boolean accept(Video v, long now) {
        return accept(v,now,null);
    }
    boolean accept(Video v, long now, Map<String, VideoStateService.State> states) {
        if (!home.accepts(v.mediaItem==null ? null : v.mediaItem.getContentLabels(),v.badge,v.homeShelfTitle!=null?v.homeShelfTitle:v.getGroupTitle(),
                v.author,v.secondTitle,v.playlistId,v.itemType==com.liskovsoft.mediaserviceinterfaces.data.MediaItem.TYPE_PLAYLIST,
                v.isMovie,v.isLiveEnd)) return false;
        float progress = homeProgress(v,states);
        // A shared Home rule is a fallback. An explicit profile threshold takes precedence.
        if (f.hiddenBySharedProgress(
                com.liskovsoft.youtubeapi.service.internal.MediaServiceData.instance().isContentHidden(
                        com.liskovsoft.youtubeapi.service.internal.MediaServiceData.CONTENT_WATCHED_HOME), progress, v.isLive)) return false;
        String channel=channelId(v);
        JSONObject rule = TextUtils.isEmpty(channel) ? null : rules.optJSONObject(channel);
        // Keep legacy name-only blocks, but never apply an age limit by display name.
        if (rule==null && rules.length()>0 && !TextUtils.isEmpty(v.getAuthor())) {
            JSONObject legacy=rules.optJSONObject("name:"+v.getAuthor());
            if (legacy!=null && legacy.optInt("age")==-1) rule=legacy;
        }
        if (rule==null || !rule.optBoolean("enabled",true)) {
            return f.accepts(progress,v.isShorts,v.isLive,v.isUpcoming);
        }
        return acceptsRule(v,rule,now,progress);
    }

    private static String channelId(Video v) {
        if (!TextUtils.isEmpty(v.channelId)) return v.channelId;
        if (v.mediaItem!=null && !TextUtils.isEmpty(v.videoId) && v.videoId.equals(v.mediaItem.getVideoId())) {
            String id=v.mediaItem.getChannelId();
            if (!TextUtils.isEmpty(id)) return id;
        }
        return CardChannels.cached(v.videoId);
    }

    private boolean acceptsRule(Video v,JSONObject rule,long now,float progress) {
        return f.acceptsUpload(uploadText(v),v.mediaItem==null ? -1 : v.mediaItem.getPublishedDate(),now,
                rule.optInt("age",0),rule.optString("sourceUnit",null),progress,v.isShorts,v.isLive,v.isUpcoming);
    }

    void verifyHomeCard(Video video,String name,ChannelPicture avatar,Runnable refresh) {
        if (rules.length()==0 || TextUtils.isEmpty(video.videoId) || !TextUtils.isEmpty(video.channelId)) return;
        String id=video.videoId;
        Runnable check=()->{
            if (!id.equals(video.videoId)) return;
            String owner=channelId(video);
            JSONObject rule=owner==null ? null : rules.optJSONObject(owner);
            if (rule!=null && rule.optBoolean("enabled",true) && !acceptsRule(video,rule,System.currentTimeMillis(),0))
                refresh.run();
        };
        if (channelId(video)!=null) check.run(); // Resolved between filtering and binding.
        else if (avatar==null || !avatar.awaitOwner(check)) {
            if (needsChannelCheck(video,name,System.currentTimeMillis())) ChannelPicture.resolveOwner(id,check);
        }
    }

    // A name can justify looking up the owner, but never hiding a video on its own.
    boolean needsChannelCheck(Video v,String name,long now) {
        if (TextUtils.isEmpty(name) || TextUtils.isEmpty(v.videoId) || !TextUtils.isEmpty(channelId(v))) return false;
        for (Iterator<String> it=rules.keys();it.hasNext();) {
            String id=it.next();
            JSONObject rule=rules.optJSONObject(id);
            if (rule==null || id.startsWith("name:") || !rule.optBoolean("enabled",true)) continue;
            if (name.equalsIgnoreCase(rule.optString("name").trim()) && !acceptsRule(v,rule,now,0)) return true;
        }
        return false;
    }
    interface Access { boolean allowed(); }
    void editChannel(Context ctx, Video v, Access access, Runnable done) {
        String source=v.videoId;
        String known=channelId(v);
        String author=v.getAuthor();
        if(!TextUtils.isEmpty(known)){
            v.channelId=known;
            edit(ctx,known,TextUtils.isEmpty(author)?known:author,access,done);
            return;
        }
        String error="Couldn’t identify this channel. Try again when connected.";
        if(TextUtils.isEmpty(source) || !(ctx instanceof android.app.Activity)){
            Toast.makeText(ctx,error,Toast.LENGTH_SHORT).show();
            return;
        }
        android.app.Activity host=(android.app.Activity)ctx;
        TvVideoActions.track(host,io.reactivex.Single.fromCallable(()->
                com.liskovsoft.youtubeapi.service.YouTubeMediaItemService.resolveCardChannel(source))
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(id->{
                    if(!access.allowed() || !source.equals(v.videoId) || host.isFinishing() || host.isDestroyed())return;
                    if(!TextUtils.isEmpty(v.channelId) && !v.channelId.equals(id))return;
                    v.channelId=id;
                    edit(ctx,id,TextUtils.isEmpty(author)?id:author,access,done);
                },failure->{if(access.allowed())Toast.makeText(ctx,error,Toast.LENGTH_SHORT).show();}));
    }
    void manage(Context ctx, Access access, Runnable done,Map<String,String> channels) {
        List<String> keys = new ArrayList<>(), labels = new ArrayList<>();
        for (Iterator<String> it=rules.keys();it.hasNext();) {
            String id = it.next();
            JSONObject rule = rules.optJSONObject(id);
            if (rule == null) continue;
            keys.add(id);
            String name=rule.optString("name").trim();
            boolean needsId=id.startsWith("name:") && rule.optInt("age")>0;
            labels.add((name.isEmpty()?id:name)+"  ·  "+(needsId?"Needs channel ID":rule.optBoolean("enabled",true)?channelAgeLabel(rule):"Disabled"));
        }
        YourTubeDialog.Builder dialog = new YourTubeDialog.Builder(ctx).setItemIcon(SettingsIcons::attach).setTitle("Channel rules");
        if (!channels.isEmpty()) {
            List<String> ids=new ArrayList<>(channels.keySet());
            Collections.sort(ids,(a,b)->channels.get(a).compareToIgnoreCase(channels.get(b)));
            List<String> names=new ArrayList<>();
            for (String id:ids) names.add(channels.get(id));
            dialog.setPositiveButton("Choose a channel",(d,i)->{
                if (!access.allowed()) return;
                new YourTubeDialog.Builder(ctx).setItemIcon(SettingsIcons::attach).setTitle("Choose a channel")
                    .setItems(names.toArray(new String[0]),(picker,index)->{
                        if (access.allowed() && names.get(index).equals(channels.get(ids.get(index))))
                            edit(ctx,ids.get(index),names.get(index),access,done);
                    }).setNegativeButton("Cancel",null).show();
            });
        }
        if (keys.isEmpty()) dialog.setMessage(channels.isEmpty()?"Open Home to load channels first.":"Choose a channel from Home to add an upload filter.");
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
        boolean scoped=prefs.isMultiProfilesEnabled();
        String previous=prefs.getProfileData(KEY);
        Object owner=com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        Access current=()->access.allowed() && scoped==prefs.isMultiProfilesEnabled() &&
                TextUtils.equals(previous,prefs.getProfileData(KEY)) &&
                owner==com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager.instance().getSelectedAccount();
        if (id.startsWith("name:")) {
            new YourTubeDialog.Builder(ctx).setItemIcon(SettingsIcons::attach).setTitle(name)
                .setMessage("This older rule uses a name. Only full blocks still apply. To set an age limit, add a rule from a Home video.")
                .setItems(new String[]{"Remove rule"},(d,i)->{
                    if (current.allowed() && rules.optJSONObject(id)==existing) {
                        rules.remove(id);
                        save(ctx);
                        done.run();
                    }
                }).setNegativeButton("Cancel",null).show();
            return;
        }
        String[] choices = new String[LABELS.length+(existing==null?2:3)];
        choices[0]=existing==null ? "No upload limit" : "Remove rule";
        choices[1]="Hide all uploads";
        System.arraycopy(LABELS,0,choices,2,LABELS.length);
        if (existing!=null) choices[choices.length-1]=existing.optBoolean("enabled",true)?"Disable rule":"Enable rule";
        int selected=0;
        if (existing!=null) {
            int age=existing.optInt("age",-1);
            selected=age==-1?1:-1;
            for (int i=0;i<AGES.length;i++) if (age==AGES[i]) selected=i+2;
        }
        String status=existing==null ? "" : " · "+channelAgeLabel(existing);
        if (existing!=null && !existing.optBoolean("enabled",true)) status+=" (disabled)";
        YourTubeDialog.Builder editor=new YourTubeDialog.Builder(ctx).setItemIcon(SettingsIcons::attach).setTitle(name+" · Uploads on Home"+status);
        editor.setSelectedIndex(selected).setItems(choices,(d,i) -> {
            if (!current.allowed()) {
                Toast.makeText(ctx,"Settings changed. Reopen channel rules.",Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                if (i==0) rules.remove(id);
                else if (existing!=null && i==choices.length-1) existing.put("enabled",!existing.optBoolean("enabled",true));
                else {
                    JSONObject rule=existing==null ? new JSONObject() : existing;
                    rule.put("enabled",true);
                    if (i==1 && rule.optInt("age")>0) rule.put("blockedAge",rule.optInt("age"));
                    if (i!=1) {
                        rule.remove("blockedAge");
                        int hours=AGES[i-2];
                        rule.put("sourceUnit",hours==8760?"years":hours%720==0?"months":hours%168==0?"weeks":"days");
                    }
                    rules.put(id,rule.put("name",name).put("age",i==1 ? -1 : AGES[i-2]));
                }
                if(save(ctx))done.run();
            } catch (JSONException e) { throw new IllegalStateException(e); }
        }).show();
    }
}
