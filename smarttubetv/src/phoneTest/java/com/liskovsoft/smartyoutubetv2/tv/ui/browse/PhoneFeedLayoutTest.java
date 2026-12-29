package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="mdpi")
public class PhoneFeedLayoutTest {
    private static final class Probe extends View {
        int reads;
        Probe(Context context){super(context);}
        @Override public ViewGroup.LayoutParams getLayoutParams(){
            reads++;
            return super.getLayoutParams();
        }
    }

    private static void layout(LinearLayout feed,int width){
        feed.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        feed.layout(0,0,width,feed.getMeasuredHeight());
    }

    private static int readsAfterAppend(LinearLayout feed){
        Probe first=new Probe(feed.getContext());
        feed.addView(first,-1,80);
        layout(feed,400);
        first.reads=0;
        for(int i=0;i<4;i++)feed.addView(new View(feed.getContext()),-1,80);
        layout(feed,400);
        assertEquals(400,feed.getHeight());
        return first.reads;
    }

    @Test public void narrowCompactFeedDoesNoExtraScanOnAppend(){
        Context context=RuntimeEnvironment.getApplication();
        LinearLayout control=new LinearLayout(context);
        control.setOrientation(LinearLayout.VERTICAL);
        assertEquals(readsAfterAppend(control),readsAfterAppend(new PhoneFeedLayout(context)));
    }

    private static View card(PhoneFeedLayout feed,int height){
        View view=new View(feed.getContext());
        view.setMinimumHeight(height);
        feed.addView(view,new PhoneFeedLayout.Card());
        return view;
    }

    @Test public void fastScrollReleasesDistantThumbnailsAndReloadsOnlyOnReturn(){
        PhoneFeedLayout feed=new PhoneFeedLayout(RuntimeEnvironment.getApplication(),true);
        int[] loads=new int[120], releases=new int[120];
        for(int i=0;i<loads.length;i++){
            final int index=i;
            PhoneFeedLayout.Card params=(PhoneFeedLayout.Card)card(feed,200).getLayoutParams();
            params.artwork(()->loads[index]++,()->releases[index]++);
        }
        layout(feed,360);
        feed.updateArtwork(0,400);
        feed.updateArtwork(0,400);
        for(int i=0;i<loads.length;i++)assertEquals(i<4?1:0,loads[i]);
        feed.updateArtwork(601,400);
        feed.updateArtwork(599,400);
        assertEquals(0,releases[0]);
        feed.updateArtwork(22000,400);
        assertEquals(1,releases[0]);
        assertEquals(0,loads[60]);
        assertEquals(1,loads[110]);
        feed.updateArtwork(0,400);
        assertEquals(1,releases[110]);
        assertEquals(2,loads[0]);
        feed.removeViews(0,4);
        assertEquals(2,releases[0]);
    }

    @Test public void hiddenCardsAndActionsDoNotReserveGridSlots(){
        PhoneFeedLayout feed=new PhoneFeedLayout(RuntimeEnvironment.getApplication());
        View first=card(feed,60);
        View hidden=card(feed,130);
        View action=new View(feed.getContext());
        feed.addView(action,-1,48);
        View last=card(feed,80);
        layout(feed,720);
        assertEquals(258,feed.getHeight());
        action.setVisibility(View.GONE);
        hidden.setVisibility(View.GONE);
        layout(feed,720);
        assertEquals(80,feed.getHeight());
        assertEquals(0,last.getTop());
        assertEquals(360,last.getLeft());
        first.setVisibility(View.GONE);
        last.setVisibility(View.GONE);
        action.setVisibility(View.VISIBLE);
        layout(feed,720);
        assertEquals(1,feed.columns());
        assertEquals(48,feed.getHeight());
    }

    @Test public void gridReflowsAfterPartialRowAndFullWidthAction(){
        PhoneFeedLayout feed=new PhoneFeedLayout(RuntimeEnvironment.getApplication());
        View first=card(feed,60),second=card(feed,90),third=card(feed,75);
        View action=new View(feed.getContext());
        feed.addView(action,-1,48);
        View last=card(feed,80);
        layout(feed,721);
        assertEquals(2,feed.columns());
        assertEquals(360,first.getWidth());
        assertEquals(361,second.getWidth());
        assertEquals(90,third.getTop());
        assertEquals(165,action.getTop());
        assertEquals(721,action.getWidth());
        assertEquals(213,last.getTop());
        assertEquals(293,feed.getHeight());
        feed.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card(feed,95);
        layout(feed,721);
        assertEquals(360,first.getLeft());
        assertEquals(0,second.getLeft());
        assertEquals(360,last.getLeft());
        assertEquals(308,feed.getHeight());
        layout(feed,719);
        assertEquals(1,feed.columns());
        assertEquals(225,action.getTop());
        assertEquals(448,feed.getHeight());
    }
}
