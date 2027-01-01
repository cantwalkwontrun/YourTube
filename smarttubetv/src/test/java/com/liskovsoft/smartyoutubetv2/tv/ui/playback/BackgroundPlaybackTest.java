package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Application;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.controller.ExoPlayerController;
import com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar.StoryboardSeekDataProvider;
import org.robolectric.util.ReflectionHelpers;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import java.lang.reflect.Field;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.FeedOptions;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.NearbyLink;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class BackgroundPlaybackTest {
    @Test public void refreshRateSwitchOnlyFiltersTemporaryBackgroundPause(){
        assertTrue(PlaybackFragment.suppressAfrPause(false,false,100));
        assertFalse(PlaybackFragment.suppressAfrPause(true,false,100));
        assertFalse(PlaybackFragment.suppressAfrPause(false,true,100));
        assertFalse(PlaybackFragment.suppressAfrPause(false,false,5000));
        assertFalse(PlaybackFragment.suppressAfrPause(false,false,-1));
    }

    private static final class RecordingFragment extends PlaybackFragment {
        boolean destroyed;
        boolean released;

        @Override public void onDestroy() {
            destroyed = true;
        }

        @Override public void maybeReleasePlayer() {
            if (!isEngineBlocked()) released = true;
        }
    }

    @Test public void losingVisibleBehindDoesNotDestroyLiveFragment() throws Exception {
        PlaybackActivity activity = new PlaybackActivity();
        RecordingFragment fragment = new RecordingFragment();
        fragment.blockEngine(true);
        Field field = PlaybackActivity.class.getDeclaredField("mPlaybackFragment");
        field.setAccessible(true);
        field.set(activity, fragment);
        activity.onVisibleBehindCanceled();
        assertFalse(fragment.destroyed);
        assertTrue(fragment.released);
    }

    @Test public void forceFinishOverridesPipAndBackgroundRetention() throws Exception {
        RecordingFragment fragment = new RecordingFragment();
        Field field = PlaybackFragment.class.getDeclaredField("mPlaybackPresenter");
        field.setAccessible(true);
        field.set(fragment, PlaybackPresenter.instance(RuntimeEnvironment.getApplication()));
        fragment.blockEngine(true);
        fragment.maybeReleasePlayer();
        assertFalse(fragment.released);
        fragment.onFinish();
        assertFalse(fragment.isEngineBlocked());
        assertTrue(fragment.released);
    }

    @Test public void resetDropsPreviousSeekPositionsBeforeNextMetadataArrives() {
        Application app = RuntimeEnvironment.getApplication();
        StoryboardSeekDataProvider provider = new StoryboardSeekDataProvider(app);
        Object manager = ReflectionHelpers.getField(provider, "mStoryboardManager");
        ReflectionHelpers.setField(manager, "mSeekPositions", new long[12]);
        io.reactivex.disposables.Disposable request = io.reactivex.disposables.Disposables.empty();
        ReflectionHelpers.setField(manager, "mFormatAction", request);
        PlaybackFragment fragment = new PlaybackFragment() {
            @Override StoryboardSeekDataProvider previews() { return provider; }
            @Override public void showBackgroundColor(int colorResId) {}
        };
        ExoPlayerController engine = new ExoPlayerController(app, null);
        ReflectionHelpers.setField(fragment, "mExoPlayerController", engine);
        try {
            assertNotNull(provider.getSeekPositions());
            fragment.resetPlayerState();
            assertNull(provider.getSeekPositions());
            assertTrue(request.isDisposed());
        } finally {
            engine.release();
        }
    }

    @Test public void compactControlsForwardDigitsOnlyOnceForTheDisplayedVideo() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        class Probe extends PlaybackFragment {
            Video item = Video.from("01234567890");
            int hits;
            long duration = 60000L, revision;
            boolean playing = true;
            @Override public Video getVideo() { return item; }
            @Override public boolean isEngineInitialized() { return true; }
            @Override public long getDurationMs() { return duration; }
            @Override public long getPositionMs() { return 0L; }
            @Override public float getSpeed() { return 1f; }
            @Override public boolean getPlayWhenReady() { return playing; }
            @Override public boolean isPlaying() { return playing; }
            @Override public void setPlayWhenReady(boolean value) { playing = value; revision++; }
            @Override public long transportRevision() { return revision; }
            @Override boolean handleMappedButton(int key) {
                assertEquals(KeyEvent.KEYCODE_5, key);
                hits++;
                return false;
            }
        }
        Probe p = new Probe();
        CinemaControls controls = new CinemaControls(host, p);
        PlayerData data = PlayerData.instance(host);
        boolean saved = data.isNumberKeySeekEnabled(), pause = data.isSeekConfirmPauseEnabled();
        KeyEvent digit = new KeyEvent(1, 1, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5, 0);
        KeyEvent release = new KeyEvent(1, 3, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_5, 0);
        try {
            data.setNumberKeySeekEnabled(true);
            assertFalse(controls.handle(digit)); // Hidden controls defer to Leanback.
            controls.setVisibility(android.view.View.VISIBLE);
            org.robolectric.util.ReflectionHelpers.setField(controls, "playingId", p.item.videoId);
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(new KeyEvent(1, 2, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_5, 1)));
            assertTrue(controls.handle(release));
            assertEquals(1, p.hits);
            data.setNumberKeySeekEnabled(false);
            assertFalse(controls.handle(digit));
            data.setNumberKeySeekEnabled(true);
            p.duration = 0;
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(release));
            assertEquals(1, p.hits);
            p.duration = 60000L;
            data.setSeekConfirmPauseEnabled(true);
            assertTrue(controls.handle(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP)));
            assertTrue(controls.handle(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP)));
            assertFalse(p.playing);
            p.setPlayWhenReady(false); // A later pause now owns transport.
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(release));
            assertFalse(p.playing);
            assertEquals(2, p.hits);
            p.item = Video.from("abcdefghijk");
            assertTrue(controls.handle(digit));
            assertTrue(controls.handle(release));
            assertEquals(2, p.hits);
        } finally {
            controls.close();
            data.setNumberKeySeekEnabled(saved);
            data.setSeekConfirmPauseEnabled(pause);
        }
    }

    @Test public void phoneTransportOverridesEarlierSessionCommandBeforeTracksAttach() {
        Video item = Video.from("01234567890");
        item.incognito = true;
        class Probe extends PlaybackFragment {
            boolean ready;
            @Override public Video getVideo() { return item; }
            @Override public boolean isEngineInitialized() { return true; }
            @Override public boolean containsMedia() { return false; }
            @Override public boolean isOverlayShown() { return true; }
            @Override public boolean getPlayWhenReady() { return ready; }
            @Override public void setPlayWhenReady(boolean play) { ready = play; }
            @Override public void setPitch(float pitch) {}
            @Override public void setVolume(float volume) {}
        }
        Probe player = new Probe();
        PlaybackActivity activity = new PlaybackActivity();
        PlaybackPresenter presenter = PlaybackPresenter.instance(RuntimeEnvironment.getApplication());
        ReflectionHelpers.setField(activity, "mPlaybackFragment", player);
        ReflectionHelpers.setField(player, "mPlaybackPresenter", presenter);
        presenter.setView(player);
        ReflectionHelpers.setField(presenter, "mVideo", new java.lang.ref.WeakReference<>(item));
        com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController state =
                presenter.getController(com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.VideoStateController.class);
        try {
            for (boolean initial : new boolean[]{true, false}) {
                state.onNewVideo(item);
                if (initial) presenter.onPlayClicked();
                else presenter.onPauseClicked();
                player.setPlayWhenReady(initial);
                activity.phoneAction(1);
                assertEquals(!initial, player.ready);
                state.onVideoLoaded(item);
                assertEquals(!initial, player.ready);
            }
            Application app = RuntimeEnvironment.getApplication();
            com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs =
                    com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(app);
            String key = com.liskovsoft.smartyoutubetv2.common.prefs.YourTubeAppearance.KEY;
            String previous = prefs.getProfileData(key);
            try {
                assertTrue(prefs.setProfileData(key, "{\"homePlayback\":2}"));
                state.onNewVideo(item);
                presenter.onPlayClicked();
                player.setPlayWhenReady(true);
                android.content.BroadcastReceiver dream = ReflectionHelpers.getField(activity, "dreamReceiver");
                dream.onReceive(app, new android.content.Intent(android.content.Intent.ACTION_DREAMING_STARTED));
                assertFalse(player.ready);
                state.onVideoLoaded(item);
                assertFalse(player.ready);
            } finally {
                prefs.setProfileData(key, previous == null ? "{}" : previous);
            }
        } finally {
            state.onFinish();
            presenter.setView(null);
            ReflectionHelpers.setField(presenter, "mVideo", null);
        }
    }

    @Test public void videoDeadlinesUsePlaybackSpeedBeforeRealtimeCorrections() throws Exception {
        class Probe extends com.google.android.exoplayer2.video.MediaCodecVideoRenderer {
            long early;
            Probe() {
                super(RuntimeEnvironment.getApplication(),
                        com.google.android.exoplayer2.mediacodec.MediaCodecSelector.DEFAULT);
            }
            @Override protected boolean isBufferLate(long us) { early = us; return false; }
            long deadline(long deltaUs) throws Exception {
                // Before a surface is attached the renderer evaluates lateness without a codec.
                early = Long.MIN_VALUE;
                processOutputBuffer(9_000_000L, 0, null, null, 0, 0,
                        9_000_000L + deltaUs, false, false, null);
                return early;
            }
        }
        Probe renderer = new Probe();
        assertEquals(40_000L, renderer.deadline(40_000L));
        renderer.setOperatingRate(2f);
        assertEquals(20_000L, renderer.deadline(40_000L));
        assertEquals(-20_000L, renderer.deadline(-40_000L));
        renderer.setOperatingRate(.5f);
        assertEquals(80_000L, renderer.deadline(40_000L));
        renderer.setOperatingRate(1f);
        assertEquals(-40_000L, renderer.deadline(-40_000L));
        for (int delay : new int[]{200, -200, 0}) {
            renderer.setAudioDelayMs(delay);
            for (float rate : new float[]{.5f, 1f, 2f}) {
                renderer.setOperatingRate(rate);
                assertEquals(40_000L - delay * 1000L, renderer.deadline((long) (40_000L * rate)));
            }
        }
    }

    @Test public void smoothingFollowsRateAndResetsOnReturnToNormal() {
        com.google.android.exoplayer2.video.VideoFrameReleaseTimeHelper helper =
                new com.google.android.exoplayer2.video.VideoFrameReleaseTimeHelper();
        for (float speed : new float[]{2f, .5f, 1f}) {
            long periodNs = (long) (40_000_000L / speed);
            long start = 1_000_000_000L;
            for (int i = 0; i <= 6; i++) {
                long expected = start + i * periodNs;
                long jitter = i == 6 ? 3_000_000L : 0;
                assertEquals(expected,
                        helper.adjustReleaseTime(i * 40_000L, expected + jitter, speed));
            }
        }
        // The PTS is unchanged at the rate boundary. The previous smoothing history must expire.
        helper = new com.google.android.exoplayer2.video.VideoFrameReleaseTimeHelper();
        for (int i = -6; i <= 0; i++) {
            helper.adjustReleaseTime(i * 40_000L, 1_000_000_000L + i * 20_000_000L, 2f);
        }
        assertEquals(1_003_000_000L, helper.adjustReleaseTime(0, 1_003_000_000L));
    }

    @Test public void audioSyncFixIsPerSinkAndSurvivesSeekAndTrackReplacement() throws Exception {
        com.google.android.exoplayer2.audio.DefaultAudioSink fixed =
                new com.google.android.exoplayer2.audio.DefaultAudioSink(
                        null, new com.google.android.exoplayer2.audio.AudioProcessor[0]);
        com.google.android.exoplayer2.audio.DefaultAudioSink normal =
                new com.google.android.exoplayer2.audio.DefaultAudioSink(
                        null, new com.google.android.exoplayer2.audio.AudioProcessor[0]);
        fixed.setAudioSyncFixEnabled(true);
        try {
            Object previousPoller = null;
            for (int pass = 0; pass < 3; pass++) {
                if (pass == 1) fixed.flush(); // MediaCodecAudioRenderer.onPositionReset
                if (pass == 2) fixed.reset();
                fixed.configure(com.google.android.exoplayer2.C.ENCODING_PCM_16BIT, 2, 44100, 4096, null, 0, 0);
                // The sink initializes its track before returning for an empty buffer. Never play audio.
                fixed.handleBuffer(java.nio.ByteBuffer.allocateDirect(0), 0L);
                Object tracker = ReflectionHelpers.getField(fixed, "audioTrackPositionTracker");
                Object poller = ReflectionHelpers.getField(tracker, "audioTimestampPoller");
                assertNotNull(poller);
                assertNotSame(previousPoller, poller);
                assertEquals(0L, (long) ReflectionHelpers.<Long>getField(tracker, "lastLatencySampleTimeUs"));
                ReflectionHelpers.setField(tracker, "lastLatencySampleTimeUs", 123456789L);
                previousPoller = poller;
                assertFalse(ReflectionHelpers.<Boolean>callInstanceMethod(tracker, "shouldUseAudioTimestamp"));
                if (pass == 0) {
                    normal.configure(com.google.android.exoplayer2.C.ENCODING_PCM_16BIT, 2, 44100, 4096, null, 0, 0);
                    normal.handleBuffer(java.nio.ByteBuffer.allocateDirect(0), 0L);
                    Object other = ReflectionHelpers.getField(normal, "audioTrackPositionTracker");
                    assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(other, "shouldUseAudioTimestamp"));
                }
                // Only the legacy Dolby passthrough route requires the timestamp even with the fix.
                ReflectionHelpers.setField(tracker, "applyDolbyPassThroughQuirk", true);
                assertTrue(ReflectionHelpers.<Boolean>callInstanceMethod(tracker, "shouldUseAudioTimestamp"));
                ReflectionHelpers.setField(tracker, "applyDolbyPassThroughQuirk", false);
            }
        } finally {
            fixed.reset();
            normal.reset();
        }
    }

    @Test public void audioClockExcludesPendingPitchPeriodsAcrossRateChangesAndDrain() throws Exception {
        com.google.android.exoplayer2.audio.SonicAudioProcessor processor =
                new com.google.android.exoplayer2.audio.SonicAudioProcessor();
        for (int channels : new int[]{1, 2}) {
            processor.configure(48_000, channels, com.google.android.exoplayer2.C.ENCODING_PCM_16BIT);
            for (float speed : new float[]{2f, .5f}) {
                processor.setSpeed(speed);
                processor.flush();
                long expected = (long) (80_000L * speed);
                assertEquals(expected, processor.scaleDurationForSpeedup(80_000L));
                // 200 ms of silence. No device or audio output. Sonic retains a partial period.
                processor.queueInput(java.nio.ByteBuffer.allocateDirect(9_600 * channels * 2)
                        .order(java.nio.ByteOrder.nativeOrder()));
                int initial = processor.getOutput().remaining();
                int total = (int) (9_600 * channels * 2 / speed);
                assertTrue(initial >= 1024 && initial < total);
                assertEquals(expected, processor.scaleDurationForSpeedup(80_000L));
                processor.queueEndOfStream();
                assertEquals(expected, processor.scaleDurationForSpeedup(80_000L));
                processor.queueInput(com.google.android.exoplayer2.audio.AudioProcessor.EMPTY_BUFFER);
                assertEquals(total, initial + processor.getOutput().remaining());
                assertTrue(processor.isEnded());
                assertEquals(expected, processor.scaleDurationForSpeedup(80_000L));
            }
        }
        processor.setSpeed(1f);
        assertEquals(80_000L, processor.scaleDurationForSpeedup(80_000L));
        processor.reset();
    }

    @Test public void resampledAudioClockAlsoExcludesUnprocessedInput() throws Exception {
        com.google.android.exoplayer2.audio.SonicAudioProcessor processor =
                new com.google.android.exoplayer2.audio.SonicAudioProcessor();
        processor.setOutputSampleRateHz(24_000);
        processor.configure(48_000, 1, com.google.android.exoplayer2.C.ENCODING_PCM_16BIT);
        processor.setSpeed(2f);
        processor.flush();
        processor.queueInput(java.nio.ByteBuffer.allocateDirect(9_600 * 2)
                .order(java.nio.ByteOrder.nativeOrder()));
        assertTrue(processor.getOutput().remaining() >= 1024);
        assertEquals(160_000L, processor.scaleDurationForSpeedup(80_000L));
        processor.reset();
    }

    @Test public void audioProcessingDisablesTunnelingOnlyForTheCurrentEngine() {
        com.google.android.exoplayer2.trackselection.DefaultTrackSelector selector =
                new com.google.android.exoplayer2.trackselection.DefaultTrackSelector();
        selector.setParameters(selector.buildUponParameters().setTunnelingAudioSessionId(23));
        com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.TrackSelectorManager manager =
                new com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.TrackSelectorManager(
                        RuntimeEnvironment.getApplication());
        manager.setTrackSelector(selector);
        assertEquals(23, selector.getParameters().tunnelingAudioSessionId);
        manager.disableTunnelingForAudioProcessing();
        assertEquals(com.google.android.exoplayer2.C.AUDIO_SESSION_ID_UNSET, selector.getParameters().tunnelingAudioSessionId);
    }

    @Test public void twentyFourHzSubmissionLeadDoesNotDropAnOnTimeFrame() throws Exception {
        class Probe extends com.google.android.exoplayer2.video.MediaCodecVideoRenderer {
            long recovery = -1;
            boolean rendered, dropped, recoverable=true;
            Probe() {
                super(RuntimeEnvironment.getApplication(),
                        com.google.android.exoplayer2.mediacodec.MediaCodecSelector.DEFAULT);
            }
            @Override protected void renderOutputBufferV21(android.media.MediaCodec codec, int index, long pts, long release) {
                rendered = true;
            }
            @Override protected void dropOutputBuffer(android.media.MediaCodec codec, int index, long pts) {
                dropped = true;
            }
            @Override protected boolean maybeDropBuffersToKeyframe(android.media.MediaCodec codec, int index, long pts, long position) {
                recovery = position;
                return recoverable;
            }
            void frame(long pts) throws Exception {
                processOutputBuffer(9_000_000L, android.os.SystemClock.elapsedRealtime()*1000L,
                        null, null, 0, 0, pts, false, false, null);
            }
        }
        Probe probe = new Probe();
        android.graphics.SurfaceTexture texture = new android.graphics.SurfaceTexture(0);
        android.view.Surface display = new android.view.Surface(texture);
        Object helper = new com.google.android.exoplayer2.video.VideoFrameReleaseTimeHelper(RuntimeEnvironment.getApplication());
        Object sampler = ReflectionHelpers.getField(helper, "vsyncSampler");
        long previous = ReflectionHelpers.getField(sampler, "sampledVsyncTimeNs");
        try {
            ReflectionHelpers.setField(probe, "state", com.google.android.exoplayer2.Renderer.STATE_STARTED);
            ReflectionHelpers.setField(probe, "surface", display);
            ReflectionHelpers.setField(probe, "renderedFirstFrame", true);
            ReflectionHelpers.setField(probe, "initialPositionUs", 0L);
            ReflectionHelpers.setField(probe, "outputStreamOffsetUs", 0L);
            ReflectionHelpers.setField(probe, "frameReleaseTimeHelper", helper);
            ReflectionHelpers.setField(helper, "vsyncDurationNs", 41_666_667L);
            ReflectionHelpers.setField(helper, "vsyncOffsetNs", 33_333_333L);
            ReflectionHelpers.setField(sampler, "sampledVsyncTimeNs", System.nanoTime());
            probe.frame(9_000_000L);
            assertTrue(probe.rendered);
            assertFalse(probe.dropped);
            ReflectionHelpers.setField(probe, "lastRenderTimeUs", android.os.SystemClock.elapsedRealtime()*1000L);
            probe.frame(8_800_000L);
            assertTrue(probe.dropped);
            // After a stall, a new keyframe is preferable to force-rendering a stale picture.
            ReflectionHelpers.setField(probe, "lastRenderTimeUs", android.os.SystemClock.elapsedRealtime()*1000L-150_000L);
            probe.rendered = false;
            probe.frame(8_300_000L);
            assertEquals(9_000_000L,probe.recovery);
            assertFalse(probe.rendered);
            probe.recoverable=false;
            probe.frame(8_300_000L);
            assertTrue(probe.rendered);
            probe.recoverable=true;
            probe.setAudioDelayMs(-200);
            probe.setOperatingRate(2f);
            probe.frame(6_000_000L);
            assertEquals(8_600_000L, probe.recovery);
        } finally {
            ReflectionHelpers.setField(sampler, "sampledVsyncTimeNs", previous);
            display.release();
            texture.release();
        }
    }

    private static class ControlPlayer extends PlaybackFragment {
        Video item = Video.from("fixture");
        float speed = 1f;
        @Override public Video getVideo() { return item; }
        @Override public boolean isEngineInitialized() { return true; }
        @Override public long getDurationMs() { return 60000; }
        @Override public long getPositionMs() { return 0; }
        @Override public float getSpeed() { return speed; }
        @Override public void setSpeed(float speed) { this.speed = speed; }
        @Override public boolean getPlayWhenReady() { return false; }
        @Override public boolean isPlaying() { return false; }
    }

    @Test public void compactCaptionsUseShortPressForOptionsWhenEitherHoldSettingIsOff() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        class Captions extends ControlPlayer {
            Boolean options;
            @Override void captions(boolean held) { options=held; }
        }
        GeneralData general=GeneralData.instance(host);
        PlayerTweaksData tweaks=PlayerTweaksData.instance(host);
        boolean disabled=general.isOkButtonLongPressDisabled(), enabled=tweaks.isButtonLongClickEnabled();
        try {
            for (int mask=0;mask<4;mask++) {
                general.setOkButtonLongPressDisabled((mask&1)!=0);
                tweaks.setButtonLongClickEnabled((mask&2)==0);
                for (int duration:new int[]{50,500}) {
                    Captions player=new Captions();
                    CinemaControls controls=new CinemaControls(host,player);
                    controls.setVisibility(View.VISIBLE);
                    ReflectionHelpers.setField(controls,"playingId",player.item.videoId);
                    ReflectionHelpers.setField(controls,"action",3);
                    tapControl(controls,KeyEvent.KEYCODE_DPAD_RIGHT);
                    View cc=ReflectionHelpers.<java.util.List<View>>getField(controls,"actionViews").get(4);
                    assertTrue(cc.isActivated());
                    assertEquals(mask==0,cc.isLongClickable());
                    assertTrue(controls.handle(new KeyEvent(1,1,KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ENTER,0)));
                    assertTrue(controls.handle(new KeyEvent(1,1+duration,KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ENTER,0)));
                    assertEquals(Boolean.valueOf(mask!=0 || duration>=450),player.options);
                }
            }
        } finally {
            general.setOkButtonLongPressDisabled(disabled);
            tweaks.setButtonLongClickEnabled(enabled);
        }
    }

    @Test public void tabSkipsHiddenButtonsAndEnterConfirmsTheHighlightedSpeed() {
        PlaybackActivity host=org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        ControlPlayer player=new ControlPlayer();
        CinemaControls controls=new CinemaControls(host,player);
        assertFalse(controls.handle(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_TAB)));
        controls.setVisibility(View.VISIBLE);
        ReflectionHelpers.setField(controls,"playingId",player.item.videoId);
        ReflectionHelpers.<boolean[]>getField(controls,"allowed")[2]=false;
        try {
            tapControl(controls,KeyEvent.KEYCODE_TAB);
            View speed=ReflectionHelpers.<java.util.List<View>>getField(controls,"actionViews").get(3);
            assertTrue(speed.isActivated());
            tapControl(controls,KeyEvent.KEYCODE_ENTER);
            tapControl(controls,KeyEvent.KEYCODE_TAB);
            tapControl(controls,KeyEvent.KEYCODE_TAB);
            shiftTab(controls);
            LinearLayout picker=ReflectionHelpers.getField(controls,"picker");
            assertTrue(picker.getChildAt(4).isActivated());
            assertEquals(1f,player.speed,0f);
            tapControl(controls,KeyEvent.KEYCODE_ENTER);
            assertEquals(1.25f,player.speed,0f);
            assertTrue(speed.isActivated());
        } finally {
            controls.close();
        }
    }

    @Test public void tabPassesThroughCastAndTimelineWithoutStartingASeek() {
        PlaybackActivity host=org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        ControlPlayer player=new ControlPlayer();
        CinemaControls controls=new CinemaControls(host,player);
        controls.setVisibility(View.VISIBLE);
        ReflectionHelpers.setField(controls,"playingId",player.item.videoId);
        ReflectionHelpers.setField(controls,"action",8);
        try {
            tapControl(controls,KeyEvent.KEYCODE_TAB);
            assertEquals("CAST",ReflectionHelpers.getField(controls,"mode").toString());
            tapControl(controls,KeyEvent.KEYCODE_TAB);
            assertEquals("TIMELINE",ReflectionHelpers.getField(controls,"mode").toString());
            tapControl(controls,KeyEvent.KEYCODE_TAB);
            assertEquals(0,(int)ReflectionHelpers.getField(controls,"action"));
            shiftTab(controls);
            shiftTab(controls);
            shiftTab(controls);
            assertEquals("MAIN",ReflectionHelpers.getField(controls,"mode").toString());
            assertEquals(8,(int)ReflectionHelpers.getField(controls,"action"));
        } finally {
            controls.close();
        }
    }

    private static void shiftTab(CinemaControls controls) {
        for (int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})
            assertTrue(controls.handle(new KeyEvent(1,1,action,KeyEvent.KEYCODE_TAB,0,KeyEvent.META_SHIFT_ON)));
    }

    @Test public void repeatedRightStaysOnCastUntilLeftReturnsToQueue() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        ControlPlayer player = new ControlPlayer();
        CinemaControls controls = new CinemaControls(host,player);
        controls.setVisibility(View.VISIBLE);
        ReflectionHelpers.setField(controls,"playingId",player.item.videoId);
        ReflectionHelpers.setField(controls,"action",8);
        for(int i=0;i<3;i++){
            tapControl(controls,KeyEvent.KEYCODE_DPAD_RIGHT);
            assertEquals("CAST",ReflectionHelpers.getField(controls,"mode").toString());
        }
        tapControl(controls,KeyEvent.KEYCODE_DPAD_LEFT);
        assertEquals("MAIN",ReflectionHelpers.getField(controls,"mode").toString());
        assertEquals(8,(int)ReflectionHelpers.getField(controls,"action"));
    }

    @Test public void speedCursorDoesNotSelectAnUnconfirmedRate() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        ControlPlayer player = new ControlPlayer();
        CinemaControls controls = new CinemaControls(host,player);
        controls.setVisibility(View.VISIBLE);
        ReflectionHelpers.setField(controls,"playingId",player.item.videoId);
        ReflectionHelpers.setField(controls,"action",3);
        tapControl(controls,KeyEvent.KEYCODE_DPAD_CENTER);
        tapControl(controls,KeyEvent.KEYCODE_DPAD_RIGHT);
        LinearLayout picker = ReflectionHelpers.getField(controls,"picker");
        assertEquals(1f,player.speed,0f);
        assertTrue(picker.getChildAt(3).isSelected());
        assertFalse(picker.getChildAt(4).isSelected());
        tapControl(controls,KeyEvent.KEYCODE_DPAD_CENTER);
        assertEquals(1.25f,player.speed,0f);
        tapControl(controls,KeyEvent.KEYCODE_DPAD_CENTER);
        assertFalse(picker.getChildAt(3).isSelected());
        assertTrue(picker.getChildAt(4).isSelected());
    }

    private static void tapControl(CinemaControls controls,int key) {
        assertTrue(controls.handle(new KeyEvent(KeyEvent.ACTION_DOWN,key)));
        assertTrue(controls.handle(new KeyEvent(KeyEvent.ACTION_UP,key)));
    }

    @Test public void queueTitlesReserveTwoLinesAtMaximumTextSize() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        Video item = Video.from("fixture");
        item.title = "A long title for a video\nwith a second line";
        item.cardImageUrl = "file:///android_asset/queue-test.png";
        for (float unit : new float[]{1f,1.5f}) {
            CinemaControls controls = new CinemaControls(host,new PlaybackFragment());
            ReflectionHelpers.setField(controls,"unit",unit);
            ReflectionHelpers.<FeedOptions>getField(controls,"prefs").text=3;
            ReflectionHelpers.callInstanceMethod(controls,"buildCards",
                    ReflectionHelpers.ClassParameter.from(java.util.List.class,java.util.Collections.singletonList(item)),
                    ReflectionHelpers.ClassParameter.from(int.class,0),ReflectionHelpers.ClassParameter.from(int.class,4),
                    ReflectionHelpers.ClassParameter.from(boolean.class,false),ReflectionHelpers.ClassParameter.from(boolean.class,false));
            LinearLayout strip = ReflectionHelpers.getField(controls,"strip");
            strip.measure(View.MeasureSpec.makeMeasureSpec(Math.round(1100*unit),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            strip.layout(0,0,strip.getMeasuredWidth(),strip.getMeasuredHeight());
            LinearLayout card = (LinearLayout)strip.getChildAt(0);
            TextView caption = (TextView)card.getChildAt(1);
            assertEquals(2,caption.getMinLines());
            assertEquals(2,caption.getMaxLines());
            assertTrue(caption.getHeight()>=caption.getLayout().getHeight());
            assertTrue(caption.getBottom()<=card.getChildAt(2).getTop());
        }
    }

    @Test public void nearbyPauseWhileLoadingChangesTheTitleAndTheNextButtonAction() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        class Waiting extends ControlPlayer {
            boolean requested = true;
            @Override public boolean playRequested() { return requested; }
            @Override public void setPlayWhenReady(boolean value) { requested = value; }
        }
        Waiting player = new Waiting();
        player.item.title = "Loading video";
        CinemaControls controls = new CinemaControls(host, player);
        NearbyLink previous = ReflectionHelpers.getStaticField(NearbyLink.class, "link");
        NearbyLink tv = ReflectionHelpers.callConstructor(NearbyLink.class,
                ReflectionHelpers.ClassParameter.from(android.content.Context.class, host));
        try {
            ReflectionHelpers.setField(tv, "casting", true);
            ReflectionHelpers.setStaticField(NearbyLink.class, "link", tv);
            controls.setVisibility(View.VISIBLE);
            Runnable refresh = ReflectionHelpers.getField(controls, "tick");
            TextView title = ReflectionHelpers.getField(controls, "title");
            refresh.run();
            assertFalse(title.getText().toString().startsWith("Paused"));
            player.togglePlaybackFromUser();
            refresh.run();
            assertTrue(title.getText().toString().startsWith("Paused"));
            player.togglePlaybackFromUser();
            refresh.run();
            assertFalse(title.getText().toString().startsWith("Paused"));
        } finally {
            controls.close();
            ReflectionHelpers.setStaticField(NearbyLink.class, "link", previous);
        }
    }

    @Test public void compactPlayPauseActsOnPressAndNeverRepeatsOnHoldOrRelease() {
        PlaybackActivity host = org.robolectric.Robolectric.buildActivity(PlaybackActivity.class).get();
        class Probe extends PlaybackFragment {
            Video item = Video.from("01234567890");
            boolean playing = true;
            int changes;
            @Override public Video getVideo() { return item; }
            @Override public boolean isEngineInitialized() { return true; }
            @Override public long getDurationMs() { return 60000; }
            @Override public long getPositionMs() { return 0; }
            @Override public float getSpeed() { return 1f; }
            @Override public boolean getPlayWhenReady() { return playing; }
            @Override public boolean isPlaying() { return playing; }
            @Override public void setPlayWhenReady(boolean value) { playing=value; changes++; }
        }
        Probe player = new Probe();
        CinemaControls controls = new CinemaControls(host, player);
        controls.setVisibility(android.view.View.VISIBLE);
        org.robolectric.util.ReflectionHelpers.setField(controls, "playingId", player.item.videoId);
        ReflectionHelpers.setField(host,"cinema",controls);
        ReflectionHelpers.setField(host,"mPlaybackFragment",player);
        int count=0;
        for(int key:new int[]{KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE}){
            assertTrue(host.dispatchTranslatedKeyEvent(new KeyEvent(1,1,KeyEvent.ACTION_DOWN,key,0)));
            assertEquals(++count,player.changes);
            assertEquals(count%2==0,player.playing);
            assertTrue(host.dispatchTranslatedKeyEvent(new KeyEvent(1,501,KeyEvent.ACTION_DOWN,key,1)));
            assertTrue(host.dispatchTranslatedKeyEvent(new KeyEvent(1,600,KeyEvent.ACTION_UP,key,0)));
            assertEquals(count,player.changes);
        }
    }
}
