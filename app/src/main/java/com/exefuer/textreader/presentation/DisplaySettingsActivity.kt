package com.exefuer.textreader.presentation

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ButtonDefaults // ★ 新增
import androidx.wear.compose.material3.EdgeButton       // ★ 新增
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.presentation.theme.COLOR_SCHEME_OPTIONS
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

val BG_COLOR_OPTIONS = listOf(
    0xFF1C1B1FL, 0xFF000000L, 0xFFF5E6C8L, 0xFFFFFFFFL, 0xFF0D1B2AL, 0xFF1B4332L,
)
val TEXT_COLOR_OPTIONS = listOf(
    0xFFE6E1E5L, 0xFFFFFFFFL, 0xFF000000L, 0xFF2E1F0EL, 0xFFB0E0E6L, 0xFFFFB74DL,
)
val FONT_OPTIONS: List<Pair<String, String>> = listOf(
    "default" to "默认", "serif" to "衬线", "sans" to "无衬线", "mono" to "等宽",
)

fun fontFamilyForKey(key: String): FontFamily = when (key) {
    "serif" -> FontFamily.Serif
    "sans" -> FontFamily.SansSerif
    "mono" -> FontFamily.Monospace
    "cursive" -> FontFamily.Cursive
    else -> FontFamily.Default
}

class DisplaySettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DisplaySettingsScreen(onFinish = { finish() }) }
    }
}

@Composable
fun DisplaySettingsScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(DisplaySettingsStore.load(context)) }

    var showFontSizeDialog by remember { mutableStateOf(false) }
    var showColorSchemeDialog by remember { mutableStateOf(false) }
    var inputFontSize by remember { mutableStateOf("") }

    fun update(newSettings: DisplaySettingsStore.Settings) {
        settings = newSettings
        DisplaySettingsStore.save(context, newSettings)
    }

    腕上小纸条Theme(colorSchemeKey = settings.colorSchemeKey) {
        AppScaffold {
            val listState = rememberScalingLazyListState()
            ScreenScaffold(
                scrollState = listState,
                // ★ 修改：将完成按钮移到底部边缘
                edgeButton = {
                    EdgeButton(
                        onClick = onFinish,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text("完成")
                    }
                }
            ) { contentPadding ->
                ScalingLazyColumn(
                    state = listState,
                    contentPadding = contentPadding,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { ListHeader { Text("显示设置") } }

                    // 1. 实时预览
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(settings.backgroundColor))
                                .padding(16.dp)
                        ) {
                            Text(
                                text = "预览：你好，这是一段示例文本。",
                                color = Color(settings.textColor),
                                fontSize = settings.fontSizeSp.sp,
                                fontFamily = fontFamilyForKey(settings.fontFamilyKey),
                                lineHeight = (settings.fontSizeSp * 1.5f).sp
                            )
                        }
                    }

                    // 2. 配色方案卡片
                    item {
                        val currentScheme = COLOR_SCHEME_OPTIONS.find { it.id == settings.colorSchemeKey } ?: COLOR_SCHEME_OPTIONS.first()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable {
                                    showColorSchemeDialog = true
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("配色方案", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text(currentScheme.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(currentScheme.previewColor)
                                        .border(1.dp, MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.2f), CircleShape)
                                )
                            }
                        }
                    }

                    // 3. 字号卡片
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable {
                                    inputFontSize = settings.fontSizeSp.roundToInt().toString()
                                    showFontSizeDialog = true
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("字号", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    Text("${settings.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
                                }
                                Text("点击修改", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }

                    // 4. 背景颜色卡片
                    item {
                        SettingsCard {
                            ColorRow(
                                title = "背景颜色", options = BG_COLOR_OPTIONS,
                                selected = settings.backgroundColor,
                                onSelect = { update(settings.copy(backgroundColor = it)) }
                            )
                        }
                    }

                    // 5. 字体颜色卡片
                    item {
                        SettingsCard {
                            ColorRow(
                                title = "字体颜色", options = TEXT_COLOR_OPTIONS,
                                selected = settings.textColor,
                                onSelect = { update(settings.copy(textColor = it)) }
                            )
                        }
                    }
                }
            }
        }
    }

    // 配色方案选择弹窗
    if (showColorSchemeDialog) {
        AlertDialog(
            visible = true,
            onDismissRequest = { showColorSchemeDialog = false },
            title = { Text("选择配色") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    COLOR_SCHEME_OPTIONS.chunked(3).forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            rowItems.forEach { option ->
                                val isSelected = option.id == settings.colorSchemeKey
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable {
                                        update(settings.copy(colorSchemeKey = option.id))
                                        showColorSchemeDialog = false
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(option.previewColor)
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                                else MaterialTheme.colorScheme.outlineVariant,
                                                shape = CircleShape
                                            )
                                    )
                                    Text(
                                        text = option.label,
                                        fontSize = 10.sp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        )
    }

    // 字号输入对话框
    if (showFontSizeDialog) {
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            delay(200)
            focusRequester.requestFocus()
        }

        AlertDialog(
            visible = true,
            onDismissRequest = { showFontSizeDialog = false },
            title = { Text("输入字号 (10-36)") },
            text = {
                BasicTextField(
                    value = inputFontSize,
                    onValueChange = { text ->
                        if (text.length <= 2 && text.all { it.isDigit() }) {
                            inputFontSize = text
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
                )
            },
            confirmButton = {
                AlertDialogDefaults.ConfirmButton(
                    onClick = {
                        val newSize = inputFontSize.toFloatOrNull()?.coerceIn(10f, 36f)
                        if (newSize != null) {
                            update(settings.copy(fontSizeSp = newSize))
                        }
                        showFontSizeDialog = false
                    }
                ) { Text("确定") }
            },
            dismissButton = {
                AlertDialogDefaults.DismissButton(
                    onClick = { showFontSizeDialog = false }
                ) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column { content() }
    }
}

@Composable
private fun ColorRow(title: String, options: List<Long>, selected: Long, onSelect: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.chunked(3).forEach { rowColors ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowColors.forEach { color ->
                        ColorButton(
                            color = color,
                            selected = color == selected,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(color) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorButton(
    color: Long,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.85f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color(color))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onBackground
                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.25f),
                shape = CircleShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    )
}

@Composable
private fun FontFamilyRow(selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "字体",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FONT_OPTIONS.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (key, label) ->
                        val isSelected = key == selected
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                )
                                .clickable { onSelect(key) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.sp,
                                fontFamily = fontFamilyForKey(key),
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onPrimary,
                                textAlign = TextAlign.Center
                            )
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
fun DisplaySettingsPreview() {
    DisplaySettingsScreen(onFinish = {})
}