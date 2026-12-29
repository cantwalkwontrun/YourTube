package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.ui.channel.TvChannelHeader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class ChannelLogoAlignmentTest {
    private static void layout(View view,int width){
        view.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        view.layout(0,0,width,view.getMeasuredHeight());
    }

    private void checkCentered(ViewGroup details,ViewGroup target,View logo,ViewGroup lines){
        int portrait=2*target.getTop()+logo.getTop()+logo.getBottom();
        int content=2*lines.getTop()+lines.getChildAt(0).getTop()+lines.getChildAt(lines.getChildCount()-1).getBottom();
        View menu=details.getChildAt(2);
        assertTrue("Portrait and text block differ by more than a pixel",Math.abs(content-portrait)<=2);
        assertTrue(Math.abs(menu.getTop()+menu.getBottom()-portrait)<=2);
    }

    @Test public void feedCentersShortTitlesAndTopAlignsWrappedTitles() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        PhoneScreen screen=ctor.newInstance(host);
        Video video=Video.from("abcdefghijk");
        video.author="Example";
        video.title="A short title";
        video.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
        Method card=PhoneScreen.class.getDeclaredMethod("card",Video.class,boolean.class);
        card.setAccessible(true);
        card.invoke(screen,video,false);
        ViewGroup feed=ReflectionHelpers.getField(screen,"feed");
        ViewGroup item=(ViewGroup)feed.getChildAt(0);
        ViewGroup details=(ViewGroup)item.getChildAt(1);
        ViewGroup target=(ViewGroup)details.getChildAt(0);
        View logo=target.getChildAt(0);
        ViewGroup lines=(ViewGroup)details.getChildAt(1);
        TextView title=(TextView)lines.getChildAt(0);
        for(int width:new int[]{320,720}){
            for(String text:new String[]{video.title,"A longer title\nwith two lines"}){
                title.setText(text);
                layout(item,width);
                assertTrue(target.isClickable() && target.getWidth()>=48 && target.getHeight()>=48);
                assertEquals(34,logo.getHeight());
                if(text.equals(video.title))checkCentered(details,target,logo,lines);
                else {
                    assertTrue(title.getLineCount()>1);
                    assertEquals(lines.getTop()+title.getTop()+title.getTotalPaddingTop(),
                            target.getTop()+logo.getTop());
                }
            }
        }
        ViewGroup byline=(ViewGroup)lines.getChildAt(1);
        TextView author=(TextView)byline.getChildAt(0);
        item.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        title.setText("عنوان الفيديو");
        author.setText("اسم القناة");
        for(int width:new int[]{320,720}){
            layout(item,width);
            assertEquals(lines.getRight(),target.getLeft());
            assertEquals(byline.getLeft()+author.getRight()-author.getTotalPaddingRight(),
                    title.getRight()-title.getTotalPaddingRight());
            checkCentered(details,target,logo,lines);
        }
    }

    private static void checkHeader(ViewGroup row,boolean stacked){
        View logo=row.getChildAt(0), labels=row.getChildAt(1);
        assertEquals(View.VISIBLE,logo.getVisibility());
        if(stacked)assertEquals(logo.getTop(),labels.getTop());
        else assertTrue(Math.abs(logo.getTop()+logo.getBottom()-labels.getTop()-labels.getBottom())<=1);
    }

    @Test public void subscribePillBalancesTheGapsWithoutGrowingTheHeader(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneChannelHeader header=new PhoneChannelHeader(host,false,false);
        header.bind(new PhoneChannelHeader.Data("@sample","Sample",null,false));
        header.subscription(false,v->{});
        layout(header,360);
        View pill=header.getChildAt(3);
        assertEquals(7,pill.getTop()-header.getChildAt(1).getBottom());
        assertEquals(1,header.getPaddingBottom());
        assertTrue(pill.getHeight()>=48);
        header.fit(720,360);
        assertEquals(8,header.getPaddingBottom());
        header.fit(360,740);
        assertEquals(1,header.getPaddingBottom());
        header.subscription(null,null);
        assertEquals(8,header.getPaddingBottom());
    }

    @Test public void fullPictureUsesOnlyKnownAvatarSizeSuffixes(){
        assertEquals("https://yt3.ggpht.com/photo=s1024?x=1",
                ChannelPhoto.fullSize("https://yt3.ggpht.com/photo=s88-c-k-c0x00ffffff-no-rj?x=1"));
        String other="https://example.com/file=s88-c";
        assertEquals(other,ChannelPhoto.fullSize(other));
    }

    @Test public void fullPictureIsDismissibleOnPhoneAndTvAndClearedOnRebind(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        String url="android.resource://android/"+android.R.drawable.ic_media_play;
        PhoneChannelHeader header=new PhoneChannelHeader(host,false,false);
        host.setContentView(header);
        PhoneChannelHeader.Data data=new PhoneChannelHeader.Data("@sample","Sample",url,false);
        header.bind(data);
        View avatar=ReflectionHelpers.getField(header,"avatar");
        assertTrue(avatar.performClick());
        android.app.Dialog viewer=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(viewer.isShowing());
        ViewGroup root=(ViewGroup)((ViewGroup)viewer.findViewById(android.R.id.content)).getChildAt(0);
        assertEquals(android.widget.ImageView.ScaleType.FIT_CENTER,
                ((android.widget.ImageView)root.getChildAt(0)).getScaleType());
        assertTrue(root.getChildAt(1).performClick());
        assertFalse(viewer.isShowing());
        data.avatar=null;
        header.bind(data);
        assertFalse(avatar.isClickable());
        assertNull(avatar.getContentDescription());

        TvChannelHeader tv=new TvChannelHeader(host);
        host.setContentView(tv);
        Video source=Video.from("abcdefghijk");
        source.author="Sample";
        source.authorImageUrl=url;
        tv.bind(source,"@sample",null);
        assertTrue(tv.getChildAt(0).isFocusable());
        assertTrue(tv.getChildAt(0).performClick());
        viewer=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(viewer.isShowing());
        viewer.onBackPressed();
        assertFalse(viewer.isShowing());
        assertTrue(tv.getChildAt(0).performClick());
        viewer=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(viewer.isShowing());
        host.setContentView(new View(host));
        assertFalse(viewer.isShowing());
    }

    @Test public void phoneCentersTheChannelStackAndTvRetainsItsAlignment(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneChannelHeader phone=new PhoneChannelHeader(host,true,false);
        TvChannelHeader tv=new TvChannelHeader(host);
        for(String stats:new String[]{"1K subscribers",null}){
            PhoneChannelHeader.Data data=new PhoneChannelHeader.Data("@sample","Sample",null,false);
            data.subscribers=stats;
            phone.bind(data);
            for(int width:new int[]{360,800}){
                phone.fit(width,width==360?740:360);
                layout(phone,width);
                checkHeader((ViewGroup)phone.getChildAt(1),false);
            }
            Video source=Video.from("abcdefghijk");
            source.author="Sample";
            source.subscriberCount=stats;
            source.authorImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
            tv.bind(source,"@sample",null);
            layout(tv,960);
            checkHeader(tv,stats!=null);
        }
    }
}
