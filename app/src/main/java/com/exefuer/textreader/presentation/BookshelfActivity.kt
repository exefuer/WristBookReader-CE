package com.exefuer.textreader.presentation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.Book
import com.exefuer.textreader.data.BookRepository
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.presentation.theme.ColorSchemeIds
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme

class BookshelfActivity : ComponentActivity() {
    private var colorSchemeKey by mutableStateOf(ColorSchemeIds.DEFAULT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
        setContent { BookshelfScreen(colorSchemeKey = colorSchemeKey) }
    }

    override fun onResume() {
        super.onResume()
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookshelfScreen(colorSchemeKey: String = ColorSchemeIds.DEFAULT) {
    val context = LocalContext.current
    var books by remember { mutableStateOf(BookRepository.list(context)) }
    var pendingAction by remember { mutableStateOf<Book?>(null) }

    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    腕上小纸条Theme(colorSchemeKey = colorSchemeKey) {
        AppScaffold {
            ScreenScaffold(scrollState = listState) { contentPadding ->
                TransformingLazyColumn(contentPadding = contentPadding, state = listState) {
                    item {
                        ListHeader(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                        ) { Text("我的小说") }
                    }

                    if (books.isEmpty()) {
                        item {
                            Text(
                                text = "书架为空\n去「打开文档」添加",
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            )
                        }
                    } else {
                        val snapshot = books
                        snapshot.forEach { book ->
                            item {
                                val hasProgress = book.lastChapterTitle != null
                                val subtitle = if (hasProgress) {
                                    "上次读到：${book.lastChapterTitle}"
                                } else "尚未阅读"

                                Card(
                                    onClick = {
                                        // 点击直接进入目录（章节列表），而非直接阅读
                                        context.startActivity(
                                            Intent(context, BookActivity::class.java).apply {
                                                putExtra(EXTRA_DOCUMENT_URI, book.uri)
                                            }
                                        )
                                        (context as? ComponentActivity)?.finish()
                                    },
                                    onLongClick = { pendingAction = book },
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .transformedHeight(this, transformationSpec),
                                    transformation = SurfaceTransformation(transformationSpec),
                                ) {
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                        Text(
                                            text = book.title,
                                            maxLines = 1,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        Text(
                                            text = subtitle,
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            pendingAction?.let { target ->
                AlertDialog(
                    visible = true,
                    onDismissRequest = { pendingAction = null },
                    confirmButton = {
                        AlertDialogDefaults.ConfirmButton(onClick = { pendingAction = null }) {
                            Text("关闭")
                        }
                    },
                    title = { Text(target.title) },
                    content = {
                        item {
                            Button(
                                onClick = {
                                    context.startActivity(
                                        Intent(context, BookActivity::class.java).apply {
                                            putExtra(EXTRA_DOCUMENT_URI, target.uri)
                                        }
                                    )
                                    pendingAction = null
                                    (context as? ComponentActivity)?.finish()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("查看目录") }
                        }
                        item {
                            Button(
                                onClick = {
                                    BookRepository.remove(context, target.id)
                                    books = BookRepository.list(context)
                                    pendingAction = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("移除书籍") }
                        }
                    },
                )
            }
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun BookshelfPreview() { BookshelfScreen() }
