package com.exefuer.textreader.data

import android.content.Context
import org.json.JSONObject

/**
 * 阅读状态持久化：直接保存 LazyListState 的 firstVisibleItemIndex 与像素偏移。
 * 使用 commit() 同步写盘，杀进程也不丢。
 */
object ReadingStateStore {

    private const val PREFS_NAME = "reading_state"
    private const val KEY_STATE = "state"

    data class State(
        val uri: String,
        val index: Int,
        val offset: Int,
    )

    fun load(context: Context): State? {
        val raw = prefs(context).getString(KEY_STATE, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            State(
                uri = o.getString("uri"),
                index = o.optInt("index", 0),
                offset = o.optInt("offset", 0),
            )
        }.getOrNull()
    }

    fun save(context: Context, uri: String, index: Int, offset: Int) {
        val json = JSONObject().apply {
            put("uri", uri)
            put("index", index)
            put("offset", offset)
        }
        prefs(context).edit().putString(KEY_STATE, json.toString()).commit()
    }

    fun lastUri(context: Context): String? = load(context)?.uri

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}