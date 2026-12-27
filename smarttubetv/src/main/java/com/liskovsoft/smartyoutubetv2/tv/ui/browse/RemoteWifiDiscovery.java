package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import java.io.Closeable;
import java.net.InetAddress;

/** DNS-SD supplies only an address hint. RemoteWifi still authenticates the saved TV. */
@SuppressWarnings("deprecation")
final class RemoteWifiDiscovery implements NsdManager.DiscoveryListener, Closeable {
    private static final String TYPE="_yourtube._tcp";
    private final NsdManager manager;
    private final String name,previous;
    private boolean resolving,closed;
    private volatile String address;
    // Android requires a distinct listener object for each concurrent NSD operation.
    private final NsdManager.ResolveListener resolver=new NsdManager.ResolveListener(){
        @Override public void onServiceResolved(NsdServiceInfo info){resolved(info);}
        @Override public void onResolveFailed(NsdServiceInfo info,int error){resolved(null);}
    };

    static String name(String pin){
        // A short public certificate identifier, never the link token or the viewer's name.
        return "YourTube-"+pin.substring(0,16);
    }

    static Closeable advertise(Context context,String pin){
        try{
            NsdManager nsd=(NsdManager)context.getSystemService(Context.NSD_SERVICE);
            if(nsd==null)return null;
            NsdServiceInfo service=new NsdServiceInfo();
            service.setServiceName(name(pin));
            service.setServiceType(TYPE);
            service.setPort(RemoteWifi.PORT);
            NsdManager.RegistrationListener listener=new NsdManager.RegistrationListener(){
                @Override public void onServiceRegistered(NsdServiceInfo info){}
                @Override public void onServiceUnregistered(NsdServiceInfo info){}
                @Override public void onRegistrationFailed(NsdServiceInfo info,int error){}
                @Override public void onUnregistrationFailed(NsdServiceInfo info,int error){}
            };
            nsd.registerService(service,NsdManager.PROTOCOL_DNS_SD,listener);
            return ()->{try{nsd.unregisterService(listener);}catch(RuntimeException ignored){}};
        }catch(RuntimeException unavailable){
            return null; // Direct connections must work even when DNS-SD is disabled.
        }
    }

    private RemoteWifiDiscovery(NsdManager manager,RemoteWifi.Peer peer){
        this.manager=manager;
        name=name(peer.pin);
        previous=peer.ip;
    }

    static RemoteWifiDiscovery start(Context context,RemoteWifi.Peer peer){
        try{
            NsdManager manager=(NsdManager)context.getSystemService(Context.NSD_SERVICE);
            if(manager==null)return null;
            RemoteWifiDiscovery search=new RemoteWifiDiscovery(manager,peer);
            manager.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,search);
            return search;
        }catch(RuntimeException unavailable){return null;}
    }

    @Override public synchronized void onServiceFound(NsdServiceInfo info){
        if(closed || resolving || address!=null || !name.equals(info.getServiceName()))return;
        resolving=true;
        try{manager.resolveService(info,resolver);}
        catch(RuntimeException unavailable){resolving=false;}
    }

    static String candidate(String name,String previous,NsdServiceInfo info){
        if(!name.equals(info.getServiceName()) || info.getPort()!=RemoteWifi.PORT)return null;
        if(Build.VERSION.SDK_INT>=34){
            for(InetAddress host:info.getHostAddresses()){
                String ip=host.getHostAddress();
                if(!previous.equals(ip) && NearbyPair.local(ip))return ip;
            }
            return null;
        }
        InetAddress host=info.getHost();
        String ip=host==null?null:host.getHostAddress();
        return !previous.equals(ip) && NearbyPair.local(ip)?ip:null;
    }

    private synchronized void resolved(NsdServiceInfo info){
        resolving=false;
        if(!closed && info!=null)address=candidate(name,previous,info);
    }
    @Override public void onDiscoveryStarted(String type){}
    @Override public void onDiscoveryStopped(String type){}
    @Override public void onServiceLost(NsdServiceInfo info){}
    @Override public void onStartDiscoveryFailed(String type,int error){}
    @Override public void onStopDiscoveryFailed(String type,int error){}
    String address(){return address;}

    @Override public synchronized void close(){
        closed=true;
        try{manager.stopServiceDiscovery(this);}catch(RuntimeException ignored){}
        if(resolving && Build.VERSION.SDK_INT>=34){
            try{manager.stopServiceResolution(resolver);}catch(RuntimeException ignored){}
        }
    }
}
