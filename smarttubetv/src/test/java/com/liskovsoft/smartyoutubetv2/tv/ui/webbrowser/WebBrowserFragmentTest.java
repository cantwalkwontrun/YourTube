package com.liskovsoft.smartyoutubetv2.tv.ui.webbrowser;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28, application=android.app.Application.class)
public class WebBrowserFragmentTest {
    @Test public void securePageDoesNotFollowCleartextOrLocalRedirects() {
        assertTrue(WebBrowserFragment.allowsNavigation(true, "https://example.org/next"));
        assertFalse(WebBrowserFragment.allowsNavigation(true, "http://example.org/next"));
        assertFalse(WebBrowserFragment.allowsNavigation(true, "file:///data/data/private"));
        assertFalse(WebBrowserFragment.allowsNavigation(true, "content://example.provider/data"));
        assertFalse(WebBrowserFragment.allowsNavigation(true, "javascript:alert(1)"));
    }

    @Test public void explicitCleartextPageRetainsLegacyLinksWithoutScript() {
        assertTrue(WebBrowserFragment.allowsNavigation(false, "http://example.org/next"));
        assertTrue(WebBrowserFragment.allowsNavigation(false, "https://example.org/next"));
        assertFalse(WebBrowserFragment.allowsNavigation(false, "data:text/html,hello"));
        assertFalse(WebBrowserFragment.allowsNavigation(false, "https:///empty"));
        assertFalse(WebBrowserFragment.allowsNavigation(false, null));
    }
}
