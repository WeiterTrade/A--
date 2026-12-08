package kz.adisk.app.cloud

import java.io.File
import java.io.IOException

/** Файл или папка в облаке. [id] — то, по чему облако находит объект (id или путь). */
data class CloudItem(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val mimeType: String,
    val size: Long?,
    val modified: String?,
)

data class CloudAbout(val email: String, val displayName: String, val usedBytes: Long?, val totalBytes: Long?)

/** Ошибка входа: токен истёк или отозван, нужно войти снова. */
class CloudAuthException(message: String) : IOException(message)

/** Общий интерфейс всех облаков: обозреватель файлов работает только через него. */
interface CloudClient {
    val rootId: String
    val rootName: String

    suspend fun about(): CloudAbout
    suspend fun list(folderId: String): List<CloudItem>

    /** Скачивает файл и возвращает MIME-тип скачанного. */
    suspend fun download(item: CloudItem, target: File, onProgress: (Float) -> Unit): String

    /** Имя файла на телефоне после скачивания. */
    fun localFileName(item: CloudItem): String = item.name.replace('/', '_')
}
