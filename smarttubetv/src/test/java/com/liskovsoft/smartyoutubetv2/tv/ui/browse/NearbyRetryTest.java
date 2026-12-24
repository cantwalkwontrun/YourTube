package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyRetryTest {
    @Test public void fiveRetriesThenWaitForUser(){
        NearbyRetry retry=new NearbyRetry();
        for(int delay:new int[]{1000,2000,4000,8000,15000})assertEquals(delay,retry.failed());
        assertEquals(-1,retry.failed());
        assertEquals(-1,retry.failed());
    }

    @Test public void flappingHandshakesCannotRestartTheBudget(){
        NearbyRetry retry=new NearbyRetry();
        for(int i=0;i<5;i++){
            retry.exchanged(i*20000);
            retry.exchanged(i*20000+9999);
            assertTrue(retry.failed()>0);
        }
        retry.exchanged(150000);
        assertEquals(-1,retry.failed());
    }

    @Test public void sustainedRepliesEarnANewBudget(){
        NearbyRetry retry=new NearbyRetry();
        assertEquals(1000,retry.failed());
        retry.exchanged(400);
        retry.exchanged(10400);
        assertEquals(1000,retry.failed());
    }

    @Test public void exhaustedPhoneReturnsToLocalPlaybackUntilManualRetry(){
        assertTrue(NearbyRetry.routesToTv(true,true,false));
        assertFalse(NearbyRetry.routesToTv(true,true,true));
        assertFalse(NearbyRetry.routesToTv(true,false,false));
        assertTrue(NearbyRetry.routesToTv(false,true,true));
    }

    @Test public void onlyRestoreAnActiveCastOnANewAvailableReceiver(){
        assertTrue(NearbyRetry.resumeCast(true,false,"old","new",true));
        assertFalse(NearbyRetry.resumeCast(false,false,"old","new",true));
        assertFalse(NearbyRetry.resumeCast(true,true,"old","new",true));
        assertFalse(NearbyRetry.resumeCast(true,false,"old","old",true));
        assertFalse(NearbyRetry.resumeCast(true,false,"old","new",false));
        assertFalse(NearbyRetry.resumeCast(true,false,null,"new",true));
    }

    @Test public void savedPeerCanRecoverAfterPermissionLossWithoutPairingAgain(){
        assertEquals(NearbyRetry.Recovery.PERMISSION,NearbyRetry.recovery(true,false,false,false));
        assertEquals(NearbyRetry.Recovery.PERMISSION,NearbyRetry.recovery(true,false,true,true));
        assertEquals(NearbyRetry.Recovery.RETRY,NearbyRetry.recovery(true,true,false,false));
        assertEquals(NearbyRetry.Recovery.RETRY,NearbyRetry.recovery(true,true,true,true));
        assertEquals(NearbyRetry.Recovery.NONE,NearbyRetry.recovery(true,true,true,false));
        assertEquals(NearbyRetry.Recovery.INACTIVE,NearbyRetry.recovery(false,false,false,false));
        assertEquals(NearbyRetry.Recovery.INACTIVE,NearbyRetry.recovery(false,true,true,true));
    }
}
