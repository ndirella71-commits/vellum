package com.vellum.reader.ui.screens.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.data.importfile.reader.CbzReaderEngine
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.ReaderFont
import com.vellum.reader.domain.model.ReaderFormat
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.theme.ManropeFamily
import com.vellum.reader.ui.theme.PlayfairFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.roundToInt

@Composable
fun ReaderScreen(
    container: AppContainer,
    bookId: String,
    onBack: () -> Unit,
) {
    val viewModel: ReaderViewModel = viewModel(
        key = "reader-$bookId",
        factory = viewModelFactory {
            initializer {
                ReaderViewModel(
                    bookId = bookId,
                    libraryRepository = container.libraryRepository,
                    settingsRepository = container.readerSettingsRepository,
                    engineRegistry = container.readerEngineRegistry,
                    statsRepository = container.statsRepository,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = state.settings.theme.palette()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        when {
            state.loading -> LoadingView(palette)
            state.error != null -> MessageView(
                title = "Can't open this book",
                message = state.error.orEmpty(),
                palette = palette,
                onBack = onBack,
            )
            state.unsupportedFormat != null -> MessageView(
                title = "Format not supported yet",
                message = "${state.unsupportedFormat} files can be imported and stored, but in-app reading is available for EPUB, PDF, TXT and CBZ.",
                palette = palette,
                onBack = onBack,
            )
            state.document != null -> {
                val document = state.document!!
                when (document.format) {
                    ReaderFormat.PDF -> PageReaderScreen(
                        state = state,
                        viewModel = viewModel,
                        palette = palette,
                        onBack = onBack,
                        pageCount = document.pageCount ?: 0,
                        kind = PageKind.Pdf,
                    )
                    ReaderFormat.CBZ -> PageReaderScreen(
                        state = state,
                        viewModel = viewModel,
                        palette = palette,
                        onBack = onBack,
                        pageCount = document.pageCount ?: 0,
                        kind = PageKind.Cbz,
                    )
                    else -> TextReaderScreen(
                        state = state,
                        viewModel = viewModel,
                        palette = palette,
                        onBack = onBack,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingView(palette: ReaderPalette) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = palette.accent)
    }
}

@Composable
private fun MessageView(
    title: String,
    message: String,
    palette: ReaderPalette,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = palette.text)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.muted,
            modifier = Modifier.padding(top = 10.dp, bottom = 20.dp),
        )
        GhostButton(text = "Back", onClick = onBack)
    }
}

private data class ReaderItem(
    val chapterIndex: Int,
    val chapterTitle: String,
    val text: String,
    val isHeading: Boolean,
)

@Composable
private fun TextReaderScreen(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    palette: ReaderPalette,
    onBack: () -> Unit,
) {
    val document = state.document ?: return
    val settings = state.settings
    val items = remember(document) {
        buildList {
            document.chapters.forEachIndexed { chapterIndex, chapter ->
                add(ReaderItem(chapterIndex, chapter.title, chapter.title, true))
                chapter.paragraphs.forEach { paragraph ->
                    add(ReaderItem(chapterIndex, chapter.title, paragraph, false))
                }
            }
        }
    }
    val chapterStarts = remember(items) {
        val map = mutableMapOf<Int, Int>()
        items.forEachIndexed { index, item -> if (item.isHeading) map[item.chapterIndex] = index }
        map
    }
    val listState = rememberLazyListState()
    var showSettings by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var restored by remember(document) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(document, state.progress) {
        if (!restored && state.progress != null) {
            val position = state.progress.position?.removePrefix("item:")?.toIntOrNull() ?: 0
            if (position > 0) {
                listState.scrollToItem(position.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
            }
            restored = true
        }
    }

    val percent by remember(items, listState) {
        derivedStateOf {
            if (items.isEmpty()) 0f else ((listState.firstVisibleItemIndex + 1).toFloat() / items.size).coerceIn(0f, 1f)
        }
    }
    val currentChapter by remember(items, listState) {
        derivedStateOf {
            val index = listState.firstVisibleItemIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            items.getOrNull(index)?.chapterIndex ?: 0
        }
    }

    LaunchedEffect(listState, items.size) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collectLatest { index ->
                delay(350)
                val progress = if (items.isEmpty()) 0f else ((index + 1).toFloat() / items.size).coerceIn(0f, 1f)
                viewModel.saveProgress(index, items.size, progress, "item:$index")
            }
    }

    Column(Modifier.fillMaxSize()) {
        ReaderTopBar(
            title = document.title,
            percent = percent,
            saved = state.saved,
            palette = palette,
            onBack = onBack,
            onToggleSaved = viewModel::toggleSaved,
            onSettings = { showSettings = true },
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = settings.margins.dp,
                    vertical = 20.dp,
                ),
            ) {
                itemsIndexed(items) { index, item ->
                    if (item.isHeading) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = if (settings.fontFamily == ReaderFont.Serif) PlayfairFamily else ManropeFamily,
                                fontSize = (settings.fontSize + 8).sp,
                                lineHeight = ((settings.fontSize + 8) * 1.25f).sp,
                            ),
                            color = palette.text,
                            modifier = Modifier.padding(
                                top = if (index == 0) 0.dp else 28.dp,
                                bottom = 12.dp,
                            ),
                        )
                    } else {
                        Text(
                            text = item.text,
                            style = TextStyle(
                                fontFamily = if (settings.fontFamily == ReaderFont.Serif) PlayfairFamily else ManropeFamily,
                                fontSize = settings.fontSize.sp,
                                lineHeight = (settings.fontSize * settings.lineHeight).sp,
                                color = palette.text,
                            ),
                            modifier = Modifier.padding(bottom = (settings.fontSize * 0.7f).dp),
                        )
                    }
                }
            }
            PaperTextureOverlay(
                texture = settings.paperTexture,
                modifier = Modifier.matchParentSize(),
            )
            if (settings.pageCurvature) {
                PageCurvatureOverlay(modifier = Modifier.matchParentSize())
            }
        }
        ReaderBottomBar(
            chapterTitle = document.chapters.getOrNull(currentChapter)?.title ?: document.title,
            palette = palette,
            onToc = { showToc = true },
            onSettings = { showSettings = true },
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(
            settings = settings,
            onFontSize = viewModel::setFontSize,
            onLineHeight = viewModel::setLineHeight,
            onFontFamily = viewModel::setFontFamily,
            onTheme = viewModel::setTheme,
            onMargins = viewModel::setMargins,
            onPaperTexture = viewModel::setPaperTexture,
            onPageCurvature = viewModel::setPageCurvature,
            onDismiss = { showSettings = false },
        )
    }
    if (showToc) {
        ReaderTocSheet(
            chapters = document.chapters,
            palette = palette,
            onSelect = { chapterIndex ->
                showToc = false
                val target = chapterStarts[chapterIndex] ?: 0
                scope.launch { listState.scrollToItem(target) }
            },
            onDismiss = { showToc = false },
        )
    }
}

private enum class PageKind { Pdf, Cbz }

@Composable
private fun PageReaderScreen(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    palette: ReaderPalette,
    onBack: () -> Unit,
    pageCount: Int,
    kind: PageKind,
) {
    val document = state.document ?: return
    if (pageCount <= 0) {
        MessageView(
            title = "Empty document",
            message = "This file has no pages.",
            palette = palette,
            onBack = onBack,
        )
        return
    }
    val initialPage = remember(document) {
        state.progress?.position?.removePrefix("page:")?.toIntOrNull()?.coerceIn(0, pageCount - 1) ?: 0
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
    val scope = rememberCoroutineScope()
    val percent by remember(pagerState, pageCount) {
        derivedStateOf { (pagerState.currentPage + 1).toFloat() / pageCount }
    }

    LaunchedEffect(pagerState, pageCount) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collectLatest { page ->
                viewModel.saveProgress(page, pageCount, (page + 1).toFloat() / pageCount, "page:$page")
            }
    }

    Column(Modifier.fillMaxSize()) {
        ReaderTopBar(
            title = document.title,
            percent = percent,
            saved = state.saved,
            palette = palette,
            onBack = onBack,
            onToggleSaved = viewModel::toggleSaved,
            onSettings = {},
        )
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            when (kind) {
                PageKind.Pdf -> PdfPage(
                    path = document.localPath,
                    pageIndex = page,
                    modifier = Modifier.fillMaxSize(),
                )
                PageKind.Cbz -> CbzPage(
                    path = document.localPath,
                    pageIndex = page,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface.copy(alpha = 0.96f))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                    }
                },
                enabled = pagerState.currentPage > 0,
            ) {
                Text(
                    text = "Previous",
                    color = if (pagerState.currentPage > 0) palette.accent else palette.muted,
                )
            }
            Text(
                text = "${pagerState.currentPage + 1} / $pageCount",
                style = MaterialTheme.typography.labelMedium,
                color = palette.text,
            )
            TextButton(
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pageCount - 1))
                    }
                },
                enabled = pagerState.currentPage < pageCount - 1,
            ) {
                Text(
                    text = "Next",
                    color = if (pagerState.currentPage < pageCount - 1) palette.accent else palette.muted,
                )
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    percent: Float,
    saved: Boolean,
    palette: ReaderPalette,
    onBack: () -> Unit,
    onToggleSaved: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface.copy(alpha = 0.96f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                tint = palette.text,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${(percent * 100).roundToInt()}% read",
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
        }
        IconButton(onClick = onToggleSaved) {
            Icon(
                imageVector = if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                contentDescription = "Save book",
                tint = if (saved) palette.accent else palette.text,
            )
        }
        IconButton(onClick = onSettings) {
            Icon(
                imageVector = Icons.Outlined.TextFields,
                contentDescription = "Reading settings",
                tint = palette.text,
            )
        }
    }
}

@Composable
private fun ReaderBottomBar(
    chapterTitle: String,
    palette: ReaderPalette,
    onToc: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface.copy(alpha = 0.96f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = chapterTitle,
            style = MaterialTheme.typography.labelSmall,
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onToc) {
            Text("Contents", color = palette.accent, style = MaterialTheme.typography.labelMedium)
        }
        TextButton(onClick = onSettings) {
            Text("Aa", color = palette.accent, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun PdfPage(
    path: String,
    pageIndex: Int,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, pageIndex) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        renderer.openPage(pageIndex).use { page ->
                            val scale = 2
                            val rendered = Bitmap.createBitmap(
                                page.width * scale,
                                page.height * scale,
                                Bitmap.Config.ARGB_8888,
                            )
                            rendered.eraseColor(android.graphics.Color.WHITE)
                            page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            rendered
                        }
                    }
                }
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier.background(Color(0xFF1A1A1A)),
        contentAlignment = Alignment.Center,
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CircularProgressIndicator(color = Color(0xFFD9B36C))
        }
    }
}

@Composable
private fun CbzPage(
    path: String,
    pageIndex: Int,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, pageIndex) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val entries = CbzReaderEngine.imageEntries(path)
                val entryName = entries.getOrNull(pageIndex) ?: return@runCatching null
                ZipFile(path).use { zip ->
                    val entry = zip.getEntry(entryName) ?: return@use null
                    zip.getInputStream(entry).use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier.background(Color(0xFF0A0A0A)),
        contentAlignment = Alignment.Center,
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CircularProgressIndicator(color = Color(0xFFD9B36C))
        }
    }
}
