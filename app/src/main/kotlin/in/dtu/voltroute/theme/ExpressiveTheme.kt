package `in`.dtu.voltroute.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object VoltColors {
    val ForestPrimary = Color(0xFF135C45)
    val ForestBright = Color(0xFF1B7A5C)
    val ForestPrimaryContainer = Color(0xFFC7EEDB)
    val ForestOnPrimaryContainer = Color(0xFF062F21)
    val MintBadge = Color(0xFFD0F4DF)
    val ForestDeepText = Color(0xFF075638)
    val PillWhite = Color(0xFFF4FFF9)
    val BarStartLight = Color(0xFF76BD9F)
    val BannerGreen = Color(0xFF104E3B)
    val DestCoral = Color(0xFFE45268)
    val DangerRed = Color(0xFFCE3F50)
    val WarnAmber = Color(0xFFDF890C)
    val TrafficFast = Color(0xFF169366)

    val SageSecondary = Color(0xFF3E6356)
    val SageSecondaryContainer = Color(0xFFD9E7E0)
    val WarmStoneBg = Color(0xFFF3F6F2)
    val SurfaceLowest = Color(0xFFFFFFFF)
    val SurfaceLow = Color(0xFFF4F8F4)
    val SurfaceContainer = Color(0xFFECF1EC)
    val SurfaceHigh = Color(0xFFE6ECE6)
    val SurfaceHighest = Color(0xFFDDE5DE)
    val InkLight = Color(0xFF101714)
    val InkMutedLight = Color(0xFF52615A)
    val BorderLight = Color(0xFFE6EEE8)

    val DarkForestPrimary = Color(0xFF6FD8B4)
    val DarkOnPrimary = Color(0xFF05261B)
    val DarkForestContainer = Color(0xFF124837)
    val DarkOnForestContainer = Color(0xFFCFF2E1)
    val DarkMintBadge = Color(0xFF163E32)
    val DarkForestText = Color(0xFF99F4CC)
    val DarkPillBg = Color(0xFF0B3024)
    val BarStartDark = Color(0xFF377961)
    val CharcoalBg = Color(0xFF0D1113)
    val DarkSurfaceLow = Color(0xFF141A1D)
    val DarkSurfaceContainer = Color(0xFF1B2327)
    val DarkSurfaceHigh = Color(0xFF1F282C)
    val DarkSurfaceHighest = Color(0xFF313D44)
    val InkDark = Color(0xFFEEF4F1)
    val InkMutedDark = Color(0xFFBACAC2)
    val BorderDark = Color(0xFF29363A)
}

object ExpressiveMotion {
    fun <T> spatialFast() = spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    fun <T> spatialDefault() = spring<T>(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)
    fun <T> effectsDefault() = spring<T>(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
}

private val ExpressiveLightScheme = lightColorScheme(
    primary = VoltColors.ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = VoltColors.ForestPrimaryContainer,
    onPrimaryContainer = VoltColors.ForestOnPrimaryContainer,
    secondary = VoltColors.SageSecondary,
    onSecondary = Color.White,
    secondaryContainer = VoltColors.SageSecondaryContainer,
    onSecondaryContainer = Color(0xFF173529),
    tertiary = VoltColors.WarnAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFDEBD2),
    onTertiaryContainer = Color(0xFF5B3100),
    error = VoltColors.DangerRed,
    onError = Color.White,
    background = VoltColors.WarmStoneBg,
    onBackground = VoltColors.InkLight,
    surface = VoltColors.SurfaceLowest,
    onSurface = VoltColors.InkLight,
    surfaceVariant = VoltColors.SurfaceHighest,
    onSurfaceVariant = VoltColors.InkMutedLight,
    surfaceContainerLowest = VoltColors.SurfaceLowest,
    surfaceContainerLow = VoltColors.SurfaceLow,
    surfaceContainer = VoltColors.SurfaceContainer,
    surfaceContainerHigh = VoltColors.SurfaceHigh,
    surfaceContainerHighest = VoltColors.SurfaceHighest,
    outline = Color(0xFF63796D),
    outlineVariant = VoltColors.BorderLight
)

private val ExpressiveDarkScheme = darkColorScheme(
    primary = VoltColors.DarkForestPrimary,
    onPrimary = VoltColors.DarkOnPrimary,
    primaryContainer = VoltColors.DarkForestContainer,
    onPrimaryContainer = VoltColors.DarkOnForestContainer,
    secondary = Color(0xFFB2D7C7),
    onSecondary = Color(0xFF18362B),
    secondaryContainer = Color(0xFF284B3F),
    onSecondaryContainer = Color(0xFFCDE5DA),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF3A280E),
    tertiaryContainer = Color(0xFF3A280E),
    onTertiaryContainer = Color(0xFFFDEBD2),
    error = Color(0xFFF27474),
    onError = Color(0xFF3E0A10),
    background = VoltColors.CharcoalBg,
    onBackground = VoltColors.InkDark,
    surface = VoltColors.DarkSurfaceLow,
    onSurface = VoltColors.InkDark,
    surfaceVariant = VoltColors.DarkSurfaceHighest,
    onSurfaceVariant = VoltColors.InkMutedDark,
    surfaceContainerLowest = VoltColors.DarkSurfaceLow,
    surfaceContainerLow = VoltColors.DarkSurfaceContainer,
    surfaceContainer = VoltColors.DarkSurfaceContainer,
    surfaceContainerHigh = VoltColors.DarkSurfaceHigh,
    surfaceContainerHighest = VoltColors.DarkSurfaceHighest,
    outline = Color(0xFF98A8A0),
    outlineVariant = VoltColors.BorderDark
)

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

val ExpressiveTypography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp)
)

@Composable
fun VoltRouteExpressiveTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) ExpressiveDarkScheme else ExpressiveLightScheme,
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content
    )
}

@Composable
fun ExpressiveCapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val cutout = MaterialTheme.colorScheme.surface
    var widthPx by remember { mutableFloatStateOf(1f) }

    fun fractionToValue(x: Float): Float {
        val frac = (x / widthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        return valueRange.start + frac * (valueRange.endInclusive - valueRange.start)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(valueRange) {
                detectTapGestures { offset -> onValueChange(fractionToValue(offset.x)) }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValueChange(fractionToValue(change.position.x))
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
            val h = size.height
            val w = size.width
            val trackH = 12.dp.toPx()
            val trackY = (h - trackH) / 2f
            val frac = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
            val thumbW = 10.dp.toPx()
            val thumbH = 32.dp.toPx()
            val pad = 3.dp.toPx()
            val thumbCenterX = (thumbW / 2f + pad) + frac * (w - thumbW - pad * 2f)

            drawRoundRect(
                color = trackBg,
                topLeft = Offset(0f, trackY),
                size = Size(w, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            drawRoundRect(
                color = primary,
                topLeft = Offset(0f, trackY),
                size = Size(thumbCenterX.coerceAtLeast(trackH / 2f), trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )
            drawRoundRect(
                color = cutout,
                topLeft = Offset(thumbCenterX - thumbW / 2f - pad, (h - thumbH) / 2f - pad),
                size = Size(thumbW + pad * 2f, thumbH + pad * 2f),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )
            drawRoundRect(
                color = primary,
                topLeft = Offset(thumbCenterX - thumbW / 2f, (h - thumbH) / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
        }
    }
}
