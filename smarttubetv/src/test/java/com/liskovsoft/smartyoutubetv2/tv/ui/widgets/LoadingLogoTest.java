package com.liskovsoft.smartyoutubetv2.tv.ui.widgets;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.graphics.Canvas;
import android.graphics.Path;
import android.view.View;
import android.widget.FrameLayout;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowValueAnimator;
import org.robolectric.util.ReflectionHelpers;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class LoadingLogoTest {
    @Test public void playbackUsesIndependentFrameAndCoreClipsAcrossSizes() {
        LoadingLogo logo = new LoadingLogo(org.robolectric.RuntimeEnvironment.getApplication());
        logo.setProgressSource(() -> 0);
        assertEquals(100, LoadingLogo.STEPS);
        for (int step : new int[]{0, 1, 25, 50, 75, 99, 100}) {
            ReflectionHelpers.setField(logo, "percent", step);
            checkFrame(logo, 512, 512, step);
            checkFrame(logo, 320, 128, step);
            checkFrame(logo, 32, 48, step);
        }
    }

    @Test public void overlappingLoadsCancelTheOldFadeAndReleaseTheSampler() {
        checkVisibility(1f);
    }

    @Test public void disabledAnimationsApplyVisibilityImmediately() {
        checkVisibility(0f);
    }

    @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    @Test public void launchHandsOffOneFillWithoutRestartingOrBlockingInput() {
        float previous = ValueAnimator.getDurationScale();
        org.robolectric.android.controller.ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class);
        try {
            ShadowValueAnimator.setDurationScale(1f);
            Activity host = controller.setup().get();
            GlobalPreferences.instance(host);
            FrameLayout root = new FrameLayout(host);
            host.setContentView(root);
            Object info = ReflectionHelpers.getField(host.getWindow().getDecorView(), "mAttachInfo");
            ReflectionHelpers.setField(info, "mWindowVisibility", View.VISIBLE);
            LoadingLogo splash = LoadingLogo.launch(host);
            root.addView(splash);
            idle(350);
            splash.onDraw(new Canvas());
            int first = ReflectionHelpers.getField(splash, "percent");
            assertEquals(32, first);
            checkFrame(splash, 400, 800, first);
            root.removeView(splash);
            LoadingLogo browse = LoadingLogo.continueLaunch(root);
            assertNotNull(browse);
            assertNull(LoadingLogo.continueLaunch(root));
            assertFalse(browse.isClickable());
            assertFalse(browse.isFocusable());
            idle(100);
            browse.onDraw(new Canvas());
            int next = ReflectionHelpers.getField(browse, "percent");
            assertEquals(41, next);
            checkFrame(browse, 1920, 1080, next);
            idle(1000);
            assertEquals(0, root.getChildCount());

            LoadingLogo.launch(host);
            LoadingLogo.continueLaunch(root).dismissLaunch();
            assertEquals(0, root.getChildCount());
            LoadingLogo.launch(host);
            idle(1500);
            assertNull(LoadingLogo.continueLaunch(root));
            ShadowValueAnimator.setDurationScale(0f);
            LoadingLogo.launch(host);
            assertNull(LoadingLogo.continueLaunch(root));
        } finally {
            controller.pause().stop().destroy();
            ShadowValueAnimator.setDurationScale(previous);
        }
    }

    @org.robolectric.annotation.LooperMode(org.robolectric.annotation.LooperMode.Mode.PAUSED)
    @Test public void delayedBrowseAttachmentKeepsTheSplashDeadline() {
        float previous = ValueAnimator.getDurationScale();
        org.robolectric.android.controller.ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class);
        try {
            ShadowValueAnimator.setDurationScale(1f);
            Activity host = controller.setup().get();
            GlobalPreferences.instance(host);
            FrameLayout root = new FrameLayout(host);
            Object info = ReflectionHelpers.getField(host.getWindow().getDecorView(), "mAttachInfo");
            ReflectionHelpers.setField(info, "mWindowVisibility", View.VISIBLE);
            LoadingLogo.launch(host);
            idle(350);
            LoadingLogo browse = LoadingLogo.continueLaunch(root);
            assertNotNull(browse);
            assertFalse(browse.isAttachedToWindow());
            idle(600);
            host.setContentView(root);
            assertTrue(browse.isAttachedToWindow());
            idle(100);
            assertSame(root, browse.getParent());
            assertEquals(1f, browse.getAlpha(), .001f);
            // At 1450 ms the 1100 ms launch and 200 ms fade should both be over.
            idle(400);
            assertNull(browse.getParent());

            FrameLayout lateRoot = new FrameLayout(host);
            LoadingLogo.launch(host);
            LoadingLogo expired = LoadingLogo.continueLaunch(lateRoot);
            assertNotNull(expired);
            idle(1200);
            host.setContentView(lateRoot);
            assertEquals(View.GONE, expired.getVisibility());
            idle(32);
            assertNull(expired.getParent());
        } finally {
            controller.pause().stop().destroy();
            ShadowValueAnimator.setDurationScale(previous);
        }
    }

    private void checkVisibility(float scale) {
        float previous = ValueAnimator.getDurationScale();
        org.robolectric.android.controller.ActivityController<Activity> controller = Robolectric.buildActivity(Activity.class);
        try {
            ShadowValueAnimator.setDurationScale(scale);
            Activity host = controller.setup().get();
            GlobalPreferences.instance(host);
            FrameLayout root = new FrameLayout(host);
            host.setContentView(root);
            // API 28 Robolectric attaches the decor but leaves its window marked GONE.
            Object info = ReflectionHelpers.getField(host.getWindow().getDecorView(), "mAttachInfo");
            ReflectionHelpers.setField(info, "mWindowVisibility", View.VISIBLE);
            LoadingLogo logo = new LoadingLogo(host);
            logo.setVisibility(View.INVISIBLE);
            int[] calls = {0};
            int[] progress = {0};
            logo.setProgressSource(() -> { calls[0]++; return progress[0]; });
            root.addView(logo, 128, 128);
            logo.setVisibility(View.VISIBLE);
            progress[0] = 55;
            idle(350);
            assertTrue(logo.isShown());
            assertEquals(View.VISIBLE, logo.getWindowVisibility());
            assertTrue(calls[0] > 0);
            assertEquals(1f, logo.getAlpha(), .001f);
            assertFill(logo, 55);
            progress[0] = 100;
            logo.setVisibility(View.INVISIBLE);
            if (scale == 0f) assertEquals(View.INVISIBLE, logo.getVisibility());
            else assertEquals(View.VISIBLE, logo.getVisibility());
            idle(48);
            progress[0] = 10;
            logo.setVisibility(View.VISIBLE);
            idle(350);
            assertEquals(View.VISIBLE, logo.getVisibility());
            assertEquals(1f, logo.getAlpha(), .001f);
            assertFill(logo, 10);
            logo.setVisibility(View.GONE);
            idle(350);
            assertEquals(View.GONE, logo.getVisibility());
            int stopped = calls[0];
            idle(350);
            assertEquals(stopped, calls[0]);
            logo.setVisibility(View.VISIBLE);
            root.removeView(logo);
            stopped = calls[0];
            idle(350);
            assertEquals(stopped, calls[0]);
        } finally {
            controller.pause().stop().destroy();
            ShadowValueAnimator.setDurationScale(previous);
        }
    }

    private static void assertFill(LoadingLogo logo, int step) {
        checkFrame(logo, 128, 128, step);
    }

    private static void checkFrame(LoadingLogo logo, int width, int height, int step) {
        class Clip extends Canvas {
            int paths;
            float top = -1;
            @Override public boolean clipPath(Path path) {
                paths++;
                return true;
            }
            @Override public boolean clipRect(float l, float t, float r, float b) {
                top = t;
                return true;
            }
        }
        Clip canvas = new Clip();
        logo.layout(0, 0, width, height);
        logo.onDraw(canvas);
        if (step == 0 || step == 100) {
            assertEquals(0, canvas.paths);
            return;
        }
        assertEquals("Frame, sweep and inner mask", 3, canvas.paths);
        android.graphics.drawable.Drawable mark = ReflectionHelpers.getField(logo, "logo");
        android.graphics.Rect bounds = mark.getBounds();
        assertEquals(bounds.width(), bounds.height());
        assertEquals(width / 2f, bounds.exactCenterX(), .5f);
        assertEquals(height / 2f, bounds.exactCenterY(), .5f);
        assertEquals(bounds.top + bounds.height() * (357f - 2.02f * step) / 512f, canvas.top, .001f);
    }

    private static void idle(long millis) {
        ShadowLooper.shadowMainLooper().idleFor(millis, TimeUnit.MILLISECONDS);
    }
}
