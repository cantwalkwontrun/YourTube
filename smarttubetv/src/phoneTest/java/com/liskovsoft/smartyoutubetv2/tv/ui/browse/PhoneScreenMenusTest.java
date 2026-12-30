package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.view.View;
import android.widget.LinearLayout;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import java.util.ArrayList;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneScreenMenusTest {
    private PhoneScreen screen;
    private Dialog dialog;
    private int actions,parents;

    @Before public void setup(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        GlobalPreferences.instance(host);
        screen=ReflectionHelpers.callConstructor(PhoneScreen.class,
                ReflectionHelpers.ClassParameter.from(Activity.class,host));
    }

    @After public void close(){
        if(dialog!=null)dialog.dismiss();
    }

    private View open(){
        screen.menus.menu(null,new String[]{"Share"},-1,null,0,()->parents++,i->actions++);
        dialog=ShadowDialog.getLatestDialog();
        ArrayList<View> rows=new ArrayList<>();
        dialog.getWindow().getDecorView().findViewsWithText(rows,"Share",View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1,rows.size());
        return rows.get(0);
    }

    @Test public void currentMenuWorksBeforeScreenAttachment(){
        assertFalse(screen.isAttachedToWindow());
        assertTrue(open().performClick());
        assertEquals(1,actions);
        open();
        dialog.onBackPressed();
        assertEquals(1,parents);
    }

    @Test public void rebindingToCurrentAccountDoesNotAuthorizePreviousRows(){
        screen.owner="previous-profile";
        View row=open();
        screen.owner=screen.sessionOwner();
        assertTrue(row.performClick());
        assertEquals(0,actions);
        assertTrue(open().performClick());
        assertEquals(1,actions);
    }

    @Test public void detachedScreenCannotDispatchPreviouslyVisibleRows(){
        screen.host.setContentView(screen);
        assertTrue(screen.isAttachedToWindow());
        View row=open();
        screen.host.setContentView(new View(screen.host));
        assertFalse(screen.isAttachedToWindow());
        assertTrue(row.performClick());
        assertEquals(0,actions);
    }

    @Test public void lockBlocksBackNavigationIntoThePreviousMenu(){
        open();
        screen.lockPanel=new LinearLayout(screen.host);
        dialog.onBackPressed();
        assertFalse(dialog.isShowing());
        assertEquals(0,parents);
    }

    @Test public void childModeInvalidatesExistingRowsButAllowsFreshChoices(){
        GeneralData general=GeneralData.instance(screen.host);
        try{
            assertTrue(general.setSettingsPassword("mock"));
            View row=open();
            assertTrue(general.setChildModeEnabled(true));
            assertTrue(row.performClick());
            assertEquals(0,actions);
            assertTrue(open().performClick());
            assertEquals(1,actions);
        }finally{
            general.setChildModeEnabled(false);
            general.setSettingsPassword(null);
        }
    }
}
