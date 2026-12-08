package top.tiantaishiju.twinstudy.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 同桌 Deskmate 暖纸松绿配色 + 动效/布局基础令牌（供保留的设置页与更新弹窗共用）。
 */
object TwinColors {
    val BgCanvas = Color(0xFFFAF7F2)
    val SurfaceCard = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF3EDE3)
    val SurfaceSunken = Color(0xFFEDE6DA)
    val BorderSubtle = Color(0xFFEAE3D8)
    val BorderStrong = Color(0xFFD9D0C2)

    val SagePrimary = Color(0xFF2F6F5E)
    val SagePressed = Color(0xFF24574A)
    val SageContainer = Color(0xFFE2F0EB)

    val CoralPartner = Color(0xFFD96B52)
    val CoralContainer = Color(0xFFFBEAE5)

    val AmberStarlight = Color(0xFFC98A2C)
    val AmberContainer = Color(0xFFFDF3E1)

    val InkPrimary = Color(0xFF1E2926)
    val InkSecondary = Color(0xFF66736E)
    val InkTertiary = Color(0xFF8C9792)
    val InkDisabled = Color(0xFFB7BFBC)

    val ErrorRed = Color(0xFFBA3B3B)
    val ErrorContainer = Color(0xFFFDECEC)

    val InverseSurface = Color(0xFF1E2926)
    val OnInverse = Color(0xFFFAF7F2)
}

object TwinSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 40.dp

    val page = 16.dp
    val card = 16.dp
    val stack = 12.dp
    val section = 24.dp
}

object TwinShapes {
    val control = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val pill = RoundedCornerShape(percent = 50)
    val small = RoundedCornerShape(8.dp)
}

object TwinMotion {
    val EaseStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EaseExit: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val SHORT = 160
    const val MEDIUM = 260
    const val LONG = 420

    fun <T> standard(durationMillis: Int = MEDIUM): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = EaseStandard)

    fun <T> exit(durationMillis: Int = SHORT): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = EaseExit)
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
    headlineLarge = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp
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
