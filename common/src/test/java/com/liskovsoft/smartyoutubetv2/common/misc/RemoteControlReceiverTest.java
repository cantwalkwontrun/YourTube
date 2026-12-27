package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Intent;
import org.junit.Test;
import static org.junit.Assert.*;

public class RemoteControlReceiverTest {
    @Test public void onlyConfiguredSystemEventsRestoreListener() {
        assertTrue(RemoteControlReceiver.restoresListener(Intent.ACTION_MY_PACKAGE_REPLACED));
        assertTrue(RemoteControlReceiver.restoresListener(Intent.ACTION_BOOT_COMPLETED));
        assertTrue(RemoteControlReceiver.restoresListener(Intent.ACTION_TIME_CHANGED));
        assertFalse(RemoteControlReceiver.restoresListener(null));
        assertFalse(RemoteControlReceiver.restoresListener("example.app.UNRELATED"));
        assertFalse(RemoteControlReceiver.restoresListener(Intent.ACTION_VIEW));
    }
}
