package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.app.Application;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class CastJournalPreferenceTest {
    private void drain() throws Exception {
        java.lang.reflect.Field field=CastJournal.class.getDeclaredField("writer");
        field.setAccessible(true);
        CountDownLatch done=new CountDownLatch(1);
        ((ThreadPoolExecutor)field.get(null)).execute(done::countDown);
        assertTrue(done.await(5,TimeUnit.SECONDS));
    }

    @Test public void loggingRequiresOptInAndSwitchingOffClearsFiles() throws Exception {
        Application app=RuntimeEnvironment.application;
        File file=new File(app.getExternalFilesDir("cast-queue"),"queue-0.log");
        assertFalse(CastJournal.enabled(app));
        CastJournal.init(app);
        CastJournal.event("pause",null,-1,"");
        drain();
        assertFalse(file.exists());
        CastJournal.enable(app,true);
        drain();
        assertTrue(CastJournal.enabled(app));
        assertTrue(file.length()>0);
        long size=file.length();
        CastJournal.privatePlayback(true);
        try {
            CastJournal.event("play",null,-1,"");
            drain();
            assertEquals(size,file.length());
        } finally { CastJournal.privatePlayback(false); }
        CastJournal.enable(app,false);
        CastJournal.event("pause",null,-1,"");
        drain();
        assertFalse(CastJournal.enabled(app));
        assertFalse(file.exists());
    }
}
