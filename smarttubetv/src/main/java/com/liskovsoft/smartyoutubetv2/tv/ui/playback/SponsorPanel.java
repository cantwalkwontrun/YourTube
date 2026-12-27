package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsIcons;

import android.app.Activity;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.Toast;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.SponsorBlockSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.*;

/** Controller-friendly access to community segments, per-channel behaviour and local statistics. */
public final class SponsorPanel {
    private final Activity host;
    private final SponsorBlockData defaults;
    private final SponsorBlockController controller;
    private final PlaybackFragment player;
    private final String videoId,scope;
    private final Map<String,Integer> positions=new HashMap<>();
    private Runnable profileParent;
    private Runnable pickerParent;
    private static final String[] BEHAVIOUR={"Use defaults","Off","On","Markers only"};
    private static final String[] ACTIONS={"Use default","Skip","Skip and notify","Ask first","Marker only","Mute","Ignore"};
    private static final String[] REPEATS={"Use default","Every time","Once per video"};
    private static final int[] MINIMUM={-1,0,500,1000,2000,3000,5000,10000,15000,20000};
    private static final String[] LENGTHS={"Use default","No minimum","0.5 seconds","1 second","2 seconds","3 seconds","5 seconds","10 seconds","15 seconds","20 seconds"};

    public static String profileTerms() {
        StringBuilder terms=new StringBuilder("overrides whitelist exceptions exclude add current channel add channel by ID reset local statistics minimum segment ignore shorter than repeat skips remove channel overrides");
        for (String[] labels:new String[][]{BEHAVIOUR,ACTIONS,REPEATS,LENGTHS})
            terms.append(' ').append(Arrays.toString(labels));
        for (String key:SponsorDraft.CATEGORIES) terms.append(' ').append(SponsorDraft.label(key));
        return terms.toString();
    }

    public interface SettingsAccess { boolean active(); }
    private final SettingsAccess settings;

    private SponsorPanel(Activity activity,PlaybackFragment fragment,SettingsAccess access) {
        settings=access;
        host=activity;
        scope=AppPrefs.instance(host).activeScope();
        player=fragment;
        defaults=SponsorBlockData.instance(activity);
        controller=PlaybackPresenter.instance(activity).getController(SponsorBlockController.class);
        videoId=fragment==null || fragment.getVideo()==null?null:fragment.getVideo().videoId;
    }

    public static void manage(Activity host,SettingsAccess access) { new SponsorPanel(host,null,access).profiles(); }
    public static void forChannel(Activity host,Video item) {
        if (GeneralData.instance(host).getSettingsPassword()!=null || GeneralData.instance(host).isChildModeEnabled()) return;
        SponsorPanel panel=new SponsorPanel(host,null,null);
        if (item==null || TextUtils.isEmpty(item.channelId)) panel.toast("Open the video to load its channel details");
        else panel.profile(item.channelId,item.getAuthor());
    }
    static void open(PlaybackActivity host,PlaybackFragment player) { new SponsorPanel(host,player,null).main(); }

    private boolean editable() {
        GeneralData data=GeneralData.instance(host);
        return !host.isFinishing() && !host.isDestroyed() && TextUtils.equals(scope,AppPrefs.instance(host).activeScope()) &&
                !data.isChildModeEnabled() && (settings!=null ? settings.active() : data.getSettingsPassword()==null);
    }
    private boolean profileActive() {
        return editable() && (player==null || same());
    }
    private boolean same() {
        boolean valid=TextUtils.equals(scope,AppPrefs.instance(host).activeScope()) && !host.isFinishing() && !host.isDestroyed() && controller!=null && player!=null &&
                player.isEngineInitialized() && player.getVideo()!=null && videoId!=null && videoId.equals(player.getVideo().videoId);
        if (!valid) toast("Video changed. Open SponsorBlock again.");
        return valid;
    }
    private void toast(String message) {Toast.makeText(host,message,Toast.LENGTH_SHORT).show();}
    private void changed() {if (controller!=null) controller.refresh();}
    private String category(String id) {
        Integer label=defaults.getLocalizedRes(id);
        if (label!=null) return host.getString(label);
        if ("chapter".equals(id)) return "Chapter";
        if ("exclusive_access".equals(id)) return "Exclusive access";
        return id;
    }
    private final class Menu {
        final List<CharSequence> labels=new ArrayList<>();
        final List<Runnable> actions=new ArrayList<>();
        void add(CharSequence title,Runnable action){labels.add(title);actions.add(action);}
        Runnable parent;
        Menu() {}
        Menu(Runnable parent) {this.parent=parent;}
        void show(String title,String message) {
            if (host.isFinishing() || host.isDestroyed()) return;
            new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle(title).setMessage(message)
                .setInitialFocus(positions.containsKey(title)?positions.get(title):0)
                .setItems(labels.toArray(new CharSequence[0]),(d,i)->{
                    if (player!=null ? !same() : !editable()) return;
                    positions.put(title,i);
                    actions.get(i).run();
                }).setBackAction(parent)
                .setNegativeButton(parent==null?"Close":"Back",(d,i)->{if(parent!=null) parent.run();}).show();
        }
    }

    private void main() {
        if (!same()) return;
        Menu menu=new Menu();
        Video video=player.getVideo();
        boolean edit=editable();
        if (edit && !video.isLive && !video.isUpcoming) {
            menu.add("Submit new segments",()->{
                if (same() && editable()) SponsorEditor.show((PlaybackActivity)host,player,controller);
            });
        }
        if (controller.canUndo()) menu.add("Undo last skip",()->{if(same()) controller.undo();});
        menu.add("Segments and chapters   ·   "+controller.getSegments().size(),this::segments);
        if (edit) menu.add("Contributor account",()->SponsorAccount.open(host,this::profileActive));
        String id=controller.channel();
        SponsorProfiles rules=new SponsorProfiles(host,id,video.getAuthor());
        if (edit && rules.canEdit()) menu.add("This channel   ·   "+(rules.custom()?"Custom":"Defaults"),()->{profileParent=this::main;profile(id,video.getAuthor());});
        if (edit) {
            menu.add("Channel profiles and statistics",this::profiles);
            menu.add("SponsorBlock settings",()->{if (editable()) SponsorBlockSettingsPresenter.instance(host).show(this::changed);});
        }
        boolean waiting=rules.enabled() && !video.isLive && !video.isUpcoming && controller.waitingForChannel();
        if (waiting && edit) menu.add("Use defaults until video details load…",()->
            new YourTubeDialog.Builder(host).setTitle("Use defaults for this playback?")
                .setMessage("This will request segments for this video and apply global rules, even if the channel is excluded. Channel rules take over when its details load.")
                .setBackAction(this::main).setNegativeButton("Cancel",(d,i)->main())
                .setPositiveButton("Use defaults",(d,i)->{if (same() && editable()) controller.useDefaultsForPlayback();}).show());
        if (!video.playDownload && rules.enabled() && !waiting && !video.isLive && !video.isUpcoming)
            menu.add("Refresh segments",()->{if(same()) {changed();toast("Refreshing SponsorBlock");}});
        String status=video.isLive || video.isUpcoming?"Unavailable for live video":!defaults.isSponsorBlockEnabled()?"Off in settings":!rules.enabled()?"Off for this channel":
                waiting?"Waiting for video details":controller.isFetching()?"Checking for segments…":controller.didLookupFail()?(video.playDownload?"Not saved offline":"Segments unavailable. Try refreshing."):
                rules.markersOnly()?"Markers only":"On";
        menu.show("SponsorBlock   ·   "+status,controller.segmentSource());
    }

    private void segments() {
        if (!same()) return;
        Menu menu=new Menu(this::main);
        for (SponsorSegment s:controller.getSegments()) {
            String kind=SponsorDraft.segmentTime(s.getAction(),s.getStartMs(),s.getEndMs());
            String text=TextUtils.isEmpty(s.getDescription())?category(s.getCategory()):s.getDescription();
            menu.add(kind+"   ·   "+text+(controller.isHidden(s)?"   (hidden)":""),()->segment(s));
        }
        if (menu.actions.isEmpty() && controller.waitingForChannel()) {
            menu.add("Back to SponsorBlock",this::main);
            menu.show("Community segments","Waiting for video details before applying rules.");
            return;
        }
        if (menu.actions.isEmpty() && player.getVideo().playDownload) {
            menu.add("Back to SponsorBlock",this::main);
            menu.show("Community segments","No offline segments loaded. Use Refresh offline SponsorBlock segments in Downloads, then reopen the video.");
            return;
        }
        if (menu.actions.isEmpty()) menu.add("Refresh segments",()->{if(same()) changed();});
        menu.show("Community segments",menu.labels.size()==1 && controller.getSegments().isEmpty()?
            "No records loaded. Check the channel profile or refresh.":"Choose an entry to review, replay or vote.");
    }

    private void segment(SponsorSegment item) {
        if (!same() || !controller.getSegments().contains(item)) return;
        Menu menu=new Menu(this::segments);
        if (!"full".equals(item.getAction())) {
            menu.add("Play from start of section",()->{
                if (!same()) return;
                if (SponsorProfiles.previewable(item)) controller.preview(item.getStartMs(),item.getEndMs());
                else {controller.endPreview();player.seekPrecisely(item.getStartMs());}
                player.setPlayWhenReady(true);
            });
            if (SponsorProfiles.seekable(item)) menu.add("Jump to end",()->{
                if (same() && item.getEndMs()<=player.getDurationMs()) player.seekPrecisely(item.getEndMs());
            });
        }
        if (item.getUuid()!=null && editable()) {
            menu.add(controller.isHidden(item)?"Restore for this playback":"Hide for this playback",()->{
                if (same()) controller.toggleHidden(item);
            });
            menu.add("skip".equals(item.getAction()) || "mute".equals(item.getAction())?"Vote or correct category":"Vote",()->{
                if (same() && editable()) SponsorEditor.vote((PlaybackActivity)host,player,controller,item);
            });
        }
        String action=item.getAction();
        String timing=SponsorDraft.segmentTime(action,item.getStartMs(),item.getEndMs());
        String label=TextUtils.isEmpty(action) || "full".equals(action) ? "" : "   ·   "+SponsorDraft.actionLabel(action);
        menu.show(category(item.getCategory()),timing+label+"   ·   "+item.getVotes()+(item.getVotes()==1?" vote":" votes")+(item.isLocked()?"   ·   Locked":"")+
            (TextUtils.isEmpty(item.getDescription())?"":"\n"+item.getDescription()));
    }

    private void addChannel(String previous) {
        if (!profileActive()) return;
        EditText field=new EditText(host);
        field.setSingleLine();
        field.setHint("UC…");
        field.setText(previous);
        field.setSelection(previous.length());
        new YourTubeDialog.Builder(host).setTitle("Add channel by ID").setView(field)
            .setMessage(previous.isEmpty() ? "Enter the 24-character YouTube channel ID. Choose a non-default setting to save the profile."
                    : "Invalid channel ID. Enter UC followed by 22 letters, digits, underscores or hyphens.")
            .setBackAction(this::profiles).setNegativeButton("Cancel",(d,i)->profiles())
            .setPositiveButton("Continue",(d,i)->{
                if (!profileActive()) return;
                String id=field.getText().toString().trim();
                if (!id.matches("UC[A-Za-z0-9_-]{22}")) {addChannel(id);return;}
                profileParent=this::profiles;
                profile(id,null);
            }).show();
        field.requestFocus();
    }

    private void profiles() {
        if (!profileActive()) {toast("Open protected settings to change channel profiles");return;}
        SponsorProfiles all=new SponsorProfiles(host,null,null);
        Menu menu=new Menu(player==null?null:this::main);
        List<String> ids=all.ids();
        if (settings!=null) {
            Video active=PlaybackPresenter.instance(host).getVideo();
            String channel=controller==null?null:controller.channel();
            if (active!=null && !TextUtils.isEmpty(channel) && !ids.contains(channel)) {
                String author=TextUtils.isEmpty(active.getAuthor())?channel:active.getAuthor();
                menu.add("Add current channel   ·   "+author,()->{
                    if (!profileActive()) return;
                    profileParent=this::profiles;
                    profile(channel,author);
                });
            }
            menu.add("Add channel by ID",()->addChannel(""));
        }
        Collections.sort(ids);
        for (String id:ids) {
            SponsorProfiles p=new SponsorProfiles(host,id,null);
            menu.add(p.label()+"   ·   "+BEHAVIOUR[p.choice("enabled")+1],()->{profileParent=this::profiles;profile(id,p.label());});
        }
        menu.add("Reset local statistics",()->new YourTubeDialog.Builder(host).setTitle("Reset statistics?")
            .setMessage("Only the local skip count and skipped duration will be reset.")
            .setBackAction(this::profiles).setNegativeButton("Cancel",(d,i)->profiles()).setPositiveButton("Reset",(d,i)->{if (profileActive()) {if (!all.clearStats()) toast("Could not reset statistics."); profiles();}}).show());
        menu.show("SponsorBlock profiles",all.count()+" skips   ·   "+SponsorDraft.compactTime(all.savedMs())+" of video skipped locally\n"+
            "Open SponsorBlock during playback to customise the current channel. The global master switch takes priority.");
    }

    private interface Pick {void choose(int i);}
    private void choose(String title,String[] labels,int selected,Pick pick) {
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle(title).setSelectedIndex(selected).setItems(labels,(d,i)->{
            if (profileActive()) pick.choose(i);
        }).setBackAction(pickerParent).setNegativeButton("Cancel",(d,i)->pickerParent.run()).show();
    }

    private void updateRule(SponsorProfiles rules,String key,int value,Runnable reload) {
        if (!rules.put(key,value)) {
            toast("Could not save the channel profile. Check free space and try again.");
            if (profileActive()) pickerParent.run();
            return;
        }
        reload.run();
    }

    private void profile(String id,String name) {
        if (!profileActive() || TextUtils.isEmpty(id)) return;
        pickerParent=()->profile(id,name);
        SponsorProfiles rules=new SponsorProfiles(host,id,name);
        Runnable reload=()->{if(controller!=null && id.equals(controller.channel())) changed();profile(id,name);};
        Menu menu=new Menu(profileParent);
        int enabled=rules.choice("enabled")+1, once=rules.choice("once")+1;
        int min=Math.max(0,Arrays.binarySearch(MINIMUM,rules.choice("minimum")));
        menu.add("Behaviour   ·   "+BEHAVIOUR[enabled],()->choose("Channel behaviour",BEHAVIOUR,enabled,i->updateRule(rules,"enabled",i-1,reload)));
        menu.add("Ignore shorter than   ·   "+LENGTHS[min],()->choose("Minimum segment",LENGTHS,min,i->updateRule(rules,"minimum",MINIMUM[i],reload)));
        menu.add("Repeat skips   ·   "+REPEATS[once],()->choose("Repeat skips",REPEATS,once,i->updateRule(rules,"once",i-1,reload)));
        for (String key:SponsorDraft.CATEGORIES) {
            boolean info="chapter".equals(key) || "exclusive_access".equals(key);
            boolean point=SponsorSegment.CATEGORY_POI_HIGHLIGHT.equals(key) || info;
            int selected=rules.choice(key)+1;
            String label=SponsorDraft.label(key);
            String[] options=point?new String[]{"Use default",info?"Show":"Marker only","Ignore"}:ACTIONS;
            menu.add(com.liskovsoft.smartyoutubetv2.common.utils.SponsorCategoryIcons.label(host,key,label+"   ·   "+(info && selected==4?"Show":ACTIONS[selected])),()->choose(label,options,point?(selected==6?2:selected==0?0:1):selected,i->{
                updateRule(rules,key,point?new int[]{-1,3,5}[i]:i-1,reload);
            }));
        }
        if (rules.custom()) menu.add("Remove channel overrides",()->new YourTubeDialog.Builder(host)
            .setTitle("Use global settings?").setMessage(rules.label()).setBackAction(pickerParent).setNegativeButton("Cancel",(d,i)->pickerParent.run())
            .setPositiveButton("Remove",(d,i)->{if (!profileActive()) return;
                if (!rules.reset()) {toast("Could not remove channel overrides.");pickerParent.run();return;}
                changed();
                toast("Using global settings");}).show());
        menu.show("Channel   ·   "+rules.label(),!defaults.isSponsorBlockEnabled()?"SponsorBlock is off globally. Choices will be saved.":
            defaults.isChannelExcluded(id)?"Excluded globally. Select On to override for this profile.":"Only this channel changes. Other channels keep their current rules.");
    }
}
