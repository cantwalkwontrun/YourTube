package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionCategory;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu.SectionMenuPresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class)
public class SectionMenuSettingsTest {
    @Test public void sidebarMoveCommandsRespectEachDirectionIndependently() {
        Context host=RuntimeEnvironment.getApplication();
        MainUIData prefs=MainUIData.instance(host);
        long up=MainUIData.MENU_ITEM_MOVE_SECTION_UP, down=MainUIData.MENU_ITEM_MOVE_SECTION_DOWN;
        long original=ReflectionHelpers.getField(prefs,"mMenuItems");
        List<OptionCategory> rows=ReflectionHelpers.getField(AppDialogPresenter.instance(host),"mCategories");
        int start=rows.size();
        try {
            for(long enabled:new long[]{up,down,up|down,0}){
                // Use a fresh presenter for each combination, without writing profile settings.
                ReflectionHelpers.setField(prefs,"mMenuItems",(original & ~(up|down)) | enabled);
                SectionMenuPresenter menu=SectionMenuPresenter.instance(host);
                ReflectionHelpers.setField(menu,"mSection",new BrowseSection(MediaGroup.TYPE_SUBSCRIPTIONS,
                        "Subscriptions",BrowseSection.TYPE_GRID,-1));
                ReflectionHelpers.callInstanceMethod(menu,"appendMoveSectionButton");
                List<String> actual=new ArrayList<>();
                for(OptionCategory row:rows.subList(start,rows.size()))
                    actual.add(row.options.get(0).getTitle().toString());
                List<String> expected=new ArrayList<>();
                if((enabled & up)!=0)expected.add(host.getString(R.string.move_section_up));
                if((enabled & down)!=0)expected.add(host.getString(R.string.move_section_down));
                assertEquals("Move commands for mask "+enabled,expected,actual);
                rows.subList(start,rows.size()).clear();
            }
        } finally {
            rows.subList(start,rows.size()).clear();
            ReflectionHelpers.setField(prefs,"mMenuItems",original);
        }
    }

    @Test public void deliberatelySwappingSaveAndLaterSurvivesReloadAndImport() throws Exception {
        FeedOptions options=new FeedOptions(RuntimeEnvironment.getApplication());
        String custom="Next,Last,Save,Later,Channel,Queue,Sponsor,Original,Options";
        options.menu=custom;
        JSONObject saved=new JSONObject(options.snapshot().toString());
        assertEquals(4,saved.getInt("menuVersion"));
        assertEquals(custom,SettingsSchema.menu(saved));
        assertEquals(custom,SettingsSchema.normalise(saved).getString("menu"));

        // Earlier releases used that exact order as their default.
        JSONObject migrated=SettingsSchema.normalise(saved.put("menuVersion",3));
        // Ordinary orders remain readable by peers that support version 3.
        assertEquals(3,migrated.getInt("menuVersion"));
        assertEquals(FeedOptions.DEFAULT_MENU,migrated.getString("menu"));
    }
}
