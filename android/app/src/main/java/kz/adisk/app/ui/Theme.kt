package kz.adisk.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Blue = Color(0xFF1A56DB)
private val BlueLight = Color(0xFF8AB4F8)

@Composable
fun ADiskTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = BlueLight, secondary = BlueLight)
    } else {
        lightColorScheme(primary = Blue, secondary = Blue)
    }
    MaterialTheme(colorScheme = colors, content = content)
}
