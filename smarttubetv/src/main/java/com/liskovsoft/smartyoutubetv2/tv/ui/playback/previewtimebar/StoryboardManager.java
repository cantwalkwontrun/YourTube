package com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.collection.ArraySet;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.target.Target;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import com.liskovsoft.mediaserviceinterfaces.ServiceManager;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard.Size;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;

import java.util.Set;

public class StoryboardManager {
    private static final String TAG = StoryboardManager.class.getSimpleName();
    // Limit the position array to 800 KB even on streams reporting an indefinite duration.
    private static final int MAX_SEEK_POSITIONS = 100_000;
    private static final int MAX_PRELOADED_IMAGES = 3;
    private static final int DIRECTION_RIGHT = 0;
    private static final int DIRECTION_LEFT = 1;
    private final MediaItemService mMediaItemService;
    private final Context mContext;
    private long mLengthMs;
    private MediaItemStoryboard mStoryboard;
    private Disposable mFormatAction;
    private long[] mSeekPositions;
    private int mCurrentImgNum = -1;
    private final Set<Integer> mCachedImageNums = new ArraySet<>();
    private int mSeekDirection = DIRECTION_RIGHT;

    public interface Callback {
        void onBitmapLoaded(Bitmap bitmap);
    }

    public StoryboardManager(Context context) {
        mContext = context;
        ServiceManager service = YouTubeServiceManager.instance();
        mMediaItemService = service.getMediaItemService();
    }

    public void init(Video video, long lengthMs) {
        mLengthMs = lengthMs;
        mSeekPositions = null;
        mStoryboard = null;
        mCachedImageNums.clear();
        mCurrentImgNum = -1;
        mSeekDirection = DIRECTION_RIGHT;

        RxHelper.disposeActions(mFormatAction);

        if (video == null || video.isUpcoming) {
            return;
        }

        Observable<MediaItemStoryboard> storyboardObserve;

        if (video.mediaItem != null) {
            storyboardObserve = mMediaItemService.getStoryboardObserve(video.mediaItem);
        } else {
            storyboardObserve = mMediaItemService.getStoryboardObserve(video.videoId);
        }

        mFormatAction = storyboardObserve
                .subscribe(
                        storyboard -> {
                            mStoryboard = storyboard;
                            mSeekPositions = seekPositions(storyboard, mLengthMs);
                        },
                        error -> Log.e(TAG, "Error obtaining format info: %s", error.getMessage())
                );
    }

    static long[] seekPositions(MediaItemStoryboard storyboard, long lengthMs) {
        if (lengthMs <= 0 || storyboard == null) return null;
        Size size = storyboard.getGroupSize();
        if (size == null || size.getRowCount() <= 0 || size.getColCount() <= 0 ||
                size.getDurationEachMS() <= 100 || storyboard.getGroupDurationMS() <= 0) return null;
        int count = (int) Math.min(MAX_SEEK_POSITIONS, lengthMs / size.getDurationEachMS());
        if (count < 10) return null; // Avoid skipping the entire video on a single seek.

        long[] positions = new long[count];
        long interval = lengthMs / count;
        for (int i = 0; i < count; i++) positions[i] = i * interval;
        return positions;
    }

    public long[] getSeekPositions() {
        return mSeekPositions;
    }

    public void getBitmap(int index, Callback callback) {
        if (mStoryboard == null || mSeekPositions == null || index < 0 || index >= mSeekPositions.length) {
            return;
        }

        loadPreview(mSeekPositions[index], callback);
    }

    private void loadPreview(long currentPosition, Callback callback) {
        int groupDuration = mStoryboard.getGroupDurationMS();
        long groupIndex = currentPosition / groupDuration;
        if (groupIndex > Integer.MAX_VALUE - MAX_PRELOADED_IMAGES) return;
        int groupNum = (int) groupIndex;
        Size size = mStoryboard.getGroupSize();
        GlideThumbnailTransformation transformation = new GlideThumbnailTransformation(
                currentPosition % groupDuration, size.getWidth(), size.getHeight(),
                size.getRowCount(), size.getColCount(), size.getDurationEachMS());

        // A thumbnail can finish after the storyboard was cleared or replaced.
        long[] positions = mSeekPositions;
        Glide.with(mContext)
                .asBitmap()
                .load(mStoryboard.getGroupUrl(groupNum))
                .apply(ViewUtil.glideOptions())
                .override(Target.SIZE_ORIGINAL, Target.SIZE_ORIGINAL)
                .transform(transformation)
                .into(new CustomTarget<Bitmap>() {
                    @Override
                    public void onResourceReady(@NonNull Bitmap resource, @Nullable Transition<? super Bitmap> transition) {
                        if (mSeekPositions == positions) callback.onBitmapLoaded(resource);
                    }

                    @Override
                    public void onLoadCleared(@Nullable Drawable placeholder) {
                        // NOP
                    }
                });

        if (mCurrentImgNum != groupNum) {
            mSeekDirection = mCurrentImgNum < groupNum ? DIRECTION_RIGHT : DIRECTION_LEFT;
            mCachedImageNums.add(groupNum);
            mCurrentImgNum = groupNum;

            preloadNextImage();
        }
    }

    private void preloadNextImage() {
        if (mStoryboard == null) {
            return;
        }

        for (int i = 1; i <= MAX_PRELOADED_IMAGES; i++) {
            int imgNum = mSeekDirection == DIRECTION_RIGHT ? mCurrentImgNum + i : mCurrentImgNum - i; // get next image
            preloadImage(imgNum);
        }
    }

    private void preloadImage(int imgNum) {
        if (imgNum < 0 || (long) imgNum * mStoryboard.getGroupDurationMS() >= mLengthMs ||
                !mCachedImageNums.add(imgNum)) return;

        String link = mStoryboard.getGroupUrl(imgNum);

        Glide.with(mContext)
                .load(link)
                .preload();
    }
}
