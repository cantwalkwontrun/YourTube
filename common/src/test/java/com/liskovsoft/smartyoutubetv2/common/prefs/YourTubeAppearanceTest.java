package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.app.Activity;
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class YourTubeAppearanceTest {
    @Test public void oldAndMalformedSettingsHaveUsableDefaults() {
        for (String json : new String[]{null, "{}", "invalid", "{\"text\":100,\"layout\":-4}"}) {
            YourTubeAppearance display = new YourTubeAppearance(json);
            assertEquals(1f, YourTubeAppearance.font(display.text), 0f);
            assertEquals(0, display.layout);
            assertFalse(display.highContrast);
            assertFalse(display.reduceMotion);
        }
    }

    @Test public void reducedMotionClearsExistingEffects() {
        ActivityController<Activity> host = Robolectric.buildActivity(Activity.class).setup();
        Activity activity = host.get();
        AppPrefs prefs = AppPrefs.instance(activity);
        prefs.setProfileData(YourTubeAppearance.KEY, "{}");
        assertEquals("{}",prefs.getProfileData(YourTubeAppearance.KEY));
        View view = new View(activity);
        YourTubeMotion.responsive(view, true);
        view.setAlpha(.5f);
        view.setTranslationY(6);
        view.setScaleX(.95f);
        view.setScaleY(.95f);
        prefs.setProfileData(YourTubeAppearance.KEY, "{\"reduceMotion\":true,\"highContrast\":true,\"text\":3}");
        assertTrue(String.valueOf(prefs.getProfileData(YourTubeAppearance.KEY)), YourTubeAppearance.get(activity).highContrast);
        assertEquals(1.3f, YourTubeAppearance.font(YourTubeAppearance.get(activity).text), 0f);
        YourTubeMotion.enter(view, 10);
        YourTubeMotion.responsive(view, true);
        YourTubeMotion.select(view);
        assertEquals(1f, view.getAlpha(), 0f);
        assertEquals(0f, view.getTranslationY(), 0f);
        assertEquals(1f, view.getScaleX(), 0f);
        assertEquals(1f, view.getScaleY(), 0f);
        assertNull(view.getStateListAnimator());
        host.pause().stop().destroy();
    }

    @Test public void dismissedDialogIgnoresDuplicateConfirmation() {
        ActivityController<Activity> host = Robolectric.buildActivity(Activity.class).setup();
        int[] confirmations = {0};
        YourTubeDialog dialog = new YourTubeDialog.Builder(host.get())
                .setPositiveButton("Submit", (d,i) -> confirmations[0]++).show();
        Button submit = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        submit.performClick();
        submit.performClick();
        assertEquals(1, confirmations[0]);
        // Editable dialogs can replace the default listener with one that validates before closing.
        dialog.show();
        submit.setOnClickListener(v -> {
            confirmations[0]++;
            dialog.dismiss();
        });
        submit.performClick();
        submit.performClick();
        assertEquals(2, confirmations[0]);
        host.pause().stop().destroy();
    }

    @Test public void initialFocusDoesNotChangeTheSelectedChoice() {
        ActivityController<Activity> host = Robolectric.buildActivity(Activity.class).setup();
        int[] choice = {-1};
        YourTubeDialog dialog = new YourTubeDialog.Builder(host.get())
                .setItems(new String[]{"First", "Second", "Third"}, (d,i) -> choice[0] = i)
                .setSelectedIndex(1).setInitialFocus(2).show();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Button focus = (Button) dialog.getCurrentFocus();
        assertEquals("Third", focus.getText().toString());
        assertFalse(focus.isSelected());
        assertEquals(-1, choice[0]);
        focus.performClick();
        assertEquals(2, choice[0]);
        host.pause().stop().destroy();
    }

    @Test public void fieldStylingKeepsFocusCallbacksWithoutSimulatingFocus() {
        ActivityController<Activity> host = Robolectric.buildActivity(Activity.class).setup();
        EditText field = new EditText(host.get());
        StringBuilder events = new StringBuilder();
        field.setOnFocusChangeListener((v,focused) -> events.append(focused ? "+" : "-"));
        new YourTubeDialog.Builder(host.get()).setView(field).create();
        assertEquals("", events.toString());
        field.getOnFocusChangeListener().onFocusChange(field, true);
        field.getOnFocusChangeListener().onFocusChange(field, false);
        assertEquals("+-", events.toString());
        host.pause().stop().destroy();
    }

    @Test public void largeTextAllowsFooterGrowthAndReducedMotionDisablesWindowAnimation() {
        ActivityController<Activity> host = Robolectric.buildActivity(Activity.class).setup();
        AppPrefs.instance(host.get()).setProfileData(YourTubeAppearance.KEY,
                "{\"reduceMotion\":true,\"text\":3}");
        YourTubeDialog dialog = new YourTubeDialog.Builder(host.get())
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Use the current playback position", null).show();
        Button button = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        assertEquals(ViewGroup.LayoutParams.WRAP_CONTENT, button.getLayoutParams().height);
        assertTrue(button.getMinimumHeight() > 0);
        assertEquals(2, button.getMaxLines());
        assertEquals(0, dialog.getWindow().getAttributes().windowAnimations);
        dialog.dismiss();
        host.pause().stop().destroy();
    }

    @Test public void cancelDoesNotConfirmChanges() {
        ActivityController<Activity> host = Robolectric.buildActivity(Activity.class).setup();
        YourTubeDialog dialog = new YourTubeDialog.Builder(host.get())
                .setTitle("Remove item").setMessage("Keep the existing choice?")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Remove",(d,i)->fail("Removal was not chosen")).show();
        Button cancel = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        assertTrue(cancel.isFocusable());
        assertTrue(cancel.performClick());
        assertFalse(dialog.isShowing());
        host.pause().stop().destroy();
    }
}
