package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneSettingIndexTest {
    @Test public void narrowsWithTyping(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        String section="Touch controls and miniplayer";
        index.add(section,"Double tap");
        index.add("Home filters","Watched percentage");
        for(String q:new String[]{"p","pi","pic","picture in","picture-in-picture","PiP","previous","pause return"})
            assertTrue(q,index.matches(section,q));
        assertFalse(index.matches("Home filters","pic"));
        assertTrue(index.complete("pic").contains("Picture-in-picture on Home"));
        assertTrue(index.complete("").isEmpty());
        assertTrue(index.matches(section,index.complete("pic").get(0)));
    }

    @Test public void remoteSetupIsDiscoverableByTask(){
        PhoneSettingIndex index=new PhoneSettingIndex();
        index.add("Nearby link","Control volume");
        for(String query:new String[]{"tv remote","pair tv","link device","watch on tv","Bluetooth","casting","Wi-Fi","wifi","local network","tv code","scan QR code"})
            assertTrue(query,index.matches("Nearby link",query));
    }
}
