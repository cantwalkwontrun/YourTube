package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.liskovsoft.googleapi.service.YouTubeDataService;
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata;
import com.liskovsoft.mediaserviceinterfaces.data.CommentItem;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.schedulers.Schedulers;
import java.util.ArrayList;
import java.util.List;

/** A single tapped author's public details. Dismissal cancels any pending navigation. */
final class PhoneCommentProfile extends Dialog implements View.OnAttachStateChangeListener {
    interface Route {
        boolean active();
        void open(PhoneChannelHeader.Data channel);
    }

    private final Activity host;
    private final View source;
    private final CommentItem item;
    private final Route route;
    private final PhoneChannelHeader.Data data;
    private final CompositeDisposable requests=new CompositeDisposable();
    private final LinearLayout body;
    private final TextView name,handle,stats,view,follow;
    private final ImageView photo,more;
    private final FrameLayout avatar;
    private boolean opening,failed;
    private Dialog confirmation;
    private final View.OnLayoutChangeListener resize=(v,l,t,r,b,ol,ot,or,ob)->{
        if(r-l>0 && r-l!=or-ol)fit(r-l);
    };

    PhoneCommentProfile(Activity host,View source,CommentItem item,Route route){
        super(host,android.R.style.Theme_Material_Dialog_NoActionBar);
        this.host=host;
        this.source=source;
        this.item=item;
        this.route=route;
        data=new PhoneChannelHeader.Data(item.getAuthorChannelId(),item.getAuthorName(),item.getAuthorPhoto(),false);
        NearbyLink.routeVolumeKeys(this);
        PhoneMenuSheet sheet=new PhoneMenuSheet(host,this::dismiss);
        body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16),dp(8),dp(16),dp(20));
        body.setBackground(shape(0xff222222,18));
        sheet.addView(body);
        setContentView(sheet);
        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setWindowAnimations(0);
        window.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        window.setLayout(-1,-2);

        View grip=new View(host);
        grip.setBackground(shape(0xff666666,2));
        LinearLayout.LayoutParams gripParams=new LinearLayout.LayoutParams(dp(40),dp(4));
        gripParams.gravity=Gravity.CENTER_HORIZONTAL;
        gripParams.bottomMargin=dp(16);
        body.addView(grip,gripParams);

        LinearLayout header=new LinearLayout(host);
        header.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(header,-1,-2);
        avatar=new FrameLayout(host);
        avatar.setBackground(shape(0xff393b46,48));
        avatar.setClipToOutline(true);
        avatar.setOnClickListener(v->open());
        PhoneMotion.responsive(avatar);
        TextView initial=text(26,-1,true);
        String letters=TextUtils.isEmpty(data.name)?"":data.name.replaceFirst("^@","");
        initial.setText(letters.isEmpty()?"?":letters.substring(0,letters.offsetByCodePoints(0,1)));
        initial.setGravity(Gravity.CENTER);
        initial.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        avatar.addView(initial,-1,-1);
        photo=new ImageView(host);
        avatar.addView(photo,-1,-1);
        header.addView(avatar,dp(72),dp(72));
        LinearLayout identity=new LinearLayout(host);
        identity.setOrientation(LinearLayout.VERTICAL);
        identity.setPaddingRelative(dp(14),0,0,0);
        header.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
        name=text(20,-1,true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        handle=text(13,0xffeeeeee,false);
        stats=text(12,0xffbbbbbb,false);
        identity.addView(name,-1,-2);
        identity.addView(handle,-1,-2);
        identity.addView(stats,-1,-2);
        more=new ImageView(host);
        more.setImageResource(R.drawable.phone_comment_more);
        more.setContentDescription(host.getString(R.string.yt_channel_options));
        more.setPadding(dp(12),dp(12),dp(12),dp(12));
        more.setOnClickListener(v->options());
        PhoneMotion.responsive(more);
        LinearLayout.LayoutParams menu=new LinearLayout.LayoutParams(dp(44),dp(48));
        menu.gravity=Gravity.TOP;
        header.addView(more,menu);

        LinearLayout actions=new LinearLayout(host);
        actions.setPadding(0,dp(14),0,dp(14));
        actions.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(actions,-1,-2);
        follow=action(actions,R.string.yt_channel_subscribe);
        ((LinearLayout.LayoutParams)follow.getLayoutParams()).setMarginEnd(dp(8));
        follow.setVisibility(View.GONE);
        view=action(actions,R.string.yt_author_view);
        view.setOnClickListener(v->open());

        if(!TextUtils.isEmpty(item.getMessage())){
            View divider=new View(host);
            divider.setBackgroundColor(0xff404040);
            body.addView(divider,-1,dp(1));
            TextView title=text(16,-1,true);
            title.setPadding(0,dp(16),0,dp(8));
            title.setText(R.string.yt_author_video);
            body.addView(title);
            TextView comment=text(14,0xffe6e6e6,false);
            comment.setText(item.getMessage());
            comment.setMaxLines(5);
            comment.setEllipsize(TextUtils.TruncateAt.END);
            body.addView(comment,-1,-2);
            if(!TextUtils.isEmpty(item.getPublishedDate())){
                TextView date=text(12,0xffbcbcbc,false);
                date.setPadding(0,dp(6),0,0);
                date.setText(item.getPublishedDate());
                body.addView(date);
            }
        }
        bind(null);
    }

    private int dp(int value){return Math.round(value*host.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }
    private TextView text(int size,int color,boolean bold){
        TextView v=new TextView(host);
        v.setTextSize(size);
        v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private TextView action(LinearLayout row,int title){
        TextView v=text(14,-1,true);
        v.setText(title);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(6),dp(9),dp(6),dp(9));
        v.setMinHeight(dp(48));
        v.setBackground(shape(0xff393939,32));
        PhoneMotion.responsive(v);
        row.addView(v,new LinearLayout.LayoutParams(0,-2,1));
        return v;
    }

    private void bind(ItemMetadata profile){
        data.profile=profile;
        if(profile!=null){
            if(!TextUtils.isEmpty(profile.getTitle()))data.name=profile.getTitle();
            if(!TextUtils.isEmpty(profile.getCardImageUrl()))data.avatar=profile.getCardImageUrl();
        }
        String title=TextUtils.isEmpty(data.name)?host.getString(R.string.content_type_channel):data.name;
        name.setText(title);
        String user=profile==null?null:profile.getChannelHandle();
        if(TextUtils.isEmpty(user) && item.getAuthorName()!=null && item.getAuthorName().startsWith("@"))user=item.getAuthorName();
        handle.setVisibility(TextUtils.isEmpty(user) || title.equals(user)?View.GONE:View.VISIBLE);
        handle.setText(user);
        avatar.setContentDescription(host.getString(R.string.yt_author_view_named,title));
        if(!TextUtils.isEmpty(data.avatar))Glide.with(host).load(data.avatar.startsWith("//")?"https:"+data.avatar:data.avatar)
                .circleCrop().error(R.drawable.phone_person).into(photo);
        more.setVisibility(TextUtils.isEmpty(data.id)?View.INVISIBLE:View.VISIBLE);
        List<String> details=new ArrayList<>();
        if(profile!=null){
            String since=profile.getPublishedAt();
            if(since!=null && since.matches("[0-9]{4}-.*"))details.add(host.getString(R.string.yt_author_joined,since.substring(0,4)));
            ChannelInfo.append(details,profile.getSubscriberCount(),"subscriber");
        }
        stats.setText(TextUtils.join(" · ",details));
        stats.setVisibility(details.isEmpty()?View.GONE:View.VISIBLE);
    }

    private boolean active(){
        return isShowing() && source.isAttachedToWindow() && !host.isFinishing() && !host.isDestroyed() && route.active();
    }

    private void fit(int width){
        if(width<=0)width=host.getResources().getDisplayMetrics().widthPixels;
        getWindow().setLayout(Math.min(dp(560),Math.max(1,width-dp(16))),-2);
    }

    @Override public void show(){
        super.show();
        source.addOnAttachStateChangeListener(this);
        View decor=host.getWindow().getDecorView();
        decor.addOnLayoutChangeListener(resize);
        fit(decor.getWidth());
        YourTubeMotion.enter(body,dp(24));
        if(!TextUtils.isEmpty(data.id))loadProfile();
        else if(!TextUtils.isEmpty(item.getId()))lookup();
        else{
            view.setText(R.string.yt_author_unavailable);
            view.setEnabled(false);
            avatar.setEnabled(false);
        }
    }

    private void lookup(){
        failed=false;
        stats.setVisibility(View.VISIBLE);
        stats.setText(R.string.yt_author_loading);
        requests.add(YouTubeDataService.getCommentAuthor(item.getId()).subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread()).subscribe(id->{
                    if(!active())return;
                    data.id=id;
                    more.setVisibility(View.VISIBLE);
                    stats.setVisibility(View.GONE);
                    if(opening)open();
                    else loadProfile();
                },error->{
                    if(!active())return;
                    opening=false;
                    failed=true;
                    stats.setText(R.string.yt_author_failed);
                    view.setText(R.string.yt_author_retry);
                }));
    }

    private void open(){
        if(!active())return;
        if(TextUtils.isEmpty(data.id)){
            opening=true;
            view.setText(R.string.yt_author_opening);
            if(failed)lookup();
            return;
        }
        dismiss();
        route.open(data);
    }

    private void loadProfile(){
        requests.add(YouTubeDataService.getChannelProfile(data.id).subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread()).subscribe(profile->{
                    if(active() && data.id.equals(profile.getChannelId()))bind(profile);
                },ignored->{ /* The comment alone is enough for navigation. */ }));
        if(!canSubscribe())return;
        requests.add(YouTubeServiceManager.instance().getContentService().getSubscribedChannelsByNameObserve()
                .take(1).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
                .subscribe(group->{
                    if(!active() || !canSubscribe() || group.getMediaItems()==null)return;
                    for(MediaItem channel:group.getMediaItems()){
                        if(channel!=null && data.id.equals(channel.getChannelId())){subscription(true);return;}
                    }
                    if(TextUtils.isEmpty(group.getNextPageKey()))subscription(false);
                },ignored->{ /* Omit the toggle when subscription status is unknown. */ }));
    }

    private boolean canSubscribe(){
        return !GeneralData.instance(host).isChildModeEnabled() &&
                YouTubeServiceManager.instance().getSignInService().isSigned();
    }

    private void subscription(boolean subscribed){
        follow.setVisibility(View.VISIBLE);
        follow.setEnabled(true);
        follow.setText(subscribed?R.string.yt_channel_subscribed:R.string.yt_channel_subscribe);
        android.graphics.drawable.Drawable check=subscribed?
                androidx.core.content.ContextCompat.getDrawable(host,R.drawable.phone_subscribed):null;
        if(check!=null)check.setBounds(0,0,dp(18),dp(18));
        follow.setCompoundDrawablesRelative(null,null,check,null);
        follow.setCompoundDrawablePadding(dp(4));
        follow.setTextColor(subscribed?Color.WHITE:Color.BLACK);
        follow.setBackground(shape(subscribed?0xff393939:Color.WHITE,32));
        follow.setOnClickListener(v->{
            if(!active() || !canSubscribe())return;
            if(!subscribed)changeSubscription(false);
            else confirmation=new YourTubeDialog.Builder(host).setTitle(host.getString(R.string.yt_author_unsubscribe_title,name.getText()))
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.yt_author_unsubscribe,(d,i)->changeSubscription(true)).show();
        });
    }

    private void changeSubscription(boolean subscribed){
        if(!active() || !canSubscribe() || !follow.isEnabled())return;
        follow.setEnabled(false);
        follow.setText(subscribed?R.string.yt_channel_unsubscribing:R.string.yt_channel_subscribing);
        com.liskovsoft.mediaserviceinterfaces.MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        requests.add((subscribed?api.unsubscribeObserve(data.id):api.subscribeObserve(data.id))
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).ignoreElements()
                .subscribe(()->{if(active())subscription(!subscribed);},error->{
                    if(!active())return;
                    subscription(subscribed);
                    PhoneNotice.show(host,host.getString(R.string.yt_author_subscription_failed));
                }));
    }

    private void options(){
        if(!active() || TextUtils.isEmpty(data.id))return;
        confirmation=new YourTubeDialog.Builder(host).setTitle(name.getText()).setItems(new String[]{host.getString(R.string.yt_author_copy)},(d,i)->{
            if(!active())return;
            ClipboardManager manager=(ClipboardManager)host.getSystemService(Context.CLIPBOARD_SERVICE);
            manager.setPrimaryClip(ClipData.newPlainText(host.getString(R.string.content_type_channel),"https://www.youtube.com/channel/"+data.id));
            if(android.os.Build.VERSION.SDK_INT<33)PhoneNotice.show(host,host.getString(R.string.yt_author_copied));
        }).show();
    }

    @Override public void onViewAttachedToWindow(View v){}
    @Override public void onViewDetachedFromWindow(View v){dismiss();}
    @Override protected void onStop(){
        source.removeOnAttachStateChangeListener(this);
        host.getWindow().getDecorView().removeOnLayoutChangeListener(resize);
        requests.dispose();
        if(confirmation!=null)confirmation.dismiss();
        super.onStop();
    }
}
