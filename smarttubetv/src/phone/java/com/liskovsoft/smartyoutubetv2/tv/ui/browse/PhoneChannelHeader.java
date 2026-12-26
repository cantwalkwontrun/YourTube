package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;

/** A pinned channel introduction. Only Data survives in the navigation stack. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneChannelHeader extends LinearLayout {
    static final class Data {
        String id,name,avatar,subscribers,videoId;
        boolean fromSubscriptions;
        boolean verified;
        ItemMetadata profile;

        Data(String id,String name,String avatar,boolean verified) {
            this.id=id;
            this.name=name;
            this.avatar=avatar;
            this.verified=verified;
        }
    }

    private final Activity host;
    private final TextView initial,name,stats,description;
    private final ImageView avatar,banner;
    private final TextView follow;
    private final LinearLayout identity,actions;
    private final FrameLayout circle;
    private boolean compact,subscribed;
    private String bannerUrl;
    private String loadedUrl;

    PhoneChannelHeader(Activity host,boolean large,boolean contrast) {
        super(host);
        this.host=host;
        setOrientation(VERTICAL);
        setPadding(dp(16),dp(6),dp(16),dp(8));
        banner=new ImageView(host);
        banner.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(0xff202020);
        shape.setCornerRadius(dp(12));
        banner.setBackground(shape);
        banner.setClipToOutline(true);
        banner.setVisibility(GONE);
        LayoutParams art=new LayoutParams(-1,dp(44));
        art.bottomMargin=dp(12);
        addView(banner,art);
        identity=new LinearLayout(host);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        addView(identity,-1,-2);
        circle=new FrameLayout(host);
        GradientDrawable bg=new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xff303139);
        circle.setBackground(bg);
        circle.setClipToOutline(true);
        circle.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        initial=text(26,-1);
        initial.setGravity(Gravity.CENTER);
        circle.addView(initial,-1,-1);
        avatar=new ImageView(host);
        circle.addView(avatar,-1,-1);
        identity.addView(circle,dp(78),dp(78));
        LinearLayout labels=new LinearLayout(host);
        labels.setOrientation(VERTICAL);
        LayoutParams space=new LayoutParams(0,-2,1);
        space.setMarginStart(dp(14));
        identity.addView(labels,space);
        name=text(large?25:23,-1);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        if(android.os.Build.VERSION.SDK_INT>=28)name.setAccessibilityHeading(true);
        labels.addView(name,-1,-2);
        stats=text(large?15:13,contrast?-1:0xffbfc1cb);
        stats.setMaxLines(3);
        stats.setPadding(0,dp(4),0,0);
        labels.addView(stats,-1,-2);
        actions=new LinearLayout(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        addView(actions,-1,-2);
        description=text(large?16:14,contrast?-1:0xffdedfe4);
        description.setMaxLines(1);
        description.setGravity(Gravity.CENTER_VERTICAL);
        description.setPadding(0,0,dp(6),0);
        actions.addView(description,new LayoutParams(0,dp(48),1));
        TextView more=text(14,-1);
        more.setTypeface(Typeface.DEFAULT_BOLD);
        more.setText(R.string.yt_channel_more);
        more.setGravity(Gravity.CENTER);
        more.setOnClickListener(v->description.performClick());
        actions.addView(more,dp(56),dp(48));
        follow=new androidx.appcompat.widget.AppCompatTextView(new androidx.appcompat.view.ContextThemeWrapper(
                host,androidx.appcompat.R.style.Theme_AppCompat)){
            @Override public void setEnabled(boolean enabled){
                super.setEnabled(enabled);
                if(follow!=null)updateLabel();
            }
        };
        follow.setTextSize(14);
        follow.setMaxLines(2);
        follow.setEllipsize(TextUtils.TruncateAt.END);
        follow.setMinHeight(dp(48));
        follow.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        follow.setTypeface(Typeface.DEFAULT_BOLD);
        follow.setGravity(Gravity.CENTER);
        follow.setPadding(dp(15),0,dp(15),0);
        follow.setVisibility(GONE);
        addView(follow,-1,-2);
        android.content.res.Configuration config=getResources().getConfiguration();
        fit(dp(config.screenWidthDp),dp(config.screenHeightDp));
        PhoneMotion.responsive(follow);
        PhoneMotion.responsive(description);
    }

    // BrowseActivity survives rotation and split-screen changes. Keep the same button and
    // listener so resizing cannot cancel or re-enable an in-flight subscription action.
    void fit(int width,int height){
        if(width<=0 || height<=0)return;
        int bannerHeight=Math.min(dp(104),Math.max(dp(44),(width-dp(32))/6));
        if(banner.getLayoutParams().height!=bannerHeight){
            banner.getLayoutParams().height=bannerHeight;
            banner.forceLayout();
        }
        boolean shortWindow=height<dp(500);
        if(compact!=shortWindow){
            compact=shortWindow;
            circle.getLayoutParams().width=circle.getLayoutParams().height=dp(compact?52:78);
            circle.forceLayout();
            name.setMaxLines(compact?1:2);
            stats.setMaxLines(compact?1:3);
            banner.setVisibility(!compact && !TextUtils.isEmpty(bannerUrl)?VISIBLE:GONE);
            actions.setVisibility(!compact && !TextUtils.isEmpty(description.getText())?VISIBLE:GONE);
        }
        boolean inline=compact && width>=dp(480);
        if(inline!=(follow.getParent()==identity)){
            boolean focused=follow.isFocused();
            ((LinearLayout)follow.getParent()).removeView(follow);
            (inline?identity:this).addView(follow,inline?-2:-1,-2);
            updateLabel();
            if(focused)follow.requestFocus();
        }
        int limit=inline?width/2:Integer.MAX_VALUE;
        if(follow.getMaxWidth()!=limit)follow.setMaxWidth(limit);
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(int size,int color){
        TextView view=new TextView(host);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setMaxLines(2);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    void subscription(Boolean state, OnClickListener listener) {
        follow.setVisibility(state==null?GONE:VISIBLE);
        if(state==null)return;
        GradientDrawable pill=new GradientDrawable();
        pill.setCornerRadius(dp(21));
        pill.setColor(state?0xff292929:0xffffffff);
        follow.setBackground(new android.graphics.drawable.InsetDrawable(pill,0,dp(5),0,dp(5)));
        follow.setTextColor(state?0xffffffff:0xff101010);
        subscribed=state;
        updateLabel();
        follow.setOnClickListener(listener);
    }

    private void updateLabel(){
        if(follow.isEnabled())follow.setText(subscribed?R.string.yt_channel_subscribed:R.string.yt_channel_subscribe);
        else follow.setText(subscribed?R.string.yt_channel_unsubscribing:R.string.yt_channel_subscribing);
        boolean check=subscribed && follow.isEnabled();
        follow.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,check?R.drawable.phone_subscribed:0,0);
        follow.setCompoundDrawablePadding(check?dp(8):0);
        // Balance the trailing icon so the full-width label stays centered.
        int inset=dp(15);
        int iconSpace=check?follow.getCompoundDrawablesRelative()[2].getBounds().width()+follow.getCompoundDrawablePadding():0;
        follow.setPaddingRelative(inset+(follow.getParent()==identity?0:iconSpace),0,inset,0);
    }

    void bind(Data data) {
        ItemMetadata profile=data.profile;
        String title=profile!=null && !TextUtils.isEmpty(profile.getTitle())?profile.getTitle():data.name;
        if(TextUtils.isEmpty(title))title="Channel";
        name.setText(title);
        VerifiedUploader.bindChannelTitle(name,data.verified);
        String art=profile==null?null:profile.getBannerUrl();
        if(!TextUtils.isEmpty(art) && !art.equals(bannerUrl))Glide.with(host).load(art).centerCrop().into(banner);
        bannerUrl=art;
        banner.setVisibility(compact || TextUtils.isEmpty(art)?GONE:VISIBLE);
        initial.setText(title.substring(0,title.offsetByCodePoints(0,1)));
        String url=profile!=null && !TextUtils.isEmpty(profile.getCardImageUrl())?profile.getCardImageUrl():data.avatar;
        if(!TextUtils.isEmpty(url) && !TextUtils.equals(loadedUrl,url)){
            loadedUrl=url;
            Glide.with(host).load(url).circleCrop().into(avatar);
        }
        String detail=profile==null?data.subscribers:ChannelInfo.stats(profile,"\n");
        stats.setText(detail);
        stats.setVisibility(TextUtils.isEmpty(detail)?GONE:VISIBLE);
        String about=profile==null || profile.getDescription()==null?"":profile.getDescription().trim();
        actions.setVisibility(about.isEmpty() || compact?GONE:VISIBLE);
        name.setOnClickListener(about.isEmpty()?null:v->description.performClick());
        description.setText(about.replaceAll("\\s+"," "));
        description.setOnClickListener(v->new YourTubeDialog.Builder(host).setTitle(name.getText())
                .setMessage(about).setPositiveButton("Close",null).show());
    }
}
