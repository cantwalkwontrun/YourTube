package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Application;
import android.content.DialogInterface;
import android.view.View;
import android.widget.CheckBox;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import org.robolectric.shadows.ShadowDialog;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.youtubeapi.service.internal.MediaServicePrefs;
import com.liskovsoft.youtubeapi.playlist.*;
import com.liskovsoft.youtubeapi.actions.models.ActionResult;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.mediaserviceinterfaces.data.*;
import com.liskovsoft.youtubeapi.channelgroups.models.ItemImpl;

import com.liskovsoft.youtubeapi.playlistgroups.PlaylistGroupServiceImpl;
import com.liskovsoft.youtubeapi.next.v2.WatchNextServiceWrapper;
import com.liskovsoft.youtubeapi.playlist.impl.YouTubePlaylistInfo;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItem;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import java.lang.reflect.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class,shadows=PlaylistIsolationTest.Query.class)
public class PlaylistIsolationTest {
    private final String id="abcdefghijk";
    @Before public void setup(){ GlobalPreferences.instance(RuntimeEnvironment.getApplication()); }
    private YouTubeMediaItem video(String videoId){
        YouTubeMediaItem item=new YouTubeMediaItem();
        item.setVideoId(videoId);
        item.setTitle("Title "+videoId);
        return item;
    }

    @Test public void likedFirstWithoutWatchLaterIsOnlyShownOnce() throws Exception {
        PlaylistGroupServiceImpl.addPlaylistGroup(PlaylistGroupServiceImpl.createPlaylistGroup("PLcached","Cached",(String)null));
        YouTubeMediaItem liked=new YouTubeMediaItem();
        liked.setChannelId("VLLL");
        liked.setPlaylistId("LL");
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup remote=
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup(MediaGroup.TYPE_USER_PLAYLISTS);
        remote.setMediaItems(Collections.singletonList(liked));
        Object browse=com.liskovsoft.youtubeapi.browse.v2.BrowseService2Wrapper.INSTANCE;
        Method merge=browse.getClass().getDeclaredMethod("getCachedPlaylists",MediaGroup.class);
        merge.setAccessible(true);
        MediaGroup merged=(MediaGroup)merge.invoke(browse,remote);
        assertEquals(2,merged.getMediaItems().size());
        assertSame(liked,merged.getMediaItems().get(0));
        assertEquals("PLcached",merged.getMediaItems().get(1).getPlaylistId());
    }

    @Test public void queueEditorReturnsToPickerOnlyForSameAccount(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        try {
            boolean[] valid={true};
            int[] reopened={0};
            for(boolean sameAccount:new boolean[]{true,false}){
                PlaylistSave.createQueue(host,Collections.singleton(video(id)),()->valid[0],()->reopened[0]++);
                YourTubeDialog editor=(YourTubeDialog)ShadowDialog.getLatestDialog();
                editor.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
                assertTrue(editor.isShowing());
                valid[0]=sameAccount;
                editor.onBackPressed();
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                assertEquals(1,reopened[0]);
            }
        }finally{host.finish();}
    }

    @Test public void queuedPlaylistWritesExpireAcrossAccountSwitches(){
        MediaServicePrefs prefs=MediaServicePrefs.INSTANCE;
        try {
            for(boolean switchBack:new boolean[]{false,true}){
                prefs.onAccountChanged(fake("alpha"));
                Runnable add=PlaylistServiceWrapper.pendingEdit("WL",id,video(id),true);
                Runnable remove=PlaylistServiceWrapper.pendingEdit("WL",id,null,false);
                prefs.onAccountChanged(fake("bravo"));
                if(switchBack)prefs.onAccountChanged(fake("alpha"));
                for(Runnable edit:new Runnable[]{add,remove}){
                    try{edit.run();fail("Stale edit ran");}
                    catch(IllegalStateException expired){assertEquals("Playlist account changed",expired.getMessage());}
                }
            }
        }finally{prefs.onAccountChanged(null);}
    }

    @Test public void switchingAwayAndBackInvalidatesPendingQueueEditor(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        MediaServicePrefs prefs=MediaServicePrefs.INSTANCE;
        try {
            int[] reopened={0};
            prefs.onAccountChanged(fake("alpha"));
            PlaylistSave.createQueue(host,Collections.singleton(video(id)),()->true,()->reopened[0]++);
            YourTubeDialog editor=(YourTubeDialog)ShadowDialog.getLatestDialog();
            assertTrue(editor.isShowing());
            prefs.onAccountChanged(fake("bravo"));
            prefs.onAccountChanged(fake("alpha"));
            editor.onBackPressed();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(0,reopened[0]);
        } finally {host.finish();}
    }

    private static android.widget.EditText nameField(View view){
        if(view instanceof android.widget.EditText)return (android.widget.EditText)view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.widget.EditText field=nameField(group.getChildAt(i));
                if(field!=null)return field;
            }
        }
        return null;
    }

    @Test public void playlistCreationPreservesPendingPickerChoices() throws Exception {
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        Constructor<PlaylistSave> ctor=PlaylistSave.class.getDeclaredConstructor(Activity.class,MediaItem.class);
        ctor.setAccessible(true);
        PlaylistSave save=ctor.newInstance(host,video(id));
        Method choose=PlaylistSave.class.getDeclaredMethod("choose",List.class);
        choose.setAccessible(true);
        List<PlaylistInfo> entries=new ArrayList<>();
        for(int n=0;n<2;n++)entries.add(YouTubePlaylistInfo.from(
                PlaylistGroupServiceImpl.createPlaylistGroup("PL"+n,"Test list "+n,(String)null),false));
        choose.invoke(save,entries);
        YourTubeDialog picker=(YourTubeDialog)ShadowDialog.getLatestDialog();
        try {
            ArrayList<View> rows=new ArrayList<>();
            picker.getWindow().getDecorView().findViewsWithText(rows,"Test list",View.FIND_VIEWS_WITH_TEXT);
            assertEquals(2,rows.size());
            for(View row:rows)row.performClick();
            for(boolean back:new boolean[]{false,true}){
                picker.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
                YourTubeDialog editor=(YourTubeDialog)ShadowDialog.getLatestDialog();
                assertNotSame(picker,editor);
                if(back)editor.onBackPressed();
                else editor.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
                assertFalse(editor.isShowing());
                assertTrue(picker.isShowing());
                for(View row:rows)assertTrue(((CheckBox)row).isChecked());
                for(PlaylistInfo entry:entries)assertFalse(entry.isSelected());
            }
            // Keep the edited picker open when Create starts. No network calls in this test.
            io.reactivex.schedulers.TestScheduler paused=new io.reactivex.schedulers.TestScheduler();
            io.reactivex.functions.Function<? super io.reactivex.Scheduler,? extends io.reactivex.Scheduler> previous=
                    io.reactivex.plugins.RxJavaPlugins.getIoSchedulerHandler();
            try{
                io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(s->paused);
                picker.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
                YourTubeDialog editor=(YourTubeDialog)ShadowDialog.getLatestDialog();
                nameField(editor.getWindow().getDecorView()).setText("New list");
                editor.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
                assertFalse(editor.isShowing());
                assertTrue(picker.isShowing());
                for(View row:rows)assertTrue(((CheckBox)row).isChecked());
            }finally{io.reactivex.plugins.RxJavaPlugins.setIoSchedulerHandler(previous);}
        } finally {picker.dismiss();host.finish();}
    }

    @SuppressWarnings("unchecked")
    @Test public void missingWatchLaterReadbackCannotVerifySave() throws Exception {
        PlaylistServiceWrapper wrapper = new PlaylistServiceWrapper();
        Method merge=wrapper.getClass().getDeclaredMethod("getCachedPlaylistInfo",List.class,String.class);
        merge.setAccessible(true);
        ItemGroup wl = PlaylistGroupServiceImpl.createPlaylistGroup("WL","Watch Later",(String)null);
        merge.invoke(wrapper,Collections.singletonList(YouTubePlaylistInfo.from(wl,false)),id);
        YouTubeMediaItem item = new YouTubeMediaItem();
        item.setVideoId(id);item.setTitle("Synthetic");
        Method add=wrapper.getClass().getDeclaredMethod("addToCachedPlaylist",String.class,String.class,long.class,MediaItem.class);
        add.setAccessible(true);add.invoke(wrapper,"WL",id,MediaServicePrefs.INSTANCE.getGeneration(),item);
        assertTrue(PlaylistGroupServiceImpl.findPlaylistGroup("WL").contains(id));
        List<PlaylistInfo> denied=(List<PlaylistInfo>)merge.invoke(wrapper,Collections.singletonList(YouTubePlaylistInfo.from(wl,false)),id);
        assertFalse("explicit server response must win",denied.get(0).isSelected());
        List<PlaylistInfo> accepted=(List<PlaylistInfo>)merge.invoke(wrapper,Collections.singletonList(YouTubePlaylistInfo.from(wl,true)),id);
        assertTrue(accepted.get(0).isSelected());
        List<PlaylistInfo> result=(List<PlaylistInfo>)merge.invoke(wrapper,null,id);
        if(result!=null)for(PlaylistInfo row:result)assertFalse("cache alone returned selected WL",row.isSelected()&&"WL".equals(row.getPlaylistId()));
    }
    @Test public void cachedPlaylistShouldPreserveComments() throws Exception {
        ItemGroup group=PlaylistGroupServiceImpl.createPlaylistGroup("PLtest","Test",(String)null);
        group.add(new ItemImpl("UCtest","Synthetic",null,id,null,null,-1));
        PlaylistGroupServiceImpl.addPlaylistGroup(group);
        MediaItemMetadata metadata=(MediaItemMetadata)Proxy.newProxyInstance(MediaItemMetadata.class.getClassLoader(),
            new Class[]{MediaItemMetadata.class},(proxy,m,args)->{
                if("getCommentsKey".equals(m.getName()))return "comments";
                if("getSuggestions".equals(m.getName()))return Collections.emptyList();
                if("getVideoId".equals(m.getName()))return id;
                return null;
            });
        Method transform=WatchNextServiceWrapper.class.getDeclaredMethod("transformMetadata",MediaItemMetadata.class,String.class,String.class,int.class);
        transform.setAccessible(true);
        MediaItemMetadata result=(MediaItemMetadata)transform.invoke(WatchNextServiceWrapper.INSTANCE,metadata,id,"PLtest",0);
        assertEquals(id,result.getVideoId());
        assertEquals(metadata.getCommentsKey(),result.getCommentsKey());
        assertEquals(1,result.getSuggestions().size());
        assertEquals("PLtest",result.getPlaylistInfo().getPlaylistId());
    }

    @Implements(PlaylistApiHelper.class)
    public static class Query {
        @Implementation public static String getCreatePlaylistQuery(String name,String video){return "{}";}
        @Implementation public static String getAddToPlaylistQuery(String list,String video){return "{}";}
    }
    @Test public void sameIdStillRequiresFreshFormatsAfterAccountChange() throws Exception {
        MediaServicePrefs prefs=MediaServicePrefs.INSTANCE;
        prefs.onAccountChanged(fake("alpha"));
        Class<?> cls=com.liskovsoft.youtubeapi.service.internal.FormatInfoWrapper.class;
        Object wrapper=cls.getField("INSTANCE").get(null);
        Field cached=cls.getDeclaredField("mCachedFormatInfo");
        Field owner=cls.getDeclaredField("cachedGeneration");
        cached.setAccessible(true);
        owner.setAccessible(true);
        Object formats=Proxy.newProxyInstance(MediaItemFormatInfo.class.getClassLoader(),
            new Class[]{MediaItemFormatInfo.class},(proxy,m,args)->{
                if("getVideoId".equals(m.getName()))return id;
                if("isCacheActual".equals(m.getName()))return true;
                throw new AssertionError(m.getName());
            });
        cached.set(null,formats);
        owner.setLong(null,prefs.getGeneration());
        Method read=cls.getDeclaredMethod("getCachedFormatInfo",String.class);
        read.setAccessible(true);
        try {
            assertSame(formats,read.invoke(wrapper,id));
            prefs.onAccountChanged(fake("bravo"));
            assertNull(read.invoke(wrapper,id));
            prefs.onAccountChanged(fake("alpha"));
            assertNull(read.invoke(wrapper,id));
        } finally { cached.set(null,null); }
    }

    @Test public void immediateSwitchPreservesOnlyTheOwnersLocalEdits() {
        MediaServicePrefs prefs = MediaServicePrefs.INSTANCE;
        Account a = fake("Alpha"), b = fake("Bravo");
        String key = "123456789012";
        prefs.onAccountChanged(a);
        PlaylistGroupServiceImpl.addPlaylistGroup(PlaylistGroupServiceImpl.createPlaylistGroup(key, "Original", (String) null));
        prefs.onAccountChanged(b);
        assertNull(PlaylistGroupServiceImpl.findPlaylistGroup(key));
        prefs.onAccountChanged(a);
        new PlaylistServiceWrapper().renamePlaylist(key, "Renamed");
        PlaylistGroupServiceImpl.findPlaylistGroup(key).add(new ItemImpl("UCtest", "Synthetic", null, id, null, null, -1));
        prefs.onAccountChanged(b);
        assertNull(PlaylistGroupServiceImpl.findPlaylistGroup(key));
        prefs.onAccountChanged(a);
        ItemGroup group = PlaylistGroupServiceImpl.findPlaylistGroup(key);
        assertEquals("Renamed", group.getTitle());
        assertTrue(group.contains(id));
        group.remove(id);
        prefs.onAccountChanged(b);
        prefs.onAccountChanged(a);
        assertFalse(PlaylistGroupServiceImpl.findPlaylistGroup(key).contains(id));
        PlaylistGroupServiceImpl.removePlaylistGroup(key);
        prefs.onAccountChanged(b);
        prefs.onAccountChanged(a);
        assertNull(PlaylistGroupServiceImpl.findPlaylistGroup(key));
    }

    private Account fake(String name){
        return (Account)Proxy.newProxyInstance(Account.class.getClassLoader(),new Class[]{Account.class},(proxy,m,args)->{
            if(m.getName().equals("getProfileKey"))return Account.profileHash(name);
            if(m.getName().equals("getName"))return name;
            if(m.getReturnType()==boolean.class)return false;
            if(m.getReturnType()==int.class)return 1;
            return null;
        });
    }
    @Test public void savedQueueKeepsSeedOrderAndCountAfterReload()throws Exception {
        MediaServicePrefs prefs=MediaServicePrefs.INSTANCE;
        prefs.onAccountChanged(fake("Alpha"));
        PlaylistServiceWrapper wrapper=new PlaylistServiceWrapper();
        ActionResult result=new ActionResult();
        Field key=ActionResult.class.getDeclaredField("mPlaylistId");
        key.setAccessible(true);
        String listId="PLsaved";
        key.set(result,listId);
        PlaylistApi api=(PlaylistApi)Proxy.newProxyInstance(PlaylistApi.class.getClassLoader(),new Class[]{PlaylistApi.class},
                (proxy,m,args)->Proxy.newProxyInstance(m.getReturnType().getClassLoader(),new Class[]{m.getReturnType()},(call,op,params)->{
                    if(op.getName().equals("execute"))return op.getReturnType().getMethod("success",Object.class).invoke(null,result);
                    return op.getReturnType()==boolean.class?false:null;
                }));
        Field transport=PlaylistService.class.getDeclaredField("mPlaylistManager");
        transport.setAccessible(true);
        transport.set(wrapper,api);
        PlaylistGroupServiceImpl.cachedItem=video("unrelated00");
        assertEquals(listId,wrapper.createPlaylist("Shared name",id));
        wrapper.addToPlaylist(listId,"secondvideo",video("secondvideo"));
        wrapper.addToPlaylist(listId,"thirdvideo0",video("thirdvideo0"));
        key.set(result,"PLsingle");
        YouTubeMediaItem single=video(id);
        single.setCardImageUrl("https://example.org/cover.jpg");
        assertEquals("PLsingle",wrapper.createPlaylist("One video",id,single));
        prefs.onAccountChanged(fake("Bravo"));
        prefs.onAccountChanged(fake("Alpha"));
        ItemGroup seed=PlaylistGroupServiceImpl.findPlaylistGroup("PLsingle");
        assertEquals(1,seed.getItems().size());
        assertEquals(single.getTitle(),seed.getItems().get(0).getTitle());
        assertEquals(single.getCardImageUrl(),seed.getItems().get(0).getIconUrl());
        ItemGroup saved=PlaylistGroupServiceImpl.findPlaylistGroup(listId);
        assertEquals(3,saved.getItems().size());
        assertEquals(id,saved.getItems().get(0).getVideoId());
        assertEquals("secondvideo",saved.getItems().get(1).getVideoId());
        assertEquals("Title thirdvideo0",saved.getItems().get(2).getTitle());

        ItemGroup partial=PlaylistGroupServiceImpl.createPlaylistGroup("PLpartial","Partial",(String)null);
        partial.add(ItemImpl.fromMediaItem(video(id)));
        PlaylistGroupServiceImpl.addPlaylistGroup(partial);
        com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup remote=
                new com.liskovsoft.youtubeapi.service.data.YouTubeMediaGroup(MediaGroup.TYPE_USER_PLAYLISTS);
        YouTubeMediaItem other=new YouTubeMediaItem();
        other.setPlaylistId("PLdifferent");
        other.setTitle("Shared name");
        remote.setMediaItems(Collections.singletonList(other));
        Class<?> browse=com.liskovsoft.youtubeapi.browse.v2.BrowseService2Wrapper.class;
        Method merge=browse.getDeclaredMethod("getCachedPlaylists",MediaGroup.class);
        merge.setAccessible(true);
        MediaGroup merged=(MediaGroup)merge.invoke(browse.getField("INSTANCE").get(null),remote);
        Map<String,String> badges=new HashMap<>();
        for(MediaItem row:merged.getMediaItems())badges.put(row.getPlaylistId(),row.getBadgeText());
        assertEquals("3 videos",badges.get(listId));
        assertTrue(badges.containsKey("PLdifferent"));
        assertTrue(badges.containsKey("PLpartial"));
        assertNull(badges.get("PLpartial"));
    }

    @Test public void lateCreationDoesNotEnterAnotherProfile()throws Exception {
        simulateDelayedCreate(false);
    }

    @Test public void lateCreationIsDroppedEvenAfterSwitchingBack()throws Exception {
        simulateDelayedCreate(true);
    }

    private void simulateDelayedCreate(boolean switchBack)throws Exception {
        MediaServicePrefs prefs=MediaServicePrefs.INSTANCE;
        prefs.onAccountChanged(fake("alpha"));
        assertNull(PlaylistGroupServiceImpl.findPlaylistGroup("PLsynthetic"));
        PlaylistGroupServiceImpl.addPlaylistGroup(PlaylistGroupServiceImpl.createPlaylistGroup("PLmarker","A only",(String)null));
        assertNotNull(PlaylistGroupServiceImpl.findPlaylistGroup("PLmarker"));
        PlaylistServiceWrapper wrapper=new PlaylistServiceWrapper();
        ActionResult result=new ActionResult();
        Field key=ActionResult.class.getDeclaredField("mPlaylistId");
        key.setAccessible(true);key.set(result,"PLsynthetic");
        PlaylistApi api=(PlaylistApi)Proxy.newProxyInstance(PlaylistApi.class.getClassLoader(),new Class[]{PlaylistApi.class},(proxy,m,args)->{
            assertEquals("createPlaylist",m.getName());
            return Proxy.newProxyInstance(m.getReturnType().getClassLoader(),new Class[]{m.getReturnType()},(call,op,params)->{
                if(op.getName().equals("execute")){
                    prefs.onAccountChanged(fake("bravo"));
                    assertNull("A cache didn't reset",PlaylistGroupServiceImpl.findPlaylistGroup("PLmarker"));
                    assertNull(PlaylistGroupServiceImpl.findPlaylistGroup("PLsynthetic"));
                    if(switchBack)prefs.onAccountChanged(fake("alpha"));
                    return op.getReturnType().getMethod("success",Object.class).invoke(null,result);
                }
                if(op.getReturnType()==boolean.class)return false;
                return null;
            });
        });
        Field transport=PlaylistService.class.getDeclaredField("mPlaylistManager");
        transport.setAccessible(true);transport.set(wrapper,api);
        assertEquals("PLsynthetic",wrapper.createPlaylist("Alpha list",id));
        assertNull("Alpha list visible in Bravo",PlaylistGroupServiceImpl.findPlaylistGroup("PLsynthetic"));
    }
}
