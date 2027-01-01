package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import android.widget.EditText;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.prefs.*;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsIcons;
import com.liskovsoft.youtubeapi.block.SponsorBlockService;
import java.util.*;
import static com.liskovsoft.smartyoutubetv2.common.prefs.SponsorServiceOptions.*;

/** Separates device-wide server choice from profile-specific settings. */
public final class ServiceSettings {
    private final Activity host;
    private final Runnable changed;
    private final SponsorContributions store;
    private ServiceSettings(Activity host,Runnable changed){
        this.host=host;this.changed=changed;store=new SponsorContributions(host);
    }
    public static void open(Activity host,Runnable changed){new ServiceSettings(host,changed).menu();}
    private boolean active(){
        return !host.isFinishing()&&!host.isDestroyed()&&store.sameProfile()&&!GeneralData.instance(host).isChildModeEnabled();
    }
    private void toast(String text){Toast.makeText(host,text,Toast.LENGTH_LONG).show();}
    private YourTubeDialog.Builder dialog(String title){
        return new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle(title).setNegativeButton("Close",null);
    }
    private void menu(){
        if(!active())return;
        boolean counts=tracking(host),keep=remember(host);
        String service=beta(host)?"Test server":custom(host)?"Custom · read only":
            SponsorBlockService.ALT.equals(base(host))?"Alternative":"Official";
        dialog("Service and drafts").setMessage("Server selection applies to all profiles on this device. "+
            "Skip reporting sends the video ID and segment ID to SponsorBlock for full skips on the official service only.")
            .setItems(new String[]{"Server   ·   "+service,"Report skip counts   ·   "+(counts?"On":"Off"),
                "Remember downvotes   ·   "+(keep?"On":"Off"),"Unsubmitted drafts"},(d,i)->{
                    if(!active())return;
                    switch(i){
                        case 0:servers();return;
                        case 1:track(host,!counts);break;
                        case 2:remember(host,!keep);changed.run();break;
                        default:drafts();return;
                    }
                    menu();
                }).show();
    }
    private void select(String server){
        if(!active())return;
        if(SponsorContributions.busy()){toast("Wait for the current submission to finish.");return;}
        SponsorBlockService.select(host,server);
        changed.run();open(host,changed);
    }
    private void servers(){
        dialog("SponsorBlock server").setMessage(base(host)+"\nThe test server keeps votes, drafts and contributor IDs separate. "+
            "Custom servers receive video lookups only. Changing server affects every profile.")
            .setItems(new String[]{"Official","Alternative","Test server","Custom HTTPS server"},(d,i)->{
                if(!active())return;
                if(i<3){select(new String[]{SponsorBlockService.MAIN,SponsorBlockService.ALT,SponsorBlockService.BETA}[i]);return;}
                EditText field=new EditText(host);
                field.setSingleLine(true);field.setHint("https://example.org");
                field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
                if(custom(host))field.setText(base(host));
                dialog("Read-only server").setMessage("Enter a trusted HTTPS origin. No path, credentials or query.")
                    .setView(field).setPositiveButton("Save",(prompt,j)->{
                        String server=SponsorBlockService.origin(field.getText().toString());
                        if(server==null){toast("Enter an HTTPS origin only.");return;}
                        select(server);
                    }).show();
            }).show();
    }
    private void drafts(){
        if(!active())return;
        List<String> ids=store.drafts();
        if(ids.isEmpty()){toast("No saved drafts for this profile");return;}
        dialog(beta(host)?"Test drafts":"Unsubmitted drafts")
            .setMessage("Select a video ID to review. Open that video in the SponsorBlock editor to resume.")
            .setItems(ids.toArray(new String[0]),(d,i)->{if(active())review(ids.get(i));}).show();
    }
    private void review(String id){
        SponsorContributions local=new SponsorContributions(host,id);
        StringBuilder text=new StringBuilder();
        try{
            StudioDrafts drafts=local.load();
            if(drafts.uncertain)text.append("Delivery unconfirmed. Check SponsorBlock before resubmitting.\n");
            for(SponsorDraft item:drafts.items)text.append(SponsorDraft.label(item.category)).append(" · ")
                .append(SponsorDraft.segmentTime(item.action,item.from(),item.to())).append('\n');
        }catch(Exception invalid){text.append("Unable to read this draft.");}
        dialog(id).setMessage(text.toString()).setPositiveButton("Discard…",(d,i)->{
            if(!active())return;
            dialog("Discard drafts for this video?").setMessage("This permanently removes all local edits for "+id+".")
                .setPositiveButton("Discard",(confirm,j)->{
                    if(active()){toast(local.discard()?"Drafts discarded":"Could not discard drafts");drafts();}
                }).show();
        }).show();
    }
}
