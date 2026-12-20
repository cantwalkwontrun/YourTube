package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.json.*;
import java.io.*;
import java.util.Objects;

final class PhoneFiles {
    private final Activity host;
    private final FeedOptions options;
    private final Runnable refresh;
    PhoneFiles(Activity a,FeedOptions o,Runnable r){host=a;options=o;refresh=r;}
    private void note(String text){
        if(!host.isFinishing() && !host.isDestroyed())new YourTubeDialog.Builder(host).setTitle("YourTube preferences")
            .setMessage(text).setNegativeButton("Close",null).show();
    }
    void choose(int mode){
        options.read();
        boolean save=mode==0 || mode==3;
        String scope=options.prefs.activeScope();
        String before=options.prefs.getProfileData(FeedOptions.KEY);
        JSONObject snapshot=options.snapshot();
        Intent intent=new Intent(save?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
        if(save)intent.putExtra(Intent.EXTRA_TITLE,mode==0?"YourTube-channels.json":"YourTube-home.json");
        ((MotherActivity)host).addOnResult((code,result,data)->{
            if(code!=814 || result!=Activity.RESULT_OK || data==null || data.getData()==null)return;
            Uri uri=data.getData();
            if(!"content".equals(uri.getScheme()))return;
            new Thread(()->{
                try {
                    if(save){
                        JSONObject record=mode==0?SuiteFiles.encode(snapshot.getJSONObject("channels")):
                            new JSONObject().put("format","yourtube-home-v1").put("filters",FilterExchange.select(snapshot));
                        byte[] bytes=record.toString(2).getBytes("UTF-8");
                        if(bytes.length>262144)throw new IOException();
                        try(OutputStream out=host.getContentResolver().openOutputStream(uri,"wt")){out.write(bytes);}
                        String msg=mode==0?"Exported "+record.getJSONArray("channelFilters").length()+" compatible channel rules.":"Saved Home filters and channel rules.";
                        host.runOnUiThread(()->note(msg));return;
                    }
                    ByteArrayOutputStream buf=new ByteArrayOutputStream();
                    try(InputStream stream=host.getContentResolver().openInputStream(uri)){
                        byte[] block=new byte[4096];int n;
                        while((n=stream.read(block))!=-1){if(buf.size()+n>262144)throw new IOException();buf.write(block,0,n);}
                    }
                    JSONObject record=new JSONObject(buf.toString("UTF-8"));
                    JSONObject prior=FilterExchange.select(snapshot), next=new JSONObject(prior.toString());
                    if(mode==4){
                        if(!"yourtube-home-v1".equals(record.getString("format")))throw new IOException();
                        next=FilterExchange.select(record.getJSONObject("filters"));
                    } else next.put("channels",SuiteFiles.decode(record,mode==1?prior.getJSONObject("channels"):new JSONObject()));
                    JSONObject patch=FilterExchange.diff(prior,next);
                    JSONObject test=new JSONObject(snapshot.toString());
                    FilterExchange.apply(test,patch);SettingsSchema.normalise(test);
                    int count=next.getJSONObject("channels").length();
                    host.runOnUiThread(()->{
                        if(host.isFinishing() || host.isDestroyed())return;
                        new YourTubeDialog.Builder(host).setTitle(mode==1?"Merge channel rules?":mode==2?"Replace channel rules?":"Restore Home filters?")
                          .setMessage("This profile will have "+count+" channel rules. If Nearby link is enabled these changes will also sync.")
                          .setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,i)->{
                              if(!scope.equals(options.prefs.activeScope()) || !Objects.equals(before,options.prefs.getProfileData(FeedOptions.KEY))){
                                  note("Your profile or preferences changed. Please import again.");return;
                              }
                              try{FilterExchange.merge(host,patch);refresh.run();note("Preferences updated.");}
                              catch(JSONException e){note("Couldn’t apply preferences.");}
                          }).show();
                    });
                } catch(Exception e){host.runOnUiThread(()->note("Check the JSON format and file permissions. The size limit is 256 KB."));}
            },"YourTube file").start();
        });
        try{host.startActivityForResult(intent,814);}catch(android.content.ActivityNotFoundException e){note("No Android file picker available.");}
    }
}