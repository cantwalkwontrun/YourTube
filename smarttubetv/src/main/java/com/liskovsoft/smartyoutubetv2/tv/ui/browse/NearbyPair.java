package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLSocket;
import okio.ByteString;
import org.json.JSONObject;

/** Local-only paired links. Incoming settings are never read until the caller has authenticated. */
final class NearbyPair {
    interface Handler {
        byte[] reply(String peerId,boolean first,byte[] incoming) throws Exception;
    }
    private static final int PORT=45321;
    private static final int LIMIT=4*1024*1024;
    private static final int MAGIC=0x59545031;
    private static final String HEX="[0-9a-f]{64}";
    private static final String PREFIX="yourtube-pair:1:";
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final ThreadPoolExecutor WORK=new ThreadPoolExecutor(0,4,30,TimeUnit.SECONDS,
            new SynchronousQueue<>());
    private static volatile NearbyPair current;
    private static NearbyPairTls identity;

    private final NearbyPairTls tls;
    private final String owner;
    private final ServerSocket socket;
    private final SharedPreferences links;
    private volatile Handler handler;
    private String invitation;
    private long expires;

    private NearbyPair(Context app,String scope,Handler callback,NearbyPairTls credentials) throws Exception {
        owner=scope;
        handler=callback;
        tls=credentials;
        links=app.getSharedPreferences("nearby_pairs_"+hash(scope),Context.MODE_PRIVATE);
        socket=tls.server.getServerSocketFactory().createServerSocket();
        socket.setReuseAddress(true);
        try {
            socket.bind(new InetSocketAddress(PORT),6);
        } catch (Exception e) {
            socket.close();
            throw e;
        }
    }

    static synchronized void start(Context context,String scope,Handler callback) throws Exception {
        if(scope==null || callback==null)throw new IOException("Missing profile");
        if(current!=null && current.owner.equals(scope) && !current.socket.isClosed()){
            current.handler=callback;
            return;
        }
        stop();
        Context app=context.getApplicationContext();
        if(identity==null)identity=NearbyPairTls.load(app);
        NearbyPair pair=new NearbyPair(app,scope,callback,identity);
        current=pair;
        new Thread(pair::listen,"YourTube nearby").start();
    }

    static synchronized void stop(){
        NearbyPair pair=current;
        current=null;
        if(pair!=null)try{pair.socket.close();}catch(IOException ignored){}
    }

    private static NearbyPair active()throws IOException{
        NearbyPair pair=current;
        if(pair==null || pair.socket.isClosed())throw new IOException("Nearby link stopped");
        return pair;
    }

    // No hostname resolution, public hosts, loopback or link-local service endpoints.
    static boolean local(String ip){
        if(ip==null || !ip.matches("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"))return false;
        String[] groups=ip.split("\\.");
        for(String group:groups)if((group.length()>1 && group.charAt(0)=='0') || Integer.parseInt(group)>255)return false;
        int first=Integer.parseInt(groups[0]),second=Integer.parseInt(groups[1]);
        return first==10 || first==172 && second>=16 && second<=31 || first==192 && second==168 ||
                first==100 && second>=64 && second<=127;
    }

    static List<String> addresses()throws Exception{
        List<String> list=new ArrayList<>();
        java.util.Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
        if(interfaces==null)return list;
        for(NetworkInterface net:Collections.list(interfaces)){
            try{
                if(!net.isUp() || net.isLoopback())continue;
            }catch(java.net.SocketException unavailable){
                continue; // One disappearing interface must not hide the TV's other connections.
            }
            for(InetAddress address:Collections.list(net.getInetAddresses())){
                String ip=address.getHostAddress();
                if(address instanceof Inet4Address && local(ip)){
                    if(net.getName().startsWith("wlan") || net.getName().startsWith("eth"))list.add(0,ip);
                    else list.add(ip);
                }
            }
        }
        return list;
    }

    static String random(){
        byte[] raw=new byte[32];
        RANDOM.nextBytes(raw);
        return ByteString.of(raw).hex();
    }

    private static String hash(String data){return ByteString.encodeUtf8(data).sha256().hex();}
    static boolean validCode(String code){
        if(code==null || code.length()>180 || !code.startsWith(PREFIX))return false;
        String[] fields=code.split(":",-1);
        return fields.length==6 && local(fields[2]) && Integer.toString(PORT).equals(fields[3]) &&
                fields[4].matches(HEX) && fields[5].matches(HEX);
    }

    static String peerId(String code)throws IOException{
        if(!validCode(code))throw new IOException("Invalid invitation");
        return hash(code.split(":")[5]);
    }

    static String invite()throws Exception{
        List<String> ips=addresses();
        if(ips.isEmpty())throw new IOException("No network");
        return invite(ips.get(0));
    }

    static synchronized String invite(String ip)throws Exception{
        NearbyPair pair=active();
        if(!local(ip))throw new IOException("Private network address required");
        pair.invitation=random();
        pair.expires=SystemClock.elapsedRealtime()+180000;
        return PREFIX+ip+":"+PORT+":"+pair.tls.pin+":"+pair.invitation;
    }

    static synchronized void cancelInvite(){if(current!=null)current.invitation=null;}

    static List<String> peers(){return list(false);}
    static List<String> incoming(){return list(true);}

    private static List<String> list(boolean incoming){
        List<String> ids=new ArrayList<>();
        NearbyPair pair=current;
        if(pair!=null)for(Map.Entry<String,?> entry:pair.links.getAll().entrySet()){
            try{
                if(!incoming || new JSONObject((String)entry.getValue()).getBoolean("in"))ids.add(entry.getKey());
            }catch(Exception ignored){}
        }
        Collections.sort(ids);
        return ids;
    }

    static String label(String id){
        try{return active().get(id).getString("name");}
        catch(Exception e){return "YourTube";}
    }

    static synchronized void forget(String id)throws Exception{
        if(!active().links.edit().remove(id).commit())throw new IOException("Cannot forget link");
    }

    private JSONObject get(String id)throws Exception{
        if(!id.matches(HEX))throw new IOException("Missing peer");
        String stored=links.getString(id,null);
        if(stored==null)throw new IOException("Unknown peer");
        return new JSONObject(stored);
    }

    private void save(String id,String secret,String ip,String pin,String label,boolean incoming)throws Exception{
        JSONObject link=new JSONObject().put("token",secret).put("ip",ip).put("pin",pin).put("name",label).put("in",incoming);
        synchronized(NearbyPair.class){
            if(active()!=this || !links.edit().putString(id,link.toString()).commit())throw new IOException("Pairing not saved");
        }
    }

    private void listen(){
        try{
            while(this==current){
                SSLSocket remote=(SSLSocket)socket.accept();
                try{WORK.execute(()->receive(remote));}
                catch(java.util.concurrent.RejectedExecutionException busy){remote.close();}
            }
        }catch(IOException ignored){}
        finally{try{socket.close();}catch(IOException ignored){}}
    }

    static byte[] read(DataInputStream input)throws IOException{
        int length=input.readInt();
        if(length<0 || length>LIMIT)throw new IOException("Invalid packet size");
        byte[] data=new byte[length];
        input.readFully(data);
        return data;
    }

    static void write(DataOutputStream output,byte[] data)throws IOException{
        if(data==null || data.length>LIMIT)throw new IOException("Invalid packet");
        output.writeInt(data.length);
        output.write(data);
        output.flush();
    }

    private static String readLabel(DataInputStream in)throws IOException{
        String label=in.readUTF();
        if(label.length()>128 || label.trim().isEmpty() || label.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))throw new IOException();
        return label;
    }

    static boolean matches(String a,String b){
        return a!=null && a.matches(HEX) && b!=null && b.matches(HEX) && MessageDigest.isEqual(ByteString.decodeHex(a).toByteArray(),
                ByteString.decodeHex(b).toByteArray());
    }

    private void receive(SSLSocket remote){
        try(SSLSocket secure=remote){
            String ip=secure.getInetAddress().getHostAddress();
            if(!local(ip) || active()!=this)return;
            NearbyPairTls.handshake(secure);
            DataInputStream input=new DataInputStream(secure.getInputStream());
            DataOutputStream output=new DataOutputStream(secure.getOutputStream());
            if(input.readInt()!=MAGIC)return;
            boolean first=input.readBoolean();
            String id=input.readUTF(), auth=input.readUTF();
            if(!id.matches(HEX))return;
            synchronized(NearbyPair.class){
                if(active()!=this)return;
                if(first){
                    if(SystemClock.elapsedRealtime()>=expires || !matches(invitation,auth) || !hash(auth).equals(id))return;
                    invitation=null;
                }else if(!matches(get(id).getString("token"),auth))return;
            }
            String pin=input.readUTF();
            String model=readLabel(input);
            if(!pin.matches(HEX) || tls.pin.equals(pin))return;
            if(!first && !pin.equals(get(id).getString("pin")))return;
            secure.setSoTimeout(first?60000:15000);
            byte[] data=read(input);
            if(active()!=this || !first && !links.contains(id))return;
            byte[] reply=handler.reply(id,first,data);
            if(reply==null || active()!=this || !first && !links.contains(id))return;
            // The reusable credential is independent of the QR, issued only after confirmation.
            String token=first?random():auth;
            output.writeInt(MAGIC);
            output.writeUTF(Build.MODEL);
            if(first)output.writeUTF(token);
            write(output,reply);
            if(first){
                if(input.readInt()!=MAGIC)return;
                save(id,token,ip,pin,model,true);
                output.writeInt(MAGIC);
                output.flush();
            }else{
                synchronized(NearbyPair.class){
                    JSONObject old=get(id);
                    if(!ip.equals(old.getString("ip")))save(id,token,ip,pin,model,old.getBoolean("in"));
                }
            }
        }catch(Exception ignored){
            // Reject unauthenticated, cancelled or malformed connections without logging secrets.
        }
    }

    static byte[] exchange(String code,byte[] data)throws Exception{
        NearbyPair pair=active();
        boolean first=validCode(code);
        String id=first?peerId(code):code;
        String ip,pin,auth;
        if(first){
            String[] fields=code.split(":");
            ip=fields[2];
            pin=fields[4];
            auth=fields[5];
        }else{
            JSONObject link=pair.get(id);
            ip=link.getString("ip");
            pin=link.getString("pin");
            auth=link.getString("token");
        }
        if(!local(ip) || pin.equals(pair.tls.pin))throw new IOException("Invalid peer address");
        try(SSLSocket socket=(SSLSocket)NearbyPairTls.client(pin).getSocketFactory().createSocket()){
            socket.connect(new InetSocketAddress(ip,PORT),5000);
            NearbyPairTls.handshake(socket);
            socket.setSoTimeout(first?60000:15000);
            if(active()!=pair || !first && !pair.links.contains(id))throw new IOException("Link closed");
            DataOutputStream output=new DataOutputStream(socket.getOutputStream());
            DataInputStream input=new DataInputStream(socket.getInputStream());
            output.writeInt(MAGIC);
            output.writeBoolean(first);
            output.writeUTF(id);
            output.writeUTF(auth);
            output.writeUTF(pair.tls.pin);
            output.writeUTF(Build.MODEL);
            write(output,data);
            if(input.readInt()!=MAGIC)throw new IOException("Pairing declined");
            String model=readLabel(input);
            String secret=first?input.readUTF():auth;
            if(!secret.matches(HEX))throw new IOException("Invalid peer credential");
            byte[] reply=read(input);
            if(first){
                output.writeInt(MAGIC);
                output.flush();
                if(input.readInt()!=MAGIC)throw new IOException("Pairing cancelled");
                pair.save(id,secret,ip,pin,model,false);
            }
            if(active()!=pair || !pair.links.contains(id))throw new IOException("Link closed");
            return reply;
        }
    }
}
