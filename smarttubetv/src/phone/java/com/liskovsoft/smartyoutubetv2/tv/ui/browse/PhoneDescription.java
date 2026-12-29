package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import com.liskovsoft.smartyoutubetv2.tv.R;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.util.Linkify;
import android.view.*;
import android.widget.*;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.TranscriptList;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.disposables.CompositeDisposable;

final class PhoneDescription {
    private final Activity host;
    private final Video video;
    private final Dialog dialog;
    private final LinearLayout content;
    private final Runnable channel,subscribe;
    private final boolean subscribed;
    private final CompositeDisposable requests=new CompositeDisposable();
    private static final int MUTED=0xffaaaaaa, PANEL=0xff272727;

    private ScrollView scroll;
    private TranscriptList transcript;
    private MediaItemMetadata pending;
    static Dialog show(Activity host,View spacer,Video video,MediaItemMetadata cached,Runnable channel,Runnable subscribe,boolean subscribed){
        if(host.isFinishing() || host.isDestroyed())return null;
        PhoneDescription sheet=new PhoneDescription(host,video,channel,subscribe,subscribed);
        sheet.open(spacer,cached);
        return sheet.dialog;
    }

    private PhoneDescription(Activity host,Video video,Runnable channel,Runnable subscribe,boolean subscribed){
        this.host=host;
        this.video=video;
        this.channel=channel;
        this.subscribe=subscribe;
        this.subscribed=subscribed;
        dialog=new SheetDialog(host);
        content=layout(true);
    }
    static boolean dismissOnRelease(float distance,float height,float speed,float fling){
        return distance>0 && (distance>=height*0.25f || speed>=fling) && speed>-fling;
    }

    private final class SheetDialog extends Dialog {
        private final int slop;
        private final float fling;
        private float startX,startY,offset;
        private boolean tracking,dragging,header,closing;
        private VelocityTracker velocity;

        SheetDialog(Activity activity){
            super(activity,android.R.style.Theme_Material_NoActionBar);
            NearbyLink.routeVolumeKeys(this);
            ViewConfiguration config=ViewConfiguration.get(activity);
            slop=config.getScaledTouchSlop();
            fling=Math.max(dp(700),config.getScaledMinimumFlingVelocity());
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event){
            if(closing)return true;
            int action=event.getActionMasked();
            float x=event.getX(),y=event.getY();
            if(action==MotionEvent.ACTION_DOWN){
                offset=PhoneMotion.grab(root);
                startX=x;
                startY=y;
                header=y<root.getTop()+root.getChildAt(root.getChildCount()-1).getTop()+root.getTranslationY();
                tracking=true;
                dragging=false;
                if(velocity!=null)velocity.recycle();
                velocity=VelocityTracker.obtain();
            }
            if(velocity!=null)velocity.addMovement(event);
            if(event.getPointerCount()>1)tracking=false;
            if(action==MotionEvent.ACTION_MOVE && tracking){
                float dy=y-startY;
                if(!dragging){
                    View body=root.getChildAt(root.getChildCount()-1);
                    if(!header && body.canScrollVertically(-1)){
                        startX=x;
                        startY=y;
                    }else if(Math.abs(x-startX)>slop && Math.abs(x-startX)>Math.abs(dy)){
                        tracking=false;
                    }else if(dy>slop){
                        MotionEvent cancel=MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                        dragging=true;
                        startY+=slop;
                    }else if(dy<0)startY=y;
                }
                if(dragging)root.setTranslationY(Math.max(0,offset+y-startY));
            }
            if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
                float speed=0;
                if(velocity!=null){
                    velocity.computeCurrentVelocity(1000);
                    speed=velocity.getYVelocity();
                    velocity.recycle();
                    velocity=null;
                }
                boolean consumed=dragging;
                closing=tracking && dragging && action==MotionEvent.ACTION_UP &&
                        dismissOnRelease(root.getTranslationY(),root.getHeight(),speed,fling);
                tracking=dragging=false;
                if(consumed || root.getTranslationY()!=0){
                    PhoneMotion.settle(root,closing?root.getHeight():0,200,closing?this::dismiss:null);
                }
                if(consumed)return true;
            }
            return dragging || super.dispatchTouchEvent(event);
        }
    }

    private int dp(int value){return Math.round(value*host.getResources().getDisplayMetrics().density);}
    private LinearLayout layout(boolean vertical){
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }
    private GradientDrawable panel(int color,int radius){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }
    private TextView text(String value,int size,boolean bold){
        TextView label=new TextView(host);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(bold?Color.WHITE:MUTED);
        if(bold)label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setPadding(0,dp(6),0,dp(6));
        return label;
    }
    private TextView button(String title,Runnable click){
        TextView view=text(title,14,true);
        GradientDrawable bg=panel(Color.TRANSPARENT,28);
        bg.setStroke(dp(1),0xff515151);
        view.setBackground(bg);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        view.setPadding(dp(14),dp(6),dp(14),dp(6));
        view.setOnClickListener(v->click.run());
        PhoneMotion.responsive(view);
        return view;
    }
    private void block(View view){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.bottomMargin=dp(14);
        content.addView(view,lp);
    }
    private LinearLayout root;
    private TextView heading;
    private void open(View spacer,MediaItemMetadata cached){
        root=layout(true);
        root.setBackground(panel(0xff0f0f0f,16));
        View grip=new View(host);
        grip.setBackground(panel(0xff505054,3));
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(42),dp(4));
        size.gravity=Gravity.CENTER_HORIZONTAL;
        size.topMargin=dp(8);
        root.addView(grip,size);
        LinearLayout head=layout(false);
        head.setPadding(dp(16),0,dp(4),0);
        heading=text("Description",18,true);
        head.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        ImageView close=new ImageView(host);
        close.setImageResource(com.liskovsoft.smartyoutubetv2.tv.R.drawable.phone_mini_close);
        close.setColorFilter(Color.WHITE);
        close.setContentDescription("Close description");
        close.setPadding(dp(12),dp(12),dp(12),dp(12));
        close.setOnClickListener(v->dialog.dismiss());
        PhoneMotion.responsive(close);
        head.addView(close,dp(48),dp(48));
        root.addView(head,-1,dp(54));
        View line=new View(host);
        line.setBackgroundColor(0xff353538);
        root.addView(line,-1,dp(1));
        scroll=new ScrollView(host);
        content.setPadding(dp(16),dp(14),dp(16),dp(24));
        scroll.addView(content,-1,-2);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);
        Window window=dialog.getWindow();
        if(!com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion.enabled(root))window.setWindowAnimations(0);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        window.setGravity(Gravity.BOTTOM);
        View decor=host.getWindow().getDecorView();
        Runnable resize=()->{
            if(!dialog.isShowing())return;
            int height=decor.getHeight();
            if(spacer!=null && spacer.isShown()){
                int[] pos=new int[2];
                spacer.getLocationInWindow(pos);
                int available=height-pos[1]-spacer.getHeight();
                if(available>=dp(190))height=available;
            }
            int desired=height>0?height:-1;
            if(window.getAttributes().width!=-1 || window.getAttributes().height!=desired)
                window.setLayout(-1,desired);
        };
        View.OnLayoutChangeListener listener=(v,l,t,r,b,ol,ot,or,ob)->resize.run();
        dialog.setOnDismissListener(d->{
            decor.removeOnLayoutChangeListener(listener);
            if(spacer!=null)spacer.removeOnLayoutChangeListener(listener);
            if(transcript!=null)transcript.cancel();
            pending=null;
            requests.dispose();
        });
        // The observer lives with this sheet. Do not move the reader while scrolled.
        scroll.getViewTreeObserver().addOnScrollChangedListener(()->{
            if(pending!=null && scroll.getScrollY()==0 && !expanded && dialog.isShowing() && transcript==null){
                MediaItemMetadata data=pending;
                pending=null;
                render(data);
            }
        });
        render(cached);
        dialog.show();
        decor.addOnLayoutChangeListener(listener);
        if(spacer!=null)spacer.addOnLayoutChangeListener(listener);
        resize.run();
        if((cached==null || TextUtils.isEmpty(cached.getDescription())) && !video.playDownload && !TextUtils.isEmpty(video.videoId)){
            requests.add(YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(video.videoId)
                    .take(1).subscribeOn(io.reactivex.schedulers.Schedulers.io())
                    .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                    .subscribe(data->{
                        if(!dialog.isShowing() || transcript!=null ||
                                data.getVideoId()!=null && !video.videoId.equals(data.getVideoId()))return;
                        if(scroll.getScrollY()==0 && !expanded)render(data);
                        else pending=data;
                    },error->{ /* Cached details stay usable offline. */ }));
        }
    }
    private boolean expanded;
    static String number(String value){
        return value==null?"":value.trim().replaceFirst("(?i)\\s+(likes?|views?)$","");
    }
    private void stat(LinearLayout stats,String value,String label){
        if(TextUtils.isEmpty(value))return;
        LinearLayout tile=layout(true);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(panel(PANEL,12));
        tile.setMinimumHeight(dp(58));
        TextView count=text(value,16,true);
        count.setPadding(0,0,0,dp(1));
        count.setGravity(Gravity.CENTER);
        tile.addView(count);
        TextView caption=text(label,12,false);
        caption.setPadding(0,0,0,0);
        caption.setGravity(Gravity.CENTER);
        tile.addView(caption);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
        if(stats.getChildCount()>0)lp.setMarginStart(dp(8));
        stats.addView(tile,lp);
    }
    private void section(String title){
        TextView header=text(title,16,true);
        header.setPadding(0,dp(18),0,dp(8));
        content.addView(header);
    }
    private void icon(TextView button,int resource){
        android.graphics.drawable.Drawable image=androidx.core.content.ContextCompat.getDrawable(host,resource).mutate();
        image.setTint(Color.WHITE);
        image.setBounds(0,0,dp(18),dp(18));
        button.setCompoundDrawablesRelative(image,null,null,null);
        button.setCompoundDrawablePadding(dp(8));
    }
    private void openLink(String link){
        try{
            host.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(link)));
        }catch(android.content.ActivityNotFoundException e){
            Toast.makeText(host,"No app can open this link",Toast.LENGTH_SHORT).show();
        }
    }
    static String shortAge(String age){
        String[] units={"second","minute","hour","day","week","month","year"};
        String[] shortUnits={"s","m","h","d","w","mo","y"};
        String result=age.replaceFirst(" ago$","");
        for(int i=0;i<units.length;i++){
            if(result.matches("[0-9]+ "+units[i]+"s?"))return result.substring(0,result.indexOf(' '))+shortUnits[i];
        }
        return result;
    }
    private void detail(String name,String value){
        if(TextUtils.isEmpty(value))return;
        LinearLayout row=layout(false);
        row.setMinimumHeight(dp(48));
        TextView key=text(name,14,false);
        icon(key,"Likes".equals(name)?R.drawable.phone_watch_like:"Date".equals(name)?R.drawable.phone_tab_history:
                "Views".equals(name)?R.drawable.phone_tab_subs:R.drawable.phone_comment_info);
        row.addView(key,new LinearLayout.LayoutParams(0,-2,1));
        TextView right=text(value,14,false);
        right.setTextColor(Color.WHITE);
        right.setGravity(Gravity.END);
        row.addView(right,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(row,-1,-2);
    }
    private void render(MediaItemMetadata data){
        content.removeAllViews();
        block(text(video.getTitle(),16,true));
        CardMetadata card=new CardMetadata(video);
        String likes=number(data==null || TextUtils.isEmpty(data.getLikeCount())?video.likeCount:data.getLikeCount());
        String views=number(data==null || TextUtils.isEmpty(data.getViewCount())?card.views:data.getViewCount());
        String date=data==null?null:data.getPublishedDate();
        long stamp=video.mediaItem==null?0:video.mediaItem.getPublishedDate();
        if(stamp>1000000000L && stamp<10000000000L)stamp*=1000;
        if(TextUtils.isEmpty(date) && stamp>1000000000000L)
            date=java.text.DateFormat.getDateInstance().format(new java.util.Date(stamp));
        String age=CardMetadata.upload(stamp,TextUtils.isEmpty(date)?FeedOptions.uploadText(video):date,System.currentTimeMillis());
        if(data!=null && !TextUtils.isEmpty(data.getRelativeUploadTime())){
            String relative=CardMetadata.upload(0,data.getRelativeUploadTime(),System.currentTimeMillis());
            if(!TextUtils.isEmpty(relative))age=relative;
        }
        if(TextUtils.isEmpty(age) && data!=null)age=CardMetadata.upload(0,String.valueOf(data.getSecondTitle()),System.currentTimeMillis());
        LinearLayout stats=layout(false);
        stat(stats,likes,"Likes");stat(stats,views,"Views");
        if(TextUtils.isEmpty(age) && !TextUtils.isEmpty(date))age=date;
        stat(stats,shortAge(age),age.endsWith(" ago")?"Ago":"Uploaded");
        if(stats.getChildCount()>0)block(stats);
        String description=data==null || TextUtils.isEmpty(data.getDescription())?video.description:data.getDescription();
        if(!TextUtils.isEmpty(description)){
            LinearLayout body=layout(true);
            body.setPadding(dp(12),dp(8),dp(12),dp(10));
            body.setBackground(panel(PANEL,14));
            TextView copy=text(description,14,false);
            copy.setTextColor(0xfff6efe3);
            copy.setLineSpacing(0,1.12f);
            copy.setLinkTextColor(0xff3ea6ff);
            if(!GeneralData.instance(host).isChildModeEnabled())Linkify.addLinks(copy,Linkify.WEB_URLS);
            copy.setMaxLines(6);
            copy.setEllipsize(TextUtils.TruncateAt.END);
            FrameLayout preview=new FrameLayout(host);
            preview.addView(copy,-1,-2);
            View fade=new View(host);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{PANEL&0xffffff,PANEL}));
            fade.setVisibility(View.GONE);
            preview.addView(fade,new FrameLayout.LayoutParams(-1,dp(44),Gravity.BOTTOM));
            body.addView(preview,-1,-2);
            TextView more=button("See more",()->{
                expanded=!expanded;
                if(!expanded && pending!=null && scroll.getScrollY()==0){
                    MediaItemMetadata update=pending;
                    pending=null;
                    render(update);
                    return;
                }
                copy.setMaxLines(expanded?Integer.MAX_VALUE:6);
                fade.setVisibility(expanded?View.GONE:View.VISIBLE);
                ((TextView)body.getChildAt(1)).setText(expanded?"See less":"See more");
            });
            boolean longDescription=description.length()>240;
            more.setVisibility(longDescription?View.VISIBLE:View.GONE);
            if(longDescription)fade.setVisibility(View.VISIBLE);
            body.addView(more,-1,-2);
            copy.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->{
                android.text.Layout layout=copy.getLayout();
                if(!expanded && layout!=null && layout.getLineCount()>0 &&
                        (layout.getLineCount()>6 || layout.getLineEnd(layout.getLineCount()-1)<copy.length()
                        || layout.getEllipsisCount(layout.getLineCount()-1)>0)){
                    more.setVisibility(View.VISIBLE);
                    fade.setVisibility(View.VISIBLE);
                }
            });
            block(body);
        }
        if(!TextUtils.isEmpty(video.videoId)){
            section("Transcript");
            block(text("Follow along using the transcript.",12,false));
            block(button("Show transcript",()->{
                requests.dispose();
                pending=null;
                root.removeView(scroll);
                transcript=new TranscriptList(host);
                root.addView(transcript,new LinearLayout.LayoutParams(-1,0,1));
                transcript.load(dialog,heading,video.videoId,millis->{
                    if(NearbyLink.casting()){
                        org.json.JSONObject current=NearbyLink.state().optJSONObject("current");
                        if(current!=null && video.videoId.equals(current.optString("id")))NearbyLink.command("seek",null,millis);
                        return;
                    }
                    PlaybackView player=PlaybackPresenter.instance(host).getPlayer();
                    if(player!=null && player.getVideo()!=null && video.videoId.equals(player.getVideo().videoId))
                        player.setPositionMs(millis);
                });
            }));
        }
        if(!TextUtils.isEmpty(video.getAuthor())){
            LinearLayout creator=layout(false);
            creator.setPadding(0,dp(24),0,0);
            ChannelPicture picture=new ChannelPicture(host);
            picture.bind(video,video.getAuthor());
            creator.addView(picture,dp(38),dp(38));
            LinearLayout labels=layout(true);
            labels.setPaddingRelative(dp(10),0,dp(6),0);
            TextView name=text(video.getAuthor(),14,true);
            name.setIncludeFontPadding(false);
            VerifiedUploader.bind(name,video.isAuthorVerified || data!=null && data.isAuthorVerified());
            name.setPadding(0,0,0,0);
            labels.addView(name);
            String subscribers=data!=null && !TextUtils.isEmpty(data.getSubscriberCount())?data.getSubscriberCount():video.subscriberCount;
            if(!TextUtils.isEmpty(subscribers)){
                creator.setGravity(Gravity.TOP);
                TextView sub=text(subscribers,12,false);
                sub.setPadding(0,0,0,0);
                labels.addView(sub);
            }
            creator.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            creator.setOnClickListener(v->{dialog.dismiss();channel.run();});
            if(!video.playDownload && !GeneralData.instance(host).isChildModeEnabled()){
                android.widget.ImageButton choice=new android.widget.ImageButton(host);
                choice.setImageResource(subscribed?R.drawable.phone_subscribed:R.drawable.phone_person);
                choice.setContentDescription(subscribed?"Subscribed, subscription options":"Subscribe");
                choice.setBackground(panel(0xff272727,24));
                choice.setOnClickListener(v->{dialog.dismiss();subscribe.run();});
                LinearLayout.LayoutParams action=new LinearLayout.LayoutParams(dp(52),dp(48));
                action.gravity=Gravity.CENTER_VERTICAL;
                creator.addView(choice,action);
            }
            block(creator);
            HorizontalScrollView links=new HorizontalScrollView(host);
            links.setHorizontalScrollBarEnabled(false);
            LinearLayout chips=layout(false);
            TextView videos=button("Videos",()->{dialog.dismiss();channel.run();});
            icon(videos,R.drawable.phone_tab_subs);
            chips.addView(videos);
            String id=data==null || TextUtils.isEmpty(data.getChannelId())?video.channelId:data.getChannelId();
            if(!GeneralData.instance(host).isChildModeEnabled() && id!=null && id.matches("UC[0-9A-Za-z_-]{22}")){
                chips.addView(new Space(host),dp(8),1);
                TextView about=button("About",()->openLink("https://www.youtube.com/channel/"+id+"/about"));
                icon(about,R.drawable.phone_profile);
                chips.addView(about);
            }
            links.addView(chips);
            block(links);
        }
        if(!TextUtils.isEmpty(date) || !views.isEmpty() || !likes.isEmpty() || !TextUtils.isEmpty(video.category)){
            section("Video details");
            detail("Date",date);detail("Views",views);detail("Likes",likes);detail("Category",video.category);
        }
    }
}
