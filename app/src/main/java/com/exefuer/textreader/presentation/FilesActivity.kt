package com.exefuer.textreader.presentation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import com.exefuer.textreader.data.DisplaySettingsStore
import com.exefuer.textreader.presentation.theme.ColorSchemeIds
import com.exefuer.textreader.presentation.theme.腕上小纸条Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

const val EXTRA_PICKED_FILE_URI = "com.exefuer.textreader.extra.PICKED_FILE_URI"

private val READABLE_EXTENSIONS = setOf("txt", "md", "log", "json", "xml", "csv", "ini", "conf", "epub")

class FilesActivity : ComponentActivity() {
    private var colorSchemeKey by mutableStateOf(ColorSchemeIds.DEFAULT)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
        setContent {
            FilesScreen(
                colorSchemeKey = colorSchemeKey,
                onFilePicked = { file ->
                    setResult(
                        RESULT_OK,
                        Intent().putExtra(EXTRA_PICKED_FILE_URI, file.toUri(this).toString()),
                    )
                    finish()
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        colorSchemeKey = DisplaySettingsStore.load(this).colorSchemeKey
    }
}

@Composable
fun FilesScreen(
    colorSchemeKey: String = ColorSchemeIds.DEFAULT,
    onFilePicked: (File) -> Unit,
) {
    val context = LocalContext.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            )
        }
    }

    val rootDir = remember(hasPermission) {
        if (hasPermission) {
            Environment.getExternalStorageDirectory()
        } else {
            context.getExternalFilesDir(null) ?: context.filesDir
        }
    }

    var currentDir by remember(rootDir) { mutableStateOf(rootDir) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(currentDir) {
        loading = true
        entries = withContext(Dispatchers.IO) {
            currentDir.listFiles()
                ?.filter { !it.isHidden }
                ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
                ?: emptyList()
        }
        loading = false
    }

    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    腕上小纸条Theme(colorSchemeKey = colorSchemeKey) {
        AppScaffold {
            ScreenScaffold(
                scrollState = listState,
                edgeButton = {
                    if (currentDir.absolutePath != rootDir.absolutePath) {
                        Button(
                            onClick = { currentDir.parentFile?.let { currentDir = it } },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) { Text("上级") }
                    }
                },
            ) { contentPadding ->
                TransformingLazyColumn(contentPadding = contentPadding, state = listState) {
                    item {
                        ListHeader(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                        ) {
                            Text(if (hasPermission) "选择文件" else "选择文件（专属目录）")
                        }
                    }

                    if (!hasPermission) {
                        item {
                            Text(
                                text = "未授予存储权限，无法读取全盘文件。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                            )
                        }
                        item {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_EXTERNAL_STORAGE,
                                            Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("重新申请权限") }
                        }
                    }

                    if (loading) {
                        item { Text("加载中…", Modifier.fillMaxWidth()) }
                    } else if (entries.isEmpty()) {
                        item { Text("此目录为空", Modifier.fillMaxWidth()) }
                    } else {
                        items(entries.size) { index ->
                            val file = entries[index]
                            Button(
                                onClick = {
                                    if (file.isDirectory) {
                                        currentDir = file
                                    } else if (file.extension.lowercase() in READABLE_EXTENSIONS) {
                                        onFilePicked(file)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .transformedHeight(this, transformationSpec),
                                transformation = SurfaceTransformation(transformationSpec),
                            ) {
                                Text(
                                    text = if (file.isDirectory) "📁 ${file.name}" else file.name,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun File.toUri(context: Context): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", this)

@WearPreviewDevices
@WearPreviewFontScales
@Composable
fun FilesPreview() { FilesScreen(onFilePicked = {}) }
