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
        static boolean timestampAvailable;
        static boolean staleTimestamp;
        static int polls;
        @Implementation public int getPlayState() { return AudioTrack.PLAYSTATE_PLAYING; }
        @Implementation public int getPlaybackHeadPosition() { return head; }
        @Implementation public boolean getTimestamp(AudioTimestamp out) {
            polls++;
            if (!timestampAvailable) return false;
            out.framePosition = timestamp;
            out.nanoTime = System.nanoTime() - (staleTimestamp ? 2_000_000_000L : 0L);
            return true;
        }
    }

    private DefaultAudioSink sink;
    private Object tracker, poller;

    @Before public void setup() throws Exception {
        Speaker.head = 0;
        Speaker.timestamp = 0;
        Speaker.timestampAvailable = true;
        Speaker.staleTimestamp = false;
        Speaker.polls = 0;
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

    @Test public void pauseDoesNotPinTheOldOutputLatencyWhenSpeakerTimingChanges() {
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        sample(320,320,10);
        sample(360,360,40);
        sample(960,960,600);
        long recovered = sample(1560,1560,600);
        assertTrue("Still using the previous output delay: "+recovered,Math.abs(recovered-1_560_000)<10_000);
    }

    @Test public void stoppedHeadBetweenTimestampPollsCannotAdvanceVideo() {
        sample(950,950,10);
        sample(1000,1000,50);
        assertTrue(advancing());
        Object holder = ReflectionHelpers.getField(poller, "audioTimestamp");
        android.media.AudioTimestamp stamp = ReflectionHelpers.getField(holder,"audioTimestamp");
        stamp.nanoTime -= 350_000_000L;
        // No forced poll or ring reset. The speaker stopped with decoded frames still queued.
        ReflectionHelpers.setField(poller,"lastTimestampSampleTimeUs",System.nanoTime()/1000 - 350_000L);
        long position=ReflectionHelpers.callInstanceMethod(tracker,"getCurrentPositionUs",from(boolean.class,false));
        assertTrue("Advanced beyond stopped head: "+position,position<=1_040_000);
    }

    @Test public void lateSpeakerTimestampsRecoverWithoutASeekOrPause() {
        startWithoutTimestamp();
        Speaker.timestampAvailable = true;
        long rendered = sample(1110, 930, 600);
        rendered = Math.max(rendered, sample(1150, 970, 40));
        long corrected = sample(1190, 1010, 40);
        assertEquals(1_010_000, corrected, 10_000);
        assertTrue(advancing());
        // The renderer never walks backwards. The picture should catch up after one output delay.
        rendered = Math.max(rendered, corrected);
        assertEquals(1_210_000, Math.max(rendered, sample(1390, 1210, 200)), 10_000);
    }

    @Test public void staleCachedStartupStampAlsoBacksOff() {
        Speaker.staleTimestamp = true;
        ReflectionHelpers.setField(poller, "initializeSystemTimeUs", System.nanoTime()/1000 - 600_000L);
        sample(510, 0, 510);
        sample(550, 0, 40);
        assertFalse(advancing());
        assertEquals(1, Speaker.polls);
    }

    @Test public void extraStartupPollsDoNotDelayOriginalTenSecondCheck() {
        startWithoutTimestamp();
        long start=ReflectionHelpers.getField(poller,"lastTimestampSampleTimeUs");
        for (int i=1;i<=8;i++) {
            ReflectionHelpers.callInstanceMethod(poller,"maybePollTimestamp",from(long.class,start+i*550_000L));
        }
        int polls=Speaker.polls;
        Speaker.timestampAvailable=true;
        ReflectionHelpers.callInstanceMethod(poller,"maybePollTimestamp",from(long.class,start+10_000_000L));
        assertEquals(polls+1,Speaker.polls);
    }

    @Test public void unsupportedRoutesReturnToSlowDiscovery() {
        startWithoutTimestamp();
        for (int i = 1; i <= 10; i++) sample(510 + i * 600, 0, 600);
        assertTrue(Speaker.polls > 1 && Speaker.polls <= 10);
        int polls = Speaker.polls;
        sample(8_000, 0, 1400);
        assertEquals(polls, Speaker.polls);
        sample(17_000, 0, 11_000);
        assertEquals(polls + 1, Speaker.polls);
    }

    public static int speakerLatencyMs() { return 201; } // 180 ms plus a 4096 byte audio buffer.

    private long driverSample(int head, int stamp) {
        ReflectionHelpers.setField(tracker, "lastLatencySampleTimeUs", System.nanoTime() / 1000 - 600_000L);
        return sample(head, stamp, 600);
    }

    @Test public void prematureZeroDelayYieldsToTwoHardwareConfirmedStartupSamples() throws Exception {
        sample(20, 20, 10);
        sample(60, 60, 40);
        ReflectionHelpers.setField(tracker, "getLatencyMethod", AudioClockTest.class.getMethod("speakerLatencyMs"));
        assertEquals(660_000, driverSample(660, 480), 10_000);
        assertEquals(1_080_000, driverSample(1260, 1080), 10_000);
        assertEquals(1_680_000, driverSample(1860, 1680), 10_000);
    }

    @Test public void startupOffsetWithoutIndependentEvidenceCannotMoveAConfirmedClock() {
        sample(20, 20, 10);
        sample(60, 60, 40);
        sample(660, 480, 600);
        assertEquals(1_260_000, sample(1260, 1080, 600), 10_000);
    }

    @Test public void isolatedOrLateDriverAgreementCannotOverrideEstablishedClock() throws Exception {
        sample(20, 20, 10);
        sample(60, 60, 40);
        sample(660, 480, 600);
        ReflectionHelpers.setField(tracker, "getLatencyMethod", AudioClockTest.class.getMethod("speakerLatencyMs"));
        assertEquals(1_260_000, driverSample(1260, 1080), 10_000);
        assertEquals(10_000_000, driverSample(10_000, 9820), 10_000);
        assertEquals(10_600_000, driverSample(10_600, 10420), 10_000);
    }

    @Test public void unavailableTimestampsDoNotTriggerPerFramePolling() {
        startWithoutTimestamp();
        for (int i = 1; i <= 6; i++) {
            sample(510 + i * 50, 0, i * 50);
        }
        assertEquals(1, Speaker.polls);
        assertFalse(advancing());
    }

    private void startWithoutTimestamp() {
        Speaker.timestampAvailable = false;
        ReflectionHelpers.setField(poller, "initializeSystemTimeUs", System.nanoTime()/1000 - 600_000L);
        sample(510, 0, 510);
        assertFalse(advancing());
    }

    @Test public void earlyStartupReadingCannotPinTheDelayForTheRestOfTheVideo() {
        sample(20, 0, 10);
        sample(280, 100, 260);
        sample(880, 700, 600);
        long position = sample(1480, 1300, 600);
        assertEquals(1_300_000, position, 10_000);
    }

    @Test public void smoothingCannotRunAheadOfAStalledSpeakerWithAudioSyncFix() {
        ReflectionHelpers.callInstanceMethod(tracker, "setAudioSyncFixEnabled", from(boolean.class, true));
        Speaker.head = 48_000;
        long now = System.nanoTime() / 1000;
        // The last ten 30 ms samples all came from steady playback before the stall.
        java.util.Arrays.fill(ReflectionHelpers.<long[]>getField(tracker, "playheadOffsets"), 1_000_000L - (now - 210_000));
        ReflectionHelpers.setField(tracker, "playheadOffsetCount", 10);
        ReflectionHelpers.setField(tracker, "lastPlayheadSampleTimeUs", now - 210_000);
        long position = ReflectionHelpers.callInstanceMethod(tracker, "getCurrentPositionUs", from(boolean.class, false));
        assertTrue("Smoothed position ran ahead: " + position, position <= 1_040_000);
    }

    @Test public void bufferedFramesCannotPullThePictureForwardAcrossAStallAndResume(){
        ReflectionHelpers.setField(sink,"startMediaTimeState",1);
        ReflectionHelpers.setField(sink,"writtenPcmBytes",48_000L*4*5);
        sample(950,950,10);
        sample(1000,1000,50);
        AudioTimestamp timestamp=ReflectionHelpers.getField(ReflectionHelpers.getField(poller,"audioTimestamp"),"audioTimestamp");
        long[] offsets=ReflectionHelpers.getField(tracker,"playheadOffsets");
        // Move the sample times by one frame per iteration, retaining the entire smoothing window.
        for(int i=1;i<=240;i++){
            int head=1000+10*(Math.min(i,50)+Math.max(0,i-130));
            Speaker.head=48*head;
            Speaker.timestamp=Speaker.head;
            for(int j=0;j<offsets.length;j++)offsets[j]+=10_000;
            timestamp.nanoTime-=10_000_000;
            age(poller,"lastTimestampSampleTimeUs");
            age(tracker,"lastPlayheadSampleTimeUs");
            long result=sink.getCurrentPositionUs(false);
            assertEquals("Speaker position at step "+i,head*1_000L,result,40_000L);
        }
        assertTrue(advancing());
    }

    private static void age(Object target,String field){
        long previous=ReflectionHelpers.getField(target,field);
        ReflectionHelpers.setField(target,field,previous-10_000);
    }

    @Test public void staleClockThatResumesAtTheCorrectRateIsStillLate(){
        sample(60,60,10);
        sample(100,100,40);
        sample(700,100,600);
        sample(740,110,40);
        assertEquals(1_340_000,sample(1340,710,600),10_000);
        assertEquals(1_940_000,sample(1940,1310,600),10_000);
        assertEquals(2_540_000,sample(2540,2540,600),10_000);
    }

    @Test public void sustainedSlowTimestampsDoNotAccumulateAsSpeakerDelay(){
        sample(240,60,10);
        sample(280,100,40);
        for(int i=1;i<=120;i++){
            int head=280+i*600;
            long position=sample(head,head-180-10*i,600);
            assertEquals("Speaker position after "+i+" polls",(head-180)*1000L,position,40_000);
        }
    }

    @Test public void firstFrameAfterPauseKeepsMeasuredDelayUntilNewRouteIsConfirmed(){
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.setField(tracker,"latencyUs",20_000L);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        assertEquals(140_000,sample(320,320,10),10_000);
        assertEquals(360_000,sample(360,360,40),10_000);
    }

    @Test public void underrunKeepsMeasuredZeroWhileReacquiringTimestamps(){
        sample(50,50,10);
        sample(90,90,40);
        ReflectionHelpers.setField(tracker,"latencyUs",180_000L);
        ReflectionHelpers.callInstanceMethod(tracker,"mayHandleBuffer",from(long.class,4800L));
        Speaker.head=4800;
        ReflectionHelpers.callInstanceMethod(tracker,"mayHandleBuffer",from(long.class,4800L));
        assertFalse(advancing());
        assertEquals(120_000,sample(120,120,10),10_000);
    }

    @Test public void settingTrackClearsPreviousSpeakerDelayImmediately(){
        sample(240,60,10);
        sample(280,100,40);
        AudioTrack track=ReflectionHelpers.getField(tracker,"audioTrack");
        ReflectionHelpers.callInstanceMethod(tracker,"setAudioTrack",from(AudioTrack.class,track),
                from(int.class,C.ENCODING_PCM_16BIT),from(int.class,4),from(int.class,4096),
                from(boolean.class,false));
        poller=ReflectionHelpers.getField(tracker,"audioTimestampPoller");
        ReflectionHelpers.setField(tracker,"latencyUs",20_000L);
        assertEquals(40_000,sample(60,40,10),10_000);
    }

    @Test public void staleFirstResumeStampKeepsSpeakerDelayThroughVerificationPoll(){
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.setField(tracker,"latencyUs",20_000L);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        sample(320,100,10);
        sample(360,180,40);
        // The corrected stamp needs a second poll. Jumping ahead here would freeze
        // the renderer when the next reading confirms the initial 180 ms delay.
        assertEquals(600_000,sample(780,600,420),10_000);
        assertEquals(680_000,sample(860,680,500),10_000);
    }

    @Test public void inconsistentResumeStampsCannotRenewGraceRepeatedly(){
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.setField(tracker,"latencyUs",20_000L);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        sample(320,100,10);
        sample(360,180,40);
        sample(860,730,500);
        assertEquals(890_000,sample(910,780,50),10_000);
    }

    public static int invalidLatencyMs(){return 10_000;}

    public static int unavailableLatencyMs(){return -1;}
    @Test public void rejectedDriverReadingIsNotAValidZeroDelay() throws Exception {
        assertRejectedLatency("invalidLatencyMs");
    }
    @Test public void negativeDriverReadingPreservesMeasuredDelay() throws Exception {
        assertRejectedLatency("unavailableLatencyMs");
    }
    private void assertRejectedLatency(String method) throws Exception {
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        sample(320,100,10);
        ReflectionHelpers.setField(tracker,"getLatencyMethod",AudioClockTest.class.getMethod(method));
        ReflectionHelpers.setField(tracker,"lastLatencySampleTimeUs",System.nanoTime()/1000-600_000L);
        assertEquals(740_000,sample(920,100,600),10_000);
        assertEquals(Boolean.TRUE,ReflectionHelpers.getField(tracker,"invalidDriverLatency"));
    }

    @Test public void unavailableDriverLatencyPreservesLastKnownDelayAfterResume(){
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        sample(320,100,10);
        assertEquals(740_000,sample(920,100,600),10_000);
    }

    @Test public void stalledTimestampAfterResumeCannotPinPreviousOutputDelay(){
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.setField(tracker,"latencyUs",20_000L);
        ReflectionHelpers.callInstanceMethod(tracker,"pause");
        ReflectionHelpers.callInstanceMethod(tracker,"start");
        assertEquals(140_000,sample(320,100,10),10_000);
        assertEquals(900_000,sample(920,100,600),10_000);
    }

    @Test public void fallbackMustNotJumpToAConflictingDriverLatency(){
        sample(240,60,10);
        sample(280,100,40);
        ReflectionHelpers.setField(tracker,"latencyUs",20_000L);
        assertEquals(700_000,sample(880,100,600),10_000);
    }

    @Test public void zeroMeasuredDelayAlsoOverridesAnInflatedDriverLatency(){
        sample(240,240,10);
        sample(280,280,40);
        ReflectionHelpers.setField(tracker,"latencyUs",180_000L);
        assertEquals(880_000,sample(880,280,600),10_000);
    }
}
