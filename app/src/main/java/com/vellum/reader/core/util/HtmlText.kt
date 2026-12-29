package com.vellum.reader.core.util

import org.jsoup.Jsoup

/** Strips HTML markup and decodes entities from catalogue descriptions. */
object HtmlText {
    fun clean(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var text: String = raw
        repeat(2) {
            text = Jsoup.parse(text).text().trim()
        }
        return text.takeIf { it.isNotBlank() }
    }
}
