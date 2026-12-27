package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.content.Intent;
import android.net.Uri;
import com.liskovsoft.smartyoutubetv2.common.app.models.search.vineyard.Tag;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.utils.IntentExtractor;
import com.liskovsoft.youtubeapi.search.SearchApiHelper;
import com.liskovsoft.youtubeapi.search.SearchPrivacy;
import org.json.JSONObject;

import static com.liskovsoft.mediaserviceinterfaces.data.SearchOptions.*;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class SearchRegressionTest {
    @Test public void whitespaceDoesNotProduceBlankSuggestionCards(){
        java.util.List<Tag> rows=Tag.from(java.util.Arrays.asList("   ","music",null,"","  games  "));
        assertEquals(2,rows.size());
        assertEquals("music",rows.get(0).tag);
        assertEquals("  games  ",rows.get(1).tag);
    }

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

    // Exercise the exact fields sent to the TV client template without fetching visitor data.
    private static String searchFields(String query, int options) throws Exception {
        java.lang.reflect.Method fields = SearchApiHelper.class.getDeclaredMethod("searchFields", String.class, int.class);
        fields.setAccessible(true);
        return "{" + fields.invoke(null, query, options) + "}";
    }

    private static String searchParams(int options) throws Exception {
        return new JSONObject(searchFields("tea", options)).getString("params");
    }

    @Test public void searchQueryRoundTripsWithAndWithoutFilters() throws Exception {
        String query = "don't \"quote\" C:\\new\\tea\t&\r\nC++ \\";
        for (int options : new int[]{-1, 0, TYPE_VIDEO}) {
            String body = searchFields(query, options);
            assertFalse(body.contains("\\'")); // Android's JSON parser also accepts this invalid JSON escape.
            JSONObject parsed = new JSONObject(body);
            assertEquals(query, parsed.getString("query"));
            assertEquals(options == TYPE_VIDEO, parsed.has("params"));
        }
    }

    @Test public void singleFiltersKeepTheirOriginalParameters() throws Exception {
        assertEquals("EgQIARAB", searchParams(UPLOAD_DATE_LAST_HOUR));
        assertEquals("EgQIAhAB", searchParams(UPLOAD_DATE_TODAY));
        assertEquals("EgQIAxAB", searchParams(UPLOAD_DATE_THIS_WEEK));
        assertEquals("EgQIBBAB", searchParams(UPLOAD_DATE_THIS_MONTH));
        assertEquals("EgQIBRAB", searchParams(UPLOAD_DATE_THIS_YEAR));
        assertEquals("EgQQARgB", searchParams(DURATION_UNDER_4));
        assertEquals("EgQQARgD", searchParams(DURATION_BETWEEN_4_20));
        assertEquals("EgQQARgC", searchParams(DURATION_OVER_20));
        assertEquals("EgIQAQ%3D%3D", searchParams(TYPE_VIDEO));
        assertEquals("EgIQAg%3D%3D", searchParams(TYPE_CHANNEL));
        assertEquals("EgIQAw%3D%3D", searchParams(TYPE_PLAYLIST));
        assertEquals("EgIQBA%3D%3D", searchParams(TYPE_MOVIE));
        assertEquals("EgJAAQ%3D%3D", searchParams(FEATURE_LIVE));
        assertEquals("EgJwAQ%3D%3D", searchParams(FEATURE_4K));
        assertEquals("EgPIAQE%3D", searchParams(FEATURE_HDR));
        assertEquals("CAI%3D", searchParams(SORT_BY_UPLOAD_DATE));
        assertEquals("CAMSAhAB", searchParams(SORT_BY_VIEW_COUNT));
        assertEquals("CAESAhAB", searchParams(SORT_BY_RATING));
    }

    @Test public void typeAndFeatureSelectionsAreIndependent() throws Exception {
        assertEquals("EgQIAhAB", searchParams(UPLOAD_DATE_TODAY | TYPE_VIDEO));
        assertEquals("CAMSAhAD", searchParams(TYPE_PLAYLIST | SORT_BY_VIEW_COUNT));
        assertEquals("EgRAAXAB", searchParams(FEATURE_LIVE | FEATURE_4K));
        assertEquals("EgVwAcgBAQ%3D%3D", searchParams(FEATURE_4K | FEATURE_HDR));
        assertEquals("EgVAAcgBAQ%3D%3D", searchParams(FEATURE_LIVE | FEATURE_HDR));
        assertEquals("EgdAAXAByAEB", searchParams(FEATURE_LIVE | FEATURE_HDR | FEATURE_4K));
    }

    @Test public void sortingRetainsWeekAndDuration() throws Exception {
        assertEquals("EgYIAxABGAM%3D", searchParams(UPLOAD_DATE_THIS_WEEK | DURATION_BETWEEN_4_20));
        assertEquals("CAISBggDEAEYAQ%3D%3D", searchParams(UPLOAD_DATE_THIS_WEEK | DURATION_UNDER_4 | SORT_BY_UPLOAD_DATE));
        assertEquals("CAMSBggDEAEYAw%3D%3D", searchParams(UPLOAD_DATE_THIS_WEEK | DURATION_BETWEEN_4_20 | SORT_BY_VIEW_COUNT));
        assertEquals("CAESBggDEAEYAg%3D%3D", searchParams(UPLOAD_DATE_THIS_WEEK | DURATION_OVER_20 | SORT_BY_RATING));
    }
}
