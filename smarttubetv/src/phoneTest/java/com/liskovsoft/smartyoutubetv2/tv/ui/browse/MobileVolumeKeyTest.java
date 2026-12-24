package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.media.AudioManager;
import android.view.KeyEvent;
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class MobileVolumeKeyTest {
    @Test public void mediaIsSelectedBeforePlaybackStarts() {
        MotherActivity host=Robolectric.buildActivity(MotherActivity.class).create().get();
        assertEquals(AudioManager.STREAM_MUSIC,host.getVolumeControlStream());
    }

    @Test public void openingDialogKeepsMediaVolume() {
        MotherActivity host=Robolectric.buildActivity(MotherActivity.class).get();
        YourTubeDialog dialog=new YourTubeDialog.Builder(host).setTitle("Options").create();
        assertEquals(AudioManager.STREAM_MUSIC,dialog.getVolumeControlStream());
    }

    @Test public void plainSheetsAndSettingsAlsoTargetMusic() {
        MotherActivity host=Robolectric.buildActivity(MotherActivity.class).get();
        android.app.Dialog sheet=new android.app.Dialog(host);
        NearbyLink.routeVolumeKeys(sheet);
        assertEquals(AudioManager.STREAM_MUSIC,sheet.getVolumeControlStream());
        assertEquals(AudioManager.STREAM_MUSIC,new MobileSettingsPages(host).getVolumeControlStream());
    }

    @Test public void disconnectedButtonsFallThroughToAndroid() {
        for(int key:new int[]{KeyEvent.KEYCODE_VOLUME_UP,KeyEvent.KEYCODE_VOLUME_DOWN}){
            assertFalse(NearbyLink.volumeKey(new KeyEvent(10,10,KeyEvent.ACTION_DOWN,key,0)));
            assertFalse(NearbyLink.volumeKey(new KeyEvent(10,200,KeyEvent.ACTION_DOWN,key,1)));
            assertFalse(NearbyLink.volumeKey(new KeyEvent(10,210,KeyEvent.ACTION_UP,key,0)));
        }
    }
}
