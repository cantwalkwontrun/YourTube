package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;
import com.liskovsoft.mediaserviceinterfaces.data.ChapterItem;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class SponsorChapterMergeTest {
    private ChapterItem at(long start){
        return new ChapterItem(){
            public String getTitle(){return "Title";}
            public long getStartTimeMs(){return start;}
            public String getCardImageUrl(){return null;}
        };
    }
    @Test public void preserveSourceAndSortRegardlessOfArrivalOrder(){
        ChapterItem first=at(0), second=at(15), last=at(20);
        assertEquals(Arrays.asList(first,second,last),SuggestionsController.mergeChapters(
                Arrays.asList(last, first),Arrays.asList(second,at(0),null,at(-1))));
        assertEquals(Arrays.asList(second),SuggestionsController.mergeChapters(null,Arrays.asList(second)));
        assertEquals(Arrays.asList(first),SuggestionsController.mergeChapters(Arrays.asList(first),null));
    }
}
