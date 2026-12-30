package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.text.TextUtils;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.AccountSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.DeArrowSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.GeneralSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.LanguageSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.PlayerSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SubtitleSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Settings pages, reset actions and Home filter menus. */
final class PhonePreferencesPage {
    private final PhoneScreen rootScreen;

    PhonePreferencesPage(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    void notice(String message){
        if(rootScreen.settingsPages!=null)PhoneNotice.show(rootScreen.host,message,null,false,rootScreen.settingsPages);
        else PhoneNotice.show(rootScreen.host,message);
    }

    void readCardOptions(){
        rootScreen.largeText=rootScreen.flag("large");
        rootScreen.watchUi.setLargeText(rootScreen.largeText);
        rootScreen.profileUi.library=new PhoneLibrary(rootScreen.host,rootScreen.largeText,rootScreen.options.highContrast,rootScreen.videoCards);
        rootScreen.showProgress=!rootScreen.flag("hideProgress");
    }
    private Map<String,String> availableChannels(){
        Map<String,String> channels=new LinkedHashMap<>();
        List<Video> available=new ArrayList<>(rootScreen.pages.homeItems());
        available.addAll(rootScreen.videos);
        for(Video video:available){
            if(!TextUtils.isEmpty(video.channelId) && !TextUtils.isEmpty(video.getAuthor()))
                channels.put(video.channelId,video.getAuthor());
        }
        return channels;
    }
    ImageView updateIcon;

    void appUpdates() {
        String available=RepoUpdates.available(rootScreen.host),ready=RepoUpdates.ready(rootScreen.host);
        boolean auto=RepoUpdates.enabled(rootScreen.host);
        rootScreen.menus.menu(rootScreen.settingsPages==null?"YourTube "+com.liskovsoft.smartyoutubetv2.tv.BuildConfig.VERSION_NAME:"App updates",
                new String[]{!ready.isEmpty()?"Verify online and install · "+ready:available.isEmpty()?"Check for updates":"Download update "+available,
                        "Daily checks on unmetered networks"+rootScreen.flag(auto)},i->{
            if(i==0)RepoUpdates.check(rootScreen.host,true);
            else {RepoUpdates.enable(rootScreen.host,!auto);appUpdates();}
        });
    }
    private void credits(){
        MobileSettingsPages pages=rootScreen.settingsPages;
        if(pages==null)return;
        LinearLayout list=rootScreen.row();list.setOrientation(VERTICAL);list.setPadding(rootScreen.dp(10),0,rootScreen.dp(10),rootScreen.dp(16));
        TextView credits=rootScreen.label("YourTube "+com.liskovsoft.smartyoutubetv2.tv.BuildConfig.VERSION_NAME+
            "\n\nBuilt on SmartTube by yuliskov and contributors. Video labels and segments by the SponsorBlock community. Alternative titles and thumbnails by the DeArrow community.",16,-1);
        credits.setMaxLines(Integer.MAX_VALUE);list.addView(credits);
        for(String file:new String[]{"Credits.txt","SmartTube-MIT.txt","Apache-2.0.txt","DoubleTapPlayerView-MIT.txt","J2V8-EPL-1.0.txt"}){
            String title=file.replace(".txt","").replace('-',' ');
            rootScreen.button(list,title,()->{
                try(java.io.InputStream input=rootScreen.host.getAssets().open(file);
                    java.util.Scanner scanner=new java.util.Scanner(input,"UTF-8").useDelimiter("\\A")){
                    TextView text=rootScreen.label(scanner.hasNext()?scanner.next():"",14,INK);
                    text.setMaxLines(Integer.MAX_VALUE);text.setTextIsSelectable(true);
                    text.setPadding(rootScreen.dp(18),rootScreen.dp(12),rootScreen.dp(18),rootScreen.dp(24));
                    pages.page(title,text);
                }catch(java.io.IOException unavailable){notice("Licence unavailable");}
            });
            SettingsIcons.attach((TextView)list.getChildAt(list.getChildCount()-1),"Licences",rootScreen.dp(21),rootScreen.dp(12));
        }
        pages.page("Version, licences and credits",list);
    }
    void settings() {
        rootScreen.options.read();
        MobileSettingsPages dialog=rootScreen.settingsPages=new MobileSettingsPages(rootScreen.host);
        dialog.setOnDismissListener(d->{if(rootScreen.settingsPages==dialog)rootScreen.settingsPages=null;});
        dialog.resetPage=key->resetPreferences(key,true);
        PhoneSettingsHome home=new PhoneSettingsHome(rootScreen.host,rootScreen.largeText,rootScreen.options.highContrast);
        home.add("Accounts and sign-in","Choose a profile or add a YouTube account",
                ()->AccountSettingsPresenter.instance(rootScreen.host).show());
        home.add("Language and region","App language and content country",
                ()->LanguageSettingsPresenter.instance(rootScreen.host).show());
        home.add("Home filters","Watched percentage, Shorts, live, films, views, mixes and members only",
                this::filtersMenu);
        home.add("Channel rules","Upload age or hide a channel on Home",
                ()->rootScreen.options.manage(rootScreen.host,rootScreen::isAttachedToWindow,rootScreen.feedLoader::redraw,availableChannels()));
        home.add("Appearance and accessibility","Compact feed, text size, contrast and motion",
                rootScreen.preferences::appearance);
        home.add("Search and voice","Keyboard, speech and search history",
                rootScreen.preferences::searchOptions);
        home.add("Bottom navigation","Reorder tabs or add Shorts, Trending and Profile. Swipe in the same order.",
                rootScreen.navigationUi::editTabs);
        home.add("Video menu","Reorder or hide Play next, Download and Share",
                rootScreen.preferences::customise);
        home.add("Playback speed","Default speed, from 0.25× to 3×",
                ()->rootScreen.watchPage.speed(true));
        home.add("Player, quality and audio","Video presets, buffer, zoom, audio language, volume, delay and sleep timer",
                ()->PlayerSettingsPresenter.instance(rootScreen.host).showMobile());
        home.add("Touch controls and miniplayer","Double tap, hold to seek, swipe for volume or brightness, mirror video and timeline marker",
                this::gestures);
        home.add("Captions","Subtitle size, position, colour and style",
                ()->SubtitleSettingsPresenter.instance(rootScreen.host).show());
        home.add("Playlist and autoplay","Repeat mode, skip Shorts, save and restore the queue",
                rootScreen.queueActions::queueSettings);
        home.add("Comments and live chat","Show the discussion button and simplify comments",
                this::chatSettings);
        home.add("SponsorBlock","Skip categories, markers, minimum duration, channel profiles and contributor ID",
                rootScreen.preferences::sponsorSettings);
        home.add("DeArrow","Community titles, thumbnails and fallback images",
                ()->DeArrowSettingsPresenter.instance(rootScreen.host).show(()->{if(rootScreen.isAttachedToWindow())rootScreen.refreshCurrentPage();}));
        home.add("Downloads","Download quality, mobile data, metered Wi-Fi and saved videos",
                rootScreen.downloadPageUi::downloadSettings);
        home.add("Nearby link","Use your phone or tablet as a remote and control TV volume",
                this::watchOnTV);
        home.add("History, network and background play","Watch history, network preferences and background audio",
                ()->GeneralSettingsPresenter.instance(rootScreen.host).showMobile());
        home.add("Backup and sync","Pair devices, sync settings and schedule backups",
                ()->SyncMenu.open(rootScreen.host));
        home.add("Import and export","YouTube Master Suite channel rules and Home preferences",
                this::files);
        home.add("Open YouTube links","Choose YourTube as the default app for supported links in Android settings",
                ()->com.liskovsoft.smartyoutubetv2.tv.ui.main.YouTubeLinkActivity.showSettings(rootScreen.host));
        home.add("App updates","Check for updates from GitHub and manage automatic checks",
                this::appUpdates);
        home.add("Version, licences and credits","Open source software and attribution",
                this::credits);
        home.add("Reset settings","Restore one settings page or all preferences",
                this::resetMenu);
        home.show(dialog,rootScreen.searchUi.searchField("Search settings"),rootScreen.searchUi.searchParams());
    }
    @androidx.annotation.VisibleForTesting
    void watchOnTV(){
        rootScreen.menus.menu("Nearby link",new String[]{RemoteSetup.SCAN,RemoteSetup.TV_CODE,
                NearbyLink.hasPeer(rootScreen.host)?"Manage TV":"Pairing options",
                "Control TV volume with phone buttons"+rootScreen.flag(!rootScreen.flag("localVolumeKeys")),
                "Repeat while held"+rootScreen.flag(!rootScreen.flag("singleVolumeStep"))},i->{
            if(i<3 && GeneralData.instance(rootScreen.host).isChildModeEnabled()){
                notice("Linking is unavailable in child mode");
                return;
            }
            if(i==0){RemoteSetup.scanForSettings(rootScreen.host);return;}
            if(i==1){RemoteSetup.connectCode(rootScreen.host,false);return;}
            if(i==2){NearbyLink.choose(rootScreen.host);return;}
            rootScreen.preferences.flip(i==3?"localVolumeKeys":"singleVolumeStep");
            NearbyLink.volumeChanged.run();
            watchOnTV();
        });
    }
    private void resetMenu(){
        List<String> keys=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        for(String[] group:MobileSettingsPages.GROUPS)for(int i=1;i<group.length;i++){
            String key=group[i];
            if(MobileResets.supports(key)){keys.add(key);labels.add(MobileSettingsPages.title(key));}
        }
        labels.add("Reset all settings");
        rootScreen.menus.menu("Reset settings",labels.toArray(new String[0]),i->resetPreferences(i==keys.size()?null:keys.get(i),false));
    }
    private void resetPreferences(String key,boolean reopen){
        MobileResets.confirm(rootScreen.host,key,()->{
            rootScreen.options.read();readCardOptions();rootScreen.controlsState.invalidate();
            if(key==null || "Bottom navigation".equals(key))rootScreen.navigationUi.applyTabs(new PhoneTabs(rootScreen.preferences.read("tabs","")));
            if(key==null || "SponsorBlock".equals(key))refreshSponsor();
            if(key==null || "Watch on TV".equals(MobileSettingsPages.title(key)))NearbyLink.volumeChanged.run();
            if((key==null || "Gestures and miniplayer".equals(MobileSettingsPages.title(key)))
                    && rootScreen.playback!=null && rootScreen.presenter.getPlayer()!=null)
                rootScreen.presenter.getPlayer().setVideoFlipEnabled(rootScreen.options.player.isVideoFlipEnabled());
            if(key==null || "Playback speed".equals(key)){
                if(rootScreen.presenter.getPlayer()!=null)rootScreen.presenter.getPlayer().setSpeed(rootScreen.options.player.getSpeed());
            }
            if(key==null || "Search and voice".equals(MobileSettingsPages.title(key)))rootScreen.searchUi.refreshSearchControls();
            if(key==null || "Appearance and accessibility".equals(MobileSettingsPages.title(key)))rootScreen.refreshCurrentPage();
            else if("Downloads".equals(key) && rootScreen.page==PhoneTabs.DOWNLOADS)rootScreen.downloadPageUi.downloadPage();
            else rootScreen.feedLoader.redraw();
            if(!reopen || rootScreen.settingsPages==null)return;
            switch(key){
                case "Home filters":filtersMenu();break;
                case "Player controls":gestures();break;
                case "Appearance":rootScreen.preferences.appearance();break;
                case "Search":rootScreen.preferences.searchOptions();break;
                case "Playlist and autoplay":rootScreen.queueActions.queueSettings();break;
                case "Downloads":rootScreen.downloadPageUi.downloadSettings();break;
                case "Video menu":rootScreen.preferences.customise();break;
                case "Comments and live chat":chatSettings();break;
                case "SponsorBlock":rootScreen.preferences.sponsorSettings();break;
                case "Bottom navigation":rootScreen.navigationUi.editTabs();break;
                case "Nearby link":watchOnTV();break;
                case "App updates":appUpdates();break;
                default:break;
            }
        });
    }
    MobileSettingsPages settingsDialog(boolean create){
        if(create && rootScreen.settingsPages==null){
            MobileSettingsPages dialog=rootScreen.settingsPages=new MobileSettingsPages(rootScreen.host);
            dialog.setOnDismissListener(d->{if(rootScreen.settingsPages==dialog)rootScreen.settingsPages=null;});
            dialog.show();
        }
        return rootScreen.settingsPages;
    }
    void gestures(){
        rootScreen.menus.menu("Player controls",new String[]{"Double tap to seek"+rootScreen.flag(!rootScreen.flag("noTap")),"Double-tap interval · "+rootScreen.preferences.read("jump","10")+" seconds",
            "Mirror video"+rootScreen.flag(rootScreen.options.player.isVideoFlipEnabled()),"Compact controls"+rootScreen.flag(rootScreen.flag("compactPlayer")),
            "Timeline marker · "+rootScreen.preferences.read("marker","Red"),"Previous button"+rootScreen.flag(rootScreen.flag("prev")),"Pause on return to Home"+rootScreen.flag(rootScreen.options.homePlayback==1),"Show miniplayer"+rootScreen.flag(!rootScreen.flag("hideMini")),"Timeline markers"+rootScreen.flag(rootScreen.options.markers),
            "Picture-in-picture on Home"+rootScreen.flag(rootScreen.playbackLifecycle.homeMode(PlayerData.BACKGROUND_MODE_PIP)),"Full screen gestures"},i->{
            if(i==10){PhoneGestures.open(rootScreen.host,this::gestures);return;}
            if(i==0)rootScreen.preferences.flip("noTap");
            if(i==1){String[] values={"5","10","15","20","30","60"};rootScreen.menus.menu("Double-tap interval in seconds",values,j->{rootScreen.preferences.write("jump",values[j]);gestures();});return;}
            if(i==2){rootScreen.options.player.setVideoFlipEnabled(!rootScreen.options.player.isVideoFlipEnabled());
                if(rootScreen.playback!=null && rootScreen.presenter.getPlayer()!=null)rootScreen.presenter.getPlayer().setVideoFlipEnabled(rootScreen.options.player.isVideoFlipEnabled());}
            if(i==3)rootScreen.preferences.flip("compactPlayer");
            if(i==4){String[] values={"Red","White","YourTube","Choose an image"};rootScreen.menus.menu("Timeline marker",values,j->{if(j==3){TimelineMarker.choose(rootScreen.host,rootScreen,rootScreen.options,rootScreen.preferences,()->{rootScreen.controlsState.invalidate();gestures();});return;}rootScreen.preferences.write("markerImage","");rootScreen.preferences.write("marker",values[j]);rootScreen.controlsState.invalidate();gestures();});return;}
            if(i==5)rootScreen.preferences.flip("prev");
            if(i==6){rootScreen.options.homePlayback=rootScreen.options.homePlayback==1?0:1;rootScreen.options.save(rootScreen.host);}
            if(i==7)rootScreen.preferences.flip("hideMini");
            if(i==8){rootScreen.options.markers=!rootScreen.options.markers;rootScreen.options.save(rootScreen.host);}
            if(i==9){
                rootScreen.options.player.setHomePip(GeneralData.instance(rootScreen.host),!rootScreen.playbackLifecycle.homeMode(PlayerData.BACKGROUND_MODE_PIP));
            }
            rootScreen.controlsState.invalidate();gestures();
        });
    }
    @androidx.annotation.VisibleForTesting
    void chatSettings(){
        rootScreen.menus.menu("Comments and live chat",new String[]{"Discussion button"+rootScreen.flag(!rootScreen.flag("hideChat")),"Open live chat automatically"+rootScreen.flag(rootScreen.options.player.isLiveChatEnabled()),
            "Compact comments"+rootScreen.flag(rootScreen.flag("compactComments"))},i->{
            if(i==0)rootScreen.preferences.flip("hideChat");
            if(i==1)rootScreen.options.player.setLiveChatEnabled(!rootScreen.options.player.isLiveChatEnabled());
            if(i==2)rootScreen.preferences.flip("compactComments");
            rootScreen.controlsState.invalidate();chatSettings();
        });
    }
    private void files(){
        rootScreen.menus.menu("Import and export",new String[]{"Export Master Suite channel rules","Merge channel rules","Replace channel rules",
            "Export Home preferences","Restore Home preferences"},i->new PhoneFiles(rootScreen.host,rootScreen.options,rootScreen.feedLoader::redraw).choose(i));
    }
    void refreshSponsor() {
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController ctrl=
            rootScreen.presenter.getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController.class);
        if(rootScreen.playback!=null && ctrl!=null) ctrl.refresh();
    }
    void filtersMenu() {
        rootScreen.options.read();
        FeedFilter f=rootScreen.options.f;
        MediaServiceData data=MediaServiceData.instance();
        int upcoming=MediaServiceData.CONTENT_UPCOMING_HOME;
        boolean shared=data.isContentHidden(upcoming);
        String scope=rootScreen.owner;
        List<String> labels=new ArrayList<>(Arrays.asList("Hide watched"+rootScreen.flag(f.hideWatched || f.freshOnly),
            PhoneFeed.threshold(f.freshOnly,f.hideWatched,f.threshold),
            "Only unwatched"+rootScreen.flag(f.freshOnly),"Hide Shorts"+rootScreen.flag(f.shorts),"Hide live"+rootScreen.flag(f.live),"Hide upcoming"+(shared?" \u00b7 On (shared)":rootScreen.flag(f.upcoming)),
            "Films · "+HomeFilters.FILMS[rootScreen.options.home.films],"Minimum views · "+HomeFilters.VIEWS[rootScreen.options.home.views]));
        for(HomeFilters.Rule r:HomeFilters.Rule.values()) labels.add(r.title+rootScreen.flag(rootScreen.options.home.hides(r)));
        rootScreen.menus.menu("Home filters",labels.toArray(new String[0]),i->{
            switch(i) {
                case 0:f.hideWatched=!(f.hideWatched || f.freshOnly);f.freshOnly=false;break;
                case 1:rootScreen.menus.menu("Count as watched",new String[]{"50%","75%","80%","90%","95%","100%"},j->{f.hideWatched=true;f.freshOnly=false;f.threshold=new int[]{50,75,80,90,95,100}[j];save();});return;
                case 2:f.freshOnly=!f.freshOnly;if(f.freshOnly)f.hideWatched=true;break;
                case 3:f.shorts=!f.shorts;break;
                case 4:f.live=!f.live;break;
                case 5:
                    if(!shared){f.upcoming=!f.upcoming;break;}
                    new YourTubeDialog.Builder(rootScreen.host).setItemIcon(SettingsIcons::attach).setTitle("Hide upcoming")
                        .setMessage("Turn off the shared Home filter for all profiles and this profile's Home rule?")
                        .setNegativeButton("Cancel",null).setPositiveButton("Turn off",(d,index)->{
                            if(!rootScreen.isAttachedToWindow() || !scope.equals(rootScreen.sessionOwner()))return;
                            f.upcoming=false;
                            if(rootScreen.options.save(rootScreen.host)){
                                data.setContentHidden(upcoming,false);
                                rootScreen.pages.invalidateHome();
                                if(rootScreen.page==0 && rootScreen.query.isEmpty())rootScreen.navigationUi.display(rootScreen.pages.current);
                            }
                            filtersMenu();
                        }).show();
                    return;
                case 6:rootScreen.menus.menu("Films",HomeFilters.FILMS,j->{rootScreen.options.home.films=j;save();});return;
                case 7:rootScreen.menus.menu("Minimum views",HomeFilters.VIEWS,j->{rootScreen.options.home.views=j;save();});return;
                default:HomeFilters.Rule rule=HomeFilters.Rule.values()[i-8];rootScreen.options.home.set(rule,!rootScreen.options.home.hides(rule));
            }
            save();
        });
    }
    private void save() {rootScreen.options.save(rootScreen.host);rootScreen.feedLoader.redraw();filtersMenu();}
}
