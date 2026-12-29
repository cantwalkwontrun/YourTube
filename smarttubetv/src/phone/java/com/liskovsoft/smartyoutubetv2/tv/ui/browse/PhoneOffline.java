package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.content.Context;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** A cached list keeps its own scroll anchors. Its connection notice lives outside the list. */
final class PhoneOffline {
    @SuppressWarnings("deprecation")
    static boolean disconnected(Context context) {
        ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(manager==null)return false;
        try {
            if(Build.VERSION.SDK_INT<23)return legacyDisconnected(manager);
            android.net.Network network=manager.getActiveNetwork();
            if(network==null)return true;
            NetworkCapabilities caps=manager.getNetworkCapabilities(network);
            // A VPN or a blocked Android validation probe need not prevent YouTube access.
            if(caps==null)return false;
            if(!internet(caps))return true;
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && missingUnderlay(manager);
        } catch(SecurityException unavailable) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static boolean legacyDisconnected(ConnectivityManager manager){
        android.net.NetworkInfo info=manager.getActiveNetworkInfo();
        return info==null || !info.isConnected()
                || (info.getType()==ConnectivityManager.TYPE_VPN && missingUnderlay(manager));
    }

    // Always-on VPNs can stay connected and validated with both radios off.
    @SuppressWarnings("deprecation")
    private static boolean missingUnderlay(ConnectivityManager manager){
        for(android.net.Network candidate:manager.getAllNetworks()){
            NetworkCapabilities link=manager.getNetworkCapabilities(candidate);
            if(link!=null && !link.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && internet(link))
                return false;
        }
        return true;
    }

    private static boolean internet(NetworkCapabilities caps){
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && (Build.VERSION.SDK_INT<23 || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL));
    }

    private final Context context;
    private final float density;
    private final Runnable retry;
    final LinearLayout banner;
    PhoneOffline(Context context,Runnable retry){
        this.context=context;
        this.retry=retry;
        density=context.getResources().getDisplayMetrics().density;
        banner=new LinearLayout(context);
        banner.setVisibility(View.GONE);
        banner.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(16),0,dp(6),0);
        banner.setBackgroundColor(0xff1b1c21);
        banner.addView(icon(),dp(20),dp(20));
        TextView title=text(R.string.yt_phone_offline,15,0xfff5f5f5);
        title.setGravity(Gravity.CENTER_VERTICAL);
        banner.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        banner.addView(action(R.string.yt_offline_retry,retry));
    }

    LinearLayout empty(boolean offline,Runnable downloads){
        LinearLayout body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        body.setPadding(dp(16),dp(16),dp(16),dp(16));
        body.addView(icon(),dp(52),dp(52));
        TextView title=text(offline?R.string.yt_phone_offline:R.string.yt_unreachable,21,0xffffffff);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0,dp(16),0,dp(6));
        body.addView(title);
        body.addView(text(R.string.yt_connection_help,15,0xffb6b7bd));
        LinearLayout actions=new LinearLayout(context);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(0,dp(22),0,0);
        actions.addView(pill(R.string.yt_offline_retry,retry,true),-2,-2);
        if(downloads!=null){
            LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(-2,-2);
            second.topMargin=dp(12);
            actions.addView(pill(R.string.yt_offline_downloads,downloads,false),second);
        }
        body.addView(actions);
        return body;
    }

    private TextView pill(int label,Runnable click,boolean primary){
        TextView v=text(label,16,primary?0xff101114:0xffffffff);
        v.setWidth(dp(224));
        v.setMinHeight(dp(48));
        v.setPadding(dp(16),dp(10),dp(16),dp(10));
        v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(new android.content.res.ColorStateList(
                new int[][]{{android.R.attr.state_pressed},{android.R.attr.state_focused},{}},
                new int[]{primary?0xffcccccc:0xff545559,primary?0xffbcdcff:0xff505864,primary?0xffffffff:0xff292a2e}));
        shape.setCornerRadius(dp(80));
        v.setBackground(shape);
        v.setFocusable(true);
        v.setOnClickListener(view->click.run());
        return v;
    }

    private int dp(int n){return Math.round(n*density);}
    private ImageView icon(){
        ImageView icon=new ImageView(context);
        icon.setImageResource(R.drawable.yt_wifi_off);
        return icon;
    }
    private TextView text(int label,int size,int color){
        TextView v=new TextView(context);
        v.setText(label);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(12),0,dp(12),0);
        return v;
    }
    private TextView action(int label,Runnable click){
        TextView v=text(label,15,0xff87c9ff);
        v.setMinHeight(dp(48));
        v.setFocusable(true);
        v.setOnClickListener(view->click.run());
        android.util.TypedValue attr=new android.util.TypedValue();
        if(context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,attr,true))
            v.setBackgroundResource(attr.resourceId);
        return v;
    }
}
