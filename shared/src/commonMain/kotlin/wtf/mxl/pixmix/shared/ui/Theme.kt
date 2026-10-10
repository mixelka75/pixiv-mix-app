package wtf.mxl.pixmix.shared.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFAC78),
    onPrimary = Color(0xFF42210F),
    primaryContainer = Color(0xFF593320),
    onPrimaryContainer = Color(0xFFFFDCC5),
    secondary = Color(0xFFBACBB5),
    onSecondary = Color(0xFF263624),
    secondaryContainer = Color(0xFF374634),
    onSecondaryContainer = Color(0xFFDDEAD7),
    tertiary = Color(0xFFDDC38E),
    background = Color(0xFF171916),
    onBackground = Color(0xFFEDEEE7),
    surface = Color(0xFF21241F),
    onSurface = Color(0xFFEDEEE7),
    surfaceVariant = Color(0xFF30362D),
    onSurfaceVariant = Color(0xFFB9BEB3),
    outline = Color(0xFF899081),
    outlineVariant = Color(0xFF41473C),
    inverseSurface = Color(0xFFEDEEE7),
    inverseOnSurface = Color(0xFF272B24),
    inversePrimary = Color(0xFFB84D1D),
    scrim = Color(0xCC000000),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFBA4E1D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7D8),
    onPrimaryContainer = Color(0xFF74320F),
    secondary = Color(0xFF52684C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5ECDE),
    onSecondaryContainer = Color(0xFF34452F),
    tertiary = Color(0xFF79602F),
    background = Color(0xFFF6F4EE),
    onBackground = Color(0xFF272B24),
    surface = Color(0xFFFFFEFA),
    onSurface = Color(0xFF272B24),
    surfaceVariant = Color(0xFFECEDE5),
    onSurfaceVariant = Color(0xFF60675B),
    outline = Color(0xFF7C8473),
    outlineVariant = Color(0xFFD9DDD1),
    inverseSurface = Color(0xFF272B24),
    inverseOnSurface = Color(0xFFF4F3EA),
    inversePrimary = Color(0xFFFFAC78),
    scrim = Color(0xCC000000),
)

private val GalleryTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 58.sp, letterSpacing = (-1.5).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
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
