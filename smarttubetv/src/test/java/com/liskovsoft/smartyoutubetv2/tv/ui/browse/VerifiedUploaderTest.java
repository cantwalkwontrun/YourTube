package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import android.app.Application;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class)
public class VerifiedUploaderTest {
    @Test public void markStaysBesideNameAndNeverAttachesToStats() {
        String byline = "Author • 123 views";
        assertSame(byline, VerifiedUploader.mark(byline, 6, false));
        assertSame(byline, VerifiedUploader.mark(byline, 0, true));
        Spanned marked = (Spanned) VerifiedUploader.mark(byline, 6, true);
        assertEquals("\u2713\u00a0Author • 123 views", marked.toString());
        assertEquals(1, marked.getSpans(0, marked.length(), ReplacementSpan.class).length);
        assertSame(marked, VerifiedUploader.mark(marked, marked.length(), true));
    }

    @Test public void recycledCardDoesNotLeakVerificationOrChangeChannelName() {
        Application app = RuntimeEnvironment.getApplication();
        TextView name = new TextView(app);
        CardByline row = new CardByline(name, new TextView(app));
        CardMetadata meta = new CardMetadata("Author", "123 views", "", "", true);
        name.setText(meta.channel);
        row.bind(meta);
        assertEquals("\u2713\u00a0Author", name.getText().toString());
        assertEquals("Author", meta.channel);
        name.setText("Other");
        row.bind(new CardMetadata("Other", "123 views", ""));
        assertEquals("Other", name.getText().toString());
    }
    @Test public void tvPrefixUsesChannelColourAndLeavesTitleAlone() {
        android.text.SpannableStringBuilder text=new android.text.SpannableStringBuilder("Title | Author");
        android.text.style.ForegroundColorSpan gray=new android.text.style.ForegroundColorSpan(0xffaaaaaa);
        text.setSpan(gray,8,14,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Spanned result=(Spanned)VerifiedUploader.mark(text,8,14,true);
        assertEquals("Title | \u2713\u00a0Author",result.toString());
        assertEquals(8,result.getSpanStart(gray));
        assertEquals(result.length(),result.getSpanEnd(gray));
        assertEquals(8,result.getSpanStart(result.getSpans(0,result.length(),ReplacementSpan.class)[0]));
    }
}
