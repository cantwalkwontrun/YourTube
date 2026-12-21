package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseNotesTest {
    @Test public void selectsSharedAndPlatformSections() {
        String notes = "## Home refresh on TV and mobile\r\n\r\nRefresh **Home**.\r\n"
                + "## Easier mobile updates\nCheck for updates.\n## TV cast queue diagnostics\nOpen logs."
                + "\n## Installation\nChoose an APK.";
        assertEquals("Refresh Home.\n\nCheck for updates.", ReleaseNotes.summary(notes, true));
        assertEquals("Refresh Home.\n\nOpen logs.", ReleaseNotes.summary(notes, false));
    }

    @Test public void stripsLinksMarkupAndDownloadTables() {
        String notes = "- See [settings](https://example.org/path).\n- Faster search\n"
                + "| file | https://example.org |\nhttps://example.org\n## Downloads\nInstall now";
        assertEquals("See settings.\n\nFaster search", ReleaseNotes.summary(notes, true));
    }

    @Test public void boundsTextAndHandlesMissingNotes() {
        assertEquals(ReleaseNotes.summary(null, false), ReleaseNotes.summary("## Mobile\nChanges", false));
        String text = ReleaseNotes.summary(new String(new char[2000]).replace('\0', 'a'), true);
        assertEquals(1200, text.length());
        assertTrue(text.endsWith("…"));
    }
}