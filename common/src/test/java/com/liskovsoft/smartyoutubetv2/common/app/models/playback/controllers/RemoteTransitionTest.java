package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.Command;
import org.junit.Test;
import static org.junit.Assert.*;

public class RemoteTransitionTest {
    @Test public void rejoinCannotExtrapolateAPausedClock() {
        assertEquals(123000,RemoteController.reconnectPosition(174000,123000,100,150));
        assertEquals(110000,RemoteController.reconnectPosition(110000,123000,100,150));
        assertEquals(174000,RemoteController.reconnectPosition(174000,123000,100,5500));
        assertEquals(174000,RemoteController.reconnectPosition(174000,123000,-1,50));
    }

    @Test public void captionsPreferExactThenBaseLanguage() {
        assertEquals(4,RemoteController.captionScore("en_GB","en-GB"));
        assertEquals(3,RemoteController.captionScore("en","en-GB"));
        assertTrue(RemoteController.captionScore("en","English") > 0);
        assertEquals(0,RemoteController.captionScore("en","French"));
        assertEquals(0,RemoteController.captionScore("en",null));
    }

    @Test public void renewHealthyStreamsQuicklyButBackOffShortFailures() {
        assertTrue(RemoteController.normalRenewal(true, 280_000));
        assertFalse(RemoteController.normalRenewal(false, 280_000));
        assertFalse(RemoteController.normalRenewal(true, 30_000));
        assertEquals(150, RemoteController.retryBaseMs(true, 280000, 0));
        assertEquals(2000, RemoteController.retryBaseMs(false, 280000, 0));
        assertEquals(2000, RemoteController.retryBaseMs(true, 1000, 0));
        assertEquals(4000, RemoteController.retryBaseMs(true, 1000, 1));
        assertEquals(32000, RemoteController.retryBaseMs(false, 0, 20));
    }

    @Test public void controlsBeforeAttachmentOverrideStartAndRestore() {
        RemoteController.PendingPlayback<Object> loading = new RemoteController.PendingPlayback<>();
        Object item = new Object();
        loading.begin(item, 12000);
        assertTrue(loading.defer(item, Command.TYPE_SEEK, 0));
        assertTrue(loading.defer(item, Command.TYPE_PLAY, -1));
        assertTrue(loading.defer(item, Command.TYPE_PAUSE, -1));
        assertEquals(0, loading.position);
        assertEquals(Boolean.FALSE, loading.play);
        assertFalse(loading.defer(item, Command.TYPE_UPDATE_PLAYLIST, -1));
        assertTrue(loading.defer(item, Command.TYPE_PLAY, -1));
        assertEquals(Boolean.TRUE, loading.play);
    }

    @Test public void nextOccurrenceAndCancellationDiscardPendingControls() {
        RemoteController.PendingPlayback<String> loading = new RemoteController.PendingPlayback<>();
        String first = new String("repeat");
        String next = new String("repeat");
        loading.begin(first, 5000);
        assertTrue(loading.defer(first, Command.TYPE_PAUSE, -1));
        assertFalse(loading.matches(next));
        loading.begin(next, -1);
        assertFalse(loading.defer(first, Command.TYPE_SEEK, 5000));
        assertNull(loading.play);
        assertEquals(-1, loading.position);
        loading.clear();
        assertFalse(loading.defer(next, Command.TYPE_PLAY, -1));
        assertFalse(loading.matches(null));
    }
}
