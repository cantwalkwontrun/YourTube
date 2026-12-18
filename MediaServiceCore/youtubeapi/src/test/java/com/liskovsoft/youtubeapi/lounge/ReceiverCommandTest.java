package com.liskovsoft.youtubeapi.lounge;

import com.liskovsoft.googlecommon.common.helpers.RetrofitHelper;
import com.liskovsoft.mediaserviceinterfaces.data.Command;
import com.liskovsoft.youtubeapi.lounge.models.commands.CommandList;
import com.liskovsoft.youtubeapi.service.data.YouTubeCommand;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 28, manifest = org.robolectric.annotation.Config.NONE)
public class ReceiverCommandTest {
    private CommandList batch(String json) {
        byte[] frame = (json.length() + "\n" + json).getBytes(StandardCharsets.UTF_8);
        return RetrofitHelper.<CommandList>adaptJsonPathSkip(CommandList.class).read(new ByteArrayInputStream(frame));
    }

    @Test public void incompleteSessionIsMissing() {
        assertNull(batch("[[0,[\"c\"]]]").getParam("c"));
        assertEquals("session", batch("[[0,[\"c\",\"session\",null,8]]]").getParam("c"));
    }

    @Test public void incompleteControlsDoNotInterruptTheBatch() {
        for (String type : new String[]{"setVolume", "voiceCommand", "dpadCommand", "seekTo", "setPlaylist"}) {
            CommandList list = batch("[[1,[\"" + type + "\",{}]],[2,[\"play\"]]]");
            assertNull(type, YouTubeCommand.from(list.getCommands().get(0)));
            assertEquals(Command.TYPE_PLAY, YouTubeCommand.from(list.getCommands().get(1)).getType());
        }
    }

    private Command decode(String body) {
        return YouTubeCommand.from(batch("[[1,[" + body + "]]]").getCommands().get(0));
    }

    @Test public void incompleteSeekDoesNotRewind() {
        assertNull(decode("\"seekTo\",{\"newTime\":\"\"}"));
        assertNull(decode("\"seekTo\",{\"newTime\":\"bad\"}"));
        assertEquals(0, decode("\"seekTo\",{\"newTime\":\"0\"}").getCurrentTimeMs());
        assertEquals(1250, decode("\"seekTo\",{\"newTime\":\"1.25\"}").getCurrentTimeMs());
    }

    @Test public void blankOrInvalidFieldsAreNotActions() {
        assertNull(batch("[[0,[\"S\",\"\"]]]").getParam("S"));
        assertNull(batch("[[0,[\"S\",42]]]").getParam("S"));
        assertNull(decode("\"setPlaylist\",{\"videoId\":\" \"}"));
        assertNull(decode("\"setVolume\",{\"volume\":\"bad\"}"));
        assertNull(decode("\"voiceCommand\",{\"status\":\"\"}"));
        assertEquals(-1, decode("\"setPlaylist\",{\"videoId\":\"a\",\"currentTime\":\"bad\"}").getCurrentTimeMs());
    }

    @Test public void validControlsCanOmitOptionalFields() {
        assertEquals(0, decode("\"setVolume\",{\"volume\":\"0\"}").getVolume());
        assertEquals(-5, decode("\"setVolume\",{\"delta\":\"-5\"}").getDelta());
        assertEquals(Command.KEY_BACK, decode("\"dpadCommand\",{\"key\":\"BACK\"}").getKey());
        assertEquals(Command.KEY_ENTER, decode("\"dpadCommand\",{\"key\":\"ENTER\"}").getKey());
        assertTrue(decode("\"voiceCommand\",{\"status\":\"INITIATED\"}").isVoiceStarted());
        assertFalse(decode("\"voiceCommand\",{\"status\":\"CANCELED\"}").isVoiceStarted());
    }
}
