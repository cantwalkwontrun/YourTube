package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.content.SharedPreferences;
import android.net.nsd.NsdServiceInfo;
import java.io.IOException;
import java.net.InetAddress;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
@SuppressWarnings("deprecation")
public class RemoteWifiDiscoveryTest {
    private static final String OLD="192.168.50.11", NEW="192.168.50.14";

    @Test public void discoveryOnlySuggestsChangedLocalAddressOfExpectedService()throws Exception{
        String name=RemoteWifiDiscovery.name(NearbyPair.random());
        NsdServiceInfo info=new NsdServiceInfo();
        info.setServiceName(name);
        info.setPort(RemoteWifi.PORT);
        assertNull(RemoteWifiDiscovery.candidate(name,OLD,info));
        for(String ip:new String[]{OLD,"127.0.0.1","8.8.8.8","::1"}){
            info.setHost(InetAddress.getByName(ip));
            assertNull(RemoteWifiDiscovery.candidate(name,OLD,info));
        }
        info.setHost(InetAddress.getByName(NEW));
        assertEquals(NEW,RemoteWifiDiscovery.candidate(name,OLD,info));
        assertNull(RemoteWifiDiscovery.candidate("other",OLD,info));
        info.setPort(RemoteWifi.PORT+1);
        assertNull(RemoteWifiDiscovery.candidate(name,OLD,info));
    }

    @Test public void failedDiskWriteDoesNotReplaceAnExistingLink()throws Exception{
        SharedPreferences prefs=NearbyLink.wifiPrefs(RuntimeEnvironment.getApplication());
        RemoteWifi.Peer old=new RemoteWifi.Peer(OLD,NearbyPair.random(),NearbyPair.random(),"Original");
        RemoteWifi.Peer next=new RemoteWifi.Peer(NEW,NearbyPair.random(),NearbyPair.random(),"Replacement");
        old.save(prefs,"scope","viewer");
        prefs.edit().putBoolean("sync",true).putString("base","existing").apply();
        java.util.Map<String,?> before=prefs.getAll();
        SharedPreferences.Editor delegate=prefs.edit();
        // Simulate Android publishing the memory edit but failing to write its file.
        SharedPreferences.Editor editor=(SharedPreferences.Editor)java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(),new Class[]{SharedPreferences.Editor.class},(proxy,method,args)->{
                    if(method.getName().equals("commit")){delegate.apply();return false;}
                    method.invoke(delegate,args);
                    return proxy;
                });
        SharedPreferences failing=(SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(),new Class[]{SharedPreferences.class},(proxy,method,args)->
                        method.getName().equals("edit")?editor:method.invoke(prefs,args));
        try{
            next.save(failing,"scope","viewer");
            fail("A failed commit must stop the handshake");
        }catch(java.io.IOException expected){
            next.restoreIfCurrent(prefs,before);
        }
        assertEquals(before,prefs.getAll());
        prefs.edit().clear().apply();
        next.restoreIfCurrent(prefs,before);
        assertFalse(prefs.contains("peer"));
    }

    @Test public void hintIsTemporaryAndVerifiedMovePreservesLinkAndSyncState()throws Exception{
        SharedPreferences prefs=NearbyLink.wifiPrefs(RuntimeEnvironment.getApplication());
        RemoteWifi.Peer old=new RemoteWifi.Peer(OLD,NearbyPair.random(),NearbyPair.random(),"Family TV");
        old.save(prefs,"scope","viewer");
        prefs.edit().putBoolean("sync",true).putString("base","existing").apply();
        assertSame(old,old.at(null));
        RemoteWifi.Peer moved=old.at(NEW);
        assertEquals(old.pin,moved.pin);
        assertEquals(old.token,moved.token);
        assertEquals(OLD,RemoteWifi.Peer.load(prefs).ip);
        moved.rememberAddress(prefs);
        assertEquals(NEW,RemoteWifi.Peer.load(prefs).ip);
        assertEquals(old.id(),RemoteWifi.Peer.load(prefs).id());
        assertTrue(prefs.getBoolean("sync",false));
        assertEquals("existing",prefs.getString("base",null));
        assertEquals("scope",prefs.getString("scope",null));
        assertEquals("viewer",prefs.getString("viewer",null));
        RemoteWifi.Peer other=new RemoteWifi.Peer(OLD,old.pin,NearbyPair.random(),"Different link");
        other.save(prefs,"other","other");
        try{moved.rememberAddress(prefs);fail("Late discovery overwrote a new link");}
        catch(IOException expected){assertEquals(OLD,RemoteWifi.Peer.load(prefs).ip);}
    }
}
