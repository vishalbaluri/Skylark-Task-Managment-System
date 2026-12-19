package com.skylark.tasks.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import com.skylark.tasks.core.model.TaskPriority
import com.skylark.tasks.core.model.TaskStatus

object SkylarkColors {
    val NavyPrimary = Color(0xFF0F2942)
    val NavyPrimaryDark = Color(0xFF5BA8FF)
    val OnNavyPrimaryDark = Color(0xFF061E36)
    val TealSecondary = Color(0xFF0E7490)
    val TealSecondaryDark = Color(0xFF38BDF8)

    val LightBackground = Color(0xFFF8FAFC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFEEF2F6)
    val LightOutline = Color(0xFFCBD5E1)

    val DarkBackground = Color(0xFF0B1220)
    val DarkSurface = Color(0xFF131D31)
    val DarkSurfaceVariant = Color(0xFF1C2942)
    val DarkOutline = Color(0xFF2D3F5F)

    val ErrorLight = Color(0xFFDC2626)
    val ErrorDark = Color(0xFFF87171)

    val PriorityCritical = Color(0xFFDC2626)
    val PriorityHigh = Color(0xFFEA580C)
    val PriorityMedium = Color(0xFFD97706)
    val PriorityLow = Color(0xFF0284C7)

    val StatusTodo = Color(0xFF64748B)
    val StatusInProgress = Color(0xFF2563EB)
    val StatusDone = Color(0xFF16A34A)
}

object SkylarkSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val tvOverscanH = 48.dp
    val tvOverscanV = 27.dp
}

private val LightColorScheme = lightColorScheme(
    primary = SkylarkColors.NavyPrimary,
    onPrimary = Color.White,
    secondary = SkylarkColors.TealSecondary,
    onSecondary = Color.White,
    background = SkylarkColors.LightBackground,
    onBackground = Color(0xFF0F172A),
    surface = SkylarkColors.LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = SkylarkColors.LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = SkylarkColors.LightOutline,
    error = SkylarkColors.ErrorLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = SkylarkColors.NavyPrimaryDark,
    onPrimary = SkylarkColors.OnNavyPrimaryDark,
    secondary = SkylarkColors.TealSecondaryDark,
    onSecondary = Color(0xFF041C2C),
    background = SkylarkColors.DarkBackground,
    onBackground = Color(0xFFF1F5F9),
    surface = SkylarkColors.DarkSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = SkylarkColors.DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = SkylarkColors.DarkOutline,
    error = SkylarkColors.ErrorDark,
)

val SkylarkTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

val SkylarkShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun SkylarkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = SkylarkTypography,
        shapes = SkylarkShapes,
        content = content,
    )
}

fun TaskPriority.color(): Color = when (this) {
    TaskPriority.CRITICAL -> SkylarkColors.PriorityCritical
    TaskPriority.HIGH -> SkylarkColors.PriorityHigh
    TaskPriority.MEDIUM -> SkylarkColors.PriorityMedium
    TaskPriority.LOW -> SkylarkColors.PriorityLow
}

fun TaskStatus.color(): Color = when (this) {
    TaskStatus.TODO -> SkylarkColors.StatusTodo
    TaskStatus.IN_PROGRESS -> SkylarkColors.StatusInProgress
    TaskStatus.COMPLETED -> SkylarkColors.StatusDone
}

fun parseHexColor(hex: String, fallback: Color = SkylarkColors.TealSecondary): Color =
    runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
