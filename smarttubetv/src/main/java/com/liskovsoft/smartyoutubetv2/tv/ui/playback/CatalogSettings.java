package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsIcons;

import android.app.Activity;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorCatalog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import java.util.*;

/** Configures SponsorBlock catalog checks and marker-only categories. */
public final class CatalogSettings {
    private CatalogSettings(){}
    public static void open(Activity host,Runnable changed){
        show(host,changed,AppPrefs.instance(host).activeScope());
    }
    private static boolean valid(Activity host,String scope){
        return !host.isFinishing() && !host.isDestroyed() && scope.equals(AppPrefs.instance(host).activeScope());
    }
    private static void show(Activity host,Runnable changed,String scope){
        if(!valid(host,scope))return;
        List<String> labels=new ArrayList<>();
        Set<String> enabled=SponsorCatalog.extraCategories(host);
        List<String> extras=new ArrayList<>(SponsorCatalog.available(host));
        labels.add("Weekly checks   ·   "+(SponsorCatalog.automatic(host)?"On":"Off"));
        labels.add("Check now");
        labels.add("Category guide");
        labels.add("Submission guidelines");
        for(String key:extras)labels.add(SponsorCatalog.label(host,key,key)+"   ·   "+(enabled.contains(key)?"Marker only":"Off"));
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("SponsorBlock compatibility")
            .setMessage(SponsorCatalog.status(host)+"\nChecks public SponsorBlock files on GitHub. New categories are off by default and can only show markers.")
            .setItems(labels.toArray(new String[0]),(d,i)->{
                if(!valid(host,scope))return;
                if(i==0)SponsorCatalog.automatic(host,!SponsorCatalog.automatic(host));
                else if(i==1){
                    boolean started=SponsorCatalog.checkNow(host.getApplicationContext(),()->{
                        if(valid(host,scope))Toast.makeText(host,SponsorCatalog.status(host),Toast.LENGTH_LONG).show();
                    });
                    Toast.makeText(host,started?"Checking SponsorBlock…":"A check is already running",Toast.LENGTH_SHORT).show();
                    return;
                }else if(i==2){
                    guide(host,()->show(host,changed,scope));return;
                }else if(i==3){
                    Utils.openLink(host,SponsorCatalog.guidelines(host));return;
                }else if(SponsorCatalog.toggle(host,extras.get(i-4)))changed.run();
                else Toast.makeText(host,"Could not save this category",Toast.LENGTH_SHORT).show();
                show(host,changed,scope);
            }).setNegativeButton("Close",null).show();
    }
    private static void guide(Activity host,Runnable back){
        List<String> keys=new ArrayList<>(SponsorCatalog.categories(host));
        String[] labels=new String[keys.size()];
        for(int i=0;i<keys.size();i++){
            String key=keys.get(i);
            labels[i]=SponsorCatalog.label(host,key,SponsorDraft.label(key));
        }
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("Category guide").setItems(labels,(d,i)->{
            String key=keys.get(i);
            Runnable previous=()->guide(host,back);
            new YourTubeDialog.Builder(host).setTitle(labels[i]).setMessage(SponsorCatalog.description(host,key))
                    .setPositiveButton("Open guidelines",(dialog,index)->Utils.openLink(host,SponsorCatalog.link(host,key)))
                    .setNegativeButton("Back",(dialog,index)->previous.run()).setBackAction(previous).show();
        }).setNegativeButton("Back",(d,i)->back.run()).setBackAction(back).show();
    }
}