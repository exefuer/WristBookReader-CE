package com.exefuer.textreader.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * 封面缓存：把 EPUB 提取出的封面原始字节存到应用私有目录，
 * 避免每次进入书架都重新解析 EPUB（解压 + 解析 OPF + 读图片）。
 * 缓存键为书本 URI 的 MD5，文件无扩展名，由 BitmapFactory 自动识别格式。
 */
object CoverCache {

    fun load(context: Context, key: String): ByteArray? =
        cacheFile(context, key).takeIf { it.exists() }?.readBytes()

    fun save(context: Context, key: String, bytes: ByteArray) {
        runCatching { cacheFile(context, key).writeBytes(bytes) }
    }

    private fun cacheFile(context: Context, key: String): File =
        File(cacheDir(context), md5(key))

    private fun cacheDir(context: Context): File =
        File(context.filesDir, "covers").apply { mkdirs() }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5")
            .digest(s.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
}
