package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.views.SplashView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class MobileTaskTest {
    @Test public void externalLaunchUsesAppTaskEvenWithoutNewTaskFlag() throws Exception {
        BrowseActivity home = Robolectric.buildActivity(BrowseActivity.class).get();
        Intent external = new Intent(Intent.ACTION_MAIN).setClass(home, SplashActivity.class);
        ActivityInfo entry = home.getPackageManager().getActivityInfo(external.getComponent(), 0);
        ActivityInfo browse = home.getPackageManager().getActivityInfo(
                new ComponentName(home, BrowseActivity.class), 0);
        assertTrue(entry.exported);
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, entry.launchMode);
        assertEquals(browse.taskAffinity, entry.taskAffinity);
    }

    @Test public void launchPlayMinimizeAndRestoreReuseThePane() throws Exception {
        SplashActivity splash = Robolectric.buildActivity(SplashActivity.class).get();
        BrowseActivity home = Robolectric.buildActivity(BrowseActivity.class).get();
        PlaybackActivity player = Robolectric.buildActivity(PlaybackActivity.class).get();
        ViewManager views = ViewManager.instance(splash);
        views.setRoot(BrowseActivity.class);
        views.register(SplashView.class, SplashActivity.class);
        views.register(BrowseView.class, BrowseActivity.class);
        views.register(PlaybackView.class, PlaybackActivity.class, BrowseActivity.class);
        views.rememberWindow(splash);
        views.startView(BrowseView.class);
        assertSamePane(splash, BrowseActivity.class);
        for (int cycle=0; cycle<2; cycle++) {
            views.addTop(home);
            views.startView(PlaybackView.class);
            assertSamePane(home, PlaybackActivity.class);
            views.addTop(player);
            views.startParentView(player);
            assertSamePane(player, BrowseActivity.class);
        }
    }

    private static void assertSamePane(Activity from, Class<?> target) throws Exception {
        Intent intent = shadowOf(from).getNextStartedActivity();
        assertNotNull(intent);
        assertEquals(new ComponentName(from, target), intent.getComponent());
        assertEquals(0, intent.getFlags() & (Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
        ActivityInfo info = from.getPackageManager().getActivityInfo(intent.getComponent(), 0);
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, info.launchMode);
    }
}
