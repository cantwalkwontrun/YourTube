package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import java.util.List;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=28, application=android.app.Application.class)
public class TranscriptTest {
    @Test public void cancellingDisconnectsEvenWhenReadIsBlocked() throws Exception {
        CountDownLatch reading = new CountDownLatch(1), disconnected = new CountDownLatch(1);
        HttpURLConnection connection = new HttpURLConnection(new URL("https://example.org")) {
            public void connect() {}
            public boolean usingProxy() { return false; }
            public void disconnect() { disconnected.countDown(); }
            public InputStream getInputStream() {
                return new InputStream() {
                    public int read() throws IOException {
                        reading.countDown();
                        try {
                            if (!disconnected.await(5, TimeUnit.SECONDS)) throw new IOException("timeout");
                        } catch (InterruptedException e) { throw new InterruptedIOException(); }
                        throw new IOException("disconnected");
                    }
                };
            }
        };
        Transcript request = new Transcript();
        FutureTask<List<Transcript.Cue>> task = new FutureTask<>(()->request.fetch(connection));
        new Thread(task).start();
        try {
            assertTrue(reading.await(2, TimeUnit.SECONDS));
            request.cancel();
            try { task.get(2, TimeUnit.SECONDS); fail(); }
            catch (ExecutionException e) { assertEquals("disconnected", e.getCause().getMessage()); }
        } finally { connection.disconnect(); }
    }

    @Test public void keepsSignedCaptionParameters() {
        assertEquals("https://example.org/t?sig=a%2Bb&fmt=json3&pot=z&tlang=es",
                Transcript.timedUrl("https://example.org/t?sig=a%2Bb&fmt=vtt&pot=z&tlang=es"));
        assertEquals("https://example.org/t?lang=en&fmt=json3",
                Transcript.timedUrl("https://example.org/t?lang=en"));
    }

    @Test public void skipsWindowAndBreakEventsAndKeepsExactSeekPosition() throws Exception {
        List<Transcript.Cue> cues = Transcript.parse("{events:[{tStartMs:0},"
                + "{tStartMs:30,segs:[{utf8:'\\n'}]},"
                + "{tStartMs:3723456,segs:[{utf8:'Hello'},{utf8:' world'}]}]}");
        assertEquals(1, cues.size());
        assertEquals(3723456L, cues.get(0).millis);
        assertEquals("1:02:03    Hello world", cues.get(0).toString());
        assertTrue(Transcript.parse("").isEmpty());
    }

    @Test public void cancellingBeforeConnectNeverOpensTheStream() throws Exception {
        Transcript request = new Transcript();
        request.cancel();
        request.cancel();
        HttpURLConnection connection = new HttpURLConnection(new URL("https://example.org")) {
            public void connect() { fail("unexpected connect"); }
            public boolean usingProxy() { return false; }
            public void disconnect() {}
            public InputStream getInputStream() { throw new AssertionError("unexpected read"); }
        };
        try {
            request.fetch(connection);
            fail("expected cancellation");
        } catch (InterruptedIOException expected) {
            assertTrue(request.isCancelled());
        }
    }
}
