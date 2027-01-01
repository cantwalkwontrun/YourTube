package com.liskovsoft.youtubeapi.search.v2

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup
import com.liskovsoft.sharedutils.prefs.GlobalPreferences
import com.liskovsoft.youtubeapi.search.SearchTagStorage
import com.liskovsoft.youtubeapi.search.SearchPrivacy
import com.liskovsoft.youtubeapi.search.SearchTagStorage.clear
import com.liskovsoft.youtubeapi.search.SearchTagStorage.saveTag

/** Retrieves search pages and suggestions for the newer client. */
internal object SearchService2Wrapper: SearchService2() {
    override fun getSearch(searchText: String?, options: Int): List<MediaGroup>? {
        if (SearchPrivacy.historyEnabled()) saveTagIfNeeded(searchText)

        return super.getSearch(searchText, options)
    }

    override fun getSearchTags(searchText: String?): List<String>? {
        if (!SearchPrivacy.allowSuggestions(searchText)) return emptyList()
        val result = super.getSearchTags(searchText)

        if (result == null || result.isEmpty()) {
            return getTagsIfNeeded()
        }

        return result
    }

    override fun clearSearchHistory() {
        clear()
    }

    override fun removeTag(tag: String?) {
        SearchTagStorage.removeTag(tag)
    }

    private fun getTagsIfNeeded(): List<String>? {
        if (GlobalPreferences.sInstance != null) {
            return SearchTagStorage.tags
        }

        return null
    }

    private fun saveTagIfNeeded(searchText: String?) {
        if (GlobalPreferences.sInstance != null) {
            saveTag(searchText)
        }
    }
}