package com.liskovsoft.smartyoutubetv2.common.misc;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=28, application=android.app.Application.class)
public class DialServerBoundsTest {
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
