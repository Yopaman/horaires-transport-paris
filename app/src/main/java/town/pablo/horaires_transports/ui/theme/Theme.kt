package town.pablo.horaires_transports.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Brand = Color(0xFF0055C8)      // IDFM-ish blue
private val BrandDark = Color(0xFF8FB4FF)
private val Accent = Color(0xFFE2231A)      // RER red for highlights

private val LightColors = lightColorScheme(
    primary = Brand,
    secondary = Color(0xFF00814F),
    tertiary = Accent,
    background = Color(0xFFF6F7FB),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9ECF3),
)

private val DarkColors = darkColorScheme(
    primary = BrandDark,
    secondary = Color(0xFF6FD6A6),
    tertiary = Color(0xFFFF8A80),
    background = Color(0xFF121317),
    surface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFF2A2D36),
)

@Composable
fun HorairesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content,
    )
}
