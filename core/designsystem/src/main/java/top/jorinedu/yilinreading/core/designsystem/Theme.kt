package top.jorinedu.yilinreading.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 取网页版的墨绿主色与暖色强调色，保证 App 与网页观感一致。
private val LightColors = lightColorScheme(
    primary = Color(0xFF2F7D6E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EDE7),
    onPrimaryContainer = Color(0xFF0B2B25),
    secondary = Color(0xFFB4553F),
    onSecondary = Color.White,
    background = Color(0xFFF7F9F8),
    onBackground = Color(0xFF101614),
    surface = Color.White,
    onSurface = Color(0xFF101614),
    surfaceVariant = Color(0xFFE7EEEB),
    onSurfaceVariant = Color(0xFF3B4A45),
    outline = Color(0xFF97A6A1),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FC3B3),
    onPrimary = Color(0xFF10231F),
    primaryContainer = Color(0xFF24443C),
    onPrimaryContainer = Color(0xFFD5EDE7),
    secondary = Color(0xFFE8A392),
    onSecondary = Color(0xFF35130C),
    background = Color(0xFF0D100F),
    onBackground = Color(0xFFF2F6F4),
    surface = Color(0xFF161C1A),
    onSurface = Color(0xFFF2F6F4),
    surfaceVariant = Color(0xFF2A332F),
    onSurfaceVariant = Color(0xFFC9D5D1),
    outline = Color(0xFF7C8A85),
)

@Composable
fun YilinTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
