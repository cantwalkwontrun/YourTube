package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneScreen;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Looper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, packageName = "app.yourtube.mobile")
public class PhoneMediaRouteTest {
    @Test @Config(packageName="app.yourtube.alternate")
    public void disconnectAlsoWorksWithAnAlternateMobileId(){
        disconnectPausesWithoutNotificationOrMediaSessionUntilPlayerReleased();
    }

    @Test public void disconnectPausesWithoutNotificationOrMediaSessionUntilPlayerReleased() {
        Application app = RuntimeEnvironment.getApplication();
        AtomicInteger pauses = new AtomicInteger();
        Runnable release = PhoneScreen.listenForRouteLoss(app, pauses::incrementAndGet);
        assertNotNull(release);
        Intent unplug = new Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        try {
            app.sendBroadcast(unplug);
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1, pauses.get());
        } finally {
            release.run();
        }
        app.sendBroadcast(unplug);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, pauses.get());
    }
}
