package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyQueueTest {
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
}
