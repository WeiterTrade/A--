package kz.adisk.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Как пользователь входит в хранилище. */
enum class AuthKind { OAUTH, LOGIN_PASSWORD, SERVER_LOGIN, ACCESS_KEYS }

/** Типы хранилищ из ТЗ (раздел «Поддерживаемые хранилища»). */
enum class StorageType(
    val title: String,
    val rcloneBackend: String,
    val auth: AuthKind,
    val hint: String,
) {
    MAILRU("Облако Mail.ru", "mailru", AuthKind.LOGIN_PASSWORD, "Почта и пароль для внешних приложений"),
    YANDEX("Яндекс Диск", "yandex", AuthKind.OAUTH, "Вход через браузер"),
    GOOGLE_DRIVE("Google Drive", "drive", AuthKind.OAUTH, "Вход через браузер"),
    DROPBOX("Dropbox", "dropbox", AuthKind.OAUTH, "Вход через браузер"),
    ONEDRIVE("OneDrive", "onedrive", AuthKind.OAUTH, "Вход через браузер"),
    BOX("Box", "box", AuthKind.OAUTH, "Вход через браузер"),
    WEBDAV("WebDAV / Nextcloud", "webdav", AuthKind.SERVER_LOGIN, "Адрес сервера, логин и пароль"),
    S3("S3 (VK Cloud, Selectel, Amazon)", "s3", AuthKind.ACCESS_KEYS, "Адрес, ключ доступа и секрет"),
    SFTP("SFTP", "sftp", AuthKind.SERVER_LOGIN, "Адрес сервера, логин и пароль"),
    FTP("FTP", "ftp", AuthKind.SERVER_LOGIN, "Адрес сервера, логин и пароль"),
    SMB("Сетевая папка Windows (SMB)", "smb", AuthKind.SERVER_LOGIN, "Адрес, логин и пароль"),
}

data class Storage(
    val id: String = UUID.randomUUID().toString(),
    val type: StorageType,
    val name: String,
    val server: String = "",
    val login: String = "",
)

/**
 * Хранит список подключённых хранилищ на устройстве.
 * Пароли и токены сюда не записываются: в следующей версии они уйдут в Android Keystore.
 */
class StorageRepository(context: Context) {
    private val prefs = context.getSharedPreferences("storages", Context.MODE_PRIVATE)

    fun load(): List<Storage> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.getJSONObject(i)
                val type = runCatching { StorageType.valueOf(o.getString("type")) }.getOrNull()
                    ?: return@mapNotNull null
                Storage(
                    id = o.getString("id"),
                    type = type,
                    name = o.getString("name"),
                    server = o.optString("server"),
                    login = o.optString("login"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(list: List<Storage>) {
        val array = JSONArray()
        list.forEach { s ->
            array.put(
                JSONObject()
                    .put("id", s.id)
                    .put("type", s.type.name)
                    .put("name", s.name)
                    .put("server", s.server)
                    .put("login", s.login)
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "list"
    }
}
