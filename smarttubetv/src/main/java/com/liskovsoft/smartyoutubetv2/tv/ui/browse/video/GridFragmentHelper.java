package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.Build.VERSION;
import android.util.DisplayMetrics;
import android.util.Pair;
import android.view.WindowManager;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import com.liskovsoft.smartyoutubetv2.tv.ui.browse.interfaces.VideoSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class GridFragmentHelper {
    private static final int MIN_ADAPTER_SIZE = 6;

    private GridFragmentHelper() {}

    static void applyPendingUpdates(VideoSection section, List<VideoGroup> pending) {
        if (pending.isEmpty()) return;
        // An update can enqueue more work. Process only the original snapshot.
        List<VideoGroup> snapshot = new ArrayList<>(pending);
        pending.clear();
        for (VideoGroup group : snapshot) section.update(group);
    }

    /**
     * Max number of cards that could fit horizontally
     */
    public static int getMaxColsNum(Context context, int cardWidthResId) {
        return getMaxColsNum(context, cardWidthResId, 1.0f);
    }

    /**
     * Max number of cards that could fit horizontally
     */
    public static int getMaxColsNum(Context context, int cardWidthResId, float cardScale) {
        return Math.max(1, (int) columnsThatFit(context, cardWidthResId, cardScale));
    }

    // A resource ID alone does not determine a size. Read the current window and scale
    // when constructing the grid or a card holder, never in the scrolling bind loop.
    private static float columnsThatFit(Context context, int cardWidthResId, float cardScale) {
        float uiScale = MainUIData.instance(context).getUIScale();

        Resources res = context.getResources();
        int displayWidthPx;

        // Take into the account screen orientation (e.g. when running on phone)
        if (VERSION.SDK_INT >= 30 && Helpers.isCutoutMode(context)) {
            // Take into the account screen cutout/notch area
            Rect bounds = context.getSystemService(WindowManager.class)
                    .getCurrentWindowMetrics().getBounds();

            displayWidthPx = Math.max(bounds.width(), bounds.height());
        } else {
            // Use regular display metrics
            DisplayMetrics displayMetrics = res.getDisplayMetrics();
            displayWidthPx = Math.max(displayMetrics.widthPixels, displayMetrics.heightPixels);
        }

        float cardWidthPx = res.getDimensionPixelSize(cardWidthResId) * cardScale;
        float cardSpacingPx = res.getDimensionPixelSize(R.dimen.grid_item_horizontal_spacing);

        // Get into consideration space from grid sides
        return (displayWidthPx - displayWidthPx * 0.1f * uiScale) / (cardWidthPx + cardSpacingPx);
    }

    public static Pair<Integer, Integer> getCardDimensPx(Context context, int cardWidthResId, int cardHeightResId, float cardScale) {
        return getCardDimensPx(context, cardWidthResId, cardHeightResId, cardScale, false);
    }

    public static Pair<Integer, Integer> getCardDimensPx(Context context, int cardWidthResId, int cardHeightResId, float cardScale, boolean isSingleColumn) {
        Resources res = context.getResources();

        float cardWidthPx = res.getDimensionPixelSize(cardWidthResId) * cardScale;
        float cardHeightPx = res.getDimensionPixelSize(cardHeightResId) * cardScale;

        // Distribute spare width evenly. If the viewport fits less than one card,
        // shrink the single card to fit rather than dividing by zero.
        float columns = columnsThatFit(context, cardWidthResId, cardScale);
        float factor = columns / Math.max(1, (int) columns);
        float width = cardWidthPx * factor;
        if (isSingleColumn) width -= res.getDimensionPixelSize(R.dimen.grid_horizontal_margin);
        return new Pair<>(Math.max(1, (int) width), Math.max(1, (int) (cardHeightPx * factor)));
    }

    public interface RowFreezer {
        void freeze(boolean freeze);
    }

    public static VideoGroupObjectAdapter findRelatedAdapter(Context context, Map<Integer, VideoGroupObjectAdapter> mediaGroupAdapters,
                                                               VideoGroup group, RowFreezer freezer) {
        if (group == null || mediaGroupAdapters == null) {
            return null;
        }

        int mediaGroupId = group.getId();

        VideoGroupObjectAdapter existingAdapter = mediaGroupAdapters.get(mediaGroupId);

        // Find out could we continue an existing one (vertical scroll YouTube layout)
        if (existingAdapter == null) {
            int minAdapterSize = 0;
            for (VideoGroupObjectAdapter adapter : mediaGroupAdapters.values()) {
                if (canMergeWithGroup(adapter, group)) {
                    if (minAdapterSize == 0) {
                        int width = group.isShorts() ? R.dimen.shorts_card_width : R.dimen.card_width;
                        minAdapterSize = context == null ? MIN_ADAPTER_SIZE :
                                getMaxColsNum(context, width, MainUIData.instance(context).getVideoGridScale());
                    }
                    // Remain other rows of the same type untitled (usually the such rows share the same titles)
                    group.setTitle(null);

                    if (adapter.size() < minAdapterSize && group.getSize() < minAdapterSize) {
                        int missingCount = minAdapterSize - adapter.size();
                        if (group.getSize() > missingCount) {
                            // Split the group to match 'minAdapterSize'
                            VideoGroup missingGroup = VideoGroup.from(group.getVideos().subList(0, missingCount));
                            missingGroup.setId(missingGroup.hashCode());
                            group.removeAllBefore(missingCount);
                            freezer.freeze(true);
                            try {
                                adapter.add(missingGroup);
                            } finally {
                                freezer.freeze(false);
                            }
                        } else {
                            existingAdapter = adapter; // continue inside a caller
                        }
                        break;
                    }
                }
            }
        }

        return existingAdapter;
    }

    private static boolean canMergeWithGroup(VideoGroupObjectAdapter adapter, VideoGroup group) {
        if (adapter.isEmpty())
            return false;

        VideoGroup lastGroup = adapter.getAll().get(adapter.size() - 1).getGroup();
        boolean matchedRowFound = lastGroup != null
                && lastGroup.getMediaGroup() != null
                && lastGroup.getMediaGroup().getNextPageKey() == null
                && group.getMediaGroup() != null
                && group.getMediaGroup().getNextPageKey() == null
                && lastGroup.getType() == group.getType()
                && lastGroup.isShorts() == group.isShorts()
                && (Helpers.equals(lastGroup.getTitle(), group.getTitle())
                    || lastGroup.getTitle() == null); // we could set title to null in the previous iteration
        return matchedRowFound;
    }
}
