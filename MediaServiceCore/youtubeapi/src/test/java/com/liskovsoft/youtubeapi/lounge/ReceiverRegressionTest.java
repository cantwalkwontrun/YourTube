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

public class ReceiverRegressionTest {
    @Test public void snapshotAppliesPositionAfterNewOrderAndSuppressesBufferedPlayback() {
        LoungeService.QueueState q=new LoungeService.QueueState();
        q.update(queueEvent("setPlaylist",null,"0",null,"a","a","c","a","d"));
        CommandItem order=queueEvent("updatePlaylist",null,null,null,null,"a","b","a");
        CommandItem position=queueEvent("updatePlaylist",null,"2",null,"a",(String[])null);
        java.util.List<CommandItem> received=new java.util.ArrayList<>();
        LoungeService.deliverSnapshot(new LoungeService.Stream(),java.util.Arrays.asList(
                order,queueEvent("play",null,null,null,null),position),received::add);
        assertEquals(java.util.Arrays.asList(order,position),received);
        SenderQueue sender=new SenderQueue();
        assertFalse(sender.hasOrder());
        sender.replace(new String[]{"a","c","a","d"},0);
        for(CommandItem item:received) {
            q.update(item);
            PlaylistParams data=item.getPlaylistParams();
            if(data.getVideoIds()!=null)sender.replace(data.getVideoIds(),data.parsedIndex());
            else assertTrue(sender.selectOccurrence("a",data.parsedIndex(),data.getVideoId()));
        }
        assertTrue(sender.hasOrder());
        assertEquals(2,sender.indexOf("a"));
        assertArrayEquals(new String[]{"a"},sender.from("a"));
        assertArrayEquals(new String[]{"a","b","a"},q.ids);
        assertEquals("2",q.indexFor("a",-1));
        received.clear();
        LoungeService.deliverSnapshot(new LoungeService.Stream(),java.util.Arrays.asList(
                order,position,queueEvent("stopVideo",null,null,null,null)),received::add);
        assertTrue(received.isEmpty());
    }

    private static CommandItem presence(String type, String id) {
        return new CommandItem() {
            @Override public String getType() { return type; }
            @Override public com.liskovsoft.youtubeapi.lounge.models.commands.RemoteParams getRemoteParams() {
                return new com.liskovsoft.youtubeapi.lounge.models.commands.RemoteParams() {
                    @Override public String getDeviceId() { return id; }
                };
            }
        };
    }

    @Test public void remainingSenderCanPauseInSameBatch() {
        java.util.List<String> delivered = new java.util.ArrayList<>();
        LoungeService.deliverBatch(new LoungeService.Stream(), java.util.Arrays.asList(
                presence("remoteConnected","A"), presence("remoteConnected","B"),
                presence("remoteDisconnected","A"), queueEvent("pause",null,null,null,null)),
                item -> delivered.add(item.getType()));
        assertEquals(java.util.Arrays.asList("remoteConnected","remoteConnected","pause"),delivered);
    }

    @Test public void unknownDurationStillReportsPlaying() {
        java.util.Map<String,String> state = LoungeService.createStateChange(1200,-1,1);
        assertEquals("1",state.get("req0_state"));
        assertFalse(state.containsKey("req0_duration"));
    }

    @Test public void noopAndCommandsAreSeparateFrames() throws Exception {
        String heartbeat = "[[1,[\"noop\"]]\n]";
        String batch = "[[2,[\"play\"]],[3,[\"pause\"]]]";
        LoungeFrameReader reader = new LoungeFrameReader(new StringReader(
                heartbeat.length()+"\n"+heartbeat+"\r\n"+batch.length()+"\n"+batch));
        assertEquals(heartbeat,reader.next());
        assertEquals(batch,reader.next());
        assertNull(reader.next());
    }

    @Test public void unicodeAndQuotedBracketsDoNotDesynchroniseNextFrame() throws Exception {
        String frame = "[[1,[\"name\",{\"text\":\"🐈 \\\" ] [ ]\"}]]]";
        LoungeFrameReader reader = new LoungeFrameReader(new StringReader(frame.length()+"\n"+frame+"2\n[]"));
        assertEquals(frame,reader.next());
        assertEquals("[]",reader.next());
    }

    @Test public void malformedOrOversizedFramesFailClosed() {
        for (String value : new String[]{"12\n[[1]", "99999999\n[]","21\nnot an array"}) {
            try {
                new LoungeFrameReader(new StringReader(value)).next();
                fail("Accepted malformed frame");
            } catch (IOException expected) { }
        }
    }

    @Test public void restartRetainsExactOrderAndDuplicateOccurrence() {
        SenderQueue before = new SenderQueue();
        before.replace(new String[]{"a", "b", "a", "c", "c"}, 2);
        String saved = before.snapshot("a", 2);
        SenderQueue after = new SenderQueue();
        assertTrue(after.restore(saved, "a", 2));
        assertArrayEquals(new String[]{"a", "c", "c"}, after.from("a"));
        assertArrayEquals(new String[]{"b", "a", "c", "c"}, after.from("b"));
        assertFalse(after.restore(saved, "a", 1));
        assertFalse(after.restore("a,b,a,", "a", 2));
        assertFalse(after.restore(null, "a", 2));
        assertArrayEquals(new String[]{"a", "c", "c"}, after.from("a"));
        after.replace(null, -1);
        assertNull(after.snapshot("a", 2));
    }

    @Test public void additionsSurviveAdvanceAndSnapshotCannotBeMutated() {
        SenderQueue q=new SenderQueue();
        String[] input={"a","b","c"};
        q.replace(input,0);
        input[1]="x";
        q.from("a")[1]="y";
        assertArrayEquals(new String[]{"a","b","c"},q.from("a"));
        assertArrayEquals(new String[]{"b","c"},q.from("b"));
        long before=q.revision();
        q.replace(new String[]{"a","b","d","c"},1);
        assertTrue(q.revision()>before);
        assertArrayEquals(new String[]{"b","d","c"},q.from("b"));
        q.replace(null,-1);
        assertNull(q.from("b"));
    }

    @Test public void duplicateOrPartialQueuesNeedUnambiguousCurrentItem() {
        SenderQueue q=new SenderQueue();
        String[] ids={"a","b","a","c"};
        q.replace(ids,0);
        assertArrayEquals(new String[]{"a","c"},q.from("a",2));
        q.replace(ids,2);
        assertArrayEquals(new String[]{"a","c"},q.from("a"));
        q.replace(ids,-1);
        assertNull(q.from("a"));
        assertNull(q.from("x"));
        q.replace(new String[]{"a",""},0);
        assertNull(q.from("a"));
    }

    @Test public void outboundIndexUsesVerifiedOccurrence() {
        String[] ids={"a","b","a","c"};
        assertEquals("2", LoungeService.currentIndex("a",ids,"0",2));
        assertEquals("0", LoungeService.currentIndex("a",ids,"0",1));
        assertNull(LoungeService.currentIndex("a",ids,null,1));
        assertEquals("3", LoungeService.currentIndex("c",ids,"0",1));
    }

    private Command decode(final String type, final String start) {
        return YouTubeCommand.from(new CommandItem() {
            @Override public String getType() { return type; }
            @Override public PlaylistParams getPlaylistParams() {
                return new PlaylistParams() {
                    @Override public String getVideoId() {return "a";}
                    @Override public String[] getVideoIds() {return new String[]{"a","b"};}
                    @Override public String getCurrentTimeSec() {return start;}
                    @Override public String getPlaylistIndex() {return "0";}
                };
            }
        });
    }

    @Test public void missingStartDoesNotSeekToZero() {
        assertEquals(-1,decode("setPlaylist",null).getCurrentTimeMs());
        assertEquals(0,decode("setPlaylist","0").getCurrentTimeMs());
        assertEquals(1250,decode("setPlaylist","1.25").getCurrentTimeMs());
    }

    @Test public void updateCarriesSenderOrderAndIndex() {
        Command c=decode("updatePlaylist",null);
        assertEquals(Command.TYPE_UPDATE_PLAYLIST,c.getType());
        assertEquals("a",c.getVideoId());
        assertEquals(0,c.getPlaylistIndex());
        assertArrayEquals(new String[]{"a","b"},c.getVideoIds());
    }

    @Test public void partialUpdateOnlyKeepsPositionForSamePlaylist() {
        SenderQueue q = new SenderQueue();
        assertEquals(3, q.updatePosition("a", 3, false, null, -1, null));
        assertEquals(-1, q.updatePosition("a", 3, true, null, -1, null));
        assertEquals(-1, q.updatePosition("a", 3, true, null, 2, "b"));
        assertEquals(2, q.updatePosition("a", 3, true, null, 2, "a"));
        String[] ids = {"a", "b", "a"};
        assertEquals(-1, q.updatePosition("a", 0, false, ids, -1, null));
        assertEquals(2, q.updatePosition("a", 0, false, ids, 2, "a"));
        assertEquals(-1, q.updatePosition("a", 0, false, ids, 2, "b"));
        assertNull(q.from("a"));
    }

    @Test public void outboundPositionBelongsToItsSelectedVideo() {
        LoungeService.QueueState q = new LoungeService.QueueState();
        q.update(queueEvent("setPlaylist", "one", "2", "token", "b", "a", "b", "a"));
        assertNull(q.indexFor("a", -1));
        assertEquals("1", q.indexFor("b", -1));
        q.update(queueEvent("updatePlaylist", null, "2", null, "b", (String[]) null));
        assertNull(q.indexFor("a", -1));
        assertEquals("2", q.indexFor("b", -1));
    }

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

    @Test public void newOrderCannotUsePreviousPositionForRepeats() {
        LoungeService.QueueState q = new LoungeService.QueueState();
        q.update(queueEvent("setPlaylist", "one", "0", "token", "a", "a", "b"));
        q.update(queueEvent("updatePlaylist", null, null, null, null, "a", "a", "b"));
        assertNull(LoungeService.currentIndex("a", q.ids, q.index, -1));
        assertEquals("one", q.list);
        assertEquals("token", q.ctt);
        q.update(queueEvent("updatePlaylist", "two", null, null, null, "a", "b"));
        assertNull(q.ctt);
        assertEquals("two", q.list);
    }

    @Test public void bindingTheSameScreenKeepsTheSelectedRepeatOnlyForThatScreen() {
        LoungeService.QueueState q = new LoungeService.QueueState();
        q.bindScreen("screen1");
        q.update(queueEvent("setPlaylist","one","2","token","a","a","b","a","c"));
        assertTrue(q.bindScreen("screen1"));
        assertEquals("2", q.indexFor("a",2));
        assertEquals("one",q.list);
        assertEquals("token",q.ctt);
        assertFalse(q.bindScreen("screen2"));
        assertNull(q.ids);
        assertNull(q.list);
        assertNull(q.ctt);
    }

    @Test public void stopDisconnectAndExplicitResetClearOutboundQueue() {
        for (String type : new String[]{"stopVideo", "remoteDisconnected", "reset"}) {
            LoungeService.QueueState q = new LoungeService.QueueState();
            q.update(queueEvent("setPlaylist", "list", "1", "token", "b", "a", "b"));
            if ("reset".equals(type)) q.clear();
            else q.update(queueEvent(type, null, null, null, null));
            assertNull(q.index);
            assertNull(q.selectedId);
            assertNull(q.list);
            assertNull(q.ctt);
            assertNull(q.ids);
        }
    }

    @Test public void invalidOpenDoesNotReplacePlaybackOrOutboundQueue() {
        LoungeService.QueueState q = new LoungeService.QueueState();
        q.update(queueEvent("setPlaylist", "one", "0", "token", "a", "a", "b"));
        for (String invalid : new String[]{"", " ", "a,b", "a/b", "a b"}) {
            CommandItem item = queueEvent("setPlaylist", "two", "0", null, invalid, invalid);
            q.update(item);
            assertEquals("one", q.list);
            assertNull(YouTubeCommand.from(item));
        }
    }

    @Test public void minusOneIsAValidVolumeStep() {
        Command command = YouTubeCommand.from(new CommandItem() {
            @Override public String getType() { return "setVolume"; }
            @Override public VolumeParams getVolumeParams() {
                return new VolumeParams() {
                    @Override public String getDelta() { return "-1"; }
                };
            }
        });
        assertNotNull(command);
        assertTrue(command.hasDelta());
        assertEquals(-1, command.getDelta());
    }

    @Test public void invalidStartTimesDoNotRewindOrOverflow() {
        assertEquals(-1, decode("setPlaylist", "-0.0001").getCurrentTimeMs());
        assertEquals(-1, decode("setPlaylist", "9999999999999999999999999").getCurrentTimeMs());
    }

    @Test public void invalidIndexIsNeverEchoed() {
        LoungeService.QueueState q = new LoungeService.QueueState();
        for (String index : new String[]{"-1", "bad", "2147483648"}) {
            q.update(queueEvent("setPlaylist", "one", index, null, "a", (String[]) null));
            assertNull(q.indexFor("a", -1));
            assertEquals(-1, YouTubeCommand.from(queueEvent("setPlaylist", "one", index, null, "a")).getPlaylistIndex());
        }
    }

    @Test public void trailingControlsCannotReopenPlaybackInClosingBatch() {
        for (String end : new String[]{"stopVideo", "remoteDisconnected"}) {
            LoungeService.Stream stream = new LoungeService.Stream();
            java.util.List<String> delivered = new java.util.ArrayList<>();
            LoungeService.OnCommand callback = item -> delivered.add(item.getType());
            CommandItem play = queueEvent("play", null, null, null, null);
            LoungeService.deliverBatch(stream, java.util.Arrays.asList(
                    queueEvent(end, null, null, null, null), play,
                    queueEvent("setPlaylist", null, null, null, ""), play,
                    queueEvent("updatePlaylist", "one", null, null, "a"),
                    queueEvent("setVolume", null, null, null, null),
                    queueEvent("voiceCommand", null, null, null, null),
                    queueEvent("dpadCommand", null, null, null, null),
                    queueEvent("setSubtitlesTrack", null, null, null, "a"),
                    queueEvent("seekTo", null, null, null, null)), callback);
            assertEquals(java.util.Arrays.asList(end), delivered);
            LoungeService.deliverBatch(stream, java.util.Arrays.asList(play), callback);
            assertEquals(java.util.Arrays.asList(end, "play"), delivered);
            delivered.clear();
            LoungeService.deliverBatch(stream, java.util.Arrays.asList(
                    queueEvent(end, null, null, null, null),
                    queueEvent("remoteConnected", null, null, null, null), play,
                    queueEvent(end, null, null, null, null),
                    queueEvent("setPlaylist", "one", "0", null, "a"), play), callback);
            assertEquals(java.util.Arrays.asList(end, "remoteConnected", "play", end, "setPlaylist", "play"), delivered);
        }
    }

    @Test public void remoteButtonsAfterNewSenderStillWorkInSameBatch() {
        java.util.List<String> delivered = new java.util.ArrayList<>();
        LoungeService.deliverBatch(new LoungeService.Stream(), java.util.Arrays.asList(
                queueEvent("remoteDisconnected", null, null, null, null),
                queueEvent("dpadCommand", null, null, null, null),
                queueEvent("remoteConnected", null, null, null, null),
                queueEvent("dpadCommand", null, null, null, null),
                queueEvent("setVolume", null, null, null, null)), item -> delivered.add(item.getType()));
        assertEquals(java.util.Arrays.asList("remoteDisconnected", "remoteConnected", "dpadCommand", "setVolume"), delivered);
    }

    @Test public void packagingCannotReuseAnOffsetIssuedToAnotherPost() {
        java.util.Map<String, String> volume = CommandParams.getOnVolumeChanged(10);
        java.util.Map<String, String> state = CommandParams.getOnStateChange(200, 3000, CommandParams.STATE_PLAYING);
        int separate = Integer.parseInt(CommandParams.getOnVolumeChanged(15).get("ofs"));
        int packaged = Integer.parseInt(CommandParams.packageCommands(volume, state).get("ofs"));
        int following = Integer.parseInt(CommandParams.getOnVolumeChanged(20).get("ofs"));
        assertTrue("single message offset was reused", following > separate);
        assertTrue("batch offsets overlap", packaged > separate && following >= packaged + 2);
    }

    @Test public void anonymousQueueRetainsOrderAcrossPositionAndTokenUpdates() {
        LoungeService.QueueState q = new LoungeService.QueueState();
        q.update(queueEvent("setPlaylist", null, "0", "token", "a", "a", "b", "a", "c"));
        q.update(queueEvent("updatePlaylist", null, null, "new", null, (String[]) null));
        assertEquals("new", q.ctt);
        assertEquals("1", q.indexFor("b", -1));
        q.update(queueEvent("updatePlaylist", null, "2", null, "a", (String[]) null));
        assertEquals("2", q.indexFor("a", -1));
        assertEquals("3", q.indexFor("c", -1));
        SenderQueue sender = new SenderQueue();
        sender.replace(new String[]{"a", "b", "a", "c"}, 0);
        assertFalse(sender.selectOccurrence("a", 1, "a"));
        assertFalse(sender.selectOccurrence("a", 2, "b"));
        assertTrue(sender.selectOccurrence("a", 2, null));
        assertArrayEquals(new String[]{"a", "c"}, sender.from("a"));
    }

    @Test public void malformedControlsNeverBecomeActions() {
        for (String seconds : new String[]{"-0.0001", "9999999999999999999999999", "NaN", "Infinity", ""}) {
            assertNull(YouTubeCommand.from(new CommandItem() {
                @Override public String getType() { return "seekTo"; }
                @Override public SeekToParams getSeekToParams() {
                    return new SeekToParams() {
                        @Override public String getNewTimeSec() { return seconds; }
                    };
                }
            }));
        }
        assertNull(YouTubeCommand.from(new CommandItem() {
            @Override public String getType() { return "voiceCommand"; }
            @Override public VoiceParams getVoiceParams() {
                return new VoiceParams() {
                    @Override public String getStatus() { return "UNKNOWN"; }
                };
            }
        }));
        assertNull(YouTubeCommand.from(new CommandItem() {
            @Override public String getType() { return "dpadCommand"; }
            @Override public String getKey() { return "UNKNOWN"; }
        }));
        assertNull(YouTubeCommand.from(new CommandItem() {
            @Override public String getType() { return "setVolume"; }
            @Override public VolumeParams getVolumeParams() {
                return new VolumeParams() {
                    @Override public String getDelta() { return "2147483647"; }
                };
            }
        }));
    }
}
