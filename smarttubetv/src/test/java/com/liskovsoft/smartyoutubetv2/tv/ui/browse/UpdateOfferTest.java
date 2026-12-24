package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=android.app.Application.class)
public class UpdateOfferTest {
    private View find(View root,String label){
        if(root instanceof TextView && label.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                View result=find(group.getChildAt(i),label);
                if(result!=null)return result;
            }
        }
        return null;
    }
    @Test @Config(qualifiers="w360dp-h780dp-port")
    public void laterKeepsCurrentBuild(){check(false);}
    @Test @Config(qualifiers="w960dp-h540dp-land")
    public void installRequiresExplicitChoice(){check(true);}
    private void check(boolean install){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        boolean[] called={false};
        String notes="Updated playback controls."+new String(new char[1000]).replace((char)0,'x');
        Dialog d=UpdateOffer.show(host,"1.2.0","v1.3.0",notes,()->called[0]=true);
        View view=d.getWindow().getDecorView();
        assertNotNull(find(view,"v1.2.0 installed  →  v1.3.0 available"));
        assertNotNull(find(view,notes));
        assertFalse(called[0]);
        find(view,install?"Install update":"Later").performClick();
        assertEquals(install,called[0]);
        assertFalse(d.isShowing());
    }

    @Test public void unfocusedAutomaticOfferWaitsAndLaterDoesNotReopenIt() throws Exception {
        org.robolectric.android.controller.ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class).setup();
        Activity host=controller.get();
        // Robolectric focus changes do not mark the decor window visible on API 28.
        Object attached=org.robolectric.util.ReflectionHelpers.getField(host.getWindow().getDecorView(),"mAttachInfo");
        org.robolectric.util.ReflectionHelpers.setField(attached,"mWindowVisibility",View.VISIBLE);
        android.content.SharedPreferences prefs=host.getSharedPreferences("yourtube_updates",0);
        String hash=new String(new char[64]).replace((char)0,'a');
        java.io.File dir=new java.io.File(host.getCacheDir(),"signed-updates");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        java.io.File file=new java.io.File(dir,hash+".apk");
        assertTrue(file.createNewFile() || file.isFile());
        int code=com.liskovsoft.smartyoutubetv2.tv.BuildConfig.VERSION_CODE+1;
        prefs.edit().putString("readyDigest","sha256:"+hash).putInt("readyCode",code)
                .putString("readyVersion","2.0").putLong("last",System.currentTimeMillis()).apply();
        controller.windowFocusChanged(false);
        Dialog before=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        RepoUpdates.offer(host,false,file,code);
        RepoUpdates.retryOffer(host);
        assertSame(before,org.robolectric.shadows.ShadowDialog.getLatestDialog());
        controller.windowFocusChanged(true);
        RepoUpdates.retryOffer(host);
        Dialog dialog=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue("Activity has focus",host.hasWindowFocus());
        assertEquals("Decor visible",View.VISIBLE,host.getWindow().getDecorView().getWindowVisibility());
        assertEquals("2.0",RepoUpdates.ready(host));
        assertNotSame(before,dialog);
        assertTrue(dialog.isShowing());
        find(dialog.getWindow().getDecorView(),"Later").performClick();
        Dialog dismissed=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        controller.windowFocusChanged(true);
        RepoUpdates.retryOffer(host);
        assertFalse(dialog.isShowing());
        assertSame(dismissed,org.robolectric.shadows.ShadowDialog.getLatestDialog());
        assertEquals("2.0",RepoUpdates.ready(host));

        controller.windowFocusChanged(false);
        RepoUpdates.offer(host,false,file,code);
        RepoUpdates.enable(host,false);
        RepoUpdates.enable(host,true);
        controller.windowFocusChanged(true);
        RepoUpdates.retryOffer(host);
        assertSame(dismissed,org.robolectric.shadows.ShadowDialog.getLatestDialog());

        controller.windowFocusChanged(false);
        RepoUpdates.offer(host,false,file,code);
        prefs.edit().putLong("last",System.currentTimeMillis()-86400001L).apply();
        controller.windowFocusChanged(true);
        RepoUpdates.retryOffer(host);
        assertSame(dismissed,org.robolectric.shadows.ShadowDialog.getLatestDialog());
        RepoUpdates.offer(host,false,file,code);
        Dialog immediate=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotSame(dialog,immediate);
        assertTrue(immediate.isShowing());
        immediate.dismiss();
        PlaybackPresenter playback=PlaybackPresenter.instance(host);
        PlaybackView previous=playback.getPlayer();
        boolean[] wanted={true};
        PlaybackView background=(PlaybackView)java.lang.reflect.Proxy.newProxyInstance(
                PlaybackView.class.getClassLoader(),new Class<?>[]{PlaybackView.class},(proxy,method,args)->{
                    switch(method.getName()){
                        case "isEngineInitialized": case "isBuffering": return true;
                        case "getPlayWhenReady": return wanted[0];
                        case "isPlaying": return false;
                        default: return null;
                    }
                });
        try {
            playback.setView(background);
            controller.windowFocusChanged(true);
            Dialog beforeBuffer=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            RepoUpdates.offer(host,false,file,code);
            RepoUpdates.retryOffer(host);
            assertSame(beforeBuffer,org.robolectric.shadows.ShadowDialog.getLatestDialog());
            wanted[0]=false;
            RepoUpdates.retryOffer(host);
            Dialog afterPause=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertNotSame(beforeBuffer,afterPause);
            assertTrue(afterPause.isShowing());
            afterPause.dismiss();
        } finally {
            playback.setView(previous);
        }
    }

    @Test public void installerCanShowTheBrandAfterTheStagedApkMoves(){
        org.junit.Assume.assumeTrue("ststable".equals(com.liskovsoft.smartyoutubetv2.tv.BuildConfig.FLAVOR));
        Context app=org.robolectric.RuntimeEnvironment.getApplication();
        ApplicationInfo info=new ApplicationInfo(app.getApplicationInfo());
        // Robolectric substitutes its test Application for the manifest class.
        info.name="com.liskovsoft.smartyoutubetv2.tv.ui.main.MainApplication";
        String brand=app.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.app_name);
        assertEquals(brand,info.loadLabel(app.getPackageManager()).toString());
        // Simulate a package installer that can no longer read the temporary APK.
        if(info.labelRes!=0)info.labelRes=0x7ffffffe;
        assertEquals(brand,info.loadLabel(app.getPackageManager()).toString());
    }
}
