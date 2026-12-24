package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import com.liskovsoft.mediaserviceinterfaces.data.ChatItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiver;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.ChatReceiverImpl;
import org.junit.Test;
import static org.junit.Assert.*;

public class WatchSessionTest {
    @Test public void boundedBackKeepsTabAndMostRecentParents() {
        PhonePages pages = new PhonePages();
        PhonePages.Page home = pages.visit(0, "");
        for (int i = 1; i <= 14; i++) pages.visit(4, "page" + i);
        for (int i = 13; i >= 3; i--) assertEquals("page" + i, pages.back(1).query);
        assertSame(home, pages.back(1));
        assertFalse(pages.hasParent());
    }

    @Test public void newSubscriptionRevisionDropsCachedWindow() {
        PhonePages.Page page = new PhonePages.Page(1, "");
        page.refreshSubscriptions(4);
        page.feed.start = 40;
        page.feed.extended = true;
        page.items.add(null);
        page.position = new PhonePages.Position(123, "v", 5);
        page.refreshSubscriptions(4);
        assertEquals(1, page.items.size());
        page.refreshSubscriptions(5);
        assertTrue(page.items.isEmpty());
        assertNull(page.position);
        assertFalse(page.feed.extended);
        assertEquals(0, page.feed.start);
    }

    @Test public void chatFailureBeforeBindingAndNormalCompletionRemainDistinct() {
        ChatReceiverImpl failed = new ChatReceiverImpl(), ended = new ChatReceiverImpl();
        StringBuilder events = new StringBuilder();
        ChatReceiver.Callback callback = new ChatReceiver.Callback() {
            public void onChatItem(ChatItem item) { events.append("row"); }
            public void onClosed(boolean failure) { events.append(failure ? "retry" : "end"); }
        };
        failed.close(true);
        failed.setCallback(callback);
        failed.close(false);
        failed.addChatItem(null);
        ended.setCallback(callback);
        ended.addChatItem(null);
        ended.close(false);
        assertEquals("retryrowend", events.toString());
    }
}
