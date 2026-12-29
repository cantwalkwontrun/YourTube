package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneProfileTest {
    @Test public void miniControlsStayOnscreenAboveAnExpandedQueue(){
        Activity host=Robolectric.buildActivity(Activity.class).get();
        PhoneMini mini=new PhoneMini(host,()->{});
        for(boolean top:new boolean[]{true,false}){
            ReflectionHelpers.setField(mini,"top",top);
            for(int height:new int[]{70,280,740}){
                Rect target=mini.destination(640,height,52,244);
                assertTrue(target.top>=0 && target.bottom<=height);
            }
        }
    }

    @Test public void extraHomeShelfKeepsBoundCardAndQueuesOnlyNewRows(){
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        PhoneScreen screen=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,host));
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        pages.visit(0,"");
        ReflectionHelpers.setField(screen,"page",0);
        ReflectionHelpers.setField(screen,"query","");
        java.util.List<com.liskovsoft.smartyoutubetv2.common.app.models.data.Video> videos=ReflectionHelpers.getField(screen,"videos");
        java.util.List<com.liskovsoft.smartyoutubetv2.common.app.models.data.Video> visible=ReflectionHelpers.getField(screen,"visibleFeed");
        for(int i=0;i<3;i++){
            com.liskovsoft.smartyoutubetv2.common.app.models.data.Video video=com.liskovsoft.smartyoutubetv2.common.app.models.data.Video.from("abcdefghij"+i);
            video.title="Video "+i;
            videos.add(video);
        }
        visible.add(videos.get(0));
        LinearLayout feed=ReflectionHelpers.getField(screen,"feed");
        View original=new View(host);
        feed.addView(original);
        ReflectionHelpers.setField(screen,"renderedEnd",1);
        ReflectionHelpers.callInstanceMethod(screen,"appendHomeShelf",from(int.class,1));
        assertSame(original,feed.getChildAt(0));
        java.util.Collection<?> pending=ReflectionHelpers.getField(screen,"pendingCards");
        assertEquals(2,pending.size());
        assertEquals(3,visible.size());
    }

    @Test public void backReservesThePreviousRailHeightsWhileCardsAreLoading(){
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        PhoneScreen screen=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,host));
        PhonePages pages=ReflectionHelpers.getField(screen,"pages");
        PhonePages.Page profile=pages.visit(PhoneTabs.PROFILE,"");
        profile.profileHistoryHeight=147;
        profile.profileListsHeight=127;
        PhonePages.Page history=pages.fromProfile(3);
        pages.visit(HistorySearch.PAGE,"saved video");
        assertSame(history,pages.back(3));
        assertSame(profile,pages.back(0));
        LinearLayout recent=ReflectionHelpers.callInstanceMethod(screen,"profileSection",
                from(String.class,"History"),from(int.class,3));
        LinearLayout lists=ReflectionHelpers.callInstanceMethod(screen,"profileSection",
                from(String.class,"Playlists"),from(int.class,2));
        assertEquals(147,recent.getMinimumHeight());
        assertEquals(127,lists.getMinimumHeight());
        assertFalse(pages.hasParent());
    }

    @Test public void profileRailsScrollWithoutChangingTabsAndOfferViewAll(){
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        PhoneScreen screen=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,host));
        ReflectionHelpers.setField(screen,"navigation",new PhoneTabs("0,12,3"));
        ReflectionHelpers.setField(screen,"page",PhoneTabs.PROFILE);
        HomePull pull=ReflectionHelpers.getField(screen,"pull");
        for(String title:new String[]{"History","Playlists"}){
            LinearLayout cards=ReflectionHelpers.callInstanceMethod(screen,"profileSection",
                    from(String.class,title),from(int.class,title.equals("History")?3:2));
            HorizontalScrollView rail=(HorizontalScrollView)cards.getParent();
            int[] opens={0};
            for(int i=0;i<6;i++){
                View card=new View(host);
                card.setOnClickListener(v->opens[0]++);
                cards.addView(card,168,100);
            }
            pull.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));
            pull.layout(0,0,360,600);
            Rect bounds=new Rect(0,0,rail.getWidth(),rail.getHeight());
            pull.offsetDescendantRectToMyCoords(rail,bounds);
            int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP};
            for(int i=0;i<actions.length;i++){
                MotionEvent event=MotionEvent.obtain(0,20L*i,actions[i],300-55*i,bounds.centerY(),0);
                pull.dispatchTouchEvent(event);
                event.recycle();
            }
            assertTrue(title,rail.getScrollX()>0);
            assertEquals(title,PhoneTabs.PROFILE,(int)ReflectionHelpers.getField(screen,"page"));
            assertEquals(title,0,opens[0]);
            ArrayList<View> links=new ArrayList<>();
            pull.findViewsWithText(links,"View all "+title,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertEquals(title,1,links.size());
            View link=links.get(0);
            assertTrue(link.isClickable() && link.getHeight()>=48);
            ArrayList<View> labels=new ArrayList<>();
            link.findViewsWithText(labels,"View all",View.FIND_VIEWS_WITH_TEXT);
            assertEquals(title,1,labels.size());
        }
    }
}
