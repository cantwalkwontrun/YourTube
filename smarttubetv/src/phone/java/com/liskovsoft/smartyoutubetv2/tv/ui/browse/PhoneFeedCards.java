package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.View.MeasureSpec;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.TextView;
import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Playlist;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static android.view.View.GONE;
import static android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS;
import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;
import static android.widget.LinearLayout.HORIZONTAL;
import static android.widget.LinearLayout.VERTICAL;
import static com.liskovsoft.smartyoutubetv2.tv.ui.browse.PhoneUi.INK;

/** Feed card binding and item-specific view updates. */
final class PhoneFeedCards {
    private final PhoneScreen rootScreen;

    PhoneFeedCards(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    interface CardRenderer {
        void update(boolean artwork);
        void release();
    }
    final Map<String,CardRenderer> renderers=new LinkedHashMap<>();
    static void clearArtwork(ImageView image){
        PhoneThumbnail.cancel(image);
        Glide.with(image.getContext().getApplicationContext()).clear(image);
        SponsorBadge.bind(image,null);
    }
    void card(Video v,boolean small) {card(v,small,false);}
    void card(Video v,boolean small,boolean queued){card(v,small,queued,-1);}
    // QueueDrag calls performClick on tap and the menu provides move actions.
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    void card(Video v,boolean small,boolean queued,int indexInFeed) {
        LinearLayout box=rootScreen.row();box.setTag(v.videoId);box.setOrientation(small?HORIZONTAL:VERTICAL);
        int pad=rootScreen.dp(10);
        box.setPadding(pad,rootScreen.dp(6),pad,rootScreen.dp(10));
        FrameLayout frame=new FrameLayout(rootScreen.host){
            @Override protected void onMeasure(int w,int h){
                if(small && !queued && MeasureSpec.getMode(w)==MeasureSpec.AT_MOST){
                    // Leave room for the title and the 48 dp menu on the cover display.
                    int thumb=Math.min(rootScreen.dp(120),MeasureSpec.getSize(w)*36/100);
                    w=MeasureSpec.makeMeasureSpec(thumb,MeasureSpec.EXACTLY);
                }
                if(!queued && MeasureSpec.getMode(w)!=MeasureSpec.UNSPECIFIED)
                    h=MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w)*9/16,MeasureSpec.EXACTLY);
                super.onMeasure(w,h);
            }
        };
        ImageView image=new ImageView(rootScreen.host);image.setBackgroundColor(0xff21232a);
        image.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View view,Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),rootScreen.dp(10));}
        });
        image.setClipToOutline(true);
        frame.addView(image,-1,-1);
        int width=queued?rootScreen.queueUi.queueThumbWidth():small?LayoutParams.WRAP_CONTENT:LayoutParams.MATCH_PARENT;
        box.addView(frame,width,queued?width*9/16:LayoutParams.WRAP_CONTENT);
        DeArrowData da=DeArrowData.instance(rootScreen.host);
        rootScreen.feedLoader.titleSource(da).retain(v);
        if(!da.isDeArrowEnabled() || !da.isReplaceThumbnailsEnabled())v.altCardImageUrl=null;
        String original=TextUtils.isEmpty(v.cardImageUrl)?"https://i.ytimg.com/vi/"+v.videoId+"/hqdefault.jpg":v.cardImageUrl;
        String fallback=com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover.updateThumbnail(
            v,original,MainUIData.instance(rootScreen.host).getThumbQuality(),false);
        Runnable loadImage=()->{
            if(queued)rootScreen.queueUi.loadedQueueImages.put(box,image);
            rootScreen.videoCards.thumbnail(image,TextUtils.isEmpty(v.altCardImageUrl)?fallback:v.altCardImageUrl,original,fallback);
            SponsorBadge.bind(image,v.videoId,v.channelId);
        };
        PhoneFeedLayout.Card cardParams=!queued && (!small || rootScreen.playback==null)?new PhoneFeedLayout.Card():null;
        if(queued)rootScreen.queueUi.queueImages.put(box,loadImage);
        else if(cardParams!=null && rootScreen.feedWindow.windowArtwork())cardParams.artwork(loadImage,()->clearArtwork(image));
        else loadImage.run();
        if(rootScreen.showProgress && !v.isLive && !v.isUpcoming && !TextUtils.isEmpty(v.videoId)){
            frame.setOutlineProvider(image.getOutlineProvider());
            frame.setClipToOutline(true);
            frame.addView(rootScreen.videoCards.progress(v,!queued && rootScreen.page==0 && rootScreen.query.isEmpty()),new FrameLayout.LayoutParams(-1,rootScreen.dp(3),Gravity.BOTTOM));
        }
        if(!queued || v!=rootScreen.queueUi.playingRow)rootScreen.videoCards.duration(frame,v,false);
        CharSequence displayTitle=queued?v.title:v.getTitle();
        if(TextUtils.isEmpty(displayTitle))displayTitle=TextUtils.isEmpty(v.title)?v.videoId:v.title;
        TextView text=rootScreen.label(displayTitle,small?14:16,-1);
        LinearLayout details=small || queued?rootScreen.row():new CardDetails(text);
        LinearLayout info=rootScreen.row();info.setOrientation(VERTICAL);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        boolean active=queued && v==rootScreen.queueUi.playingRow;
        if(queued){
            text.setTextSize(rootScreen.largeText?15:13);
            text.setMaxLines(2);
            text.setTypeface(Typeface.DEFAULT);
            box.setGravity(Gravity.TOP);
            box.setPadding(0,rootScreen.dp(5),0,rootScreen.dp(5));
            info.setGravity(Gravity.TOP);
            if(active){
                box.setBackgroundColor(0xff181818);
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(rootScreen.dp(22),rootScreen.dp(18),Gravity.BOTTOM|Gravity.END);
                pos.setMargins(0,0,rootScreen.dp(6),rootScreen.dp(6));
                rootScreen.queueUi.bars=new PlayingBars(rootScreen.host);frame.addView(rootScreen.queueUi.bars,pos);
            }
        }
        CardMetadata meta=new CardMetadata(v);
        info.addView(text);
        if(!queued) {
            renderers.put(v.videoId,new CardRenderer(){
                @Override public void update(boolean artwork){
                    CharSequence updated=TextUtils.isEmpty(v.getTitle())?v.videoId:v.getTitle();
                    if(!TextUtils.equals(updated,text.getText()))text.setText(updated);
                    if(artwork && (cardParams==null || cardParams.canUpdateArtwork()))
                        rootScreen.videoCards.thumbnail(image,TextUtils.isEmpty(v.altCardImageUrl)?fallback:v.altCardImageUrl,original,fallback);
                }
                @Override public void release(){
                    if(cardParams!=null && cardParams.hasArtworkWindow())cardParams.release();
                    else clearArtwork(image);
                }
            });
        }
        if(queued){
            TextView channel=rootScreen.label(meta.channel,12,INK);
            VerifiedUploader.bind(channel,meta.verified);
            channel.setSingleLine(true);
            TextView stats=rootScreen.label(meta.views,11,INK);
            stats.setSingleLine(true);
            for(TextView line:new TextView[]{text,channel,stats}){
                line.setIncludeFontPadding(false);
                line.setPadding(rootScreen.dp(8),0,0,0);
            }
            info.addView(channel,-1,-2);
            info.addView(stats,-1,-2);
            if(meta.views.isEmpty())stats.setVisibility(GONE);
            if(meta.views.isEmpty() || meta.channel.isEmpty())
                rootScreen.queueUi.queueDetails.put(box,()->rootScreen.queueUi.loadDetails(v,channel,stats));
            if(active && NearbyLink.casting())rootScreen.queueUi.refreshPlayingRow=()->{
                if(rootScreen.queueCurrent!=null && Objects.equals(v.videoId,rootScreen.queueCurrent.videoId)){
                    v.author=rootScreen.queueCurrent.author;v.channelId=rootScreen.queueCurrent.channelId;
                    channel.setText(v.author);
                    v.isAuthorVerified=rootScreen.queueCurrent.isAuthorVerified;
                    VerifiedUploader.bind(channel,v.isAuthorVerified);
                }
            };
            details.setBackgroundColor(Color.TRANSPARENT);
            info.setBackgroundColor(Color.TRANSPARENT);
        }else{
        if(!small){
            ChannelPicture avatar=new ChannelPicture(rootScreen.host);
            if(cardParams!=null)cardParams.portrait(avatar);
            avatar.bind(v,meta.channel);
            rootScreen.feedWindow.verifyHomeCard(v,meta.channel,avatar);
            // Preserve the artwork size but keep taps near its edge out of the video card.
            FrameLayout channelTarget=new FrameLayout(rootScreen.host);
            avatar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            LayoutParams position=new LayoutParams(rootScreen.dp(48),rootScreen.dp(48));
            FrameLayout.LayoutParams portrait=new FrameLayout.LayoutParams(rootScreen.dp(34),rootScreen.dp(34),Gravity.CENTER);
            int inset=(position.height-portrait.height)/2;
            info.setPadding(0,inset,0,inset);
            channelTarget.addView(avatar,portrait);
            channelTarget.setContentDescription("Open channel "+meta.channel);
            channelTarget.setFocusable(true);
            channelTarget.setOnClickListener(view->rootScreen.watchPage.showChannel(v));
            PhoneMotion.responsive(channelTarget);
            details.addView(channelTarget,position);
        }
        if(small)rootScreen.feedWindow.verifyHomeCard(v,meta.channel,null);
        text.setIncludeFontPadding(false);
        text.setPaddingRelative(rootScreen.dp(10),small?rootScreen.dp(1):0,rootScreen.dp(6),0);
        rootScreen.videoCards.byline(info,meta,small,false,rootScreen.largeText);
        }
        details.addView(info,new LayoutParams(0,queued?-1:-2,1));
        ImageView more=rootScreen.icon(R.drawable.phone_card_more,active?"Options for current video":"Options for "+v.title,()->rootScreen.videoActions.more(v));
        if(queued){
            ImageView handle=rootScreen.icon(R.drawable.phone_grip,"Reorder "+v.title,()->rootScreen.videoActions.more(v));
            boolean cast=rootScreen.queueUi.renderedRemote();
            long revision=Playlist.instance().orderRevision();
            if(rootScreen.queueUi.queueItems.containsKey(v)){
                int fixedRows=rootScreen.queueUi.playingRow!=null && !rootScreen.queueUi.queueItems.containsKey(rootScreen.queueUi.playingRow)?1:0;
                handle.setTag(new QueueDrag(rootScreen.queueScroll,rootScreen.queueRows,box,fixedRows,delta->rootScreen.queueActions.move(v,rootScreen.queueUi.queueItems.get(v),delta,cast,revision)));
            }
            else handle.setVisibility(INVISIBLE);
            QueueDrag.styleGrip(handle,handle.getVisibility()==VISIBLE);
            box.addView(handle,0,new LayoutParams(rootScreen.dp(32),-1));
            details.setGravity(Gravity.TOP);
        }
        if(queued)more.setPadding(rootScreen.dp(15),0,rootScreen.dp(15),rootScreen.dp(30));
        else if(small)more.setPadding(rootScreen.dp(15),rootScreen.dp(15),rootScreen.dp(15),rootScreen.dp(15));
        details.addView(more,rootScreen.dp(48),rootScreen.dp(48));
        box.addView(details,small?new LayoutParams(0,queued?-1:-2,1):new LayoutParams(-1,-2));
        PhoneMotion.responsive(box);
        boolean wasCasting=queued && rootScreen.queueUi.renderedRemote();
        long rowRevision=queued?Playlist.instance().orderRevision():-1;
        box.setOnClickListener(z->{
            if(queued && wasCasting!=NearbyLink.casting()){rootScreen.queueUi.queue();rootScreen.notice("Casting changed. Please try again.");return;}
            if(active){
                if(wasCasting && rootScreen.queueUi.queueOnCastPage())rootScreen.queueUi.expandQueue(false);
                else if(wasCasting)rootScreen.castingUi.castNowPlaying(v);
                else if(rootScreen.playback!=null)rootScreen.playerWindow.returnToVideo();
                else rootScreen.playerWindow.restoreLocalPlayer();
                return;
            }
            if(wasCasting)NearbyLink.openRow(v);
            else if(queued){
                Integer index=rootScreen.queueUi.queueItems.get(v);
                Video selected=index==null?null:Playlist.instance().selectQueueRow(rowRevision,index,v.videoId);
                if(selected!=null)rootScreen.presenter.openVideo(selected);
                else rootScreen.notice("Queue changed. Choose the video again.");
            }else if(NearbyLink.casting())NearbyLink.queueVideo("open",v);
            else rootScreen.presenter.openVideo(v);
        });
        box.setOnLongClickListener(z->{rootScreen.videoActions.more(v);return true;});
        if(cardParams!=null)rootScreen.feed.addView(box,indexInFeed,cardParams);
        else (queued?rootScreen.queueRows:rootScreen.feed).addView(box,-1,queued?rootScreen.queueUi.queueHeight():-2);
    }
}
