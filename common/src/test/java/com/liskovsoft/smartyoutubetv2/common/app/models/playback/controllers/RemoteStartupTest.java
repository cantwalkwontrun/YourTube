package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.Command;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class RemoteStartupTest {
    private PlaybackPresenter presenter;
    private RemoteController remote;
    private final List<String> calls = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        Playlist.instance().clear();
        presenter = PlaybackPresenter.instance(RuntimeEnvironment.getApplication());
        presenter.setView(null);
        remote = presenter.getController(RemoteController.class);
        Field connected = RemoteController.class.getDeclaredField("mConnected");
        connected.setAccessible(true);
        connected.setBoolean(remote, true);
        Video video = Video.from("A");
        video.isRemote = true;
        video.remotePlaylistId = "list";
        presenter.onNewVideo(video);
    }

    @After
    public void tearDown() {
        presenter.setView(null);
        presenter.stopRemoteVideo();
        Playlist.instance().clear();
    }

    private void command(int type) throws Exception {
        command(type, new String[]{"A", "C"}, 0);
    }

    private void command(int type, String[] ids, int index) throws Exception {
        Command command = (Command) Proxy.newProxyInstance(Command.class.getClassLoader(),
                new Class<?>[]{Command.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getType": return type;
                        case "getCurrentTimeMs": return 1000L;
                        case "getKey": return Command.KEY_BACK;
                        case "getVideoId": return "A";
                        case "getVideoIds": return ids;
                        case "getPlaylistId": return "list";
                        case "getPlaylistIndex": return index;
                        default: return null;
                    }
                });
        Method dispatch = RemoteController.class.getDeclaredMethod("processCommand", Command.class);
        dispatch.setAccessible(true);
        dispatch.invoke(remote, command);
    }

    @Test public void senderDepartureDoesNotUndoAnAcceptedPause() throws Exception {
        Video first=presenter.getVideo();
        command(Command.TYPE_PAUSE);
        command(Command.TYPE_DISCONNECTED);
        assertTrue(remote.pausePending(first));
        assertFalse(presenter.getController(VideoStateController.class).requestedPlayback(true));
        presenter.setView(view());
        calls.clear();
        Method restore=VideoStateController.class.getDeclaredMethod("restorePosition");
        restore.setAccessible(true);
        restore.invoke(presenter.getController(VideoStateController.class));
        remote.onVideoLoaded(first);
        assertFalse(calls.contains("setPlayWhenReady=true"));
        assertTrue(calls.contains("setPlayWhenReady=false"));
        assertFalse(remote.pausePending(first));
    }

    @Test public void nearbyPauseOnlyAppliesToThePendingOccurrence() throws Exception {
        VideoStateController state=presenter.getController(VideoStateController.class);
        presenter.onNewVideo(Video.from("local"));
        // The decoder starts paused. The first toggle still needs to offer Pause.
        assertTrue(state.requestedPlayback(false));
        assertTrue(state.deferNearbyPlay(false));
        assertFalse(state.requestedPlayback(true));
        assertTrue(state.deferNearbyPlay(true));
        assertTrue(state.requestedPlayback(false));
        assertTrue(state.deferNearbyPlay(false));
        presenter.setView(view());
        calls.clear();
        Method restore=VideoStateController.class.getDeclaredMethod("restorePosition");
        restore.setAccessible(true);
        restore.invoke(state);
        assertTrue(calls.contains("setPlayWhenReady=false"));
        presenter.setView(null);
        presenter.onNewVideo(Video.from("local"));
        assertTrue(state.requestedPlayback(false));
        presenter.setView(view());
        calls.clear();
        restore.invoke(state);
        assertTrue(calls.contains("setPlayWhenReady=true"));
    }

    @Test public void phoneBackGoesToTheFocusedDialogWithoutStoppingTheVideo() throws Exception {
        android.app.Activity host=org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.app.Dialog dialog=new android.app.Dialog(host);
        dialog.show();
        com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.dialogFocus(dialog,true);
        try {
            command(Command.TYPE_DPAD);
            assertFalse(dialog.isShowing());
            assertNotNull(presenter.getVideo());
            assertEquals("A",presenter.getVideo().videoId);
        } finally {
            com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.dialogFocus(dialog,false);
            dialog.dismiss();
            host.finish();
        }
    }

    private PlaybackView view() {
        return (PlaybackView) Proxy.newProxyInstance(PlaybackView.class.getClassLoader(),
                new Class<?>[]{PlaybackView.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "setPlayWhenReady":
                        case "blockEngine":
                            calls.add(method.getName() + "=" + args[0]);
                            break;
                        case "finish":
                        case "finishReally":
                            calls.add(method.getName());
                            break;
                    }
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == long.class) return 0L;
                    return null;
                });
    }

    @Test
    public void senderEndOverridesEarlierOccurrenceWithoutRemovingRecommendations() throws Exception {
        command(Command.TYPE_UPDATE_PLAYLIST, new String[]{"A", "B", "A"}, 2);
        Video current = presenter.getVideo();
        assertEquals(2, current.playlistIndex);
        PlaybackView player = view();
        presenter.setView(player);
        SuggestionsController suggestions = presenter.getController(SuggestionsController.class);
        Method apply = SuggestionsController.class.getDeclaredMethod("applySenderQueue", Video.class, List.class);
        apply.setAccessible(true);
        Video stale = Video.from("B");
        stale.playlistId = "list";
        current.nextMediaItem = SimpleMediaItem.from(stale);
        assertTrue(current.hasNextPlaylist());
        assertTrue((boolean) apply.invoke(suggestions, current, null));
        assertFalse(Playlist.instance().hasNext());
        assertNull(suggestions.getNext());
        assertFalse(current.hasNextPlaylist());
        current.nextMediaItem = SimpleMediaItem.from(Video.from("recommendation"));
        assertTrue((boolean) apply.invoke(suggestions, current, null));
        assertEquals("recommendation", suggestions.getNext().videoId);
    }

    private android.content.SharedPreferences savedQueue() throws Exception {
        Field store = RemoteController.class.getDeclaredField("mResume");
        store.setAccessible(true);
        android.content.SharedPreferences prefs = (android.content.SharedPreferences) store.get(remote);
        prefs.edit().putString("id","A").putString("order","A,B").putString("fallback","A,C")
                .putLong("saved",1L).putLong("duration",5000).putLong("position",3000).apply();
        return prefs;
    }

    private Account profile(String name) {
        return (Account) Proxy.newProxyInstance(Account.class.getClassLoader(),new Class<?>[]{Account.class},
                (proxy,method,args)->{
                    if ("getProfileKey".equals(method.getName())) return Account.profileHash(name);
                    if ("getName".equals(method.getName())) return name;
                    if (method.getReturnType()==boolean.class) return false;
                    if (method.getReturnType()==int.class) return 1;
                    return null;
                });
    }

    @Test public void profileChangeDropsLiveOwnershipAndPreservesOnlyOwnersResume() throws Exception {
        assertCastResumeIsolation(true);
    }

    @Test public void sharedSettingsKeepCastResumeWithTheOwningAccount() throws Exception {
        assertCastResumeIsolation(false);
    }

    private void assertCastResumeIsolation(boolean separateSettings) throws Exception {
        AppPrefs profiles=AppPrefs.instance(RuntimeEnvironment.getApplication());
        RemoteControlData data=RemoteControlData.instance(RuntimeEnvironment.getApplication());
        Account firstAccount = profile(separateSettings ? "alpha" : "sharedAlpha");
        Account secondAccount = profile(separateSettings ? "bravo" : "sharedBravo");
        profiles.enableMultiProfiles(separateSettings);
        profiles.onAccountChanged(firstAccount);
        command(Command.TYPE_CONNECTED);
        Video current=Video.from("A");
        current.isRemote=true;
        presenter.onNewVideo(current);
        Playlist.instance().replaceUpcoming(current,Arrays.asList(Video.from("B")));
        data.setLastVideo(Video.from("A"));
        android.content.SharedPreferences first=savedQueue();
        Method saved=RemoteController.class.getDeclaredMethod("savedCast");
        saved.setAccessible(true);
        assertNotNull(saved.invoke(remote));
        assertTrue(remote.ownsCastQueue());

        profiles.onAccountChanged(secondAccount);
        assertFalse(remote.ownsCastQueue());
        assertFalse(data.isConnectedBefore());
        assertTrue(Playlist.instance().getAll().isEmpty());
        assertNull(data.getLastVideo());
        assertNull(saved.invoke(remote));
        command(Command.TYPE_GET_STATE);
        command(Command.TYPE_PLAY);
        assertNull(presenter.getVideo());
        assertFalse(remote.ownsCastQueue());
        assertEquals("A,B",first.getString("order",null));

        profiles.onAccountChanged(firstAccount);
        assertEquals("A",((Video)saved.invoke(remote)).videoId);
        java.lang.reflect.Constructor<RemoteControlData> constructor =
                RemoteControlData.class.getDeclaredConstructor(android.content.Context.class);
        constructor.setAccessible(true);
        RemoteControlData reloaded=constructor.newInstance(RuntimeEnvironment.getApplication());
        assertTrue(reloaded.isConnectedBefore());
        assertEquals("A",reloaded.getLastVideo().videoId);
        command(Command.TYPE_DISCONNECTED);
        assertNull(saved.invoke(remote));
        assertTrue(first.getAll().isEmpty());
    }

    @Test public void oldQueueRemainsResumableButWrongVideoAndInvalidPositionDoNot() throws Exception {
        Field field = RemoteController.class.getDeclaredField("mRemoteControlData");
        field.setAccessible(true);
        com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData data =
                (com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData) field.get(remote);
        data.setConnectedBefore(true);
        data.setLastVideo(Video.from("A"));
        android.content.SharedPreferences prefs = savedQueue();
        Method saved = RemoteController.class.getDeclaredMethod("savedCast");
        saved.setAccessible(true);
        assertNotNull(saved.invoke(remote));
        prefs.edit().remove("saved").apply();
        assertNotNull(saved.invoke(remote));
        prefs.edit().putString("id","B").apply();
        assertNull(saved.invoke(remote));
        prefs.edit().putString("id","A").putLong("position",5000).apply();
        assertNull(saved.invoke(remote));
    }

    @Test public void stopKeepsQueueUntilExplicitClear() throws Exception {
        android.content.SharedPreferences prefs = savedQueue();
        assertFalse(remote.clearInactiveCastQueue());
        command(Command.TYPE_STOP);
        assertEquals("A,B", prefs.getString("order",null));
        assertTrue(remote.clearInactiveCastQueue());
        assertTrue(prefs.getAll().isEmpty());
    }

    @Test public void bindPresenceDoesNotEraseQueueButLiveDisconnectDoes() throws Exception {
        // A resumable queue has a matching last video, independent of test order.
        RemoteControlData.instance(RuntimeEnvironment.getApplication()).setLastVideo(Video.from("A"));
        android.content.SharedPreferences prefs = savedQueue();
        Field binding = RemoteController.class.getDeclaredField("mBinding");
        binding.setAccessible(true);
        binding.setBoolean(remote,true);
        command(Command.TYPE_DISCONNECTED);
        assertEquals("A,B", prefs.getString("order",null));
        binding.setBoolean(remote,false);
        command(Command.TYPE_DISCONNECTED);
        assertTrue(prefs.getAll().isEmpty());
    }

    @Test public void explicitEmptyOrderErasesQueue() throws Exception {
        android.content.SharedPreferences prefs = savedQueue();
        command(Command.TYPE_UPDATE_PLAYLIST, new String[]{""}, -1);
        assertTrue(prefs.getAll().isEmpty());
    }

    @Test
    public void rebindPreservesQueueUntilSenderDisconnects() throws Exception {
        command(Command.TYPE_UPDATE_PLAYLIST);
        Method rebind = RemoteController.class.getDeclaredMethod("invalidateTransport");
        rebind.setAccessible(true);
        rebind.invoke(remote);
        assertArrayEquals(new String[]{"A","C"}, remote.getCastQueueIds("A"));
        command(Command.TYPE_DISCONNECTED);
        assertNull(remote.getCastQueueIds("A"));
    }

    @Test
    public void stoppingPlaybackKeepsAnIdleSenderUntilDisconnect() throws Exception {
        command(Command.TYPE_CONNECTED);
        command(Command.TYPE_STOP);
        assertFalse(remote.ownsCastQueue());
        assertTrue(remote.isCastConnected());
        command(Command.TYPE_DISCONNECTED);
        assertFalse(remote.isCastConnected());
    }

    @Test
    public void acceptsUpdateBeforeAttach() throws Exception {
        command(Command.TYPE_UPDATE_PLAYLIST);
        assertArrayEquals(new String[]{"A", "C"}, remote.getCastQueueIds("A"));
    }

    @Test
    public void stopClearsBothPendingAndFallbackBeforeAttach() throws Exception {
        command(Command.TYPE_STOP);
        assertNull(presenter.getVideo());
        Field pending = VideoLoaderController.class.getDeclaredField("mPendingVideo");
        pending.setAccessible(true);
        assertNull(pending.get(presenter.getController(VideoLoaderController.class)));
        presenter.setView(view());
        presenter.onEngineInitialized();
        assertEquals(Arrays.asList("finishReally"), calls);
    }

    @Test
    public void stoppedRetainedViewDoesNotStartReplacementEngine() throws Exception {
        presenter.setView(view());
        command(Command.TYPE_STOP);
        calls.clear();
        presenter.setView(view());
        presenter.onEngineInitialized();
        assertEquals(Arrays.asList("finishReally"), calls);
    }

    @Test
    public void physicalStopDoesNotFollowBackgroundBackAction() {
        presenter.setView(view());
        assertTrue(presenter.getController(PlayerUIController.class).onKeyDown(android.view.KeyEvent.KEYCODE_MEDIA_STOP));
        assertEquals(Arrays.asList("setPlayWhenReady=false", "blockEngine=false", "finishReally"), calls);
    }

    @Test
    public void stopBypassesBackgroundPlayback() throws Exception {
        presenter.setView(view());
        command(Command.TYPE_STOP);
        assertEquals(Arrays.asList("setPlayWhenReady=false", "blockEngine=false", "finishReally"), calls);
    }

    @Test
    public void disconnectLeavesPlaybackAlone() throws Exception {
        Video current = presenter.getVideo();
        presenter.setView(view());
        command(Command.TYPE_DISCONNECTED);
        assertSame(current, presenter.getVideo());
        assertTrue(calls.isEmpty());
    }

    @Test
    public void stopDoesNotCancelReplacementVideo() throws Exception {
        command(Command.TYPE_STOP);
        Video replacement = Video.from("replacement");
        presenter.onNewVideo(replacement);
        assertSame(replacement, presenter.getVideo());
        Field stopped = PlaybackPresenter.class.getDeclaredField("mStoppedBeforeAttach");
        stopped.setAccessible(true);
        assertFalse(stopped.getBoolean(presenter));
    }

    @Test
    public void localSelectionIsNotStoppedByPairedPhone() throws Exception {
        Video local = Video.from("local");
        presenter.onNewVideo(local);
        presenter.setView(view());
        command(Command.TYPE_STOP);
        assertSame(local, presenter.getVideo());
        assertTrue(calls.isEmpty());
    }

    @Test public void stoppedSenderCanNavigateWithoutReclaimingTheQueue() throws Exception {
        command(Command.TYPE_CONNECTED);
        command(Command.TYPE_STOP);
        assertFalse(remote.ownsCastQueue());
        android.app.Activity host=org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        android.app.Dialog dialog=new android.app.Dialog(host);
        dialog.show();
        com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.dialogFocus(dialog,true);
        try {
            command(Command.TYPE_DPAD);
            assertFalse(dialog.isShowing());
            assertFalse(remote.ownsCastQueue());
            assertTrue(remote.isCastConnected());
        } finally {
            com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog.dialogFocus(dialog,false);
            dialog.dismiss();
            host.finish();
            command(Command.TYPE_DISCONNECTED);
        }
    }

    @Test public void lateTransportCannotReclaimAnEmptyReceiver() throws Exception {
        command(Command.TYPE_CONNECTED);
        command(Command.TYPE_STOP);
        assertNull(presenter.getVideo());
        assertTrue(remote.isCastConnected());
        int[] late = {Command.TYPE_PAUSE, Command.TYPE_SEEK, Command.TYPE_NEXT, Command.TYPE_PREVIOUS};
        for (int type : late) {
            command(type);
            assertFalse("Stopped queue claimed by " + type, remote.ownsCastQueue());
            assertTrue(remote.isCastConnected());
        }
        command(Command.TYPE_DISCONNECTED);
        for (int type : late) {
            command(type);
            assertFalse("Detached receiver claimed by " + type, remote.ownsReceiver());
        }
    }

    @Test
    public void localQueueAndClearIntentStayInTheirOwnProfile() {
        assertQueueIsolation(true);
    }

    @Test
    public void sharedSettingsDoNotShareQueuesOrExplicitClearsAcrossAccounts() {
        assertQueueIsolation(false);
    }

    private void assertQueueIsolation(boolean separateSettings) {
        AppPrefs profiles = AppPrefs.instance(RuntimeEnvironment.getApplication());
        profiles.enableMultiProfiles(separateSettings);
        profiles.onAccountChanged(profile("alpha"));
        Playlist queue = Playlist.instance();
        queue.clear(); // Remove the startup fixture from setUp.
        queue.add(Video.from("local"));
        profiles.onAccountChanged(profile("alpha"));
        assertEquals(1, queue.queueSize());
        profiles.onAccountChanged(profile("bravo"));
        assertEquals(0, queue.queueSize());
        queue.add(Video.from("another"));
        assertTrue(queue.clearQueue(queue.orderRevision(), false));
        assertTrue(queue.wasQueueCleared());
        profiles.onAccountChanged(profile("alpha"));
        assertFalse(queue.wasQueueCleared());
    }
}
