package kz.adisk.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kz.adisk.app.cloud.GoogleAuth

/**
 * Получает токен Google Drive. Если Google нужно подтверждение пользователя,
 * показывает системное окно выбора аккаунта и согласия.
 */
class GoogleAuthorizer(private val context: Context, private val scope: CoroutineScope) {
    internal var launcher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var onToken: ((String) -> Unit)? = null
    private var onError: ((String) -> Unit)? = null

    fun request(email: String?, onToken: (String) -> Unit, onError: (String) -> Unit) {
        this.onToken = onToken
        this.onError = onError
        scope.launch {
            try {
                val result = GoogleAuth.authorize(context, email)
                val pending = result.pendingIntent
                if (result.hasResolution() && pending != null) {
                    val consent = launcher ?: error("Окно входа недоступно")
                    consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else {
                    deliver(result)
                }
            } catch (e: Exception) {
                onError(e.message ?: "Не удалось войти в Google")
            }
        }
    }

    internal fun onConsentResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) {
            // Google часто возвращает «отмену» и тогда, когда приложение не зарегистрировано.
            // Пробуем достать настоящую причину из ответа.
            val reason = if (data == null) null else runCatching {
                GoogleAuth.resultFromIntent(context, data)
                null
            }.exceptionOrNull()?.message
            onError?.invoke(
                reason ?: ("Google закрыл окно входа без доступа. Если вы не нажимали «Отмена», " +
                    "значит Google не узнал приложение: проверьте в Google Cloud клиент Android " +
                    "(пакет kz.adisk.app и SHA-1), включённый Google Drive API и свой Gmail в списке Test users.")
            )
            return
        }
        try {
            deliver(GoogleAuth.resultFromIntent(context, data))
        } catch (e: Exception) {
            onError?.invoke(e.message ?: "Не удалось войти в Google")
        }
    }

    private fun deliver(result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank()) onError?.invoke("Google не выдал доступ к Диску.")
        else onToken?.invoke(token)
    }
}

@Composable
fun rememberGoogleAuthorizer(): GoogleAuthorizer {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authorizer = remember { GoogleAuthorizer(context, scope) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result -> authorizer.onConsentResult(result.resultCode, result.data) }
    authorizer.launcher = launcher
    return authorizer
}
