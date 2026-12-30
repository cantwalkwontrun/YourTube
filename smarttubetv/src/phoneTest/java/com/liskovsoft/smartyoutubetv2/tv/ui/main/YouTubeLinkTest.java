package com.liskovsoft.smartyoutubetv2.tv.ui.main;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import com.liskovsoft.smartyoutubetv2.common.utils.IntentExtractor;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class YouTubeLinkTest {
    private static final String ID = "aB1_-234567";

    private static Intent routed(String url) {
        return new Intent(Intent.ACTION_VIEW, YouTubeLinkActivity.destination(new Intent(Intent.ACTION_VIEW, Uri.parse(url))));
    }

    @Test public void manifestHandlesVideosButLeavesAccountPagesAlone() {
        Application app = org.robolectric.RuntimeEnvironment.application;
        for (String url : new String[]{"https://youtu.be/"+ID, "https://www.youtube.com/watch?v="+ID,
                "https://m.youtube.com/shorts/"+ID, "https://youtube.com/@creator"}) {
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
                    .setPackage(app.getPackageName());
            assertEquals(url, YouTubeLinkActivity.class.getName(), view.resolveActivity(app.getPackageManager()).getClassName());
        }
        for (String path : new String[]{"activate", "tv", "signin", "redirect"}) {
            Intent auth = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/"+path))
                    .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app.getPackageName());
            assertNull(auth.resolveActivity(app.getPackageManager()));
        }
    }

    @Test public void videosKeepTimeAndTakePriorityOverPlaylist() {
        for (String url : new String[]{
                "https://www.youtube.com/watch?v="+ID+"&list=PL123&t=1m30s&q=other",
                "http://youtu.be/"+ID+"?si=xyz&t=90",
                "https://m.youtube.com/shorts/"+ID+"#t=90s",
                "https://youtube.com/live/"+ID+"?t=90",
                "https://www.youtube.com/embed/"+ID+"?start=90",
                "https://music.youtube.com/watch?v="+ID+"&t=90"}) {
            Intent out = routed(url);
            assertNull(IntentExtractor.extractSearchText(out));
            assertNull(IntentExtractor.extractChannelId(out));
            assertNull(IntentExtractor.extractPlaylistId(out));
            assertEquals(url, ID, IntentExtractor.extractVideoId(out));
            assertEquals(url, 90000L, IntentExtractor.extractVideoTimeMs(out));
        }
    }

    @Test public void channelsAndPlaylistsReachLauncher() {
        String channel = "UC"+ID+ID;
        assertEquals(channel, IntentExtractor.extractChannelId(routed("https://youtube.com/channel/"+channel)));
        assertEquals("@creator", IntentExtractor.extractChannelId(routed("https://www.youtube.com/@creator/videos")));
        assertEquals("PL123", IntentExtractor.extractPlaylistId(routed("https://youtube.com/playlist?list=PL123&si=abc")));
    }

    @Test public void shareForwardsOnlyVideoToAppTask() {
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Video title\n(https://youtu.be/"+ID+")")
                .putExtra("add_to_queue", true);
        YouTubeLinkActivity activity = Robolectric.buildActivity(YouTubeLinkActivity.class, share).create().get();
        Intent next = shadowOf(activity).getNextStartedActivity();
        assertTrue(activity.isFinishing());
        assertEquals(SplashActivity.class.getName(), next.getComponent().getClassName());
        assertEquals(ID, IntentExtractor.extractVideoId(next));
        assertNull(next.getExtras());
    }

    @Test public void unsupportedDestinationsStayOutOfLauncher() {
        for (String url : new String[]{"https://youtube.com/activate", "https://youtube.com/tv",
                "https://youtube.com/watch?v=bad", "https://youtube.com.example/watch?v="+ID,
                "https://youtube.com@other.com/watch?v="+ID, "https://youtu.be/"+ID+"/extra",
                "https://youtube.com/redirect?q=https://youtu.be/"+ID, "file://youtu.be/"+ID}) {
            assertNull(url, routed(url).getData());
        }
        assertNull(YouTubeLinkActivity.destination(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Just some text")));
    }
}
