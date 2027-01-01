package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;

/** Resolves download quality limits for the active profile and network. */
final class DownloadNetwork {
    private DownloadNetwork(){}
    static int preference(Context context){
        String value=com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(context).getProfileData("mobile.v1.downloadData");
        try{return Integer.parseInt(value);}catch(NumberFormatException ignored){return 0;}
    }
    static int limit(Context context){
        int value=preference(context);
        return value!=0 && restricted(context)?value:0;
    }
    static boolean allowed(int limit,int height){
        return limit==0 || (height>0 && height<=limit);
    }
    static String name(int value){
        return value<0?"Block downloads":value==0?"Use normal quality":"Up to "+value+"p";
    }

    /** Check the app's default route, including the system's metering policy for VPNs. */
    static boolean restricted(Context context){
        ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(manager==null)return true;
        try{
            if(manager.isActiveNetworkMetered())return true;
            if(Build.VERSION.SDK_INT>=23){
                Network network=manager.getActiveNetwork();
                if(network==null)return true;
                NetworkCapabilities caps=manager.getNetworkCapabilities(network);
                return caps==null || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                        || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            }
            NetworkInfo info=manager.getActiveNetworkInfo();
            return info==null || info.getType()==ConnectivityManager.TYPE_MOBILE;
        }catch(SecurityException unavailable){
            return true;
        }
    }
}
