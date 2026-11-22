package com.exefuer.textreader.data

import android.content.Context

object DisplaySettingsStore {

    private const val PREFS_NAME = "display_settings"
    private const val KEY_FONT_SIZE = "fontSize"
    private const val KEY_BG_COLOR = "backgroundColor"
    private const val KEY_TEXT_COLOR = "textColor"
    private const val KEY_FONT_FAMILY = "fontFamily"
    private const val KEY_COLOR_SCHEME = "colorScheme"

    data class Settings(
        val fontSizeSp: Float = 14f,
        val backgroundColor: Long = 0xFF1C1B1FL,
        val textColor: Long = 0xFFE6E1E5L,
        val fontFamilyKey: String = "default",
        val colorSchemeKey: String = "default",
    )

    fun load(context: Context): Settings {
        val prefs = prefs(context)
        return Settings(
            fontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 14f),
            backgroundColor = prefs.getLong(KEY_BG_COLOR, 0xFF1C1B1FL),
            textColor = prefs.getLong(KEY_TEXT_COLOR, 0xFFE6E1E5L),
            fontFamilyKey = prefs.getString(KEY_FONT_FAMILY, "default") ?: "default",
            colorSchemeKey = prefs.getString(KEY_COLOR_SCHEME, "default") ?: "default",
        )
    }

    fun save(context: Context, settings: Settings) {
        prefs(context).edit()
            .putFloat(KEY_FONT_SIZE, settings.fontSizeSp)
            .putLong(KEY_BG_COLOR, settings.backgroundColor)
            .putLong(KEY_TEXT_COLOR, settings.textColor)
            .putString(KEY_FONT_FAMILY, settings.fontFamilyKey)
            .putString(KEY_COLOR_SCHEME, settings.colorSchemeKey)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}