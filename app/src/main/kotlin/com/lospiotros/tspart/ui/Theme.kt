package com.lospiotros.tspart.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// "Ink on paper": deep ink blue on warm paper; the drawing itself is always shown on white.
private val Ink = Color(0xFF1F2A44)
private val InkSoft = Color(0xFF3A4A70)
private val Paper = Color(0xFFF7F3EC)
private val PaperDeep = Color(0xFFEDE6DA)
private val Accent = Color(0xFFC8553D)     // pencil red, used sparingly (warnings, highlights)

private val Light = lightColorScheme(
  primary = Ink, onPrimary = Color.White,
  primaryContainer = Color(0xFFDCE1F0), onPrimaryContainer = Ink,
  secondary = InkSoft, onSecondary = Color.White,
  secondaryContainer = Color(0xFFE4E2F0), onSecondaryContainer = Ink,
  tertiary = Accent, onTertiary = Color.White,
  background = Paper, onBackground = Color(0xFF1B1B1F),
  surface = Paper, onSurface = Color(0xFF1B1B1F),
  surfaceVariant = PaperDeep, onSurfaceVariant = Color(0xFF4A4740),
  surfaceContainerLow = Color(0xFFFBF8F3), surfaceContainer = Color(0xFFF2EDE4),
  surfaceContainerHigh = Color(0xFFECE6DC),
  outline = Color(0xFF8C867A), outlineVariant = Color(0xFFD8D1C4),
  error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
  primary = Color(0xFFB9C6EE), onPrimary = Color(0xFF14203D),
  primaryContainer = Color(0xFF2C3A5E), onPrimaryContainer = Color(0xFFDCE1F0),
  secondary = Color(0xFFC3C6DD), onSecondary = Color(0xFF2C3045),
  secondaryContainer = Color(0xFF3A3F57), onSecondaryContainer = Color(0xFFE0E1F5),
  tertiary = Color(0xFFFFB4A2), onTertiary = Color(0xFF5E1607),
  background = Color(0xFF15161A), onBackground = Color(0xFFE5E2DA),
  surface = Color(0xFF15161A), onSurface = Color(0xFFE5E2DA),
  surfaceVariant = Color(0xFF2A2A2F), onSurfaceVariant = Color(0xFFC9C5BB),
  surfaceContainerLow = Color(0xFF1B1C21), surfaceContainer = Color(0xFF202127),
  surfaceContainerHigh = Color(0xFF2A2B31),
  outline = Color(0xFF928F87), outlineVariant = Color(0xFF45464D),
)

private val Type = Typography().let { t ->
  t.copy(
    headlineMedium = t.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    headlineSmall = t.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    titleLarge = t.titleLarge.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold),
    labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
  )
}

/** Numbers that should not jump around while they change (dot counts, times). */
val Numbers = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun TspTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}
