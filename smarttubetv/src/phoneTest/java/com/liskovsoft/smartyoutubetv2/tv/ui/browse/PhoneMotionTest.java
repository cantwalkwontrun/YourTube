package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.animation.ValueAnimator;
import android.app.Application;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowValueAnimator;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public class PhoneMotionTest {
    private AppPrefs prefs;
    private String saved;
    private float systemScale;
    private View view;

    @Before public void enableMotion() {
        Application app=RuntimeEnvironment.getApplication();
        view=new View(app);
        prefs=AppPrefs.instance(app);
        saved=prefs.getProfileData(YourTubeAppearance.KEY);
        systemScale=ValueAnimator.getDurationScale();
        prefs.setProfileData(YourTubeAppearance.KEY,"{}");
        ShadowValueAnimator.setDurationScale(1f);
        assertTrue(YourTubeMotion.enabled(view));
    }

    @After public void restoreMotion() {
        view.animate().cancel();
        ShadowValueAnimator.setDurationScale(systemScale);
        prefs.setProfileData(YourTubeAppearance.KEY,saved);
    }

    @Test public void rebindingMidLiftDoesNotDimOrMoveThePageBackwards() {
        YourTubeMotion.enter(view,12);
        long full=view.animate().getDuration();
        view.setAlpha(.9f);
        view.setTranslationY(4f);
        YourTubeMotion.enter(view,12);
        assertEquals(.9f,view.getAlpha(),.001f);
        assertEquals(4f,view.getTranslationY(),.001f);
        assertTrue(view.animate().getDuration()<full);
    }

    @Test public void rapidSelectionKeepsTheVisibleScale() {
        view.setScaleX(.99f);
        view.setScaleY(.99f);
        YourTubeMotion.select(view);
        assertEquals(.99f,view.getScaleX(),.001f);
        assertEquals(.99f,view.getScaleY(),.001f);
    }

    @Test public void pageChangesReverseAndRapidTabSelectionLeavesNoOffset() {
        YourTubeMotion.page(view,32);
        assertEquals(32f,view.getTranslationX(),0f);
        YourTubeMotion.page(view,-28);
        assertEquals(-28f,view.getTranslationX(),0f);
        YourTubeMotion.page(view,0);
        assertEquals(0f,view.getTranslationX(),0f);
        assertTrue(view.getAlpha()<1f);
        prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":true}");
        YourTubeMotion.page(view,32);
        assertEquals(1f,view.getAlpha(),0f);
        assertEquals(0f,view.getTranslationX(),0f);
    }

    @Test public void sheetAlreadyAtRestFinishesOnceAndClearsInterruptedFade() {
        view.setAlpha(.8f);
        int[] calls={0};
        PhoneMotion.settle(view,0,150,()->calls[0]++);
        assertEquals(1,calls[0]);
        assertEquals(1f,view.getAlpha(),0f);
    }

    @Test public void turningMotionOffDuringDragRestoresThePlayerAndCommitsOnce() {
        Application app=RuntimeEnvironment.getApplication();
        android.widget.FrameLayout parent=new android.widget.FrameLayout(app);
        parent.addView(view);
        view.layout(0,0,360,200);
        View controls=new View(app),details=new View(app);
        int[] calls={0,0};
        PhoneCollapse transition=new PhoneCollapse(new View(app),view,controls,details,
                new android.graphics.Rect(100,500,280,600),()->calls[0]++,()->calls[1]++);
        transition.drag(120);
        assertTrue(view.getScaleX()<1f);
        prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":true}");
        transition.finish(true);
        transition.finish(true);
        assertArrayEquals(new int[]{1,1},calls);
        assertEquals(1f,view.getScaleX(),0f);
        assertEquals(0f,view.getTranslationY(),0f);
        assertEquals(1f,controls.getAlpha(),0f);
        assertEquals(1f,details.getAlpha(),0f);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1,parent.getChildCount());
    }

    @Test public void systemAndAppMotionSwitchesBothRestoreFinalValues() {
        for (boolean reduced:new boolean[]{false,true}) {
            ShadowValueAnimator.setDurationScale(reduced?1f:0f);
            prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":"+reduced+"}");
            assertFalse(YourTubeMotion.enabled(view));
            view.setAlpha(.8f);
            view.setTranslationY(8f);
            view.setScaleX(.97f);
            view.setScaleY(.97f);
            YourTubeMotion.enter(view,12);
            YourTubeMotion.select(view);
            assertEquals(1f,view.getAlpha(),0f);
            assertEquals(0f,view.getTranslationY(),0f);
            assertEquals(1f,view.getScaleX(),0f);
            assertEquals(1f,view.getScaleY(),0f);
        }
    }
}
