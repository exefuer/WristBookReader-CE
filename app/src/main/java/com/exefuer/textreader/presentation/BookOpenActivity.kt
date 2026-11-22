package com.exefuer.textreader.presentation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.exefuer.textreader.data.BookRepository

/**
 * 供外部应用（腕启小组件宿主等）启动的入口。
 *
 * 只接受书架内的 book id：内部查 BookRepository，查不到直接 finish。
 * 这样外部应用无法凭任意 file:// / content:// 路径让本应用打开任意文件，
 * 因此 [BookActivity] 可以保持 exported="false"。
 */
class BookOpenActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bookId = intent?.getStringExtra(EXTRA_BOOK_ID)?.takeIf { it.isNotBlank() }
        val book = bookId?.let { id ->
            runCatching { BookRepository.list(this) }
                .getOrDefault(emptyList())
                .firstOrNull { it.id == id }
        }
        if (book == null) {
            finish()
            return
        }
        startActivity(
            Intent(this, BookActivity::class.java).apply {
                putExtra(EXTRA_DOCUMENT_URI, book.uri)
            }
        )
        finish()
    }
}

/** 外部入口使用的 book id（即 Book.id，当前为文档 URI 字符串）。 */
const val EXTRA_BOOK_ID = "com.exefuer.textreader.extra.BOOK_ID"
