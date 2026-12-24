package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyVolumeTest {
    private final NearbyVolume keys=new NearbyVolume();

    @Test public void disconnectedAndMidHoldConnectStayLocal(){
        assertEquals(0,keys.key(1,true,10,10,0,false,true));
        assertEquals(0,keys.key(1,true,10,500,1,true,true));
        assertEquals(0,keys.key(1,false,10,550,0,true,true));
        assertFalse(keys.ready());
    }
    @Test public void volumeDirectionsRepeatThrottleAndRelease(){
        for(int direction:new int[]{-1,1}){
            assertEquals(direction,keys.key(direction,true,10,10,0,true,true));
            assertEquals(direction,keys.poll(30));
            assertEquals(NearbyVolume.CONSUMED,keys.key(direction,true,10,55,1,true,true));
            assertFalse(keys.ready());
            assertEquals(direction,keys.key(direction,true,10,130,2,true,true));
            assertEquals(direction,keys.poll(131));
            assertEquals(NearbyVolume.CONSUMED,keys.key(direction,false,10,200,0,true,true));
            assertFalse(keys.ready());
        }
    }
    @Test public void noHoldAndLinkLossNeverChangePhoneMidPress(){
        keys.key(-1,true,1,1,0,true,false);
        assertEquals(-1,keys.poll(1));
        assertEquals(NearbyVolume.CONSUMED,keys.key(-1,true,1,222,1,true,false));
        assertEquals(NearbyVolume.CONSUMED,keys.key(-1,true,1,333,2,false,true));
        assertEquals(NearbyVolume.CONSUMED,keys.key(-1,false,1,444,0,false,true));
        assertFalse(keys.ready());
    }
    @Test public void noDelayedBurstOrReplay(){
        assertFalse(NearbyVolume.fresh(2501,0));
        assertTrue(NearbyVolume.fresh(2501,1));
        assertFalse(NearbyVolume.fresh(2502,1));
        keys.key(1,true,1,1,0,true,true);
        assertEquals(0,keys.poll(402));
        keys.key(-1,true,500,500,0,true,true);
        keys.clear();
        assertEquals(0,keys.poll(501));
    }

    @Test public void expiredInitialPressCannotSuppressFreshHeldRepeat(){
        keys.key(1,true,1000,1000,0,true,true);
        keys.key(1,true,1000,1500,1,true,true);
        assertEquals(1,keys.poll(1501));
        assertEquals(0,keys.poll(1501));
    }
    @Test public void liveInitialPressStillCoalescesARepeatAtTheExpiryBoundary(){
        keys.key(-1,true,1000,1000,0,true,true);
        keys.key(-1,true,1000,1400,1,true,true);
        assertEquals(-1,keys.poll(1400));
        assertEquals(0,keys.poll(1400));
    }
    @Test public void expiredBackgroundStepsCannotSuppressFreshOppositeTap(){
        for(int i=0;i<4;i++)keys.remote(1,1000+110*i,true);
        keys.remote(-1,1800,true);
        assertEquals(-1,keys.poll(1801));
        assertEquals(0,keys.poll(1801));
    }
}
