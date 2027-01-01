package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.widget.ImageView;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;

/** Uses a cache-only preview while the primary request can fall back to the original image. */
final class CardArtwork {
    private CardArtwork() {}

    static RequestBuilder<Drawable> request(RequestManager manager, ImageView image, String url,
                                            String original, String preview, int fadeMs) {
        RequestBuilder<Drawable> request=manager.load(url).centerCrop();
        if (!TextUtils.isEmpty(original) && !TextUtils.equals(url,original)) {
            request=request.error(manager.load(original).centerCrop());
        }
        // A late alternate thumbnail can reuse the original from memory. Never
        // borrow a recycled view's drawable or fetch a second preview over the network.
        if (!TextUtils.isEmpty(preview) && !TextUtils.equals(url,preview)) {
            request=request.thumbnail(manager.load(preview).centerCrop().diskCacheStrategy(DiskCacheStrategy.NONE)
                    .onlyRetrieveFromCache(true).dontAnimate());
        }
        return YourTubeMotion.enabled(image)
                ? request.transition(DrawableTransitionOptions.withCrossFade(fadeMs)) : request.dontAnimate();
    }
}
