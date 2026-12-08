package id.zayi.keyboard.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object House {
    val Bg = Color(0xFF121214)
    val Surface = Color(0xFF1E1E22)
    val Card = Color(0xFF26262C)
    val Text = Color(0xFFF2F0EB)
    val Muted = Color(0xFFB8B4AC)
    val Accent = Color(0xFFD98C4A)
    val OnAccent = Color(0xFF1A1208)
    val Border = Color(0xFF3A3A42)
    val Red = Color(0xFFFF5252)
}

private val scheme = darkColorScheme(
    background = House.Bg, surface = House.Surface,
    onBackground = House.Text, onSurface = House.Text,
    primary = House.Accent, onPrimary = House.OnAccent,
    outline = House.Border,
)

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
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
