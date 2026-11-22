package com.exefuer.textreader.data

/**
 * 从纯文本中识别「第X卷」「第X章」及特殊章节标题，并给出每章的起止字符偏移。
 * [startOffset, endOffset) 即为本章在全文中的完整区间（含标题行）。
 */
object ChapterParser {

    data class Chapter(
        val title: String,
        val volumeTitle: String?,
        val startOffset: Int,
        val endOffset: Int,
    )

    private val VOLUME_REGEX = Regex(
        """^\s*第\s*[一二三四五六七八九十百千万零〇两0-9０-９]+\s*卷(?:\s*[：:、.．]?\s*)(.*)$"""
    )
    private val CHAPTER_REGEX = Regex(
        """^\s*第\s*[一二三四五六七八九十百千万零〇两0-9０-９]+\s*章(?:\s*[：:、.．]?\s*)(.*)$"""
    )
    private val SPECIAL_REGEX = Regex(
        """^\s*(序章|楔子|引子|前言|序言|尾声|后记|番外(?:\s*.*)?)$"""
    )

    fun parse(text: String): List<Chapter> {
        val normalized = text.replace("\r\n", "\n")
        val raw = mutableListOf<Pair<String, Pair<String?, Int>>>()

        var currentVolume: String? = null
        var pendingVolume: String? = null
        var pendingTitle: String? = null
        var pendingChapterVolume: String? = null
        var pendingStart = 0

        fun flush() {
            val title = pendingTitle ?: return
            raw.add(title to (pendingChapterVolume to pendingStart))
            pendingTitle = null
        }

        var pos = 0
        val n = normalized.length
        while (pos < n) {
            val nl = normalized.indexOf('\n', pos)
            val lineEnd = if (nl == -1) n else nl
            val line = normalized.substring(pos, lineEnd).trim()

            if (line.isNotEmpty() && line.length < 80) {
                val vol = VOLUME_REGEX.find(line)
                val chap = CHAPTER_REGEX.find(line)
                val special = SPECIAL_REGEX.find(line)

                when {
                    vol != null -> pendingVolume = line
                    chap != null || special != null -> {
                        flush()
                        pendingTitle = line
                        pendingChapterVolume = pendingVolume ?: currentVolume
                        if (pendingVolume != null) {
                            currentVolume = pendingVolume
                            pendingVolume = null
                        }
                        pendingStart = pos
                    }
                }
            }
            pos = lineEnd + 1
        }
        flush()

        return raw.mapIndexed { index, (title, meta) ->
            val (volume, start) = meta
            val end = if (index < raw.size - 1) raw[index + 1].second.second else n
            Chapter(title, volume, start, end)
        }
    }
}