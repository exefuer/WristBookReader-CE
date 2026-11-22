package com.exefuer.textreader.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.presentation.theme.ColorSchemeIds
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme

private const val INTRO_TEXT =
    "腕上小纸条是一款为 Wear OS 打造的轻量阅读器，支持本地文件导入、书架管理与阅读进度记忆，让你在手腕上随时翻几页。"

class AboutActivity : ComponentActivity() {
    private var colorSchemeKey by mutableStateOf(ColorSchemeIds.DEFAULT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
        setContent { AboutScreen(colorSchemeKey = colorSchemeKey) }
    }

    override fun onResume() {
        super.onResume()
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
    }
}

@Composable
fun AboutScreen(colorSchemeKey: String = ColorSchemeIds.DEFAULT) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: ""
    }
    val iconBitmap = remember {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName)
                .toBitmap(width = 192, height = 192)
        }.getOrNull()
    }

    腕上小纸条Theme(colorSchemeKey = colorSchemeKey) {
        AppScaffold {
            val listState = rememberScalingLazyListState()
            // 移除了 positionIndicator 适配
            ScreenScaffold(scrollState = listState) { contentPadding ->
                ScalingLazyColumn(
                    state = listState,
                    contentPadding = contentPadding,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // 图标
                    item {
                        iconBitmap?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)),
                            )
                        }
                    }

                    // 应用名称：跟随主题色（primary）
                    item {
                        Text(
                            text = "腕上小纸条 CE版",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // 版本号：跟随次色调（secondary）
                    if (versionName.isNotBlank()) {
                        item {
                            Text(
                                text = "版本 $versionName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    // 软件简介卡片
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                // ★ 修改点：背景色改为 secondaryContainer，使其跟随后台主题变色
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(16.dp)
                        ) {
                            Column {
                                Text(
                                    text = "软件简介",
                                    style = MaterialTheme.typography.titleMedium,
                                    // ★ 修改点：文字颜色使用 onSecondaryContainer 保证对比度
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                Text(
                                    text = INTRO_TEXT,
                                    style = MaterialTheme.typography.bodyMedium,
                                    // ★ 修改点：文字颜色使用 onSecondaryContainer
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    lineHeight = 22.sp,
                                )
                                Text(
                                    text = "\nPS: 本应用与原「腕上小纸条」无关、与 luern0313 无关",
                                    style = MaterialTheme.typography.labelMedium,
                                    // ★ 修改点：副文本稍微降低透明度
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                    lineHeight = 18.sp,
                                )
                            }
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
fun AboutPreview() { AboutScreen() }