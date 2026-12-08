package pk.ledger.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// "Khata ink": the deep blue of a ruled register, with the two money colours.
val Gain = Color(0xFF0E9F6E)   // money you got / will get
val Loss = Color(0xFFD64545)   // money you gave / will give
/** Money colours that read well on the ink band. */
val BandGain = Color(0xFF6BE3B0)
val BandLoss = Color(0xFFFF9C94)
private val Ink = Color(0xFF13315C)
private val InkSoft = Color(0xFF5B6B82)
private val Paper = Color(0xFFF4F6F9)
private val Rule = Color(0xFFDCE3EC)

/** Colours not covered by Material: ledger rule lines and the ink band. */
data class LedgerColors(val band: Color, val onBand: Color, val onBandSoft: Color, val rule: Color, val margin: Color, val gain: Color, val loss: Color)

private val LightLedger = LedgerColors(Ink, Color.White, Color(0xFFB7C6DE), Rule, Color(0xFFF0B9B9), Gain, Loss)
private val DarkLedger = LedgerColors(Color(0xFF14233A), Color.White, Color(0xFF93A6C4), Color(0xFF26354B), Color(0xFF5A2E35), Color(0xFF3CCB94), Color(0xFFFF7A72))

private val LightColors = lightColorScheme(
    primary = Ink, onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6F5), onPrimaryContainer = Ink,
    secondary = InkSoft, onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4EAF2), onSecondaryContainer = Ink,
    background = Paper, onBackground = Color(0xFF14202F),
    surface = Color.White, onSurface = Color(0xFF14202F),
    surfaceVariant = Color(0xFFE9EEF4), onSurfaceVariant = InkSoft,
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerLow = Paper,
    outline = Color(0xFFB9C4D3), outlineVariant = Rule,
    error = Loss
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBBF0), onPrimary = Color(0xFF0A1A33),
    primaryContainer = Color(0xFF223A5E), onPrimaryContainer = Color(0xFFDCE6F5),
    secondary = Color(0xFF93A6C4), onSecondary = Color(0xFF0D1420),
    secondaryContainer = Color(0xFF223047), onSecondaryContainer = Color(0xFFDCE6F5),
    background = Color(0xFF0D1420), onBackground = Color(0xFFE3E9F2),
    surface = Color(0xFF152033), onSurface = Color(0xFFE3E9F2),
    surfaceVariant = Color(0xFF1C2A40), onSurfaceVariant = Color(0xFF93A6C4),
    surfaceContainer = Color(0xFF152033), surfaceContainerHigh = Color(0xFF1A2639), surfaceContainerLow = Color(0xFF0D1420),
    outline = Color(0xFF3A4A62), outlineVariant = Color(0xFF26354B),
    error = Color(0xFFFF7A72)
)

private val Type = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
)

private val ShapeSet = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
)

private val LocalLedger = staticCompositionLocalOf { LightLedger }

object Ledger {
    val colors: LedgerColors
        @Composable @ReadOnlyComposable get() = LocalLedger.current
}

@Composable
fun LedgerTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalLedger provides if (dark) DarkLedger else LightLedger) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = Type, shapes = ShapeSet, content = content)
    }
}
