package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.request.target.DrawableImageViewTarget;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** The full picture has its own image request, independent of the circular header crop. */
public final class ChannelPhoto {
    private ChannelPhoto() {}

    public static void bind(ImageView image, String url, String title) {
        if (TextUtils.isEmpty(url)) {
            Glide.with(image.getContext()).clear(image);
            image.setImageDrawable(null);
            image.setOnClickListener(null);
            image.setClickable(false);
            image.setFocusable(false);
            image.setContentDescription(null);
            return;
        }
        String source=url.startsWith("//") ? "https:"+url : url;
        image.setContentDescription(image.getResources().getString(R.string.yt_channel_photo,title));
        image.setFocusable(true);
        image.setOnClickListener(v -> show(image,source,title));
        Glide.with(image.getContext()).load(source).circleCrop().into(image);
    }

    static String fullSize(String source) {
        Uri uri=Uri.parse(source);
        String host=uri.getHost();
        if (!"yt3.ggpht.com".equals(host) && !"yt4.ggpht.com".equals(host)
                && !"yt3.googleusercontent.com".equals(host)) return source;
        String path=uri.getEncodedPath();
        if (path==null) return source;
        String resized=path.replaceFirst("=s[0-9]+(?:-[a-zA-Z0-9]+)*$","=s1024");
        return path.equals(resized) ? source : uri.buildUpon().encodedPath(resized).build().toString();
    }

    private static void show(ImageView source, String url, String title) {
        if (!(source.getContext() instanceof Activity) || !source.isAttachedToWindow()) return;
        Activity host=(Activity)source.getContext();
        if (host.isFinishing() || host.isDestroyed()) return;
        Dialog dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
        dialog.getWindow().setWindowAnimations(0);
        NearbyLink.routeVolumeKeys(dialog);
        FrameLayout root=new FrameLayout(host);
        root.setBackgroundColor(Color.BLACK);
        root.setOnClickListener(v -> dialog.dismiss());
        root.setFocusable(false);
        ImageView picture=new ImageView(host);
        picture.setContentDescription(title);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(picture,-1,-1);
        int size=Math.round(48*host.getResources().getDisplayMetrics().density);
        ImageView close=new ImageView(host);
        close.setContentDescription(host.getString(R.string.yt_channel_photo_close));
        close.setImageResource(R.drawable.yt_action_close);
        close.setPadding(size/4,size/4,size/4,size/4);
        GradientDrawable circle=new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xb3303030);
        close.setBackground(circle);
        close.setFocusable(true);
        close.setOnClickListener(v -> dialog.dismiss());
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(size,size,Gravity.TOP|Gravity.END);
        params.topMargin=size/4;
        params.setMarginEnd(size/4);
        root.addView(close,params);
        dialog.setContentView(root);
        RequestManager images=Glide.with(host);
        View.OnAttachStateChangeListener lifetime=new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { dialog.dismiss(); }
        };
        dialog.setOnDismissListener(d -> {
            source.removeOnAttachStateChangeListener(lifetime);
            images.clear(picture);
        });
        dialog.show();
        source.addOnAttachStateChangeListener(lifetime);
        YourTubeMotion.enter(picture,0);
        String full=fullSize(url);
        RequestBuilder<Drawable> request=images.load(full).fitCenter();
        if (!url.equals(full)) request=request.error(images.load(url).fitCenter());
        Drawable thumbnail=source.getDrawable();
        Drawable preview=thumbnail!=null && thumbnail.getConstantState()!=null
                ? thumbnail.getConstantState().newDrawable(host.getResources()) : null;
        request.placeholder(preview).into(new DrawableImageViewTarget(picture) {
            @Override public void onLoadFailed(Drawable error) {
                super.onLoadFailed(preview);
                if (dialog.isShowing()) Toast.makeText(host,R.string.yt_channel_photo_error,Toast.LENGTH_SHORT).show();
            }
        });
    }
}
