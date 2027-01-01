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

/** Places transient messages around visible player controls. */
public final class PhoneNotice {
    static final Object DOCKED_PLAYER=new Object(), FLOATING_PLAYER=new Object();

    // Use the visible controls, not the full-window container of the draggable player.
    private static int abovePlayer(ViewGroup root,Object tag,int gap,int minimumHeight,int fallback){
        View player=root.findViewWithTag(tag);
        if(player==null || !player.isShown() || player.getHeight()==0)return fallback;
        float top=0;
        for(View child=player;child!=root;){
            View parent=(View)child.getParent();
            top+=child.getY()-parent.getScrollY();
            child=parent;
        }
        int space=(int)top-gap;
        if(space<root.getPaddingTop()+minimumHeight)return fallback;
        return Math.max(fallback,root.getHeight()-root.getPaddingBottom()-space);
    }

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
            if(previous!=null && (queue || !previous.isClickable()))activityRoot.removeView(previous);
        }
        // Keep Undo available if a download or playlist request finishes during its timeout.
        View old=root.findViewWithTag("phone.notice");
        boolean stack=!queue && old!=null && old.isClickable();
        View secondary=root.findViewWithTag("phone.notice.secondary");
        if(secondary!=null)root.removeView(secondary);
        if(!stack && old!=null)root.removeView(old);
        TextView toast=new TextView(host);
        toast.setTag(stack?"phone.notice.secondary":"phone.notice");toast.setText(text);toast.setTextSize(15);
        toast.setGravity(Gravity.CENTER);toast.setMaxWidth(host.getResources().getDisplayMetrics().widthPixels-4*unit);
        toast.setTextColor(style(host,toast,unit));
        // Keep font padding for tall scripts. Two stacked notices share the same short pane.
        int height=root.getHeight()>0?root.getHeight():host.getResources().getDisplayMetrics().heightPixels;
        int vertical=height<unit*20?unit:unit+unit/2;
        toast.setPadding(unit*2,vertical,unit*2,vertical);
        int line=toast.getLineHeight()+toast.getPaddingTop()+toast.getPaddingBottom();
        toast.setMinHeight(change!=null?Math.max(line,unit*6):line);
        toast.setElevation(unit*2f);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin=Math.min(unit*(queue?20:13),height/3);
        if(change!=null)toast.setText(host.getString(queue?R.string.yt_ui_queue_undo:R.string.yt_ui_change,text));
        if(change!=null)toast.setText(host.getString(queue?R.string.yt_ui_queue_undo:R.string.yt_ui_change,text));
        int width=View.MeasureSpec.makeMeasureSpec(Math.max(0,root.getWidth()-root.getPaddingLeft()-root.getPaddingRight()),View.MeasureSpec.AT_MOST);
        int natural=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED);
        if(stack || root==activityRoot && root.getWidth()>0)toast.measure(width,natural);
        if(root==activityRoot && root.getWidth()>0){
            int clearance=toast.getMeasuredHeight();
            lp.bottomMargin=abovePlayer(root,DOCKED_PLAYER,unit*2,clearance,lp.bottomMargin);
            lp.bottomMargin=abovePlayer(root,FLOATING_PLAYER,unit*2,clearance,lp.bottomMargin);
        }
        if(stack){
            FrameLayout.LayoutParams action=(FrameLayout.LayoutParams)old.getLayoutParams();
            int available=Math.max(0,height-root.getPaddingTop()-root.getPaddingBottom());
            old.measure(width,natural);
            int offset=old.getMeasuredHeight()+unit;
            lp.bottomMargin=Math.max(lp.bottomMargin,action.bottomMargin+offset);
            if(lp.bottomMargin+toast.getMeasuredHeight()+unit>available){
                // Split the short pane between its edges so margins don't constrain either label.
                action.bottomMargin=0;
                old.setLayoutParams(action);
                lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;
                lp.bottomMargin=0;
            }
        }
        toast.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(change!=null){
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
