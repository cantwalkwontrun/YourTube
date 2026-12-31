package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.widget.TextView;
import static android.view.MotionEvent.ACTION_DOWN;
import static android.view.MotionEvent.ACTION_UP;
import static android.view.MotionEvent.ACTION_CANCEL;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class VideoTimestampsTest {
    private final TextView text=new TextView(RuntimeEnvironment.getApplication());

    private ClickableSpan[] links(){
        Spanned value=(Spanned)text.getText();
        return value.getSpans(0,value.length(),ClickableSpan.class);
    }

    @Test public void eachTimeSeeksIndependentlyAndOrdinaryTextIsNotClickable(){
        List<Long> seeks=new ArrayList<>();
        text.setText("8:02\nTrying to pull... 6:38 - 1:02:03, (0:00) 120:01");
        VideoTimestamps.bind(text,seeks::add);
        for(ClickableSpan link:links())link.onClick(text);
        assertEquals(Arrays.asList(482000L,398000L,3723000L,0L,7201000L),seeks);
        assertFalse(text.isClickable());
        assertFalse(text.isLongClickable());
    }

    @Test public void tapsOnlySeekOnLinksAndCancelDoesNotSeek(){
        List<Long> seeks=new ArrayList<>();
        text.setText("8:02\nordinary text");
        VideoTimestamps.bind(text,seeks::add);
        new android.widget.FrameLayout(text.getContext()).addView(text,480,-2);
        text.measure(android.view.View.MeasureSpec.makeMeasureSpec(480,android.view.View.MeasureSpec.EXACTLY),0);
        text.layout(0,0,480,text.getMeasuredHeight());
        android.text.Layout layout=text.getLayout();
        float x=layout.getLineLeft(0);
        float y=layout.getLineTop(0)+1;
        assertFalse(touch(ACTION_DOWN,x,layout.getLineTop(1)+1));
        assertFalse(touch(ACTION_DOWN,470,y));
        assertTrue(touch(ACTION_DOWN,x,y));
        touch(ACTION_CANCEL,x,y);
        touch(ACTION_UP,x,y);
        assertTrue(seeks.isEmpty());
        assertTrue(touch(ACTION_DOWN,x,y));
        assertTrue(touch(ACTION_UP,x,y));
        assertEquals(Arrays.asList(482000L),seeks);
    }

    private boolean touch(int action,float x,float y){
        android.view.MotionEvent event=android.view.MotionEvent.obtain(0,0,action,x,y,0);
        try{return text.dispatchTouchEvent(event);}
        finally{event.recycle();}
    }

    @Test public void malformedTimesRemainPlain(){
        text.setText("1:60 2:99:12 1:02:60 2:2:03 7:9 abc1:20 8:023");
        VideoTimestamps.bind(text,value->fail());
        assertNull(text.getMovementMethod());
    }

    @Test public void webAddressKeepsItsQueryAndDoesNotSeekInsideIt(){
        List<Long> seeks=new ArrayList<>();
        text.setText("https://example.org/?start=4:01&v=abc 8:02");
        VideoTimestamps.bind(text,seeks::add);
        assertEquals(2,links().length);
        links()[0].onClick(text);
        android.content.Intent open=org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertEquals(android.content.Intent.ACTION_VIEW,open.getAction());
        assertEquals("https://example.org/?start=4:01&v=abc",open.getDataString());
        assertTrue(seeks.isEmpty());
        links()[1].onClick(text);
        assertEquals(Arrays.asList(482000L),seeks);
    }

    @Test public void webLinksWorkWithoutAPlayer(){
        text.setText("www.example.org and https://youtu.be/abcdefghijk?t=12");
        VideoTimestamps.bind(text,null);
        assertEquals(2,links().length);
        assertTrue(links()[0] instanceof URLSpan);
        assertEquals("https://youtu.be/abcdefghijk?t=12",((URLSpan)links()[1]).getURL());
    }

    @Test public void childModeBlocksEvenPreviouslyBoundLinksButAllowsSeeking(){
        com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData general=
                com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(text.getContext());
        List<Long> seeks=new ArrayList<>();
        text.setText("https://example.org 6:38");
        VideoTimestamps.bind(text,seeks::add);
        ClickableSpan old=links()[0];
        try{
            assertTrue(general.setSettingsPassword("test"));
            assertTrue(general.setChildModeEnabled(true));
            old.onClick(text);
            assertNull(org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity());
            text.setText("https://example.org 6:38");
            VideoTimestamps.bind(text,seeks::add);
            assertEquals(1,links().length);
            links()[0].onClick(text);
            assertEquals(Arrays.asList(398000L),seeks);
        }finally{
            general.setChildModeEnabled(false);
            general.setSettingsPassword(null);
        }
    }

    @Test public void existingLinksKeepTheirOwnActions(){
        SpannableString message=new SpannableString("1:30 and 2:30");
        URLSpan url=new URLSpan("https://example.org");
        message.setSpan(url,0,4,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setText(message);
        List<Long> seeks=new ArrayList<>();
        VideoTimestamps.bind(text,seeks::add);
        assertEquals(2,links().length);
        assertSame(url,links()[0]);
        links()[1].onClick(text);
        assertEquals(Arrays.asList(150000L),seeks);
    }

    @Test public void localTapChecksDurationAndVideoAtClickTime(){
        Video video=new Video();
        video.videoId="abcdefghijk";
        List<Long> seeks=new ArrayList<>();
        PlaybackPresenter presenter=PlaybackPresenter.instance(text.getContext());
        PlaybackView original=presenter.getPlayer();
        PlaybackView player=(PlaybackView)Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class[]{PlaybackView.class},(proxy,method,args)->{
                    switch(method.getName()){
                        case "getVideo":return video;
                        case "getDurationMs":return 483000L;
                        case "setPositionMs":seeks.add((Long)args[0]);break;
                    }
                    if(method.getReturnType()==boolean.class)return false;
                    if(method.getReturnType()==int.class)return 0;
                    return null;
                });
        try{
            presenter.setView(player);
            text.setText("8:02 8:03 9:00");
            VideoTimestamps.bind(text,VideoTimestamps.local(text.getContext()));
            for(ClickableSpan link:links())link.onClick(text);
            video.videoId="other";
            links()[0].onClick(text);
            assertEquals(Arrays.asList(482000L),seeks);
        }finally{
            presenter.setView(original);
        }
    }
}
