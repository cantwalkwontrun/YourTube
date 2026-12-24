package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class NearbyPairTest {
    private static final String PIN="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String TOKEN="abababababababababababababababababababababababababababababababab";
    private static final String CODE="yourtube-pair:1:192.168.0.2:45321:"+PIN+":"+TOKEN;

    @Test public void invitationHasPrivateAddressAndOneStableId() throws Exception {
        assertTrue(NearbyPair.validCode(CODE));
        String id=NearbyPair.peerId(CODE);
        assertNotEquals(TOKEN,id);
        for(String ip:Arrays.asList("10.0.0.3","172.16.0.1","172.31.255.8","100.64.12.4","100.127.0.1")){
            assertEquals(id,NearbyPair.peerId(CODE.replace("192.168.0.2",ip)));
        }
        assertNotEquals(id,NearbyPair.peerId(CODE.replace(TOKEN,PIN)));
    }

    @Test public void rejectHostnamesPublicLoopbackMalformedAndMetadataEndpoints(){
        for(String host:Arrays.asList("localhost","host.invalid","127.0.0.1","0.0.0.0","169.254.169.254","8.8.8.8",
                "10.0.0.256","192.168.1.016","::1","172.32.0.1","100.128.0.1","100.63.0.1","192.168.1.1/path")){
            assertFalse(host,NearbyPair.validCode(CODE.replace("192.168.0.2",host)));
        }
        assertFalse(NearbyPair.validCode(null));
        assertFalse(NearbyPair.validCode(CODE.replace("45321","443")));
        assertFalse(NearbyPair.validCode(CODE.replace(PIN,"bad")));
        assertFalse(NearbyPair.validCode(CODE.replace(TOKEN,"")));
        assertFalse(NearbyPair.validCode(CODE+":"));
        assertFalse(NearbyPair.validCode(CODE.replace("pair:1","pair:2")));
    }

    @Test public void acceptExactFrameAndRejectNegativeOversizedOrIncompleteFrames() throws Exception{
        byte[] frame={1,2,3};
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        NearbyPair.write(new DataOutputStream(raw),frame);
        assertArrayEquals(frame,NearbyPair.read(new DataInputStream(new ByteArrayInputStream(raw.toByteArray()))));
        for(int length:new int[]{-1,4*1024*1024+1,32}){
            raw.reset();
            new DataOutputStream(raw).writeInt(length);
            try{
                NearbyPair.read(new DataInputStream(new ByteArrayInputStream(raw.toByteArray())));
                fail("Invalid frame accepted");
            }catch(IOException expected){ /* rejected */ }
        }
    }
}
