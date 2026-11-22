package com.exefuer.textreader.data

import android.net.Uri

const val BOOK_TYPE_EPUB = "epub"
const val BOOK_TYPE_TXT = "txt"

/** 书架条目：以文档 URI 作为唯一 id */
data class Book(
    val id: String,
    val title: String,
    val uri: String,
    val lastReadAt: Long,
    /** 上次阅读位置所属章节标题；null 表示尚未阅读 */
    val lastChapterTitle: String? = null,
    /** 上次阅读位置所属章节在全文中的起始字符偏移，用于跳转 */
    val lastChapterOffset: Int = 0,
    /** 书本类型：epub / txt，用于封面展示与解析方式选择 */
    val type: String = BOOK_TYPE_TXT,
)

/** 根据 URI 后缀判断书本类型 */
fun bookTypeOf(uri: Uri): String =
    if (uri.lastPathSegment.orEmpty().substringAfterLast('.', "").equals("epub", true)) {
        BOOK_TYPE_EPUB
    } else {
        BOOK_TYPE_TXT
    }
