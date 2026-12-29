package com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar;

import android.graphics.Bitmap;
import androidx.annotation.NonNull;
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool;
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.BuildConfig;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.Arrays;

public class GlideThumbnailTransformation extends BitmapTransformation {
    private static final String TAG = GlideThumbnailTransformation.class.getSimpleName();
    private final int mWidth;
    private final int mHeight;
    private final int mMaxLines;
    private final int mMaxColumns;
    private final byte[] mCropKey;

    private final int mX;
    private final int mY;

    public GlideThumbnailTransformation(long position) {
        this(position, 0, 0, 7, 7, 5000);
    }

    public GlideThumbnailTransformation(long position, int width, int height, int rowCount, int colCount, int durationMS) {
        mWidth = width;
        mHeight = height;
        mMaxLines = rowCount;
        mMaxColumns = colCount;
        int thumbPos = (int) (position / durationMS);
        mY = thumbPos / mMaxColumns;
        mX = thumbPos % mMaxColumns;
        // Memory and disk caches must agree on the complete geometry of the tile.
        mCropKey = ByteBuffer.allocate(24).putInt(mX).putInt(mY).putInt(width).putInt(height)
                .putInt(rowCount).putInt(colCount).array();

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Thumbnail coordinates (%sx%s): pos: %s, line: %s, col: %s", mMaxColumns, mMaxLines, thumbPos + 1, mY + 1, mX + 1);
        }
    }

    @Override
    protected Bitmap transform(@NonNull BitmapPool pool, @NonNull Bitmap groupBitmap,
                               int outWidth, int outHeight) {
        int width = mWidth == 0 ? groupBitmap.getWidth() / mMaxColumns : mWidth;
        int height = mHeight == 0 ? groupBitmap.getHeight() / mMaxLines : mHeight;
        return Bitmap.createBitmap(groupBitmap, mX * width, mY * height, width, height);
    }

    @Override
    public void updateDiskCacheKey(MessageDigest messageDigest) {
        messageDigest.update(mCropKey);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(mCropKey);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof GlideThumbnailTransformation &&
                Arrays.equals(mCropKey, ((GlideThumbnailTransformation) obj).mCropKey);
    }
}
