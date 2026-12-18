package com.liskovsoft.smartyoutubetv2.common.app.models.data;

import android.app.Application;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.common.models.impl.mediagroup.MediaGroupOptions;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class HomeFilterScopeTest {
    @Test public void hashCollisionCannotDiscardAnUnrelatedVideo() {
        GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        VideoGroup group = new VideoGroup();
        group.setType(MediaGroup.TYPE_HOME);
        Video a = Video.from("Aa123456789");
        Video b = Video.from("BB123456789");
        assertEquals(a.hashCode(),b.hashCode());
        group.add(a);
        group.add(b);
        group.add(Video.from("Aa123456789"));
        assertEquals(2,group.getSize());
    }

    @Test public void watchedItemsRemainAvailableOutsideHome() {
        GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        for (int type : new int[]{MediaGroup.TYPE_SUGGESTIONS, MediaGroup.TYPE_CHANNEL, MediaGroup.TYPE_HISTORY,
                MediaGroup.TYPE_CHANNEL_UPLOADS, MediaGroup.TYPE_SUBSCRIPTIONS, MediaGroup.TYPE_SEARCH,
                MediaGroup.TYPE_USER_PLAYLISTS, MediaGroup.TYPE_PLAYBACK_QUEUE}) {
            VideoGroup group = new VideoGroup();
            group.setType(type);
            Video watched = Video.from("watched");
            watched.percentWatched = 100;
            Video started = Video.from("started");
            started.percentWatched = Video.MIN_WATCHED_PERCENT;
            group.add(watched);
            group.add(started);
            assertEquals("group " + type, 2, group.getSize());
        }
    }

    @Test public void legacyHideFlagsAffectOnlyHomeEvenAfterNavigation() throws Exception {
        GlobalPreferences.instance(RuntimeEnvironment.getApplication());
        MediaServiceData data = MediaServiceData.instance();
        // Simulate an old profile without scheduling a background preference write.
        Field flags = MediaServiceData.class.getDeclaredField("mHiddenContent");
        flags.setAccessible(true);
        int previous = flags.getInt(data);
        try {
            flags.setInt(data, -1);
            for (Field field : MediaGroup.class.getFields()) {
                if (!field.getName().startsWith("TYPE_")) continue;
                int type = field.getInt(null);
                MediaGroupOptions options = MediaGroupOptions.Companion.create(type, "VLWL");
                boolean home = type == MediaGroup.TYPE_HOME;
                // Watched progress is evaluated by FeedOptions after profile selection.
                assertEquals(field.getName(), home, options.getRemoveShorts());
                assertEquals(field.getName(), home, options.getRemoveUpcoming());
                assertEquals(field.getName(), home, options.getRemoveMixes());
                assertFalse(field.getName(), options.getRemoveLive());
            }
        } finally {
            flags.setInt(data, previous);
        }
    }
}
