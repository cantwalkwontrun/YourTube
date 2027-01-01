package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** Presents release information and installation choices. */
final class UpdateOffer {
    private final Activity host;
    private final float density;
    private final boolean compact;
    private final int pad;
    private UpdateOffer(Activity activity) {
        host=activity;
        DisplayMetrics metrics=host.getResources().getDisplayMetrics();
        density=metrics.density;
        compact=metrics.widthPixels<dp(500) || metrics.heightPixels<dp(440);
        pad=dp(compact?16:26);
    }
    static Dialog show(Activity host,String current,String next,String notes,Runnable install){
        return new UpdateOffer(host).open(current,next,notes,install);
    }
    private int dp(int value){return Math.round(value*density);}
    private LinearLayout box(int orientation){
        LinearLayout layout=new LinearLayout(host);
        layout.setOrientation(orientation);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }
    private TextView label(CharSequence text,int size,int color){
        TextView view=new TextView(host);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setIncludeFontPadding(false);
        view.setLineSpacing(dp(3),1f);
        return view;
    }
    private GradientDrawable pill(int fill,boolean focused){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(30));
        if(focused)bg.setStroke(dp(2),Color.WHITE);
        return bg;
    }
    private TextView button(String title,boolean primary){
        TextView button=label(title,14,Color.WHITE);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setPadding(dp(compact?12:20),dp(8),dp(compact?12:20),dp(8));
        button.setFocusable(true);
        button.setClickable(true);
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed},pill(primary?0xff98232b:0xff515158,false));
        bg.addState(new int[]{android.R.attr.state_focused},pill(primary?0xffce3038:0xff414148,true));
        bg.addState(new int[]{},pill(primary?0xffc62d36:0xff343439,false));
        button.setBackground(bg);
        if(primary){
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.yt_install_arrow,0,0,0);
            button.setCompoundDrawablePadding(dp(7));
        }
        return button;
    }
    private static String version(String value){return value.matches("^[vV].*")?value:"v"+value;}
    private Dialog open(String current,String next,String notes,Runnable install){
        Dialog dialog=YourTubeDialog.trackedDialog(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        LinearLayout panel=box(LinearLayout.VERTICAL);
        GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff392224,0xff19191c,0xff19191c});
        background.setCornerRadius(dp(20));
        panel.setBackground(background);
        panel.setClipToOutline(true);
        ScrollView scroll=new ScrollView(host);
        scroll.setVerticalFadingEdgeEnabled(true);
        LinearLayout content=box(LinearLayout.VERTICAL);
        content.setPadding(pad,pad,pad,dp(18));
        LinearLayout header=box(LinearLayout.HORIZONTAL);
        FrameLayout badge=new FrameLayout(host);
        int side=dp(compact?48:60);
        ImageView logo=new ImageView(host);
        logo.setImageResource(R.mipmap.app_logo);
        badge.addView(logo,new FrameLayout.LayoutParams(side,side,Gravity.BOTTOM|Gravity.START));
        ImageView arrow=new ImageView(host);
        arrow.setImageResource(R.drawable.yt_update_stars);
        GradientDrawable disc=new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(0xffcb2634);
        disc.setStroke(dp(2),0xff241d20);
        arrow.setBackground(disc);
        int inset=dp(4);
        arrow.setPadding(inset,inset,inset,inset);
        int diameter=dp(compact?26:30);
        badge.addView(arrow,new FrameLayout.LayoutParams(diameter,diameter,Gravity.TOP|Gravity.END));
        header.addView(badge,side+dp(7),side+dp(4));
        LinearLayout heading=box(LinearLayout.VERTICAL);
        heading.setPadding(dp(14),0,0,0);
        TextView title=label("What’s new",compact?23:27,Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        heading.addView(title);
        String prefix=version(current)+" installed  →  ";
        SpannableString versions=new SpannableString(prefix+version(next)+" available");
        versions.setSpan(new ForegroundColorSpan(0xffff998d),prefix.length(),versions.length(),0);
        TextView line=label(versions,13,0xffdedee3);
        line.setPadding(0,dp(6),0,0);
        heading.addView(line);
        header.addView(heading,-1,-2);
        content.addView(header,-1,-2);
        TextView body=label(notes.trim().isEmpty()?"No release notes were provided for this update.":notes,15,0xfff5f5f7);
        body.setPadding(0,dp(20),0,0);
        body.setLineSpacing(dp(6),1);
        content.addView(body,-1,-2);
        scroll.addView(content,-1,-2);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        View divider=new View(host);
        divider.setBackgroundColor(0xff38383c);
        panel.addView(divider,-1,dp(1));
        LinearLayout footer=box(LinearLayout.VERTICAL);
        footer.setBackgroundColor(0xff212125);
        footer.setPadding(pad,dp(14),pad,dp(16));
        TextView hint=label("Installing restarts YourTube and stops playback. Your settings and sign-in stay on this device.",13,0xffd4d4de);
        hint.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.yt_update_info,0,0,0);
        hint.setCompoundDrawablePadding(dp(10));
        hint.setPadding(0,0,0,dp(14));
        if(host.getResources().getDisplayMetrics().heightPixels<dp(430) || host.getResources().getConfiguration().fontScale>1.3f){
            hint.setPadding(0,dp(16),0,0);
            content.addView(hint,-1,-2);
        }else footer.addView(hint,-1,-2);
        LinearLayout actions=box(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        TextView later=button("Later",false),apply=button("Install update",true);
        later.setOnClickListener(v->dialog.dismiss());
        apply.setOnClickListener(v->{dialog.dismiss();install.run();});
        actions.addView(later);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);
        lp.setMarginStart(dp(10));
        actions.addView(apply,lp);
        footer.addView(actions,-1,-2);
        panel.addView(footer,-1,-2);
        dialog.setContentView(panel);
        NearbyLink.routeVolumeKeys(dialog);
        dialog.show();
        View decor=host.getWindow().getDecorView();
        DisplayMetrics metrics=host.getResources().getDisplayMetrics();
        int width=decor.getWidth()>0?decor.getWidth():metrics.widthPixels;
        int height=decor.getHeight()>0?decor.getHeight():metrics.heightPixels;
        int w=Math.min(dp(560),width-dp(24));
        panel.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.max(1,height-dp(64)),View.MeasureSpec.AT_MOST));
        window.setLayout(w,panel.getMeasuredHeight());
        later.requestFocus();
        return dialog;
    }
}
