package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.lang.reflect.Constructor;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi")
public class PhoneCardArtworkTest {
    private PhoneScreen screen;

    @Before public void create() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).get();
        host.getWindow().setContentView(new FrameLayout(host));
        GlobalPreferences.instance(host);
        Constructor<PhoneScreen> ctor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        ctor.setAccessible(true);
        screen=ctor.newInstance(host);
    }

    private Video video(int index){
        Video video=Video.from("sample"+index);
        video.title="Example "+index;
        video.cardImageUrl="android.resource://android/"+android.R.drawable.ic_media_play;
        return video;
    }

    @Test public void attachedPortraitDefersGlideAndClearsItOnRelease(){
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        ChannelPicture picture=new ChannelPicture(activity);
        picture.useArtworkWindow();
        Video item=video(117);
        item.authorImageUrl=item.cardImageUrl;
        picture.bind(item,"@Example");
        activity.setContentView(picture);
        assertTrue(picture.isAttachedToWindow());
        assertFalse((boolean)ReflectionHelpers.getField(picture,"observing"));
        assertFalse((boolean)ReflectionHelpers.getField(picture,"hasRequest"));
        picture.setArtworkActive(true);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertTrue((boolean)ReflectionHelpers.getField(picture,"hasRequest"));
        picture.setArtworkActive(false);
        assertFalse((boolean)ReflectionHelpers.getField(picture,"hasRequest"));
        assertNull(((ImageView)picture.getChildAt(1)).getDrawable());
    }

    @Test public void portraitFollowsThumbnailWindowAndReentersAfterJump(){
        PhoneFeedLayout feed=new PhoneFeedLayout(screen.host,true);
        ChannelPicture picture=new ChannelPicture(screen.host);
        PhoneFeedLayout.Card params=new PhoneFeedLayout.Card();
        params.height=100;
        params.artwork(()->{},()->{});
        params.portrait(picture);
        picture.bind(video(1),"Example");
        feed.addView(picture,params);
        feed.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),0);
        feed.layout(0,0,360,100);
        feed.updateArtwork(1000,200);
        assertFalse((boolean)ReflectionHelpers.getField(picture,"active"));
        feed.updateArtwork(0,200);
        assertTrue((boolean)ReflectionHelpers.getField(picture,"active"));
        feed.updateArtwork(1000,200);
        assertFalse((boolean)ReflectionHelpers.getField(picture,"active"));
        feed.updateArtwork(0,200);
        assertTrue((boolean)ReflectionHelpers.getField(picture,"active"));
        feed.removeView(picture);
        assertFalse((boolean)ReflectionHelpers.getField(picture,"active"));
    }

    @Test public void historyReleasesOnlyTheReplacedRows(){
        screen.page=3;
        screen.videos.add(video(1));
        screen.videos.add(video(2));
        screen.historyUi.renderHistory();
        View first=screen.feed.getChildAt(0);
        PhoneFeedCards.CardRenderer retained=screen.feedCards.renderers.get("sample1");
        assertNotNull(retained);
        screen.videos.set(1,video(3));
        screen.historyUi.renderHistory();
        assertSame(first,screen.feed.getChildAt(0));
        assertSame(retained,screen.feedCards.renderers.get("sample1"));
        assertFalse(screen.feedCards.renderers.containsKey("sample2"));
        assertNotNull(screen.feedCards.renderers.get("sample3"));
        screen.videos.clear();
        screen.historyUi.renderHistory();
        assertTrue(screen.feedCards.renderers.isEmpty());
    }

    @Test public void leavingHistoryReleasesThumbnailAndBadgeBeforeReset(){
        screen.page=3;
        screen.videos.add(video(10001)); // Eleven characters so SponsorBadge registers the image.
        screen.historyUi.renderHistory();
        ViewGroup row=(ViewGroup)screen.feed.getChildAt(0);
        ImageView image=(ImageView)((FrameLayout)row.getChildAt(0)).getChildAt(0);
        Map<?,?> badges=ReflectionHelpers.getStaticField(SponsorBadge.class,"views");
        // History defers artwork until the row enters the measured viewport.
        assertNull(image.getTag(R.id.mobile_thumbnail_wait));
        row.layout(0,0,360,120);
        screen.feed.updateArtwork(0,400);
        assertNotNull(image.getTag(R.id.mobile_thumbnail_wait));
        assertTrue(badges.containsKey(image));

        screen.navigationUi.show(PhoneTabs.PROFILE,"");

        assertNull(row.getParent());
        assertNull(image.getTag(R.id.mobile_thumbnail_wait));
        assertFalse(badges.containsKey(image));
    }

    @Test public void distantQueueTargetsReleaseAndReloadOnReverseScroll(){
        PhoneQueuePanel queue=screen.queueUi;
        int height=queue.queueHeight();
        for(int i=0;i<24;i++){
            screen.feedCards.card(video(i),true,true);
            screen.queueRows.getChildAt(i).layout(0,i*height,360,(i+1)*height);
        }
        queue.queueDetails.clear();
        View first=screen.queueRows.getChildAt(0);
        queue.updateVisibleRows(0,3*height);
        ImageView target=queue.loadedQueueImages.get(first);
        assertNotNull(target);
        Object listener=target.getTag(R.id.mobile_thumbnail_wait);
        assertNotNull(listener);
        queue.updateVisibleRows(3*height,3*height);
        assertSame(listener,target.getTag(R.id.mobile_thumbnail_wait));
        for(int i=4;i<=21;i++){
            queue.updateVisibleRows(i*height,3*height);
            assertTrue(queue.loadedQueueImages.size()<=11);
        }
        assertFalse(queue.loadedQueueImages.containsKey(first));
        assertNull(target.getTag(R.id.mobile_thumbnail_wait));
        queue.updateVisibleRows(0,3*height);
        assertSame(target,queue.loadedQueueImages.get(first));
        assertNotNull(target.getTag(R.id.mobile_thumbnail_wait));
        assertNotSame(listener,target.getTag(R.id.mobile_thumbnail_wait));
    }
}
