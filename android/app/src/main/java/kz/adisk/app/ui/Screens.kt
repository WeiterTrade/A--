package kz.adisk.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import com.yandex.authsdk.YandexAuthLoginOptions
import com.yandex.authsdk.YandexAuthOptions
import com.yandex.authsdk.YandexAuthResult
import com.yandex.authsdk.YandexAuthSdk
import kz.adisk.app.BuildConfig
import kz.adisk.app.cloud.GoogleDriveClient
import kz.adisk.app.cloud.YandexDiskClient
import kz.adisk.app.data.TokenStore
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kz.adisk.app.BuildInfo
import kz.adisk.app.data.AuthKind
import kz.adisk.app.data.Storage
import kz.adisk.app.data.StorageType

// ---------- Главный экран ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    storages: List<Storage>,
    onAddStorage: () -> Unit,
    onOpenStorage: (Storage) -> Unit,
    onOpenPdf: (Uri) -> Unit,
) {
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onOpenPdf(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("А-Диск") },
                actions = {
                    IconButton(onClick = { pickPdf.launch(arrayOf("application/pdf")) }) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Открыть PDF")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddStorage,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Подключить облако") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { TestBuildCard(onOpenPdf = { pickPdf.launch(arrayOf("application/pdf")) }) }
            if (storages.isEmpty()) {
                item {
                    Text(
                        "Облака ещё не подключены. Нажмите «Подключить облако».",
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                item { Text("Мои облака", style = MaterialTheme.typography.titleMedium) }
                items(storages, key = { it.id }) { storage ->
                    StorageRow(storage, onClick = { onOpenStorage(storage) })
                }
            }
        }
    }
}

@Composable
private fun TestBuildCard(onOpenPdf: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Тестовая сборка ${BuildInfo.versionName}", style = MaterialTheme.typography.titleMedium)
            Text(
                "Уже работает: просмотр PDF, Google Drive и Яндекс Диск (вход через окно " +
                    "облака, папки, открытие файлов). Остальные облака пока только в списке.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onOpenPdf) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Открыть PDF с телефона")
            }
        }
    }
}

@Composable
private fun StorageRow(storage: Storage, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Cloud,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column {
                Text(storage.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOf(storage.type.title, storage.login, storage.server)
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------- Добавление хранилища ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStorageScreen(onBack: () -> Unit, onAdd: (Storage) -> Unit) {
    var type by remember { mutableStateOf<StorageType?>(null) }
    var name by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (type == null) "Выберите облако" else type!!.title) },
                navigationIcon = {
                    IconButton(onClick = { if (type == null) onBack() else type = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
            )
        },
    ) { padding ->
        val selected = type
        if (selected == null) {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(StorageType.entries) { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = false, onClick = {
                                type = t
                                name = t.title
                            })
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = false, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(t.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                t.hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else if (selected == StorageType.GOOGLE_DRIVE) {
            GoogleSignInPanel(
                modifier = Modifier.padding(padding),
                onConnected = { email ->
                    onAdd(Storage(type = selected, name = "Google Drive", login = email))
                },
            )
        } else if (selected == StorageType.YANDEX) {
            val context = LocalContext.current
            YandexSignInPanel(
                modifier = Modifier.padding(padding),
                onConnected = { login, token ->
                    val storage = Storage(type = selected, name = "Яндекс Диск", login = login)
                    TokenStore(context.applicationContext).put(storage.id, token)
                    onAdd(storage)
                },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название диска") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selected.auth == AuthKind.SERVER_LOGIN || selected.auth == AuthKind.ACCESS_KEYS) {
                    OutlinedTextField(
                        value = server,
                        onValueChange = { server = it },
                        label = { Text("Адрес сервера") },
                        placeholder = { Text("https://example.com/dav") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (selected.auth != AuthKind.OAUTH) {
                    OutlinedTextField(
                        value = login,
                        onValueChange = { login = it },
                        label = { Text(if (selected.auth == AuthKind.ACCESS_KEYS) "Ключ доступа" else "Логин или почта") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (selected.auth == AuthKind.ACCESS_KEYS) "Секретный ключ" else "Пароль") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    if (selected.auth == AuthKind.OAUTH) {
                        "Вход через браузер появится в следующей сборке. Сейчас облако только добавляется в список."
                    } else {
                        "В этой тестовой сборке пароль не сохраняется и не отправляется: подключение появится в следующей сборке."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onAdd(
                            Storage(
                                type = selected,
                                name = name.ifBlank { selected.title },
                                server = server.trim(),
                                login = login.trim(),
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Добавить")
                }
            }
        }
    }
}

@Composable
private fun GoogleSignInPanel(modifier: Modifier, onConnected: (String) -> Unit) {
    val authorizer = rememberGoogleAuthorizer()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.Cloud,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Text(
            "Откроется окно Google: выберите аккаунт и разрешите доступ к Диску. " +
                "Пароль вводится только в окне Google, А-Диск его не видит.",
            textAlign = TextAlign.Center,
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                error = null
                authorizer.request(
                    email = null,
                    onToken = { token ->
                        scope.launch {
                            try {
                                val about = GoogleDriveClient(token).about()
                                onConnected(about.email)
                            } catch (e: Exception) {
                                error = e.message ?: "Не удалось получить данные аккаунта"
                                busy = false
                            }
                        }
                    },
                    onError = {
                        error = it
                        busy = false
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Подключение…" else "Войти через Google") }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun YandexSignInPanel(modifier: Modifier, onConnected: (login: String, token: String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val configured = BuildConfig.YANDEX_CLIENT_ID.isNotBlank()

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.Cloud,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        if (!configured) {
            Text(
                "Вход через Яндекс заработает, когда приложение будет зарегистрировано " +
                    "на oauth.yandex.ru и его Client ID добавлен в сборку.",
                textAlign = TextAlign.Center,
            )
            return@Column
        }
        val sdk = remember { YandexAuthSdk.create(YandexAuthOptions(context)) }
        val launcher = rememberLauncherForActivityResult(sdk.contract) { result ->
            when (result) {
                is YandexAuthResult.Success -> {
                    val token = result.token.value
                    scope.launch {
                        try {
                            val about = YandexDiskClient(token).about()
                            onConnected(about.email.ifBlank { about.displayName }, token)
                        } catch (e: Exception) {
                            error = e.message ?: "Не удалось открыть Яндекс Диск"
                            busy = false
                        }
                    }
                }
                is YandexAuthResult.Failure -> {
                    error = "Яндекс отказал во входе: ${result.exception.message ?: ""}"
                    busy = false
                }
                else -> {
                    error = "Вход отменён."
                    busy = false
                }
            }
        }
        Text(
            "Откроется окно Яндекса: подтвердите вход и доступ к Диску. " +
                "Если на телефоне есть приложение Яндекса, хватит одного нажатия.",
            textAlign = TextAlign.Center,
        )
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                error = null
                launcher.launch(YandexAuthLoginOptions())
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Подключение…" else "Войти через Яндекс") }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
    }
}

// ---------- Карточка хранилища ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageDetailsScreen(storage: Storage, onBack: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(storage.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Удалить")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoLine("Тип", storage.type.title)
            if (storage.server.isNotBlank()) InfoLine("Сервер", storage.server)
            if (storage.login.isNotBlank()) InfoLine("Логин", storage.login)
            InfoLine("Драйвер", storage.type.rcloneBackend)
            Spacer(Modifier.height(16.dp))
            Text(
                "Список файлов этого облака появится, когда в приложение будет встроен движок rclone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить «${storage.name}»?") },
            text = { Text("Облако пропадёт из списка. Файлы в самом облаке не удаляются.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
