package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.content.Context;
import android.widget.Toast;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerEngine;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.List;

/** Reset controls only. Never clear a preference file or replace channel and account records. */
final class MobileResets {
    private static final List<String> PAGES=Arrays.asList("Home filters","Bottom navigation","Downloads","Video menu",
        "Appearance and accessibility","Search and voice","Gestures and miniplayer","Playback speed",
        "Video quality and audio","Captions","Queue and autoplay","Comments and live chat","SponsorBlock",
        "DeArrow","App updates","Watch on TV","History, network and background play");

    static boolean supports(String page){return page==null || PAGES.contains(MobileSettingsPages.title(page));}

    static void confirm(Activity host,String page,Runnable changed){
        if(!supports(page) || host.isFinishing() || host.isDestroyed())return;
        AppPrefs prefs=AppPrefs.instance(host);
        String owner=prefs.activeScope();
        String title=page==null?"Reset app preferences?":"Reset "+MobileSettingsPages.title(page)+"?";
        String message=page==null?"Restore Home filters, navigation, playback, network, display and update defaults. Shared network and update controls affect this device.":
            "Restore the default controls on this page.";
        if(page==null || "SponsorBlock".equals(page))message+=" Saved rules, profiles, votes, drafts and contributor details stay intact.";
        message+=" Keep accounts, privacy choices, history, downloads, pairings and your queue.";
        new YourTubeDialog.Builder(host).setTitle(title).setMessage(message).setNegativeButton("Cancel",null)
            .setPositiveButton("Reset",(dialog,i)->{
                if(host.isFinishing() || host.isDestroyed() || !owner.equals(prefs.activeScope()))return;
                boolean success=apply(host,page);
                changed.run();
                Toast.makeText(host,success?"Preferences reset":"Some preferences could not be reset",Toast.LENGTH_SHORT).show();
            }).show();
    }

    private static void mobile(AppPrefs prefs,String key,String value){
        if(!prefs.setProfileData("mobile.v1."+key,value))throw new IllegalStateException("Preference unavailable");
    }
    private static void off(AppPrefs prefs,String... keys){
        for(String key:keys)mobile(prefs,key,"0");
    }
    // FeedOptions shares storage with profiles and saved channel criteria. Remove only the selected fields.
    private static void feed(AppPrefs prefs,String... keys)throws JSONException{
        String raw=prefs.getProfileData(FeedOptions.KEY);
        if(raw==null || raw.isEmpty())return;
        JSONObject data=new JSONObject(raw);
        for(String key:keys){
            if("homeRules".equals(key)){for(HomeFilters.Rule rule:HomeFilters.Rule.values())data.remove(rule.key);}
            else data.remove(key);
        }
        if(!prefs.setProfileData(FeedOptions.KEY,data.toString()))throw new IllegalStateException("Feed settings unavailable");
    }

    static boolean apply(Context host,String page){
        if(!supports(page))return false;
        AppPrefs prefs=AppPrefs.instance(host);
        PlayerData player=PlayerData.instance(host);
        synchronized(prefs){
            try{
                for(String name:PAGES){
                    if(page!=null && !name.equals(MobileSettingsPages.title(page)))continue;
                    switch(name){
                        case "Home filters":
                            feed(prefs,"homeRules","films","views","watched","fresh","percent","shorts","live","upcoming");break;
                        case "Bottom navigation":mobile(prefs,"tabs",new PhoneTabs("").save());break;
                        case "Downloads":
                            mobile(prefs,"downloadQuality","0");
                            mobile(prefs,"downloadData","0");
                            mobile(prefs,"downloadOrder",PhoneDownloads.Order.MANUAL.name());
                            break;
                        case "Video menu":
                            mobile(prefs,"order","");
                            for(String action:PhoneSettings.ACTIONS){
                                off(prefs,"hide."+action);mobile(prefs,"group."+action,PhoneSettings.defaultGroup(action));
                            }
                            break;
                        case "Appearance and accessibility":
                            feed(prefs,"highContrast","reduceMotion");off(prefs,"compact","large","hideProgress");break;
                        case "Search and voice":
                            feed(prefs,"voice");off(prefs,"keyboardOff");
                            SearchData.instance(host).setTypingCorrectionDisabled(false);break;
                        case "Gestures and miniplayer":
                            feed(prefs,"homePlayback","markers");
                            PhoneGestures.reset(host);
                            off(prefs,"noTap","compactPlayer","prev","hideMini","noPip");
                            mobile(prefs,"jump","10");mobile(prefs,"marker","Red");
                            player.setVideoFlipEnabled(false);player.setBackgroundMode(PlayerData.BACKGROUND_MODE_DEFAULT);break;
                        case "Playback speed":
                            player.setSpeed(1f);
                            player.setSpeedPerChannelEnabled(true);
                            break;
                        case "Video quality and audio":
                            PlayerTweaksData video=PlayerTweaksData.instance(host);
                            video.setHlsStreamsForced(false);
                            video.setDashUrlStreamsForced(false);
                            video.setLiveEdgeEnabled(false);
                            video.setLoopShortsEnabled(true);
                            video.setAudioFocusEnabled(true);
                            video.setPlayerAutoVolumeEnabled(true);
                            video.setAudioTimeStretchingEnabled(true);
                            video.setSectionPlaylistEnabled(com.liskovsoft.smartyoutubetv2.common.utils.Utils.isEnoughRam());
                            video.setChapterNotificationEnabled(false);
                            video.setSuggestionsDisabled(false);
                            video.setRememberPositionOfLiveVideosEnabled(true);
                            video.setRememberPositionOfShortVideosEnabled(false);
                            SearchData.instance(host).setTempBackgroundModeEnabled(false);
                            GeneralData.instance(host).setPlayerExitShortcut(GeneralData.EXIT_SINGLE_BACK);
                            player.setFormat(player.getDefaultVideoFormat());player.setTempVideoFormat(null);
                            player.setFormat(player.getDefaultAudioFormat());player.setVideoBufferType(PlayerEngine.BUFFER_MEDIUM);
                            player.setResizeMode(PlayerEngine.RESIZE_MODE_DEFAULT);player.setAspectRatio(PlayerEngine.ASPECT_RATIO_DEFAULT);
                            player.setZoomPercents(-1);player.setRotationAngle(0);player.setAudioLanguage(LocaleUtility.getCurrentLanguage(host));
                            player.setAudioDelayMs(0);player.setAudioDelayEnabled(false);player.setPlayerVolume(1f);
                            player.setPitch(1f);player.setSeekIncrementMs(10000);player.setSleepTimerHours(0);break;
                        case "Captions":
                            player.setSubtitlesPerChannelEnabled(true);player.setSubtitleScale(1f);
                            player.setSubtitlePosition(.1f);player.setSubtitleStyle(player.getSubtitleStyles().get(4));break;
                        case "Queue and autoplay":
                            player.setPlaybackMode(PlayerConstants.PLAYBACK_MODE_ALL);
                            PlayerTweaksData.instance(host).setQueueRespectsPlaybackMode(false);
                            player.setSkipShortsEnabled(false);break;
                        case "Comments and live chat":off(prefs,"hideChat","compactComments");player.setLiveChatEnabled(false);break;
                        case "SponsorBlock":
                            SponsorBlockData sb=SponsorBlockData.instance(host);
                            sb.setSponsorBlockEnabled(true);sb.setIgnoredDurationMs(5000);
                            sb.setDontSkipSegmentAgainEnabled(false);sb.setPaidContentNotificationEnabled(false);
                            for(String key:sb.getAllCategories()){
                                sb.setAction(key,Arrays.asList("hook","filler","poi_highlight").contains(key)?
                                    SponsorBlockData.ACTION_DO_NOTHING:SponsorBlockData.ACTION_SKIP_WITH_TOAST);
                                sb.enableColorMarker(key);
                            }
                            if(!prefs.setProfileData(SponsorOptions.KEY,"{}"))return false;
                            off(prefs,"hideSponsorLabels");break;
                        case "DeArrow":
                            DeArrowData da=DeArrowData.instance(host);
                            da.setReplaceTitlesEnabled(false);da.setReplaceThumbnailsEnabled(false);da.setDeArrowEnabled(false);
                            MainUIData.instance(host).setUnlocalizedTitlesEnabled(false);
                            MainUIData.instance(host).setThumbQuality(ClickbaitRemover.THUMB_QUALITY_DEFAULT);break;
                        case "App updates":RepoUpdates.enable(host,true);break;
                        case "Watch on TV":off(prefs,"localVolumeKeys","singleVolumeStep");break;
                        case "History, network and background play":
                            off(prefs,"noPip");
                            player.setBackgroundMode(PlayerData.BACKGROUND_MODE_DEFAULT);
                            PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
                            tweaks.setNetworkErrorFixingDisabled(false);tweaks.setPreferredDnsType(PlayerTweaksData.DNS_TYPE_IPV4);
                            NetworkData.instance(host).setConscryptEnabled(false);break;
                    }
                }
                return true;
            }catch(JSONException | RuntimeException ex){return false;}
        }
    }
    private MobileResets(){}
}
