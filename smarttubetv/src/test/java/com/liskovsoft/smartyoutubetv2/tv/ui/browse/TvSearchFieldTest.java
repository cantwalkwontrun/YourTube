package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import androidx.leanback.widget.SearchBar;
import androidx.leanback.widget.SearchEditText;
import com.liskovsoft.smartyoutubetv2.tv.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, qualifiers="w960dp-h540dp-land-mdpi")
public class TvSearchFieldTest {
    @Test public void fullSearchUsesTheWholeFieldForFocus(){
        check(androidx.leanback.R.layout.lb_search_fragment,true);
    }

    @Test @Config(qualifiers="w1280dp-h720dp-land-mdpi")
    public void channelSearchWithoutVoiceUsesTheWholeFieldForFocus(){
        check(R.layout.channel_header,false);
    }

    @Test public void narrowSearchLeavesBothActionsReachable(){
        check(androidx.leanback.R.layout.lb_search_fragment,true,640);
    }

    @Test public void narrowChannelSearchLeavesBothActionsReachable(){
        check(R.layout.channel_header,false,640);
    }

    private void check(int layout,boolean voice){
        check(layout,voice,0);
    }

    private void check(int layout,boolean voice,int frameWidth){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        host.setContentView(layout);
        SearchBar bar=host.findViewById(R.id.lb_search_bar);
        SearchEditText input=bar.findViewById(R.id.lb_search_text_editor);
        ViewGroup pill=bar.findViewById(R.id.lb_search_bar_items);
        View mic=bar.findViewById(R.id.lb_search_bar_speech_orb);
        View settings=bar.findViewById(R.id.search_settings_orb);
        View submit=bar.findViewById(R.id.lb_search_bar_search_orb);
        bar.setVoiceEnabled(voice);
        View frame=host.findViewById(R.id.lb_search_frame);
        int width=frameWidth>0?frameWidth:host.getResources().getDisplayMetrics().widthPixels;
        frame.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(180,View.MeasureSpec.EXACTLY));
        frame.layout(0,0,width,frame.getMeasuredHeight());
        assertTrue(pill.getHeight()>0);
        assertEquals(pill.getHeight(),input.getHeight());
        assertEquals(pill.getWidth(),input.getWidth());
        assertEquals(Gravity.CENTER_VERTICAL,input.getGravity() & Gravity.VERTICAL_GRAVITY_MASK);
        assertEquals(input.getPaddingStart(),input.getPaddingEnd());
        assertTrue(input.getPaddingStart()>0);
        Rect bounds=new Rect();
        pill.getDrawingRect(bounds);
        bar.offsetDescendantRectToMyCoords(pill,bounds);
        int gap=bar.getResources().getDimensionPixelSize(R.dimen.search_bar_right_items_margin);
        int preferred=bar.getResources().getDimensionPixelSize(R.dimen.lb_search_bar_items_width);
        assertTrue(bounds.width()>input.getPaddingStart()+input.getPaddingEnd());
        if(voice)assertTrue(mic.getRight()<=bounds.left);
        assertEquals(Math.min(preferred,settings.getLeft()-gap-bounds.left),bounds.width());
        assertTrue(settings.getRight()<=submit.getLeft());
        assertEquals(EditorInfo.IME_ACTION_SEARCH,input.getImeOptions() & EditorInfo.IME_MASK_ACTION);
        if(voice)assertTrue(mic.requestFocus());
        else assertEquals(View.GONE,mic.getVisibility());
        assertTrue(input.requestFocus());
        FocusFinder focus=FocusFinder.getInstance();
        assertSame(settings,focus.findNextFocus(bar,input,View.FOCUS_RIGHT));
        assertSame(submit,focus.findNextFocus(bar,settings,View.FOCUS_RIGHT));
        assertSame(settings,focus.findNextFocus(bar,submit,View.FOCUS_LEFT));
        assertSame(input,focus.findNextFocus(bar,settings,View.FOCUS_LEFT));
        if(voice)assertSame(mic,focus.findNextFocus(bar,input,View.FOCUS_LEFT));
        input.setText("A long search query that extends past the end of the field");
        Drawable focused=input.getBackground().getCurrent();
        assertTrue(settings.requestFocus());
        assertNotSame(focused,input.getBackground().getCurrent());
        assertTrue(submit.requestFocus());
        assertTrue(input.requestFocus());
        assertSame(focused,input.getBackground().getCurrent());
        host.finish();
    }
}
