package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneCardInfoTest {
    @Test public void uploaded(){
        assertEquals("3 Feb 2025",PhoneCardInfo.upload(-1,"2025-02-03T12:00:00Z",0));
        assertEquals("2 days ago",PhoneCardInfo.upload(-1,"Creator \u00b7 40 views \u00b7 2 days ago",0));
        assertEquals("",PhoneCardInfo.upload(-1,"Creator \u00b7 40 views",0));
        assertEquals("",PhoneCardInfo.upload(1900000000L,null,1800000000000L));
    }
    @Test public void secondsAndMillis(){
        String label=PhoneCardInfo.upload(1700000000L,null,1800000000000L);
        assertFalse(label.isEmpty());
        assertEquals(label,PhoneCardInfo.upload(1700000000000L,"Yesterday",1800000000000L));
    }
    @Test public void missingFields(){
        assertEquals("Creator  \u00b7  Yesterday",PhoneCardInfo.combine("Creator","","Yesterday"));
        assertEquals("1 view",PhoneCardInfo.combine("","1 view",""));
        assertEquals("",PhoneCardInfo.combine("","",""));
    }
}
