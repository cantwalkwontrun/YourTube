package com.liskovsoft.smartyoutubetv2.tv.ui.channel;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.liskovsoft.googleapi.service.YouTubeDataService;
import com.liskovsoft.googleapi.youtubedata3.impl.ItemMetadata;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.utils.YourTubeMotion;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.ChannelInfo;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.ChannelPhoto;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.VerifiedUploader;

import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;

/** Fixed above Leanback content so the channel remains visible independently of the search row. */
public final class TvChannelHeader extends LinearLayout {
    private final ImageView picture, banner;
    private final TextView name, stats, description;
    private Video source;
    private String channelId;
    private Disposable request;

    public static TvChannelHeader install(Activity host, int layout) {
        if ("app.yourtube.mobile".equals(host.getPackageName())) {
            host.setContentView(layout);
            return null;
        }
        LinearLayout page = new LinearLayout(host);
        page.setOrientation(VERTICAL);
        TvChannelHeader header = new TvChannelHeader(host);
        page.addView(header, -1, -2);
        host.getLayoutInflater().inflate(layout, page, true);
        host.setContentView(page);
        YourTubeMotion.page(page,header.dp(22));
        return header;
    }

    public TvChannelHeader(Context host) {
        super(host);
        setVisibility(GONE);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundColor(0xff0b0c10);
        setPadding(dp(40), dp(12), dp(40), dp(8));
        picture = new ImageView(host);
        picture.setOnFocusChangeListener((v,focused) -> {
            if (!focused) { v.setBackground(null); return; }
            android.graphics.drawable.GradientDrawable ring=new android.graphics.drawable.GradientDrawable();
            ring.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            ring.setStroke(dp(2),Color.WHITE);
            v.setBackground(ring);
        });
        picture.setPadding(dp(3),dp(3),dp(3),dp(3));
        LayoutParams avatar = new LayoutParams(dp(54), dp(54));
        avatar.setMarginEnd(dp(16));
        addView(picture, avatar);
        LinearLayout lines = new LinearLayout(host);
        lines.setOrientation(VERTICAL);
        addView(lines, new LayoutParams(0, -2, 1));
        name = line(lines, 21, Color.WHITE);
        name.setIncludeFontPadding(false);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        stats = line(lines, 14, 0xffd5d5d5);
        description = line(lines, 13, 0xffb5b5b5);
        banner = new ImageView(host);
        banner.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        banner.setVisibility(GONE);
        banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LayoutParams art = new LayoutParams(dp(324), dp(54));
        art.setMarginStart(dp(16));
        addView(banner, art);
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private TextView line(LinearLayout parent, int size, int color) {
        TextView text = new TextView(getContext());
        text.setTextSize(size);
        text.setTextColor(color);
        text.setMaxLines(1);
        text.setEllipsize(TextUtils.TruncateAt.END);
        parent.addView(text, -1, -2);
        return text;
    }

    public void bind(Video item, String id, VideoGroup group) {
        if (TextUtils.isEmpty(id) || id.startsWith("@")) {
            String resolved = group == null || group.getMediaGroup() == null ? null : group.getMediaGroup().getChannelId();
            if (TextUtils.isEmpty(resolved) && group != null && group.getVideos() != null && item != null) {
                for (Video upload : group.getVideos()) {
                    if (upload != null && !TextUtils.isEmpty(upload.channelId) &&
                            TextUtils.equals(item.getTitle(), upload.getAuthor())) {
                        resolved = upload.channelId;
                        break;
                    }
                }
            }
            if (!TextUtils.isEmpty(resolved)) id = resolved;
            else if (group != null && item != null && item == source && !TextUtils.isEmpty(channelId) && !channelId.startsWith("@")) id = channelId;
        }
        if (source == item && TextUtils.equals(channelId, id)) return;
        if (request != null) request.dispose();
        source = item;
        channelId = id;
        render(null);
        if (TextUtils.isEmpty(id) || id.startsWith("@")) return;
        request = YouTubeDataService.getChannelProfile(id)
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::render, error -> { /* Retain the local channel details offline. */ });
    }

    private void render(ItemMetadata profile) {
        String title = profile == null ? null : profile.getTitle();
        String info = profile == null ? null : ChannelInfo.stats(profile);
        String image = profile == null ? null : profile.getCardImageUrl();
        if (source != null) {
            if (TextUtils.isEmpty(title)) title = source.isChannel() ? source.getTitle() : source.getAuthor();
            if (TextUtils.isEmpty(info)) info = source.subscriberCount;
            if (profile == null && TextUtils.isEmpty(info) && source.isChannel() && source.getSecondTitle() != null)
                info = source.getSecondTitle().toString();
            if (TextUtils.isEmpty(image)) image = source.authorImageUrl;
            if (TextUtils.isEmpty(image) && source.isChannel()) image = source.getCardImageUrl();
        }
        if (TextUtils.isEmpty(title) && channelId != null && channelId.startsWith("@")) title = channelId;
        setVisibility(TextUtils.isEmpty(title) ? GONE : VISIBLE);
        name.setText(title);
        VerifiedUploader.bindChannelTitle(name, source != null && source.isAuthorVerified);
        stats.setText(info);
        stats.setVisibility(TextUtils.isEmpty(info) ? GONE : VISIBLE);
        String summary = profile == null ? null : profile.getDescription();
        description.setText(summary == null ? null : summary.trim().replaceAll("\\s+", " "));
        description.setVisibility(description.length() == 0 ? GONE : VISIBLE);
        setGravity(stats.getVisibility() == VISIBLE || description.getVisibility() == VISIBLE
                ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        String art = profile == null ? null : profile.getBannerUrl();
        Glide.with(getContext()).clear(banner);
        banner.setVisibility(TextUtils.isEmpty(art) ? GONE : VISIBLE);
        if (!TextUtils.isEmpty(art)) Glide.with(getContext()).load(art).centerCrop().into(banner);
        picture.setVisibility(TextUtils.isEmpty(image) ? GONE : VISIBLE);
        ChannelPhoto.bind(picture,image,title);
    }

    @Override protected void onDetachedFromWindow() {
        if (request != null) request.dispose();
        super.onDetachedFromWindow();
    }
}
