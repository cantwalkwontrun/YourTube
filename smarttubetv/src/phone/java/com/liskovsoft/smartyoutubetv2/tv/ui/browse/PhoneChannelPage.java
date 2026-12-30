package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.Space;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

/** Channel headers, subscription state and the subscribed-channel strip. */
final class PhoneChannelPage {
    private final PhoneScreen rootScreen;
    Disposable channelStatus;

    PhoneChannelPage(PhoneScreen rootScreen){
        this.rootScreen=rootScreen;
    }

    long channelsRevision,channelsFetchedAt;
    // TV subscription chips can carry only a reload cursor. Use the same uploader
    // identity as Go to channel, skipping any guest appearances in the uploads list.
    void resolveSubscriptionChannel(PhonePages.Page destination){
        PhoneChannelHeader.Data data=destination.channel;
        if(data==null || data.videoId!=null || rootScreen.channelHeader==null)return;
        // A chip can be unsubscribed before the uploads arrive. Don't replace
        // its identity or dispose the write to start a metadata lookup.
        if(rootScreen.channelHeader.changingSubscription())return;
        boolean known=data.id!=null && data.id.startsWith("UC");
        Video fallback=null;
        for(Video upload:rootScreen.videos){
            if(TextUtils.isEmpty(upload.videoId))continue;
            // A commenter has no source video. Only use an upload from that exact channel.
            if(!data.fromSubscriptions && (!known || !data.id.equals(upload.channelId)))continue;
            if(known && !TextUtils.isEmpty(upload.channelId)){
                if(!data.id.equals(upload.channelId))continue;
                fallback=upload;
                break;
            }
            if(fallback==null)fallback=upload;
            if(TextUtils.isEmpty(data.name) || !data.name.equalsIgnoreCase(upload.getAuthor()))continue;
            fallback=upload;
            if(!TextUtils.isEmpty(upload.channelId) && upload.channelId.startsWith("UC") &&
                    !upload.channelId.equals(data.id)){
                data.id=upload.channelId;
                if(rootScreen.channelRequest!=null)rootScreen.channelRequest.dispose();
                data.profile=null;
                loadChannelInfo(destination);
            }
            break;
        }
        if(fallback==null)return;
        data.videoId=fallback.videoId;
        channelSubscription(destination);
    }

    void channelSubscription(PhonePages.Page destination){
        PhoneChannelHeader.Data data=destination.channel;
        if(rootScreen.channelHeader==null || rootScreen.channelHeader.changingSubscription() || data==null || PhoneOffline.disconnected(rootScreen.host))return;
        if(data.fromSubscriptions && data.id!=null && data.id.startsWith("UC") &&
                channelsRevision==PhoneScreen.subscriptionRevision())bindSubscription(destination,true);
        if(TextUtils.isEmpty(data.videoId) || destination.channelSourceId().startsWith("video:"))return;
        if(channelStatus!=null)channelStatus.dispose();
        channelStatus=YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(data.videoId)
            .take(1).subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(item->{
                if(destination!=rootScreen.pages.current || rootScreen.channelHeader==null || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                String id=item.getChannelId();
                if(TextUtils.isEmpty(id) || !id.startsWith("UC"))return;
                if(!id.equals(data.id)){
                    if(data.id!=null && data.id.startsWith("UC"))return;
                    if(data.fromSubscriptions){
                        if(TextUtils.isEmpty(data.name) || !data.name.equalsIgnoreCase(item.getAuthor()))return;
                    }
                    if(rootScreen.channelRequest!=null)rootScreen.channelRequest.dispose();
                    data.profile=null;
                    data.id=id;
                    loadChannelInfo(destination);
                }
                data.verified|=item.isAuthorVerified();
                data.subscribers=item.getSubscriberCount();
                rootScreen.channelHeader.bind(data);
                bindSubscription(destination,item.isSubscribed());
            },ignored->{});
    }

    private void bindSubscription(PhonePages.Page destination,boolean subscribed){
        if(destination!=rootScreen.pages.current || rootScreen.channelHeader==null || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
        if(GeneralData.instance(rootScreen.host).isChildModeEnabled() ||
                !YouTubeServiceManager.instance().getSignInService().isSigned())return;
        PhoneChannelHeader.Data data=destination.channel;
        String channelId=data.id;
        PhoneChannelHeader bound=rootScreen.channelHeader;
        bound.subscription(subscribed,v->rootScreen.menus.menu(data.name,ChannelSubscription.choices(subscribed),choice->{
            if(choice!=0 || destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()) || bound!=rootScreen.channelHeader ||
                    TextUtils.isEmpty(channelId) || !channelId.equals(data.id) || !bound.canChangeSubscription(subscribed) ||
                    GeneralData.instance(rootScreen.host).isChildModeEnabled() || !YouTubeServiceManager.instance().getSignInService().isSigned())return;
            if(channelStatus!=null)channelStatus.dispose();
            v.setEnabled(false);
            channelStatus=ChannelSubscription.toggle(channelId,subscribed).subscribe(()->{
                    v.setEnabled(true);
                    channelsRevision=-1;
                    bindSubscription(destination,!subscribed);
                    if(bound==rootScreen.channelHeader && destination==rootScreen.pages.current)resolveSubscriptionChannel(destination);
                },error->{
                    v.setEnabled(true);
                    rootScreen.notice("Couldn’t update subscription");
                    if(bound==rootScreen.channelHeader && destination==rootScreen.pages.current)resolveSubscriptionChannel(destination);
                });
        }));
    }
    void loadChannelInfo(PhonePages.Page destination){
        PhoneChannelHeader.Data data=destination.channel;
        if(data.profile!=null || data.id==null || !data.id.startsWith("UC") || PhoneOffline.disconnected(rootScreen.host))return;
        rootScreen.channelRequest=com.liskovsoft.googleapi.service.YouTubeDataService.getChannelProfile(data.id)
                .subscribeOn(io.reactivex.schedulers.Schedulers.io())
                .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
                .subscribe(profile->{
                    if(destination!=rootScreen.pages.current || rootScreen.channelHeader==null || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                    data.profile=profile;
                    rootScreen.channelHeader.bind(data);
                },ignored->{ /* Keep the name and avatar supplied by the clicked item. */ });
    }
    Observable<List<MediaGroup>> channelSource(com.liskovsoft.mediaserviceinterfaces.ContentService api,PhonePages.Page destination){
        String id=destination.channelSourceId();
        if(!id.startsWith("video:"))return api.getChannelUploadsObserve(id);
        // Some feeds omit the creator ID. Resolve only the selected video, within the page subscription.
        return YouTubeServiceManager.instance().getMediaItemService().getMetadataObserve(id.substring(6))
            .filter(item->!TextUtils.isEmpty(item.getChannelId()))
            .take(1).observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .doOnNext(item->{
                if(destination!=rootScreen.pages.current || rootScreen.channelHeader==null || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                PhoneChannelHeader.Data data=destination.channel;
                data.id=item.getChannelId();
                if(!TextUtils.isEmpty(item.getAuthor()))data.name=item.getAuthor();
                if(!TextUtils.isEmpty(item.getAuthorImageUrl()))data.avatar=item.getAuthorImageUrl();
                data.subscribers=item.getSubscriberCount();
                data.verified|=item.isAuthorVerified();
                rootScreen.channelHeader.bind(data);
                loadChannelInfo(destination);
                bindSubscription(destination,item.isSubscribed());
            }).flatMap(item->api.getChannelUploadsObserve(item.getChannelId()).subscribeOn(io.reactivex.schedulers.Schedulers.io()));
    }
    void hideChannels(){
        if(channelStatus!=null)channelStatus.dispose();
        rootScreen.channelHeader=null;
        if(rootScreen.channelRequest!=null)rootScreen.channelRequest.dispose();
        rootScreen.channelPanel.setVisibility(GONE);
        rootScreen.channelPanel.removeAllViews();
        rootScreen.channelPanel.setPadding(0,0,0,0);
        rootScreen.channelStrip=null;
    }
    void showChannels(PhonePages.Page destination){
        long revision=PhoneScreen.subscriptionRevision();
        if(channelsRevision!=revision)rootScreen.subscriptions.clear();
        channelsRevision=revision;
        if(!rootScreen.subscriptions.isEmpty()){
            renderChannels(destination);
            if(SystemClock.elapsedRealtime()-channelsFetchedAt<30000 || PhoneOffline.disconnected(rootScreen.host))return;
        }else{
            rootScreen.channelPanel.setVisibility(VISIBLE);
            rootScreen.channelPanel.addView(rootScreen.feedLoader.listLoader(),-1,rootScreen.dp(48));
        }
        rootScreen.channelRequest=YouTubeServiceManager.instance().getContentService().getSubscribedChannelsByNameObserve()
            .subscribeOn(io.reactivex.schedulers.Schedulers.io())
            .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread())
            .subscribe(group->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                if(revision!=PhoneScreen.subscriptionRevision())return;
                rootScreen.subscriptions.clear();
                if(group.getMediaItems()!=null)for(MediaItem item:group.getMediaItems()){
                    if(item!=null && !TextUtils.isEmpty(item.getTitle()) &&
                        (!TextUtils.isEmpty(item.getReloadPageKey()) || !TextUtils.isEmpty(item.getChannelId())))rootScreen.subscriptions.add(item);
                }
                channelsFetchedAt=SystemClock.elapsedRealtime();
                renderChannels(destination);
            },error->{
                if(destination!=rootScreen.pages.current || !rootScreen.owner.equals(rootScreen.sessionOwner()) || !rootScreen.subscriptions.isEmpty())return;
                rootScreen.channelPanel.removeAllViews();
                rootScreen.button(rootScreen.channelPanel,"Retry channels",()->{hideChannels();showChannels(destination);});
            });
    }
    @androidx.annotation.VisibleForTesting
    void renderChannels(PhonePages.Page destination){
        // The cached strip may already be filtered when its background refresh arrives.
        PhoneChannelStrip previous=rootScreen.channelStrip;
        EditText activeSearch=previous!=null && rootScreen.searchInput!=null &&
                rootScreen.searchInput.getTag()==previous?rootScreen.searchInput:null;
        boolean filtered=activeSearch!=null && TextUtils.getTrimmedLength(activeSearch.getText())>0;
        if(!filtered && previous!=null && previous.getWidth()>0)destination.channelOffset=previous.getScrollX();
        if(activeSearch!=null && rootScreen.subscriptions.isEmpty()){
            rootScreen.searchUi.closeSearch(false);
            activeSearch=null;
        }
        rootScreen.channelPanel.removeAllViews();
        rootScreen.channelPanel.setVisibility(rootScreen.subscriptions.isEmpty()?GONE:VISIBLE);
        PhoneChannelStrip strip=new PhoneChannelStrip(rootScreen.host,rootScreen.subscriptions,rootScreen.largeText,rootScreen.options.highContrast,channel->{
            PhoneChannelHeader.Data info=new PhoneChannelHeader.Data(channel.getChannelId(),channel.getTitle(),
                    channel.getCardImageUrl(),channel.isAuthorVerified());
            info.fromSubscriptions=true;
            if(!TextUtils.isEmpty(channel.getReloadPageKey()))rootScreen.navigationUi.show(PhonePages.UPLOADS,channel.getReloadPageKey(),info);
            else rootScreen.navigationUi.show(4,channel.getChannelId(),info);
        },channel->rootScreen.menus.menu(channel.getTitle(),new String[]{"Block channel"},
                i->rootScreen.videoActions.blockHomeChannel(channel.getChannelId(),channel.getTitle())));
        if(activeSearch!=null){
            previous.detachSearch(activeSearch);
            strip.attachSearch(activeSearch);
        }
        rootScreen.channelStrip=strip;
        rootScreen.action(rootScreen.channelPanel,R.drawable.phone_search,"Find a subscribed channel",()->{
            if(rootScreen.searchInput!=null){rootScreen.searchUi.closeSearch();return;}
            EditText input=rootScreen.searchUi.searchField("Search channels");
            rootScreen.searchInput=input;
            input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
            strip.attachSearch(input);
            rootScreen.searchUi.attachSearch(input);
            rootScreen.searchPanel.setVisibility(VISIBLE);
            rootScreen.searchUi.search();
        });
        rootScreen.channelPanel.addView(strip.noChannel,new LayoutParams(0,rootScreen.dp(54),1));
        rootScreen.channelPanel.addView(strip,new LayoutParams(0,-2,1));
        // A posted callback can run before the replacement has a scroll range.
        strip.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                if(r<=l)return;
                v.removeOnLayoutChangeListener(this);
                if(rootScreen.channelStrip!=strip)return;
                EditText input=rootScreen.searchInput;
                boolean nowFiltered=input!=null && input.getTag()==strip && TextUtils.getTrimmedLength(input.getText())>0;
                strip.restore(destination.channelOffset,filtered || nowFiltered);
            }
        });
    }
    CastIcon toolbarCast;
    void channelToolbar(PhonePages.Page destination){
        rootScreen.header.removeAllViews();
        HorizontalScrollView strip=new HorizontalScrollView(rootScreen.host);
        strip.setFillViewport(true);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout bar=rootScreen.row();
        bar.setMinimumWidth(rootScreen.dp(192));
        strip.addView(bar,-2,-1);
        rootScreen.header.addView(strip,-1,-1);
        rootScreen.action(bar,R.drawable.phone_settings_back,rootScreen.host.getString(R.string.yt_channel_back),()->{
            if(!PhoneScreen.back(rootScreen.host))rootScreen.host.onBackPressed();
        });
        bar.addView(new Space(rootScreen.host),new LayoutParams(0,0,1));
        toolbarCast=new CastIcon(rootScreen.host);
        bar.addView(rootScreen.castingUi.castButton(toolbarCast),rootScreen.dp(48),rootScreen.dp(48));
        rootScreen.action(bar,R.drawable.phone_search,rootScreen.host.getString(R.string.yt_channel_search),rootScreen.searchUi::search);
        rootScreen.action(bar,R.drawable.phone_card_more,rootScreen.host.getString(R.string.yt_channel_options),()->{
            PhoneChannelHeader.Data data=destination.channel;
            if(destination!=rootScreen.pages.current || data==null || rootScreen.channelHeader==null)return;
            PhoneChannelHeader bound=rootScreen.channelHeader;
            String id=data.id;
            List<Integer> actions=new ArrayList<>();
            if(bound.hasDescription())actions.add(R.string.yt_channel_about);
            if(id!=null && id.matches("UC[A-Za-z0-9_-]{22}") && !GeneralData.instance(rootScreen.host).isChildModeEnabled())
                actions.add(R.string.yt_channel_share);
            actions.add(R.string.yt_channel_settings);
            String[] labels=new String[actions.size()];
            for(int i=0;i<labels.length;i++)labels[i]=rootScreen.host.getString(actions.get(i));
            rootScreen.menus.menu(null,labels,index->{
                if(destination!=rootScreen.pages.current || bound!=rootScreen.channelHeader || !rootScreen.owner.equals(rootScreen.sessionOwner()))return;
                int action=actions.get(index);
                if(action==R.string.yt_channel_settings)rootScreen.settingsUi.settings();
                else if(action==R.string.yt_channel_about)bound.showDescription();
                else if(action==R.string.yt_channel_share && Objects.equals(id,data.id) && !GeneralData.instance(rootScreen.host).isChildModeEnabled())
                    rootScreen.videoActions.shareLink(labels[index],"https://www.youtube.com/channel/"+id);
            });
        });
    }
}
