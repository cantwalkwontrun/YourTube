package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

import com.liskovsoft.smartyoutubetv2.tv.R;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.widget.*;
import java.lang.ref.WeakReference;

public final class PhoneNotice {
    private static WeakReference<Activity> current=new WeakReference<>(null);
    static void foreground(Activity a){current=new WeakReference<>(a);}
    static void background(Activity a){if(current.get()==a)current.clear();}
    public static void show(Context context,CharSequence text){
        show(context,text,null);
    }
    static void show(Context context,CharSequence text,Runnable change){
        show(context,text,change,false);
    }
    private static WeakReference<android.app.Dialog> queueWindow=new WeakReference<>(null);
    static void queueWindow(android.app.Dialog dialog){queueWindow=new WeakReference<>(dialog);}
    static boolean queue(Context context,String text){return show(context,text,null,true);}
    static void removed(Context context,Runnable undo){show(context,"Removed from queue",undo,true);}
    private static int style(Activity host,View surface,int unit){
        boolean dark=(host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                ==Configuration.UI_MODE_NIGHT_YES;
        GradientDrawable bubble=new GradientDrawable();
        bubble.setColor(dark?0xff323236:0xfff1f1f1);
        bubble.setCornerRadius(unit*4f);
        surface.setBackground(bubble);
        return dark?0xfffafafa:0xff171717;
    }

    // Connection progress lives inside the current screen. No window transition or focus change.
    static Runnable connecting(Activity host,String name,Runnable options,Runnable cancel){
        ViewGroup root=host.findViewById(android.R.id.content);
        int unit=Math.round(8*host.getResources().getDisplayMetrics().density);
        LinearLayout row=new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setElevation(unit/2f);
        int color=style(host,row,unit);
        row.setPadding(unit*2,0,unit,0);
        TextView status=new TextView(host);
        status.setText(host.getString(R.string.yt_cast_connecting,name));
        status.setTextColor(color);
        status.setTextSize(14);
        status.setMaxLines(2);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        row.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        for(boolean stop:new boolean[]{false,true}){
            TextView button=new TextView(host);
            button.setText(stop?android.R.string.cancel:R.string.yt_cast_options);
            button.setTextColor(color);
            button.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            button.setGravity(Gravity.CENTER);
            button.setPadding(unit,0,unit,0);
            button.setMinHeight(unit*6);
            button.setMinWidth(unit*6);
            button.setOnClickListener(v->{if(stop)cancel.run();else options.run();});
            row.addView(button,-2,-2);
        }
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        lp.setMargins(unit*2,0,unit*2,Math.min(unit*12,root.getHeight()/3));
        root.addView(row,lp);
        return ()->root.removeView(row);
    }

    private static boolean show(Context context,CharSequence text,Runnable change,boolean queue){
        Activity host=context instanceof Activity?(Activity)context:current.get();
        android.app.Dialog page=queueWindow.get();
        return show(host,text,change,queue,page!=null && page.getOwnerActivity()==host?page:null);
    }

    static boolean show(Activity host,CharSequence text,Runnable change,boolean queue,android.app.Dialog page){
        if(host==null || host.isFinishing() || host.isDestroyed())return false;
        ViewGroup root=page!=null && page.isShowing()
                ?page.findViewById(android.R.id.content):host.findViewById(android.R.id.content);
        if(root==null || !root.isAttachedToWindow())return false;
        int unit=Math.round(8*host.getResources().getDisplayMetrics().density);
        ViewGroup activityRoot=host.findViewById(android.R.id.content);
        if(root!=activityRoot && activityRoot!=null){
            View previous=activityRoot.findViewWithTag("phone.notice");
            if(previous!=null)activityRoot.removeView(previous);
        }
        View old=root.findViewWithTag("phone.notice");
        if(old!=null)root.removeView(old);
        TextView toast=new TextView(host);
        toast.setTag("phone.notice");toast.setText(text);toast.setTextSize(15);
        toast.setGravity(Gravity.CENTER);toast.setMaxWidth(host.getResources().getDisplayMetrics().widthPixels-4*unit);
        toast.setTextColor(style(host,toast,unit));
        toast.setPadding(unit*2,unit+unit/2,unit*2,unit+unit/2);
        if(change!=null)toast.setMinHeight(unit*6);
        toast.setElevation(unit/2f);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        // Keep room for text in short split-screen and cast windows.
        int height=root.getHeight()>0?root.getHeight():host.getResources().getDisplayMetrics().heightPixels;
        lp.bottomMargin=Math.min(unit*(queue?20:13),height/3);
        toast.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(change!=null){
            toast.setText(host.getString(queue?R.string.yt_ui_queue_undo:R.string.yt_ui_change,text));
            toast.setOnClickListener(v->{
                if(v.getParent()!=root)return;
                root.removeView(toast);
                change.run();
            });
        }
        root.addView(toast,lp);
        YourTubeMotion.enter(toast,Math.round(8*toast.getResources().getDisplayMetrics().density));
        int timeout=change!=null?6000:queue?2200:3200;
        if(android.os.Build.VERSION.SDK_INT>=29){
            AccessibilityManager manager=host.getSystemService(AccessibilityManager.class);
            int flags=AccessibilityManager.FLAG_CONTENT_TEXT;
            if(change!=null)flags|=AccessibilityManager.FLAG_CONTENT_CONTROLS;
            if(manager!=null)timeout=manager.getRecommendedTimeoutMillis(timeout,flags);
        }
        toast.postDelayed(()->{
            if(toast.getParent()!=root)return;
            if(YourTubeMotion.enabled(toast))
                toast.animate().alpha(0f).setDuration(125).withEndAction(()->root.removeView(toast)).start();
            else root.removeView(toast);
        },timeout);
        return true;
    }
}
