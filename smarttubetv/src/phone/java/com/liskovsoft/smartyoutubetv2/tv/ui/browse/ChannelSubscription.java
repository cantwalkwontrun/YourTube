package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Completable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

/** Call after checking the current account and confirming the requested change. */
final class ChannelSubscription {
    private ChannelSubscription(){}

    static String[] choices(boolean subscribed){
        return new String[]{subscribed?"Unsubscribe":"Subscribe","Cancel"};
    }

    static Completable toggle(String id,boolean subscribed){
        MediaItemService api=YouTubeServiceManager.instance().getMediaItemService();
        return (subscribed?api.unsubscribeObserve(id):api.subscribeObserve(id))
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread()).ignoreElements();
    }
}
