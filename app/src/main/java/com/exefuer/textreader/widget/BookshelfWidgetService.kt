package com.exefuer.textreader.widget

import com.exefuer.textreader.data.Book
import com.exefuer.textreader.data.BookRepository
import com.exefuer.textreader.presentation.EXTRA_BOOK_ID
import com.exefuer.wearlauncher.widgetapi.WatchWidgetProvider
import com.exefuer.wearlauncher.widgetapi.WidgetContent
import com.exefuer.wearlauncher.widgetapi.WidgetProviderInfo
import com.exefuer.wearlauncher.widgetapi.widgetContent
import com.exefuer.wearlauncher.widgetapi.widgetInfo

/**
 * 腕启（com.exefuer.wearlauncher）书架小组件。
 *
 * 在腕启表盘右滑的小组件页里显示书架：
 * 顶部「藏书」，下面只保留「最近阅读」那本书和「全部书籍」入口，卡片用羊皮纸配色。
 * 点最近的书 → 经 BookOpenActivity 校验 book id 后进 BookActivity；点「全部书籍」→ 打开书架。
 * 回调运行在 binder 线程，只做 SharedPreferences 读取这类轻量操作。
 *
 * 两条协议约定（否则会出现"点了没反应 / 卡片闪空"）：
 * 1. `open` 的目标 Activity 必须是 `exported="true"`，因为腕启是另一个应用；
 * 2. 返回 `open` 时**把内容一起返回**（`shelfContent(...)`），否则卡片会被替换成空内容。
 */
class BookshelfWidgetService : WatchWidgetProvider() {

    override fun onInfo(): WidgetProviderInfo = widgetInfo {
        widget(
            id = WIDGET_ID,
            title = "书架",
            icon = "res:drawable/icon",
            refreshSeconds = 60,
        )
    }

    override fun onContent(widgetId: String): WidgetContent = shelfContent(books())

    override fun onEvent(widgetId: String, eventId: String): WidgetContent? {
        val books = books()
        return when {
            eventId == "open_shelf" ->
                shelfContent(books, target = "$PKG/.presentation.BookshelfActivity")

            eventId == "open_app" ->
                shelfContent(books, target = "$PKG/.presentation.MainActivity")

            eventId.startsWith(BOOK_ROW_PREFIX) -> {
                // 用 book.id 的哈希做行 id：比下标稳定，书架顺序变化也不会点错书
                val key = eventId.removePrefix(BOOK_ROW_PREFIX).toIntOrNull()
                val book = key?.let { id -> books.firstOrNull { it.id.hashCode() == id } }
                if (book == null) {
                    null
                } else {
                    shelfContent(
                        books = books,
                        target = "$PKG/.presentation.BookOpenActivity",
                        targetExtras = listOf(EXTRA_BOOK_ID to book.id),
                    )
                }
            }

            else -> null
        }
    }

    private fun books(): List<Book> =
        runCatching { BookRepository.list(this) }.getOrDefault(emptyList())

    /**
     * 书架内容：顶部只显示「藏书」，下面只保留「最近阅读」和「全部书籍」两行；
     * [target] 非空时附带跳转目标（内容与 open 一起返回，卡片不会闪空）。
     */
    private fun shelfContent(
        books: List<Book>,
        target: String? = null,
        targetExtras: List<Pair<String, String>> = emptyList(),
    ): WidgetContent = widgetContent {
        // 羊皮纸配色：暖米色渐变 + 深棕文字（浅底必须显式设 contentColor，否则白字看不清）
        background("gradient:#F5E6C8,#E8D5AE,90")
        contentColor("#4A3826")
        accent = "#8C6B4F"
        stat("藏书")
        divider()
        val recent = books.maxByOrNull { it.lastReadAt }
        if (recent == null) {
            text("书架还是空的", muted = true)
            row("open_app", "打开应用", "›")
        } else {
            row(bookRowId(recent), recent.title, "›")
            row("open_shelf", "全部书籍", "›")
        }
        if (target != null) {
            open(target, null, null, *targetExtras.toTypedArray())
        }
    }

    private fun bookRowId(book: Book): String = "$BOOK_ROW_PREFIX${book.id.hashCode()}"

    private companion object {
        const val WIDGET_ID = "bookshelf"
        const val PKG = "com.exefuer.textreader"
        const val BOOK_ROW_PREFIX = "book:"
    }
}
