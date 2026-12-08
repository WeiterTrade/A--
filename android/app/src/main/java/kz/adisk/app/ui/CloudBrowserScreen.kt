package kz.adisk.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kz.adisk.app.cloud.CloudAbout
import kz.adisk.app.cloud.CloudAuthException
import kz.adisk.app.cloud.CloudItem
import kz.adisk.app.cloud.CloudClient
import kz.adisk.app.data.Storage
import java.io.File

private data class Folder(val id: String, val name: String)

/**
 * Обозреватель файлов любого облака. [connect] выдаёт готовый клиент облака
 * (при необходимости показывая окно входа) или сообщение об ошибке.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBrowserScreen(
    storage: Storage,
    connect: (onClient: (CloudClient) -> Unit, onError: (String) -> Unit) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var client by remember { mutableStateOf<CloudClient?>(null) }
    var authAttempts by remember { mutableIntStateOf(0) }
    var path by remember { mutableStateOf<List<Folder>>(emptyList()) }
    var items by remember { mutableStateOf<List<CloudItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var about by remember { mutableStateOf<CloudAbout?>(null) }
    var download by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var openedPdf by remember { mutableStateOf<Uri?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun signIn() {
        loading = true
        error = null
        authAttempts++
        connect(
            { connected ->
                if (path.isEmpty()) path = listOf(Folder(connected.rootId, connected.rootName))
                client = connected
            },
            {
                error = it
                loading = false
            },
        )
    }

    LaunchedEffect(Unit) { signIn() }

    LaunchedEffect(client, path, reload) {
        val cloud = client ?: return@LaunchedEffect
        val folder = path.lastOrNull() ?: return@LaunchedEffect
        loading = true
        error = null
        try {
            if (about == null) about = runCatching { cloud.about() }.getOrNull()
            items = cloud.list(folder.id)
            authAttempts = 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: CloudAuthException) {
            if (authAttempts < 2) signIn() else error = e.message
        } catch (e: Exception) {
            error = e.message ?: "Не удалось загрузить список файлов"
        }
        loading = false
    }

    fun openItem(item: CloudItem) {
        val cloud = client ?: return
        if (item.isFolder) {
            path = path + Folder(item.id, item.name)
            return
        }
        if (download != null) return
        scope.launch {
            download = item.name to 0f
            try {
                val dir = File(context.cacheDir, "downloads/${Integer.toHexString(item.id.hashCode())}")
                val file = File(dir, cloud.localFileName(item))
                val mime = cloud.download(item, file) { progress ->
                    download = item.name to progress
                }
                if (mime == "application/pdf") openedPdf = Uri.fromFile(file)
                else openWithOtherApp(context, file, mime)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, e.message ?: "Не удалось скачать файл", Toast.LENGTH_LONG).show()
            } finally {
                download = null
            }
        }
    }

    val pdf = openedPdf
    if (pdf != null) {
        PdfViewerScreen(uri = pdf, onBack = { openedPdf = null })
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(path.lastOrNull()?.name ?: storage.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                storage.login.ifBlank { storage.name },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (path.size > 1) path = path.dropLast(1) else onBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                        }
                    },
                    actions = {
                        IconButton(onClick = { if (client == null) signIn() else reload++ }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Обновить")
                        }
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Отключить")
                        }
                    },
                )
            },
            bottomBar = {
                val current = download
                if (current != null) {
                    Surface(tonalElevation = 3.dp) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("Скачивание: ${current.first}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.size(8.dp))
                            if (current.second > 0f) {
                                LinearProgressIndicator(progress = { current.second }, modifier = Modifier.fillMaxWidth())
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                val message = error
                when {
                    message != null -> Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(message, textAlign = TextAlign.Center)
                        Button(onClick = { signIn() }) { Text("Повторить вход") }
                    }
                    loading && items.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        val used = about?.usedBytes
                        val total = about?.totalBytes
                        if (path.size == 1 && used != null) {
                            item {
                                Text(
                                    "Занято ${formatSize(used)}" +
                                        (total?.let { " из ${formatSize(it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                        if (loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                        if (items.isEmpty() && !loading) {
                            item {
                                Text(
                                    "Папка пуста",
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        items(items, key = { it.id }) { item ->
                            FileRow(item, onClick = { openItem(item) })
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }

    BackHandler(enabled = pdf == null && path.size > 1) { path = path.dropLast(1) }
    BackHandler(enabled = pdf != null) { openedPdf = null }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Отключить «${storage.name}»?") },
            text = { Text("Диск пропадёт из А-Диска. Файлы в самом облаке не удаляются.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Отключить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun FileRow(item: CloudItem, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            iconFor(item),
            contentDescription = null,
            tint = if (item.isFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                item.size?.let { formatSize(it) },
                item.modified?.take(10),
            ).joinToString(" · ")
            if (details.isNotBlank()) {
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun iconFor(item: CloudItem): ImageVector = when {
    item.isFolder -> Icons.Filled.Folder
    item.mimeType == "application/pdf" -> Icons.Filled.PictureAsPdf
    item.mimeType.startsWith("image/") -> Icons.Filled.Image
    item.mimeType.startsWith("video/") -> Icons.Filled.Movie
    item.mimeType.startsWith("audio/") -> Icons.Filled.MusicNote
    item.mimeType.startsWith("application/vnd.google-apps.") || item.mimeType.startsWith("text/") ->
        Icons.Filled.Description
    else -> Icons.Filled.InsertDriveFile
}

fun formatSize(bytes: Long): String {
    val units = listOf("Б", "КБ", "МБ", "ГБ", "ТБ")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "$bytes Б" else String.format(java.util.Locale.getDefault(), "%.1f %s", value, units[unit])
}

private fun openWithOtherApp(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mime.ifBlank { "*/*" })
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(intent, "Открыть с помощью"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Нет приложения, которое умеет открывать этот файл", Toast.LENGTH_LONG).show()
    }
}
