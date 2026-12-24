package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.graphics.Bitmap;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PairScannerTest {
    @Test public void cameraReadsPairingQrAfterQuarterTurn() throws Exception {
        String pin="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        String token="yourtube-pair:1:192.168.0.105:45321:"+pin+":"+pin;
        Bitmap qr=PairScanner.encode(token);
        int edge=qr.getWidth();
        int[] pixels=new int[edge*edge];
        qr.getPixels(pixels,0,edge,0,0,edge,edge);
        byte[] y=new byte[edge*edge];
        for(int i=0;i<pixels.length;i++)y[(i%edge)*edge+edge-1-i/edge]=(byte)pixels[i];
        String decoded=PairScannerActivity.decode(y,edge,edge);
        assertEquals(token,decoded);
        assertTrue(NearbyPair.validCode(decoded));
        assertFalse(NearbyPair.validCode("https://example.com"));
    }

    @Test public void interruptedOrEmptyPreviewFramesAreIgnored(){
        assertNull(PairScannerActivity.decode(null,640,480));
        assertNull(PairScannerActivity.decode(new byte[17],640,480));
        assertNull(PairScannerActivity.decode(new byte[10000],100,100));
    }
}
