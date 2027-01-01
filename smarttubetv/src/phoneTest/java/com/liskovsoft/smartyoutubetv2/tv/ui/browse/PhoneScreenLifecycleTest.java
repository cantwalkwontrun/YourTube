package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.widget.FrameLayout;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import io.reactivex.disposables.Disposable;
import io.reactivex.disposables.Disposables;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import static org.junit.Assert.*;

/** Exercise actual View attachment with no account, network or playback engine. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public class PhoneScreenLifecycleTest {
    private PhoneScreen screen;
    private FrameLayout parent;

    @Before public void attach() throws Exception {
        Activity activity=Robolectric.buildActivity(Activity.class).setup().get();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(activity);
        parent=new FrameLayout(activity);
        activity.setContentView(parent);
        java.lang.reflect.Constructor<PhoneScreen> constructor=PhoneScreen.class.getDeclaredConstructor(Activity.class);
        constructor.setAccessible(true);
        screen=constructor.newInstance(activity);
        parent.addView(screen);
    }

    @Test public void attachmentOwnsOneTransportLoopAndInvalidatesOldQueueCallbacks(){
        PlaylistSave.Scope first=screen.accountSession.queueScope();
        assertTrue(first.valid());
        Disposable request=Disposables.empty();
        screen.accountSession.requests.add(request);
        Runnable tick=screen.transportUi.tick;
        android.os.Handler handler=screen.getHandler();
        screen.transportUi.start();
        screen.transportUi.start();
        assertTrue(hasTick(handler,tick));
        parent.removeView(screen);
        assertFalse(hasTick(handler,tick));
        assertTrue(request.isDisposed());
        parent.addView(screen);
        assertTrue(hasTick(handler,tick));
        assertFalse(first.valid());
        assertTrue(screen.accountSession.queueScope().valid());
    }

    @Test public void historyUsesTheViewportButKeepsManualPagination(){
        screen.page=3;
        assertTrue(screen.feedWindow.windowArtwork());
        assertFalse(screen.feedWindow.scrollingFeed());
        screen.page=HistorySearch.PAGE;
        assertTrue(screen.feedWindow.windowArtwork());
        screen.page=PhoneTabs.DOWNLOADS;
        assertFalse(screen.feedWindow.windowArtwork());
    }

    @Test public void removalWinsOverAHistoryReadAlreadyInFlight(){
        Video removed=Video.from("abcdefghijk");
        screen.historyUi.removed(removed.videoId);
        assertFalse(screen.historyUi.include(removed,screen.ids));
        assertTrue(screen.historyUi.include(Video.from("abcdefghij2"),screen.ids));
        assertFalse(screen.historyUi.include(Video.from("abcdefghij2"),screen.ids));
    }

    @Test public void aLateNetworkErrorDoesNotDiscardAnAlreadyEmittedShelf(){
        screen.page=0;
        screen.pages.visit(0,"");
        screen.first=true;
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup shelf=
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup(0);
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem video=
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem();
        video.setVideoId("abcdefghijk");
        video.setTitle("Test");
        shelf.setMediaItems(java.util.Collections.singletonList(video));
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> old=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        try{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(ignored->io.reactivex.schedulers.Schedulers.trampoline());
            screen.transportUi.stop();
            screen.feedLoader.loadFeed(io.reactivex.Observable.concat(
                    io.reactivex.Observable.just(java.util.Collections.singletonList(shelf)),
                    io.reactivex.Observable.error(new java.net.SocketTimeoutException())),false);
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
            assertTrue(screen.ids.contains("abcdefghijk"));
        }finally{
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(old);
        }
    }

    private static boolean hasTick(android.os.Handler handler,Runnable tick){
        return org.robolectric.util.ReflectionHelpers.callInstanceMethod(handler,"hasCallbacks",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(Runnable.class,tick));
    }
}
