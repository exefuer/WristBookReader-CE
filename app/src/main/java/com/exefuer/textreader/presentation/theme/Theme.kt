package com.exefuer.textreader.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

object ColorSchemeIds {
    const val DEFAULT = "default"
    const val BLUE = "blue"
    const val GREEN = "green"
    const val ORANGE = "orange"
    const val PINK = "pink"
    const val GRAY = "gray"
}

data class ColorSchemeOption(
    val id: String,
    val label: String,
    val previewColor: Color,
)

val COLOR_SCHEME_OPTIONS = listOf(
    ColorSchemeOption(ColorSchemeIds.DEFAULT, "默认紫", Color(0xFFD0BCFF)),
    ColorSchemeOption(ColorSchemeIds.BLUE, "蓝色", Color(0xFFA8C7FA)),
    ColorSchemeOption(ColorSchemeIds.GREEN, "绿色", Color(0xFF7DD87D)),
    ColorSchemeOption(ColorSchemeIds.ORANGE, "橙色", Color(0xFFFFB870)),
    ColorSchemeOption(ColorSchemeIds.PINK, "粉色", Color(0xFFFFB0C8)),
    ColorSchemeOption(ColorSchemeIds.GRAY, "灰色", Color(0xFFC4C6D0)),
)

@Composable
fun 腕上小纸条Theme(
    colorSchemeKey: String = ColorSchemeIds.DEFAULT,
    content: @Composable () -> Unit
) {
    // 先套一层 Wear Material3 默认主题，拿到 baseline ColorScheme
    MaterialTheme {
        val baseScheme = MaterialTheme.colorScheme
        val finalScheme = remember(colorSchemeKey) {
            applyColorScheme(baseScheme, colorSchemeKey)
        }
        MaterialTheme(colorScheme = finalScheme, content = content)
    }
}

private fun applyColorScheme(base: ColorScheme, key: String): ColorScheme =
    when (key) {
        ColorSchemeIds.BLUE -> base.copy(
            primary = Color(0xFFA8C7FA),
            onPrimary = Color(0xFF0A305F),
            primaryContainer = Color(0xFF284777),
            onPrimaryContainer = Color(0xFFD3E3FD),
            secondary = Color(0xFFBFC6DC),
            onSecondary = Color(0xFF293141),
            secondaryContainer = Color(0xFF3F4759),
            onSecondaryContainer = Color(0xFFDBE2F9),
        )
        ColorSchemeIds.GREEN -> base.copy(
            primary = Color(0xFF7DD87D),
            onPrimary = Color(0xFF00390A),
            primaryContainer = Color(0xFF005313),
            onPrimaryContainer = Color(0xFF98F994),
            secondary = Color(0xFFB7CCB4),
            onSecondary = Color(0xFF233423),
            secondaryContainer = Color(0xFF394B39),
            onSecondaryContainer = Color(0xFFD3E8CE),
        )
        ColorSchemeIds.ORANGE -> base.copy(
            primary = Color(0xFFFFB870),
            onPrimary = Color(0xFF4A2800),
            primaryContainer = Color(0xFF6A3C00),
            onPrimaryContainer = Color(0xFFFFDCC0),
            secondary = Color(0xFFDFC3A9),
            onSecondary = Color(0xFF3F2D1A),
            secondaryContainer = Color(0xFF57432F),
            onSecondaryContainer = Color(0xFFFCDDC3),
        )
        ColorSchemeIds.PINK -> base.copy(
            primary = Color(0xFFFFB0C8),
            onPrimary = Color(0xFF5E1133),
            primaryContainer = Color(0xFF7B2949),
            onPrimaryContainer = Color(0xFFFFD9E2),
            secondary = Color(0xFFE3BDC6),
            onSecondary = Color(0xFF422931),
            secondaryContainer = Color(0xFF5A3F47),
            onSecondaryContainer = Color(0xFFFFD9E2),
        )
        ColorSchemeIds.GRAY -> base.copy(
            primary = Color(0xFFC4C6D0),
            onPrimary = Color(0xFF2E3036),
            primaryContainer = Color(0xFF44474E),
            onPrimaryContainer = Color(0xFFE1E2EC),
            secondary = Color(0xFFC4C6D0),
            onSecondary = Color(0xFF2E3036),
            secondaryContainer = Color(0xFF44474E),
            onSecondaryContainer = Color(0xFFE1E2EC),
        )
        else -> base
    }