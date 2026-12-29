package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.googleapi.service.YouTubeDataService;
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.CommentsReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import io.reactivex.Observable;
import io.reactivex.Scheduler;
import io.reactivex.functions.Function;
import io.reactivex.plugins.RxJavaPlugins;
import io.reactivex.schedulers.TestScheduler;
import io.reactivex.subjects.PublishSubject;
import java.lang.reflect.Proxy;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowValueAnimator;
import org.robolectric.util.ReflectionHelpers;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,qualifiers="w360dp-h740dp-port-mdpi",shadows=PhoneCommentProfileTest.Authors.class)
@LooperMode(LooperMode.Mode.PAUSED)
public class PhoneCommentProfileTest {
    @Implements(YouTubeDataService.class)
    public static class Authors {
        static PublishSubject<String> resolved;
        static PublishSubject<ItemMetadata> profile;
        static String lookup;
        @Implementation public static Observable<String> getCommentAuthor(String id){
            lookup=id;
            return resolved;
        }
        @Implementation public static Observable<ItemMetadata> getChannelProfile(String id){return profile;}
    }

    private final TestScheduler io=new TestScheduler();
    private final Function<? super Scheduler,? extends Scheduler> original=RxJavaPlugins.getIoSchedulerHandler();
    private Activity host;
    private PhoneScreen screen;
    private PhonePages pages;
    private LinearLayout feed;

    @Before public void setUp(){
        Authors.resolved=PublishSubject.create();
        Authors.profile=PublishSubject.create();
        Authors.lookup=null;
        host=Robolectric.buildActivity(Activity.class).setup().get();
        GlobalPreferences.instance(host);
        screen=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,host));
        host.setContentView(screen);
        pages=ReflectionHelpers.getField(screen,"pages");
        pages.visit(0,"");
        feed=ReflectionHelpers.getField(screen,"feed");
        RxJavaPlugins.setIoSchedulerHandler(s->io);
    }

    @After public void tearDown(){
        PhoneCommentProfile dialog=ReflectionHelpers.getField(screen,"commenter");
        if(dialog!=null)dialog.dismiss();
        RxJavaPlugins.setIoSchedulerHandler(original);
    }

    private CommentItem comment(String channel){
        return (CommentItem)Proxy.newProxyInstance(CommentItem.class.getClassLoader(),new Class[]{CommentItem.class},(o,m,a)->{
            switch(m.getName()){
                case "getId":return "comment-id";
                case "getAuthorChannelId":return channel;
                case "getAuthorName":return "@commenter";
                case "getMessage":return "Test comment";
                case "getPublishedDate":return "1 day ago";
                default:return m.getReturnType()==boolean.class?false:null;
            }
        });
    }

    private View portrait(int depth,String channel){
        CommentsReceiver receiver=(CommentsReceiver)Proxy.newProxyInstance(CommentsReceiver.class.getClassLoader(),
                new Class[]{CommentsReceiver.class},(o,m,a)->null);
        PhoneThreads threads=new PhoneThreads(feed,receiver);
        ViewGroup row=ReflectionHelpers.callInstanceMethod(threads,"comment",from(CommentItem.class,comment(channel)),from(int.class,depth));
        feed.addView(row);
        return row.getChildAt(0);
    }

    private PhoneCommentProfile tap(View photo){
        assertTrue(photo.performClick());
        PhoneCommentProfile dialog=ReflectionHelpers.getField(screen,"commenter");
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        assertEquals(0,pages.current.number);
        return dialog;
    }

    @Test public void largerAvatarOpensOnlyTheTappedCommentsChannel(){
        PhoneCommentProfile dialog=tap(portrait(0,"UCcommenter"));
        assertNull(Authors.lookup);
        assertEquals("@commenter",ReflectionHelpers.<TextView>getField(dialog,"name").getText());
        ReflectionHelpers.<View>getField(dialog,"avatar").performClick();
        assertFalse(dialog.isShowing());
        assertEquals(4,pages.current.number);
        assertEquals("UCcommenter",pages.current.channel.id);
        assertEquals(0,pages.back(0).number);
    }

    @Test public void replyResolvesItsOwnChannelAndHonoursAnEarlyTap(){
        PhoneCommentProfile dialog=tap(portrait(1,null));
        assertEquals("comment-id",Authors.lookup);
        ReflectionHelpers.<View>getField(dialog,"view").performClick();
        assertEquals(0,pages.current.number);
        io.triggerActions();
        Authors.resolved.onNext("UCreply");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(4,pages.current.number);
        assertEquals("UCreply",pages.current.channel.id);
    }

    @Test public void dismissedCardDoesNotNavigateWhenTheAuthorArrivesLate(){
        PhoneCommentProfile dialog=tap(portrait(1,null));
        ReflectionHelpers.<View>getField(dialog,"avatar").performClick();
        io.triggerActions();
        assertTrue(Authors.resolved.hasObservers());
        dialog.dismiss();
        assertFalse(Authors.resolved.hasObservers());
        Authors.resolved.onNext("UClate");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0,pages.current.number);
    }

    @Test public void previewPhotoIsIndependentAndClosingThePreviewDismissesItsCard(){
        LinearLayout box=new LinearLayout(host);
        feed.addView(box);
        box.setOnClickListener(v->fail("Avatar must not expand the thread"));
        ReflectionHelpers.callInstanceMethod(screen,"showCommentPreview",from(LinearLayout.class,box),
                from(CommentItem.class,comment("UCpreview")));
        PhoneCommentProfile dialog=tap(((ViewGroup)box.getChildAt(0)).getChildAt(0));
        feed.removeView(box);
        assertFalse(dialog.isShowing());
        assertEquals(0,pages.current.number);
    }

    @Test public void onlyMatchingPublicDetailsReplaceTheHandleAndArePassedToTheChannel(){
        PhoneCommentProfile dialog=tap(portrait(0,"UCauthor"));
        io.triggerActions();
        ItemMetadata profile=(ItemMetadata)Proxy.newProxyInstance(ItemMetadata.class.getClassLoader(),
                new Class[]{ItemMetadata.class},(o,m,a)->{
                    switch(m.getName()){
                        case "getTitle":return "RJ & Cupid";
                        case "getChannelId":return "UCauthor";
                        case "getChannelHandle":return "@rjcupid";
                        case "getSubscriberCount":return 2880L;
                        case "getPublishedAt":return "2014-02-15T15:00:00Z";
                        default:return null;
                    }
                });
        Authors.profile.onNext(profile);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("RJ & Cupid",ReflectionHelpers.<TextView>getField(dialog,"name").getText());
        assertEquals("@rjcupid",ReflectionHelpers.<TextView>getField(dialog,"handle").getText());
        assertEquals("Joined 2014 · 2.88K subscribers",ReflectionHelpers.<TextView>getField(dialog,"stats").getText());
        ReflectionHelpers.<View>getField(dialog,"view").performClick();
        assertSame(profile,pages.current.channel.profile);
    }

    @Test public void missingAuthorOffersRetryAndNeverOpensTheVideoUploader(){
        PhoneCommentProfile dialog=tap(portrait(0,null));
        io.triggerActions();
        Authors.resolved.onError(new IllegalStateException("No author"));
        shadowOf(Looper.getMainLooper()).idle();
        TextView button=ReflectionHelpers.getField(dialog,"view");
        assertEquals("Retry",button.getText());
        assertEquals(0,pages.current.number);
        Authors.resolved=PublishSubject.create();
        button.performClick();
        io.triggerActions();
        Authors.resolved.onNext("UCrecovered");
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("UCrecovered",pages.current.channel.id);
    }

    @Test public void castProfileClosesNowPlayingAndOpensTheAuthorsChannel() throws Exception {
        java.lang.reflect.Constructor<?> ctor=Class.forName(PhoneScreen.class.getName()+"$CastPage")
                .getDeclaredConstructor(PhoneScreen.class);
        ctor.setAccessible(true);
        android.app.Dialog cast=(android.app.Dialog)ctor.newInstance(screen);
        ReflectionHelpers.setField(screen,"castPage",cast);
        cast.show();
        try{
            View photo=portrait(0,"UCviewer");
            View row=(View)photo.getParent();
            feed.removeView(row);
            ReflectionHelpers.<LinearLayout>getField(cast,"body").addView(row);
            shadowOf(Looper.getMainLooper()).idle();
            assertTrue("Cast overlay must be attached before input",photo.isAttachedToWindow());
            assertTrue("Browse screen must remain attached",screen.isAttachedToWindow());
            PhoneCommentProfile dialog=tap(photo);
            assertTrue(cast.isShowing());
            ReflectionHelpers.<View>getField(dialog,"view").performClick();
            assertFalse(cast.isShowing());
            assertNull(ReflectionHelpers.getField(screen,"castPage"));
            assertEquals("UCviewer",pages.current.channel.id);
        }finally{cast.dismiss();}
    }

    private void tapCenter(View target){
        shadowOf(Looper.getMainLooper()).idleFor(300,TimeUnit.MILLISECONDS);
        int[] point=new int[2];
        target.getLocationInWindow(point);
        assertTrue(target.isShown() && target.getWidth()>0 && target.getHeight()>0);
        long start=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,
                    point[0]+target.getWidth()/2f,point[1]+target.getHeight()/2f,0);
            try{assertTrue(target.getRootView().dispatchTouchEvent(event));}
            finally{event.recycle();}
        }
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void localAvatarOpensChannelWhenPlayerRegainsFocus(){
        checkLocalHandoff(false);
    }

    @Test public void viewChannelAlsoClosesTheSeparateCommentsActivity(){
        checkLocalHandoff(true);
    }

    private void checkLocalHandoff(boolean separateComments){
        Activity home=Robolectric.buildActivity(Activity.class).setup().get();
        PhoneScreen browser=ReflectionHelpers.callConstructor(PhoneScreen.class,from(Activity.class,home));
        home.setContentView(browser);
        PhonePages tabs=ReflectionHelpers.getField(browser,"pages");
        tabs.visit(0,"");
        PhoneWatchTest.CountingPlayer player=Robolectric.buildActivity(PhoneWatchTest.CountingPlayer.class).get();
        Object previous=ReflectionHelpers.getStaticField(PhoneScreen.class,"browser");
        ViewManager previousViews=ReflectionHelpers.getStaticField(ViewManager.class,"sInstance");
        AppPrefs prefs=AppPrefs.instance(host);
        String saved=prefs.getProfileData(YourTubeAppearance.KEY);
        float scale=android.animation.ValueAnimator.getDurationScale();
        try{
            prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":false}");
            ShadowValueAnimator.setDurationScale(1f);
            ReflectionHelpers.setStaticField(PhoneScreen.class,"browser",new java.lang.ref.WeakReference<>(browser));
            ReflectionHelpers.setField(browser,"mini",new PhoneMini(home,()->{}));
            ReflectionHelpers.setField(screen,"playback",player);
            View surface=new View(host);
            host.addContentView(surface,new FrameLayout.LayoutParams(360,200));
            ReflectionHelpers.setField(screen,"videoSurface",surface);
            PhonePlayerOverlay overlay=new PhonePlayerOverlay(host);
            screen.addView(overlay,1,new LinearLayout.LayoutParams(-1,0));
            ReflectionHelpers.setField(screen,"spacer",overlay);
            ReflectionHelpers.setField(screen,"belowVideo",feed);
            ReflectionHelpers.setStaticField(ViewManager.class,"sInstance",null);
            ViewManager views=ViewManager.instance(host);
            views.register(PlaybackView.class,host.getClass(),BrowseActivity.class);
            views.addTop(host);
            Activity comments=separateComments?Robolectric.buildActivity(Activity.class).setup().get():host;
            String author=separateComments?"UCreply":"UCviewer";
            if(separateComments){
                View source=new View(comments);
                comments.setContentView(source);
                ReflectionHelpers.callInstanceMethod(screen,"showCommentAuthor",from(Activity.class,comments),
                        from(View.class,source),from(CommentItem.class,comment(author)));
            }else tapCenter(portrait(0,author));
            PhoneCommentProfile dialog=ReflectionHelpers.getField(screen,"commenter");
            assertTrue(dialog.isShowing());
            assertEquals(0,player.minimized);
            assertTrue(YourTubeMotion.enabled(surface));
            assertTrue(views.returnsTo(host,BrowseActivity.class));
            assertTrue(surface.getWidth()>0 && surface.getHeight()>0);
            assertEquals(browser.getWidth(),screen.getWidth());
            assertEquals(browser.getHeight(),screen.getHeight());
            // Android returns focus as the dialog closes, before a swipe animation could finish.
            dialog.setOnDismissListener(d->screen.onWindowFocusChanged(true));
            tapCenter(ReflectionHelpers.getField(dialog,separateComments?"view":"photo"));
            assertFalse(dialog.isShowing());
            shadowOf(Looper.getMainLooper()).idleFor(400,TimeUnit.MILLISECONDS);
            assertEquals(separateComments,comments.isFinishing());
            assertEquals(author,tabs.current.channel.id);
            assertEquals(View.VISIBLE,ReflectionHelpers.<View>getField(browser,"channelPanel").getVisibility());
            assertEquals(1,player.minimized);
            assertEquals(0,pages.current.number);
            assertTrue(tabs.hasParent());
            assertEquals(0,tabs.back(0).number);
        }finally{
            ReflectionHelpers.setStaticField(ViewManager.class,"sInstance",previousViews);
            prefs.setProfileData(YourTubeAppearance.KEY,saved);
            ShadowValueAnimator.setDurationScale(scale);
            ReflectionHelpers.setField(screen,"playback",null);
            ReflectionHelpers.setStaticField(PhoneScreen.class,"browser",previous);
        }
    }
}
