package top.tiantaishiju.twinstudy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object TwinColors {
    val BgCanvas = Color(0xFFFAF7F2)
    val SurfaceCard = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF3EDE3)
    val BorderSubtle = Color(0xFFEAE3D8)
    val SagePrimary = Color(0xFF2F6F5E)
    val SageContainer = Color(0xFFE2F0EB)
    val CoralPartner = Color(0xFFA54331)
    val CoralContainer = Color(0xFFFBEAE5)
    val AmberStarlight = Color(0xFF855711)
    val AmberContainer = Color(0xFFFDF3E1)
    val InkPrimary = Color(0xFF1E2926)
    val InkSecondary = Color(0xFF66736E)
    val ErrorRed = Color(0xFFBA3B3B)
    val ErrorContainer = Color(0xFFFDECEC)
}

private val TwinLightColorScheme = lightColorScheme(
    primary = TwinColors.SagePrimary,
    onPrimary = Color.White,
    primaryContainer = TwinColors.SageContainer,
    onPrimaryContainer = TwinColors.InkPrimary,
    secondary = TwinColors.CoralPartner,
    onSecondary = Color.White,
    secondaryContainer = TwinColors.CoralContainer,
    onSecondaryContainer = TwinColors.InkPrimary,
    tertiary = TwinColors.AmberStarlight,
    onTertiary = Color.White,
    tertiaryContainer = TwinColors.AmberContainer,
    onTertiaryContainer = TwinColors.InkPrimary,
    background = TwinColors.BgCanvas,
    onBackground = TwinColors.InkPrimary,
    surface = TwinColors.SurfaceCard,
    onSurface = TwinColors.InkPrimary,
    surfaceVariant = TwinColors.SurfaceMuted,
    onSurfaceVariant = TwinColors.InkSecondary,
    outline = TwinColors.BorderSubtle,
    error = TwinColors.ErrorRed,
    errorContainer = TwinColors.ErrorContainer,
    onError = Color.White,
    onErrorContainer = TwinColors.ErrorRed
)

private val TwinTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun TwinStudyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TwinLightColorScheme,
        typography = TwinTypography,
        content = content
    )
}
