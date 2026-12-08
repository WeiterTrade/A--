package kz.adisk.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import kz.adisk.app.ui.ADiskApp
import kz.adisk.app.ui.ADiskTheme

object BuildInfo {
    val versionName: String get() = BuildConfig.VERSION_NAME
}

class MainActivity : ComponentActivity() {

    private val externalPdf = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) externalPdf.value = pdfFrom(intent)
        setContent {
            ADiskTheme {
                ADiskApp(
                    externalPdf = externalPdf.value,
                    onExternalPdfShown = { externalPdf.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pdfFrom(intent)?.let { externalPdf.value = it }
    }

    private fun pdfFrom(intent: Intent?): Uri? =
        if (intent?.action == Intent.ACTION_VIEW) intent.data else null
}
