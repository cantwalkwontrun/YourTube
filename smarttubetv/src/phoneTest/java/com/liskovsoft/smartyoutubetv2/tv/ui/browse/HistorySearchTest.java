package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;

public class HistorySearchTest {
    @Test public void titlesAndCreators(){
        assertTrue(HistorySearch.matches("The Great War","History Channel"," HISTORY  war "));
        assertTrue(HistorySearch.matches(null,"History Channel","channel"));
        assertTrue(HistorySearch.matches("Video",null,"video"));
        assertFalse(HistorySearch.matches("The Great War","History Channel","history comedy"));
        assertFalse(HistorySearch.matches(null,null,"channel"));
    }
}
