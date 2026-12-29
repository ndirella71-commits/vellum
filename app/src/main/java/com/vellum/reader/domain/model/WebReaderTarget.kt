package com.vellum.reader.domain.model

/** A request to open the in-app provider reader (minted inside Vellum, never a browser). */
data class WebReaderTarget(
    val url: String,
    val title: String,
    val bookId: String?,
)
