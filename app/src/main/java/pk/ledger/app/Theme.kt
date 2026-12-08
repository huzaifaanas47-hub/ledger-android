package pk.ledger.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Gain = Color(0xFF12A36B)   // money you received / will get
val Loss = Color(0xFFE0524A)   // money you gave / will give

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B8F5B),
    onPrimary = Color.White,
    background = Color(0xFFF4F7F5),
    surface = Color.White,
    surfaceVariant = Color(0xFFE3EDE8)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3DD598),
    onPrimary = Color(0xFF00382A),
    background = Color(0xFF0F1512),
    surface = Color(0xFF18201C),
    surfaceVariant = Color(0xFF233029)
)

@Composable
fun LedgerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}
