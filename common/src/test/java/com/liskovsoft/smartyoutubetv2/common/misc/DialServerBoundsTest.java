package com.liskovsoft.smartyoutubetv2.common.misc;

import android.content.Context;
import android.content.ContextWrapper;
import android.net.ConnectivityManager;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowLooper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import static org.junit.Assert.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=28, application=android.app.Application.class)
public class DialServerBoundsTest {
    @Test public void repeatedEnablesPreserveBackoffUntilNetworkChangeOrExplicitRestart() {
        Context context = new ContextWrapper(RuntimeEnvironment.getApplication()) {
            @Override public Context getApplicationContext() { return this; }
            @Override public Object getSystemService(String name) {
                // Fail before either socket worker starts.
                if (WIFI_SERVICE.equals(name)) throw new IllegalStateException("Wi-Fi unavailable");
                return super.getSystemService(name);
            }
        };
        int[] starts = {0};
        DialServer.Factory factory = () -> {
            starts[0]++;
            return new DialServer(context, "test", "TV", null, null);
        };
        ShadowLooper main = ShadowLooper.shadowMainLooper();
        try {
            DialServer.startStop(true, factory);
            for (int i = 0; i < 5; i++) {
                main.idleFor(Duration.ofMillis((1000L << i) - 1));
                DialServer.startStop(true, factory::create);
                assertEquals(i + 1, starts[0]);
                main.idleFor(Duration.ofMillis(1));
                assertEquals(i + 2, starts[0]);
            }
            DialServer.startStop(true, factory);
            main.idleFor(Duration.ofMinutes(1));
            assertEquals(6, starts[0]);

            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Shadows.shadowOf(manager).getNetworkCallbacks().iterator().next().onAvailable(null);
            DialServer.startStop(true, factory);
            main.idleFor(Duration.ofMillis(499));
            assertEquals(6, starts[0]);
            main.idleFor(Duration.ofMillis(1));
            assertEquals(7, starts[0]);
            main.idleFor(Duration.ofSeconds(1));
            assertEquals(8, starts[0]);

            DialServer.startStop(false, null);
            DialServer.startStop(true, factory);
            assertEquals(9, starts[0]);
            main.idleFor(Duration.ofSeconds(1));
            assertEquals(10, starts[0]);
        } finally {
            DialServer.startStop(false, null);
        }
    }

    @Test public void readsCrLfAndKeepsTheBodyAligned() throws Exception {
        ByteArrayInputStream input = new ByteArrayInputStream(
                "POST /apps/YouTube HTTP/1.1\r\nContent-Length: 4\r\n\r\nbody".getBytes(StandardCharsets.UTF_8));
        assertEquals("POST /apps/YouTube HTTP/1.1", DialServer.readLine(input, 2048));
        assertEquals("Content-Length: 4", DialServer.readLine(input, 2048));
        assertEquals("", DialServer.readLine(input, 2048));
        byte[] body = new byte[4];
        assertEquals(4, input.read(body));
        assertEquals("body", new String(body, StandardCharsets.UTF_8));
    }

    @Test public void rejectsOversizedHeaderBeforeConsumingMoreInput() throws Exception {
        byte[] oversized = new byte[2051];
        java.util.Arrays.fill(oversized, (byte)'x');
        oversized[2050] = '\n';
        ByteArrayInputStream input = new ByteArrayInputStream(oversized);
        try {
            DialServer.readLine(input, 2048);
            fail("Header was accepted");
        } catch (IOException expected) {
            assertTrue(input.available() > 0);
        }
    }
}
