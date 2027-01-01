package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Shows the upgrade message once per application version. */
final class UpdateWelcome {
    static void show(Activity host) {
        SharedPreferences prefs=host.getSharedPreferences("yourtube_updates",0);
        PackageInfo app;
        try {
            app=host.getPackageManager().getPackageInfo(host.getPackageName(),0);
        } catch (PackageManager.NameNotFoundException ignored) {return;}
        if (prefs.getInt("welcomed",-1)==app.versionCode) return;
        prefs.edit().putInt("welcomed",app.versionCode).remove("available").remove("last").apply();
        if (app.lastUpdateTime<=app.firstInstallTime || host.isDestroyed()) return;

        Dialog splash=YourTubeDialog.trackedDialog(host,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout panel=new LinearLayout(host);
        panel.setBackgroundColor(0xff0b0c10);
        panel.setGravity(Gravity.CENTER);
        panel.setOrientation(LinearLayout.VERTICAL);
        float scale=host.getResources().getDisplayMetrics().density;
        ImageView logo=new ImageView(host);
        logo.setImageResource(R.mipmap.yourtube_wordmark);
        panel.addView(logo,(int)(210*scale),(int)(60*scale));
        TextView title=new TextView(host);
        title.setText(host.getString(R.string.yt_ui_updated,app.versionName));
        title.setTextColor(0xffffffff);
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0,(int)(14*scale),0,0);
        panel.addView(title);
        splash.setContentView(panel);
        panel.setOnClickListener(v->splash.dismiss());
        boolean mobile="app.yourtube.mobile".equals(host.getPackageName());
        if(mobile)splash.setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        splash.setOnKeyListener((dialog,key,event)->{
            if(mobile && (key==android.view.KeyEvent.KEYCODE_VOLUME_UP ||
                    key==android.view.KeyEvent.KEYCODE_VOLUME_DOWN))return NearbyLink.volumeKey(event);
            dialog.dismiss();
            return true;
        });
        splash.show();
        if (YourTubeMotion.enabled(panel)) {
            panel.setAlpha(0f);
            panel.animate().alpha(1f).setDuration(220).start();
        }
        panel.postDelayed(()->{
            if (!host.isDestroyed() && splash.isShowing()) splash.dismiss();
        },2200);
    }
}
