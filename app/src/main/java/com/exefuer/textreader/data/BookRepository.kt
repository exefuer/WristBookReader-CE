package com.exefuer.textreader.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * 书架持久化：SharedPreferences 存 JSON 数组。
 * 记录仅保存 URI、元数据与上次阅读章节，不复制文件正文。
 */
object BookRepository {

    private const val PREFS_NAME = "bookshelf"
    private const val KEY_BOOKS = "books"

    /** 按最近阅读时间倒序返回书架 */
    fun list(context: Context): List<Book> {
        val raw = prefs(context).getString(KEY_BOOKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Book(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    uri = o.getString("uri"),
                    lastReadAt = o.getLong("lastReadAt"),
                    lastChapterTitle = o.optString("lastChapterTitle", "")
                        .takeIf { it.isNotBlank() },
                    lastChapterOffset = o.optInt("lastChapterOffset", 0),
                    type = o.optString("type", BOOK_TYPE_TXT),
                )
            }.sortedByDescending { it.lastReadAt }
        }.getOrDefault(emptyList())
    }

    /** 阅读成功时调用：不存在则新增，存在则刷新标题与打开时间 */
    fun upsert(context: Context, uri: Uri, title: String, type: String = BOOK_TYPE_TXT) {
        val books = list(context).toMutableList()
        val id = uri.toString()
        val now = System.currentTimeMillis()
        val index = books.indexOfFirst { it.id == id }
        if (index >= 0) {
            books[index] = books[index].copy(title = title, lastReadAt = now)
        } else {
            books.add(Book(id = id, title = title, uri = id, lastReadAt = now, type = type))
        }
        save(context, books)
    }

    /**
     * 更新上次阅读章节。仅当章节标题或偏移变化时才写盘，避免每秒轮询造成无谓 IO。
     * 不更新 lastReadAt —— 该字段语义是"最后打开时间"，由 upsert 负责。
     */
    fun updateReadingPosition(
        context: Context,
        uri: Uri,
        chapterTitle: String?,
        chapterOffset: Int,
    ) {
        val books = list(context).toMutableList()
        val id = uri.toString()
        val index = books.indexOfFirst { it.id == id }
        if (index < 0) return
        val current = books[index]
        if (current.lastChapterTitle == chapterTitle &&
            current.lastChapterOffset == chapterOffset
        ) {
            return
        }
        books[index] = current.copy(
            lastChapterTitle = chapterTitle,
            lastChapterOffset = chapterOffset,
        )
        save(context, books)
    }

    /** 从书架移除 */
    fun remove(context: Context, id: String) {
        save(context, list(context).filterNot { it.id == id })
    }

    private fun save(context: Context, books: List<Book>) {
        val arr = JSONArray()
        books.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("uri", b.uri)
                put("lastReadAt", b.lastReadAt)
                put("lastChapterTitle", b.lastChapterTitle ?: "")
                put("lastChapterOffset", b.lastChapterOffset)
                put("type", b.type)
            })
        }
        prefs(context).edit().putString(KEY_BOOKS, arr.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}