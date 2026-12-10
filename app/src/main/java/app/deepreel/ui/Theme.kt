package app.deepreel.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.deepreel.R

// ---------- Color tokens ----------
// Dark-mode depth: the higher a surface sits, the lighter it is.
val Bg = Color(0xFF07090C)
val Surface1 = Color(0xFF12161C)
val Surface2 = Color(0xFF1A1F27)
val Surface3 = Color(0xFF232934)
val Hairline = Color(0xFF252B35)

val TextMain = Color(0xFFEEF1F5)
val TextDim = Color(0xFFB3BAC5)
val TextMuted = Color(0xFF868E9B)

val Accent = Color(0xFF6FE3D8)     // DeepReel aqua: voice, selection, links
val Ink = Color(0xFF04201D)        // text on Accent
val Heart = Color(0xFFFF4D6D)      // saved
val AiAmber = Color(0xFFFFC857)    // AI-written: check before you trust it

val BorderTop = Color.White.copy(alpha = 0.10f)
val BorderFlat = Color.White.copy(alpha = 0.08f)

// ---------- Topic looks (used when a reel has no photo) ----------
data class TopicLook(val icon: ImageVector, val top: Color, val bottom: Color)

fun topicLook(id: String): TopicLook = when (id) {
    "space" -> TopicLook(Icons.Rounded.RocketLaunch, Color(0xFF231A5C), Color(0xFF05060F))
    "nature" -> TopicLook(Icons.Rounded.Pets, Color(0xFF0F4430), Color(0xFF041009))
    "history" -> TopicLook(Icons.Rounded.AccountBalance, Color(0xFF4A2E14), Color(0xFF120B05))
    "science" -> TopicLook(Icons.Rounded.Science, Color(0xFF0E3358), Color(0xFF040B14))
    "earth" -> TopicLook(Icons.Rounded.Public, Color(0xFF1B4A48), Color(0xFF051112))
    "body" -> TopicLook(Icons.Rounded.Favorite, Color(0xFF4D1428), Color(0xFF12050A))
    "food" -> TopicLook(Icons.Rounded.Restaurant, Color(0xFF4F340C), Color(0xFF130C03))
    // Technology and its sections: one family of colours, each with its own icon.
    "tech" -> TopicLook(Icons.Rounded.Memory, Color(0xFF173844), Color(0xFF040E12))
    "tech-it" -> TopicLook(Icons.Rounded.Memory, Color(0xFF173844), Color(0xFF040E12))
    "tech-mil" -> TopicLook(Icons.Rounded.Shield, Color(0xFF2E3B1F), Color(0xFF090D06))
    "tech-med" -> TopicLook(Icons.Rounded.MedicalServices, Color(0xFF0D4A5E), Color(0xFF03121A))
    "tech-eng" -> TopicLook(Icons.Rounded.Engineering, Color(0xFF52281C), Color(0xFF110905))
    "tech-other" -> TopicLook(Icons.Rounded.Lightbulb, Color(0xFF2A3340), Color(0xFF080A0D))
    "culture" -> TopicLook(Icons.Rounded.Palette, Color(0xFF3A1752), Color(0xFF0D0514))
    "math" -> TopicLook(Icons.Rounded.Functions, Color(0xFF2B2F4A), Color(0xFF08090F))
    else -> TopicLook(Icons.Rounded.Science, Color(0xFF1E2430), Color(0xFF07090C))
}

// ---------- Type ----------
val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private fun TextStyle.barlow() = copy(fontFamily = Barlow)

private val base = Typography()
private val AppTypography = Typography(
    displayLarge = base.displayLarge.barlow(),
    displayMedium = base.displayMedium.barlow(),
    displaySmall = base.displaySmall.barlow(),
    headlineLarge = base.headlineLarge.barlow().copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.barlow().copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.barlow().copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.barlow().copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.barlow().copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.barlow().copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.barlow(),
    bodyMedium = base.bodyMedium.barlow(),
    bodySmall = base.bodySmall.barlow(),
    labelLarge = base.labelLarge.barlow().copy(fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.barlow().copy(fontWeight = FontWeight.Medium),
    labelSmall = base.labelSmall.barlow().copy(fontWeight = FontWeight.Medium),
)

// ---------- Shape: concentric radii ----------
object Radius {
    val card = 24.dp
    val page = 16.dp
    val inner = 12.dp
    val tiny = 8.dp
}

private val scheme = darkColorScheme(
    primary = Accent,
    onPrimary = Ink,
    primaryContainer = Color(0xFF0F3B37),
    onPrimaryContainer = Accent,
    secondary = Accent,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF0F3B37),
    onSecondaryContainer = Accent,
    background = Bg,
    onBackground = TextMain,
    surface = Bg,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextDim,
    surfaceContainerLowest = Bg,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface3,
    surfaceBright = Surface3,
    inverseSurface = Color(0xFFE6EAF0),
    inverseOnSurface = Color(0xFF12161C),
    inversePrimary = Color(0xFF0A6B63),
    outline = Color(0xFF3A404C),
    outlineVariant = Hairline,
    error = Color(0xFFFF6B6B),
    onError = Color.Black,
)

@Composable
fun DeepReelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(Radius.tiny),
            small = RoundedCornerShape(Radius.inner),
            medium = RoundedCornerShape(Radius.page),
            large = RoundedCornerShape(Radius.card),
            extraLarge = RoundedCornerShape(Radius.card),
        ),
        content = content,
    )
}
