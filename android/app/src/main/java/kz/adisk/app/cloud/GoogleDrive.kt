package kz.adisk.app.cloud

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Файл или папка в облаке. */
data class CloudItem(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val mimeType: String,
    val size: Long?,
    val modified: String?,
)

data class CloudAbout(val email: String, val displayName: String, val usedBytes: Long?, val totalBytes: Long?)

class CloudAuthException(message: String) : IOException(message)

/**
 * Вход в Google: системное окно Google Play Services, где пользователь выбирает аккаунт
 * и подтверждает доступ к Диску. Пароль приложение не видит.
 */
object GoogleAuth {
    private val driveScope = Scope("https://www.googleapis.com/auth/drive")

    private fun request(email: String?): AuthorizationRequest {
        val builder = AuthorizationRequest.builder().setRequestedScopes(listOf(driveScope))
        if (email != null) builder.setAccount(Account(email, "com.google"))
        return builder.build()
    }

    /** Если в результате hasResolution() == true, нужно показать окно подтверждения. */
    suspend fun authorize(context: Context, email: String?): AuthorizationResult =
        try {
            Identity.getAuthorizationClient(context).authorize(request(email)).await()
        } catch (e: ApiException) {
            throw CloudAuthException(describe(e))
        }

    fun resultFromIntent(context: Context, data: Intent?): AuthorizationResult =
        try {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        } catch (e: ApiException) {
            throw CloudAuthException(describe(e))
        }

    fun describe(e: ApiException): String = when (e.statusCode) {
        CommonStatusCodes.DEVELOPER_ERROR ->
            "Приложение ещё не зарегистрировано в Google Cloud (нужен OAuth-клиент для Android с кодом ${e.statusCode})."
        CommonStatusCodes.CANCELED -> "Вход отменён."
        CommonStatusCodes.NETWORK_ERROR -> "Нет подключения к интернету."
        else -> "Google отказал во входе (код ${e.statusCode}): ${e.message ?: ""}"
    }
}

/** Клиент Google Drive API v3. Все запросы — по HTTPS с токеном доступа. */
class GoogleDriveClient(private val accessToken: String) {

    suspend fun about(): CloudAbout = withContext(Dispatchers.IO) {
        val json = getJson("$API/about?fields=user(emailAddress,displayName),storageQuota(limit,usage)")
        val user = json.getJSONObject("user")
        val quota = json.optJSONObject("storageQuota")
        CloudAbout(
            email = user.optString("emailAddress"),
            displayName = user.optString("displayName"),
            usedBytes = quota?.optString("usage")?.toLongOrNull(),
            totalBytes = quota?.optString("limit")?.toLongOrNull(),
        )
    }

    suspend fun list(folderId: String): List<CloudItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<CloudItem>()
        var pageToken: String? = null
        val query = enc("'$folderId' in parents and trashed = false")
        do {
            val url = buildString {
                append("$API/files?q=$query&pageSize=1000&orderBy=folder,name")
                append("&fields=nextPageToken,files(id,name,mimeType,size,modifiedTime)")
                append("&supportsAllDrives=true&includeItemsFromAllDrives=true")
                if (pageToken != null) append("&pageToken=").append(enc(pageToken!!))
            }
            val json = getJson(url)
            val files = json.optJSONArray("files")
            if (files != null) {
                for (i in 0 until files.length()) {
                    val f = files.getJSONObject(i)
                    val mime = f.optString("mimeType")
                    result += CloudItem(
                        id = f.getString("id"),
                        name = f.optString("name"),
                        isFolder = mime == FOLDER_MIME,
                        mimeType = mime,
                        size = f.optString("size").toLongOrNull(),
                        modified = f.optString("modifiedTime").ifBlank { null },
                    )
                }
            }
            pageToken = json.optString("nextPageToken").ifBlank { null }
        } while (pageToken != null)
        result
    }

    /**
     * Скачивает файл в [target]. Документы Google (Документы, Таблицы, Презентации)
     * сохраняются как PDF. Возвращает MIME-тип скачанного файла.
     */
    suspend fun download(item: CloudItem, target: File, onProgress: (Float) -> Unit): String =
        withContext(Dispatchers.IO) {
            val isGoogleDoc = item.mimeType.startsWith("application/vnd.google-apps.")
            val url = if (isGoogleDoc) {
                "$API/files/${item.id}/export?mimeType=application/pdf"
            } else {
                "$API/files/${item.id}?alt=media&supportsAllDrives=true"
            }
            val connection = open(url)
            try {
                check(connection)
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: item.size ?: -1L
                target.parentFile?.mkdirs()
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (isGoogleDoc) "application/pdf" else item.mimeType
        }

    private fun getJson(url: String): JSONObject {
        val connection = open(url)
        try {
            check(connection)
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }

    private fun check(connection: HttpURLConnection) {
        val code = connection.responseCode
        if (code == 401) throw CloudAuthException("Срок входа истёк, нужно войти снова.")
        if (code !in 200..299) {
            val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val message = runCatching {
                JSONObject(body).getJSONObject("error").getString("message")
            }.getOrDefault(body.take(200))
            throw IOException("Google Drive ответил ошибкой $code: $message")
        }
    }

    companion object {
        const val ROOT = "root"
        private const val API = "https://www.googleapis.com/drive/v3"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
        private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
    }
}
