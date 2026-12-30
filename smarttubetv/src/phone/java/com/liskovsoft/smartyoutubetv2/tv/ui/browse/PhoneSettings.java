package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.EditText;
import com.liskovsoft.smartyoutubetv2.common.prefs.SearchData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorOptions;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneActionSheet.flag;
import java.util.*;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorPanel;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorAdvanced;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.RuleSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.CatalogSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.BackupSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.ServiceSettings;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorAccount;

/** Profile settings and their menus. The screen owns navigation and refreshes live views. */
final class PhoneSettings {
    private final Activity host;
    private final FeedOptions options;
    private final PhoneScreen screen;

    PhoneSettings(Activity host,FeedOptions options,PhoneScreen screen){
        this.host=host;
        this.options=options;
        this.screen=screen;
    }

    static String key(String name) {return "mobile.v1."+name;}
    String read(String name,String fallback) {
        String value=options.prefs.getProfileData(key(name));
        return value==null?fallback:value;
    }
    boolean enabled(String name) {return "1".equals(read(name,"0"));}
    void write(String name,String value) {
        options.prefs.setProfileData(key(name),value);
        if("large".equals(name) || "hideProgress".equals(name))screen.readCardOptions();
    }
    void flip(String name) {write(name,enabled(name)?"0":"1");}

    int downloadQuality(){
        try{return Integer.parseInt(read("downloadQuality","0"));}
        catch(NumberFormatException ignored){return 0;}
    }

    void downloadSettings(Runnable manageDownloads){
        String quality="Download quality";
        String network="Mobile data and metered Wi-Fi";
        screen.menu("Downloads",new String[]{
                quality+" · "+DownloadQualitySheet.qualityName(downloadQuality()),
                network+" · "+DownloadNetwork.name(DownloadNetwork.preference(host)),
                "Manage downloads"},index->{
            if(index==2){
                manageDownloads.run();
                return;
            }
            boolean metered=index==1;
            int[] values=metered?new int[]{0,-1,144,240,360,480,720,1080}
                    :new int[]{0,-1,2160,1440,1080,720,480,360,240,144};
            int current=metered?DownloadNetwork.preference(host):downloadQuality();
            String[] labels=new String[values.length];
            for(int i=0;i<values.length;i++){
                int value=values[i];
                String name=metered?DownloadNetwork.name(value):DownloadQualitySheet.qualityName(value);
                labels[i]=name+(value==current?"  ✓":"");
            }
            screen.menu(metered?network:quality,labels,i->{
                write(metered?"downloadData":"downloadQuality",String.valueOf(values[i]));
                downloadSettings(manageDownloads);
            });
        });
    }

    private interface SettingRow { void accept(String label,Runnable action); }
    private static String segmentLength(long ms){
        if(ms==0)return "Off";
        return (ms%1000==0?Long.toString(ms/1000):Double.toString(ms/1000.0))+" s";
    }
    void sponsorSettings(){
        SponsorBlockData sb=SponsorBlockData.instance(host);
        String[] actions={"Skip","Skip with notice","Ask first","Do nothing","Mute"};
        List<String> rows=new ArrayList<>();
        List<Runnable> handlers=new ArrayList<>();
        Map<Integer,String> categories=new HashMap<>(),sections=new HashMap<>();
        SettingRow add=(label,run)->{rows.add(label);handlers.add(run);};
        Runnable update=()->{screen.refreshSponsor();sponsorSettings();};
        add.accept("Enable SponsorBlock"+flag(sb.isSponsorBlockEnabled()),()->{
            sb.setSponsorBlockEnabled(!sb.isSponsorBlockEnabled());update.run();
        });
        add.accept("Channel profiles",()->SponsorPanel.manage(host,screen::isAttachedToWindow));
        add.accept("Contributor account",()->SponsorAccount.open(host,screen::isAttachedToWindow));
        SponsorOptions prefs=new SponsorOptions(host);
        add.accept("Advanced skip rules and presets",()->RuleSettings.open(host,update));
        sections.put(rows.size(),"Playback");
        add.accept("Skip only once"+flag(sb.isDontSkipSegmentAgainEnabled()),()->{
            sb.setDontSkipSegmentAgainEnabled(!sb.isDontSkipSegmentAgainEnabled());update.run();
        });
        add.accept("Minimum length · "+segmentLength(sb.getIgnoredDurationMs()),()->{
            String[] lengths=new String[41];
            for(int i=0;i<lengths.length;i++)lengths[i]=segmentLength(i*500L);
            screen.menu("Minimum segment length",lengths,i->{sb.setIgnoredDurationMs(i*500L);update.run();});
        });
        add.accept("Paid content notification"+flag(sb.isPaidContentNotificationEnabled()),()->{
            sb.setPaidContentNotificationEnabled(!sb.isPaidContentNotificationEnabled());sponsorSettings();
        });
        sections.put(rows.size(),"Actions and timeline markers");
        for(String key:sb.getAllCategories()){
            categories.put(rows.size(),key);
            boolean marker=sb.isColorMarkerEnabled(key);
            Runnable toggle=()->{
                if(marker)sb.disableColorMarker(key);else sb.enableColorMarker(key);
                update.run();
            };
            if(com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment.CATEGORY_POI_HIGHLIGHT.equals(key)){
                add.accept("Highlight · "+SponsorOptions.HIGHLIGHTS[prefs.highlight(sb)],()->SponsorAdvanced.highlight(host,update));continue;
            }
            Integer res=sb.getLocalizedRes(key);
            String name=res==null?key:host.getString(res);
            int action=sb.getAction(key);
            String state=action>=0 && action<actions.length?actions[action]:"Default";
            add.accept(name+" · "+state+"\nMarker "+(marker?"on":"off"),()->{
                String[] choices=Arrays.copyOf(actions,actions.length+1);
                choices[actions.length]=marker?"Hide timeline marker":"Show timeline marker";
                screen.menu(name,choices,i->{
                    if(i==actions.length)toggle.run();
                    else {sb.setAction(key,i);update.run();}
                });
            });
        }
        add.accept("Category colours",()->SponsorAdvanced.colours(host,update));
        sections.put(rows.size(),"Chapters and labels");
        for(int n=0;n<SponsorOptions.KEYS.length;n++){
            String key=SponsorOptions.KEYS[n];
            add.accept(SponsorOptions.LABELS[n]+flag(prefs.on(key)),()->{prefs.put(key,!prefs.on(key));update.run();});
        }
        sections.put(rows.size(),"Thumbnails");
        add.accept("Thumbnail labels"+flag(!enabled("hideSponsorLabels")),()->{flip("hideSponsorLabels");sponsorSettings();});
        sections.put(rows.size(),"Service");
        add.accept("Service and drafts",()->ServiceSettings.open(host,update));
        add.accept("SponsorBlock compatibility",()->CatalogSettings.open(host,update));
        add.accept("SponsorBlock backup",()->BackupSettings.open(host,update));

        add.accept("Service status",()->com.liskovsoft.smartyoutubetv2.common.utils.Utils.openLink(host,host.getString(com.liskovsoft.smartyoutubetv2.common.R.string.content_block_status_url)));
        add.accept("About SponsorBlock",()->com.liskovsoft.smartyoutubetv2.common.utils.Utils.openLink(host,host.getString(com.liskovsoft.smartyoutubetv2.common.R.string.content_block_provider_url)));
        screen.settingsDialog(true).render("SponsorBlock",rows.toArray(new String[0]),i->handlers.get(i).run(),categories,sections);
    }

    void appearance(){
        screen.menu("Appearance",new String[]{"Compact feed"+flag(enabled("compact")),"Larger text"+flag(enabled("large")),
            "High contrast"+flag(options.highContrast),"Reduce motion"+flag(options.reduceMotion),
            "Show watch progress"+flag(!enabled("hideProgress"))},i->{
            if(i==0)flip("compact");
            if(i==1)flip("large");
            if(i==2)options.highContrast=!options.highContrast;
            if(i==3)options.reduceMotion=!options.reduceMotion;
            if(i==4)flip("hideProgress");
            if(i==2 || i==3)options.save(host);
            screen.refreshCurrentPage();appearance();
        });
    }
    void searchOptions(){
        SearchData data=SearchData.instance(host);
        screen.menu("Search",new String[]{"Voice search"+flag(options.voice),"Show keyboard automatically"+flag(!enabled("keyboardOff")),
            "Typing suggestions"+flag(!data.isTypingCorrectionDisabled()),"Save search history"+flag(!data.isSearchHistoryDisabled())},i->{
            if(i==0){options.voice=!options.voice;options.save(host);}
            if(i==1)flip("keyboardOff");
            if(i==2)data.setTypingCorrectionDisabled(!data.isTypingCorrectionDisabled());
            if(i==3)data.setSearchHistoryDisabled(!data.isSearchHistoryDisabled());
            if(i==0 || i==2)screen.refreshSearchControls();
            searchOptions();
        });
    }

    static final String[] ACTIONS={"Play next","Add to queue","Channel rule","Download","SponsorBlock channel profile","Share","Open channel","Compare DeArrow","Save to playlist"};
    static final String AGE_FILTER="Filter by upload age";
    static final String EXTRA="More options";
    static String defaultGroup(String key){
        return key.equals("SponsorBlock channel profile") || key.equals("Compare DeArrow")?EXTRA:"";
    }
    String groupFor(String key){return read("group."+key,defaultGroup(key));}
    static String actionLabel(String key){
        if(key.equals("Channel rule"))return AGE_FILTER;
        return key.equals("Open channel")?"Go to channel":key;
    }
    List<String> order(){
        List<String> list=new ArrayList<>();
        for(String s:read("order","").split(","))if(Arrays.asList(ACTIONS).contains(s) && !list.contains(s))list.add(s);
        if(list.isEmpty())Collections.addAll(list,"Play next","Add to queue","Open channel");
        if(!list.contains("Save to playlist"))list.add(list.indexOf("Add to queue")+1,"Save to playlist");
        for(String s:ACTIONS)if(!list.contains(s))list.add(s);
        return list;
    }
    void customise(){
        List<String> names=order();List<String> labels=new ArrayList<>();
        for(String name:names){
            String group=groupFor(name);
            labels.add(actionLabel(name)+flag(!enabled("hide."+name))+(group.isEmpty()?"":" · "+group));
        }
        if(screen.settingsDialog(false)==null)labels.add("Reset video menu");
        screen.menu("Video menu",labels.toArray(new String[0]),i->{
            if(i==names.size()){write("order","");for(String s:names){write("hide."+s,"0");write("group."+s,defaultGroup(s));}customise();return;}
            String name=names.get(i);
            screen.menu(actionLabel(name),new String[]{enabled("hide."+name)?"Show":"Hide","Move up","Move down","Move to top","Choose submenu"},j->{
                if(j==4){groupEditor(name);return;}
                if(j==0)flip("hide."+name);
                else{names.remove(i);names.add(j==3?0:Math.max(0,Math.min(names.size(),i+(j==1?-1:1))),name);write("order",TextUtils.join(",",names));}
                customise();
            });
        });
    }
    private void groupEditor(String name){
        EditText field=new EditText(host);field.setSingleLine();field.setText(groupFor(name));
        field.setHint("For example, Save / Later");
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Submenu for "+actionLabel(name))
            .setMessage("Use / between levels, up to three. Leave blank for the main menu.")
            .setView(field).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,i)->{
                String value=field.getText().toString().trim();
                String[] levels=value.split("/",-1);
                if(levels.length>3){screen.settingsUi.notice("Choose up to three levels");return;}
                for(int j=0;j<levels.length;j++){
                    levels[j]=levels[j].trim();
                    if(levels[j].length()>30 || !value.isEmpty() && levels[j].isEmpty()){screen.settingsUi.notice("Use 1–30 characters for each level");return;}
                }
                write("group."+name,TextUtils.join("/",levels));customise();
            }).show();
    }
}
