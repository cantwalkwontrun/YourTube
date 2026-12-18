package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.util.TypedValue;
import java.util.Arrays;
import android.widget.Toast;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.ArrayList;
import java.util.List;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;

/** Explicit manual authoring for the current video. No public action on playback, preview or dismissal. */
final class SponsorEditor {
    private final PlaybackActivity host;
    private final PlaybackFragment player;
    private final SponsorBlockController controller;
    private final SponsorContributions store;
    private final String video;
    private final long duration;
    private SponsorDraft draft;
    private int menuFocus;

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
        else if (SponsorContributions.busy()) message="A contribution is already in progress.";
        else if (!player.isEngineInitialized() || v==null || v.videoId==null ||
                !v.videoId.matches("[A-Za-z0-9_-]{11}") || v.isLive || v.isUpcoming || player.getDurationMs()<=0)
            message="Open a loaded, recorded YouTube video first.";
        if (message==null) return true;
        Toast.makeText(host,message,Toast.LENGTH_LONG).show();
        return false;
    }

    static void show(PlaybackActivity host,PlaybackFragment player,SponsorBlockController controller) {
        if (!available(host,player) || controller==null) return;
        SponsorEditor editor=new SponsorEditor(host,player,controller);
        try {
            editor.draft=editor.store.load();
        } catch (Exception unreadable) {
            editor.confirm("Cannot open this local draft","Discard this video's draft and start again?",
                    "Discard",()->{
                        if (!editor.discard()) return;
                        editor.draft=new SponsorDraft();
                        editor.menu();
                    });
            return;
        }
        editor.menu();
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

    private boolean discard() {
        if (store.discard()) return true;
        toast("Could not remove the local draft.");
        return false;
    }

    private boolean save() {
        if (!valid()) return false;
        if (store.save(draft)) return true;
        toast("Draft could not be saved. Check free space.");
        return false;
    }

    private void saveAndOpen() {if (save()) menu();}

    private static void add(List<String> labels,List<Runnable> actions,String name,Runnable action) {
        labels.add(name);
        actions.add(action);
    }

    private void menu() {
        if (!valid()) return;
        List<String> labels=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        long here=Math.max(0,Math.min(duration,player.getPositionMs()));
        String position=SponsorDraft.time(here);
        if (!draft.full()) {
            add(labels,actions,(draft.point()?"Set highlight at ":"Mark start at ")+position,()->{
                draft.start=here;
                if (!draft.point() && draft.end<=here) draft.end=-1;
                if (draft.point() || draft.end>=0) saveAndOpen();
                else if (save()) toast("Start saved. Reopen the editor at the end of the segment.");
            });
            if (!draft.point()) add(labels,actions,"Mark end at "+position,()->{
                if (here<=draft.start || draft.start<0) {
                    toast("Set a start earlier than this end.");
                    menu();
                    return;
                }
                draft.end=here;
                saveAndOpen();
            });
        }
        add(labels,actions,"Category   ·   "+SponsorDraft.label(draft.category),this::chooseCategory);
        add(labels,actions,"Action   ·   "+SponsorDraft.actionLabel(draft.action),this::chooseAction);
        if (!draft.full()) {
            add(labels,actions,"Adjust start   ·   "+SponsorDraft.time(draft.start),()->adjust(true,here));
            if (!draft.point()) add(labels,actions,"Adjust end   ·   "+SponsorDraft.time(draft.end),()->adjust(false,here));
        }
        if ("chapter".equals(draft.category)) add(labels,actions,"Chapter title   ·   "+
                (draft.description.isEmpty()?"Enter a title":draft.description),this::chapter);
        if (!draft.full()) {
            add(labels,actions,"Preview start",()->preview(true));
            if (!draft.point()) add(labels,actions,"Preview end",()->preview(false));
        }
        add(labels,actions,"Review for public submission…",this::review);
        add(labels,actions,"Submission guidelines",this::guidelines);
        add(labels,actions,"Discard this draft…",()->confirm("Discard local draft?",draft.range(),
                "Discard",()->{if (discard()) toast("Draft discarded");}));
        new YourTubeDialog.Builder(host).setTitle("SponsorBlock   ·   Local draft")
                .setMessage(draft.range()+"\nTimes use the position when this menu opens. Changes save on this TV.\n")
                .setInitialFocus(menuFocus)
                .setItems(labels.toArray(new String[0]),(d,i)->{if (valid()) {menuFocus=i;actions.get(i).run();}})
                .setNegativeButton("Back to video",null).show();
    }

    private void chooseCategory() {
        new YourTubeDialog.Builder(host).setTitle("Choose the segment category")
                .setSelectedIndex(Arrays.asList(SponsorDraft.CATEGORIES).indexOf(draft.category))
                .setItems(SponsorDraft.LABELS,(d,i)->{
                    draft.category=SponsorDraft.CATEGORIES[i];
                    if (!SponsorDraft.compatible(draft.category,draft.action))
                        draft.action=SponsorDraft.actions(draft.category)[0];
                    if (!"chapter".equals(draft.category)) draft.description="";
                    saveAndOpen();
                }).setBackAction(this::menu).setNegativeButton("Back",(d,i)->menu()).show();
    }

    private void chooseAction() {
        String[] actions=SponsorDraft.actions(draft.category);
        String[] labels=new String[actions.length];
        for (int i=0;i<actions.length;i++) labels[i]=SponsorDraft.actionLabel(actions[i]);
        new YourTubeDialog.Builder(host).setTitle(SponsorDraft.label(draft.category))
                .setMessage("Whole video labels describe the video and do not skip playback.\n")
                .setSelectedIndex(Arrays.asList(actions).indexOf(draft.action))
                .setItems(labels,(d,i)->{draft.action=actions[i];saveAndOpen();})
                .setBackAction(this::menu).setNegativeButton("Back",(d,i)->menu()).show();
    }

    private void adjust(boolean start,long here) {
        if (!valid()) return;
        long saved=start?draft.start:draft.end;
        long initial=saved>=0?saved:here;
        EditText input=new EditText(host);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(17)});
        input.setText(SponsorDraft.time(initial));
        input.selectAll();
        LinearLayout fields=new LinearLayout(host);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.addView(input,-1,-2);
        float unit=host.getResources().getDisplayMetrics().widthPixels/1280f;
        for (int direction:new int[]{-1,1}) {
            LinearLayout row=new LinearLayout(host);
            fields.addView(row,-1,-2);
            for (int amount:new int[]{1000,100,10,1}) {
                Button nudge=new Button(host);
                nudge.setText((direction<0?"−":"+")+(amount==1000?"1 s":amount+" ms"));
                nudge.setAllCaps(false);
                nudge.setContentDescription((direction<0?"Earlier by ":"Later by ")+amount+" milliseconds");
                nudge.setGravity(Gravity.CENTER);
                nudge.setTextSize(TypedValue.COMPLEX_UNIT_PX,18*unit);
                nudge.setPadding(0,0,0,0);
                nudge.setFocusable(true);
                com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.responsive(nudge,false);
                nudge.setBackgroundTintList(null);
                nudge.setOnFocusChangeListener((v,focus)->{
                    GradientDrawable bg=new GradientDrawable();
                    bg.setColor(focus?Color.WHITE:0xff292c34);
                    bg.setCornerRadius(10*unit);
                    nudge.setTextColor(focus?Color.BLACK:Color.WHITE);
                    nudge.setBackground(bg);
                });
                nudge.getOnFocusChangeListener().onFocusChange(nudge,false);
                nudge.setOnClickListener(v->{
                    long ms=SponsorDraft.parse(input.getText().toString());
                    if (ms<0 || ms>duration) {toast("Enter a time within the video.");return;}
                    long result=Math.max(0,Math.min(duration,ms+direction*amount));
                    input.setText(SponsorDraft.time(result));
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,Math.round(54*unit),1);
                int gap=Math.round(4*unit);
                lp.setMargins(gap,gap,gap,gap);
                row.addView(nudge,lp);
            }
        }
        YourTubeDialog dialog=new YourTubeDialog.Builder(host).setTitle(start?"Fine-tune start":"Fine-tune end")
                .setMessage("Type H:MM:SS.mmm or seconds, or adjust using the buttons. Apply saves this boundary.\n")
                .setView(fields)
                .setBackAction(this::menu).setNegativeButton("Back",(d,i)->menu())
                .setPositiveButton("Apply",(d,i)->{
                    long ms=SponsorDraft.parse(input.getText().toString());
                    if (ms<0 || ms>duration) {toast("Enter a time within the video.");adjust(start,here);return;}
                    if (start) draft.start=ms; else draft.end=ms;
                    saveAndOpen();
                }).create();
        dialog.show();
        ((LinearLayout)fields.getChildAt(1)).getChildAt(1).requestFocus();
    }

    private void chapter() {
        EditText input=new EditText(host);
        input.setSingleLine();
        input.setHint("Short, neutral chapter title");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        input.setText(draft.description);
        new YourTubeDialog.Builder(host).setTitle("Chapter title")
                .setMessage("Use the language of the video. Chapter submissions may require permission.")
                .setView(input).setBackAction(this::menu).setNegativeButton("Back",(d,i)->menu())
                .setPositiveButton("Apply",(d,i)->{draft.description=input.getText().toString().trim();saveAndOpen();}).show();
        input.requestFocus();
    }

    private void preview(boolean start) {
        long boundary=start?draft.from():draft.to();
        if (boundary<0 || boundary>duration) {toast("Set a valid time first.");menu();return;}
        controller.preview(Math.max(0,boundary-3000),Math.min(duration,boundary+3000));
        player.setPlayWhenReady(true);
        toast("Previewing "+SponsorDraft.time(boundary)+"   ·   Draft kept");
    }

    private void guidelines() {
        new YourTubeDialog.Builder(host).setTitle("Before contributing")
                .setMessage("Watch the segment and check both boundaries. Exclude unrelated speech, music and transitions. Use mute only for overlapping audio. Check existing segments before submitting. Never include private details.\n\nRead the full category rules at wiki.sponsor.ajay.app/w/Guidelines")
                .setPositiveButton("Back",(d,i)->menu()).show();
    }

    private String publicNotice() {
        return "\n\nSponsorBlock receives the video ID and your private contributor ID. Contributions are public under a pseudonymous identifier. Only send after checking the guidelines.";
    }

    private boolean duplicate(List<SponsorSegment> records) {
        for (SponsorSegment existing:records) {
            if (existing==null) continue;
            if (draft.matches(existing.getCategory(),existing.getAction(),existing.getStartMs(),existing.getEndMs())) {
                toast("This segment already exists. Vote on it instead.");
                menu();
                return true;
            }
        }
        return false;
    }

    private void review() {
        String error=draft.error(duration);
        if (error!=null) {toast(error);menu();return;}
        if (duplicate(controller.getSegments()) || !save()) return;
        YourTubeDialog checking=new YourTubeDialog.Builder(host)
                .setTitle("Checking SponsorBlock")
                .setMessage("Looking for existing segments in this category…")
                .setNegativeButton("Cancel",null).show();
        Disposable request=controller.submissionSegments(video,draft.category)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(records->reviewResult(checking,records), failure->reviewResult(checking,null));
        checking.setOnDismissListener(dialog->request.dispose());
    }

    private void reviewResult(YourTubeDialog checking,List<SponsorSegment> records) {
        if (!checking.isShowing()) return;
        checking.dismiss();
        if (!valid() || (records!=null && duplicate(records))) return;
        String summary=player.getVideo().getTitle()+"\n"+SponsorDraft.label(draft.category)+"   ·   "+
                SponsorDraft.actionLabel(draft.action)+"\n"+draft.range();
        if ("chapter".equals(draft.action)) summary+="\n"+draft.description;
        if (draft.full()) summary+="\nAn existing whole-video label may receive your upvote.";
        if (records==null) summary="Could not check for duplicates. Cancel to retry with your saved draft.\n\n"+summary;
        confirm("Submit publicly to SponsorBlock?",summary+publicNotice(),records==null?"Submit anyway":"Submit",
                ()->{if (!duplicate(controller.getSegments())) store.publish(draft,duration,this::completed);});
    }

    private boolean currentSegment(SponsorSegment item) {
        if (controller!=null && controller.getSegments().contains(item)) return true;
        toast("Segments changed. Reopen SponsorBlock.");
        return false;
    }

    private void voteMenu(SponsorSegment item) {
        boolean correctable="skip".equals(item.getAction()) || "mute".equals(item.getAction());
        String[] votes=correctable?new String[]{"Upvote","Downvote","Undo vote","Suggest a different category"}
                :new String[]{"Upvote","Downvote","Undo vote"};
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
        if (type==0) summary+="\nYour own segment may be changed or removed immediately.";
        confirm("Send vote to SponsorBlock?",summary+publicNotice(),"Send vote",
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
