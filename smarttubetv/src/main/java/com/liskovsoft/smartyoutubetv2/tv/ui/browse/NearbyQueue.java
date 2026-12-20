package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** The sender has one outstanding command. Keep its receipt across socket reconnects. */
final class NearbyQueue {
    private String lastId, lastError;
    boolean alreadyApplied(String id, JSONObject reply) throws JSONException {
        if (id.isEmpty()) return false;
        reply.put("ack",id);
        if (!id.equals(lastId)) return false;
        if (lastError!=null) reply.put("error",lastError);
        return true;
    }
    void remember(String id, JSONObject reply) throws JSONException {
        lastId=id;
        lastError=reply.has("error")?reply.getString("error"):null;
    }

    // Stream complete snapshots in bounded frames. Never publish a half-read tail.
    static void write(DataOutputStream out,JSONObject body) throws Exception {
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>262144) throw new IOException("Oversized frame");
        out.writeInt(bytes.length);
        out.write(bytes);
    }
    static JSONObject read(DataInputStream in) throws Exception {
        int n=in.readInt();
        if(n<=0 || n>262144) throw new IOException("Invalid frame");
        byte[] bytes=new byte[n];
        in.readFully(bytes);
        return new JSONObject(new String(bytes,StandardCharsets.UTF_8));
    }
    static void send(DataOutputStream out,JSONObject reply) throws Exception {
        JSONArray items=reply.optJSONArray("queue");
        if(items!=null) {
            reply.remove("queue");
            reply.put("count",items.length());
        }
        write(out,reply);
        if(items!=null)for(int i=0;i<items.length();){
            JSONArray part=new JSONArray();
            while(i<items.length() && part.length()<64)part.put(items.getJSONObject(i++));
            write(out,new JSONObject().put("rows",part));
        }
        out.flush();
    }
    static JSONObject receive(DataInputStream in) throws Exception {
        JSONObject reply=read(in);
        if(!reply.has("count"))return reply;
        int count=reply.getInt("count");
        if(count<0 || count>100000)throw new IOException("Invalid queue length");
        JSONArray items=new JSONArray();
        while(items.length()<count){
            JSONArray part=read(in).getJSONArray("rows");
            if(part.length()==0 || part.length()>64 || items.length()+part.length()>count)
                throw new IOException("Invalid queue page");
            for(int i=0;i<part.length();i++)items.put(part.getJSONObject(i));
        }
        return reply.put("queue",items);
    }
}
