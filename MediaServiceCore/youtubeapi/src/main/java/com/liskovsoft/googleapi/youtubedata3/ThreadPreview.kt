package com.liskovsoft.googleapi.youtubedata3

data class ThreadPreview(val items: List<Entry>?) {
    data class Entry(val statistics: Statistics?)
    data class Statistics(val commentCount: Long?)
    val total get() = items?.firstOrNull()?.statistics?.commentCount
}
