package com.exefuer.textreader.data

import android.content.Context
import android.net.Uri
import android.text.Html
import android.util.Log
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 轻量 EPUB 解析器：不依赖第三方库，直接读取 ZIP 结构。
 * 提取：书名、作者、封面、按 spine 顺序拼接的纯文本、以及目录章节（含卷信息）。
 */
object EpubParser {

    private const val TAG = "EpubParser"

    data class Epub(
        val title: String,
        val author: String?,
        val chapters: List<ChapterParser.Chapter>,
        val fullText: String,
        val coverBytes: ByteArray?,
    )

    private data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
    )

    private data class TocEntry(
        val title: String,
        val href: String,
        /** 所属卷名；null 表示不在卷内 */
        val volumeTitle: String? = null,
    )

    private data class ParsedOpf(
        val title: String,
        val author: String?,
        val manifest: Map<String, ManifestItem>,
        val spineHrefs: List<String>,
        val coverImageHref: String?,
        val tocNcxHref: String?,
        val navHref: String?,
    )

    /** 完整解析：正文 + 章节 + 封面 */
    fun parse(context: Context, uri: Uri): Epub? = withZipFile(context, uri) { zip ->
        val opfPath = findOpfPath(zip) ?: return@withZipFile null
        val opfDir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(readEntry(zip, opfPath) ?: return@withZipFile null)

        val toc = readToc(zip, opfDir, opf)
        val coverBytes = readCover(zip, opfDir, opf)

        val sb = StringBuilder()
        val chapters = mutableListOf<ChapterParser.Chapter>()
        val hasToc = toc.isNotEmpty()
        val seenSpine = mutableSetOf<String>()

        opf.spineHrefs.forEachIndexed { index, href ->
            // spine 里同一文件被重复引用时只处理一次，避免正文重复
            if (!seenSpine.add(normalizeHref(href))) return@forEachIndexed

            val html = readEntry(zip, resolveHref(opfDir, href)) ?: return@forEachIndexed
            val text = xhtmlToText(html)
            if (text.isBlank()) return@forEachIndexed

            val tocEntry = if (hasToc) {
                toc.firstOrNull { normalizeHref(it.href) == normalizeHref(href) }
            } else null

            val title = tocEntry?.title
                ?: if (!hasToc) deriveHtmlTitle(html) ?: "第 ${index + 1} 节" else null
            val volume = tocEntry?.volumeTitle

            val start = sb.length
            if (title != null) {
                val trimmed = text.trimStart()
                val exactPrefix = trimmed.startsWith(title, ignoreCase = true)
                if (exactPrefix) {
                    // 正文以标题原文开头：抽出标题作独立行，其余接续，避免重复
                    sb.append(title).append("\n\n")
                    sb.append(trimmed.substring(title.length).trimStart()).append("\n\n")
                } else if (textStartsWithTitle(text, title)) {
                    // 正文开头已含标题（格式略异）：原样保留，不插入
                    sb.append(text).append("\n\n")
                } else {
                    sb.append(title).append("\n\n")
                    sb.append(text).append("\n\n")
                }
                chapters.add(ChapterParser.Chapter(title, volume, start, 0))
            } else {
                sb.append(text).append("\n\n")
            }
        }

        // 补齐每章结束偏移
        val finalChapters = chapters.mapIndexed { i, ch ->
            val end = if (i < chapters.size - 1) chapters[i + 1].startOffset else sb.length
            ch.copy(endOffset = end)
        }

        Epub(opf.title, opf.author, finalChapters, sb.toString(), coverBytes)
    }

    /** 仅提取封面字节（备用），避免完整解析正文 */
    fun loadCoverBytes(context: Context, uri: Uri): ByteArray? = withZipFile(context, uri) { zip ->
        val opfPath = findOpfPath(zip) ?: return@withZipFile null
        val opfDir = opfPath.substringBeforeLast('/', "")
        val opf = parseOpf(readEntry(zip, opfPath) ?: return@withZipFile null)
        readCover(zip, opfDir, opf)
    }

    // ── 基础读写 ──

    private inline fun <T> withZipFile(context: Context, uri: Uri, block: (ZipFile) -> T?): T? {
        val tmp = File(context.cacheDir, "epub_${System.currentTimeMillis()}.tmp")
        return try {
            val ins = context.contentResolver.openInputStream(uri) ?: return null
            ins.use { FileOutputStream(tmp).use { out -> it.copyTo(out) } }
            ZipFile(tmp).use { zip -> block(zip) }
        } catch (e: Exception) {
            Log.w(TAG, "EPUB 读取失败", e)
            null
        } finally {
            runCatching { tmp.delete() }
        }
    }

    private fun readEntry(zip: ZipFile, path: String): String? {
        val entry = zip.getEntry(path) ?: return null
        return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun readEntryBytes(zip: ZipFile, path: String): ByteArray? {
        val entry = zip.getEntry(path) ?: return null
        return zip.getInputStream(entry).use { it.readBytes() }
    }

    // ── OPF ──

    private fun findOpfPath(zip: ZipFile): String? {
        val container = readEntry(zip, "META-INF/container.xml") ?: return null
        return Regex("""full-path\s*=\s*["']([^"']+)["']""")
            .find(container)?.groupValues?.get(1)?.trim()
    }

    private fun parseOpf(xml: String): ParsedOpf {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isCoalescing = true
        }.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))

        val manifest = mutableMapOf<String, ManifestItem>()
        var coverId: String? = null

        var title = "未命名"
        val titleNodes = doc.getElementsByTagName("dc:title")
        val titleNode = if (titleNodes.length > 0) titleNodes.item(0)
            else doc.getElementsByTagName("title").let { if (it.length > 0) it.item(0) else null }
        titleNode?.textContent?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }

        var author: String? = null
        val creatorNodes = doc.getElementsByTagName("dc:creator")
        val creatorNode = if (creatorNodes.length > 0) creatorNodes.item(0)
            else doc.getElementsByTagName("creator").let { if (it.length > 0) it.item(0) else null }
        creatorNode?.textContent?.trim()?.takeIf { it.isNotBlank() }?.let { author = it }

        val metas = doc.getElementsByTagName("meta")
        for (i in 0 until metas.length) {
            val el = metas.item(i) as? Element ?: continue
            if (el.getAttribute("name").equals("cover", true)) {
                coverId = el.getAttribute("content").takeIf { it.isNotBlank() }
            }
        }

        var navHref: String? = null
        val itemNodes = doc.getElementsByTagName("item")
        for (i in 0 until itemNodes.length) {
            val el = itemNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("id")
            val href = el.getAttribute("href")
            val mediaType = el.getAttribute("media-type")
            val properties = el.getAttribute("properties").split(" ").toSet()
            if (id.isNotBlank() && href.isNotBlank()) {
                manifest[id] = ManifestItem(id, href, mediaType)
                if ("cover-image" in properties) coverId = id
                if ("nav" in properties) navHref = href
            }
        }

        val spineHrefs = mutableListOf<String>()
        var tocId: String? = null
        val spineNodes = doc.getElementsByTagName("spine")
        if (spineNodes.length > 0) {
            tocId = (spineNodes.item(0) as? Element)?.getAttribute("toc")?.takeIf { it.isNotBlank() }
        }
        val itemrefNodes = doc.getElementsByTagName("itemref")
        for (i in 0 until itemrefNodes.length) {
            val el = itemrefNodes.item(i) as? Element ?: continue
            val idref = el.getAttribute("idref")
            manifest[idref]?.let { spineHrefs.add(it.href) }
        }

        val coverImageHref = coverId?.let { manifest[it]?.href }
        val tocNcxHref = tocId?.let { manifest[it]?.href }

        return ParsedOpf(title, author, manifest, spineHrefs, coverImageHref, tocNcxHref, navHref)
    }

    // ── 目录 ──

    private fun readToc(zip: ZipFile, opfDir: String, opf: ParsedOpf): List<TocEntry> {
        opf.tocNcxHref?.let { ncxHref ->
            val ncx = readEntry(zip, resolveHref(opfDir, ncxHref))
            if (ncx != null) {
                val entries = parseNcx(ncx)
                if (entries.isNotEmpty()) return entries
            }
        }
        opf.navHref?.let { navHref ->
            val nav = readEntry(zip, resolveHref(opfDir, navHref))
            if (nav != null) {
                val entries = parseNav(nav)
                if (entries.isNotEmpty()) return entries
            }
        }
        return emptyList()
    }

    /** NCX：叶子 navPoint 为章节，父 navPoint 标签作为卷名 */
    private fun parseNcx(xml: String): List<TocEntry> {
        return runCatching {
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isCoalescing = true
            }.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
            val navPoints = doc.getElementsByTagName("navPoint")
            val result = mutableListOf<TocEntry>()
            for (i in 0 until navPoints.length) {
                val np = navPoints.item(i) as? Element ?: continue
                if (hasChildNavPoint(np)) continue   // 有子节点 = 卷，不单独作为章节
                val label = npLabel(np) ?: continue
                val src = (np.getElementsByTagName("content").item(0) as? Element)
                    ?.getAttribute("src")?.takeIf { it.isNotBlank() } ?: continue
                result.add(TocEntry(label, src, ancestorNavLabel(np)))
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun npLabel(np: Element): String? =
        (np.getElementsByTagName("navLabel").item(0) as? Element)
            ?.getElementsByTagName("text")?.item(0)?.textContent?.trim()
            ?.takeIf { it.isNotBlank() }

    private fun hasChildNavPoint(el: Element): Boolean {
        var child = el.firstChild
        while (child != null) {
            if (child is Element && child.tagName == "navPoint") return true
            child = child.nextSibling
        }
        return false
    }

    private fun ancestorNavLabel(el: Element): String? {
        var parent = el.parentNode
        while (parent != null) {
            if (parent is Element && parent.tagName == "navPoint") {
                npLabel(parent)?.let { return it }
            }
            parent = parent.parentNode
        }
        return null
    }

    /** EPUB3 nav：优先 DOM 解析嵌套 ol 识别卷，失败退回正则扁平解析 */
    private fun parseNav(html: String): List<TocEntry> {
        val dom = runCatching { parseNavDom(html) }.getOrDefault(emptyList())
        return if (dom.isNotEmpty()) dom else parseNavRegex(html)
    }

    private fun parseNavDom(html: String): List<TocEntry> {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isCoalescing = true
        }.newDocumentBuilder().parse(ByteArrayInputStream(html.toByteArray()))

        val navs = doc.getElementsByTagName("nav")
        var tocNav: Element? = null
        for (i in 0 until navs.length) {
            val n = navs.item(i) as? Element ?: continue
            val type = n.getAttribute("epub:type")
            if (type.contains("toc", true) || type.isBlank()) {
                tocNav = n
                break
            }
        }
        val rootOl = (tocNav?.getElementsByTagName("ol")?.item(0) as? Element)
            ?: doc.getElementsByTagName("ol").let {
                if (it.length > 0) it.item(0) as? Element else null
            }
            ?: return emptyList()

        val result = mutableListOf<TocEntry>()
        parseNavList(rootOl, null, result)
        return result
    }

    private fun parseNavList(ol: Element, volume: String?, out: MutableList<TocEntry>) {
        var child = ol.firstChild
        while (child != null) {
            if (child is Element && child.tagName == "li") {
                val a = directChild(child, "a")
                val nestedOl = directChild(child, "ol")
                if (nestedOl != null) {
                    val label = a?.textContent?.trim()?.takeIf { it.isNotBlank() }
                        ?: directChild(child, "span")?.textContent?.trim()?.takeIf { it.isNotBlank() }
                        ?: volume
                    parseNavList(nestedOl, label, out)
                } else if (a != null) {
                    val href = a.getAttribute("href")
                    val title = a.textContent?.trim()
                    if (href.isNotBlank() && !title.isNullOrBlank()) {
                        out.add(TocEntry(title, href, volume))
                    }
                }
            }
            child = child.nextSibling
        }
    }

    private fun directChild(el: Element, tag: String): Element? {
        var child = el.firstChild
        while (child != null) {
            if (child is Element && child.tagName == tag) return child
            child = child.nextSibling
        }
        return null
    }

    private fun parseNavRegex(html: String): List<TocEntry> {
        val regex = Regex("""(?is)<a[^>]+href\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""")
        return regex.findAll(html).mapNotNull { m ->
            val href = m.groupValues[1].trim()
            val title = m.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
            if (href.isBlank() || title.isBlank()) null else TocEntry(title, href)
        }.toList()
    }

    private fun deriveHtmlTitle(html: String): String? {
        Regex("""(?is)<title[^>]*>(.*?)</title>""").find(html)
            ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?.takeIf { it.isNotBlank() }?.let { return it }
        return Regex("""(?is)<h[1-3][^>]*>(.*?)</h[1-3]>""").find(html)
            ?.groupValues?.get(1)?.replace(Regex("<[^>]+>"), "")?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    // ── 封面 ──

    private fun readCover(zip: ZipFile, opfDir: String, opf: ParsedOpf): ByteArray? {
        opf.coverImageHref?.let { href ->
            val fullHref = resolveHref(opfDir, href)
            val mediaType = opf.manifest.values
                .firstOrNull { normalizeHref(it.href) == normalizeHref(href) }?.mediaType
            if (mediaType != null && mediaType.contains("html")) {
                val html = readEntry(zip, fullHref)
                val imgSrc = Regex("""(?i)<img[^>]+src\s*=\s*["']([^"']+)["']""")
                    .find(html.orEmpty())?.groupValues?.get(1)
                if (imgSrc != null) {
                    return readEntryBytes(zip, resolveHref(opfDir, imgSrc))
                }
            } else {
                return readEntryBytes(zip, fullHref)
            }
        }
        // 兜底：manifest 里按 id/href 找 cover 图片
        for (item in opf.manifest.values) {
            val lowerHref = item.href.lowercase()
            if (item.mediaType.contains("image") &&
                (lowerHref.contains("cover") || item.id.lowercase().contains("cover"))
            ) {
                return readEntryBytes(zip, resolveHref(opfDir, item.href))
            }
        }
        return null
    }

    // ── 工具 ──

    private fun resolveHref(opfDir: String, href: String): String {
        val clean = href.substringBefore('#').trim()
        if (clean.startsWith("/")) return clean.removePrefix("/")
        if (opfDir.isEmpty()) return clean
        return File(opfDir, clean).path.replace('\\', '/')
    }

    private fun normalizeHref(href: String): String =
        href.substringBefore('#').trim().trimStart('/').lowercase()

    /** 正文开头是否已包含该章节标题，避免标题重复插入 */
    private fun textStartsWithTitle(text: String, title: String): Boolean {
        val head = text.trimStart()
        val firstLine = head.lineSequence().firstOrNull()?.trim().orEmpty()
        fun norm(s: String) = s.filter { it.isLetterOrDigit() }.lowercase()
        val a = norm(head.take(120))
        val b = norm(title)
        val c = norm(firstLine)
        if (b.isEmpty()) return false
        // 正文开头就是标题（标题与正文同一段）
        if (a.isNotEmpty() && a.startsWith(b)) return true
        // 首行是标题或其前缀（如只写了“第1章”）
        if (c.isNotEmpty() && (b.startsWith(c) || c.startsWith(b))) return true
        return false
    }

    private fun xhtmlToText(html: String): String {
        var s = html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "")
        // 剔除 <head>，防止 <title> 文本混入正文导致标题重复
        s = s.replace(Regex("(?is)<head[^>]*>.*?</head>"), "")
        s = s.replace(Regex("(?i)<br\\s*/?>"), "\n")
        s = s.replace(Regex("(?i)</(p|div|h[1-6]|li|tr|section|article|blockquote)>"), "\n")
        s = s.replace(Regex("<[^>]+>"), "")
        s = runCatching { Html.fromHtml(s, Html.FROM_HTML_MODE_COMPACT).toString() }.getOrDefault(s)
        s = s.replace('\u00A0', ' ')
        s = s.replace(Regex("\n[ \t]*\n[ \t]*\n+"), "\n\n")
        return s.trim()
    }
}
