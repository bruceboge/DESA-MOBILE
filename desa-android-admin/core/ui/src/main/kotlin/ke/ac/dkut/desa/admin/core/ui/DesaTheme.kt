package ke.ac.dkut.desa.admin.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DesaColors {
    val PrimaryNavy = Color(0xFF071325)
    val DeepNavy = Color(0xFF050D1A)
    val ElevatedNavy = Color(0xFF0E1F3A)
    val Gold = Color(0xFFE5A93C)
    val GoldDark = Color(0xFFC58A1E)
    val SlateSurface = Color(0xFFF8FAFC)
    val SlateCard = Color(0xFFFFFFFF)
    val SlateBorder = Color(0xFFE2E8F0)
    val SlateText = Color(0xFF334155)
    val SlateMuted = Color(0xFF64748B)
    val SuccessGreen = Color(0xFF15803D)
    val WarningAmber = Color(0xFFB45309)
    val DangerRed = Color(0xFFB91C1C)
}

private val LightColorScheme = lightColorScheme(
    primary = DesaColors.PrimaryNavy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = DesaColors.DeepNavy,
    secondary = DesaColors.GoldDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    background = DesaColors.SlateSurface,
    onBackground = DesaColors.PrimaryNavy,
    surface = DesaColors.SlateCard,
    onSurface = DesaColors.PrimaryNavy,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = DesaColors.SlateText,
    outline = DesaColors.SlateBorder,
    error = DesaColors.DangerRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DesaColors.Gold,
    onPrimary = DesaColors.DeepNavy,
    primaryContainer = DesaColors.ElevatedNavy,
    onPrimaryContainer = Color.White,
    secondary = DesaColors.Gold,
    onSecondary = DesaColors.DeepNavy,
    secondaryContainer = Color(0xFF2D2310),
    onSecondaryContainer = DesaColors.Gold,
    background = DesaColors.DeepNavy,
    onBackground = Color(0xFFF1F5F9),
    surface = DesaColors.PrimaryNavy,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = DesaColors.ElevatedNavy,
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF1E3252),
    error = Color(0xFFF87171),
    onError = DesaColors.DeepNavy
)

private val DesaTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun DesaAdminTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colors,
        typography = DesaTypography,
        content = content
    )
}
