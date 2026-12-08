package kz.adisk.app.data

import android.content.Context

/**
 * Токены доступа облаков (не пароли). Лежат в закрытой папке приложения,
 * недоступной другим программам. Перед публикацией их зашифруем ключом Android Keystore.
 */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("tokens", Context.MODE_PRIVATE)

    fun get(storageId: String): String? = prefs.getString(storageId, null)

    fun put(storageId: String, token: String) {
        prefs.edit().putString(storageId, token).apply()
    }

    fun remove(storageId: String) {
        prefs.edit().remove(storageId).apply()
    }
}
