package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.widget.CheckBox;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.mediaserviceinterfaces.data.PlaylistInfo;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, shadows=PhoneMenuHighlightTest.RealStates.class)
public class PlaylistChecksTest {
    private static PlaylistInfo row(String id, boolean selected) {
        return new PlaylistInfo() {
            public String getPlaylistId(){ return id; }
            public String getTitle(){ return id.equals("WL")?"Watch Later":id; }
            public boolean isSelected(){ return selected; }
            public int getSize(){ return -1; }
            public int getCurrentIndex(){ return -1; }
        };
    }

    @Test public void recentAddsAndRemovalsAreIndependentAndDoNotMutateRemoteResponses() {
        PlaylistChecks checks=new PlaylistChecks();
        List<PlaylistInfo> remote=Arrays.asList(row("WL",false), row("Music",true), row("Trip",true));
        checks.confirmed("A",1,"one","WL",true,4,100);
        checks.confirmed("A",1,"one","Music",false,5,101);
        checks.confirmed("A",1,"one","Music",true,3,102);
        List<PlaylistInfo> shown=checks.forPicker("A",1,"one",remote,105);
        assertTrue(shown.get(0).isSelected());
        assertFalse(shown.get(1).isSelected());
        assertTrue(shown.get(2).isSelected());
        assertFalse(remote.get(0).isSelected());
        assertTrue(remote.get(1).isSelected());
        assertFalse(checks.forPicker("A",1,"two",remote,106).get(0).isSelected());
        assertFalse(checks.forPicker("A",1,"one",remote,15100).get(0).isSelected());
        checks.confirmed("A",1,"one","WL",true,6,15200);
        assertFalse(checks.forPicker("B",1,"one",remote,15201).get(0).isSelected());
        checks.confirmed("B",1,"one","WL",true,7,15202);
        assertFalse(checks.forPicker("B",2,"one",remote,15203).get(0).isSelected());
    }

    @Test public void saveConfirmationNamesOnlyAddedPlaylists(){
        List<PlaylistInfo> rows=Arrays.asList(row("WL",true),row("Music",false));
        java.util.Map<String,Boolean> edits=new java.util.LinkedHashMap<>();
        edits.put("WL",false);
        assertNull(PlaylistSave.saveDestination(edits,rows));
        edits.put("Music",true);
        assertEquals("Music",PlaylistSave.saveDestination(edits,rows));
        edits.put("WL",true);
        assertEquals("2 playlists",PlaylistSave.saveDestination(edits,rows));
    }

    @Test public void displayedChecksMatchTheInitialEditBaselineAndUseRowFeedback() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        GlobalPreferences.instance(host);
        YouTubeMediaItem video=new YouTubeMediaItem();
        video.setVideoId("abcdefghijk");
        Constructor<PlaylistSave> ctor=PlaylistSave.class.getDeclaredConstructor(Activity.class,MediaItem.class);
        ctor.setAccessible(true);
        PlaylistChecks checks=new PlaylistChecks();
        checks.confirmed("A",1,video.getVideoId(),"WL",true,1,10);
        List<PlaylistInfo> rows=checks.forPicker("A",1,video.getVideoId(),Arrays.asList(row("WL",false),row("Other",false)),11);
        Method show=PlaylistSave.class.getDeclaredMethod("choose",List.class);
        show.setAccessible(true);
        PlaylistSave save=ctor.newInstance(host,video);
        List<String> writes=new ArrayList<>();
        io.reactivex.subjects.PublishSubject<Void> pending=io.reactivex.subjects.PublishSubject.create();
        MediaItemService api=(MediaItemService)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{MediaItemService.class},(proxy,method,args)->{
                    if(method.getName().equals("getPlaylistsInfoObserve"))return io.reactivex.Observable.just(rows);
                    if(method.getName().equals("saveWatchLaterObserve")){
                        assertEquals(video.getVideoId(),args[0]);
                        writes.add("saveWatchLaterObserve:WL");
                        return io.reactivex.Observable.just(true);
                    }
                    writes.add(method.getName()+":"+args[0]);
                    if("Other".equals(args[0]))return pending;
                    return io.reactivex.Observable.empty();
                });
        org.robolectric.util.ReflectionHelpers.setField(save,"api",api);
        io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> worker=
                io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
        io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous->io.reactivex.schedulers.Schedulers.trampoline());
        show.invoke(save,rows);
        YourTubeDialog picker=(YourTubeDialog)ShadowDialog.getLatestDialog();
        try {
            picker.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
            assertTrue(writes.isEmpty());
            show.invoke(save,rows);
            picker=(YourTubeDialog)ShadowDialog.getLatestDialog();
            List<CheckBox> boxes=new ArrayList<>();
            for(PlaylistInfo row:rows) {
                ArrayList<View> found=new ArrayList<>();
                picker.getWindow().getDecorView().findViewsWithText(found,row.getTitle(),View.FIND_VIEWS_WITH_TEXT);
                boxes.add((CheckBox)found.get(0));
            }
            CheckBox box=boxes.get(0);
            assertTrue(box.isChecked());
            assertFalse(boxes.get(1).isChecked());
            assertFalse(box.getBackground() instanceof android.graphics.drawable.RippleDrawable);
            android.graphics.drawable.Drawable tick=box.getCompoundDrawablesRelative()[2];
            assertNotNull(tick);
            android.graphics.drawable.Drawable selected=tick.getCurrent();
            assertNotNull(selected);
            box.performClick();
            assertFalse(box.isChecked());
            assertNotSame(tick.getClass().getName()+" "+Arrays.toString(tick.getState()),selected,tick.getCurrent());
            assertTrue(writes.isEmpty());
            box.performClick();
            assertSame(selected,tick.getCurrent());
            boxes.get(1).performClick();
            assertTrue(writes.isEmpty());
            picker.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
            assertEquals(Arrays.asList("saveWatchLaterObserve:WL","addToPlaylistObserve:Other"),writes);
            View root=host.findViewById(android.R.id.content);
            assertNull(root.findViewWithTag("phone.notice"));
            pending.onComplete();
            org.robolectric.shadows.ShadowLooper.shadowMainLooper().idle();
            android.widget.TextView pill=root.findViewWithTag("phone.notice");
            assertNotNull(pill);
            assertTrue(pill.getText().toString().startsWith("Saved to 2 playlists"));
            assertTrue(pill.isClickable());
        } finally {
            io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(worker);
            picker.dismiss();
            host.finish();
        }
    }
}
