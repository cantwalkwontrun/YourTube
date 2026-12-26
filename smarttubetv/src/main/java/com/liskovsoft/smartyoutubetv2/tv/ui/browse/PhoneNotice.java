package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

import android.app.Activity;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.lang.ref.WeakReference;

public final class PhoneNotice {
    private static WeakReference<Activity> current=new WeakReference<>(null);
    static void foreground(Activity a){current=new WeakReference<>(a);}
    public static void show(Context context,CharSequence text){
        show(context,text,null);
    }
    static void show(Context context,CharSequence text,Runnable change){
        show(context,text,change,false);
    }
    private static WeakReference<android.app.Dialog> queueWindow=new WeakReference<>(null);
    static void queueWindow(android.app.Dialog dialog){queueWindow=new WeakReference<>(dialog);}
    static void queue(Context context,String text){show(context,text,null,true);}
    private static void show(Context context,CharSequence text,Runnable change,boolean queue){
        Activity host=context instanceof Activity?(Activity)context:current.get();
        if(host==null || host.isFinishing() || host.isDestroyed())return;
        android.app.Dialog page=queue?queueWindow.get():null;
        ViewGroup root=page!=null && page.isShowing() && page.getOwnerActivity()==host
                ?page.findViewById(android.R.id.content):host.findViewById(android.R.id.content);
        if(root==null || !root.isAttachedToWindow())return;
        int unit=Math.round(8*host.getResources().getDisplayMetrics().density);
        View old=root.findViewWithTag("phone.notice");
        if(old!=null)root.removeView(old);
        TextView toast=new TextView(host);
        toast.setTag("phone.notice");toast.setText(text);toast.setTextSize(15);toast.setTextColor(0x80ffffff);
        toast.setGravity(Gravity.CENTER);toast.setMaxWidth(host.getResources().getDisplayMetrics().widthPixels-4*unit);
        toast.setPadding(2*unit,2*unit,2*unit,2*unit);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=unit*13;
        if(queue){
            android.graphics.drawable.GradientDrawable bubble=new android.graphics.drawable.GradientDrawable();
            bubble.setColor(0xfff1f1f1);
            bubble.setCornerRadius(unit*4f);
            toast.setBackground(bubble);
            toast.setTextColor(0xff171717);
            toast.setPadding(unit*2,unit+unit/2,unit*2,unit+unit/2);
            toast.setElevation(unit/2f);
            // Keep room for text when a split-screen window is shorter than the queue controls.
            int height=root.getHeight()>0?root.getHeight():host.getResources().getDisplayMetrics().heightPixels;
            lp.bottomMargin=Math.min(unit*20,height/3);
        }
        toast.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(change!=null){
            toast.setText(host.getString(com.liskovsoft.smartyoutubetv2.tv.R.string.yt_ui_change,text));
            toast.setOnClickListener(v->{root.removeView(toast);change.run();});
        }
        root.addView(toast,lp);
        YourTubeMotion.enter(toast,Math.round(8*toast.getResources().getDisplayMetrics().density));
        toast.postDelayed(()->{
            if(toast.getParent()!=root)return;
            if(YourTubeMotion.enabled(toast))
                toast.animate().alpha(0f).setDuration(125).withEndAction(()->root.removeView(toast)).start();
            else root.removeView(toast);
        },queue?2200:change==null?3200:6000);
    }
}
