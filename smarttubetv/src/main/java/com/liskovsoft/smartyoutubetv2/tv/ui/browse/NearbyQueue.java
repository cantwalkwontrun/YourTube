package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** The sender has one outstanding command. Keep its receipt across socket reconnects. */
final class NearbyQueue {
    private String lastId, lastError;

    static String confirmation(JSONObject command,JSONObject reply){
        String op=command.optString("op");
        if(op.isEmpty() || !op.equals(reply.optString("ack")) || reply.has("error"))return null;
        switch(command.optString("action")){
            case "add":return "Added to queue";
            case "first":return "Playing next";
            case "edit":case "editRow":return command.optLong("value",-1)==0?"Removed from queue":null;
            case "undoRemoval":return "Restored to queue";
            case "clearQueue":return "Queue cleared";
            case "clearUpcoming":return "Upcoming videos cleared";
            default:return null;
        }
    }

    static boolean transport(String action){
        return "play".equals(action) || "pause".equals(action) || "seek".equals(action) || "next".equals(action);
    }

    // A socket can stall for several seconds without reconnecting. Do not send a burst
    // of old button taps after it recovers, or navigate on the way to disconnecting.
    static JSONObject nextPending(java.util.Queue<JSONObject> commands,long now,boolean remoteAllowed){
        JSONObject cmd;
        while((cmd=commands.peek())!=null && (cmd.has("queuedAt") || "remote".equals(cmd.optString("action")))){
            if(remoteAllowed && NearbyVolume.fresh(now,cmd.optLong("queuedAt",-1)))break;
            commands.remove();
        }
        return cmd;
    }

    static void expirePlayback(java.util.Queue<JSONObject> commands){
        java.util.Iterator<JSONObject> pending=commands.iterator();
        while(pending.hasNext()){
            JSONObject cmd=pending.next();
            // A lost receipt may require a retry, but the launch gesture is no longer fresh.
            cmd.remove("showTv");
            String action=cmd.optString("action");
            if("remote".equals(action) || transport(action) || "open".equals(action) || "openRow".equals(action) ||
                    "clearQueue".equals(action) || "clearUpcoming".equals(action) || "undoRemoval".equals(action))pending.remove();
        }
    }

    // A manual Retry may come from Settings long after the user returned to local playback.
    static void discardConnect(java.util.Queue<JSONObject> commands){
        java.util.Iterator<JSONObject> pending=commands.iterator();
        while(pending.hasNext())if("connect".equals(pending.next().optString("action")))pending.remove();
    }

    static boolean sameQueue(String receiver,long revision,JSONObject current){
        return receiver!=null && !receiver.isEmpty() && receiver.equals(current.optString("receiver"))
                && revision>=0 && revision==current.optLong("revision",-1);
    }

    static boolean sameOccurrence(JSONObject start,JSONObject end){
        JSONObject first=start.optJSONObject("current"), last=end.optJSONObject("current");
        return first!=null && last!=null && start.has("receiver") &&
                start.optString("receiver").equals(end.optString("receiver")) &&
                first.has("id") && first.optString("id").equals(last.optString("id")) &&
                start.has("queuePosition") && start.optInt("queuePosition")==end.optInt("queuePosition",-2) &&
                start.has("revision") && start.optLong("revision")==end.optLong("revision",-1);
    }

    static boolean matches(JSONObject command,String video,int position,long revision){
        // Older clients have no target. Never interpret a partial target as a match.
        if(!command.has("target"))return true;
        return video!=null && video.equals(command.optString("target"))
                && command.optInt("at",-1)==position && command.optLong("order",-1)==revision;
    }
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

    // Keep space in the control frame for playback state and command receipts.
    static boolean fitsFilters(JSONObject filters) {
        return filters.toString().getBytes(StandardCharsets.UTF_8).length<=240*1024;
    }

    // Stream complete snapshots in bounded frames. Never publish a half-read tail.
    static void write(DataOutputStream out,JSONObject body) throws Exception {
        byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
        // Suspend sync for this frame without treating omitted rules as removals.
        if(bytes.length>262144 && body.optBoolean("sync") && body.has("filters")) {
            body.put("sync",false).put("filters",new JSONObject()).put("filtersTooLarge",true);
            bytes=body.toString().getBytes(StandardCharsets.UTF_8);
        }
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
