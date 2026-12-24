package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Application;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.PlaybackParameters;
import com.google.android.exoplayer2.audio.AudioProcessor;
import com.google.android.exoplayer2.audio.DefaultAudioSink;
import com.google.android.exoplayer2.audio.SonicAudioProcessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAudioTrack;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.ClassParameter.from;

/** Replay speaker timestamps and hardware frame counts. No audio output or wall-clock sleeps. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=Application.class, shadows=AudioClockTest.Speaker.class)
public class AudioClockTest {
    @Implements(AudioTrack.class)
    public static class Speaker extends ShadowAudioTrack {
        static int head;
        static long timestamp;
        @Implementation public int getPlayState() { return AudioTrack.PLAYSTATE_PLAYING; }
        @Implementation public int getPlaybackHeadPosition() { return head; }
        @Implementation public boolean getTimestamp(AudioTimestamp out) {
            out.framePosition = timestamp;
            out.nanoTime = System.nanoTime();
            return true;
        }
    }

    private DefaultAudioSink sink;
    private Object tracker, poller;

    @Before public void setup() throws Exception {
        Speaker.head = 0;
        Speaker.timestamp = 0;
        sink = new DefaultAudioSink(null, new AudioProcessor[0]);
        sink.configure(C.ENCODING_PCM_16BIT, 2, 48000, 4096, null, 0, 0);
        sink.handleBuffer(ByteBuffer.allocateDirect(0), 0);
        tracker = ReflectionHelpers.getField(sink, "audioTrackPositionTracker");
        poller = ReflectionHelpers.getField(tracker, "audioTimestampPoller");
        ReflectionHelpers.setField(tracker, "getLatencyMethod", null);
    }

    @After public void close() { sink.reset(); }

    private long sample(int headMs, int stampMs, int elapsedMs) {
        Speaker.head = 48 * headMs;
        Speaker.timestamp = 48 * stampMs;
        ReflectionHelpers.setField(poller, "lastTimestampSampleTimeUs", System.nanoTime()/1000 - elapsedMs*1000L);
        // Isolate one playback-head reading at the simulated instant.
        ReflectionHelpers.setField(tracker, "lastPlayheadSampleTimeUs", 0L);
        ReflectionHelpers.setField(tracker, "playheadOffsetCount", 0);
        ReflectionHelpers.setField(tracker, "nextPlayheadOffsetIndex", 0);
        return ReflectionHelpers.callInstanceMethod(tracker, "getCurrentPositionUs", from(boolean.class, false));
    }

    private boolean advancing() {
        return ReflectionHelpers.callInstanceMethod(poller, "isTimestampAdvancing");
    }

    @Test public void frozenStartupStampDoesNotFreezeVideoAndValidTimestampsRecover() {
        ReflectionHelpers.setField(tracker, "latencyUs", 20_000L);
        sample(60, 40, 10);
        assertFalse(advancing());
        long position = sample(360, 40, 300);
        assertTrue("Position after 300 ms of speaker output: " + position, Math.abs(position - 340_000) < 10_000);
        sample(400, 380, 40);
        assertTrue(advancing());
    }

    @Test public void onceTrustedStampCannotFreezeMidstream() {
        sample(60, 60, 10);
        sample(100, 100, 40);
        assertTrue(advancing());
        long position = sample(700, 100, 600);
        assertTrue("Frozen position: " + position, Math.abs(position - 700_000) < 10_000);
        assertFalse(advancing());
        sample(740, 740, 40);
        assertTrue(advancing());
    }

    @Test public void underrunDiscardsThePreBufferingClockAndSamples() {
        sample(50, 50, 10);
        sample(90, 90, 40);
        assertTrue(advancing());
        ReflectionHelpers.callInstanceMethod(tracker, "mayHandleBuffer", from(long.class, 4800L));
        Speaker.head = 4800;
        ReflectionHelpers.callInstanceMethod(tracker, "mayHandleBuffer", from(long.class, 4800L));
        assertFalse(advancing());
        assertEquals(0, (int) ReflectionHelpers.<Integer>getField(tracker, "playheadOffsetCount"));
        sample(120, 120, 10);
        sample(160, 160, 40);
        assertTrue(advancing());
    }

    @Test public void unitSpeedPitchProcessingUsesMeasuredFrames() throws Exception {
        // Drain the startup checkpoint. It would override a simulated pitch change.
        ReflectionHelpers.callInstanceMethod(sink, "applySpeedup", from(long.class, 0L));
        DefaultAudioSink.DefaultAudioProcessorChain chain = ReflectionHelpers.getField(sink, "audioProcessorChain");
        SonicAudioProcessor processor = ReflectionHelpers.getField(chain, "sonicAudioProcessor");
        PlaybackParameters parameters = chain.applyPlaybackParameters(new PlaybackParameters(1f, 1.925f));
        ReflectionHelpers.setField(sink, "playbackParameters", parameters);
        processor.configure(48000, 2, C.ENCODING_PCM_16BIT);
        processor.flush();
        processor.queueInput(ByteBuffer.allocateDirect(48000*4).order(ByteOrder.nativeOrder()));
        processor.getOutput();
        long expected = chain.getMediaDuration(60_000_000L);
        assertNotEquals(60_000_000L, expected);
        long actual = ReflectionHelpers.callInstanceMethod(sink, "applySpeedup", from(long.class, 60_000_000L));
        assertEquals(expected, actual);
    }

    @Test public void trustedClockDoesNotPollEveryFrameAndRestartsAfterResume() {
        sample(10, 10, 10);
        sample(50, 50, 40);
        assertTrue(advancing());
        sample(90, 90, 40);
        assertEquals(2400L, (long)ReflectionHelpers.<Long>callInstanceMethod(poller, "getTimestampPositionFrames"));
        ReflectionHelpers.callInstanceMethod(tracker, "pause");
        assertFalse(advancing());
        ReflectionHelpers.callInstanceMethod(tracker, "start");
        sample(120, 120, 10);
        assertFalse(advancing());
        sample(160, 160, 40);
        assertTrue(advancing());
    }

    @Test public void aMovingButStaleStampCannotPullVideoBackAfterAStall() {
        sample(60, 60, 10);
        sample(100, 100, 40);
        assertTrue(advancing());
        sample(700, 100, 600);
        long stale = sample(740, 110, 40);
        assertTrue("Stale recovery: " + stale, Math.abs(stale - 740_000) < 10_000);
        sample(1340, 1340, 600);
        assertTrue(advancing());
    }

    @Test public void aSlowClockFallsBackWithoutTreatingStableSpeakerLatencyAsDrift() {
        sample(240, 60, 10);
        long trusted = sample(280, 100, 40);
        assertTrue(Math.abs(trusted - 100_000) < 10_000);
        long slow = sample(880, 110, 600);
        // Keep the speaker's 180 ms latency while falling back to its moving head.
        assertTrue("Slow timestamp: " + slow, Math.abs(slow - 700_000) < 10_000);
        assertTrue(Math.abs(slow - trusted - 600_000) < 10_000);
        long recovered = sample(1480, 1300, 600);
        assertTrue(Math.abs(recovered - 1_300_000) < 10_000);
        assertTrue(Math.abs(recovered - slow - 600_000) < 10_000);
    }

    @Test public void smallBackwardsTimestampsRecoverWithoutAFalse32BitWrap() {
        sample(60, 60, 10);
        sample(100, 100, 40);
        sample(700, 99, 600);
        assertFalse(advancing());
        sample(740, 740, 40);
        assertTrue(advancing());
    }

    @Test public void realUnsignedFrameCounterWrapStillExtendsTheTimeline() {
        for (long frames : new long[]{0xFFFFFFF0L, 16L}) {
            Speaker.timestamp = frames;
            ReflectionHelpers.setField(poller, "lastTimestampSampleTimeUs", 0L);
            ReflectionHelpers.callInstanceMethod(poller, "maybePollTimestamp", from(long.class, System.nanoTime()/1000));
        }
        assertTrue(advancing());
        assertEquals(0x100000010L, (long)ReflectionHelpers.<Long>callInstanceMethod(poller, "getTimestampPositionFrames"));
    }
}
