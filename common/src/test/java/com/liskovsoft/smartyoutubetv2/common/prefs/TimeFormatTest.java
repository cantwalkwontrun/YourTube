package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.app.Application;
import android.content.Context;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class TimeFormatTest {
    @Test public void defaultIs24HoursAndExplicit12HoursSurvivesInitialisation() {
        Context context = RuntimeEnvironment.getApplication();
        GlobalPreferences preferences = GlobalPreferences.instance(context);
        GeneralData.initialiseTimeFormat(context);
        assertTrue(preferences.is24HourLocaleEnabled());
        preferences.set24HourLocaleEnabled(false);
        GeneralData.initialiseTimeFormat(context);
        assertFalse(preferences.is24HourLocaleEnabled());
        preferences.set24HourLocaleEnabled(true);
        GeneralData.initialiseTimeFormat(context);
        assertTrue(preferences.is24HourLocaleEnabled());
    }
}
