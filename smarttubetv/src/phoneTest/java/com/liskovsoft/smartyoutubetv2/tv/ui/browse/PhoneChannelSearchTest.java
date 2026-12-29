package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.List;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneChannelSearchTest {
    private static MediaItem channel(String title){
        Video video=Video.from("v0000000001");
        video.title=title;
        video.reloadPageKey=title;
        video.cardImageUrl=null;
        return SimpleMediaItem.from(video);
    }

    @Test public void refreshKeepsQueryAndRoutesEditsToNewChannels(){
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        PhoneScreen screen=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,host));
        ReflectionHelpers.setField(screen,"page",1);
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page page=pages.visit(1,"");
        List<MediaItem> channels=ReflectionHelpers.getField(screen,"subscriptions");
        ViewGroup panel=ReflectionHelpers.getField(screen,"channelPanel");
        channels.add(channel("Alpha"));
        ReflectionHelpers.callInstanceMethod(screen,"renderChannels",from(PhonePages.Page.class,page));
        panel.getChildAt(0).performClick();
        EditText input=ReflectionHelpers.getField(screen,"searchInput");
        input.setText("ALP");
        input.setSelection(1);
        HorizontalScrollView cached=ReflectionHelpers.getField(screen,"channelStrip");

        channels.add(channel("Beta"));
        ReflectionHelpers.callInstanceMethod(screen,"renderChannels",from(PhonePages.Page.class,page));
        HorizontalScrollView refreshed=ReflectionHelpers.getField(screen,"channelStrip");
        ViewGroup chips=(ViewGroup)refreshed.getChildAt(0);
        assertSame(input,ReflectionHelpers.getField(screen,"searchInput"));
        assertEquals("ALP",input.getText().toString());
        assertEquals(1,input.getSelectionStart());
        assertEquals(View.VISIBLE,chips.getChildAt(0).getVisibility());
        assertEquals(View.GONE,chips.getChildAt(1).getVisibility());

        input.setText("missing");
        assertEquals(View.GONE,refreshed.getVisibility());
        assertEquals(View.VISIBLE,cached.getVisibility());
        input.setText("beta");
        assertEquals(View.VISIBLE,refreshed.getVisibility());
        assertEquals(View.GONE,chips.getChildAt(0).getVisibility());
        assertEquals(View.VISIBLE,chips.getChildAt(1).getVisibility());
        panel.getChildAt(0).performClick();
        assertEquals(View.VISIBLE,chips.getChildAt(0).getVisibility());
        assertEquals(View.VISIBLE,chips.getChildAt(1).getVisibility());
    }
}
