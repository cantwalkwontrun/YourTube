package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneCardInfoTest {
    @Test public void watchStatsKeepCountsInOrderWithoutEmptySeparators(){
        CardMetadata card=new CardMetadata("Name","4.3k views",null,"55 minutes ago");
        assertEquals("4.3k views  3.3k likes  55 minutes ago",card.watchStats("3.3k"));
        assertEquals("4.3k views  55 minutes ago",card.watchStats(null));
        assertEquals("1 like",new CardMetadata("Name","",null).watchStats("1"));
        assertEquals("23 likes",new CardMetadata("Name","",null).watchStats("23 likes"));
    }
    @Test public void uploaded(){
        long now=1738756800000L;
        assertEquals("2 days ago",CardMetadata.upload(-1,"2025-02-03T12:00:00Z",now));
        assertEquals("2 days ago",CardMetadata.upload(-1,"Creator \u00b7 40 views \u00b7 2 days ago",now));
        assertEquals("",CardMetadata.upload(-1,"Creator \u00b7 40 views",now));
        assertEquals("",CardMetadata.upload(1900000000L,null,1800000000000L));
    }
    @Test public void secondsAndMillis(){
        String label=CardMetadata.upload(1700000000L,null,1700003600000L);
        assertEquals("1 hour ago",label);
        assertEquals(label,CardMetadata.upload(1700000000000L,"Yesterday",1700003600000L));
    }
    @Test public void missingFields(){
        assertEquals("Creator ∙ Yesterday",new CardMetadata("Creator","",null,"Yesterday").description());
        assertEquals("13K views",new CardMetadata("","12,750 views",null,"").description());
        assertEquals("1 view",new CardMetadata("","1 view",null,"").description());
        assertEquals("",new CardMetadata("","",null,"").description());
        assertEquals("Creator ∙ 40 views ∙ 3 hours ago",new CardMetadata("Creator","40 views",null,"3 hours ago").description());
    }
}
