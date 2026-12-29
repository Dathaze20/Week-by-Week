package io.github.dathaze20.weekbyweek.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The app's own colors: deep teal and coral. [line1] and [line2] are for charts and were checked for color blindness. */
@Immutable
data class Look(
    val dark: Boolean,
    val page: Color, val card: Color, val soft: Color, val edge: Color,
    val ink: Color, val quiet: Color,
    val brand: Color, val onBrand: Color, val brandSoft: Color,
    val accent: Color, val accentSoft: Color,
    val line1: Color, val line2: Color,
    val good: Color, val warn: Color, val warnSoft: Color, val bad: Color,
)

val DayLook = Look(
    dark = false,
    page = Color(0xFFF3F7F6), card = Color.White, soft = Color(0xFFEAF1F0), edge = Color(0xFFDCE6E4),
    ink = Color(0xFF132321), quiet = Color(0xFF526461),
    brand = Color(0xFF0E5B57), onBrand = Color.White, brandSoft = Color(0xFFD5EBE8),
    accent = Color(0xFFB8431B), accentSoft = Color(0xFFFFE6DC),
    line1 = Color(0xFF008A74), line2 = Color(0xFFD9572B),
    good = Color(0xFF1B7A43), warn = Color(0xFF8A5300), warnSoft = Color(0xFFFFF0D6), bad = Color(0xFFB3261E),
)

val NightLook = Look(
    dark = true,
    page = Color(0xFF0D1615), card = Color(0xFF16211F), soft = Color(0xFF20302D), edge = Color(0xFF2C3E3B),
    ink = Color(0xFFE8F1EF), quiet = Color(0xFFA3B7B3),
    brand = Color(0xFF7FD6CC), onBrand = Color(0xFF06302D), brandSoft = Color(0xFF17403C),
    accent = Color(0xFFFFA486), accentSoft = Color(0xFF47281D),
    line1 = Color(0xFF22A697), line2 = Color(0xFFE2703F),
    good = Color(0xFF7DD79F), warn = Color(0xFFF2C078), warnSoft = Color(0xFF3B2D14), bad = Color(0xFFFFB4AB),
)

val LocalLook = staticCompositionLocalOf { DayLook }
val look: Look @Composable get() = LocalLook.current

/** True when the person uses large text. Side by side layouts stack instead of squeezing. */
val bigText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.25f

object Type {
    val huge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    val title = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
    val heading = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 23.sp)
    val strong = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val label = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun AppTheme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val l = if (dark) NightLook else DayLook
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = l.brand, onPrimary = l.onBrand, primaryContainer = l.brandSoft, onPrimaryContainer = l.ink,
            secondary = l.brand, onSecondary = l.onBrand, secondaryContainer = l.brandSoft, onSecondaryContainer = l.ink,
            tertiary = l.accent, background = l.page, onBackground = l.ink, surface = l.card, onSurface = l.ink,
            surfaceVariant = l.soft, onSurfaceVariant = l.quiet, outline = l.quiet, outlineVariant = l.edge, error = l.bad,
            surfaceContainerLowest = l.card, surfaceContainerLow = l.card, surfaceContainer = l.card,
            surfaceContainerHigh = l.card, surfaceContainerHighest = l.soft,
        ),
        typography = Typography(bodyLarge = Type.body, bodyMedium = Type.small, titleLarge = Type.title, titleMedium = Type.heading, labelLarge = Type.strong, labelMedium = Type.label, labelSmall = Type.label),
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
    ) { CompositionLocalProvider(LocalLook provides l, content = content) }
}
