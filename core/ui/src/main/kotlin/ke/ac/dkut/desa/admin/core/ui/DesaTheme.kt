package ke.ac.dkut.desa.admin.core.ui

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
    val White = Color(0xFFFFFFFF)
    val OffWhiteCanvas = Color(0xFFE8EEF6)
    val PrimaryNavy = Color(0xFF0B1F3A)
    val DeepNavy = Color(0xFF061326)
    val ElevatedNavy = Color(0xFF132D52)
    val Gold = Color(0xFFD99B26)
    val GoldBright = Color(0xFFE8B44C)
    val GoldSoft = Color(0xFFFEF3C7)
    val GoldDark = Color(0xFF9A6700)
    val SlateSurface = OffWhiteCanvas
    val SlateCard = White
    val SlateBorder = Color(0xFFCBD5E1)
    val SlateText = Color(0xFF334155)
    val SlateMuted = Color(0xFF5E6E85)
    val SuccessGreen = Color(0xFF15803D)
    val WarningAmber = Color(0xFFB45309)
    val DangerRed = Color(0xFFB91C1C)
}

private val LightColorScheme = lightColorScheme(
    primary = DesaColors.PrimaryNavy,
    onPrimary = DesaColors.White,
    primaryContainer = Color(0xFFDCE5F4),
    onPrimaryContainer = DesaColors.DeepNavy,
    secondary = DesaColors.Gold,
    onSecondary = DesaColors.DeepNavy,
    secondaryContainer = DesaColors.GoldSoft,
    onSecondaryContainer = Color(0xFF452800),
    tertiary = DesaColors.GoldDark,
    onTertiary = DesaColors.White,
    background = DesaColors.OffWhiteCanvas,
    onBackground = DesaColors.DeepNavy,
    surface = DesaColors.White,
    onSurface = DesaColors.DeepNavy,
    surfaceVariant = Color(0xFFE2E9F3),
    onSurfaceVariant = DesaColors.SlateText,
    surfaceContainerLowest = DesaColors.White,
    surfaceContainerLow = DesaColors.White,
    surfaceContainer = DesaColors.White,
    surfaceContainerHigh = Color(0xFFEBF0F7),
    surfaceContainerHighest = Color(0xFFE1E8F2),
    outline = DesaColors.SlateBorder,
    error = DesaColors.DangerRed,
    onError = DesaColors.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DesaColors.GoldBright,
    onPrimary = DesaColors.DeepNavy,
    primaryContainer = DesaColors.ElevatedNavy,
    onPrimaryContainer = DesaColors.White,
    secondary = DesaColors.Gold,
    onSecondary = DesaColors.DeepNavy,
    secondaryContainer = Color(0xFF2D2310),
    onSecondaryContainer = DesaColors.GoldBright,
    background = DesaColors.DeepNavy,
    onBackground = DesaColors.White,
    surface = DesaColors.PrimaryNavy,
    onSurface = DesaColors.White,
    surfaceVariant = DesaColors.ElevatedNavy,
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainerLow = DesaColors.ElevatedNavy,
    surfaceContainer = DesaColors.PrimaryNavy,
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
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colors,
        typography = DesaTypography,
        content = content
    )
}
