package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF865F),
    onPrimary = Color(0xFF291309),
    primaryContainer = Color(0xFF40251F),
    onPrimaryContainer = Color(0xFFFFAB8F),
    secondary = Color(0xFFE1DFE5),
    onSecondary = Color(0xFF242429),
    secondaryContainer = Color(0xFF382520),
    onSecondaryContainer = Color(0xFFFF997A),
    tertiary = Color(0xFFF4C39F),
    background = Color(0xFF101113),
    onBackground = Color(0xFFF7F7FA),
    surface = Color(0xFF1B1C20),
    onSurface = Color(0xFFF7F7FA),
    surfaceVariant = Color(0xFF292A30),
    onSurfaceVariant = Color(0xFFAFB0BA),
    outline = Color(0xFF85868F),
    outlineVariant = Color(0xFF34353C),
    inverseSurface = Color(0xFFF7F7FA),
    inverseOnSurface = Color(0xFF191A21),
    inversePrimary = Color(0xFFB53C19),
    scrim = Color(0xCC000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFBB3C16),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE9E2),
    onPrimaryContainer = Color(0xFF9D3513),
    secondary = Color(0xFF5A5961),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEDE7),
    onSecondaryContainer = Color(0xFFB23916),
    tertiary = Color(0xFF805632),
    background = Color(0xFFFBFBFD),
    onBackground = Color(0xFF191A21),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191A21),
    surfaceVariant = Color(0xFFEFF0F4),
    onSurfaceVariant = Color(0xFF62646E),
    outline = Color(0xFF868790),
    outlineVariant = Color(0xFFE3E4EA),
    inverseSurface = Color(0xFF191A21),
    inverseOnSurface = Color(0xFFF8F8FA),
    inversePrimary = Color(0xFFFF865F),
    scrim = Color(0xCC000000),
)

private val GalleryTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 58.sp, letterSpacing = (-1.5).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.6).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
)

private val GalleryShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PixMixTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = GalleryTypography,
        shapes = GalleryShapes,
        content = content,
    )
}
