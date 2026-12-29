package com.liskovsoft.smartyoutubetv2.tv.ui.playback.previewtimebar;

import android.app.Application;
import android.graphics.Bitmap;
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPoolAdapter;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemStoryboard;
import com.liskovsoft.youtubeapi.formatbuilders.storyboard.YouTubeStoryParser;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class StoryboardTest {
    private static MediaItemStoryboard parse(String sizes) {
        String spec = "https://example.org/level$L/$N.jpg|" + sizes;
        return YouTubeStoryParser.parse(spec, 0, 0);
    }

    @Test public void thumbnailCoordinatesUseTheColumnCount() {
        Bitmap sheet = Bitmap.createBitmap(64, 18, Bitmap.Config.ARGB_8888);
        for (int frame = 0; frame < 8; frame++) {
            GlideThumbnailTransformation tile = new GlideThumbnailTransformation(frame * 1000L, 16, 9, 2, 4, 1000);
            Bitmap crop = tile.transform(new BitmapPoolAdapter(), sheet, 16, 9);
            assertEquals((frame % 4) * 16, shadowOf(crop).getCreatedFromX());
            assertEquals((frame / 4) * 9, shadowOf(crop).getCreatedFromY());
        }
    }

    @Test public void cacheDistinguishesCropsOfDifferentSizes() {
        GlideThumbnailTransformation a = new GlideThumbnailTransformation(0, 16, 9, 2, 4, 1000);
        GlideThumbnailTransformation same = new GlideThumbnailTransformation(999, 16, 9, 2, 4, 1000);
        GlideThumbnailTransformation other = new GlideThumbnailTransformation(0, 32, 18, 2, 4, 1000);
        assertEquals(a, same);
        assertEquals(a.hashCode(), same.hashCode());
        assertNotEquals(a, other);
    }

    @Test public void groupUrlCanBeRequestedBeforeReadingSize() {
        MediaItemStoryboard board = parse("16#9#100#4#2#1000#M$M#test");
        assertEquals("https://example.org/level0/M3.jpg?sigh=test", board.getGroupUrl(3));
        assertEquals(8_000, board.getGroupDurationMS());
    }

    @Test public void invalidSheetsCannotReplaceValidOnesOrChangeTheLevelIndex() {
        MediaItemStoryboard board = parse("320#180#100#6#0#1000#M$M#bad|16#9#100#4#2#1000#M$M#test");
        assertNotNull(board);
        assertEquals(16, board.getGroupSize().getWidth());
        assertEquals("https://example.org/level1/M0.jpg?sigh=test", board.getGroupUrl(0));
        assertNull(parse("16#9#100#0#0#1000#M$M#test"));
        assertNull(parse("16#9#100#bad#2#1000#M$M#test"));
    }

    @Test public void liveSheetsUseSegmentOffsetAndMicroseconds() {
        MediaItemStoryboard board = YouTubeStoryParser.parse("https://example.org/M$M.jpg#16#9#3#2", 2_000_000, 99);
        assertEquals("https://example.org/M101.jpg", board.getGroupUrl(2));
        assertEquals(12_000, board.getGroupDurationMS());
        assertEquals(2_000, board.getGroupSize().getDurationEachMS());
    }

    @Test public void selectsWideTimedLevelAndPreservesExistingQuery() {
        String spec = "https://example.org/$L/$N.jpg?a=1|16#9#100#4#4#0#poster#poster"
                + "|80#45#90#10#10#2000#M$M#low|160#90#90#5#5#2000#M$M#high";
        MediaItemStoryboard board = YouTubeStoryParser.parse(spec, 0, 0);
        assertEquals("https://example.org/2/M1.jpg?a=1&sigh=high", board.getGroupUrl(1));
        assertEquals(50_000, board.getGroupDurationMS());
        assertNull(parse("160#90#1#2147483647#5#2000#M$M#bad"));
    }

    @Test public void seekPositionsStayBoundedAndSkipVeryShortVideos() {
        MediaItemStoryboard board = parse("16#9#100#4#2#1000#M$M#test");
        assertNull(StoryboardManager.seekPositions(board, 9_999));
        long[] normal = StoryboardManager.seekPositions(board, 10_000);
        assertEquals(10, normal.length);
        assertEquals(9_000, normal[9]);
        long[] large = StoryboardManager.seekPositions(board, Long.MAX_VALUE);
        assertTrue(large.length <= 100_000);
        assertTrue(large[large.length-1] > Long.MAX_VALUE / 2);
    }
}
