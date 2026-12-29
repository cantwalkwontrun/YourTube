package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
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
    private String summary="";
    private int summaryWidth=-1;

    PhoneChannelHeader(Activity host,boolean large,boolean contrast) {
        super(host);
        this.host=host;
        setOrientation(VERTICAL);
        setPadding(dp(16),0,dp(16),dp(8));
        banner=new ImageView(host);
        banner.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(0xff202020);
        shape.setCornerRadius(dp(10));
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
        initial=text(26,-1);
        initial.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        initial.setGravity(Gravity.CENTER);
        circle.addView(initial,-1,-1);
        avatar=new ImageView(host);
        PhoneMotion.responsive(avatar);
        circle.addView(avatar,-1,-1);
        identity.addView(circle,dp(74),dp(74));
        LinearLayout labels=new LinearLayout(host);
        labels.setOrientation(VERTICAL);
        LayoutParams space=new LayoutParams(0,-2,1);
        space.setMarginStart(dp(16));
        identity.addView(labels,space);
        name=text(large?23:21,-1);
        name.setIncludeFontPadding(false);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        if(android.os.Build.VERSION.SDK_INT>=28)name.setAccessibilityHeading(true);
        labels.addView(name,-1,-2);
        stats=text(large?14:12,contrast?-1:0xffbcbcbc);
        stats.setIncludeFontPadding(false);
        stats.setLineSpacing(dp(3),1);
        stats.setMaxLines(3);
        stats.setPadding(0,dp(6),0,0);
        labels.addView(stats,-1,-2);
        actions=new LinearLayout(host);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        addView(actions,-1,-2);
        description=new androidx.appcompat.widget.AppCompatTextView(new androidx.appcompat.view.ContextThemeWrapper(
                host,androidx.appcompat.R.style.Theme_AppCompat)){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                int width=MeasureSpec.getSize(widthSpec);
                if(width!=summaryWidth){
                    summaryWidth=width;
                    String more=getResources().getString(R.string.yt_channel_more);
                    float limit=Math.max(0,width-getPaint().measureText(" "+more)-dp(3));
                    String prefix=TextUtils.ellipsize(summary,getPaint(),limit,TextUtils.TruncateAt.END).toString();
                    if(prefix.endsWith("…"))prefix=prefix.substring(0,prefix.length()-1).trim();
                    SpannableString line=new SpannableString(prefix+" "+more);
                    line.setSpan(new ForegroundColorSpan(0xffffffff),prefix.length()+1,line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    setText(line);
                }
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        description.setTextSize(large?15:13);
        description.setTextColor(contrast?-1:0xffbcbcbc);
        description.setMaxLines(1);
        description.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(description,-1,dp(48));
        follow=new androidx.appcompat.widget.AppCompatTextView(new androidx.appcompat.view.ContextThemeWrapper(
                host,androidx.appcompat.R.style.Theme_AppCompat)){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                // Compound icons sit at the padding edge. Bring that edge next
                // to the label while preserving a full-width touch target.
                int inset=dp(15);
                android.graphics.drawable.Drawable icon=getCompoundDrawablesRelative()[2];
                if(icon!=null && MeasureSpec.getMode(widthSpec)==MeasureSpec.EXACTLY){
                    int content=(int)Math.ceil(Layout.getDesiredWidth(getText(),getPaint()))
                            +getCompoundDrawablePadding()+icon.getBounds().width();
                    inset=Math.max(inset,(MeasureSpec.getSize(widthSpec)-content)/2);
                }
                if(getPaddingStart()!=inset || getPaddingEnd()!=inset)setPaddingRelative(inset,0,inset,0);
                super.onMeasure(widthSpec,heightSpec);
            }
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
        int bannerHeight=Math.min(Math.min(dp(148),height/7),Math.max(dp(44),Math.round((width-dp(32))*.275f)));
        if(banner.getLayoutParams().height!=bannerHeight){
            banner.getLayoutParams().height=bannerHeight;
            banner.forceLayout();
        }
        boolean shortWindow=height<dp(500);
        if(compact!=shortWindow){
            compact=shortWindow;
            circle.getLayoutParams().width=circle.getLayoutParams().height=dp(compact?52:74);
            circle.forceLayout();
            name.setMaxLines(compact?1:2);
            stats.setMaxLines(compact?1:3);
            banner.setVisibility(!compact && !TextUtils.isEmpty(bannerUrl)?VISIBLE:GONE);
            actions.setVisibility(!compact && hasDescription()?VISIBLE:GONE);
        }
        boolean inline=compact && width>=dp(480);
        if(inline!=(follow.getParent()==identity)){
            boolean focused=follow.isFocused();
            ((LinearLayout)follow.getParent()).removeView(follow);
            LayoutParams placement=new LayoutParams(inline?-2:-1,-2);
            if(inline)placement.gravity=Gravity.CENTER_VERTICAL;
            (inline?identity:this).addView(follow,placement);
            updateLabel();
            if(focused)follow.requestFocus();
        }
        int limit=inline?width/2:Integer.MAX_VALUE;
        if(follow.getMaxWidth()!=limit)follow.setMaxWidth(limit);
        spaceSubscription();
    }

    // Without a description, share the bottom gutter with the gap below the avatar.
    private void spaceSubscription(){
        int gap=follow.getParent()==this && follow.getVisibility()==VISIBLE && actions.getVisibility()==GONE?dp(7):0;
        LayoutParams params=(LayoutParams)follow.getLayoutParams();
        if(params.topMargin!=gap){
            params.topMargin=gap;
            follow.requestLayout();
        }
        if(getPaddingBottom()!=dp(8)-gap)setPadding(getPaddingLeft(),0,getPaddingRight(),dp(8)-gap);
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
        spaceSubscription();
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
        android.graphics.drawable.Drawable icon=check?androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_subscribed):null;
        if(icon!=null)icon.setBounds(0,0,dp(20),dp(20));
        follow.setCompoundDrawablesRelative(null,null,icon,null);
        follow.setCompoundDrawablePadding(check?dp(6):0);
        if(!check)follow.setPaddingRelative(dp(15),0,dp(15),0);
    }

    boolean hasDescription(){return !summary.isEmpty();}
    void showDescription(){if(hasDescription())description.performClick();}
    boolean changingSubscription(){return !follow.isEnabled();}
    boolean canChangeSubscription(boolean expected){
        return follow.getVisibility()==VISIBLE && follow.isEnabled() && subscribed==expected;
    }

    void bind(Data data) {
        ItemMetadata profile=data.profile;
        String title=profile!=null && !TextUtils.isEmpty(profile.getTitle())?profile.getTitle():data.name;
        if(TextUtils.isEmpty(title))title="Channel";
        name.setText(title);
        VerifiedUploader.bindChannelTitle(name,data.verified);
        String art=profile==null?null:profile.getBannerUrl();
        if(!TextUtils.isEmpty(art) && !art.equals(bannerUrl))Glide.with(host).load(art).dontTransform().into(banner);
        bannerUrl=art;
        banner.setVisibility(compact || TextUtils.isEmpty(art)?GONE:VISIBLE);
        initial.setText(title.substring(0,title.offsetByCodePoints(0,1)));
        String url=profile!=null && !TextUtils.isEmpty(profile.getCardImageUrl())?profile.getCardImageUrl():data.avatar;
        ChannelPhoto.bind(avatar,url,title);
        String detail=profile==null?data.subscribers:ChannelInfo.stats(profile,"\n");
        if(profile!=null && profile.getChannelHandle()!=null && !profile.getChannelHandle().trim().isEmpty() && !TextUtils.isEmpty(detail)){
            SpannableString styled=new SpannableString(detail);
            int end=detail.indexOf('\n');
            styled.setSpan(new ForegroundColorSpan(0xffffffff),0,end<0?detail.length():end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            stats.setText(styled);
        }else stats.setText(detail);
        stats.setVisibility(TextUtils.isEmpty(detail)?GONE:VISIBLE);
        String about=profile==null || profile.getDescription()==null?"":profile.getDescription().trim();
        actions.setVisibility(about.isEmpty() || compact?GONE:VISIBLE);
        spaceSubscription();
        name.setOnClickListener(about.isEmpty()?null:v->description.performClick());
        name.setClickable(!about.isEmpty());
        String next=about.replaceAll("\\s+"," ");
        if(!next.equals(summary)){
            summary=next;
            summaryWidth=-1;
            description.requestLayout();
        }
        description.setOnClickListener(v->new YourTubeDialog.Builder(host).setTitle(name.getText())
                .setMessage(about).setPositiveButton("Close",null).show());
    }
}
