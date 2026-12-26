package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneHistoryRemovalTest {
    @Test public void delayedRemovalRequiresTheSameUninterruptedAdultSession() {
        assertFalse(PhoneHistoryRemoval.sameSession("owner", "owner", 4, 4, false, false));
        assertTrue(PhoneHistoryRemoval.sameSession("owner", "owner", 4, 4, false, true));
        assertFalse(PhoneHistoryRemoval.sameSession("owner", "other", 4, 4, false, true));
        assertFalse(PhoneHistoryRemoval.sameSession("owner", "owner", 4, 6, false, true));
        assertFalse(PhoneHistoryRemoval.sameSession("owner", "owner", 4, 4, true, true));
    }
}
