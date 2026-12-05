package top.tiantaishiju.twinstudy.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 双影共学 2.0 视觉基调：从容 · 秩序 · 克制。
 *
 * - 色彩只表达含义：松绿代表「我」与主操作，陶土代表「Ta」，赭金代表星光。其余一律是纸与墨。
 * - 层级靠字号、字重与留白建立，而不是靠色块和描边堆叠。
 * - 所有页面共用同一套间距、圆角与动效节奏。
 */
object TwinColors {
    // 纸
    val BgCanvas = Color(0xFFF4F2ED)
    val SurfaceCard = Color(0xFFFDFCF9)
    val SurfaceMuted = Color(0xFFEFECE6)
    val SurfaceSunken = Color(0xFFE9E6DF)

    // 线
    val BorderSubtle = Color(0xFFE5E1D8)
    val BorderStrong = Color(0xFFD3CEC3)

    // 墨
    val InkPrimary = Color(0xFF1D2120)
    val InkSecondary = Color(0xFF5F6662)
    val InkTertiary = Color(0xFF959B96)
    val InkDisabled = Color(0xFFBDC1BC)

    // 含义色：我 / 主操作
    val SagePrimary = Color(0xFF2F5D50)
    val SagePressed = Color(0xFF244A40)
    val SageContainer = Color(0xFFE6EDE9)

    // 含义色：Ta
    val CoralPartner = Color(0xFFA35F4A)
    val CoralContainer = Color(0xFFF3E8E2)

    // 含义色：星光
    val AmberStarlight = Color(0xFF94702F)
    val AmberContainer = Color(0xFFF2ECDF)

    // 状态
    val ErrorRed = Color(0xFFAA4A3E)
    val ErrorContainer = Color(0xFFF5E6E2)

    // 反白：Snackbar、深色胶囊
    val InverseSurface = Color(0xFF242826)
    val OnInverse = Color(0xFFF4F2ED)
}

/** 8dp 网格。页面左右边距统一为 [page]。 */
object TwinSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 40.dp

    /** 页面水平边距 */
    val page = 20.dp

    /** 卡片内边距 */
    val card = 20.dp

    /** 同一分组内元素间距 */
    val stack = 12.dp

    /** 分组与分组之间的间距 */
    val section = 28.dp
}

/** 圆角只有四档：控件、卡片、面板、胶囊。 */
object TwinShapes {
    val control = RoundedCornerShape(14.dp)
    val card = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = RoundedCornerShape(percent = 50)
    val small = RoundedCornerShape(8.dp)
}

/** 动效：不弹跳、不闪烁，统一缓出。 */
object TwinMotion {
    val EaseStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EaseExit: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val SHORT = 160
    const val MEDIUM = 280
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
    onPrimaryContainer = TwinColors.SagePressed,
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
    surfaceContainerLowest = TwinColors.SurfaceCard,
    surfaceContainerLow = TwinColors.SurfaceCard,
    surfaceContainer = TwinColors.SurfaceCard,
    surfaceContainerHigh = TwinColors.SurfaceCard,
    surfaceContainerHighest = TwinColors.SurfaceMuted,
    surfaceTint = Color.Transparent,
    inverseSurface = TwinColors.InverseSurface,
    inverseOnSurface = TwinColors.OnInverse,
    outline = TwinColors.BorderStrong,
    outlineVariant = TwinColors.BorderSubtle,
    error = TwinColors.ErrorRed,
    errorContainer = TwinColors.ErrorContainer,
    onError = Color.White,
    onErrorContainer = TwinColors.ErrorRed,
    scrim = Color(0xFF151816)
)

/**
 * 字阶。大数字用 Light 细体与等宽数字，标题用 Medium，不使用 Bold 制造层级。
 */
private val TwinTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 60.sp,
        lineHeight = 64.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontSize = 44.sp,
        lineHeight = 50.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Medium
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Medium
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    ),
    /** 题眉 / 分组标签：小字号、加字距、低对比。 */
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp
    )
)

private val TwinMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TwinStudyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TwinLightColorScheme,
        typography = TwinTypography,
        shapes = TwinMaterialShapes,
        content = content
    )
}
