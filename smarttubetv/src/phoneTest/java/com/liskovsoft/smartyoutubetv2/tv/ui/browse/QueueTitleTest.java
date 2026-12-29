package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.graphics.Canvas;
import android.text.TextUtils;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowValueAnimator;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, qualifiers="w360dp-h740dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class QueueTitleTest {
    private Activity host;
    private org.robolectric.android.controller.ActivityController<Activity> controller;
    private QueueTitleView title;
    private AppPrefs prefs;
    private String saved;
    private float scale;
    private final String longName = TextUtils.join(" ", java.util.Collections.nCopies(45, "full title"));

    @Before public void setup() {
        controller = Robolectric.buildActivity(Activity.class).setup();
        host = controller.get();
        prefs = AppPrefs.instance(host);
        saved = prefs.getProfileData(YourTubeAppearance.KEY);
        scale = ValueAnimator.getDurationScale();
        prefs.setProfileData(YourTubeAppearance.KEY,"{}");
        ShadowValueAnimator.setDurationScale(1f);
        title = new QueueTitleView(host, longName, 14);
        host.setContentView(title);
        layout(150);
    }

    private void layout(int width) {
        title.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(48, View.MeasureSpec.EXACTLY));
        title.layout(0, 0, width, 48);
    }

    @After public void restore() {
        title.setVisibility(View.GONE);
        ShadowValueAnimator.setDurationScale(scale);
        prefs.setProfileData(YourTubeAppearance.KEY,saved);
    }

    @Test public void readsAtConstantSpeedAndPausesAtBothEnds() {
        assertEquals(0, title.distance(48,1000), .01f);
        assertEquals(0, title.distance(48,2600), .01f);
        assertEquals(24, title.distance(48,3600), .01f);
        assertEquals(48, title.distance(48,4600), .01f);
        assertEquals(48, title.distance(48,6200), .01f);
        assertEquals(24, title.distance(48,7200), .01f);
        assertEquals(0, title.distance(48,8200), .01f);
        assertFalse(title.isLayoutRequested());
    }

    @Test public void keepsWholeLineAndAStationaryTouchTarget() {
        for (String text : new String[]{longName, "مرحبا " + longName, "Next: مرحبا " + longName, "Short"}) {
            title.setText(text);
            layout(150);
            assertNull(title.getEllipsize());
            assertEquals(1, title.getLayout().getLineCount());
            // The legacy Robolectric StaticLayout reports a width of zero for mixed scripts.
            assertEquals(text, title.getLayout().getText().toString());
            assertEquals(0, title.getLayout().getEllipsisCount(0));
            assertEquals(!text.equals("Short"), title.getPaint().measureText(text) > 130);
            if (text.equals(longName)) assertTrue(title.getLayout().getLineWidth(0) > 130);
            title.draw(new Canvas());
            assertEquals(text, title.getText().toString());
            assertEquals(0, title.getScrollX());
            assertEquals(150, title.getWidth());
        }
    }

    @Test public void movingLineAdvancesInsideItsClipAndResetsWhenHidden() {
        class RecordingCanvas extends Canvas {
            float firstX = Float.NaN;
            @Override public void translate(float dx, float dy) {
                if (Float.isNaN(firstX)) firstX = dx;
                super.translate(dx, dy);
            }
        }
        controller.windowFocusChanged(true);
        // Robolectric leaves the window GONE even after dispatching focus.
        Object info = org.robolectric.util.ReflectionHelpers.getField(title, "mAttachInfo");
        org.robolectric.util.ReflectionHelpers.setField(info, "mWindowVisibility", View.VISIBLE);
        layout(150);
        assertTrue("focused", title.hasWindowFocus());
        assertTrue("shown", title.isShown());
        assertEquals("visibility", View.VISIBLE, title.getWindowVisibility());
        RecordingCanvas start = new RecordingCanvas();
        title.onDraw(start);
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(2600));
        RecordingCanvas moving = new RecordingCanvas();
        title.onDraw(moving);
        assertTrue(Float.isFinite(start.firstX));
        assertEquals(start.firstX - 24, moving.firstX, .1f);
        title.setVisibility(View.INVISIBLE);
        title.setVisibility(View.VISIBLE);
        RecordingCanvas restored = new RecordingCanvas();
        title.onDraw(restored);
        assertEquals(start.firstX, restored.firstX, .1f);
        assertEquals(150, title.getWidth());
        assertEquals(0, title.getScrollX());
    }

    @Test public void rightToLeftStartsAtTheRightEdgeAndMovesTowardsTheLeft() {
        for (int distance : new int[]{0, 12, 48}) {
            assertEquals(48 - distance, QueueTitleView.offsetFromLeft(48, -1, distance), .01f);
            assertEquals(distance, QueueTitleView.offsetFromLeft(48, 1, distance), .01f);
        }
    }

    @Test public void replacementResizeAndReshowRestartAtTheReadingEdge() {
        title.distance(48,1000);
        title.setText(longName+" 2");
        assertEquals(0, title.distance(48,3600), .01f);
        layout(180);
        assertEquals(0, title.distance(48,6200), .01f);
        title.setVisibility(View.GONE);
        title.setVisibility(View.VISIBLE);
        assertEquals(0, title.distance(48,8800), .01f);
    }

    @Test public void reducedAndSystemDisabledMotionKeepTheFullAccessibleText() {
        prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":true}");
        title.onWindowFocusChanged(true);
        assertEquals(TextUtils.TruncateAt.END, title.getEllipsize());
        assertEquals(longName, title.getText().toString());
        prefs.setProfileData(YourTubeAppearance.KEY,"{}");
        ShadowValueAnimator.setDurationScale(0f);
        title.onWindowFocusChanged(true);
        assertEquals(TextUtils.TruncateAt.END, title.getEllipsize());
        ShadowValueAnimator.setDurationScale(1f);
        title.onWindowFocusChanged(true);
        assertNull(title.getEllipsize());
    }
}
