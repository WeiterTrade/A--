package kz.adisk.app.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Клиент REST API Яндекс Диска (cloud-api.yandex.net). Объекты адресуются путём «disk:/…». */
class YandexDiskClient(private val token: String) : CloudClient {

    override val rootId = "disk:/"
    override val rootName = "Яндекс Диск"

    override suspend fun about(): CloudAbout = withContext(Dispatchers.IO) {
        val json = getJson("$API/disk")
        val user = json.optJSONObject("user")
        CloudAbout(
            email = user?.optString("login").orEmpty(),
            displayName = user?.optString("display_name").orEmpty(),
            usedBytes = json.optLong("used_space", -1).takeIf { it >= 0 },
            totalBytes = json.optLong("total_space", -1).takeIf { it > 0 },
        )
    }

    override suspend fun list(folderId: String): List<CloudItem> = withContext(Dispatchers.IO) {
        val result = mutableListOf<CloudItem>()
        var offset = 0
        while (true) {
            val url = "$API/disk/resources?path=${enc(folderId)}&limit=$PAGE&offset=$offset&sort=name" +
                "&fields=_embedded.total,_embedded.items.name,_embedded.items.path,_embedded.items.type," +
                "_embedded.items.size,_embedded.items.mime_type,_embedded.items.modified"
            val embedded = getJson(url).optJSONObject("_embedded") ?: break
            val items = embedded.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val o = items.getJSONObject(i)
                val isDir = o.optString("type") == "dir"
                result += CloudItem(
                    id = o.getString("path"),
                    name = o.optString("name"),
                    isFolder = isDir,
                    mimeType = if (isDir) "" else o.optString("mime_type"),
                    size = if (isDir) null else o.optLong("size", -1).takeIf { it >= 0 },
                    modified = o.optString("modified").ifBlank { null },
                )
            }
            offset += items.length()
            if (items.length() == 0 || offset >= embedded.optInt("total", 0)) break
        }
        // Сначала папки, потом файлы — как в Google Drive.
        result.sortedWith(compareBy<CloudItem>({ !it.isFolder }, { it.name.lowercase() }))
    }

    override suspend fun download(item: CloudItem, target: File, onProgress: (Float) -> Unit): String =
        withContext(Dispatchers.IO) {
            // Яндекс выдаёт временную прямую ссылку на файл.
            val href = getJson("$API/disk/resources/download?path=${enc(item.id)}").getString("href")
            val connection = (URL(href).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            try {
                if (connection.responseCode !in 200..299) {
                    throw IOException("Яндекс Диск не отдал файл (код ${connection.responseCode})")
                }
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
            item.mimeType.ifBlank { "application/octet-stream" }
        }

    private fun getJson(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "OAuth $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code == 401) throw CloudAuthException("Срок входа в Яндекс истёк, нужно войти снова.")
            if (code !in 200..299) {
                val body = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val message = runCatching { JSONObject(body).optString("message") }.getOrNull()
                throw IOException("Яндекс Диск ответил ошибкой $code: ${message ?: body.take(200)}")
            }
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val API = "https://cloud-api.yandex.net/v1"
        const val PAGE = 500
        fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
