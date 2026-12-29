package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.*;
import android.graphics.drawable.DrawableContainer;
import android.view.MotionEvent;
import android.view.View;
import com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import android.support.v4.media.MediaMetadataCompat;
import android.media.session.MediaSession;
import android.support.v4.media.session.PlaybackStateCompat;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class PhoneLockPlaybackTest {
    @Test public void existingHighlightStopsFadingOnNextPressAfterReducingMotion(){
        Application app=RuntimeEnvironment.getApplication();
        AppPrefs prefs=AppPrefs.instance(app);
        String saved=prefs.getProfileData(YourTubeAppearance.KEY);
        MotionEvent down=MotionEvent.obtain(0,0,MotionEvent.ACTION_DOWN,1,1,0);
        try{
            View row=new View(app);
            PhoneMotion.responsive(row);
            DrawableContainer highlight=(DrawableContainer)row.getForeground();
            highlight.setExitFadeDuration(115);
            prefs.setProfileData(YourTubeAppearance.KEY,"{\"reduceMotion\":true}");
            row.dispatchTouchEvent(down);
            assertEquals(0,((DrawableContainer.DrawableContainerState)highlight.getConstantState()).getExitFadeDuration());
            assertNull(row.getStateListAnimator());
        }finally{
            down.recycle();
            prefs.setProfileData(YourTubeAppearance.KEY,saved);
        }
    }

    @Test public void miniPipDismissalSurvivesEitherCallbackOrderButNotExpansion(){
        PhoneScreen.MiniPipSession pip=new PhoneScreen.MiniPipSession();
        pip.changed(true);
        pip.changed(false);
        assertTrue(pip.stopped());
        assertFalse(pip.stopped());
        pip.changed(true);
        assertTrue(pip.stopped());
        pip.changed(false);
        assertFalse(pip.stopped());
        pip.changed(true);
        pip.changed(false);
        pip.resumed();
        assertFalse(pip.stopped());
    }

    @Test public void homePipDistinguishesFirstRunFromDisabledAndReplacesBackOnly(){
        Application app=RuntimeEnvironment.getApplication();
        AppPrefs prefs=AppPrefs.instance(app);
        PlayerData player=PlayerData.instance(app);
        GeneralData general=GeneralData.instance(app);
        String key="mobile.v1.noPip",saved=prefs.getProfileData(key);
        int mode=player.getBackgroundMode(),shortcut=general.getBackgroundPlaybackShortcut();
        try{
            player.setBackgroundMode(PlayerData.BACKGROUND_MODE_DEFAULT);
            prefs.setProfileData(key,"0");
            assertEquals(PlayerData.BACKGROUND_MODE_PIP,player.effectiveBackgroundMode());
            player.setHomePip(general,true);
            player.setHomePip(general,false);
            assertEquals(PlayerData.BACKGROUND_MODE_DEFAULT,player.effectiveBackgroundMode());
            player.setBackgroundMode(PlayerData.BACKGROUND_MODE_SOUND);
            general.setBackgroundPlaybackShortcut(GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_BACK);
            player.setHomePip(general,true);
            assertEquals(GeneralData.BACKGROUND_PLAYBACK_SHORTCUT_HOME,player.effectiveShortcut(general));
            assertEquals(PlayerData.BACKGROUND_MODE_PIP,player.effectiveBackgroundMode());
        }finally{
            prefs.setProfileData(key,saved);
            player.setBackgroundMode(mode);
            general.setBackgroundPlaybackShortcut(shortcut);
        }
    }

    @Test public void lockIsDistinctFromHomeAndExplicitExit(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        PowerManager power=(PowerManager)host.getSystemService(Context.POWER_SERVICE);
        shadowOf(power).setIsInteractive(true);
        assertFalse(PhoneScreen.keepOnLock(host));
        shadowOf(power).setIsInteractive(false);
        assertTrue(PhoneScreen.keepOnLock(host));
        host.finish();
        assertFalse(PhoneScreen.keepOnLock(host));
        assertFalse(PhoneScreen.keepOnLock(null));
    }
    // Robolectric 4.6 stubs the system session service. Supply two distinct binder tokens.
    private MediaSession.Token token(){
        android.os.Parcel parcel=android.os.Parcel.obtain();
        try{
            parcel.writeStrongBinder(new android.os.Binder());
            parcel.setDataPosition(0);
            return MediaSession.Token.CREATOR.createFromParcel(parcel);
        }finally{parcel.recycle();}
    }

    @Test public void confirmedCastHidesLocalControlsUntilDisconnect() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        NotificationManager manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        java.lang.reflect.Constructor<NearbyLink> ctor=NearbyLink.class.getDeclaredConstructor(Context.class);
        ctor.setAccessible(true);
        NearbyLink stub=ctor.newInstance(app);
        java.lang.reflect.Field link=NearbyLink.class.getDeclaredField("link");
        link.setAccessible(true);
        Object previous=link.get(null);
        PhoneMedia local=new PhoneMedia(app,null,token());
        MediaMetadataCompat metadata=new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE,"Local").build();
        PlaybackStateCompat paused=new PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_PAUSED,1234,0f).build();
        try{
            link.set(null,stub);
            assertTrue(PhoneScreen.localMediaAllowed());
            local.publish(true,metadata,paused);
            Notification card=shadowOf(manager).getNotification(PhoneMedia.ID);
            assertEquals("Play",card.actions[1].title);
            assertEquals("Next",card.actions[2].title);
            org.robolectric.util.ReflectionHelpers.setField(stub,"casting",true);
            assertFalse(PhoneScreen.localMediaAllowed());
            local.publish(true,metadata,paused);
            assertNull(shadowOf(manager).getNotification(PhoneMedia.ID));
            // Late metadata callbacks must not restore the paused controls.
            local.publish(true,metadata,paused);
            assertNull(shadowOf(manager).getNotification(PhoneMedia.ID));
            org.robolectric.util.ReflectionHelpers.setField(stub,"casting",false);
            assertTrue(PhoneScreen.localMediaAllowed());
            local.publish(true,metadata,paused);
            assertEquals("Play",shadowOf(manager).getNotification(PhoneMedia.ID).actions[1].title);
        }finally{
            link.set(null,previous);
            local.close();
        }
    }

    @Test public void lateUpdateAndCloseCannotRemoveNewPausedSession(){
        Application app=RuntimeEnvironment.getApplication();
        NotificationManager manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        MediaSession.Token first=token(),second=token();
        assertNotEquals(first,second);
        PhoneMedia a=new PhoneMedia(app,null,first),b=new PhoneMedia(app,null,second);
        try{
            MediaMetadataCompat metadata=new MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE,"Playback").build();
            PlaybackStateCompat playing=new PlaybackStateCompat.Builder()
                    .setState(PlaybackStateCompat.STATE_PLAYING,1000,1f).build();
            PlaybackStateCompat paused=new PlaybackStateCompat.Builder()
                    .setState(PlaybackStateCompat.STATE_PAUSED,1000,0f).build();
            a.publish(true,metadata,playing);
            PendingIntent oldNext=shadowOf(manager).getNotification(PhoneMedia.ID).actions[2].actionIntent;
            b.publish(true,metadata,playing);
            PendingIntent newNext=shadowOf(manager).getNotification(PhoneMedia.ID).actions[2].actionIntent;
            assertNotEquals(oldNext,newNext);
            assertEquals(first,shadowOf(oldNext).getSavedIntent().getParcelableExtra("token"));
            assertEquals(second,shadowOf(newNext).getSavedIntent().getParcelableExtra("token"));
            b.publish(true,metadata,paused);
            a.publish(true,metadata,paused);
            a.close();
            Notification notice=shadowOf(manager).getNotification(PhoneMedia.ID);
            assertNotNull(notice);
            assertEquals(newNext,notice.actions[2].actionIntent);
            assertEquals("Play",notice.actions[1].title);
            Intent play=shadowOf(notice.actions[1].actionIntent).getSavedIntent();
            assertEquals(second,play.getParcelableExtra("token"));
            b.close();
            assertNull(shadowOf(manager).getNotification(PhoneMedia.ID));
            PhonePlaybackService late=Robolectric.buildService(PhonePlaybackService.class).create().get();
            try{
                late.onStartCommand(new Intent(),0,1);
                assertFalse(late.holdsCpu());
                assertNull(shadowOf(manager).getNotification(PhoneMedia.ID));
            }finally{late.onDestroy();}
        }finally{
            a.close();b.close();
        }
    }

    @Test public void pauseKeepsResumeControlsAfterServiceDestruction(){
        checkPausedControls(false);
    }

    @Test public void pauseBeforeServiceStartKeepsResumeControls(){
        checkPausedControls(true);
    }

    private void checkPausedControls(boolean pauseBeforeStart){
        Application app=RuntimeEnvironment.getApplication();
        NotificationManager manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
        MediaSession.Token token=token();
        PhoneMedia media=new PhoneMedia(app,null,token);
        MediaMetadataCompat metadata=new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE,"Playback").build();
        PlaybackStateCompat playing=new PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_PLAYING,1000,1f).build();
        PlaybackStateCompat paused=new PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_PAUSED,2000,0f).build();
        try{
            media.publish(true,metadata,playing);
            if(pauseBeforeStart)media.publish(true,metadata,paused);
            PhonePlaybackService service=Robolectric.buildService(PhonePlaybackService.class).create().get();
            try{
                service.onStartCommand(new Intent(),0,1);
                assertEquals(!pauseBeforeStart,service.holdsCpu());
                if(!pauseBeforeStart)media.publish(true,metadata,paused);
                assertFalse(service.holdsCpu());
                assertTrue(shadowOf(service).isStoppedBySelf());
                assertNotNull(shadowOf(manager).getNotification(PhoneMedia.ID));
            }finally{service.onDestroy();}
            Notification card=shadowOf(manager).getNotification(PhoneMedia.ID);
            assertNotNull("Paused controls disappeared on service destruction",card);
            assertEquals("Play",card.actions[1].title);
            assertEquals(token,shadowOf(card.actions[1].actionIntent).getSavedIntent().getParcelableExtra("token"));
            media.publish(true,metadata,playing);
            PhonePlaybackService resumed=Robolectric.buildService(PhonePlaybackService.class).create().get();
            try{
                resumed.onStartCommand(new Intent(),0,2);
                assertTrue(resumed.holdsCpu());
                assertEquals("Pause",shadowOf(manager).getNotification(PhoneMedia.ID).actions[1].title);
                media.close();
                assertFalse(resumed.holdsCpu());
            }finally{resumed.onDestroy();}
            assertNull(shadowOf(manager).getNotification(PhoneMedia.ID));
        }finally{media.close();}
    }

    @Test public void autoplayRetainsServiceOnlyDuringRequestedHandoff(){
        checkHandoff(false,false);
    }
    @Test public void stopDuringHandoffReleasesServiceImmediately(){
        checkHandoff(true,false);
    }
    @Test public void stalledHandoffCannotExtendWakeLockWithMetadata(){
        checkHandoff(false,true);
    }
    private void checkHandoff(boolean stop,boolean stall){
        Application app=RuntimeEnvironment.getApplication();
        boolean[] requested={true};
        PhoneMedia media=new PhoneMedia(app,null,token(),()->requested[0]);
        MediaMetadataCompat metadata=new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE,"First").build();
        PlaybackStateCompat playing=new PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_PLAYING,1000,1f).build();
        PlaybackStateCompat ended=new PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_STOPPED,1000,0f).build();
        PlaybackStateCompat idle=new PlaybackStateCompat.Builder()
                .setState(PlaybackStateCompat.STATE_NONE,0,0f).build();
        PhonePlaybackService service=Robolectric.buildService(PhonePlaybackService.class).create().get();
        try{
            media.publish(true,metadata,playing);
            service.onStartCommand(new Intent(),0,1);
            media.publish(true,metadata,ended);
            shadowOf(android.os.Looper.getMainLooper()).idleFor(5000,java.util.concurrent.TimeUnit.MILLISECONDS);
            media.publish(true,null,idle);
            assertTrue(service.holdsCpu());
            if(stop){
                requested[0]=false;
                media.publish(true,metadata,idle);
                assertFalse(service.holdsCpu());
            }else if(!stall){
                media.publish(true,metadata,playing);
            }
            shadowOf(android.os.Looper.getMainLooper()).idleFor(PhoneMedia.HANDOFF_MS-5000,java.util.concurrent.TimeUnit.MILLISECONDS);
            assertEquals(!stop && !stall,service.holdsCpu());
            assertEquals(stop || stall,shadowOf(service).isStoppedBySelf());
            if(!stop && !stall){
                requested[0]=false;
                media.publish(true,metadata,ended);
                assertFalse(service.holdsCpu());
            }
            assertNull(shadowOf((NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE))
                    .getNotification(PhoneMedia.ID));
        }finally{media.close();service.onDestroy();}
    }

    @Test public void serviceRetainsCpuUntilCurrentSessionPauses(){
        Application app=RuntimeEnvironment.getApplication();
        Object first=new Object(),second=new Object();
        Notification n=new Notification.Builder(app,"test").setSmallIcon(android.R.drawable.ic_media_play).build();
        PhonePlaybackService.playing(app,first,n);
        PhonePlaybackService service=Robolectric.buildService(PhonePlaybackService.class).create().get();
        try {
            assertEquals(Service.START_NOT_STICKY,service.onStartCommand(new Intent(),0,1));
            assertTrue(service.holdsCpu());
            PhonePlaybackService.playing(app,second,n);
            PhonePlaybackService.end(first,null);
            assertTrue(service.holdsCpu());
            PhonePlaybackService.end(second,n);
            assertFalse(service.holdsCpu());
        }finally{service.onDestroy();}
    }
    @Test public void immediateStopBeforeServiceStartsDoesNotHoldCpu(){
        Object token=new Object();
        Application app=RuntimeEnvironment.getApplication();
        PhonePlaybackService.playing(app,token,new Notification.Builder(app,"test").setSmallIcon(android.R.drawable.ic_media_play).build());
        PhonePlaybackService.end(token,null);
        PhonePlaybackService service=Robolectric.buildService(PhonePlaybackService.class).create().get();
        try{
            service.onStartCommand(new Intent(),0,1);
            assertFalse(service.holdsCpu());
        }finally{service.onDestroy();}
    }
}
