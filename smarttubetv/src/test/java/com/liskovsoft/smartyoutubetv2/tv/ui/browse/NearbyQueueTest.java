package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyQueueTest {
    @Test public void onlyConfirmedQueueMutationsShowFeedback() throws Exception {
        JSONObject cmd=new JSONObject().put("op","one").put("action","add");
        JSONObject reply=new JSONObject().put("ack","other");
        assertNull(NearbyQueue.confirmation(cmd,reply));
        reply.put("ack","one");
        assertEquals("Added to queue",NearbyQueue.confirmation(cmd,reply));
        cmd.put("action","editRow").put("value",1);
        assertNull(NearbyQueue.confirmation(cmd,reply));
        cmd.put("value",0);
        assertEquals("Removed from queue",NearbyQueue.confirmation(cmd,reply));
        reply.put("error","Queue changed");
        assertNull(NearbyQueue.confirmation(cmd,reply));
    }

    @Test public void combinedFilterBudgetIncludesPhoneDelta() throws Exception {
        char[] data=new char[42000];
        java.util.Arrays.fill(data,'界');
        JSONObject row=new JSONObject().put("name",new String(data));
        JSONObject tv=new JSONObject().put("channels",new JSONObject().put("a",row));
        JSONObject patch=new JSONObject().put("channels",new JSONObject().put("b",row));
        assertTrue(NearbyQueue.fitsFilters(tv));
        assertTrue(NearbyQueue.fitsFilters(patch));
        JSONObject proposed=new JSONObject(tv.toString());
        FilterExchange.apply(proposed,patch);
        assertFalse(NearbyQueue.fitsFilters(proposed));
        assertFalse(tv.getJSONObject("channels").has("b"));
    }

    @Test public void oversizedUtf8FiltersPreservePlaybackAndQueueReceipts() throws Exception {
        char[] large=new char[95000];
        java.util.Arrays.fill(large,'界');
        JSONObject filters=new JSONObject().put("channels",new String(large));
        NearbyQueue receipts=new NearbyQueue();
        JSONObject reply=new JSONObject().put("sync",true).put("filters",filters)
                .put("cmd",new JSONObject().put("action","pause"));
        assertFalse(receipts.alreadyApplied("edit",reply));
        receipts.remember("edit",reply);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        NearbyQueue.send(new DataOutputStream(bytes),reply);
        JSONObject got=NearbyQueue.receive(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        assertFalse(got.getBoolean("sync"));
        assertTrue(got.getBoolean("filtersTooLarge"));
        assertEquals("edit",got.getString("ack"));
        assertEquals("pause",got.getJSONObject("cmd").getString("action"));
        assertTrue(receipts.alreadyApplied("edit",new JSONObject()));
        assertEquals(large.length,filters.getString("channels").length());
    }

    @Test public void stalledSocketDropsLateTapsWithoutDiscardingQueueChanges() throws Exception {
        java.util.Queue<JSONObject> commands=new java.util.concurrent.ArrayBlockingQueue<>(12);
        for(String key:new String[]{"select","back","volume","search"})
            commands.add(new JSONObject().put("action","remote").put("id",key).put("queuedAt",100));
        for(String key:new String[]{"seek","next","openRow"})
            commands.add(new JSONObject().put("action",key).put("queuedAt",100));
        JSONObject edit=new JSONObject().put("action","editRow");
        JSONObject fresh=new JSONObject().put("action","remote").put("id","down").put("queuedAt",4500);
        commands.add(edit);
        commands.add(fresh);
        assertSame(edit,NearbyQueue.nextPending(commands,4600,true));
        assertSame(edit,commands.remove());
        assertSame(fresh,NearbyQueue.nextPending(commands,4600,true));
        assertSame(fresh,commands.peek());
        commands.add(new JSONObject().put("action","disconnect"));
        assertEquals("disconnect",NearbyQueue.nextPending(commands,4600,false).getString("action"));
        assertEquals(1,commands.size());
    }

    @Test public void reconnectKeepsSessionRequestWithoutRelaunchingTv() throws Exception {
        java.util.Queue<JSONObject> pending=new java.util.ArrayDeque<>();
        pending.add(new JSONObject().put("action","connect").put("op","abc").put("showTv",true));
        NearbyQueue.expirePlayback(pending);
        JSONObject retry=pending.remove();
        assertEquals("connect",retry.getString("action"));
        assertEquals("abc",retry.getString("op"));
        assertFalse(retry.has("showTv"));
    }

    @Test public void reconnectDropsOpensBehindPendingEdits() throws Exception {
        java.util.Queue<JSONObject> pending=new java.util.concurrent.ArrayBlockingQueue<>(24);
        for(String name:new String[]{"add","open","openRow","seek","clearQueue","clearUpcoming","editRow","first"})
            pending.add(new JSONObject().put("action",name));
        NearbyQueue.expirePlayback(pending);
        for(String name:new String[]{"add","editRow","first"})
            assertEquals(name,pending.remove().getString("action"));
        assertTrue(pending.isEmpty());
    }

    @Test public void dragCannotFollowDuplicateOrChangedQueue() throws Exception {
        JSONObject start=new JSONObject().put("current",new JSONObject().put("id","a"))
                .put("receiver","tv").put("queuePosition",0).put("revision",7);
        JSONObject end=new JSONObject(start.toString());
        assertTrue(NearbyQueue.sameOccurrence(start,end));
        assertFalse(NearbyQueue.sameOccurrence(start,end.put("queuePosition",2)));
        assertFalse(NearbyQueue.sameOccurrence(start,end.put("queuePosition",0).put("revision",8)));
        assertFalse(NearbyQueue.sameOccurrence(start,end.put("revision",7).put("receiver","other")));
    }

    @Test public void transportIsBoundToOneOccurrence() throws Exception {
        JSONObject command=new JSONObject().put("target","a").put("at",2).put("order",7);
        assertTrue(NearbyQueue.matches(command,"a",2,7));
        assertFalse(NearbyQueue.matches(command,"b",2,7));
        assertFalse(NearbyQueue.matches(command,"a",3,7));
        assertFalse(NearbyQueue.matches(command,"a",2,8));
        assertTrue(NearbyQueue.matches(new JSONObject(),"a",2,8));
        for(String name:new String[]{"play","pause","seek","next"})assertTrue(NearbyQueue.transport(name));
        assertFalse(NearbyQueue.transport("editRow"));
    }

    @Test public void retryAfterLostReplyReplaysReceiptButNotCommand() throws Exception {
        NearbyQueue receiver=new NearbyQueue();
        int changes=0;
        for(String id:new String[]{"a","a","b","b"}){
            JSONObject reply=new JSONObject();
            if(!receiver.alreadyApplied(id,reply)){
                changes++;
                if(id.equals("b"))reply.put("error","stale");
                receiver.remember(id,reply);
            }
            assertEquals(id,reply.getString("ack"));
            assertEquals(id.equals("b"),reply.has("error"));
        }
        assertEquals(2,changes);
    }

    @Test public void longQueueIsCompleteOrRejected() throws Exception {
        JSONArray items=new JSONArray();
        for(int i=0;i<301;i++)items.put(new JSONObject().put("index",i).put("id",i%3));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        NearbyQueue.send(new DataOutputStream(bytes),new JSONObject().put("queue",items).put("revision",5));
        byte[] data=bytes.toByteArray();
        JSONObject result=NearbyQueue.receive(new DataInputStream(new ByteArrayInputStream(data)));
        assertEquals(5,result.getInt("revision"));
        assertEquals(301,result.getJSONArray("queue").length());
        for(int i=0;i<301;i++)assertEquals(i,result.getJSONArray("queue").getJSONObject(i).getInt("index"));
        try {
            NearbyQueue.receive(new DataInputStream(new ByteArrayInputStream(data,0,data.length-1)));
            fail("Incomplete queue accepted");
        }catch(EOFException expected){}
    }

    @Test public void replacementTvCannotConfirmAnOldEdit() throws Exception {
        JSONObject tv=new JSONObject().put("receiver","tv").put("revision",8);
        assertTrue(NearbyQueue.sameQueue("tv",8,tv));
        assertFalse(NearbyQueue.sameQueue("other",8,tv));
        assertFalse(NearbyQueue.sameQueue("tv",7,tv));
        assertFalse(NearbyQueue.sameQueue("",8,new JSONObject()));
    }

    @Test public void retryAfterExhaustionDropsOnlyStaleConnect()throws Exception{
        java.util.Queue<JSONObject> commands=new java.util.concurrent.ArrayBlockingQueue<>(6);
        for(String action:new String[]{"connect","add","connect","disconnect"})
            commands.add(new JSONObject().put("action",action));
        NearbyQueue.expirePlayback(commands);
        assertEquals(4,commands.size());
        NearbyQueue.discardConnect(commands);
        assertEquals("add",commands.remove().getString("action"));
        assertEquals("disconnect",commands.remove().getString("action"));
        assertTrue(commands.isEmpty());
    }
}
