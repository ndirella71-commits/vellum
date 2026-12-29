package com.vellum.reader.domain.model

data class SummarySection(
    val title: String,
    val body: String,
    val isQuote: Boolean = false,
)

/** Splits a summary into the horizontally paged sections shown on the summary card. */
fun Summary.sections(): List<SummarySection> {
    val paragraphs = body.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
    val result = mutableListOf<SummarySection>()
    val overview = buildString {
        if (headline.isNotBlank()) {
            append(headline)
            append("\n\n")
        }
        append(paragraphs.firstOrNull().orEmpty())
    }.trim()
    if (overview.isNotEmpty()) result += SummarySection("Summary", overview)
    if (paragraphs.size > 1) {
        result += SummarySection("Deep dive", paragraphs.drop(1).joinToString("\n\n"))
    }
    if (quote.isNotBlank()) {
        result += SummarySection("Key quote", quote, isQuote = true)
    }
    return result
}

/** Direct in-app reading links for the built-in public-domain summaries (Project Gutenberg HTML). */
object SummaryLinks {
    private val gutenbergIds: Map<String, Int> = mapOf(
        "meditations" to 2680,
        "art-of-war" to 132,
        "walden" to 205,
        "the-republic" to 1497,
        "the-prince" to 1232,
        "great-gatsby" to 64317,
        "pride-and-prejudice" to 1342,
        "moby-dick" to 2701,
        "frankenstein" to 84,
        "the-odyssey" to 1727,
    )

    fun gutenbergId(summaryId: String): Int? = gutenbergIds[summaryId]

    fun readUrl(summaryId: String): String? {
        val id = gutenbergIds[summaryId] ?: return null
        return "https://www.gutenberg.org/cache/epub/$id/pg$id-images.html"
    }
}
