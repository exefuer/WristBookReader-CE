package com.exefuer.textreader.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.data.FileTransferServer
import com.exefuer.textreader.presentation.theme.ColorSchemeIds
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.NetworkInterface

class FileTransferActivity : ComponentActivity() {

    private var server: FileTransferServer? = null
    private var colorSchemeKey by mutableStateOf(ColorSchemeIds.DEFAULT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
        ensureStoragePermission()
        server = FileTransferServer(applicationContext, PORT).apply { start() }
        setContent { FileTransferScreen(colorSchemeKey = colorSchemeKey) }
    }

    private fun ensureStoragePermission() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            // 用系统原生 API 申请，避免 lint 的 InvalidFragmentVersionForActivityResult
            requestPermissions(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
                REQUEST_STORAGE,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
    }

    override fun onDestroy() {
        super.onDestroy()
        server?.stop()
        server = null
    }

    companion object {
        const val PORT = 6767
        private const val REQUEST_STORAGE = 1001
    }
}

@Composable
fun FileTransferScreen(colorSchemeKey: String = ColorSchemeIds.DEFAULT) {
    var ipAddress by remember { mutableStateOf("获取中…") }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(Unit) {
        val ip = withContext(Dispatchers.IO) { getLocalIpAddress() }
        ipAddress = ip
        qrBitmap = withContext(Dispatchers.Default) {
            generateQrCode("http://$ip:${FileTransferActivity.PORT}")
        }
    }

    val addressText = "$ipAddress:${FileTransferActivity.PORT}"

    腕上小纸条Theme(colorSchemeKey = colorSchemeKey) {
        AppScaffold {
            ScreenScaffold { contentPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("文件传输", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "在电脑浏览器打开下方地址，即可上传文件",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    qrBitmap?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "文件传输二维码",
                            modifier = Modifier.size(160.dp),
                        )
                    }
                    Text(
                        text = addressText,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "示例：http://$addressText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun getLocalIpAddress(): String = try {
    NetworkInterface.getNetworkInterfaces()?.asSequence()
        ?.flatMap { it.inetAddresses.asSequence() }
        ?.firstOrNull { !it.isLoopbackAddress && it is java.net.Inet4Address }
        ?.hostAddress
        ?: "127.0.0.1"
} catch (_: Exception) { "127.0.0.1" }

private fun generateQrCode(content: String, size: Int = 512): Bitmap? = try {
    val hints = mapOf(
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.MARGIN to 1,
    )
    val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
    val pixels = IntArray(size * size) { i ->
        val x = i % size
        val y = i / size
        if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
    }
    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
} catch (_: Exception) { null }

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun FileTransferPreview() { FileTransferScreen() }