package com.liskovsoft.smartyoutubetv2.common.exoplayer.other;

import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;

import com.google.android.exoplayer2.text.Cue;
import com.google.android.exoplayer2.ui.SubtitleView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class SubtitleManagerTest {
    private final SubtitleView view = new SubtitleView(RuntimeEnvironment.getApplication());
    private final SubtitleManager manager = new SubtitleManager(view);

    private List<Cue> show(Cue... cues) {
        manager.onCues(Arrays.asList(cues));
        return ReflectionHelpers.getField(view, "cues");
    }

    @Test public void everyUpdatePreservesItsOwnTextEvenAcrossGaps() {
        for (String text : new String[]{"the", "theater", "again", "again", "again\nagain", "end ", "end\n"}) {
            assertEquals(text, show(new Cue(text)).get(0).text.toString());
        }
        assertTrue(show().isEmpty());
        assertEquals("end\nagain", show(new Cue("end\nagain")).get(0).text.toString());
    }

    @Test public void simultaneousTextSharesOneCenteredLayoutAndKeepsSpans() {
        SpannableString styled = new SpannableString("last");
        StyleSpan bold = new StyleSpan(Typeface.BOLD);
        styled.setSpan(bold, 0, styled.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        List<Cue> shown = show(new Cue("first\n"), new Cue("first"), new Cue(styled));
        assertEquals(1, shown.size());
        Spanned lines = (Spanned) shown.get(0).text;
        assertEquals("first\nfirst\nlast", lines.toString());
        assertEquals(lines.length() - styled.length(), lines.getSpanStart(bold));
        assertEquals(lines.length(), lines.getSpanEnd(bold));
    }

    @Test public void bitmapCuesKeepTheirPlacementAlongsideTextInTheView() {
        Bitmap image = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        Cue left = new Cue(image, .1f, Cue.ANCHOR_TYPE_START, .2f, Cue.ANCHOR_TYPE_START, .1f, .1f);
        Cue right = new Cue(image, .9f, Cue.ANCHOR_TYPE_END, .2f, Cue.ANCHOR_TYPE_START, .1f, .1f);
        assertSame(left, show(left).get(0));
        List<Cue> shown = show(left, new Cue("one"), right, new Cue("two"));
        assertEquals(3, shown.size());
        assertSame(left, shown.get(0));
        assertSame(right, shown.get(1));
        assertEquals("one\ntwo", shown.get(2).text.toString());
    }
}
