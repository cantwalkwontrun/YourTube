package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Intent;
import android.net.Uri;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.utils.IntentExtractor;
import com.liskovsoft.youtubeapi.search.SearchPrivacy;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class SearchRegressionTest {
    private static Intent link(String query) {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/tv?" + query));
    }

    @Test public void voicePayloadDecodedOnceAndMethodMatchedExactly() {
        String json = "{\"youtubeAssistantRequest\":{\"query\":\"C++ & \\\"tea\\\"\"}}";
        Intent voice = link("voice=" + Uri.encode(json) + "&launch=voice&method=play");
        assertEquals("C++ & \"tea\"", IntentExtractor.extractSearchText(voice));
        assertTrue(IntentExtractor.isStartVoiceCommand(voice));
        assertTrue(IntentExtractor.isInstantPlayCommand(voice));
        assertFalse(IntentExtractor.isInstantPlayCommand(link("method=playlist")));
        assertFalse(IntentExtractor.isInstantPlayCommand(link("q=method=play")));
        assertFalse(IntentExtractor.isInstantPlayCommand(link("method=play&method=other")));
        assertFalse(IntentExtractor.isStartVoiceCommand(link("launch=voicemail")));
        assertEquals("rock & roll", IntentExtractor.extractSearchText(link("voice=invalid&vq=rock%20%26%20roll")));
    }

    @Test public void playSkipsChannelsAndCannotLeakToAnotherQuery() {
        SearchPlayback play = new SearchPlayback();
        Video first = new Video();
        first.videoId = "video";
        VideoGroup videos = VideoGroup.from(first);
        play.request("a");
        play.submit("a");
        assertNull(play.take(VideoGroup.from(new Video())));
        assertSame(first, play.take(videos));
        assertNull(play.take(videos));
        play.request("b");
        play.submit("b");
        play.submit("c");
        assertNull(play.take(videos));
        play.request("d");
        play.submit("e");
        assertNull(play.take(videos));
    }

    @Test public void popularSearchesAndPrivateSearchesSuppressSuggestions() {
        SearchPrivacy.configure(true, false);
        assertFalse(SearchPrivacy.allowSuggestions(" "));
        assertTrue(SearchPrivacy.allowSuggestions("typed"));
        SearchPrivacy.configure(false, true);
        assertFalse(SearchPrivacy.allowSuggestions(null));
        assertFalse(SearchPrivacy.allowSuggestions("typed"));
        assertFalse(SearchPrivacy.historyEnabled());
    }
}
