package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;
public class ThreadLabelTest {
    @Test public void labels(){
        assertEquals("1 reply",PhoneThreads.replyLabel("1"));
        assertEquals("5 replies",PhoneThreads.replyLabel("5"));
        assertEquals("2 replies",PhoneThreads.replyLabel("2\u00a0replies"));
        assertEquals("View replies",PhoneThreads.replyLabel(null));
    }
}
