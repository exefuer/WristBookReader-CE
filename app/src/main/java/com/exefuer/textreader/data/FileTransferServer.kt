package com.exefuer.textreader.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import androidx.core.content.ContextCompat
import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class FileTransferServer(
    private val context: Context,
    port: Int = 6767,
) : NanoHTTPD(port) {

    var onFileUploaded: ((File) -> Unit)? = null

    override fun serve(session: IHTTPSession): Response {
        if (session.method == Method.GET) {
            val html = loadUploadHtml()
            return if (html != null) {
                newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", html)
                    .apply {
                        addHeader("Cache-Control", "no-cache, no-store, must-revalidate")
                        addHeader("Pragma", "no-cache")
                        addHeader("Expires", "0")
                    }
            } else {
                newFixedLengthResponse(
                    Response.Status.INTERNAL_ERROR,
                    "text/plain; charset=utf-8",
                    "无法加载上传页面：assets/upload.html 缺失"
                )
            }
        }

        if (session.method == Method.POST) {
            return try {
                val files = HashMap<String, String>()
                session.parseBody(files)

                val tmpFilePath = files["file"]
                    ?: return newFixedLengthResponse(
                        Response.Status.BAD_REQUEST,
                        "text/plain; charset=utf-8",
                        "缺少 file 字段"
                    )

                val tmpFile = File(tmpFilePath)
                val rawName = session.parameters["filename"]
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { decodeUploadedName(it) }
                    ?: fixFileNameEncoding(
                        session.parameters["file"]?.firstOrNull().orEmpty()
                    )
                val originalName = rawName
                    ?.takeIf { it.isNotBlank() }
                    ?: "upload_${System.currentTimeMillis()}.txt"

                val safeName = sanitizeFileName(originalName)
                val (targetFile, locationHint) = resolveTargetFile(safeName)

                tmpFile.inputStream().use { input: InputStream ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
                tmpFile.delete()

                runCatching {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(targetFile.absolutePath),
                        null,
                        null
                    )
                }

                onFileUploaded?.invoke(targetFile)

                newFixedLengthResponse(
                    Response.Status.OK,
                    "text/plain; charset=utf-8",
                    "上传成功\n文件名：${targetFile.name}\n位置：$locationHint"
                )
            } catch (e: Exception) {
                newFixedLengthResponse(
                    Response.Status.INTERNAL_ERROR,
                    "text/plain; charset=utf-8",
                    "上传失败：${e.message}"
                )
            }
        }

        return newFixedLengthResponse(
            Response.Status.METHOD_NOT_ALLOWED,
            "text/plain; charset=utf-8",
            "不支持的方法"
        )
    }

    /**
     * 解码客户端传来的文件名。
     * 新版上传页用 encodeURIComponent 编码成纯 ASCII，这里按 UTF-8 percent 解码；
     * 旧上传页直接传原始 UTF-8，可能被 NanoHTTPD 误解码，走 fixFileNameEncoding 反转。
     */
    private fun decodeUploadedName(name: String): String {
        if (name.indexOf('%') >= 0) {
            return runCatching { Uri.decode(name) }.getOrDefault(name)
        }
        return fixFileNameEncoding(name)
    }

    private fun fixFileNameEncoding(name: String): String {
        if (name.isBlank()) return name
        val hasLatinExt = name.any { it in '\u00C0'..'\u00FF' }
        val hasCjk = name.any { it in '\u4E00'..'\u9FFF' }
        if (!hasLatinExt || hasCjk) return name
        return runCatching {
            val bytes = name.toByteArray(Charsets.ISO_8859_1)
            val decoded = String(bytes, Charsets.UTF_8)
            if (decoded.contains('\uFFFD')) name else decoded
        }.getOrDefault(name)
    }

    private fun resolveTargetFile(fileName: String): Pair<File, String> {
        // targetSdk 29 + requestLegacyExternalStorage：以运行时存储权限为准
        val hasStoragePermission = ContextCompat.checkSelfPermission(
            context, Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasStoragePermission) {
            val downloadDir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
            )
            if (!downloadDir.exists()) downloadDir.mkdirs()
            if (downloadDir.canWrite()) {
                val file = uniqueFile(downloadDir, fileName)
                if (file != null) return file to "Download/${file.name}"
            }
        }

        val fallbackDir = File(context.filesDir, "uploads").apply { mkdirs() }
        val file = uniqueFile(fallbackDir, fileName)
            ?: File(fallbackDir, "${System.currentTimeMillis()}.txt")
        return file to "应用私有目录/${file.name}"
    }

    private fun uniqueFile(dir: File, fileName: String): File? {
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        var counter = 1
        while (counter < 1000) {
            candidate = File(dir, "$base($counter)$ext")
            if (!candidate.exists()) return candidate
            counter++
        }
        return null
    }

    private fun sanitizeFileName(name: String): String {
        val illegal = charArrayOf('/', '\\', ':', '*', '?', '"', '<', '>', '|', '\u0000')
        var result = name
        illegal.forEach { result = result.replace(it, '_') }
        result = result.trim()
        if (result.isBlank()) result = "upload_${System.currentTimeMillis()}.txt"
        return result
    }

    private fun loadUploadHtml(): String? = runCatching {
        context.assets.open("upload.html")
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    }.getOrNull()
}