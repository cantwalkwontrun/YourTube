package com.liskovsoft.googleapi.youtubedata3

/** Holds the video statistics used to display the comment count. */
data class ThreadPreview(val items: List<Entry>?) {
    data class Entry(val statistics: Statistics?)
    data class Statistics(val commentCount: Long?)
    val total get() = items?.firstOrNull()?.statistics?.commentCount
}
