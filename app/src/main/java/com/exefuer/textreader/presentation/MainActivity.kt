package com.exefuer.textreader.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.BOOK_TYPE_EPUB
import com.exefuer.textreader.data.BookRepository
import com.exefuer.textreader.data.ChapterParser
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.data.EpubParser
import com.exefuer.textreader.data.ReadingStateStore
import com.exefuer.textreader.data.bookTypeOf
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val CHARS_PER_CHUNK = 300
private const val INITIAL_CHUNKS = 10
private const val LOAD_BATCH = 10
private const val PREFETCH_THRESHOLD = 3
private const val SAVE_INTERVAL_MS = 500L

const val EXTRA_DOCUMENT_URI = "com.exefuer.textreader.extra.DOCUMENT_URI"
const val EXTRA_START_OFFSET = "com.exefuer.textreader.extra.START_OFFSET"

private data class Chunk(val text: String, val startOffset: Int)

private data class LoadedDocument(
    val text: String,
    val chapters: List<ChapterParser.Chapter>,
    val title: String,
)

class MainActivity : ComponentActivity() {
    private var documentUri by mutableStateOf<Uri?>(null)
    private var startOffset by mutableStateOf<Int?>(null)
    private var displaySettings by mutableStateOf(DisplaySettingsStore.Settings())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val restoredUri = intent?.getStringExtra(EXTRA_DOCUMENT_URI)
            ?: ReadingStateStore.lastUri(this)
        documentUri = restoredUri?.let(Uri::parse)
        // 仅在首次创建（如从章节列表点开某章）时采用章节偏移；
        // 进程被杀后从最近任务重开、或因配置变化重建时，忽略原始 intent，
        // 交给 ReadingStateStore 恢复实时进度
        startOffset = if (savedInstanceState == null) {
            intent?.getIntExtra(EXTRA_START_OFFSET, -1)?.takeIf { it >= 0 }
        } else {
            null
        }
        displaySettings = DisplaySettingsStore.load(this)
        setContent {
            ReaderScreen(
                documentUri = documentUri,
                startOffset = startOffset,
                displaySettings = displaySettings,
                onDocumentSelected = {
                    documentUri = it
                    startOffset = null
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        displaySettings = DisplaySettingsStore.load(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_DOCUMENT_URI)?.let { documentUri = Uri.parse(it) }
        startOffset = intent.getIntExtra(EXTRA_START_OFFSET, -1).takeIf { it >= 0 }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    documentUri: Uri?,
    startOffset: Int?,
    displaySettings: DisplaySettingsStore.Settings,
    onDocumentSelected: (Uri) -> Unit,
) {
    val context = LocalContext.current

    val filesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data
                ?.getStringExtra(EXTRA_PICKED_FILE_URI)
                ?.let { onDocumentSelected(Uri.parse(it)) }
        }
    }

    var chunks by remember { mutableStateOf<List<Chunk>>(emptyList()) }
    var chapters by remember { mutableStateOf<List<ChapterParser.Chapter>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedCount by remember(documentUri) { mutableIntStateOf(0) }

    var restoreComplete by remember(documentUri, startOffset) { mutableStateOf(false) }

    // 顶部弧形时间：默认隐藏，轻触切换显示
    var timeVisible by remember { mutableStateOf(false) }

    val onContentTap: () -> Unit = {
        timeVisible = !timeVisible
    }
    val onLongPress: () -> Unit = {
        context.openMenu()
    }

    val listState: LazyListState = remember(documentUri) { LazyListState() }
    val focusRequester = remember(documentUri) { FocusRequester() }

    val chunksState = rememberUpdatedState(chunks)
    val chaptersState = rememberUpdatedState(chapters)
    val loadedCountState = rememberUpdatedState(loadedCount)
    val restoreCompleteState = rememberUpdatedState(restoreComplete)

    // ── 加载 + 恢复 ──
    LaunchedEffect(documentUri, startOffset) {
        val uri = documentUri
        if (uri == null) {
            chunks = emptyList()
            chapters = emptyList()
            error = null
            loadedCount = 0
            loading = false
            restoreComplete = false
            return@LaunchedEffect
        }

        loading = true
        error = null
        restoreComplete = false
        chunks = emptyList()
        chapters = emptyList()
        loadedCount = 0

        try {
            val loaded = withContext(Dispatchers.IO) {
                if (bookTypeOf(uri) == BOOK_TYPE_EPUB) {
                    val epub = EpubParser.parse(context, uri)
                    epub?.let { LoadedDocument(it.fullText, it.chapters, it.title) }
                } else {
                    val text = context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()
                        ?.use { it.readText() }
                    text?.let { LoadedDocument(it, ChapterParser.parse(it), titleOf(uri)) }
                }
            }
            if (loaded == null) {
                error = "无法读取文档"
                chunks = emptyList()
                chapters = emptyList()
            } else {
                val parsedChunks = withContext(Dispatchers.Default) {
                    chunkTextWithOffsets(loaded.text, CHARS_PER_CHUNK)
                }
                chunks = parsedChunks
                chapters = loaded.chapters
                withContext(Dispatchers.IO) {
                    BookRepository.upsert(context, uri, loaded.title, bookTypeOf(uri))
                }
            }
        } catch (e: Exception) {
            error = e.message ?: "读取失败"
            chunks = emptyList()
            chapters = emptyList()
        } finally {
            loading = false
        }

        if (chunks.isEmpty()) {
            restoreComplete = true
        } else {
            val allChunks = chunks
            val allChapters = chapters
            val targetIndex: Int
            val targetOffset: Int

            val saved = ReadingStateStore.load(context)
                ?.takeIf { it.uri == uri.toString() }

            if (startOffset != null) {
                // 点击的那一章（按字符偏移定位）
                val clickedChapter = allChapters.firstOrNull {
                    startOffset >= it.startOffset && startOffset < it.endOffset
                }
                // 上次实时位置所在 chunk 的字符偏移
                val savedChunkIdx = (saved?.index ?: 0) - 1
                val savedCharOffset = if (savedChunkIdx in allChunks.indices) {
                    allChunks[savedChunkIdx].startOffset
                } else -1

                if (saved != null && clickedChapter != null &&
                    savedCharOffset >= clickedChapter.startOffset &&
                    savedCharOffset < clickedChapter.endOffset
                ) {
                    // 点的正是上次所在章节：恢复到章内精确位置
                    targetIndex = saved.index.coerceIn(0, allChunks.size)
                    targetOffset = saved.offset
                } else {
                    // 其他章节：跳到章首
                    val chunkIdx = allChunks.indexOfLast { it.startOffset <= startOffset }
                        .coerceAtLeast(0)
                    targetIndex = chunkIdx + 1
                    targetOffset = 0
                }
            } else {
                targetIndex = (saved?.index ?: 0).coerceIn(0, allChunks.size)
                targetOffset = saved?.offset ?: 0
            }

            loadedCount = (targetIndex + 30)
                .coerceAtMost(allChunks.size)
                .coerceAtLeast(minOf(INITIAL_CHUNKS, allChunks.size))

            if (targetIndex > 0) {
                withTimeoutOrNull(3_000L) {
                    snapshotFlow { listState.layoutInfo.totalItemsCount }
                        .first { it > targetIndex }
                }
            }

            try {
                listState.scrollToItem(targetIndex, targetOffset)
            } catch (_: Exception) { }

            var ok = abs(listState.firstVisibleItemIndex - targetIndex) <= 2
            var retry = 0
            while (!ok && retry < 2) {
                delay(60)
                try {
                    listState.scrollToItem(targetIndex, targetOffset)
                } catch (_: Exception) { }
                ok = abs(listState.firstVisibleItemIndex - targetIndex) <= 2
                retry++
            }

            restoreComplete = true
        }
    }

    // ── 增量加载 ──
    LaunchedEffect(listState, documentUri) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { lastVisible ->
            val current = loadedCountState.value
            val total = chunksState.value.size
            if (lastVisible >= current - PREFETCH_THRESHOLD && current < total) {
                loadedCount = minOf(current + LOAD_BATCH, total)
            }
        }
    }

    // ── 保存进度 ──
    LaunchedEffect(listState, documentUri, restoreComplete) {
        val uri = documentUri?.toString() ?: return@LaunchedEffect
        if (!restoreComplete) return@LaunchedEffect
        delay(300)
        while (isActive) {
            val index = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            val allChunks = chunksState.value
            val allChapters = chaptersState.value
            val chunkIdx = (index - 1).coerceAtLeast(0)
            val chapter = if (chunkIdx < allChunks.size) {
                val charOffset = allChunks[chunkIdx].startOffset
                allChapters.lastOrNull { it.startOffset <= charOffset }
            } else null
            withContext(Dispatchers.IO) {
                ReadingStateStore.save(context, uri, index, offset)
                documentUri?.let {
                    BookRepository.updateReadingPosition(
                        context = context,
                        uri = it,
                        chapterTitle = chapter?.title,
                        chapterOffset = chapter?.startOffset ?: 0,
                    )
                }
            }
            delay(SAVE_INTERVAL_MS)
        }
    }

    // ── ON_PAUSE 兜底 ──
    val lifecycleOwner =    LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, documentUri) {
        val uriString = documentUri?.toString()
        if (uriString == null) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE && restoreCompleteState.value) {
                    val index = listState.firstVisibleItemIndex
                    val offset = listState.firstVisibleItemScrollOffset
                    val allChunks = chunksState.value
                    val allChapters = chaptersState.value
                    val chunkIdx = (index - 1).coerceAtLeast(0)
                    val chapter = if (chunkIdx < allChunks.size) {
                        val charOffset = allChunks[chunkIdx].startOffset
                        allChapters.lastOrNull { it.startOffset <= charOffset }
                    } else null
                    ReadingStateStore.save(context, uriString, index, offset)
                    documentUri?.let {
                        BookRepository.updateReadingPosition(
                            context = context,
                            uri = it,
                            chapterTitle = chapter?.title,
                            chapterOffset = chapter?.startOffset ?: 0,
                        )
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val headerText = remember(documentUri) {
        documentUri?.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "阅读"
    }

    val bodyColor = remember(displaySettings.textColor) { Color(displaySettings.textColor) }
    val bodyFontFamily = remember(displaySettings.fontFamilyKey) {
        fontFamilyForKey(displaySettings.fontFamilyKey)
    }
    val bodyFontSize = remember(displaySettings.fontSizeSp) { displaySettings.fontSizeSp.sp }

    val bodyLetterSpacing = remember(displaySettings.fontSizeSp) {
        (displaySettings.fontSizeSp * 0.05f).coerceAtLeast(0.5f).sp
    }
    val bodyLineHeight = remember(displaySettings.fontSizeSp) {
        (displaySettings.fontSizeSp * 1.6f).sp
    }

    val backgroundColor = remember(displaySettings.backgroundColor) {
        Color(displaySettings.backgroundColor)
    }

    腕上小纸条Theme(colorSchemeKey = displaySettings.colorSchemeKey) {
        AppScaffold {
            ScreenScaffold(
                timeText = { if (timeVisible) TimeText() },
            ) { contentPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = contentPadding,
                        modifier = Modifier
                            .fillMaxSize()
                            .requestFocusOnHierarchyActive()
                            .rotaryScrollable(
                                behavior = RotaryScrollableDefaults.behavior(listState),
                                focusRequester = focusRequester,
                            ),
                    ) {
                        item {
                            ListHeader {
                                Text(
                                    text = headerText,
                                    color = bodyColor,
                                    fontFamily = bodyFontFamily,
                                )
                            }
                        }

                        when {
                            documentUri == null && !loading -> {
                                item {
                                    Text(
                                        text = "点击选择文档，长按进入菜单",
                                        color = bodyColor,
                                        fontFamily = bodyFontFamily,
                                        fontSize = bodyFontSize,
                                        letterSpacing = bodyLetterSpacing,
                                        lineHeight = bodyLineHeight,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    filesPicker.launch(
                                                        Intent(context, FilesActivity::class.java)
                                                    )
                                                },
                                                onLongClick = onLongPress,
                                            ),
                                    )
                                }
                            }
                            loading -> {
                                item {
                                    Text(
                                        text = "加载中…",
                                        color = bodyColor,
                                        fontFamily = bodyFontFamily,
                                        fontSize = bodyFontSize,
                                        lineHeight = bodyLineHeight,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            error != null -> {
                                item {
                                    Text(
                                        text = "读取失败：$error\n点击重新选择",
                                        color = bodyColor,
                                        fontFamily = bodyFontFamily,
                                        fontSize = bodyFontSize,
                                        letterSpacing = bodyLetterSpacing,
                                        lineHeight = bodyLineHeight,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    filesPicker.launch(
                                                        Intent(context, FilesActivity::class.java)
                                                    )
                                                },
                                                onLongClick = onLongPress,
                                            ),
                                    )
                                }
                            }
                            chunks.isEmpty() -> {
                                item {
                                    Text(
                                        text = "加载中…",
                                        color = bodyColor,
                                        fontFamily = bodyFontFamily,
                                        fontSize = bodyFontSize,
                                        lineHeight = bodyLineHeight,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            else -> {
                                val count = minOf(loadedCount, chunks.size)
                                items(count, key = { it }) { index ->
                                    ChunkItem(
                                        text = chunks[index].text,
                                        color = bodyColor,
                                        fontFamily = bodyFontFamily,
                                        fontSize = bodyFontSize,
                                        letterSpacing = bodyLetterSpacing,
                                        lineHeight = bodyLineHeight,
                                        onClick = onContentTap,
                                        onLongClick = onLongPress,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChunkItem(
    text: String,
    color: Color,
    fontFamily: FontFamily,
    fontSize: TextUnit,
    letterSpacing: TextUnit,
    lineHeight: TextUnit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Text(
        text = text,
        color = color,
        fontFamily = fontFamily,
        fontSize = fontSize,
        letterSpacing = letterSpacing,
        lineHeight = lineHeight,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    )
}

private fun Context.openMenu() {
    startActivity(Intent(this, MenuActivity::class.java))
}

private fun titleOf(uri: Uri): String =
    uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
        ?.takeIf { it.isNotBlank() } ?: "未命名"

private fun chunkTextWithOffsets(text: String, maxChars: Int): List<Chunk> {
    val normalized = text.replace("\r\n", "\n")
    val result = mutableListOf<Chunk>()
    val length = normalized.length
    var pos = 0
    while (pos < length) {
        val sep = normalized.indexOf("\n\n", pos)
        val end = if (sep == -1) length else sep

        var start = pos
        while (start < end && normalized[start].isWhitespace()) start++
        var stop = end
        while (stop > start && normalized[stop - 1].isWhitespace()) stop--

        var offset = start
        while (offset < stop) {
            val take = minOf(maxChars, stop - offset)
            result.add(Chunk(normalized.substring(offset, offset + take), offset))
            offset += take
        }

        if (sep == -1) break
        pos = sep + 2
    }
    return result
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun DefaultPreview() {
    ReaderScreen(
        documentUri = null,
        startOffset = null,
        displaySettings = DisplaySettingsStore.Settings(),
        onDocumentSelected = {},
    )
}