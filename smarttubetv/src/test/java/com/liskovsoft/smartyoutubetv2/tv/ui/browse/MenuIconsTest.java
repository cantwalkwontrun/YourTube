package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.HashSet;

public class MenuIconsTest {
    @Test public void commonActionsHaveConsistentIcons(){
        String[][] groups={{"Play next"},{"Add to end","Add to playlist"},{"Watch Later  \u203a","Save to Watch later"},
                {"Channel rule","Filter channel uploads"},{"SponsorBlock for this channel  \u203a","SponsorBlock channel profile"},
                {"Reveal original \u00b7 DeArrow","Compare DeArrow"},{"Manage queue  \u203a","Open playlist"},
                {"More video options  \u203a"},{"Download"},{"Share"},{"Go to channel"},{"Move up"},{"Move down"},
                {"Remove","Remove saved video","Remove download"},{"Save video"},{"Copy comment"},
                {"Like","Remove like"},{"Dislike","Remove dislike"},{"Hide comment"},
                {"Shuffle upcoming videos"},{"Loop queue","Turn off loop"}};
        HashSet<Integer> icons=new HashSet<>();
        for(String[] group:groups){
            int icon=MenuIcons.resolve(null,group[0]);
            assertNotEquals(group[0],0,icon);
            assertTrue(group[0],icons.add(icon));
            for(String label:group)assertEquals(label,icon,MenuIcons.resolve(null,label));
        }
    }

    @Test public void unknownChoicesStayPlain(){
        assertEquals(0,MenuIcons.resolve(null,null));
        assertEquals(0,MenuIcons.resolve(null,"My favourite tracks"));
        assertEquals(0,MenuIcons.resolve(null,""));
    }
}
