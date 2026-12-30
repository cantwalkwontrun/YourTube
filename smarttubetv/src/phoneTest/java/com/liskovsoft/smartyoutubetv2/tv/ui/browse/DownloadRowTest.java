package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.widget.CheckBox;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneDownloads.Order.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class DownloadRowTest {
    @Test public void recycledRowOpensLatestCopyAndRejectsDifferentVideo(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        Video first=Video.from("abcdefghij1"),next=Video.from("abcdefghij1");
        DownloadRow row=new DownloadRow(host,first,MANUAL,null,false,true);
        Video[] opened=new Video[2];
        row.actions(video->opened[0]=video,video->opened[1]=video);
        assertTrue(row.rebind(next,MANUAL,null,false,true));
        assertFalse(row.rebind(Video.from("abcdefghij2"),MANUAL,null,false,true));
        assertTrue(row.performClick());
        assertTrue(row.performLongClick());
        assertSame(next,opened[0]);
        assertSame(next,opened[1]);
    }

    @Test public void changedSizeSelectionOrOrderNeedsFreshControls(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        Video v=Video.from("abcdefghij1");
        DownloadRow row=new DownloadRow(host,v,SIZE,123L,false,true);
        assertTrue(row.rebind(v,SIZE,123L,false,true));
        assertFalse(row.rebind(v,SIZE,124L,false,true));
        assertFalse(row.rebind(v,SIZE,123L,true,true));
        assertFalse(row.rebind(v,MANUAL,123L,false,true));
        assertFalse(row.rebind(v,SIZE,123L,false,false));
    }

    @Test public void recoveredChannelRequiresAFreshSponsorBadgeInBothModes(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        Video first=Video.from("abcdefghij1"),recovered=Video.from("abcdefghij1");
        recovered.channelId="UCabcdefghijklmnopqrstuv";
        for(boolean selecting:new boolean[]{false,true}){
            DownloadRow row=new DownloadRow(host,first,MANUAL,null,selecting,true);
            assertFalse(row.rebind(recovered,MANUAL,null,selecting,true));
            assertSame(first,row.video());
        }
    }

    @Test public void selectionSurvivesARefreshAndStillTogglesTheSameId(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        Video first=Video.from("abcdefghij1"),next=Video.from("abcdefghij1");
        DownloadRow row=new DownloadRow(host,first,MANUAL,null,true,true);
        java.util.List<Boolean> changes=new java.util.ArrayList<>();
        row.selection(false,changes::add);
        assertTrue(row.performClick());
        CheckBox check=(CheckBox)row.getChildAt(0);
        assertTrue(check.isChecked());
        assertTrue(row.rebind(next,MANUAL,null,true,true));
        assertSame(next,row.video());
        assertTrue(check.isChecked());
        assertFalse(row.rebind(next,MANUAL,null,false,true));
        assertFalse(row.rebind(Video.from("abcdefghij2"),MANUAL,null,true,true));
        assertTrue(row.performLongClick());
        assertFalse(check.isChecked());
        assertEquals(java.util.Arrays.asList(true,false),changes);
    }

    @Test public void equivalentSearchEditsKeepRowsButSnapshotsStillRefresh() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.getWindow().setContentView(new android.widget.FrameLayout(host));
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(host);
        java.lang.reflect.Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        PhoneScreen screen=ctor.newInstance(host);
        screen.page=PhoneTabs.DOWNLOADS;
        screen.first=false;
        PhoneDownloadPage page=screen.downloadPageUi;
        page.downloadsToolbar();
        page.renderDownloads();
        java.util.ArrayList<View> buttons=new java.util.ArrayList<>();
        screen.header.findViewsWithText(buttons,"Search downloads",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertEquals(1,buttons.size());
        buttons.get(0).performClick();
        View initial=screen.feed.getChildAt(0);
        screen.searchInput.setText("  ");
        assertSame(initial,screen.feed.getChildAt(0));
        screen.searchInput.setText("Music");
        View filtered=screen.feed.getChildAt(0);
        assertNotSame(initial,filtered);
        screen.searchInput.setText("  MUSIC ");
        assertSame(filtered,screen.feed.getChildAt(0));
        Video saved=Video.from("abcdefghij1");
        saved.author="Music channel";
        saved.title="First";
        saved.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
        screen.downloads.add(saved);
        page.renderDownloads();
        assertNotNull(screen.feed.findViewWithTag(saved.videoId));
        screen.searchInput.setText("other");
        assertNull(screen.feed.findViewWithTag(saved.videoId));
        screen.searchInput.setText("");
        assertNotNull(screen.feed.findViewWithTag(saved.videoId));
    }
}
