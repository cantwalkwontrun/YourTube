package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Dialog;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneTabs.TAB_NAMES;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneTabs.TAB_ICONS;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Shared mobile menu surface. Callers own the dialog lifecycle and action dispatch. */
final class PhoneActionSheet {
    private PhoneActionSheet(){}
    interface Choice {void accept(int index);}

    static void rowIcon(TextView row,String name,int size,int gap){
        Context host=row.getContext();
        int icon=0;
        for(int i=0;i<TAB_NAMES.length;i++){
            if(TAB_ICONS[i]!=0 && TAB_NAMES[i].equals(name)){icon=TAB_ICONS[i];break;}
        }
        if(name.equals("Remote"))icon=R.drawable.phone_remote;
        else if(name.equals(host.getString(R.string.yt_channel_about)))icon=R.drawable.yt_pref_info;
        else if(name.equals(host.getString(R.string.yt_channel_share)))icon=R.drawable.yt_action_share;
        else if(name.equals(host.getString(R.string.yt_channel_settings)))icon=R.drawable.yt_settings;
        else if(name.equals("Time watched"))icon=R.drawable.phone_watch_time;
        else if(name.equals("Keep paused"))icon=R.drawable.yt_pause;
        else if(name.equals("Cancel download"))icon=R.drawable.yt_action_close;
        else if(name.equals(host.getString(R.string.yt_offline_retry)))icon=R.drawable.yt_action_refresh;
        if(icon!=0)SettingsIcons.attachResource(row,icon,size,gap);
        else MenuIcons.attach(row,name,size,gap);
    }
    static String flag(boolean b) {return b?"  ·  On":"  ·  Off";}

    static LinearLayout items(Context context){
        LinearLayout list=new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad=PhoneUi.dp(context,PhoneUi.GUTTER);
        list.setPadding(pad,pad,pad,PhoneUi.dp(context,20));
        list.setBackground(PhoneUi.panel(context,PhoneUi.SURFACE,20));
        View grip=new View(context);
        grip.setBackground(PhoneUi.shape(context,0xff777777,3));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(PhoneUi.dp(context,44),PhoneUi.dp(context,4));
        params.gravity=Gravity.CENTER_HORIZONTAL;
        params.bottomMargin=PhoneUi.dp(context,6);
        list.addView(grip,params);
        return list;
    }

    static void present(Dialog dialog,LinearLayout items){
        NearbyLink.routeVolumeKeys(dialog);
        PhoneMenuSheet scroll=new PhoneMenuSheet(items.getContext(),dialog::dismiss);
        scroll.addView(items);
        dialog.setContentView(scroll);
        android.view.Window window=dialog.getWindow();
        window.setWindowAnimations(0);
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setLayout(-1,-2);
        dialog.show();
        YourTubeMotion.enter(items,PhoneUi.dp(items.getContext(),16));
    }

    static void show(Context host,Dialog d,String title,String[] names,int selected,int playlistCount,
                     boolean settings,boolean large,boolean contrast,Choice callback){
        LinearLayout list=items(host);
        if(title!=null){
            TextView heading=PhoneUi.label(host,title,18,-1,large,contrast);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            heading.setMinHeight(PhoneUi.dp(host,PhoneUi.TARGET));
            heading.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);
            list.addView(heading);
        }
        int iconSize=PhoneUi.dp(host,PhoneUi.ICON);
        int gutter=PhoneUi.dp(host,PhoneUi.GUTTER);
        int gap=title==null?2*gutter:gutter;
        boolean settingsIcons=settings || "Home filters".equals(title) || "Appearance".equals(title) || "SponsorBlock".equals(title)
                    || "Playlist and autoplay".equals(title) || "Import and export".equals(title)
                    || "Player controls".equals(title) || "Search".equals(title) || "Now playing".equals(title)
                    || "Comments and live chat".equals(title) || "Video menu".equals(title);
        TextView selectedItem=null;
        for(int j=0;j<names.length;j++) {
            int i=j;
            TextView item=PhoneUi.label(host,names[i],16,-1,large,contrast);
            PhoneUi.actionRow(item,()->{d.dismiss();callback.accept(i);});
            list.addView(item,-1,-2);
            item.setMaxLines(Integer.MAX_VALUE);
            item.setEllipsize(null);
            if(i<playlistCount){
                // Playlist titles are user data, even when they look like menu actions.
                SettingsIcons.attachResource(item,R.drawable.yt_pref_list,iconSize,gutter);
                continue;
            }
            if(names[i].endsWith(flag(true)) || names[i].endsWith(flag(false))){
                boolean checked=names[i].endsWith(flag(true));
                String titleOnly=names[i].substring(0,names[i].length()-flag(checked).length());
                item.setContentDescription(titleOnly);
                item.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                    @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo node){
                        super.onInitializeAccessibilityNodeInfo(view,node);
                        node.setClassName(android.widget.Switch.class.getName());
                        node.setCheckable(true);
                        node.setChecked(checked);
                    }
                });
            }
            String key=names[i];
            if(title==null){
                if(key.endsWith("  ›"))key="Choose submenu";
                if(key.equals("Play next"))item.setText(R.string.phone_play_next_queue);
                if(key.equals("Download"))item.setText(R.string.phone_download_video);
                if(key.equals("Clear upcoming videos"))key="Remove from queue";
                if(key.equals("Block channel") || key.equals("Not interested") || key.equals("Don't recommend channel"))key="Ignore";
            }
            rowIcon(item,key,iconSize,gap);
            if(settingsIcons && item.getCompoundDrawablesRelative()[0]==null)
                SettingsIcons.attach(item,names[i],iconSize,gutter);
            item.setFocusable(item.isEnabled());
            if(i==selected){
                selectedItem=item;
                item.setSelected(true);
                android.graphics.drawable.Drawable tickIcon=androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_choice_tick);
                tickIcon.setBounds(0,0,iconSize,iconSize);
                item.setCompoundDrawablesRelative(item.getCompoundDrawablesRelative()[0],null,tickIcon,null);
            }
        }
        present(d,list);
        if(selectedItem!=null && !selectedItem.isInTouchMode())selectedItem.requestFocus();
    }
}
