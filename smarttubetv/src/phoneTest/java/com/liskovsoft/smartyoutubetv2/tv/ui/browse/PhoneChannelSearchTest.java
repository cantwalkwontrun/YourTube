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

    private static PhoneScreen subscriptions(){
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        PhoneScreen screen=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,host));
        screen.page=1;
        return screen;
    }

    private static void layoutStrip(PhoneChannelStrip strip){
        strip.measure(View.MeasureSpec.makeMeasureSpec(180,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(120,View.MeasureSpec.AT_MOST));
        strip.layout(0,0,strip.getMeasuredWidth(),strip.getMeasuredHeight());
    }

    @Test public void cachedRefreshKeepsLiveOffsetUntilAFilterIsApplied(){
        PhoneScreen screen=subscriptions();
        for(String title:new String[]{"Alpha","Beta","Gamma","Delta"})screen.subscriptions.add(channel(title));
        PhonePages.Page page=screen.pages.visit(1,"");
        page.channelOffset=42;
        screen.channelUi.renderChannels(page);
        layoutStrip(screen.channelStrip);
        assertEquals(42,screen.channelStrip.getScrollX());
        screen.channelStrip.scrollTo(63,0);
        screen.channelUi.renderChannels(page);
        screen.channelUi.renderChannels(page); // A second update can arrive before layout.
        layoutStrip(screen.channelStrip);
        assertEquals(63,screen.channelStrip.getScrollX());

        screen.channelStrip.scrollTo(84,0);
        screen.channelPanel.getChildAt(0).performClick();
        EditText input=screen.searchInput;
        screen.channelUi.renderChannels(page);
        layoutStrip(screen.channelStrip);
        assertSame(input,screen.searchInput);
        assertEquals(84,screen.channelStrip.getScrollX());

        input.setText("  ");
        screen.channelStrip.scrollTo(126,0);
        screen.channelUi.renderChannels(page);
        layoutStrip(screen.channelStrip);
        assertEquals(126,screen.channelStrip.getScrollX());

        input.setText("a");
        screen.channelUi.renderChannels(page);
        layoutStrip(screen.channelStrip);
        assertEquals(0,screen.channelStrip.getScrollX());
    }

    @Test public void emptySearchPreservesScrollAndClosingAFilterRestoresAllChannels(){
        PhoneScreen screen=subscriptions();
        for(String title:new String[]{"Alpha","Beta","Gamma","Delta"})screen.subscriptions.add(channel(title));
        screen.channelUi.renderChannels(screen.pages.visit(1,""));
        PhoneChannelStrip strip=screen.channelStrip;
        ViewGroup chips=(ViewGroup)strip.getChildAt(0);
        View search=screen.channelPanel.getChildAt(0);
        layoutStrip(strip);
        strip.scrollTo(84,0);
        assertEquals(84,strip.getScrollX());

        search.performClick();
        assertEquals(84,strip.getScrollX());
        search.performClick();
        assertEquals(84,strip.getScrollX());
        search.performClick();
        screen.searchInput.setText("delta");
        assertEquals(0,strip.getScrollX());
        assertEquals(View.GONE,chips.getChildAt(0).getVisibility());
        assertEquals(View.VISIBLE,chips.getChildAt(3).getVisibility());
        search.performClick();
        for(int i=0;i<chips.getChildCount();i++)assertEquals(View.VISIBLE,chips.getChildAt(i).getVisibility());

        strip.scrollTo(84,0);
        search.performClick();
        assertEquals(0,screen.searchInput.length());
        assertEquals(84,strip.getScrollX());
        screen.searchInput.setText("alpha");
        assertEquals(View.VISIBLE,chips.getChildAt(0).getVisibility());
        assertEquals(View.GONE,chips.getChildAt(3).getVisibility());
    }

    @Test public void refreshKeepsQueryAndRoutesEditsToNewChannels(){
        PhoneScreen screen=subscriptions();
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page page=pages.visit(1,"");
        List<MediaItem> channels=ReflectionHelpers.getField(screen,"subscriptions");
        ViewGroup panel=ReflectionHelpers.getField(screen,"channelPanel");
        channels.add(channel("Alpha"));
        screen.channelUi.renderChannels(page);
        panel.getChildAt(0).performClick();
        EditText input=ReflectionHelpers.getField(screen,"searchInput");
        input.setText("ALP");
        input.setSelection(1);
        HorizontalScrollView cached=ReflectionHelpers.getField(screen,"channelStrip");

        channels.add(channel("Beta"));
        screen.channelUi.renderChannels(page);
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
        assertNull(input.getTag());
        input.setText("no results");
        assertEquals(View.VISIBLE,refreshed.getVisibility());
        assertEquals(View.VISIBLE,chips.getChildAt(0).getVisibility());
        assertEquals(View.VISIBLE,chips.getChildAt(1).getVisibility());
    }
}
