package com.liskovsoft.smartyoutubetv2.tv.ui.browse;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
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
        Activity host=context instanceof Activity?(Activity)context:current.get();
        if(host==null || host.isFinishing() || host.isDestroyed())return;
        ViewGroup root=host.findViewById(android.R.id.content);
        if(root==null || !root.isAttachedToWindow())return;
        int unit=Math.round(8*host.getResources().getDisplayMetrics().density);
        View old=root.findViewWithTag("phone.notice");
        if(old!=null)root.removeView(old);
        TextView toast=new TextView(host);
        toast.setTag("phone.notice");toast.setText(text);toast.setTextSize(15);toast.setTextColor(-1);
        toast.setGravity(Gravity.CENTER);toast.setMaxWidth(host.getResources().getDisplayMetrics().widthPixels-4*unit);
        toast.setPadding(2*unit,2*unit,2*unit,2*unit);
        GradientDrawable bg=new GradientDrawable();bg.setColor(0xff242630);bg.setCornerRadius(2*unit);toast.setBackground(bg);
        GradientDrawable mark=new GradientDrawable();mark.setColor(0xffff493a);mark.setCornerRadius(unit);mark.setBounds(0,0,unit,unit*2);
        toast.setCompoundDrawables(mark,null,null,null);toast.setCompoundDrawablePadding(unit);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=unit*13;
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
        },change==null?3200:6000);
    }
}
