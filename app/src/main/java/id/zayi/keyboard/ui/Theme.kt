package id.zayi.keyboard.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * House tokens, light and dark built separately (design-no-slop).
 * Every text pair measured >= 4.5:1, borders >= 3:1 (WCAG AA).
 * Dark: text/panel 11.19, muted/panel 7.08, accent/panel 7.37,
 * onAccent/accent 6.55, border/panel 3.49.
 * Light: text/panel 15.78, muted/panel 7.24, accent/panel 6.65,
 * onAccent/accent 6.41, border/panel 3.87.
 * Values are set by ZayiTheme from the system night mode before
 * content composes, so no screen can fall back to default black
 * text on a dark card (the 1.0.0 defect Zen photographed).
 */
object House {
    var Bg = Color(0xFF14161A)
    var Surface = Color(0xFF1C1F25)
    var Card = Color(0xFF262B33)
    var Text = Color(0xFFD9D4CB)
    var Muted = Color(0xFFB0A99C)
    var Accent = Color(0xFFE0A061)
    var AccentFill = Color(0xFFD08A4E)
    var OnAccent = Color(0xFF1A1208)
    var Border = Color(0xFF6B7482)
    var Red = Color(0xFFFF8A80)

    fun apply(dark: Boolean) {
        if (dark) {
            Bg = Color(0xFF14161A); Surface = Color(0xFF1C1F25)
            Card = Color(0xFF262B33); Text = Color(0xFFD9D4CB)
            Muted = Color(0xFFB0A99C); Accent = Color(0xFFE0A061)
            AccentFill = Color(0xFFD08A4E); OnAccent = Color(0xFF1A1208)
            Border = Color(0xFF6B7482); Red = Color(0xFFFF8A80)
        } else {
            Bg = Color(0xFFF6F1E7); Surface = Color(0xFFFFFDF8)
            Card = Color(0xFFF3EAD9); Text = Color(0xFF24211C)
            Muted = Color(0xFF5C554A); Accent = Color(0xFF8A4B1F)
            AccentFill = Color(0xFF8A4B1F); OnAccent = Color(0xFFFFF8EE)
            Border = Color(0xFF8A7F6D); Red = Color(0xFFB3261E)
        }
    }
}

private val type = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun ZayiTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    House.apply(dark)
    val scheme = if (dark) darkColorScheme(
        background = House.Bg, surface = House.Surface,
        surfaceVariant = House.Card,
        onBackground = House.Text, onSurface = House.Text,
        onSurfaceVariant = House.Text,
        primary = House.AccentFill, onPrimary = House.OnAccent,
        outline = House.Border, error = House.Red,
    ) else lightColorScheme(
        background = House.Bg, surface = House.Surface,
        surfaceVariant = House.Card,
        onBackground = House.Text, onSurface = House.Text,
        onSurfaceVariant = House.Text,
        primary = House.AccentFill, onPrimary = House.OnAccent,
        outline = House.Border, error = House.Red,
    )
    MaterialTheme(colorScheme = scheme, typography = type) {
        // Surface sets LocalContentColor: default text is House.Text,
        // never platform black on dark.
        Surface(color = House.Bg, contentColor = House.Text,
            content = content)
    }
}
