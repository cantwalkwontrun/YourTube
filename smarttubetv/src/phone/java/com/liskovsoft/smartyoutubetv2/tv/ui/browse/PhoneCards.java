package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.HashSet;
import java.util.Set;

/** Window-scoped artwork, metadata and one refresh clock for all visible progress markers. */
@android.annotation.SuppressLint("ViewConstructor")
final class PhoneCards {
    private final Activity host;
    private final View parent;
    private final PlaybackPresenter presenter;
    private final FeedOptions options;

    PhoneCards(Activity host,View parent,PlaybackPresenter presenter,FeedOptions options){
        this.host=host;
        this.parent=parent;
        this.presenter=presenter;
        this.options=options;
    }

    private int dp(int value){return PhoneUi.dp(host,value);}

    View progress(Video video,boolean home){return new WatchProgress(video,home);}

    void duration(FrameLayout frame,Video video,boolean compact){
        String value=HomeLayoutPolicy.runtimeBadge(video.badge,video.getDurationMs());
        if(TextUtils.isEmpty(value))return;
        TextView badge=PhoneUi.label(host,value,11,Color.WHITE,false,options.highContrast);
        badge.setBackgroundResource(R.drawable.yt_thumbnail_badge);
        int x=dp(compact?4:5),y=dp(compact?1:2),margin=dp(compact?5:6);
        badge.setPadding(x,y,x,y);
        badge.setMaxLines(1);
        badge.setIncludeFontPadding(false);
        FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);
        pos.setMargins(0,0,margin,margin);
        frame.addView(badge,pos);
    }

    void thumbnail(ImageView image,String url){thumbnail(image,url,null,null);}
    void thumbnail(ImageView image,String url,String original,String preview){
        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request=
                CardArtwork.request(Glide.with(host),image,url,original,preview,145);
        PhoneThumbnail.cancel(image);
        PhoneThumbnail listener=new PhoneThumbnail(image);
        image.setTag(com.liskovsoft.smartyoutubetv2.tv.R.id.mobile_thumbnail_wait,listener);
        CardArtwork.timed(request.listener(listener),"card").into(image);
    }
    private final Set<WatchProgress> progressViews=new HashSet<>();
    private final Runnable updateProgress=new Runnable(){
        public void run(){
            parent.removeCallbacks(this);
            if(progressViews.isEmpty())return;
            PlaybackView player=presenter.getPlayer();
            for(WatchProgress marker:progressViews)marker.refresh(player);
            parent.postDelayed(this,1500);
        }
    };
    private final class WatchProgress extends View {
        private final Video video;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float percent;
        private final Rect visible=new Rect();
        private final boolean homeRow;
        WatchProgress(Video video,boolean homeRow){
            super(host);
            this.video=video;
            this.homeRow=homeRow;
            percent=homeRow?options.homeProgress(video,null):options.progress(video);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas){
            if(percent<=0)return;
            canvas.drawColor(0xff333333);
            paint.setColor(PhoneUi.RED);
            canvas.drawRect(0,0,Math.max(dp(8),getWidth()*percent/100f),getHeight(),paint);
        }
        void refresh(PlaybackView player){
            if(getLocalVisibleRect(visible)){
                float next=homeRow?options.homeProgress(video,null):options.progress(video);
                if(player!=null && player.getVideo()!=null && video.videoId!=null && video.videoId.equals(player.getVideo().videoId)
                        && player.isEngineInitialized() && player.getDurationMs()>0)
                    next=FeedFilter.progress(next,player.getPositionMs(),player.getDurationMs(),0);
                if(next!=percent){percent=next;invalidate();}
            }
        }
        private void unregister(){
            if(progressViews.remove(this) && progressViews.isEmpty())
                parent.removeCallbacks(updateProgress);
        }
        @Override protected void onWindowVisibilityChanged(int visibility){
            super.onWindowVisibilityChanged(visibility);
            if(visibility!=VISIBLE)unregister();
            else if(progressViews.add(this) && progressViews.size()==1)
                parent.postDelayed(updateProgress,1500);
        }
        @Override protected void onDetachedFromWindow(){unregister();super.onDetachedFromWindow();}
    }
    void byline(LinearLayout labels,CardMetadata meta,boolean small,boolean compact,boolean large){
        if(meta.channel.isEmpty() && meta.stats.isEmpty())return;
        TextView author=PhoneUi.label(host,meta.channel,small?12:13,
                compact?CardMetadata.VIEWS:CardMetadata.CHANNEL,large,options.highContrast);
        TextView stats=PhoneUi.label(host,"",12,CardMetadata.VIEWS,large,options.highContrast);
        author.setIncludeFontPadding(false);
        stats.setIncludeFontPadding(false);
        int top=dp(compact?4:3);
        int gap=meta.channel.isEmpty() || meta.stats.isEmpty()?0:Math.round(stats.getPaint().measureText(" "));
        author.setPaddingRelative(compact?0:dp(10),top,compact?dp(4):gap,0);
        stats.setPaddingRelative(0,top,compact?0:dp(4),0);
        CardByline row=new CardByline(author,stats);
        row.bind(meta);
        labels.addView(row,-1,-2);
    }

    static class CompactVideoRow extends LinearLayout {
        final FrameLayout frame;
        final LinearLayout labels;

        CompactVideoRow(Activity host){
            super(host);
            frame=new FrameLayout(host);
            labels=PhoneUi.row(host,PhoneUi.BG);
            setGravity(Gravity.TOP);
            setBackgroundColor(PhoneUi.BG);
            setPaddingRelative(PhoneUi.dp(getContext(),12),PhoneUi.dp(getContext(),7),0,PhoneUi.dp(getContext(),7));
        }

        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int available=MeasureSpec.getSize(widthSpec);
            int width=Math.min(PhoneUi.dp(getContext(),176),Math.max(PhoneUi.dp(getContext(),104),available*37/100));
            ViewGroup.LayoutParams size=frame.getLayoutParams();
            if(size.width!=width){
                size.width=width;
                size.height=width*9/16;
                labels.setMinimumHeight(size.height);
            }
            super.onMeasure(widthSpec,heightSpec);
        }
    }

    CardMetadata bind(CompactVideoRow line,Video v,java.io.File local,View overlay,boolean showProgress,boolean largeText){
        FrameLayout frame=line.frame;
        LinearLayout labels=line.labels;
        frame.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(9));}
        });
        frame.setClipToOutline(true);
        ImageView image=new ImageView(host);
        image.setBackgroundColor(0xff21232a);
        frame.addView(image,-1,-1);
        String fallback="https://i.ytimg.com/vi/"+v.videoId+"/hqdefault.jpg";
        if(local==null)thumbnail(image,TextUtils.isEmpty(v.cardImageUrl)?fallback:v.cardImageUrl,fallback,null);
        else{
            // A saved video still has artwork without a network or a warm image cache.
            com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> backup=
                    Glide.with(host).load(local).centerCrop();
            Glide.with(host).load(TextUtils.isEmpty(v.cardImageUrl)?fallback:v.cardImageUrl)
                .centerCrop().error(backup).listener(new PhoneThumbnail(image)).into(image);
        }
        if(overlay!=null)frame.addView(overlay,-1,-1);
        else{
            SponsorBadge.bind(image,v.videoId,v.channelId);
            if(showProgress)frame.addView(progress(v,false),new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM));
            duration(frame,v,true);
        }
        CardMetadata meta=new CardMetadata(v);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.TOP);
        labels.setPadding(dp(9),0,0,0);
        TextView title=PhoneUi.label(host,v.title,14,-1,largeText,options.highContrast);
        title.setPadding(0,0,0,0);
        title.setIncludeFontPadding(false);
        title.setMaxLines(3);
        labels.addView(title,-1,-2);
        byline(labels,meta,true,true,largeText);
        line.addView(frame,0,0);
        line.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        return meta;
    }

}
