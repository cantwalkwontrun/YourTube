package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.content.SharedPreferences;
import com.liskovsoft.youtubeapi.lounge.CastName;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLSocket;
import okio.ByteString;

/** Private-network transport. An invitation grants one approval request, never settings access. */
final class RemoteWifi implements Closeable {
    private static final String PREFIX="yourtube-remote:1:";
    private static final String HEX="[0-9a-f]{64}";
    static final int PORT=45322;
    private static final int PAIR_PORT=45323;
    private static final int PAIR=0x59545231, SESSION=0x59545331;
    private volatile ServerSocket server;
    private volatile SSLSocket socket;
    private volatile Socket pending;
    private String matched;
    private volatile boolean closed;

    static final class Peer {
        final String ip,pin,token,name;
        Peer(String ip,String pin,String token,String name)throws IOException{
            if(!NearbyPair.local(ip) || !pin.matches(HEX) || !token.matches(HEX))throw new IOException("Invalid TV link");
            this.ip=ip;
            this.pin=pin;
            this.token=token;
            this.name=NearbyTargets.label(CastName.clean(name),"YourTube");
        }
        static Peer load(SharedPreferences p)throws IOException{
            return new Peer(p.getString("address",""),p.getString("pin",""),p.getString("token",""),p.getString("name",""));
        }
        String id(){return "wifi:"+ByteString.encodeUtf8(token).sha256().hex();}
        Peer at(String address)throws IOException{
            return address==null || ip.equals(address)?this:new Peer(address,pin,token,name);
        }
        void rememberAddress(SharedPreferences prefs)throws IOException{
            // Run on the main thread after TLS, session authentication and the profile check.
            if(!id().equals(prefs.getString("peer","")) || !pin.equals(prefs.getString("pin","")))
                throw new IOException("Link replaced");
            prefs.edit().putString("address",ip).apply();
        }
        // Called by the pairing worker. Android changes the in-memory map even if commit fails.
        void save(SharedPreferences p,String scope,String viewer)throws IOException{
            if(!p.edit().clear().putString("peer",id()).putString("address",ip).putString("pin",pin)
                .putString("token",token).putString("name",name).putString("scope",scope)
                .putString("viewer",viewer).putBoolean("sync",false).commit())
                throw new IOException("Could not save Wi-Fi link");
        }

        void restoreIfCurrent(SharedPreferences prefs,java.util.Map<String,?> previous){
            if(!id().equals(prefs.getString("peer",null)))return;
            SharedPreferences.Editor restore=prefs.edit().clear();
            // The private Wi-Fi store contains string fields and the sync flag.
            for(java.util.Map.Entry<String,?> entry:previous.entrySet()){
                Object value=entry.getValue();
                if(value instanceof String)restore.putString(entry.getKey(),(String)value);
                else if(value instanceof Boolean)restore.putBoolean(entry.getKey(),(Boolean)value);
            }
            restore.apply();
        }
    }

    static String invite(String address,String pin)throws IOException{
        if(!NearbyPair.local(address) || !pin.matches(HEX))throw new IOException("Invalid invitation");
        return PREFIX+address+":"+pin+":"+NearbyPair.random();
    }

    static boolean validCode(String code){
        if(code==null || code.length()>170 || !code.startsWith(PREFIX))return false;
        String[] parts=code.split(":",-1);
        return parts.length==5 && NearbyPair.local(parts[2]) && parts[3].matches(HEX) && parts[4].matches(HEX);
    }

    static String checkCode(String code){
        // Display a short comparison value, never the invitation or the saved credential.
        return String.format(Locale.US,"%06d",Integer.parseInt(ByteString.encodeUtf8(code).sha256().hex().substring(0,6),16)%1000000);
    }

    private void checkOpen()throws IOException{
        if(closed)throw new IOException("Closed");
    }

    void listen(NearbyPairTls identity,boolean pairing)throws IOException{
        server=pairing?new ServerSocket():identity.server.getServerSocketFactory().createServerSocket();
        checkOpen();
        server.setReuseAddress(true);
        try{
            server.bind(new InetSocketAddress(pairing?PAIR_PORT:PORT),4);
        }catch(IOException failed){
            server.close();
            throw failed;
        }
    }

    private SSLSocket dial(String address,String pin,int port)throws Exception{
        if(!NearbyPair.local(address))throw new IOException("Local address required");
        socket=(SSLSocket)NearbyPairTls.client(pin).getSocketFactory().createSocket();
        checkOpen();
        socket.connect(new InetSocketAddress(address,port),5000);
        NearbyPairTls.handshake(socket);
        return socket;
    }

    private static void send(SSLSocket s,int kind,String auth,String name)throws IOException{
        DataOutputStream out=new DataOutputStream(s.getOutputStream());
        out.writeInt(kind);
        out.writeUTF(auth);
        if(name!=null)out.writeUTF(name);
        out.flush();
    }

    private static void ack(SSLSocket s,int kind)throws IOException{
        DataOutputStream out=new DataOutputStream(s.getOutputStream());
        out.writeInt(kind);
        out.flush();
    }

    // Track only in-flight handshakes. A listener hands off exactly one connection.
    private final Set<Socket> handshakes=new HashSet<>();
    private int wrongCodes;

    private static void discard(Closeable connection){
        try{connection.close();}catch(IOException ignored){}
    }

    private synchronized boolean reserve(Socket raw){
        return !closed && socket==null && handshakes.size()<3 && handshakes.add(raw);
    }

    private void reject(Socket raw){
        synchronized(this){if(!handshakes.remove(raw))return;}
        discard(raw);
    }

    private void verify(Socket raw,NearbyPairTls identity,String expected,String manual){
        try{
            SSLSocket candidate;
            String offer=null;
            if(identity!=null){
                candidate=offerTls(raw,identity);
                offer=readOffer(candidate,expected,manual);
                if(offer==null){
                    // Only a complete, correctly framed credential counts as a guess.
                    synchronized(this){
                        if(handshakes.contains(raw) && ++wrongCodes>=5)discard(server);
                    }
                    return;
                }
            }else{
                candidate=(SSLSocket)raw;
                NearbyPairTls.handshake(candidate);
                if(!validRequest(candidate,SESSION,expected))return;
            }
            synchronized(this){
                if(closed || socket!=null || wrongCodes>=5 || !handshakes.remove(raw))return;
                socket=candidate;
                matched=offer;
                discard(server); // Wake accept. The caller owns the authenticated socket.
            }
        }catch(IOException rejected){
            // A disconnected or malformed client doesn't spend a pairing attempt.
        }finally{reject(raw);}
    }

    private SSLSocket accept(NearbyPairTls identity,String expected,String manual)throws Exception{
        ThreadPoolExecutor workers=new ThreadPoolExecutor(3,3,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(3));
        ScheduledThreadPoolExecutor timer=new ScheduledThreadPoolExecutor(1);
        timer.setRemoveOnCancelPolicy(true);
        try{
            while(true){
                Socket raw;
                try{raw=server.accept();}
                catch(IOException stopped){
                    synchronized(this){
                        checkOpen();
                        if(socket!=null)break;
                        if(wrongCodes>=5)throw new IOException("Request a new TV code");
                        throw stopped;
                    }
                }
                if(!NearbyPair.local(raw.getInetAddress().getHostAddress()) || !reserve(raw)){
                    discard(raw);
                    continue;
                }
                java.util.concurrent.ScheduledFuture<?> deadline=timer.schedule(()->reject(raw),10,TimeUnit.SECONDS);
                try{
                    workers.execute(()->{
                        try{verify(raw,identity,expected,manual);}
                        finally{deadline.cancel(false);}
                    });
                }catch(RejectedExecutionException busy){
                    deadline.cancel(false);
                    reject(raw);
                }
            }
        }finally{
            Socket[] unfinished;
            synchronized(this){unfinished=handshakes.toArray(new Socket[0]);handshakes.clear();}
            for(Socket raw:unfinished)discard(raw);
            timer.shutdownNow();
            workers.shutdownNow();
        }
        checkOpen();
        if(identity==null)ack(socket,SESSION);
        return socket;
    }

    // The only cleartext field is the public certificate fingerprint. QR clients already
    // have the pin. Number entry also requires comparing both displays before saving it.
    static SSLSocket offerTls(Socket raw,NearbyPairTls identity)throws IOException{
        DataOutputStream out=new DataOutputStream(raw.getOutputStream());
        out.writeUTF(identity.pin);
        out.flush();
        SSLSocket s=(SSLSocket)identity.server.getSocketFactory().createSocket(
                raw,raw.getInetAddress().getHostAddress(),raw.getPort(),true);
        s.setUseClientMode(false);
        NearbyPairTls.handshake(s);
        return s;
    }

    static String manualInvitation(String digits,String pin)throws IOException{
        String ip=RemoteTvCode.address(digits);
        if(ip==null || !pin.matches(HEX))throw new IOException("Invalid TV code");
        return PREFIX+ip+":"+pin+":"+ByteString.encodeUtf8("remote:"+digits+":"+pin).sha256().hex();
    }

    static String readOffer(SSLSocket s,String qr,String manual)throws IOException{
        DataInputStream in=new DataInputStream(s.getInputStream());
        if(in.readInt()!=PAIR)throw new IOException("Invalid pairing request");
        String auth=in.readUTF();
        if(!auth.matches(HEX))throw new IOException("Invalid pairing request");
        if(NearbyPair.matches(qr.split(":")[4],auth))return qr;
        return NearbyPair.matches(manual.split(":")[4],auth)?manual:null;
    }

    private static boolean validRequest(SSLSocket s,int kind,String expected)throws IOException{
        DataInputStream in=new DataInputStream(s.getInputStream());
        return in.readInt()==kind && NearbyPair.matches(expected,in.readUTF());
    }

    static boolean authenticated(SSLSocket s,boolean pairing,String expected)throws IOException{
        if(!validRequest(s,pairing?PAIR:SESSION,expected))return false;
        if(!pairing)ack(s,SESSION);
        return true;
    }

    interface Approval { boolean approve(String name)throws Exception; }

    interface PeerAction { void run(Peer peer)throws Exception; }
    interface Ready { boolean active()throws Exception; }

    interface Confirm { boolean matches(String check)throws Exception; }
    interface Allow { boolean approve(String name,String check)throws Exception; }

    void receive(NearbyPairTls identity,String invitation,String digits,String tv,Allow allow,PeerAction commit)throws Exception{
        SSLSocket s=accept(identity,invitation,manualInvitation(digits,identity.pin));
        approve(s,matched,tv,name->allow.approve(name,checkCode(matched)),commit);
    }

    static void approve(SSLSocket s,String invitation,String tv,Approval approval,PeerAction commit)throws Exception{
        DataInputStream in=new DataInputStream(s.getInputStream());
        String name=NearbyTargets.label(CastName.clean(in.readUTF()),"Phone or tablet");
        ack(s,PAIR);
        if(!approval.approve(name))throw new IOException("Declined");
        String token=NearbyPair.random();
        s.setSoTimeout(60000);
        send(s,PAIR,token,tv);
        if(in.readInt()!=PAIR)throw new IOException("Cancelled");
        String[] fields=invitation.split(":");
        commit.run(new Peer(fields[2],fields[3],token,name));
        ack(s,PAIR);
    }

    Peer join(String code,String phone,Ready ready,Confirm confirm)throws Exception{
        String ip=validCode(code)?code.split(":")[2]:RemoteTvCode.address(code);
        if(ip==null)throw new IOException("Invalid code");
        pending=new Socket();
        checkOpen();
        pending.connect(new InetSocketAddress(ip,PAIR_PORT),5000);
        try{
            return joinConnected(pending,code,phone,ready,confirm);
        }catch(ReceiptLost lost){
            // A single read-only session check after the receiver restarts its listener.
            // Never install the provisional link if the TV did not save it.
            // Allow for one 1 s bind retry when replacing the previous TV listener.
            Thread.sleep(1600);
            checkOpen();
            return lost.verify(peer->{
                dial(peer.ip,peer.pin,PORT);
                startSession(socket,peer);
            });
        }
    }

    static Peer joinConnected(Socket raw,String code,String phone,Ready ready,Confirm confirm)throws Exception{
        raw.setSoTimeout(7000);
        String pin=new DataInputStream(raw.getInputStream()).readUTF();
        boolean qr=validCode(code);
        if(!qr && confirm==null)throw new IOException("Check the TV first");
        String invitation=qr?code:manualInvitation(code,pin);
        if(!pin.equals(invitation.split(":")[3]))throw new IOException("Wrong TV");
        try(SSLSocket s=(SSLSocket)NearbyPairTls.client(pin).getSocketFactory().createSocket(
                raw,raw.getInetAddress().getHostAddress(),raw.getPort(),true)){
            NearbyPairTls.handshake(s);
            return request(s,invitation,phone,ready,qr?null:confirm);
        }
    }

    static final class ReceiptLost extends IOException {
        private final Peer candidate;
        ReceiptLost(Peer candidate,IOException cause){
            super("Missing TV confirmation",cause);
            this.candidate=candidate;
        }
        Peer verify(PeerAction check)throws Exception{
            check.run(candidate);
            return candidate;
        }
    }

    static final class ApprovalStopped extends IOException {
        ApprovalStopped(IOException cause){super("TV approval stopped",cause);}
    }

    static Peer request(SSLSocket s,String invitation,String phone,Ready ready,Confirm confirm)throws Exception{
        String[] fields=invitation.split(":");
        s.setSoTimeout(60000);
        send(s,PAIR,fields[4],phone);
        DataInputStream in=new DataInputStream(s.getInputStream());
        if(in.readInt()!=PAIR)throw new IOException("Invalid invitation");
        if(confirm!=null && !confirm.matches(checkCode(invitation)))throw new IOException("Declined");
        // The TV already acknowledged the invitation. Losing the approval response
        // is different from failing to reach the TV, especially for QR invitations.
        try{
            if(in.readInt()!=PAIR)throw new IOException("Declined");
        }catch(IOException stopped){
            throw new ApprovalStopped(stopped);
        }
        Peer peer=new Peer(fields[2],fields[3],in.readUTF(),in.readUTF());
        if(!ready.active())throw new IOException("Cancelled");
        s.setSoTimeout(7000);
        int receipt;
        try{
            ack(s,PAIR);
            receipt=in.readInt();
        }catch(IOException missing){
            throw new ReceiptLost(peer,missing);
        }
        if(receipt!=PAIR)throw new IOException("Not linked");
        return peer;
    }

    SSLSocket open(Context context,boolean phone,Peer peer)throws Exception{
        if(phone){
            dial(peer.ip,peer.pin,PORT);
            startSession(socket,peer);
        }else{
            NearbyPairTls identity=NearbyPairTls.load(context);
            if(!identity.pin.equals(peer.pin))throw new IOException("Pair this TV again");
            listen(identity,false);
            try(Closeable advertisement=RemoteWifiDiscovery.advertise(context,identity.pin)){
                accept(null,peer.token,null);
            }
        }
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(15000);
        return socket;
    }

    static void startSession(SSLSocket s,Peer peer)throws IOException{
        send(s,SESSION,peer.token,null);
        if(new DataInputStream(s.getInputStream()).readInt()!=SESSION)throw new IOException("Remote unavailable");
    }

    @Override public synchronized void close(){
        closed=true;
        ServerSocket listener=server;
        SSLSocket active=socket;
        Socket raw=pending;
        if(raw!=null)try{raw.close();}catch(IOException ignored){}
        if(listener!=null)try{listener.close();}catch(IOException ignored){}
        if(active!=null)try{active.close();}catch(IOException ignored){}
    }
}
