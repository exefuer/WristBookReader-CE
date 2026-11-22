package com.exefuer.textreader.presentation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.R
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.presentation.theme.ColorSchemeIds
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme
import kotlinx.coroutines.delay

private const val ITEM_STAGGER_MS = 70L
private const val ITEM_ANIM_MS = 240

private data class MenuItem(
    val label: String,
    val iconRes: Int,
    val onClick: () -> Unit,
)

class MenuActivity : ComponentActivity() {
    private var colorSchemeKey by mutableStateOf(ColorSchemeIds.DEFAULT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
        setContent {
            MenuScreen(colorSchemeKey = colorSchemeKey, onClose = { finish() })
        }
    }

    override fun onResume() {
        super.onResume()
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
    }
}

@Composable
fun MenuScreen(
    colorSchemeKey: String = ColorSchemeIds.DEFAULT,
    onClose: () -> Unit = {},
) {
    val context = LocalContext.current

    val filesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val uriString = result.data?.getStringExtra(EXTRA_PICKED_FILE_URI)
            if (!uriString.isNullOrBlank()) {
                context.startActivity(
                    Intent(context, MainActivity::class.java).apply {
                        putExtra(EXTRA_DOCUMENT_URI, uriString)
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            }
        }
    }

    val menuItems = listOf(
        MenuItem(
            label = "打开文档",
            iconRes = R.drawable.file_open,
            onClick = { filesPicker.launch(Intent(context, FilesActivity::class.java)) },
        ),
        MenuItem(
            label = "我的小说",
            iconRes = R.drawable.book_shelf,
            onClick = { context.startActivity(Intent(context, BookshelfActivity::class.java)) },
        ),
        MenuItem(
            label = "显示设置",
            iconRes = R.drawable.display_settings,
            onClick = { context.startActivity(Intent(context, DisplaySettingsActivity::class.java)) },
        ),
        MenuItem(
            label = "文件传输",
            iconRes = R.drawable.file_download,
            onClick = { context.startActivity(Intent(context, FileTransferActivity::class.java)) },
        ),
    )

    // 上滑返回：向上拖动累计超过阈值即关闭本页，回到 MainActivity
    val swipeThresholdPx = with(LocalDensity.current) { 80.dp.toPx() }

    腕上小纸条Theme(colorSchemeKey = colorSchemeKey) {
        AppScaffold {
            val listState = rememberTransformingLazyColumnState()
            val transformationSpec = rememberTransformationSpec()

            ScreenScaffold(
                scrollState = listState,
                edgeButton = {
                    EdgeButton(
                        onClick = { context.startActivity(Intent(context, AboutActivity::class.java)) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) { Text("关于") }
                },
            ) { contentPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            var dragAccum = 0f
                            detectVerticalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onVerticalDrag = { _, dragAmount -> dragAccum += dragAmount },
                                onDragEnd = {
                                    if (dragAccum <= -swipeThresholdPx) onClose()
                                    dragAccum = 0f
                                },
                                onDragCancel = { dragAccum = 0f },
                            )
                        },
                ) {
                    TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
                        item {
                            ListHeader(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec),
                                transformation = SurfaceTransformation(transformationSpec),
                            ) { Text("菜单") }
                        }
                        items(menuItems.size) { index ->
                            val item = menuItems[index]

                            // 从上到下逐项出现的铺砖块式入场动画
                            var shown by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                delay(index * ITEM_STAGGER_MS)
                                shown = true
                            }
                            val alpha by animateFloatAsState(
                                targetValue = if (shown) 1f else 0f,
                                animationSpec = tween(ITEM_ANIM_MS),
                            )
                            val offsetY by animateFloatAsState(
                                targetValue = if (shown) 0f else -48f,
                                animationSpec = tween(ITEM_ANIM_MS),
                            )

                            Button(
                                onClick = item.onClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec)
                                    .graphicsLayer {
                                        this.alpha = alpha
                                        translationY = offsetY
                                    },
                                transformation = SurfaceTransformation(transformationSpec),
                                icon = {
                                    Icon(
                                        painter = painterResource(id = item.iconRes),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                },
                            ) { Text(item.label) }
                        }
                    }
                }
            }
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun MenuPreview() { MenuScreen() }
