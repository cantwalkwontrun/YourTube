package com.liskovsoft.smartyoutubetv2.common.misc;

import com.liskovsoft.mediaserviceinterfaces.data.DeArrowData;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeArrowProcessorTest {
    @Test public void sourceTitleIgnoresDisplayOverridesAndUsesLateMetadata() throws Exception {
        Video video=Video.from("id");
        video.title="Browse";
        video.deArrowTitle="Community";
        assertEquals("Browse",video.getSourceTitle());
        java.lang.reflect.Field field=Video.class.getDeclaredField("metadataTitle");
        field.setAccessible(true);
        field.set(video,"Source");
        assertEquals("Source",video.getSourceTitle());
        assertEquals("Community",video.getTitleFull());
    }

    private final DeArrowData result = new DeArrowData() {
        public String getVideoId() { return "id"; }
        public String getTitle() { return "new title"; }
        public String getThumbnailUrl() { return "new thumbnail"; }
    };

    @Test public void duplicateOccurrencesShareOneRequestAndCancelOnlyOutstandingCards() {
        Video first = Video.from("id"), second = Video.from("id"), other = Video.from("other");
        VideoGroup group = VideoGroup.from(Arrays.asList(first, second, other));
        Map<String,List<Video>> pending = DeArrowProcessor.pendingCards(group);
        assertEquals(Arrays.asList("id","other"),new ArrayList<>(pending.keySet()));
        List<Video> updated = new ArrayList<>();
        DeArrowProcessor.apply(group,pending,result,true,true,updated::add);
        assertEquals(2,updated.size());
        assertSame(first,updated.get(0));
        assertSame(second,updated.get(1));
        assertEquals("new title",second.deArrowTitle);
        assertEquals("new thumbnail",first.altCardImageUrl);
        DeArrowProcessor.releasePending(pending);
        assertTrue(first.deArrowProcessed);
        assertFalse(other.deArrowProcessed);
        assertEquals(Collections.singleton("other"),DeArrowProcessor.pendingCards(group).keySet());
    }

    @Test public void staleResponseCannotUpdateReusedIdOrRemovedCard() {
        Video old = Video.from("id"), replacement = Video.from("id");
        VideoGroup group = VideoGroup.from(old);
        Map<String,List<Video>> pending = DeArrowProcessor.pendingCards(group);
        DeArrowProcessor.apply(VideoGroup.from(replacement),pending,result,true,true,v -> fail());
        assertFalse(old.deArrowProcessed);
        assertNull(replacement.deArrowTitle);
        assertNull(old.altCardImageUrl);
    }

    @Test public void cancelledBatchCannotMutateCards() {
        Video card = Video.from("id");
        VideoGroup group = VideoGroup.from(card);
        Map<String,List<Video>> pending = DeArrowProcessor.pendingCards(group);
        DeArrowProcessor.releasePending(pending);
        DeArrowProcessor.apply(group,pending,result,true,true,v -> fail());
        assertNull(card.deArrowTitle);
        assertFalse(card.deArrowProcessed);
    }

    @Test public void homeAndStandardCardsShareThumbnailFallback() {
        Video card = Video.from("id");
        card.cardImageUrl = "https://i.ytimg.com/vi/id/hqdefault.jpg";
        int quality = ClickbaitRemover.THUMB_QUALITY_MIDDLE;
        String middle = "https://i.ytimg.com/vi/id/hq2.jpg";
        assertEquals(middle, ClickbaitRemover.updateThumbnail(card, quality));
        assertEquals(middle, ClickbaitRemover.updateThumbnail(card, card.cardImageUrl, quality, true));
        card.altCardImageUrl = "community";
        assertEquals("community", ClickbaitRemover.updateThumbnail(card, card.cardImageUrl, quality, true));
        assertEquals(middle, ClickbaitRemover.updateThumbnail(card, card.cardImageUrl, quality, false));
        card.isLive = true;
        assertEquals(card.cardImageUrl, ClickbaitRemover.updateThumbnail(card, card.cardImageUrl, quality, false));
    }
}
