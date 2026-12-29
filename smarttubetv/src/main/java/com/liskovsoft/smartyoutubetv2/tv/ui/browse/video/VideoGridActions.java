package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.widget.Toast;
import androidx.leanback.widget.OnItemViewClickedListener;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.Row;
import androidx.leanback.widget.RowPresenter;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces.VideoGroupPresenter;
import com.liskovsoft.smartyoutubetv2.tv.adapter.VideoGroupObjectAdapter;
import com.liskovsoft.smartyoutubetv2.tv.presenter.base.OnItemLongPressedListener;

/** Shared card actions. Each grid owns its focus and selection behaviour. */
final class VideoGridActions implements OnItemViewClickedListener, OnItemLongPressedListener {
    private final VideoGroupPresenter presenter;

    VideoGridActions(VideoGroupPresenter presenter) {
        this.presenter = presenter;
    }

    @Override public void onItemClicked(Presenter.ViewHolder holder, Object item, RowPresenter.ViewHolder rowHolder, Row row) {
        if (item instanceof Video) presenter.onVideoItemClicked((Video) item);
        else showLabel(holder, item);
    }

    @Override public void onItemLongPressed(Presenter.ViewHolder holder, Object item) {
        if (item instanceof Video) presenter.onVideoItemLongClicked((Video) item);
        else showLabel(holder, item);
    }

    private static void showLabel(Presenter.ViewHolder holder, Object item) {
        if (holder != null && item != null) {
            Toast.makeText(holder.view.getContext(), item.toString(), Toast.LENGTH_SHORT).show();
        }
    }

    // The selection callback can refresh the grid before this runs. Check the actual
    // card instance, since the same video ID can appear on more than one shelf.
    boolean checkScrollEnd(VideoGroupObjectAdapter adapter, Video item, int threshold) {
        if (adapter == null || item == null) return false;
        int index = adapter.indexOf(item);
        if (index < 0) return false;
        if (adapter.size() - index < threshold) requestNextPage(presenter, adapter);
        return true;
    }

    static void requestNextPage(VideoGroupPresenter presenter, VideoGroupObjectAdapter adapter) {
        if (adapter == null || adapter.size() == 0) return;
        Object last = adapter.get(adapter.size() - 1);
        // The channel grid may contain only the search header.
        if (last instanceof Video) presenter.onScrollEnd((Video) last);
    }
}
