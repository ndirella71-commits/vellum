package com.vellum.reader.ui.screens.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Book
import com.vellum.reader.ui.screens.zlib.ZlibBookDetailScreen
import com.vellum.reader.ui.theme.VellumColors

/**
 * Routes a book to the native Z-Library detail screen when it comes from Z-Library, or to the
 * generic detail screen for every other source. No WebView is involved in either path.
 */
@Composable
fun BookDetailRoute(
    container: AppContainer,
    bookId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    onOpenWebReader: (String, String, String?) -> Unit,
    onOpenZlibLogin: () -> Unit,
) {
    val loaded by produceState<Pair<Boolean, Book?>>(initialValue = false to null, bookId) {
        val book = container.libraryRepository.getBook(bookId)
        value = true to book
    }
    val (ready, book) = loaded
    if (!ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = VellumColors.Gold)
        }
        return
    }
    if (book?.source == "zlib") {
        ZlibBookDetailScreen(
            container = container,
            bookId = bookId,
            onBack = onBack,
            onOpenReader = onOpenReader,
            onOpenLogin = onOpenZlibLogin,
            onOpenWebReader = onOpenWebReader,
        )
    } else {
        BookDetailScreen(
            container = container,
            bookId = bookId,
            onBack = onBack,
            onOpenReader = onOpenReader,
            onOpenWebReader = onOpenWebReader,
            onOpenZlibLogin = onOpenZlibLogin,
        )
    }
}
