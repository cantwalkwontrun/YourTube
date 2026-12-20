package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneThreadsTest {
    @Test public void handlesYouTubeDates(){
        assertEquals(0,PhoneThreads.age("just now"));
        assertEquals(18000,PhoneThreads.age("5 hr ago"));
        assertEquals(60,PhoneThreads.age("1 minute ago (edited)"));
        assertTrue(PhoneThreads.age("1 mo ago")>PhoneThreads.age("2 weeks ago"));
        assertEquals(86400,PhoneThreads.age("1 day ago"));
        assertEquals(Long.MAX_VALUE,PhoneThreads.age(null));
        assertEquals(Long.MAX_VALUE,PhoneThreads.age("unknown"));
    }
    @Test public void replyLabels(){
        assertEquals("1 reply",PhoneThreads.replyLabel("1"));
        assertEquals("48 replies",PhoneThreads.replyLabel("48"));
        assertEquals("11 replies",PhoneThreads.replyLabel("11\u00a0replies"));
        assertEquals("View replies",PhoneThreads.replyLabel(null));
    }
}
