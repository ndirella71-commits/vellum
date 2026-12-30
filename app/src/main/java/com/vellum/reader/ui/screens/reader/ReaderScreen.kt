package com.vellum.reader.ui.screens.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vellum.reader.data.importfile.reader.CbzReaderEngine
import com.vellum.reader.di.AppContainer
import com.vellum.reader.domain.model.Bookmark
import com.vellum.reader.domain.model.ReaderFont
import com.vellum.reader.domain.model.ReaderFormat
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.theme.ReaderSansFamily
import com.vellum.reader.ui.theme.ReaderSerifFamily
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

    // Every reader surface (page text, header, toolbar, dialogs) inherits the active theme's
    // text colour; nothing is left to the app-wide dark colour scheme.
    CompositionLocalProvider(
        LocalContentColor provides palette.text,
        LocalTextStyle provides TextStyle(color = palette.text),
    ) {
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

private sealed interface ReaderBlock {
    data class Heading(val chapterIndex: Int, val label: String, val title: String) : ReaderBlock
    data class Paragraph(
        val text: String,
        val continued: Boolean = false,
        val chapterIndex: Int = 0,
    ) : ReaderBlock
}

private data class ReaderPage(val blocks: List<ReaderBlock>)

@Composable
private fun TextReaderScreen(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    palette: ReaderPalette,
    onBack: () -> Unit,
) {
    val document = state.document ?: return
    val settings = state.settings
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var showSettings by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showJump by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(true) }
    var restored by remember(document) { mutableStateOf(false) }
    var pages by remember { mutableStateOf<List<ReaderPage>>(emptyList()) }
    var zoom by remember { mutableStateOf(1f) }
    var appliedZoom by remember { mutableStateOf(1f) }
    var topChromePx by remember { mutableStateOf(0) }
    var bottomChromePx by remember { mutableStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    // Chrome (header, page controls, progress, toolbar) hides itself after a short idle period
    // and can be toggled with a single tap on the page.
    LaunchedEffect(chromeVisible, pagerState.currentPage, pages.size) {
        if (chromeVisible) {
            delay(3500)
            chromeVisible = false
        }
    }
    // Pinch zoom updates the percentage live; re-pagination happens after the gesture settles.
    LaunchedEffect(zoom) {
        delay(160)
        appliedZoom = zoom
    }

    val blocks = remember(document) {
        buildList {
            val multiChapter = document.chapters.size > 1
            document.chapters.forEachIndexed { index, chapter ->
                val paragraphs = chapter.paragraphs
                var start = 0
                // Only real headings that exist in the book itself become headings.
                if (multiChapter && chapter.hasHeading && chapter.title.isNotBlank()) {
                    val title = chapter.title.trim()
                    add(ReaderBlock.Heading(index, "", title))
                    if (paragraphs.firstOrNull()?.trim().equals(title, ignoreCase = true)) start = 1
                }
                for (i in start until paragraphs.size) {
                    add(ReaderBlock.Paragraph(paragraphs[i], chapterIndex = index))
                }
            }
        }
    }
    val family = if (settings.fontFamily == ReaderFont.Serif) ReaderSerifFamily else ReaderSansFamily
    // Rebuilt every composition so a theme change can never leave a stale text colour behind.
    val zoomedFontSize = settings.fontSize * appliedZoom
    val bodyStyle = TextStyle(
        fontFamily = family,
        fontSize = zoomedFontSize.sp,
        lineHeight = (zoomedFontSize * settings.lineHeight).sp,
        textAlign = TextAlign.Justify,
        textIndent = TextIndent(firstLine = 1.5.em),
        color = palette.text,
    )
    val labelStyle = TextStyle(
        fontFamily = family,
        fontSize = (16f * appliedZoom).sp,
        lineHeight = (20f * appliedZoom).sp,
        color = palette.accent,
        textAlign = TextAlign.Center,
    )
    val titleStyle = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.SemiBold,
        fontSize = ((settings.fontSize + 9f) * appliedZoom).sp,
        lineHeight = ((settings.fontSize + 9f) * appliedZoom * 1.2f).sp,
        textAlign = TextAlign.Center,
        color = palette.text,
    )
    val paragraphGap = (settings.fontSize * appliedZoom * 0.9f).dp
    val headingTopGap = 28.dp
    val headingGap = 16.dp
    val headingLabelGap = 8.dp

    val chapterPages = remember(pages) {
        val map = mutableMapOf<Int, Int>()
        pages.forEachIndexed { pageIndex, page ->
            page.blocks.forEach { block ->
                val chapterIndex = when (block) {
                    is ReaderBlock.Heading -> block.chapterIndex
                    is ReaderBlock.Paragraph -> block.chapterIndex
                }
                if (!map.containsKey(chapterIndex)) map[chapterIndex] = pageIndex
            }
        }
        map
    }

    val topPad = with(density) { topChromePx.toDp() }
    val bottomPad = with(density) { bottomChromePx.toDp() }
    Box(Modifier.fillMaxSize()) {
        // The page area keeps the exact same size whether chrome is visible or hidden, so the
        // pagination never reflows or jerks the current line when the UI auto-hides.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPad, bottom = bottomPad),
        ) {
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            val marginsPx = with(density) { settings.margins.dp.toPx() }
            val textWidthPx = (widthPx - 2 * marginsPx).toInt().coerceAtLeast(1)
            val computed = remember(blocks, bodyStyle, labelStyle, titleStyle, textWidthPx, heightPx, measurer) {
                paginate(
                    blocks = blocks,
                    bodyStyle = bodyStyle,
                    labelStyle = labelStyle,
                    titleStyle = titleStyle,
                    measurer = measurer,
                    widthPx = textWidthPx,
                    heightPx = heightPx,
                    paragraphGapPx = with(density) { paragraphGap.toPx() },
                    headingTopGapPx = with(density) { headingTopGap.toPx() },
                    headingGapPx = with(density) { headingGap.toPx() },
                    headingLabelGapPx = with(density) { headingLabelGap.toPx() },
                )
            }
            LaunchedEffect(computed) {
                pages = computed
            }
            LaunchedEffect(computed, state.progress) {
                if (!restored && computed.isNotEmpty() && state.progress != null) {
                    val saved = state.progress.position?.removePrefix("page:")?.toIntOrNull()
                        ?.coerceIn(0, computed.size - 1) ?: 0
                    if (saved > 0) pagerState.scrollToPage(saved)
                    restored = true
                }
            }
            LaunchedEffect(pagerState, computed.size) {
                snapshotFlow { pagerState.currentPage }
                    .distinctUntilChanged()
                    .collectLatest { page ->
                        if (computed.isNotEmpty()) {
                            val clamped = page.coerceIn(0, computed.size - 1)
                            viewModel.saveProgress(
                                currentPage = clamped,
                                totalPages = computed.size,
                                percent = (clamped + 1).toFloat() / computed.size,
                                position = "page:$clamped",
                            )
                        }
                    }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { chromeVisible = !chromeVisible }
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            zoom = (zoom * zoomChange).coerceIn(READER_MIN_TEXT_ZOOM, READER_MAX_TEXT_ZOOM)
                        }
                    },
            ) { pageIndex ->
                val page = computed.getOrNull(pageIndex) ?: return@HorizontalPager
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = settings.margins.dp),
                ) {
                    page.blocks.forEach { block ->
                        when (block) {
                            is ReaderBlock.Heading -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = headingTopGap, bottom = headingGap),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    if (block.label.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(1.dp)
                                                    .background(palette.accent.copy(alpha = 0.6f)),
                                            )
                                            Text(
                                                text = block.label,
                                                style = labelStyle,
                                                modifier = Modifier.padding(horizontal = 18.dp),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(1.dp)
                                                    .background(palette.accent.copy(alpha = 0.6f)),
                                            )
                                        }
                                        Spacer(Modifier.height(headingLabelGap))
                                    }
                                    Text(text = block.title, style = titleStyle, color = palette.text)
                                }
                            }
                            is ReaderBlock.Paragraph -> {
                                Text(
                                    text = block.text,
                                    style = bodyStyle.copy(
                                        textIndent = if (block.continued) TextIndent.None else TextIndent(firstLine = 1.5.em),
                                    ),
                                    color = palette.text,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = paragraphGap),
                                )
                            }
                        }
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
        val pageCount = pages.size
        val currentPage = pagerState.currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        val percent = if (pageCount == 0) 0f else (currentPage + 1).toFloat() / pageCount
        val currentChapterTitle = remember(pages, currentPage, document) {
            val chapterIndex = pages.getOrNull(currentPage)?.blocks?.lastOrNull()?.let { block ->
                when (block) {
                    is ReaderBlock.Heading -> block.chapterIndex
                    is ReaderBlock.Paragraph -> block.chapterIndex
                }
            }
            chapterIndex?.let { document.chapters.getOrNull(it)?.title } ?: document.title
        }
        val minutesLeft = remember(pages, currentPage) {
            val words = pages.drop(currentPage).sumOf { page ->
                page.blocks.sumOf { block ->
                    when (block) {
                        is ReaderBlock.Paragraph -> block.text.count { it == ' ' } + 1
                        is ReaderBlock.Heading -> 0
                    }
                }
            }
            (words / 230).coerceAtLeast(1)
        }
        AnimatedVisibility(
            visible = chromeVisible,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { bottomChromePx = it.size.height },
            ) {
                Column {
                    ReaderZoomControls(
                        zoom = zoom,
                        minZoom = READER_MIN_TEXT_ZOOM,
                        maxZoom = READER_MAX_TEXT_ZOOM,
                        palette = palette,
                        onZoomChange = { zoom = it },
                    )
                    ReaderPageControls(
                        currentPage = currentPage,
                        pageCount = pageCount,
                        bookmarked = state.bookmarks.any { it.pageIndex == currentPage },
                        palette = palette,
                        onPrev = {
                            if (currentPage > 0) scope.launch { pagerState.animateScrollToPage(currentPage - 1) }
                        },
                        onNext = {
                            if (currentPage < pageCount - 1) scope.launch { pagerState.animateScrollToPage(currentPage + 1) }
                        },
                        onJump = { showJump = true },
                        onToggleBookmark = { viewModel.toggleBookmark(currentPage, currentChapterTitle) },
                        onBookmarks = { showBookmarks = true },
                    )
                    ReaderProgress(
                        fraction = percent,
                        position = if (pageCount == 0) "…" else "Page ${currentPage + 1} / $pageCount",
                        minutesLeft = minutesLeft,
                        palette = palette,
                        onSeek = { target ->
                            if (pageCount > 0) {
                                scope.launch {
                                    pagerState.scrollToPage((target * (pageCount - 1)).roundToInt().coerceIn(0, pageCount - 1))
                                }
                            }
                        },
                    )
                    ReaderToolbar(settings, palette, viewModel) { showSettings = true }
                }
            }
        }
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { topChromePx = it.size.height },
            ) {
                ReaderHeader(
                    title = state.book?.title ?: document.title,
                    author = state.book?.authors?.firstOrNull() ?: document.author,
                    coverUrl = state.book?.coverUrl,
                    saved = state.saved,
                    palette = palette,
                    onBack = onBack,
                    onToggleSaved = viewModel::toggleSaved,
                    onToc = { showToc = true },
                    onMore = { showSettings = true },
                )
            }
        }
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
                val target = chapterPages[chapterIndex] ?: 0
                scope.launch { pagerState.scrollToPage(target) }
            },
            onDismiss = { showToc = false },
        )
    }
    if (showJump) {
        JumpToPageDialog(
            pageCount = pages.size,
            palette = palette,
            onDismiss = { showJump = false },
            onGo = { target ->
                showJump = false
                scope.launch { pagerState.scrollToPage(target.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) }
            },
        )
    }
    if (showBookmarks) {
        ReaderBookmarksSheet(
            bookmarks = state.bookmarks,
            palette = palette,
            onSelect = { bookmark ->
                showBookmarks = false
                scope.launch { pagerState.scrollToPage(bookmark.pageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) }
            },
            onDelete = { bookmark -> viewModel.removeBookmark(bookmark.id) },
            onDismiss = { showBookmarks = false },
        )
    }
}

/**
 * Breaks the whole document into pages using the same text styles the reader renders with.
 * Each paragraph chunk is measured with the exact style it is drawn with (first chunk keeps the
 * indent, continuation chunks do not), so the next page starts on the exact next line.
 */
private fun paginate(
    blocks: List<ReaderBlock>,
    bodyStyle: TextStyle,
    labelStyle: TextStyle,
    titleStyle: TextStyle,
    measurer: TextMeasurer,
    widthPx: Int,
    heightPx: Int,
    paragraphGapPx: Float,
    headingTopGapPx: Float,
    headingGapPx: Float,
    headingLabelGapPx: Float,
): List<ReaderPage> {
    if (widthPx <= 0 || heightPx <= 0) return listOf(ReaderPage(emptyList()))
    val pages = mutableListOf<MutableList<ReaderBlock>>()
    var current = mutableListOf<ReaderBlock>()
    var used = 0f

    fun flush() {
        if (current.isNotEmpty()) {
            pages.add(current)
            current = mutableListOf()
        }
        used = 0f
    }

    for (block in blocks) {
        when (block) {
            is ReaderBlock.Heading -> {
                val labelHeight = if (block.label.isNotBlank()) {
                    measurer.measure(
                        AnnotatedString(block.label),
                        labelStyle,
                        constraints = Constraints(maxWidth = widthPx),
                    ).size.height + headingLabelGapPx
                } else {
                    0f
                }
                val titleHeight = measurer.measure(
                    AnnotatedString(block.title),
                    titleStyle,
                    constraints = Constraints(maxWidth = widthPx),
                ).size.height.toFloat()
                val blockHeight = headingTopGapPx + labelHeight + titleHeight + headingGapPx
                if (used > 0f && used + blockHeight > heightPx) flush()
                current.add(block)
                used += blockHeight
            }
            is ReaderBlock.Paragraph -> {
                var remainingText = block.text.trim()
                var firstChunk = true
                while (remainingText.isNotEmpty()) {
                    val style = if (firstChunk) bodyStyle else bodyStyle.copy(textIndent = TextIndent.None)
                    val layout = measurer.measure(
                        AnnotatedString(remainingText),
                        style,
                        constraints = Constraints(maxWidth = widthPx),
                    )
                    val lineCount = layout.lineCount
                    if (lineCount == 0) break
                    val remaining = heightPx - used
                    var lineEnd = 0
                    var consumed = 0f
                    while (lineEnd < lineCount) {
                        val lineHeight = layout.getLineBottom(lineEnd) - layout.getLineTop(lineEnd)
                        if (consumed + lineHeight + paragraphGapPx > remaining) break
                        consumed += lineHeight
                        lineEnd++
                    }
                    if (lineEnd == 0) {
                        if (current.isNotEmpty()) {
                            flush()
                            continue
                        }
                        lineEnd = 1
                        consumed = layout.getLineBottom(0) - layout.getLineTop(0)
                    }
                    val endChar = layout.getLineEnd(lineEnd - 1)
                    val chunk = remainingText.substring(0, endChar).trimEnd()
                    if (chunk.isNotBlank()) {
                        current.add(
                            ReaderBlock.Paragraph(
                                text = chunk,
                                continued = !firstChunk,
                                chapterIndex = block.chapterIndex,
                            ),
                        )
                    }
                    used += consumed + paragraphGapPx
                    remainingText = remainingText.substring(endChar).trimStart()
                    firstChunk = false
                    if (remainingText.isNotEmpty()) flush()
                }
            }
        }
    }
    if (current.isNotEmpty()) pages.add(current)
    if (pages.isEmpty()) pages.add(mutableListOf())
    return pages.map { ReaderPage(it.toList()) }
}

@Composable
private fun ReaderPageControls(
    currentPage: Int,
    pageCount: Int,
    bookmarked: Boolean,
    palette: ReaderPalette,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onJump: () -> Unit,
    onToggleBookmark: () -> Unit,
    onBookmarks: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrev, enabled = currentPage > 0) {
            Icon(
                imageVector = Icons.Outlined.ChevronLeft,
                contentDescription = "Previous page",
                tint = if (currentPage > 0) palette.text else palette.muted.copy(alpha = 0.4f),
            )
        }
        TextButton(onClick = onJump, enabled = pageCount > 0, modifier = Modifier.weight(1f)) {
            Text(
                text = if (pageCount == 0) "…" else "Page ${currentPage + 1} / $pageCount",
                color = palette.accent,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        IconButton(onClick = onNext, enabled = currentPage < pageCount - 1) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Next page",
                tint = if (currentPage < pageCount - 1) palette.text else palette.muted.copy(alpha = 0.4f),
            )
        }
        IconButton(onClick = onToggleBookmark, enabled = pageCount > 0) {
            Icon(
                imageVector = if (bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
                contentDescription = if (bookmarked) "Remove page bookmark" else "Bookmark this page",
                tint = if (bookmarked) palette.accent else palette.text,
            )
        }
        IconButton(onClick = onBookmarks) {
            Icon(
                imageVector = Icons.Outlined.Bookmarks,
                contentDescription = "Bookmarks",
                tint = palette.text,
            )
        }
    }
}

@Composable
private fun JumpToPageDialog(
    pageCount: Int,
    palette: ReaderPalette,
    onDismiss: () -> Unit,
    onGo: (Int) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = {
            Text("Go to page", style = MaterialTheme.typography.titleLarge, color = palette.text)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a page between 1 and $pageCount.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { value ->
                        input = value.filter { it.isDigit() }
                        error = null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.muted,
                        focusedTextColor = palette.text,
                        unfocusedTextColor = palette.text,
                        cursorColor = palette.accent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { message ->
                    Text(message, style = MaterialTheme.typography.labelSmall, color = Color(0xFFE07A6A))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val page = input.toIntOrNull()
                    if (page == null || page < 1 || page > pageCount) {
                        error = "Enter a number between 1 and $pageCount."
                    } else {
                        onGo(page - 1)
                    }
                },
            ) {
                Text("Go", color = palette.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.muted)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderBookmarksSheet(
    bookmarks: List<Bookmark>,
    palette: ReaderPalette,
    onSelect: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        contentColor = palette.text,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text("Bookmarks", style = MaterialTheme.typography.titleLarge, color = palette.text)
            Spacer(Modifier.height(8.dp))
            if (bookmarks.isEmpty()) {
                Text(
                    text = "No page bookmarks yet. Tap the bookmark icon under the page to add one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(bookmarks, key = { it.id }) { bookmark ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(bookmark) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Page ${bookmark.pageIndex + 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.text,
                                )
                                if (bookmark.label.isNotBlank()) {
                                    Text(
                                        text = bookmark.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = { onDelete(bookmark) }) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Delete bookmark",
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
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
    var showJump by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(true) }
    var zoom by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    var topChromePx by remember { mutableStateOf(0) }
    var bottomChromePx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val percent by remember(pagerState, pageCount) {
        derivedStateOf { (pagerState.currentPage + 1).toFloat() / pageCount }
    }

    fun clampOffset(candidate: Offset, scale: Float): Offset {
        val maxX = ((scale - 1f) * pageSize.width / 2f).coerceAtLeast(0f)
        val maxY = ((scale - 1f) * pageSize.height / 2f).coerceAtLeast(0f)
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }

    // Same chrome behaviour as the text reader: auto-hide, single tap toggles.
    LaunchedEffect(chromeVisible, pagerState.currentPage) {
        if (chromeVisible) {
            delay(3500)
            chromeVisible = false
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        offset = Offset.Zero
    }

    LaunchedEffect(pagerState, pageCount) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collectLatest { page ->
                viewModel.saveProgress(page, pageCount, (page + 1).toFloat() / pageCount, "page:$page")
            }
    }

    val topPad = with(density) { topChromePx.toDp() }
    val bottomPad = with(density) { bottomChromePx.toDp() }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = zoom <= 1.001f,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPad, bottom = bottomPad)
                .onSizeChanged { pageSize = it }
                .pointerInput(Unit) {
                    detectTapGestures { chromeVisible = !chromeVisible }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        val newZoom = (zoom * zoomChange).coerceIn(READER_MIN_PAGE_ZOOM, READER_MAX_PAGE_ZOOM)
                        zoom = newZoom
                        offset = if (newZoom > 1.001f) clampOffset(offset + pan, newZoom) else Offset.Zero
                    }
                },
        ) { page ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentAlignment = Alignment.Center,
            ) {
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
        }
        AnimatedVisibility(
            visible = chromeVisible,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { bottomChromePx = it.size.height },
            ) {
                Column {
                    ReaderZoomControls(
                        zoom = zoom,
                        minZoom = READER_MIN_PAGE_ZOOM,
                        maxZoom = READER_MAX_PAGE_ZOOM,
                        palette = palette,
                        step = 0.25f,
                        onZoomChange = { newZoom ->
                            zoom = newZoom
                            offset = if (newZoom > 1.001f) clampOffset(offset, newZoom) else Offset.Zero
                        },
                    )
                    ReaderPageControls(
                        currentPage = pagerState.currentPage,
                        pageCount = pageCount,
                        bookmarked = state.bookmarks.any { it.pageIndex == pagerState.currentPage },
                        palette = palette,
                        onPrev = {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            }
                        },
                        onNext = {
                            if (pagerState.currentPage < pageCount - 1) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        },
                        onJump = { showJump = true },
                        onToggleBookmark = {
                            viewModel.toggleBookmark(pagerState.currentPage, "Page ${pagerState.currentPage + 1}")
                        },
                        onBookmarks = { showBookmarks = true },
                    )
                    ReaderProgress(
                        fraction = percent,
                        position = "Page ${pagerState.currentPage + 1} / $pageCount",
                        minutesLeft = null,
                        palette = palette,
                        onSeek = { target ->
                            scope.launch {
                                pagerState.scrollToPage((target * (pageCount - 1)).roundToInt().coerceIn(0, pageCount - 1))
                            }
                        },
                    )
                    ReaderToolbar(state.settings, palette, viewModel) { showSettings = true }
                }
            }
        }
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { topChromePx = it.size.height },
            ) {
                ReaderHeader(
                    title = state.book?.title ?: document.title,
                    author = state.book?.authors?.firstOrNull() ?: document.author,
                    coverUrl = state.book?.coverUrl,
                    saved = state.saved,
                    palette = palette,
                    onBack = onBack,
                    onToggleSaved = viewModel::toggleSaved,
                    onToc = null,
                    onMore = { showSettings = true },
                )
            }
        }
    }

    if (showSettings) {
        ReaderSettingsSheet(
            settings = state.settings,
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
    if (showJump) {
        JumpToPageDialog(
            pageCount = pageCount,
            palette = palette,
            onDismiss = { showJump = false },
            onGo = { target ->
                showJump = false
                scope.launch { pagerState.scrollToPage(target.coerceIn(0, pageCount - 1)) }
            },
        )
    }
    if (showBookmarks) {
        ReaderBookmarksSheet(
            bookmarks = state.bookmarks,
            palette = palette,
            onSelect = { bookmark ->
                showBookmarks = false
                scope.launch { pagerState.scrollToPage(bookmark.pageIndex.coerceIn(0, pageCount - 1)) }
            },
            onDelete = { bookmark -> viewModel.removeBookmark(bookmark.id) },
            onDismiss = { showBookmarks = false },
        )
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
