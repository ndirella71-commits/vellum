package com.vellum.reader.ui.screens.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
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
import com.vellum.reader.domain.model.ReaderFont
import com.vellum.reader.domain.model.ReaderFormat
import com.vellum.reader.ui.components.GhostButton
import com.vellum.reader.ui.theme.ManropeFamily
import com.vellum.reader.ui.theme.PlayfairFamily
import kotlinx.coroutines.Dispatchers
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

private sealed interface ReaderBlock {
    data class Heading(val chapterIndex: Int, val label: String, val title: String) : ReaderBlock
    data class Paragraph(val text: String, val continued: Boolean = false) : ReaderBlock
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
    var restored by remember(document) { mutableStateOf(false) }
    var pages by remember { mutableStateOf<List<ReaderPage>>(emptyList()) }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    val blocks = remember(document) {
        buildList {
            val multiChapter = document.chapters.size > 1
            document.chapters.forEachIndexed { index, chapter ->
                if (multiChapter) {
                    add(ReaderBlock.Heading(index, "Chapter ${index + 1}", chapter.title))
                } else {
                    add(ReaderBlock.Heading(0, "", document.title))
                }
                chapter.paragraphs.forEach { add(ReaderBlock.Paragraph(it)) }
            }
        }
    }
    val family = if (settings.fontFamily == ReaderFont.Serif) PlayfairFamily else ManropeFamily
    val bodyStyle = remember(settings, family, palette) {
        TextStyle(
            fontFamily = family,
            fontSize = settings.fontSize.sp,
            lineHeight = (settings.fontSize * settings.lineHeight).sp,
            textAlign = TextAlign.Justify,
            textIndent = TextIndent(firstLine = 1.5.em),
            color = palette.text,
        )
    }
    val labelStyle = remember(family, palette) {
        TextStyle(
            fontFamily = family,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            color = palette.accent,
            textAlign = TextAlign.Center,
        )
    }
    val titleStyle = remember(settings, family, palette) {
        TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = (settings.fontSize + 9).sp,
            lineHeight = ((settings.fontSize + 9) * 1.2f).sp,
            textAlign = TextAlign.Center,
            color = palette.text,
        )
    }
    val paragraphGap = (settings.fontSize * 0.9f).dp
    val headingTopGap = 28.dp
    val headingGap = 16.dp
    val headingLabelGap = 8.dp

    val chapterPages = remember(pages) {
        val map = mutableMapOf<Int, Int>()
        pages.forEachIndexed { pageIndex, page ->
            page.blocks.filterIsInstance<ReaderBlock.Heading>().forEach { heading ->
                if (!map.containsKey(heading.chapterIndex)) map[heading.chapterIndex] = pageIndex
            }
        }
        map
    }

    Column(Modifier.fillMaxSize()) {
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
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            val computed = remember(blocks, bodyStyle, labelStyle, titleStyle, widthPx, heightPx, measurer) {
                paginate(
                    blocks = blocks,
                    bodyStyle = bodyStyle,
                    labelStyle = labelStyle,
                    titleStyle = titleStyle,
                    measurer = measurer,
                    widthPx = widthPx,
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
                    .pointerInput(computed.size) {
                        detectTapGestures { offset ->
                            if (offset.x < size.width * 0.3f) {
                                if (pagerState.currentPage > 0) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                }
                            } else if (offset.x > size.width * 0.7f) {
                                if (pagerState.currentPage < computed.size - 1) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                }
                            }
                        }
                    },
            ) { pageIndex ->
                val page = computed.getOrNull(pageIndex) ?: return@HorizontalPager
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = settings.margins.dp)
                        .padding(top = 8.dp, bottom = 4.dp),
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
                                    Text(text = block.title, style = titleStyle)
                                }
                            }
                            is ReaderBlock.Paragraph -> {
                                Text(
                                    text = block.text,
                                    style = bodyStyle.copy(
                                        textIndent = if (block.continued) TextIndent.None else TextIndent(firstLine = 1.5.em),
                                    ),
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
}

/**
 * Breaks the whole document into pages using the same text styles the reader renders with.
 * Paragraphs are split on line boundaries so a page never cuts a line in half.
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
                current += block
                used += blockHeight
            }
            is ReaderBlock.Paragraph -> {
                val layout = measurer.measure(
                    AnnotatedString(block.text),
                    bodyStyle,
                    constraints = Constraints(maxWidth = widthPx),
                )
                val lineCount = layout.lineCount
                if (lineCount == 0) continue
                var lineStart = 0
                while (lineStart < lineCount) {
                    val remaining = heightPx - used
                    var lineEnd = lineStart
                    var consumed = 0f
                    while (lineEnd < lineCount) {
                        val lineHeight = layout.getLineBottom(lineEnd) - layout.getLineTop(lineEnd)
                        if (consumed + lineHeight + paragraphGapPx > remaining) break
                        consumed += lineHeight
                        lineEnd++
                    }
                    if (lineEnd == lineStart) {
                        if (current.isNotEmpty()) {
                            flush()
                            continue
                        }
                        lineEnd = lineStart + 1
                        consumed = layout.getLineBottom(lineStart) - layout.getLineTop(lineStart)
                    }
                    val startChar = layout.getLineStart(lineStart)
                    val endChar = layout.getLineEnd(lineEnd - 1)
                    val chunk = block.text.substring(startChar, endChar).trimEnd()
                    if (chunk.isNotBlank()) {
                        current += ReaderBlock.Paragraph(chunk, continued = lineStart > 0)
                    }
                    used += consumed + paragraphGapPx
                    lineStart = lineEnd
                    if (lineStart < lineCount) flush()
                }
            }
        }
    }
    if (current.isNotEmpty()) pages.add(current)
    if (pages.isEmpty()) pages.add(mutableListOf())
    return pages.map { ReaderPage(it.toList()) }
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
        ReaderHeader(
            title = state.book?.title ?: document.title,
            author = state.book?.authors?.firstOrNull() ?: document.author,
            coverUrl = state.book?.coverUrl,
            saved = state.saved,
            palette = palette,
            onBack = onBack,
            onToggleSaved = viewModel::toggleSaved,
            onToc = null,
            onMore = null,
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
