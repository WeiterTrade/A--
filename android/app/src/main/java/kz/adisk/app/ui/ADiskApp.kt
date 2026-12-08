package kz.adisk.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kz.adisk.app.data.Storage
import kz.adisk.app.data.StorageRepository
import kz.adisk.app.data.StorageType
import kz.adisk.app.data.TokenStore
import kz.adisk.app.cloud.GoogleDriveClient
import kz.adisk.app.cloud.YandexDiskClient

/** Экраны приложения. */
sealed interface Screen {
    data object Home : Screen
    data object AddStorage : Screen
    data class StorageDetails(val storage: Storage) : Screen
    data class Pdf(val uri: Uri) : Screen
}

@Composable
fun ADiskApp(externalPdf: Uri?, onExternalPdfShown: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { StorageRepository(context.applicationContext) }
    var storages by remember { mutableStateOf(repository.load()) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val tokens = remember { TokenStore(context.applicationContext) }
    val googleAuthorizer = rememberGoogleAuthorizer()

    fun updateStorages(list: List<Storage>) {
        storages = list
        repository.save(list)
    }

    // PDF, открытый из другого приложения через «Открыть с помощью».
    LaunchedEffect(externalPdf) {
        if (externalPdf != null) {
            screen = Screen.Pdf(externalPdf)
            onExternalPdfShown()
        }
    }

    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    when (val current = screen) {
        Screen.Home -> HomeScreen(
            storages = storages,
            onAddStorage = { screen = Screen.AddStorage },
            onOpenStorage = { screen = Screen.StorageDetails(it) },
            onOpenPdf = { screen = Screen.Pdf(it) },
        )
        Screen.AddStorage -> AddStorageScreen(
            onBack = { screen = Screen.Home },
            onAdd = { storage ->
                updateStorages(storages + storage)
                screen = Screen.Home
            },
        )
        is Screen.StorageDetails -> {
            val storage = current.storage
            val remove = {
                tokens.remove(storage.id)
                updateStorages(storages.filterNot { it.id == storage.id })
                screen = Screen.Home
            }
            when (storage.type) {
                StorageType.GOOGLE_DRIVE -> CloudBrowserScreen(
                    storage = storage,
                    connect = { onClient, onError ->
                        googleAuthorizer.request(
                            email = storage.login.ifBlank { null },
                            onToken = { onClient(GoogleDriveClient(it)) },
                            onError = onError,
                        )
                    },
                    onBack = { screen = Screen.Home },
                    onDelete = remove,
                )
                StorageType.YANDEX -> CloudBrowserScreen(
                    storage = storage,
                    connect = { onClient, onError ->
                        val token = tokens.get(storage.id)
                        if (token == null) onError("Вход в Яндекс не сохранён. Отключите этот диск и подключите заново.")
                        else onClient(YandexDiskClient(token))
                    },
                    onBack = { screen = Screen.Home },
                    onDelete = remove,
                )
                else -> StorageDetailsScreen(
                    storage = storage,
                    onBack = { screen = Screen.Home },
                    onDelete = remove,
                )
            }
        }
        is Screen.Pdf -> PdfViewerScreen(uri = current.uri, onBack = { screen = Screen.Home })
    }
}
