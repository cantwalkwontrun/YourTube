package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import com.liskovsoft.smartyoutubetv2.tv.ui.browse.SettingsIcons;

import android.app.Activity;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.Toast;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;

/** Protects contributor identity and statistics behind profile and child-mode checks. */
public final class SponsorAccount {
    public interface Access { boolean active(); }

    public static void open(Activity host,Access access) {
        SponsorContributions store=new SponsorContributions(host);
        Access valid=()->!host.isFinishing() && !host.isDestroyed() && access.active() &&
                !GeneralData.instance(host).isChildModeEnabled() && store.sameProfile();
        if (!valid.active()) return;
        if(com.liskovsoft.smartyoutubetv2.common.prefs.SponsorServiceOptions.beta(host) ||
                com.liskovsoft.smartyoutubetv2.common.prefs.SponsorServiceOptions.custom(host)){
            Toast.makeText(host,"Switch to the official service to manage your contributor ID.",Toast.LENGTH_LONG).show();
            return;
        }
        boolean linked=store.linked();
        new YourTubeDialog.Builder(host).setItemIcon(SettingsIcons::attach).setTitle("SponsorBlock   ·   Contributor account")
            .setMessage(linked?"Private ID saved for this profile. Submissions and votes use this account.":
                    "Use your existing private ID to keep your statistics. Otherwise a new ID is created on your first contribution.")
            .setItems(new String[]{linked?"View contribution statistics":"Create a new ID",linked?"Replace private ID":"Link private ID"},(d,i)->{
                if (!valid.active()) return;
                if (i==0) {
                    if (linked) stats(host,store,valid);
                    else Toast.makeText(host,store.createIdentity()?"Contributor ID created":"Could not create ID",Toast.LENGTH_LONG).show();
                    return;
                }
                EditText input=new EditText(host);
                input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                input.setSingleLine(true);
                input.setSaveEnabled(false);
                input.setHint("Private UserID");
                YourTubeDialog prompt=new YourTubeDialog.Builder(host).setTitle("Link SponsorBlock")
                    .setMessage("Enter the private UserID from your SponsorBlock extension. A public profile ID will not work."+
                            (linked?" This replaces your saved ID. Keep a copy of your previous ID first.":""))
                    .setView(input).setNegativeButton("Cancel",null).setPositiveButton(linked?"Replace":"Save",(dialog,j)->{
                        if (!valid.active()) return;
                        boolean ok=store.link(input.getText().toString().trim());
                        input.setText("");
                        Toast.makeText(host,ok?"Private ID saved locally":"Check the ID and try again",Toast.LENGTH_LONG).show();
                    }).create();
                prompt.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                prompt.show();
                input.requestFocus();
            }).setNegativeButton("Close",null).show();
    }

    private static void stats(Activity host,SponsorContributions store,Access valid) {
        YourTubeDialog wait=new YourTubeDialog.Builder(host).setTitle("Checking statistics…").setNegativeButton("Cancel",null).show();
        new Thread(()->{
            HttpsURLConnection connection=null;
            String result="Statistics unavailable. Check your ID and connection.";
            try {
                connection=(HttpsURLConnection)new URL("https://sponsor.ajay.app/api/userInfo?publicUserID="+store.publicId()).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                try (BufferedReader reader=new BufferedReader(new InputStreamReader(connection.getInputStream(),"UTF-8"))) {
                    StringBuilder body=new StringBuilder();
                    String line;
                    while ((line=reader.readLine())!=null && body.length()<65536) body.append(line);
                    JSONObject data=new JSONObject(body.toString());
                    result=data.getInt("segmentCount")+" contributions   ·   "+Math.round(data.optDouble("minutesSaved",0))+" minutes saved";
                }
            } catch (Exception ignored) {
                // Credentials and request details must never be logged.
            } finally {if (connection!=null) connection.disconnect();}
            String text=result;
            host.runOnUiThread(()->{
                if (!wait.isShowing()) return;
                wait.dismiss();
                if (valid.active()) new YourTubeDialog.Builder(host).setTitle("SponsorBlock statistics")
                        .setMessage(text).setPositiveButton("Done",null).show();
            });
        },"Contribution statistics").start();
    }
}
