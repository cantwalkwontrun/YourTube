package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.RemoteController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SuggestionsController;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import java.util.*;

final class LivingRoom {
    final YourTubeSurface ui;
    final BrowseActivity host;
    final FeedOptions prefs;
    final Playlist list=Playlist.instance();
    final PlaybackPresenter player;
    final RemoteController receiver;

    LivingRoom(YourTubeSurface surface) {
        ui=surface;
        host=ui.host;
        prefs=ui.options;
        player=PlaybackPresenter.instance(host);
        receiver=player.getController(RemoteController.class);
    }
    void toast(String message) { Toast.makeText(host,message,Toast.LENGTH_SHORT).show(); }
    interface Choice { void pick(int index); }
    void choose(String title,String[] names,Choice action) {
        choose(title,names,-1,action);
    }
    void choose(String title,String[] names,int selected,Choice action) {
        Object owner=MediaServiceManager.instance().getSelectedAccount();
        boolean scoped=prefs.prefs.isMultiProfilesEnabled();
        boolean settings=ui.presenter.isSettingsSection();
        new YourTubeDialog.Builder(host).setTitle(title).setSelectedIndex(selected).setItems(names,(d,i)->{
            if (host.surface!=ui || owner!=MediaServiceManager.instance().getSelectedAccount() || scoped!=prefs.prefs.isMultiProfilesEnabled() ||
                    settings && (!ui.authorisedSettings() || !ui.presenter.isSettingsSection())) {
                toast("Session changed. Reopen this menu.");
                return;
            }
            action.pick(i);
        }).show();
    }
    private String title(Video video) {
        if (video==null) return "Loading video details…";
        String label=video.getTitleFull();
        if (label==null || label.trim().isEmpty()) label=video.title;
        return label==null || label.trim().isEmpty()?"Loading video details…":label;
    }
    String name(String id) {
        switch(id) {
            case "Next":return "Play next";
            case "Last":return "Add to queue";
            case "Save":return "Save to playlist";
            case "Later":return "Watch Later  ›";
            case "Channel":return "Filter channel uploads";
            case "Sponsor":return "SponsorBlock for this channel  ›";
            case "Original":return "Reveal original · DeArrow";
            case "Queue":return "Manage queue  ›";
            default:return "More video options  ›";
        }
    }
    boolean phone() { return receiver!=null && receiver.ownsCastQueue(); }
    void compare(Video selected) {
        DeArrowData da=DeArrowData.instance(host);
        if (selected==null) {
            for (Video v:ui.source.values()) {
                if (v.deArrowTitle!=null || v.altCardImageUrl!=null) {selected=v;break;}
            }
        }
        if (selected==null) {toast("No replacements loaded. Open Home and hold OK on a video.");return;}
        Video v=selected;
        android.widget.LinearLayout pair=ui.line(false);
        for (int i=0;i<2;i++) {
            android.widget.LinearLayout col=ui.line(true);
            col.setPadding(ui.px(6),0,ui.px(6),0);
            col.addView(ui.label(i==0?"Original":"YourTube",19,YourTubeSurface.WHITE,true));
            android.widget.ImageView photo=ui.image(8);
            ui.artwork(photo,v,i==0);
            col.addView(photo,-1,ui.px(145));
            android.widget.TextView title=ui.label(i==0 || !da.isDeArrowEnabled() || !da.isReplaceTitlesEnabled()?v.title:v.getTitle(),17,YourTubeSurface.WHITE,true);
            title.setSingleLine(false);
            col.addView(title);
            pair.addView(col,new android.widget.LinearLayout.LayoutParams(0,-2,1));
        }
        new YourTubeDialog.Builder(host).setTitle("DeArrow comparison").setView(pair).setPositiveButton("Close",null).show();
    }

    void menu(Video video) {
        if (GeneralData.instance(host).isChildModeEnabled()) {ui.presenter.onVideoItemLongClicked(video);return;}
        List<String> actions=new ArrayList<>(Arrays.asList(prefs.menu.split(",")));
        if (!ui.authorisedSettings()) actions.remove("Sponsor");
        if (phone()) { actions.remove("Next"); actions.remove("Last"); }
        if (actions.isEmpty()) {ui.presenter.onVideoItemLongClicked(video);return;}
        String[] ids=actions.toArray(new String[0]);
        String[] labels=new String[ids.length];
        for(int i=0;i<ids.length;i++) labels[i]=name(ids[i]);
        choose(title(video),labels,i->{
            if (GeneralData.instance(host).isChildModeEnabled()) return;
            switch(ids[i]) {
                case "Original":compare(video);break;
                case "Sponsor":
                    if (ui.authorisedSettings()) com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorPanel.forChannel(host,video);
                    break;
                case "Next": case "Last":
                    if (phone()) { toast("Use your phone to edit the cast queue"); return; }
                    if (list.schedule(video,"Next".equals(ids[i]))) {
                        sync();
                        toast("Next".equals(ids[i])?"Moved to the front of Up next":"Moved to the end of Up next");
                    } else toast("Already playing");
                    break;
                case "Save":PlaylistSave.open(host,video,false);break;
                case "Later":choose("Watch Later",new String[]{"Save video","Remove saved video"},x->later(video,x==0,true));break;
                case "Channel":ui.editHomeChannel(video);break;
                case "Queue":queue();break;
                default:ui.presenter.onVideoItemLongClicked(video);
            }
        });
    }
    void later(Video video,boolean add,boolean offerUndo) {
        MediaServiceManager service=MediaServiceManager.instance();
        Object account=service.getSelectedAccount();
        service.changeWatchLater(video,add,()->host.runOnUiThread(()->{
            if (host.isFinishing() || host.isDestroyed()) return;
            if (!offerUndo) {toast("Undone");return;}
            new YourTubeDialog.Builder(host).setTitle(add?"Saved to Watch Later":"Removed from Watch Later")
                .setMessage(title(video)).setPositiveButton("Done",null).setNeutralButton("Undo",(d,i)->{
                    if (account==service.getSelectedAccount()) later(video,!add,false);
                    else toast("Profile changed");
                }).show();
        }),()->host.runOnUiThread(()->toast("Could not confirm a change to Watch Later")));
    }
    void sync() {
        SuggestionsController controller=player.getController(SuggestionsController.class);
        if (controller!=null && player.getPlayer()!=null && player.isEngineInitialized())
            controller.refreshPlaybackQueue();
    }
    void queue() {
        long revision=list.revision();
        List<Video> after=list.getAllAfterCurrent();
        if (after==null || after.isEmpty()) {toast("Nothing queued after this video");return;}
        List<Video> snapshot=new ArrayList<>(after);
        boolean remote=phone();
        String[] titles=new String[snapshot.size()+(remote?0:1)];
        for(int i=0;i<snapshot.size();i++) titles[i]=(i+1)+"   "+title(snapshot.get(i));
        if (!remote) titles[snapshot.size()]="Clear upcoming videos…";
        if (remote) {
            new YourTubeDialog.Builder(host).setTitle("Phone queue · Read only")
                    .setMessage("Edit the queue on your phone.\n\n"+android.text.TextUtils.join("\n",titles))
                    .setNegativeButton("Close",null).show();
            return;
        }
        choose("Up next",titles,i->{
            if (remote || phone()) { toast("Change the order in YouTube on your phone");return; }
            if (revision!=list.revision()) {toast("Queue changed. Check it again.");queue();return;}
            if (i==snapshot.size()) {
                new YourTubeDialog.Builder(host).setMessage("Clear upcoming videos? Playback will continue.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,x)->{
                        if (!phone() && revision==list.revision() && snapshot.equals(list.getAllAfterCurrent())) {
                            if (list.getCurrent()==null) list.clear(); else list.removeAllAfterCurrent();
                            sync();
                        } else toast("Queue changed. Check it again.");
                    }).show();
                return;
            }
            Video selected=snapshot.get(i);
            choose(title(selected),new String[]{"Move up","Move down","Remove","Move to top","Move to bottom"},x->{
                if (revision!=list.revision()) {toast("Queue changed");queue();return;}
                int delta=new int[]{-1,1,0,-i,snapshot.size()-1-i}[x];
                if (phone() || (delta==0 && x!=2) || !list.editUpcoming(selected,delta)) toast("Cannot move this item");
                else {
                    sync();
                    if (x==2) {
                        Video playing=list.getCurrent();
                        long afterRemoval=list.revision();
                        new YourTubeDialog.Builder(host).setTitle("Removed from queue").setMessage(title(selected))
                            .setPositiveButton("Done",null).setNeutralButton("Undo",(dialog,button)->{
                                if (!phone() && afterRemoval==list.revision() && list.restoreUpcoming(playing,selected,i)) sync();
                                else toast("Queue changed");
                            }).show();
                        return;
                    }
                }
                queue();
            });
        });
    }
    void customise(Runnable done) {
        ArrayList<String> order=new ArrayList<>(Arrays.asList(prefs.menu.split(",")));
        int visible=order.size();
        for(String id:FeedOptions.DEFAULT_MENU.split(",")) if (!order.contains(id)) order.add(id);
        String[] labels=new String[order.size()+1];
        for(int i=0;i<order.size();i++) labels[i]=(i<visible?(i+1)+"   ":"Hidden   ")+name(order.get(i));
        labels[order.size()]="Restore menu defaults";
        choose("Hold OK menu",labels,i->{
            if (i==order.size()) {prefs.menu=FeedOptions.DEFAULT_MENU;done.run();return;}
            String id=order.get(i);
            choose(name(id),i<visible?new String[]{"Move up","Move down","Hide"}:new String[]{"Show"},x->{
                List<String> active=new ArrayList<>(order.subList(0,visible));
                if (i>=visible) active.add(id);
                else if (x==2) {
                    if (visible==1) {toast("Keep at least one action");return;}
                    active.remove(i);
                } else Collections.swap(active,i,Math.max(0,Math.min(visible-1,i+(x==0?-1:1))));
                prefs.menu=android.text.TextUtils.join(",",active);
                done.run();
                customise(done);
            });
        });
    }
    void diagnostics() {
        if (receiver==null) {toast("Receiver is unavailable");return;}
        new YourTubeDialog.Builder(host).setTitle("Casting status")
            .setMessage(receiver.diagnostics()+"\n\nRefresh reloads the phone queue. Reconnect restarts the TV listener and keeps pairing.")
            .setPositiveButton("Close",null)
            .setNeutralButton("Refresh queue",(d,i)->{
                if (phone()) receiver.refreshCastQueue(); else toast("No active cast");
            }).setNegativeButton("Reconnect",(d,i)->{
                if (!RemoteControlData.instance(host).isRemoteListeningEnabled()) {toast("Enable remote control first");return;}
                receiver.reconnectReceiver();
                toast("Restarting TV listener");
            }).show();
    }
    void speed(Runnable done) {
        PlayerData data=PlayerData.instance(host);
        String[] labels=new String[12];
        int selected=-1;
        for (int i=0;i<labels.length;i++) {
            float rate=(i+1)/4f;
            labels[i]=(i%4==3?Integer.toString((i+1)/4):Float.toString(rate))+"×";
            if (rate==data.getSpeed()) selected=i;
        }
        choose("Playback speed",labels,selected,i->{
            float rate=(i+1)/4f;
            data.setSpeed(rate);
            if (player.isEngineInitialized() && player.getPlayer()!=null) player.getPlayer().setSpeed(rate);
            done.run();
        });
    }
}
