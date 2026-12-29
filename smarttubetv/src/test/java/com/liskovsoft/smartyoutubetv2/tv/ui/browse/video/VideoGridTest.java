package com.liskovsoft.smartyoutubetv2.tv.ui.browse.video;

import android.app.Application;
import android.util.Pair;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import androidx.leanback.widget.ClassPresenterSelector;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.interfaces.VideoGroupPresenter;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.adapter.HeaderVideoGroupObjectAdapter;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, qualifiers = "w600dp-h960dp-mdpi")
public class VideoGridTest {
    private Application app;

    @Before public void setup() {
        app = RuntimeEnvironment.getApplication();
        GlobalPreferences.instance(app);
    }

    @Test public void scaleAndColumnMarginsDoNotLeakBetweenGrids() {
        int width = R.dimen.card_width;
        int height = R.dimen.card_height;
        int small = GridFragmentHelper.getMaxColsNum(app, width, 0.5f);
        int large = GridFragmentHelper.getMaxColsNum(app, width, 1.5f);
        assertTrue(small > large);
        Pair<Integer, Integer> regular = GridFragmentHelper.getCardDimensPx(app, width, height, 1f);
        Pair<Integer, Integer> single = GridFragmentHelper.getCardDimensPx(app, width, height, 1f, true);
        assertEquals(regular.first - app.getResources().getDimensionPixelSize(R.dimen.grid_horizontal_margin),
                single.first.intValue());
        assertEquals(regular.second, single.second);
        assertEquals(regular, GridFragmentHelper.getCardDimensPx(app, width, height, 1f));
    }

    @Test public void oversizedCardsStillFitOneColumnWithFiniteDimensions() {
        int width = R.dimen.card_width;
        assertEquals(1, GridFragmentHelper.getMaxColsNum(app, width, 10f));
        Pair<Integer, Integer> size = GridFragmentHelper.getCardDimensPx(app, width, R.dimen.card_height, 10f);
        assertTrue(size.first > 0 && size.first <= 960);
        assertTrue(size.second > 0 && size.second < size.first);
    }

    @Test public void onlyTheSelectedCardCanRequestAnotherPage() {
        class Recorder implements VideoGroupPresenter {
            Video clicked, held, next;
            public void onVideoItemSelected(Video item) { fail("unexpected selection"); }
            public void onVideoItemClicked(Video item) { clicked = item; }
            public void onVideoItemLongClicked(Video item) { held = item; }
            public void onScrollEnd(Video item) { next = item; }
            public boolean hasPendingActions() { return false; }
        }
        Recorder presenter = new Recorder();
        VideoGridActions actions = new VideoGridActions(presenter);
        HeaderVideoGroupObjectAdapter adapter = new HeaderVideoGroupObjectAdapter(new ClassPresenterSelector());
        Video original = Video.from("abcdefghijk");
        Video replacement = Video.from("abcdefghijk");
        actions.onItemClicked(null, original, null, null);
        actions.onItemLongPressed(null, replacement);
        assertSame(original, presenter.clicked);
        assertSame(replacement, presenter.held);

        VideoGridActions.requestNextPage(presenter, adapter);
        adapter.setHeader("Search");
        VideoGridActions.requestNextPage(presenter, adapter);
        assertNull(presenter.next);
        adapter.getAll().add(replacement);
        adapter.getAll().add(original);
        assertTrue(actions.checkScrollEnd(adapter, replacement, 2));
        assertNull(presenter.next);
        assertTrue(actions.checkScrollEnd(adapter, original, 2));
        assertSame(original, presenter.next);
        presenter.next = null;
        adapter.getAll().remove(1);
        assertFalse(actions.checkScrollEnd(adapter, original, 10));
        assertNull(presenter.next);
    }
}
