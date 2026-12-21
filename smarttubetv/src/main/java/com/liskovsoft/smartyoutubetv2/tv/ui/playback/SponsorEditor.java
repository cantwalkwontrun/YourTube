package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.widget.Toast;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.ArrayList;
import java.util.List;

/** Explicit manual authoring for the current video. No public action on playback, preview or dismissal. */
final class SponsorEditor {
    private final PlaybackActivity host;
    private final PlaybackFragment player;
    private final SponsorBlockController controller;
    private final SponsorContributions store;
    private final String video;
    private final long duration;
    private SponsorEditor(PlaybackActivity host,PlaybackFragment player,SponsorBlockController controller) {
        this.host=host;
        this.player=player;
        this.controller=controller;
        video=player.getVideo().videoId;
        duration=player.getDurationMs();
        store=new SponsorContributions(host,video);
    }

    private static boolean available(PlaybackActivity host,PlaybackFragment player) {
        if (host.isFinishing() || host.isDestroyed()) return false;
        Video v=player.getVideo();
        String message=null;
        if (GeneralData.instance(host).isChildModeEnabled()) message="Contributions are disabled in Child mode.";
        else if (GeneralData.instance(host).getSettingsPassword()!=null) message="Contributions are disabled when Settings is locked.";
        else if (com.liskovsoft.smartyoutubetv2.common.prefs.SponsorServiceOptions.custom(host)) message="Custom servers are read-only.";
        else if (SponsorContributions.busy()) message="A contribution is already in progress.";
        else if (!player.isEngineInitialized() || v==null || v.videoId==null ||
                !v.videoId.matches("[A-Za-z0-9_-]{11}") || v.isLive || v.isUpcoming || player.getDurationMs()<=0)
            message="Open a loaded, recorded YouTube video first.";
        if (message==null) {
            if(com.liskovsoft.smartyoutubetv2.common.prefs.SponsorServiceOptions.beta(host))
                Toast.makeText(host,"Test server only · No live submissions or votes",Toast.LENGTH_LONG).show();
            return true;
        }
        Toast.makeText(host,message,Toast.LENGTH_LONG).show();
        return false;
    }

    static void show(PlaybackActivity host,PlaybackFragment player,SponsorBlockController controller) {
        if (!available(host,player) || controller==null) return;
        if (host.studio==null && player.editorPlayer()!=null) new SegmentStudio(host,player,controller).open();
    }

    static void vote(PlaybackActivity host,PlaybackFragment player,SponsorBlockController controller,SponsorSegment item) {
        if (!available(host,player)) return;
        if (item==null || item.getUuid()==null || item.getUuid().isEmpty()) {
            Toast.makeText(host,"This segment has no public identifier.",Toast.LENGTH_SHORT).show();
            return;
        }
        SponsorEditor editor=new SponsorEditor(host,player,controller);
        if (editor.currentSegment(item)) editor.voteMenu(item);
    }

    private boolean valid() {
        if (!available(host,player)) return false;
        if (store.sameProfile() && video.equals(player.getVideo().videoId)
                && Math.abs(duration-player.getDurationMs())<=1000) return true;
        toast("Profile or video changed. Reopen SponsorBlock.");
        return false;
    }

    private void toast(String message) {Toast.makeText(host,message,Toast.LENGTH_LONG).show();}
    private void confirm(String title,String message,String button,Runnable action) {
        if (!valid()) return;
        new YourTubeDialog.Builder(host).setTitle(title).setMessage(message)
                .setNegativeButton("Cancel",null)
                .setPositiveButton(button,(d,i)->{if(valid()) action.run();}).show();
    }

    private boolean currentSegment(SponsorSegment item) {
        if (controller!=null && controller.getSegments().contains(item)) return true;
        toast("Segments changed. Reopen SponsorBlock.");
        return false;
    }

    private void voteMenu(SponsorSegment item) {
        boolean correctable="skip".equals(item.getAction()) || "mute".equals(item.getAction());
        String[] votes=correctable?new String[]{"Upvote","Downvote / withdraw my own","Undo vote","Suggest a different category"}
                :new String[]{"Upvote","Downvote / withdraw my own","Undo vote"};
        new YourTubeDialog.Builder(host).setTitle("SponsorBlock   ·   Vote")
                .setMessage(SponsorDraft.label(item.getCategory())+"   ·   "+
                        SponsorDraft.segmentTime(item.getAction(),item.getStartMs(),item.getEndMs())+"\n")
                .setItems(votes,(d,i)->{
                    if (!valid()) return;
                    if (i<3) voteConfirm(item,votes[i],new int[]{1,0,20}[i],null);
                    else {
                        List<String> categories=new ArrayList<>(), labels=new ArrayList<>();
                        for (String c:SponsorDraft.CATEGORIES) {
                            if (!c.equals(item.getCategory()) && SponsorDraft.compatible(c,item.getAction())) {
                                categories.add(c);
                                labels.add(SponsorDraft.label(c));
                            }
                        }
                        if (categories.isEmpty()) {toast("No other category supports this action.");return;}
                        new YourTubeDialog.Builder(host).setTitle("Suggest a category")
                                .setItems(labels.toArray(new String[0]),(dialog,j)->
                                        voteConfirm(item,"Change to "+labels.get(j),0,categories.get(j)))
                                .setNegativeButton("Cancel",null).show();
                    }
                }).setNegativeButton("Cancel",null).show();
    }

    private void voteConfirm(SponsorSegment item,String action,int type,String category) {
        if (!valid()) return;
        String summary=action+"   ·   "+SponsorDraft.label(item.getCategory())+"\n"+
                player.getVideo().getTitle()+"\n"+
                        SponsorDraft.segmentTime(item.getAction(),item.getStartMs(),item.getEndMs());
        if (type==0) summary+="\nWith the same contributor ID, a downvote can withdraw your own segment. For another contributor’s segment this sends a public downvote. Locked segments may be protected.";
        confirm("Send vote to SponsorBlock?",summary+"\n\nSponsorBlock receives your private contributor ID and video ID.","Send vote",
                ()->{if (currentSegment(item)) store.vote(item.getUuid(),type,category,this::completed);});
    }

    private void completed(boolean success,String message) {
        host.runOnUiThread(()->{
            if (host.isDestroyed() || host.isFinishing() || !store.sameProfile()) return;
            toast(message);
            if (success && controller!=null && player.isEngineInitialized() && player.getVideo()!=null &&
                    video.equals(player.getVideo().videoId)) controller.refresh();
        });
    }
}
