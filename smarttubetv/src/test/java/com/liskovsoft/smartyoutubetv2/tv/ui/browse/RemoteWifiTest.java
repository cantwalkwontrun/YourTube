package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.Date;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLSocket;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.x509.X509V3CertificateGenerator;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real pinned TLS over ephemeral loopback sockets. No Android radios, keystore or network required. */
public class RemoteWifiTest {
    private static NearbyPairTls tv;
    private static final String IP="192.168.0.42";

    @BeforeClass @SuppressWarnings("deprecation")
    public static void ephemeralIdentity()throws Exception{
        KeyPairGenerator keys=KeyPairGenerator.getInstance("EC");
        keys.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair key=keys.generateKeyPair();
        X509V3CertificateGenerator cert=new X509V3CertificateGenerator();
        X500Principal name=new X500Principal("CN=YourTube test");
        cert.setIssuerDN(name);
        cert.setSubjectDN(name);
        cert.setSerialNumber(BigInteger.ONE);
        cert.setNotBefore(new Date(System.currentTimeMillis()-60000));
        cert.setNotAfter(new Date(System.currentTimeMillis()+3600000));
        cert.setSignatureAlgorithm("SHA256withECDSA");
        cert.setPublicKey(key.getPublic());
        X509Certificate identity=cert.generate(key.getPrivate());
        tv=new NearbyPairTls(key.getPrivate(),identity);
    }

    @Test public void remoteAndBackupInvitationsAreNotInterchangeable()throws Exception{
        String invitation=RemoteWifi.invite(IP,tv.pin);
        assertTrue(RemoteWifi.validCode(invitation));
        assertFalse(NearbyPair.validCode(invitation));
        assertFalse(RemoteWifi.validCode("yourtube-pair:1:"+IP+":45321:"+tv.pin+":"+NearbyPair.random()));
        assertFalse(RemoteWifi.validCode(invitation.replace(IP,"example.org")));
        assertFalse(RemoteWifi.validCode(invitation.replace(IP,"127.0.0.1")));
        assertFalse(RemoteWifi.validCode(invitation.replace(IP,"8.8.8.8")));
        assertFalse(RemoteWifi.validCode(invitation+":"));
        assertFalse(RemoteWifi.validCode(null));
        assertNotEquals(invitation,RemoteWifi.invite(IP,tv.pin));
        assertTrue(RemoteWifi.checkCode(invitation).matches("[0-9]{6}"));
    }

    interface Side { void run(SSLSocket socket)throws Exception; }

    private void exchange(Side receiver,Side sender)throws Exception{
        try(ServerSocket server=tv.server.getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress())){
            server.setSoTimeout(6000);
            FutureTask<Void> task=new FutureTask<>(()->{
                try(SSLSocket s=(SSLSocket)server.accept()){
                    NearbyPairTls.handshake(s);
                    receiver.run(s);
                }
                return null;
            });
            new Thread(task,"Test TV").start();
            try(SSLSocket s=(SSLSocket)NearbyPairTls.client(tv.pin).getSocketFactory()
                    .createSocket(server.getInetAddress(),server.getLocalPort())){
                NearbyPairTls.handshake(s);
                sender.run(s);
            }finally{task.get(8,TimeUnit.SECONDS);}
        }
    }

    @Test public void approvalThenReconnectKeepsTheSameQueueReceipt()throws Exception{
        String invitation=RemoteWifi.invite(IP,tv.pin);
        String secret=invitation.split(":")[4];
        RemoteWifi.Peer[] peers=new RemoteWifi.Peer[2];
        exchange(s->{
            assertTrue(RemoteWifi.authenticated(s,true,secret));
            RemoteWifi.approve(s,invitation,"Family TV",name->"Phone".equals(name),p->peers[0]=p);
        },s->peers[1]=RemoteWifi.request(s,invitation,"Phone",()->true,null));
        assertEquals("Family TV",peers[1].name);
        assertEquals("Phone",peers[0].name);
        assertEquals(peers[0].id(),peers[1].id());
        assertNotEquals(secret,peers[1].token);
        NearbyQueue receipts=new NearbyQueue();
        for(int attempt=0;attempt<2;attempt++){
            boolean reconnect=attempt==1;
            exchange(s->{
                assertTrue(RemoteWifi.authenticated(s,false,peers[0].token));
                DataInputStream in=new DataInputStream(s.getInputStream());
                DataOutputStream out=new DataOutputStream(s.getOutputStream());
                assertFalse(NearbyQueue.read(in).has("cmd"));
                NearbyQueue.send(out,new JSONObject().put("available",true));
                JSONObject cmd=NearbyQueue.read(in).getJSONObject("cmd");
                assertEquals("add",cmd.getString("action"));
                JSONObject reply=new JSONObject();
                assertEquals(reconnect,receipts.alreadyApplied(cmd.getString("op"),reply));
                if(!reconnect){receipts.remember(cmd.getString("op"),reply);return;}
                NearbyQueue.send(out,reply.put("queue",new JSONArray().put(new JSONObject().put("title","Video"))));
                assertEquals("volume",NearbyQueue.read(in).getString("action"));
                NearbyQueue.send(out,new JSONObject().put("ack","volume1"));
            },s->{
                RemoteWifi.startSession(s,peers[1]);
                DataInputStream in=new DataInputStream(s.getInputStream());
                DataOutputStream out=new DataOutputStream(s.getOutputStream());
                NearbyQueue.write(out,new JSONObject().put("protocol",2));
                out.flush();
                assertTrue(NearbyQueue.receive(in).getBoolean("available"));
                NearbyQueue.write(out,new JSONObject().put("cmd",new JSONObject().put("action","add").put("op","123")));
                out.flush();
                if(!reconnect){
                    try{NearbyQueue.receive(in);fail("The first reply was lost");}catch(IOException expected){}
                    return;
                }
                JSONObject reply=NearbyQueue.receive(in);
                assertEquals("123",reply.getString("ack"));
                assertEquals(1,reply.getJSONArray("queue").length());
                NearbyQueue.write(out,new JSONObject().put("action","volume"));
                out.flush();
                assertEquals("volume1",NearbyQueue.receive(in).getString("ack"));
            });
        }
    }

    @Test public void declinedApprovalDoesNotIssueCredentials()throws Exception{
        String code=RemoteWifi.invite(IP,tv.pin);
        exchange(s->{
            assertTrue(RemoteWifi.authenticated(s,true,code.split(":")[4]));
            try{RemoteWifi.approve(s,code,"TV",name->false,p->fail("Declined"));fail("Declined");}
            catch(IOException expected){assertEquals("Declined",expected.getMessage());}
        },s->{
            try{RemoteWifi.request(s,code,"Phone",()->true,null);fail("No link expected");}catch(RemoteWifi.ApprovalStopped expected){}
        });
    }

    @Test public void anOldOrForgottenLinkCannotStartAControlSession()throws Exception{
        RemoteWifi.Peer old=new RemoteWifi.Peer(IP,tv.pin,NearbyPair.random(),"TV");
        exchange(s->assertFalse(RemoteWifi.authenticated(s,false,NearbyPair.random())),s->{
            try{RemoteWifi.startSession(s,old);fail("Session must not start");}catch(IOException expected){}
        });
    }

    @Test public void cancellingAfterApprovalDoesNotReplaceTheTvLink()throws Exception{
        String code=RemoteWifi.invite(IP,tv.pin);
        exchange(s->{
            assertTrue(RemoteWifi.authenticated(s,true,code.split(":")[4]));
            try{RemoteWifi.approve(s,code,"TV",name->true,p->fail("Cancelled before saving"));fail("Missing phone ack");}
            catch(IOException expected){}
        },s->{
            try{RemoteWifi.request(s,code,"Phone",()->false,null);fail("Cancelled");}
            catch(IOException expected){assertEquals("Cancelled",expected.getMessage());}
        });
    }

    @Test public void numbersKeepLeadingZerosAndRouteAcrossPrivateSubnets()throws Exception{
        for(String address:new String[]{"192.168.0.1","192.168.255.254","10.2.3.4","172.16.0.7","100.65.0.8"}){
            String digits=RemoteTvCode.create(address);
            assertEquals(address,RemoteTvCode.address(digits));
            assertEquals(digits,RemoteTvCode.display(digits).replace(" ",""));
        }
        assertEquals("192.168.0.1",RemoteTvCode.address("00001000000"));
        for(String invalid:new String[]{"",null,"123456789012","00000001000000","99999999999","00001abcdef"})
            assertNull(RemoteTvCode.address(invalid));
    }

    @Test public void typedCodeAndQrUseTheSameApprovedTvIdentity()throws Exception{
        String digits=RemoteTvCode.create(IP);
        String qr=RemoteWifi.invite(IP,tv.pin);
        String manual=RemoteWifi.manualInvitation(digits,tv.pin);
        for(boolean type:new boolean[]{true,false}){
            try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
                server.setSoTimeout(6000);
                RemoteWifi.Peer[] linked=new RemoteWifi.Peer[2];
                FutureTask<Void> receiver=new FutureTask<>(()->{
                    try(java.net.Socket raw=server.accept(); SSLSocket s=RemoteWifi.offerTls(raw,tv)){
                        String selected=RemoteWifi.readOffer(s,qr,manual);
                        assertEquals(type?manual:qr,selected);
                        RemoteWifi.approve(s,selected,"TV",name->true,p->linked[0]=p);
                    }
                    return null;
                });
                new Thread(receiver,"Test TV pairing").start();
                try(java.net.Socket raw=new java.net.Socket(server.getInetAddress(),server.getLocalPort())){
                    linked[1]=RemoteWifi.joinConnected(raw,type?digits:qr,"Phone",()->true,check->{
                        assertTrue(type);
                        assertEquals(RemoteWifi.checkCode(manual),check);
                        return true;
                    });
                }finally{receiver.get(8,TimeUnit.SECONDS);}
                assertEquals(linked[0].id(),linked[1].id());
                assertEquals(tv.pin,linked[1].pin);
                assertEquals(IP,linked[1].ip);
            }
        }
    }

    @Test public void approvedPhoneCanLinkWhileAnotherClientIsStillConnecting()throws Exception{
        // Loopback only. Supply the private address normally seen by the listener.
        InetAddress local=InetAddress.getLoopbackAddress(), peer=InetAddress.getByName(IP);
        try(ServerSocket listener=new ServerSocket(0,4,local){
            @Override public java.net.Socket accept()throws IOException{
                java.net.Socket raw=new java.net.Socket(){
                    @Override public InetAddress getInetAddress(){return peer;}
                };
                implAccept(raw);
                return raw;
            }
        }; RemoteWifi receiver=new RemoteWifi()){
            java.lang.reflect.Field server=RemoteWifi.class.getDeclaredField("server");
            server.setAccessible(true);
            server.set(receiver,listener);
            String qr=RemoteWifi.invite(IP,tv.pin);
            int port=listener.getLocalPort();
            FutureTask<String> pairing=new FutureTask<>(()->{
                String[] linked={null};
                receiver.receive(tv,qr,RemoteTvCode.create(IP),"TV",(name,check)->true,p->linked[0]=p.id());
                return linked[0];
            });
            new Thread(pairing,"Test pairing").start();
            try(java.net.Socket first=new java.net.Socket(local,port)){
                first.setSoTimeout(4000);
                assertEquals(tv.pin,new DataInputStream(first.getInputStream()).readUTF());
                try(java.net.Socket phone=new java.net.Socket(local,port)){
                    RemoteWifi.Peer saved=RemoteWifi.joinConnected(phone,qr,"Phone",()->true,null);
                    assertEquals(saved.id(),pairing.get(4,TimeUnit.SECONDS));
                }
            }
        }
    }

    @Test public void wrongNumericCodeCannotReachApproval()throws Exception{
        String valid="00001012345";
        String wrong="00001012346";
        String qr=RemoteWifi.invite("192.168.0.1",tv.pin);
        exchange(s->assertNull(RemoteWifi.readOffer(s,qr,RemoteWifi.manualInvitation(valid,tv.pin))),s->{
            try{RemoteWifi.request(s,RemoteWifi.manualInvitation(wrong,tv.pin),"Phone",()->true,null);fail("Invalid");}
            catch(IOException expected){}
        });
    }

    @Test public void missingReceiptRequiresAnAuthenticatedTvSession()throws Exception{
        String code=RemoteWifi.invite(IP,tv.pin);
        RemoteWifi.Peer[] saved=new RemoteWifi.Peer[1];
        RemoteWifi.ReceiptLost[] lost=new RemoteWifi.ReceiptLost[1];
        exchange(s->{
            assertTrue(RemoteWifi.authenticated(s,true,code.split(":")[4]));
            try{
                RemoteWifi.approve(s,code,"TV",name->true,p->{saved[0]=p;s.close();});
                fail("Final reply should be lost");
            }catch(IOException expected){assertNotNull(saved[0]);}
        },s->{
            try{RemoteWifi.request(s,code,"Phone",()->true,null);fail("Unconfirmed link");}
            catch(RemoteWifi.ReceiptLost e){lost[0]=e;}
        });
        try{
            lost[0].verify(p->exchange(s->assertFalse(RemoteWifi.authenticated(s,false,NearbyPair.random())),
                    s->RemoteWifi.startSession(s,p)));
            fail("An unchanged TV link must not confirm the candidate");
        }catch(IOException expected){}
        RemoteWifi.Peer verified=lost[0].verify(p->exchange(s->{
            assertTrue(RemoteWifi.authenticated(s,false,saved[0].token));
            assertEquals(-1,s.getInputStream().read());
        },s->RemoteWifi.startSession(s,p)));
        assertEquals(saved[0].id(),verified.id());
        assertEquals("TV",verified.name);
    }

    @Test public void typedDigitsAcceptLocalizedKeyboardsButRejectMalformedPastes(){
        assertEquals("00001012345",RemoteTvCode.normalize("٠٠٠٠١ ۰۱۲-３４５"));
        assertEquals("00001012345",RemoteTvCode.normalize("00001 012 345"));
        assertNull(RemoteTvCode.address(RemoteTvCode.normalize("00001x012345")));
        assertNull(RemoteTvCode.address(RemoteTvCode.normalize("000010123456789")));
    }
}
