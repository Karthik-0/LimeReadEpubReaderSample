package com.example.epubreader.ui.reader

import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

fun chapterTitleFromLocator(locatorJson: String): String {
    val locator = runCatching {
        Locator.fromJSON(JSONObject(locatorJson))
    }.getOrNull()

    val title = locator?.title?.trim()
    if (!title.isNullOrBlank()) return title

    return locator?.href?.toString()?.substringAfterLast('/')?.ifBlank { "Unknown chapter" }
        ?: "Unknown chapter"
}
