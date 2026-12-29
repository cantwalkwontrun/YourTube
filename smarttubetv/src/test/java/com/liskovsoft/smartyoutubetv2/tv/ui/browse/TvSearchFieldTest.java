package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.leanback.widget.SearchBar;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.SearchTagsProvider;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard.Tag;
import com.liskovsoft.smartyoutubetv2.tv.adapter.vineyard.TagAdapter;
import androidx.leanback.widget.SearchEditText;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.SearchTagsActivity;
import com.liskovsoft.smartyoutubetv2.tv.ui.search.tags.SearchTagsFragment;
import org.robolectric.util.ReflectionHelpers;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, qualifiers="w960dp-h540dp-land-mdpi")
public class TvSearchFieldTest {
    public static class VoiceHost extends SearchTagsActivity {
        int request;
        @Override public void startActivityForResult(Intent intent, int request, Bundle options) {
            this.request = request;
        }
        void deliver(int request, int status, Intent data) {
            onActivityResult(request, status, data);
        }
    }

    @Test @SuppressWarnings("deprecation")
    public void externalSpeechOnlyCompletesTheCurrentRequestOnce() {
        VoiceHost host = Robolectric.buildActivity(VoiceHost.class).get();
        host.setContentView(androidx.leanback.R.layout.lb_search_fragment);
        SearchBar bar = host.findViewById(R.id.lb_search_bar);
        SearchEditText input = bar.findViewById(R.id.lb_search_text_editor);
        bar.setVoiceEnabled(true);
        java.util.List<Intent> accepted = new java.util.ArrayList<>();
        bar.setSpeechRecognitionCallback(() -> host.startVoiceSearch(new Intent(), bar, accepted::add));

        bar.startRecognition();
        bar.setSearchQuery("typed");
        host.deliver(host.request, Activity.RESULT_OK, new Intent());
        assertTrue(accepted.isEmpty());
        assertEquals("typed", input.getText().toString());

        bar.startRecognition();
        int old = host.request;
        bar.stopRecognition();
        bar.startRecognition();
        int current = host.request;
        assertNotEquals(old, current);
        host.deliver(old, Activity.RESULT_OK, new Intent());
        assertTrue(accepted.isEmpty());
        assertTrue(bar.isRecognizing());
        Intent transcript = new Intent();
        host.deliver(current, Activity.RESULT_OK, transcript);
        host.deliver(current, Activity.RESULT_OK, new Intent());
        assertEquals(java.util.Collections.singletonList(transcript), accepted);
        assertFalse(bar.isRecognizing());

        bar.startRecognition();
        host.deliver(host.request, Activity.RESULT_CANCELED, null);
        assertFalse(bar.isRecognizing());
        assertEquals("typed", input.getText().toString());
        assertEquals(1, accepted.size());
    }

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

    @Test public void lateSuggestionsCannotRestoreClearedHistoryOrReplaceNewerResults(){
        FragmentActivity host=Robolectric.buildActivity(FragmentActivity.class).setup().get();
        // Use the host of a blank fragment so the live search presenter never starts.
        Fragment attached=new Fragment();
        host.getSupportFragmentManager().beginTransaction().add(attached,"empty").commitNow();
        java.util.List<SearchTagsProvider.ResultsCallback> requests=new java.util.ArrayList<>();
        class Search extends SearchTagsFragment {
            void query(String value){loadSearchTags(value);}
            void prepare(){setSearchTagsProvider((query,callback)->requests.add(callback));}
        }
        Search fragment=new Search();
        ReflectionHelpers.setField(fragment,"mHost",ReflectionHelpers.getField(attached,"mHost"));
        ReflectionHelpers.setField(fragment,"mAdded",true);
        ReflectionHelpers.setField(fragment,"mResultsAdapter",new androidx.leanback.widget.ArrayObjectAdapter());
        TagAdapter suggestions=new TagAdapter(host,"");
        ReflectionHelpers.setField(fragment,"mSearchTagsAdapter",suggestions);
        fragment.prepare();
        fragment.query("");
        fragment.clearSearchTags();
        requests.get(0).onResults(java.util.Collections.singletonList(new Tag("deleted")));
        assertEquals(0,fragment.getResultsAdapter().size());
        fragment.query("a");
        fragment.query("ab");
        requests.get(2).onResults(java.util.Collections.singletonList(new Tag("abc")));
        requests.get(1).onResults(java.util.Collections.singletonList(new Tag("apple")));
        assertEquals(1,fragment.getResultsAdapter().size());
        assertEquals(1,suggestions.size());
        assertEquals("abc",((Tag)suggestions.get(0)).tag);
        fragment.clearSearchTags();
        assertEquals(0,fragment.getResultsAdapter().size());
        assertEquals(0,suggestions.size());
    }

    @Test public void emptyResultsDoNotSkipSettingsOnLeft(){
        // Attach only the search controls so no suggestions or network tasks can run.
        SearchTagsActivity host=Robolectric.buildActivity(SearchTagsActivity.class).get();
        host.setContentView(androidx.leanback.R.layout.lb_search_fragment);
        SearchBar bar=host.findViewById(R.id.lb_search_bar);
        View submit=bar.findViewById(R.id.lb_search_bar_search_orb);
        View settings=bar.findViewById(R.id.search_settings_orb);
        SearchTagsFragment fragment=new SearchTagsFragment();
        ReflectionHelpers.setField(host,"mFragment",fragment);
        ReflectionHelpers.setField(fragment,"mResultsAdapter",new androidx.leanback.widget.ArrayObjectAdapter());
        ReflectionHelpers.setField(fragment,"mSearchTextEditor",bar.findViewById(R.id.lb_search_text_editor));
        bar.measure(View.MeasureSpec.makeMeasureSpec(960,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(180,View.MeasureSpec.AT_MOST));
        bar.layout(0,0,960,bar.getMeasuredHeight());
        assertTrue(submit.requestFocus());
        KeyEvent left=new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_LEFT);
        assertFalse(host.onKeyDown(left.getKeyCode(),left));
        assertSame(submit,bar.findFocus());
        assertSame(settings,FocusFinder.getInstance().findNextFocus(bar,bar.findFocus(),View.FOCUS_LEFT));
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
