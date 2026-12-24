package com.liskovsoft.youtubeapi.search;

import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;
import org.json.JSONObject;

public class SearchApiHelper {
    private static final String CONTINUATION_SEARCH = "\"continuation\":\"%s\"";

    public static String getSearchQuery(String searchText) {
        return getSearchQuery(searchText, -1);
    }

    public static String getSearchQuery(String searchText, int options) {
        return PostDataHelper.createQueryTV(searchFields(searchText, options));
    }

    /**
     * Get data param for the next search
     * @param nextPageKey SearchResult#getNextPageKey()
     * @return data param
     */
    public static String getContinuationQuery(String nextPageKey) {
        String continuation = String.format(CONTINUATION_SEARCH, nextPageKey);
        return PostDataHelper.createQueryTV(continuation);
    }

    private static String searchFields(String searchText, int options) {
        String query = "\"query\":" + JSONObject.quote(searchText);
        String params = SearchFilterHelper.toParams(options);
        return params == null ? query : query + ",\"params\":" + JSONObject.quote(params);
    }
}
