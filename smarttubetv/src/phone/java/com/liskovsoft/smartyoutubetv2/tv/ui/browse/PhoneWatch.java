package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.widget.LinearLayout.LayoutParams;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** One renderer per window. Playback owners supply the actions and cancel their own requests. */
final class PhoneWatch {
    private final Activity host;
    private final FeedOptions options;
    private boolean large;

    PhoneWatch(Activity host,FeedOptions options){
        this.host=host;
        this.options=options;
    }

    void setLargeText(boolean enabled){large=enabled;}

    private int dp(int value){return PhoneUi.dp(host,value);}
    private TextView label(CharSequence text,int size,int color){
        return PhoneUi.label(host,text,size,color,large,options.highContrast);
    }

    TextView chip(String text,int drawable,Runnable click){
        TextView chip=label(text,13,Color.WHITE);
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setMinWidth(dp(64));
        chip.setMinHeight(dp(48));
        chip.setBackground(chipBackground(0xff272727));
        if(drawable!=0)SettingsIcons.attachResource(chip,drawable,dp(19),dp(7));
        if(Build.VERSION.SDK_INT>=26)chip.setTooltipText(text);
        chip.setOnClickListener(v->click.run());
        PhoneMotion.responsive(chip);
        chip.setPaddingRelative(dp(12),0,dp(12),0);
        return chip;
    }
    private String watchStats(Video current,MediaItemMetadata data){
        CardMetadata card=new CardMetadata(current);
        if(data!=null){
            String date=TextUtils.isEmpty(data.getRelativeUploadTime())?data.getPublishedDate():data.getRelativeUploadTime();
            CardMetadata fresh=new CardMetadata(current.getAuthor(),data.getViewCount(),data.getSecondTitle(),
                    CardMetadata.upload(0,date,System.currentTimeMillis()));
            if(!TextUtils.isEmpty(fresh.stats))card=fresh;
        }
        String likes=data==null?current.likeCount:data.getLikeCount();
        return card.watchStats(likes);
    }

    // Use one byline for local and TV playback. Keep “more” reachable even on a narrow pane.
    @android.annotation.SuppressLint("ViewConstructor")
    final class WatchInfo extends LinearLayout {
        final TextView heading;
        final TextView creator=label("",13,Color.WHITE);
        final TextView stats=label("",13,0xffaaaaaa);
        final TextView more=label(host.getString(R.string.yt_watch_more),13,Color.WHITE);
        WatchInfo(LinearLayout parent,Video target,Runnable channel){
            super(host);
            heading=watchTitle(parent,target);
            setGravity(Gravity.CENTER_VERTICAL);
            setPaddingRelative(dp(12),0,dp(8),0);
            creator.setTypeface(Typeface.DEFAULT_BOLD);
            creator.setSingleLine(true);
            creator.setPaddingRelative(0,0,dp(5),0);
            creator.setOnClickListener(v->channel.run());
            PhoneMotion.responsive(creator);
            stats.setPadding(0,0,0,0);
            stats.setMaxLines(2);
            stats.setEllipsize(TextUtils.TruncateAt.END);
            more.setTypeface(Typeface.DEFAULT_BOLD);
            more.setPaddingRelative(dp(5),0,dp(6),0);
            more.setVisibility(GONE);
            creator.setMinHeight(dp(34));
            more.setMinHeight(dp(34));
            addView(creator,-2,-2);
            addView(stats,new LayoutParams(-2,-2,1));
            addView(more,-2,-2);
            LinearLayout line=PhoneUi.row(host,Color.TRANSPARENT);
            line.addView(this,-2,-2);
            parent.addView(line,-1,-2);
            update(target,null);
        }
        void update(Video target,MediaItemMetadata data){
            creator.setText(target.getAuthor());
            creator.setVisibility(TextUtils.isEmpty(target.getAuthor())?GONE:VISIBLE);
            VerifiedUploader.bind(creator,target.isAuthorVerified || data!=null && data.isAuthorVerified());
            stats.setText(watchStats(target,data));
        }
        void description(View.OnClickListener open){
            more.setVisibility(VISIBLE);
            more.setOnClickListener(open);
            setOnClickListener(open);
            heading.setOnClickListener(open);
            PhoneMotion.responsive(heading);
            PhoneMotion.responsive(this);
        }
        @Override protected void onMeasure(int width,int height){
            int limit=Math.max(0,MeasureSpec.getSize(width)-getPaddingStart()-getPaddingEnd());
            int reserve=more.getVisibility()==GONE?0:more.getPaddingLeft()+more.getPaddingRight()+
                    (int)Math.ceil(android.text.Layout.getDesiredWidth(more.getText(),more.getPaint()));
            int cap=Math.min(Math.max(0,limit-reserve),TextUtils.isEmpty(stats.getText())?limit:limit*42/100);
            if(creator.getMaxWidth()!=cap)creator.setMaxWidth(cap);
            super.onMeasure(width,height);
        }
    }

    private TextView watchTitle(LinearLayout parent,Video video){
        TextView heading=label(video.getTitle(),17,Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPaddingRelative(dp(12),dp(13),dp(12),0);
        heading.setMaxLines(2);
        parent.addView(heading,-1,-2);
        return heading;
    }
    void followStyle(TextView button,boolean subscribed){
        SubscriptionButton.bind(button,subscribed,false);
        button.setMinWidth(dp(86));
        button.setMaxWidth(dp(154));
    }
    private android.graphics.drawable.Drawable chipBackground(int color){
        return new android.graphics.drawable.InsetDrawable(PhoneUi.shape(host,color,22),0,dp(6),0,dp(6));
    }
    void addFollow(LinearLayout actions,TextView button){
        LayoutParams layout=new LayoutParams(-2,dp(48));
        layout.setMarginStart(dp(8));
        actions.addView(button,layout);
    }
    LinearLayout rail(LinearLayout parent){
        HorizontalScrollView rail=new HorizontalScrollView(host);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setFillViewport(true);
        LinearLayout actions=PhoneUi.row(host,Color.TRANSPARENT);
        actions.setPaddingRelative(dp(12),0,dp(6),0);
        rail.addView(actions,-2,-2);
        parent.addView(rail,-1,-2);
        return actions;
    }
    ImageView action(LinearLayout actions,int drawable,String text,Runnable click){
        ImageView button=new ImageView(host);
        button.setImageResource(drawable);
        button.setColorFilter(Color.WHITE);
        button.setContentDescription(text);
        if(Build.VERSION.SDK_INT>=26)button.setTooltipText(text);
        button.setOnClickListener(v->click.run());
        int width=48;
        int inset=dp((width-20)/2);
        button.setPadding(inset,dp(14),inset,dp(14));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        PhoneMotion.responsive(button);
        actions.addView(button,new LayoutParams(dp(width),dp(48)));
        return button;
    }

    FrameLayout avatar(Video current,String author){
        ChannelPicture avatar=new ChannelPicture(host);
        avatar.bind(current,author);
        return avatar;
    }

    private final android.util.LruCache<String,String> channelHandles=new android.util.LruCache<>(80);
    void bindHandle(TextView creator,Video video,MediaItemMetadata data,
                            io.reactivex.disposables.CompositeDisposable pending){
        String id=data==null || TextUtils.isEmpty(data.getChannelId())?video.channelId:data.getChannelId();
        if(id==null || !id.startsWith("UC"))return;
        String known=video.playDownload && !TextUtils.isEmpty(video.downloadHandle)?video.downloadHandle:channelHandles.get(id);
        if(known!=null){
            creator.setText(known);
            creator.setVisibility(View.VISIBLE);
            return;
        }
        if(video.playDownload)return;
        pending.add(com.liskovsoft.googleapi.service.YouTubeDataService.getChannelMetadata(id)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .firstOrError().subscribe(items->{
                    if(items.size()!=1)return;
                    String handle=items.get(0).getChannelHandle();
                    if(!TextUtils.isEmpty(handle) && handle.startsWith("@")){
                        channelHandles.put(id,handle);
                        creator.setText(handle);
                        creator.setVisibility(View.VISIBLE);
                        VerifiedUploader.bind(creator,video.isAuthorVerified || data!=null && data.isAuthorVerified());
                    }
                },ignored->{ /* Keep the supplied creator name when a handle is unavailable. */ }));
    }
}
