package top.jorinedu.yilinreading.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

/**
 * 统一字号层级：在 Material3 默认样式上微调字号/字重，保留其行高与字距，
 * 让页面里的文字有稳定的 Size/Weight 体系（CARP 的 Repetition）。
 */
private val YilinTypography = Typography().let { base ->
    Typography(
        titleLarge = base.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.copy(fontSize = 16.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 14.sp),
        bodySmall = base.bodySmall.copy(fontSize = 13.sp),
        labelLarge = base.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
        labelMedium = base.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
        labelSmall = base.labelSmall.copy(fontSize = 11.sp),
    )
}

/** 统一圆角：小控件 8dp / 卡片 12dp / 容器 16dp。 */
private val YilinShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

/** 页面通用尺寸，统一边距与卡片规格。 */
object YilinDimens {
    val PagePadding = 16.dp
    val CardHeight = 168.dp
    val CardPadding = 14.dp
    val CardGap = 12.dp
}

@Composable
fun YilinTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = YilinTypography,
        shapes = YilinShapes,
        content = content,
    )
}
