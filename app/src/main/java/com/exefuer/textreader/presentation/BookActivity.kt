package com.exefuer.textreader.presentation

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.BOOK_TYPE_EPUB
import com.exefuer.textreader.data.ChapterParser
import com.exefuer.textreader.data.CoverCache
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.data.EpubParser
import com.exefuer.textreader.data.bookTypeOf
import com.exefuer.textreader.presentation.theme.ColorSchemeIds
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BookActivity : ComponentActivity() {
    private var colorSchemeKey by mutableStateOf(ColorSchemeIds.DEFAULT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
        // 本页面 exported（腕启小组件要跨应用启动它），所以只接受文件类 URI，
        // 避免任意应用用 intent://、android.resource:// 之类的 scheme 把这里当通道。
        val documentUri = intent?.getStringExtra(EXTRA_DOCUMENT_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let { Uri.parse(it) }
            ?.takeIf { it.scheme == "file" || it.scheme == "content" }
        if (documentUri == null) {
            finish()
            return
        }
        setContent {
            BookScreen(
                documentUri = documentUri,
                colorSchemeKey = colorSchemeKey,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
    }
}

@Composable
fun BookScreen(
    documentUri: Uri,
    colorSchemeKey: String = ColorSchemeIds.DEFAULT,
) {
    val context = LocalContext.current

    var chapters by remember { mutableStateOf<List<ChapterParser.Chapter>>(emptyList()) }
    var bookTitle by remember(documentUri) { mutableStateOf(fileNameOf(documentUri)) }
    var bookAuthor by remember(documentUri) { mutableStateOf<String?>(null) }
    var coverBitmap by remember(documentUri) { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(documentUri) {
        loading = true
        error = null
        val uriKey = documentUri.toString()
        val isEpub = bookTypeOf(documentUri) == BOOK_TYPE_EPUB

        // 封面优先读缓存，命中则即刻显示，无需等 EPUB 解析完成
        var coverBytes = if (isEpub) CoverCache.load(context, uriKey) else null
        coverBytes?.let {
            coverBitmap = BitmapFactory.decodeByteArray(it, 0, it.size)
        }

        try {
            if (isEpub) {
                val epub = withContext(Dispatchers.IO) { EpubParser.parse(context, documentUri) }
                if (epub == null) {
                    error = "无法读取文档"
                } else {
                    if (epub.title.isNotBlank()) bookTitle = epub.title
                    bookAuthor = epub.author
                    chapters = epub.chapters
                    if (coverBytes == null) {
                        epub.coverBytes?.let { bytes ->
                            coverBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            CoverCache.save(context, uriKey, bytes)
                        }
                    }
                }
            } else {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(documentUri)
                        ?.bufferedReader()?.use { it.readText() }
                }
                if (text == null) {
                    error = "无法读取文档"
                } else {
                    chapters = withContext(Dispatchers.Default) { ChapterParser.parse(text) }
                }
            }
        } catch (e: Exception) {
            error = e.message ?: "读取失败"
        } finally {
            loading = false
        }
    }

    腕上小纸条Theme(colorSchemeKey = colorSchemeKey) {
        AppScaffold {
            val listState = rememberScalingLazyListState()
            ScreenScaffold(scrollState = listState) { contentPadding ->
                ScalingLazyColumn(
                    state = listState,
                    contentPadding = contentPadding,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item { ListHeader { Text(bookTitle) } }

                    bookAuthor?.let { author ->
                        item {
                            Text(
                                text = author,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    coverBitmap?.let { bmp ->
                        item {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                        }
                    }

                    when {
                        loading -> item { Text("解析中…", Modifier.fillMaxWidth()) }
                        error != null -> item { Text("错误：$error", Modifier.fillMaxWidth()) }
                        chapters.isEmpty() -> {
                            item {
                                Text(
                                    text = "未识别到章节\n从头开始阅读",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            item {
                                Button(
                                    onClick = {
                                        context.startActivity(
                                            Intent(context, MainActivity::class.java).apply {
                                                putExtra(EXTRA_DOCUMENT_URI, documentUri.toString())
                                                putExtra(EXTRA_START_OFFSET, 0)
                                                addFlags(
                                                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                            or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                                )
                                            }
                                        )
                                        (context as? ComponentActivity)?.finish()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("从头阅读") }
                            }
                        }
                        else -> {
                            var lastVolume: String? = null
                            chapters.forEachIndexed { idx, ch ->
                                val vol = ch.volumeTitle
                                if (vol != null && vol != lastVolume) {
                                    item(key = "vol_${idx}") {
                                        Text(
                                            text = vol,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    lastVolume = vol
                                }
                                item(key = "ch_$idx") {
                                    Button(
                                        onClick = {
                                            context.startActivity(
                                                Intent(context, MainActivity::class.java).apply {
                                                    putExtra(EXTRA_DOCUMENT_URI, documentUri.toString())
                                                    putExtra(EXTRA_START_OFFSET, ch.startOffset)
                                                    addFlags(
                                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                                or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                                    )
                                                }
                                            )
                                            (context as? ComponentActivity)?.finish()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(ch.title, maxLines = 1) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun fileNameOf(uri: Uri): String =
    uri.lastPathSegment
        ?.substringAfterLast('/')
        ?.substringBeforeLast('.')
        ?.takeIf { it.isNotBlank() }
        ?: "目录"

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun BookPreview() { BookScreen(documentUri = Uri.parse("content://preview")) }
