package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class CastIconTest {
    @Test public void disconnectRequiresTheOriginalAccountAndLiveSession() {
        Object owner=new Object(), session=new Object();
        assertTrue(CastIcon.canDisconnect(owner,session,owner,session));
        assertTrue(CastIcon.canDisconnect(null,session,null,session));
        assertFalse(CastIcon.canDisconnect(owner,session,owner,new Object()));
        assertFalse(CastIcon.canDisconnect(owner,session,new Object(),session));
        assertFalse(CastIcon.canDisconnect(owner,session,owner,null));
        assertFalse(CastIcon.canDisconnect(owner,null,owner,null));
    }

    @Test public void pausedNearbyLinkCannotInterceptAnActiveTvCodeSession() {
        assertFalse(CastIcon.shouldRetryNearby(true, true));
        assertFalse(CastIcon.shouldRetryNearby(false, true));
        assertTrue(CastIcon.shouldRetryNearby(true, false));
        assertFalse(CastIcon.shouldRetryNearby(false, false));
    }

    @Test public void pausedTvMayResumeItsOwnRemoteButNeverStartTheOtherReceiver(){
        assertTrue(CastIcon.canLink(false,true,true));
        assertFalse(CastIcon.canLink(true,true,true));
        assertFalse(CastIcon.canLink(false,true,false));
        assertTrue(CastIcon.canLink(true,false,false));
    }
}
