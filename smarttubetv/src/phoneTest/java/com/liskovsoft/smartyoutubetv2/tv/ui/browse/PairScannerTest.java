package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.util.ReflectionHelpers;
import static org.robolectric.Shadows.shadowOf;
import android.graphics.Bitmap;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PairScannerTest {
    @Test public void retryableDenialSurvivesRotationAndSettingsGrantResumesScanning(){
        Application app=RuntimeEnvironment.getApplication();
        shadowOf(app.getPackageManager()).setSystemFeature(PackageManager.FEATURE_CAMERA_ANY,true);
        shadowOf(app.getPackageManager()).setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA,true);
        shadowOf(app).denyPermissions(Manifest.permission.CAMERA);
        ActivityController<PairScannerActivity> scanner=Robolectric.buildActivity(PairScannerActivity.class)
                .create().start().resume();
        scanner.get().onRequestPermissionsResult(42,new String[]{Manifest.permission.CAMERA},
                new int[]{PackageManager.PERMISSION_DENIED});
        Bundle saved=new Bundle();
        scanner.pause().saveInstanceState(saved).stop().destroy();
        scanner=Robolectric.buildActivity(PairScannerActivity.class).create(saved).start().resume();
        try{
            PairScannerActivity activity=scanner.get();
            TextView status=ReflectionHelpers.getField(activity,"status");
            Button scan=ReflectionHelpers.getField(activity,"scan");
            assertEquals(activity.getString(R.string.yt_pair_no_access),status.getText().toString());
            assertEquals(activity.getString(R.string.yt_pair_scan),scan.getText().toString());
            scanner.pause();
            shadowOf(app).grantPermissions(Manifest.permission.CAMERA);
            scanner.resume();
            assertEquals(Boolean.TRUE,ReflectionHelpers.getField(activity,"requested"));
            assertNotEquals(activity.getString(R.string.yt_pair_no_access),status.getText().toString());
            scanner.pause();
            shadowOf(app).denyPermissions(Manifest.permission.CAMERA);
            shadowOf(app.getPackageManager()).setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA,false);
            scanner.resume();
            assertEquals(activity.getString(R.string.yt_scan_settings),scan.getText().toString());
            assertEquals(Boolean.FALSE,ReflectionHelpers.getField(activity,"requested"));
        }finally{
            scanner.pause().stop().destroy();
        }
    }

    @Test public void cameraReadsPairingQrAfterQuarterTurn() throws Exception {
        String pin="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String token="yourtube-pair:1:192.168.0.105:45321:"+pin+":"+pin;
        assertEquals(token,roundTrip(token));
        // This deterministic QR layout fails detection at 90 degrees on the first pass.
        String suffix=String.format(java.util.Locale.US,"%064x",new java.math.BigInteger(256,new java.util.Random(296)));
        String remote="yourtube-remote:1:192.168.0.105:"+pin+":"+suffix;
        assertEquals(remote,roundTrip(remote));
        assertTrue(RemoteWifi.validCode(remote));
        assertFalse(NearbyPair.validCode(remote));
        assertTrue(NearbyPair.validCode(token));
        assertFalse(NearbyPair.validCode("https://example.com"));
    }

    private String roundTrip(String token)throws Exception{
        Bitmap qr=PairScanner.encode(token);
        int edge=qr.getWidth();
        int[] pixels=new int[edge*edge];
        qr.getPixels(pixels,0,edge,0,0,edge,edge);
        byte[] y=new byte[edge*edge];
        for(int i=0;i<pixels.length;i++)y[(i%edge)*edge+edge-1-i/edge]=(byte)pixels[i];
        return PairScannerActivity.decode(y,edge,edge);
    }

    @Test public void interruptedOrEmptyPreviewFramesAreIgnored(){
        assertNull(PairScannerActivity.decode(null,640,480));
        assertNull(PairScannerActivity.decode(new byte[17],640,480));
        assertNull(PairScannerActivity.decode(new byte[10000],100,100));
    }
}
