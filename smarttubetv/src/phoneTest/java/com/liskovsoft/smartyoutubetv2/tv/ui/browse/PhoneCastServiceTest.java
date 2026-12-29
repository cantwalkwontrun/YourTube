package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.app.Notification;
import android.media.MediaMetadata;
import android.media.session.PlaybackState;
import android.media.AudioManager;
import android.media.VolumeProvider;
import android.os.Looper;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import java.util.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneCastServiceTest {
    private final List<Integer> steps=new ArrayList<>();
    private PhoneCastService.Route route;

    @Before public void create(){
        route=new PhoneCastService.Route(RuntimeEnvironment.getApplication(),steps::add);
    }
    @After public void close(){route.close();}

    // Enter Android's actual session handler instead of calling the provider directly.
    // Robolectric does not implement the system media controller's Binder transport.
    private static void dispatch(android.media.session.MediaSession session,int direction)throws Exception{
        android.media.session.MediaSessionManager.RemoteUserInfo caller=
                new android.media.session.MediaSessionManager.RemoteUserInfo("android",123,1000);
        java.lang.reflect.Method method=android.media.session.MediaSession.class.getDeclaredMethod(
                "dispatchAdjustVolume",caller.getClass(),int.class);
        method.setAccessible(true);
        method.invoke(session,caller,direction);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test public void latePausedReplyKeepsCardButRevokesStaleControls()throws Exception{
        checkStalledReply(false);
    }

    @Test public void optimisticPauseDoesNotExtendControlFreshness()throws Exception{
        checkStalledReply(true);
    }

    private void checkStalledReply(boolean pauseDuringStall)throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        com.liskovsoft.sharedutils.prefs.GlobalPreferences.instance(app);
        AppPrefs profiles=AppPrefs.instance(app);
        NearbyLink previous=NearbyLink.current();
        Runnable listener=NearbyLink.volumeChanged;
        NearbyLink phone=ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class,app));
        PhoneCastService service=Robolectric.buildService(PhoneCastService.class).create().get();
        try{
            NearbyLink.wifiPrefs(app).edit().putString("peer","fixture")
                    .putString("scope",profiles.activeScope()).putString("viewer",profiles.castScope()).apply();
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",phone);
            for(String flag:new String[]{"phone","online","casting","compatible"})ReflectionHelpers.setField(phone,flag,true);
            JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","video"))
                    .put("receiver","tv").put("queuePosition",1).put("revision",1)
                    .put("volumeKeys",true).put("playing",pauseDuringStall).put("moving",pauseDuringStall);
            ReflectionHelpers.setField(phone,"state",reply);
            android.os.SystemClock.sleep(1);
            ReflectionHelpers.setField(phone,"lastReply",android.os.SystemClock.elapsedRealtime());
            PhoneCastService.attach(app);
            service.onStartCommand(new android.content.Intent(),0,1);
            PhoneCastService.Route active=ReflectionHelpers.getStaticField(PhoneCastService.class,"route");
            assertNotNull(active);
            assertNotNull(active.provider);
            if(pauseDuringStall){
                assertEquals(PlaybackState.STATE_PLAYING,active.playback.getState());
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(2400,java.util.concurrent.TimeUnit.MILLISECONDS);
                assertTrue(NearbyLink.transport(reply,"pause",0));
            }
            assertEquals(PlaybackState.STATE_PAUSED,active.playback.getState());
            android.app.NotificationManager manager=app.getSystemService(android.app.NotificationManager.class);
            int cardId=ReflectionHelpers.getStaticField(PhoneCastService.class,"ID");
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(pauseDuringStall?100:2500,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertNotNull(active.provider);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(PlaybackState.STATE_CONNECTING,active.playback.getState());
            assertNotNull(Shadows.shadowOf(manager).getNotification(cardId));
            assertNull(NearbyLink.mediaOwner());
            assertSame(active,ReflectionHelpers.getStaticField(PhoneCastService.class,"route"));
            assertNull(active.provider);
            assertEquals(0L,active.playback.getActions());
            assertTrue(NearbyLink.mediaGraceRemaining(phone)>0);
            ReflectionHelpers.setField(phone,"disconnectPending",true);
            assertEquals(0L,NearbyLink.mediaGraceRemaining(phone));
            ReflectionHelpers.setField(phone,"disconnectPending",false);
            ReflectionHelpers.setField(phone,"online",false);
            assertEquals(0L,NearbyLink.mediaGraceRemaining(phone));
            ReflectionHelpers.setField(phone,"online",true);
            ReflectionHelpers.setField(phone,"lastReply",android.os.SystemClock.elapsedRealtime());
            NearbyLink.volumeChanged.run();
            assertSame(active,ReflectionHelpers.getStaticField(PhoneCastService.class,"route"));
            assertNotNull(active.provider);
            assertEquals(PlaybackState.STATE_PAUSED,active.playback.getState());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(4999,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertNotNull(Shadows.shadowOf(manager).getNotification(cardId));
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertNull(Shadows.shadowOf(manager).getNotification(cardId));
            assertNull(ReflectionHelpers.getStaticField(PhoneCastService.class,"route"));
            assertTrue(Shadows.shadowOf(service).isStoppedBySelf());
        }finally{
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",null);
            NearbyLink.volumeChanged.run();
            service.onDestroy();
            NearbyLink.volumeChanged=listener;
            ReflectionHelpers.setStaticField(NearbyLink.class,"link",previous);
            NearbyLink.wifiPrefs(app).edit().clear().apply();
        }
    }

    @Test public void systemSessionDeliversStepsWhileNoWindowExists()throws Exception{
        route.update(new JSONObject().put("volumeKeys",true).put("moving",true));
        dispatch(route.session,AudioManager.ADJUST_RAISE);
        dispatch(route.session,AudioManager.ADJUST_LOWER);
        assertEquals(Arrays.asList(1,-1),steps);
        route.close();
        dispatch(route.session,AudioManager.ADJUST_RAISE);
        assertEquals(2,steps.size());
    }

    @Test public void volumeWithoutActivityUsesRelativeStepsOnly()throws Exception{
        route.update(new JSONObject().put("volumeKeys",true).put("moving",true));
        assertTrue(route.session.isActive());
        assertEquals(VolumeProvider.VOLUME_CONTROL_RELATIVE,route.provider.getVolumeControl());
        route.provider.onAdjustVolume(AudioManager.ADJUST_RAISE);
        route.provider.onAdjustVolume(AudioManager.ADJUST_LOWER);
        route.provider.onAdjustVolume(AudioManager.ADJUST_MUTE);
        route.provider.onAdjustVolume(AudioManager.ADJUST_SAME);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(Arrays.asList(1,-1),steps);
    }

    @Test public void changingRouteInvalidatesOldProviderAndDisconnectStopsDelivery()throws Exception{
        JSONObject reply=new JSONObject().put("volumeKeys",true);
        route.update(reply);
        VolumeProvider old=route.provider;
        route.update(reply.put("volumeMax",20).put("volumeLevel",13));
        old.onAdjustVolume(1);
        assertEquals(13,route.provider.getCurrentVolume());
        assertEquals(20,route.provider.getMaxVolume());
        route.update(reply.put("volumeMax",20).put("volumeLevel",14));
        assertEquals(14,route.provider.getCurrentVolume());
        route.close();
        route.provider.onAdjustVolume(-1);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(steps.isEmpty());
    }

    @Test public void localVolumeKeepsCastControlsAndRejectsOldProvider()throws Exception{
        AppPrefs prefs=AppPrefs.instance(RuntimeEnvironment.getApplication());
        String key="mobile.v1.localVolumeKeys",saved=prefs.getProfileData(key);
        JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","video"))
                .put("moving",true).put("duration",60000).put("volumeKeys",true);
        try{
            prefs.setProfileData(key,"0");
            route.update(reply);
            VolumeProvider old=route.provider;
            assertNotNull(old);
            Object token=route.session.getSessionToken();
            prefs.setProfileData(key,"1");
            route.update(reply);
            assertNull(route.provider);
            assertTrue(route.session.isActive());
            assertEquals(token,castCard().extras.getParcelable(Notification.EXTRA_MEDIA_SESSION));
            assertCompactCastAction("Pause",1);
            assertTrue((route.playback.getActions() & PlaybackState.ACTION_SEEK_TO)!=0);
            old.onAdjustVolume(1);
            prefs.setProfileData(key,"0");
            route.update(reply);
            assertNotSame(old,route.provider);
            route.provider.onAdjustVolume(-1);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(Collections.singletonList(-1),steps);
        }finally{prefs.setProfileData(key,saved);}
    }

    @Test public void tvWithoutVolumeKeysStillHasPlaybackControls()throws Exception{
        route.update(new JSONObject().put("current",new JSONObject().put("id","video")));
        assertNull(route.provider);
        assertTrue(route.session.isActive());
        assertCompactCastAction("Play",2);
    }

    @Test public void repeatAndExpiryMatchForegroundQueue(){
        NearbyVolume volume=new NearbyVolume();
        volume.remote(1,1000,false);
        volume.remote(1,1100,false);
        volume.remote(-1,1150,false);
        assertEquals(1,volume.poll(1150));
        assertEquals(-1,volume.poll(1150));
        assertEquals(0,volume.poll(1150));
        volume.remote(1,2000,true);
        volume.remote(1,2050,true);
        volume.remote(1,2120,true);
        assertEquals(1,volume.poll(2120));
        assertEquals(1,volume.poll(2120));
        assertEquals(0,volume.poll(2120));
        volume.remote(-1,3000,true);
        assertEquals(0,volume.poll(3500));
        volume.remote(-1,4000,true);
        volume.clear();
        assertFalse(volume.ready());
    }

    @Test public void cardDisplaysCurrentVideoAndFollowsSeeksAndPauses()throws Exception{
        JSONObject video=new JSONObject().put("id","abcdefghijk").put("title","Video title").put("author","Channel");
        JSONObject reply=new JSONObject().put("current",video).put("duration",90000).put("position",12000).put("moving",true);
        route.update(reply);
        Notification.Builder builder=new Notification.Builder(RuntimeEnvironment.getApplication(),"cast").setSmallIcon(android.R.drawable.ic_media_play);
        route.decorate(RuntimeEnvironment.getApplication(),builder);
        Notification card=builder.build();
        assertEquals("Video title",card.extras.getCharSequence(Notification.EXTRA_TITLE));
        assertEquals("Channel",card.extras.getCharSequence(Notification.EXTRA_TEXT));
        assertEquals(route.session.getSessionToken(),card.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION));
        assertEquals(90000,route.metadata.getLong(MediaMetadata.METADATA_KEY_DURATION));
        assertEquals(12000,route.playback.getPosition());
        assertEquals(1f,route.playback.getPlaybackSpeed(),0f);
        assertTrue((route.playback.getActions() & PlaybackState.ACTION_SEEK_TO)!=0);
        MediaMetadata original=route.metadata;
        route.update(reply.put("position",43000));
        assertSame(original,route.metadata);
        assertEquals(43000,route.playback.getPosition());
        route.update(reply.put("moving",false));
        assertEquals(PlaybackState.STATE_PAUSED,route.playback.getState());
        assertEquals(0f,route.playback.getPlaybackSpeed(),0f);
        route.update(reply.put("playing",true));
        assertEquals(PlaybackState.STATE_BUFFERING,route.playback.getState());
        assertEquals(0f,route.playback.getPlaybackSpeed(),0f);
    }

    @Test public void liveAndEmptyStatesClearPreviousTimeline()throws Exception{
        route.update(new JSONObject().put("current",new JSONObject().put("id","first")).put("duration",15000).put("position",18000));
        assertEquals(15000,route.playback.getPosition());
        route.update(new JSONObject().put("current",new JSONObject().put("id","second").put("title","Live")).put("duration",-1));
        assertEquals("Live",route.metadata.getString(MediaMetadata.METADATA_KEY_TITLE));
        assertFalse(route.metadata.containsKey(MediaMetadata.METADATA_KEY_DURATION));
        assertEquals(0,route.playback.getActions() & PlaybackState.ACTION_SEEK_TO);
        assertEquals(PlaybackState.PLAYBACK_POSITION_UNKNOWN,route.playback.getPosition());
        route.update(new JSONObject());
        assertEquals("YourTube",route.metadata.getString(MediaMetadata.METADATA_KEY_TITLE));
        assertEquals(0,route.playback.getActions());
        assertEquals(PlaybackState.STATE_NONE,route.playback.getState());
    }

    @Test public void notificationOpensDetailsOnlyForItsOwnRoute() throws Exception {
        route.update(new JSONObject().put("current",new JSONObject().put("id","abcdefghijk")));
        android.content.Intent open=Shadows.shadowOf(castCard().contentIntent).getSavedIntent();
        assertEquals(BrowseActivity.class.getName(),open.getComponent().getClassName());
        assertTrue(route.matches(open.getAction()));
        assertTrue((route.playback.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT)!=0);
        route.close();
        assertFalse(route.matches(open.getAction()));
        route=new PhoneCastService.Route(RuntimeEnvironment.getApplication(),steps::add);
        assertFalse(route.matches(open.getAction()));
    }

    @Test public void noSessionStartWithoutLiveCast(){
        Application app=RuntimeEnvironment.getApplication();
        PhoneCastService.attach(app);
        assertNull(NearbyLink.mediaOwner());
        assertNull(NearbyLink.volumeOwner());
        assertNull(Shadows.shadowOf(app).getNextStartedService());
    }

    private Notification castCard(){
        Notification.Builder builder=new Notification.Builder(RuntimeEnvironment.getApplication(),"cast")
                .setSmallIcon(android.R.drawable.ic_media_play);
        route.decorate(RuntimeEnvironment.getApplication(),builder);
        return builder.build();
    }

    private void assertCompactCastAction(String label,int action){
        Notification card=castCard();
        assertNotNull(card.actions);
        assertEquals(1,card.actions.length);
        assertArrayEquals(new int[]{0},card.extras.getIntArray(Notification.EXTRA_COMPACT_ACTIONS));
        assertEquals(label,card.actions[0].title);
        android.content.Intent command=Shadows.shadowOf(card.actions[0].actionIntent).getSavedIntent();
        assertEquals(PhoneMediaButton.class.getName(),command.getComponent().getClassName());
        assertEquals(route.session.getSessionToken(),command.getParcelableExtra("token"));
        assertEquals(action,command.getIntExtra("action",-1));
    }

    @Test public void legacyCardRefreshesOnlyForMetadataOrButtonChanges() throws Exception {
        JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","abcdefghijk"))
                .put("duration",60000).put("moving",true);
        assertTrue(route.update(reply));
        assertCompactCastAction("Pause",1);
        MediaMetadata same=route.metadata;
        assertFalse(route.update(reply.put("position",4500)));
        assertEquals(4500,route.playback.getPosition());
        assertTrue(route.update(reply.put("moving",false)));
        assertSame(same,route.metadata);
        assertCompactCastAction("Play",2);
        assertTrue(route.update(reply.put("playing",true)));
        assertCompactCastAction("Pause",1);
        assertFalse(route.update(reply.put("moving",true)));
        assertTrue(route.update(reply.put("duration",61000)));
        assertTrue(route.update(new JSONObject()));
        Notification empty=castCard();
        assertTrue(empty.actions==null || empty.actions.length==0);
    }

    @Test public void staleLegacyButtonCannotControlReplacementVideoInSameSession() throws Exception {
        JSONObject video=new JSONObject().put("id","abcdefghijk");
        JSONObject reply=new JSONObject().put("current",video).put("moving",true).put("queuePosition",1);
        route.update(reply);
        android.app.PendingIntent original=castCard().actions[0].actionIntent;
        assertFalse(route.update(reply.put("position",5000)));
        assertFalse(Shadows.shadowOf(original).isCanceled());
        assertTrue(route.update(reply.put("queuePosition",2)));
        assertTrue(Shadows.shadowOf(original).isCanceled());
        android.app.PendingIntent replaced=castCard().actions[0].actionIntent;
        assertTrue(route.update(reply.put("revision",7)));
        assertTrue(Shadows.shadowOf(replaced).isCanceled());
        assertFalse(route.update(reply.put("revision",7)));
        android.app.PendingIntent repeated=castCard().actions[0].actionIntent;
        video.put("id","zyxwvutsrqp");
        assertTrue(route.update(reply));
        assertTrue(Shadows.shadowOf(repeated).isCanceled());
        android.app.PendingIntent last=castCard().actions[0].actionIntent;
        route.close();
        assertTrue(Shadows.shadowOf(last).isCanceled());
    }

    @Test public void notificationSkipFollowsQueueEndAndLoopChanges() throws Exception {
        JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","abcdefghijk"))
                .put("fullQueue",true).put("queue",new org.json.JSONArray().put("a").put("b")).put("queuePosition",2);
        route.update(reply);
        assertEquals(0,route.playback.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT);
        route.update(reply.put("loopQueue",true));
        assertTrue((route.playback.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT)!=0);
        route.update(reply.put("loopQueue",false).put("queuePosition",1));
        assertTrue((route.playback.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT)!=0);
    }

    @Test public void localAndReplacementSessionsCannotReuseCastButton() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","abcdefghijk")).put("moving",true);
        route.update(reply);
        android.app.PendingIntent old=castCard().actions[0].actionIntent;
        android.app.PendingIntent local=android.app.PendingIntent.getBroadcast(app,1,
                new android.content.Intent(app,PhoneMediaButton.class),android.app.PendingIntent.FLAG_IMMUTABLE);
        assertNotEquals(local,old);
        route.close();
        route=new PhoneCastService.Route(app,steps::add);
        route.update(reply);
        assertNotEquals(old,castCard().actions[0].actionIntent);
    }

    @Test public void android13AndLaterUseOnlyTheNativeSessionControls(){
        assertEquals(1,PhoneCastService.Route.legacyButton(32,PlaybackState.STATE_PLAYING));
        assertEquals(0,PhoneCastService.Route.legacyButton(33,PlaybackState.STATE_PLAYING));
        assertEquals(0,PhoneCastService.Route.legacyButton(34,PlaybackState.STATE_PAUSED));
    }

    @Test public void castCardUsesTvRateOnlyWhileMoving() throws Exception {
        JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","abcdefghijk"))
                .put("duration",60000).put("moving",true);
        route.update(reply);
        assertEquals(1f,route.playback.getPlaybackSpeed(),0f);
        for(float speed:new float[]{.5f,2f}){
            assertFalse(route.update(reply.put("speed",speed)));
            assertEquals(speed,route.playback.getPlaybackSpeed(),0f);
        }
        route.update(reply.put("speed",-1));
        assertEquals(1f,route.playback.getPlaybackSpeed(),0f);
        route.update(reply.put("speed",2).put("moving",false).put("playing",true));
        assertEquals(0f,route.playback.getPlaybackSpeed(),0f);
        route.update(reply.put("playing",false));
        assertEquals(0f,route.playback.getPlaybackSpeed(),0f);
    }

    @Test public void pauseAndResumeWhileTvBuffersKeepThePlayheadStill() throws Exception {
        JSONObject reply = new JSONObject().put("current", new JSONObject().put("id", "abcdefghijk"))
                .put("duration", 60000).put("position", 12000).put("moving", true)
                .put("buffering", true).put("playing", true);
        route.update(reply);
        assertEquals(PlaybackState.STATE_BUFFERING, route.playback.getState());
        assertEquals(0f, route.playback.getPlaybackSpeed(), 0f);
        route.update(reply.put("playing", false));
        assertEquals(PlaybackState.STATE_PAUSED, route.playback.getState());
        assertEquals(12000, route.playback.getPosition());
        route.update(reply.put("playing", true));
        assertEquals(PlaybackState.STATE_BUFFERING, route.playback.getState());
        route.update(reply.put("buffering", false));
        assertEquals(PlaybackState.STATE_PLAYING, route.playback.getState());
    }

    @Test public void confirmedPauseOverridesResidualMovement() throws Exception {
        JSONObject reply=new JSONObject().put("current",new JSONObject().put("id","abcdefghijk"))
                .put("duration",60000).put("moving",true);
        route.update(reply);
        assertEquals(PlaybackState.STATE_PLAYING,route.playback.getState());
        route.update(reply.put("playing",false));
        assertEquals(PlaybackState.STATE_PAUSED,route.playback.getState());
        assertEquals(0f,route.playback.getPlaybackSpeed(),0f);
    }
}
