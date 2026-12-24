package com.liskovsoft.youtubeapi.lounge;

import com.liskovsoft.mediaserviceinterfaces.data.Command;
import com.liskovsoft.youtubeapi.lounge.models.commands.CommandItem;
import com.liskovsoft.youtubeapi.lounge.models.commands.PlaylistParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.SeekToParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.VoiceParams;
import com.liskovsoft.youtubeapi.lounge.models.commands.VolumeParams;
import com.liskovsoft.youtubeapi.service.data.YouTubeCommand;
import org.junit.Test;
import java.io.IOException;
import java.io.StringReader;
import static org.junit.Assert.*;

public class LoungeRulesRegressionTest {
    private CommandItem queueEvent(String type, String list, String index, String token, String selected, String... ids) {
        return new CommandItem() {
            @Override public String getType() { return type; }
            @Override public PlaylistParams getPlaylistParams() {
                return new PlaylistParams() {
                    @Override public String getPlaylistId() { return list; }
                    @Override public String getVideoId() { return selected; }
                    @Override public String getPlaylistIndex() { return index; }
                    @Override public String getCtt() { return token; }
                    @Override public String[] getVideoIds() { return ids; }
                };
            }
        };
    }

    @Test public void explicitClear(){
        LoungeService.QueueState q=new LoungeService.QueueState();
        q.update(queueEvent("setPlaylist","one","0","token","a","a","b"));
        assertEquals("one",q.list);
        q.update(queueEvent("updatePlaylist",null,null,null,null,""));
        assertNull("Old list remains, ctt="+q.ctt,q.list);
    }
}
