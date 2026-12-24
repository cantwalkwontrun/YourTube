package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.text.SpannableString;
import android.text.style.ImageSpan;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.common.R.string;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class SettingsIconsTest {
    @Test @Config(qualifiers="de") public void translatedAccountActionsUseTheirOwnIcons(){
        Application app=RuntimeEnvironment.getApplication();
        assertEquals(R.drawable.yt_person_plus,SettingsIcons.preference(app,app.getText(string.dialog_add_account)));
        assertEquals(R.drawable.yt_person_minus,SettingsIcons.preference(app,app.getText(string.dialog_remove_account)));
        assertEquals(R.drawable.yt_pref_lock,SettingsIcons.preference(app,app.getText(string.protect_account_with_password)));
        assertEquals(R.drawable.yt_person_plus,SettingsIcons.preference(app,"Sign in to YouTube"));
    }

    @Test @Config(qualifiers="de") public void translatedHistoryAndPlaybackUseDedicatedIcons(){
        Application app=RuntimeEnvironment.getApplication();
        String background=app.getString(string.category_background_playback);
        assertEquals(R.drawable.yt_pref_background,SettingsIcons.preference(app,background));
        assertEquals(R.drawable.yt_pref_history,SettingsIcons.preference(app,app.getText(string.header_history)));
        assertEquals(R.drawable.yt_pref_language,SettingsIcons.preference(app,app.getText(string.network_settings)));
        assertEquals(R.drawable.yt_pref_user,SettingsIcons.preference(app,app.getText(string.auto_history)));
        assertEquals(R.drawable.yt_pref_history_on,SettingsIcons.preference(app,app.getText(string.enable_history)));
        assertEquals(R.drawable.yt_pref_history_off,SettingsIcons.preference(app,app.getText(string.disable_history)));
        String shortcut=" ("+app.getString(string.pressing_home_back)+")";
        assertEquals(R.drawable.yt_pref_mini,SettingsIcons.preference(app,app.getString(string.option_background_playback_pip)+shortcut));
        assertEquals(R.drawable.yt_pref_volume,SettingsIcons.preference(app,app.getString(string.option_background_playback_only_audio)+shortcut));
        String off=app.getString(string.option_background_playback_off);
        assertEquals(R.drawable.yt_action_block,SettingsIcons.choiceIcon(app,background,off));
        assertEquals(0,SettingsIcons.choiceIcon(app,"Other",off));
    }

    @Test public void existingImagesArePreservedAndUnknownPreferencesStillHaveAnIcon(){
        Application app=RuntimeEnvironment.getApplication();
        TextView row=new TextView(app);
        SpannableString profile=new SpannableString("  Profile");
        profile.setSpan(new ImageSpan(app,R.drawable.yt_pref_user),0,1,0);
        SettingsIcons.attach(row,profile,21,12);
        assertNull(row.getCompoundDrawablesRelative()[0]);
        SettingsIcons.attach(row,"Custom preset",21,12);
        android.graphics.drawable.Drawable icon=row.getCompoundDrawablesRelative()[0];
        assertNotNull(icon);
        SettingsIcons.attach(row,"Sign in",21,12);
        assertSame(icon,row.getCompoundDrawablesRelative()[0]);
        assertEquals(0,MenuIcons.resolve(app,"Custom preset"));
    }
}
