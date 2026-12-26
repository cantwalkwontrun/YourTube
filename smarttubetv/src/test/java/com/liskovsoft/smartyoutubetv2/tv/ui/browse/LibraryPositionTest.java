package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.widget.FrameLayout;
import android.widget.GridView;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class LibraryPositionTest {
    private YourTubeSurface surface;

    private GridView show(int id,String... ids) {
        BrowseSection section=new BrowseSection(id,"Library",BrowseSection.TYPE_GRID,-1);
        ReflectionHelpers.setField(surface.presenter,"mCurrentSection",section);
        Video[] videos=new Video[ids.length];
        for(int i=0;i<ids.length;i++) videos[i]=Video.from(ids[i]);
        VideoGroup group=VideoGroup.from(Arrays.asList(videos),section);
        group.setAction(VideoGroup.ACTION_REPLACE);
        surface.update(group);
        return ReflectionHelpers.getField(surface,"grid");
    }

    @Test public void subscriptionsFollowTheVideoWithoutUsingSharedOrDisabledPositions() {
        org.robolectric.android.controller.ActivityController<BrowseActivity> controller=Robolectric.buildActivity(BrowseActivity.class);
        BrowseActivity host=controller.get();
        host.getWindow().setContentView(new FrameLayout(host));
        controller.visible();
        surface=new YourTubeSurface(host,BrowsePresenter.instance(host),Collections::emptyList,pinned->{});
        GeneralData data=GeneralData.instance(host);
        int subscriptions=MediaGroup.TYPE_SUBSCRIPTIONS;
        try {
            surface.options.prefs.enableMultiProfiles(false);
            data.setRememberSubscriptionsPositionEnabled(true);
            data.setSelectedItem(subscriptions,Video.from("shared"));
            GridView grid=show(subscriptions,"first","second","shared");
            assertEquals(0,grid.getSelectedItemPosition());
            grid.getOnItemSelectedListener().onItemSelected(grid,null,1,1);
            show(MediaGroup.TYPE_HISTORY,"other");
            assertEquals(2,show(subscriptions,"first","shared","second").getSelectedItemPosition());
            surface.options.prefs.onAccountChanged(null);
            assertEquals(0,show(subscriptions,"first","shared","second").getSelectedItemPosition());
            data.setRememberSubscriptionsPositionEnabled(true);
            grid=ReflectionHelpers.getField(surface,"grid");
            grid.getOnItemSelectedListener().onItemSelected(grid,null,2,2);
            show(MediaGroup.TYPE_HISTORY,"other");
            data.setRememberSubscriptionsPositionEnabled(false);
            assertEquals(0,show(subscriptions,"first","second").getSelectedItemPosition());
            int pinned=731;
            data.setRememberPinnedPositionEnabled(true);
            grid=show(pinned,"first","second");
            grid.getOnItemSelectedListener().onItemSelected(grid,null,1,1);
            assertEquals(0,show(pinned+1,"first","second").getSelectedItemPosition());
            assertEquals(1,show(pinned,"first","second").getSelectedItemPosition());
        } finally {
            data.setRememberPinnedPositionEnabled(false);
            data.removeSelectedItem(subscriptions);
            surface.dispose();
        }
    }
}
