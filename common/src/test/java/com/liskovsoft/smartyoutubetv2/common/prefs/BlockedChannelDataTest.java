package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.util.Pair;
import java.util.Arrays;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class BlockedChannelDataTest {
    private final BlockedChannelData data = BlockedChannelData.instance(RuntimeEnvironment.getApplication());

    @Before @After public void resetProfileBlocks() {
        data.clear();
        data.beforeProfileChange();
    }

    @Test public void namesakesStayIndependentAcrossRenamesAndReload() {
        data.addChannel("UCone", "Shared");
        assertTrue(data.containsChannel("UCone", "Renamed"));
        assertFalse(data.containsChannel("UCtwo", "Shared"));
        data.addChannel("UCtwo", "Shared");
        assertEquals(2, data.getChannelCount());
        data.beforeProfileChange();
        data.onProfileChanged();
        assertEquals(2, data.getChannelCount());
        assertFalse(data.containsChannel(null, "Shared"));
        data.removeChannel("UCone", "Renamed");
        assertFalse(data.containsChannel("UCone", "Shared"));
        assertTrue(data.containsChannel("UCtwo", "Shared"));
        data.addChannel("UCtwo", "New");
        assertEquals(1, data.getChannelCount());
        assertTrue(data.containsChannel(null, "new"));
    }

    @Test public void syncedLegacyNamesSurviveUntilUnblocked() {
        data.replaceChannels(Arrays.asList(new Pair<>("", "Legacy"), new Pair<>("UCother", "Other")));
        assertTrue(data.containsChannel("UCnew", "legacy"));
        data.removeChannel("UCnew", "Legacy");
        assertFalse(data.containsChannel(null, "Legacy"));
        assertTrue(data.containsChannel("UCother", null));
    }
}
