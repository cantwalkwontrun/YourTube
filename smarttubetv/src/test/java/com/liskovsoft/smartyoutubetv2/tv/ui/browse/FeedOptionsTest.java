package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import java.lang.reflect.Field;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class FeedOptionsTest {
    private Application app;
    private FeedOptions options;

    @Before public void configure() {
        app = RuntimeEnvironment.getApplication();
        options = new FeedOptions(app);
        options.f.age = 0;
        options.f.hideWatched = false;
        options.f.min = 3;
        options.f.max = 7;
        options.setStrictMinDuration(true);
        options.setStrictMaxDuration(true);
        assertTrue(options.save(app));
    }

    private static Video clip(String id, long ms) throws Exception {
        Video v = Video.from(id);
        Field runtime = Video.class.getDeclaredField("durationMs");
        runtime.setAccessible(true);
        runtime.setLong(v, ms);
        return v;
    }

    @Test public void homeReadsBoundsFromDiskAndBackup() throws Exception {
        FeedOptions restored = new FeedOptions(app);
        assertTrue(restored.summary().contains("Over 3 min"));
        assertTrue(restored.summary().contains("Under 7 min"));
        assertFalse(restored.accept(clip("lower",180000),0));
        assertTrue(restored.accept(clip("above",180001),0));
        assertTrue(restored.accept(clip("below",419999),0));
        assertFalse(restored.accept(clip("upper",420000),0));
        JSONObject legacy = restored.snapshot();
        legacy.remove("strictMinDuration");
        legacy.remove("strictMaxDuration");
        assertTrue(restored.prefs.setProfileData(FeedOptions.KEY,legacy.toString()));
        restored.read();
        assertTrue(restored.accept(clip("lower",180000),0));
        assertTrue(restored.accept(clip("upper",420000),0));
    }

    @Test public void stalePickerCannotReplaceANewerFilter() {
        FeedOptions first = new FeedOptions(app);
        options.f.max = 11;
        assertTrue(options.save(app));
        first.f.max = 10;
        assertFalse(first.save(app));
        assertEquals(11,first.f.max);
        assertEquals(11,new FeedOptions(app).f.max);
    }

    @Test public void alternatingProfilesNeverShareDurationChoices() throws Exception {
        java.lang.reflect.Method select=options.prefs.getClass().getDeclaredMethod("setProfileName",String.class);
        select.setAccessible(true);
        options.prefs.enableMultiProfiles(true);
        for (int i=0;i<40;i++) {
            int user=i%2;
            select.invoke(options.prefs,"test"+user);
            FeedOptions current=new FeedOptions(app);
            if (i<2) {
                current.f.max=user==0 ? 7 : 23;
                current.setStrictMaxDuration(user==0);
                assertTrue(current.save(app));
            }
            assertEquals(user==0 ? 7 : 23,current.f.max);
            assertEquals(user==0,current.strictMaxDuration());
            select.invoke(options.prefs,"test"+(1-user));
            current.f.max=100;
            assertFalse(current.save(app));
        }
    }

    @Test public void legacyNonHomeFlagsCannotReactivateOnReadOrImport() throws Exception {
        JSONObject old = options.snapshot().put("search",true).put("subscriptions",true);
        assertTrue(options.prefs.setProfileData(FeedOptions.KEY,old.toString()));
        options.read();
        for (JSONObject data : new JSONObject[]{options.snapshot(),SettingsSchema.normalise(old)}) {
            assertFalse(data.getBoolean("search"));
            assertFalse(data.getBoolean("subscriptions"));
            assertEquals(7,data.getInt("max"));
        }
    }
}
