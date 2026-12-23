package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.domain.ModernAvatarStyle

data class PhoneTypographySpec(
  val customEnabled: Boolean = false,
  val fontFamily: FontFamily = FontFamily.Default,
  val fontSizeSp: Float = 15f,
  val fontWeight: FontWeight = FontWeight.Normal,
  val textColorOverride: Color? = null,
  val keypadDigitColorOverride: Color? = null,
  val secondaryTextColorOverride: Color? = null,
  val dialInputColorOverride: Color? = null,
)

fun parseOptionalHexColor(hex: String?): Color? {
  val clean = hex?.trim()?.removePrefix("#").orEmpty()
  if (clean.length != 6 && clean.length != 8) return null
  return runCatching {
    val parsed = clean.toLong(16)
    val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
    Color(argb.toInt())
  }.getOrNull()
}

val LocalPdTheme = staticCompositionLocalOf { PdThemeCatalog.ChristmasMidnight }
val LocalPdFontWeight = staticCompositionLocalOf { FontWeightOption.REGULAR }
val LocalPdDefaultAvatarStyle = staticCompositionLocalOf { ModernAvatarStyle.DEFAULT }
val LocalPdPhoneTypography = staticCompositionLocalOf { PhoneTypographySpec() }
val LocalPdThemeAnimationsEnabled = staticCompositionLocalOf { true }

object PdSpacing {
  val xs = 4.dp
  val sm = 8.dp
  val md = 12.dp
  val lg = 16.dp
  val xl = 20.dp
  val xxl = 24.dp
}

val PdShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
  )

private fun contrastOnColor(bg: Color): Color =
  if (bg.luminance() > 0.55f) Color(0xFF0F172A) else Color.White

@Composable
fun PdMessagesTheme(
  pdTheme: PdThemeSpec = PdThemeCatalog.ChristmasMidnight,
  fontStyle: FontStyleOption = FontStyleOption.SYSTEM_DEFAULT,
  fontWeightOption: FontWeightOption = FontWeightOption.REGULAR,
  fontSizeSp: Float = 15f,
  defaultAvatarStyle: ModernAvatarStyle = ModernAvatarStyle.DEFAULT,
  phoneTypography: PhoneTypographySpec = PhoneTypographySpec(),
  themeAnimationsEnabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  val onPrimaryColor = contrastOnColor(pdTheme.primary)
  val onSecondaryColor = contrastOnColor(pdTheme.secondary)
  val colorScheme =
    if (pdTheme.isDark) {
      darkColorScheme(
        primary = pdTheme.primary,
        onPrimary = onPrimaryColor,
        secondary = pdTheme.secondary,
        onSecondary = onSecondaryColor,
        tertiary = pdTheme.accent,
        background = pdTheme.background,
        onBackground = pdTheme.textPrimary,
        surface = pdTheme.surface,
        onSurface = pdTheme.textPrimary,
        surfaceVariant = pdTheme.incomingBubble,
        onSurfaceVariant = pdTheme.textSecondary,
        outline = pdTheme.cardBorder,
        error = PdDangerRed,
      )
    } else {
      lightColorScheme(
        primary = pdTheme.primary,
        onPrimary = onPrimaryColor,
        secondary = pdTheme.secondary,
        onSecondary = onSecondaryColor,
        tertiary = pdTheme.accent,
        background = pdTheme.background,
        onBackground = pdTheme.textPrimary,
        surface = pdTheme.surface,
        onSurface = pdTheme.textPrimary,
        surfaceVariant = pdTheme.incomingBubble,
        onSurfaceVariant = pdTheme.textSecondary,
        outline = pdTheme.cardBorder,
        error = PdDangerRed,
      )
    }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      // Light status bar icons when header is dark/colored; dark icons on bright headers
      val useDarkStatusIcons = pdTheme.headerStart.luminance() > 0.65f
      controller.isAppearanceLightStatusBars = useDarkStatusIcons
      controller.isAppearanceLightNavigationBars = !pdTheme.isDark
    }
  }

  CompositionLocalProvider(
    LocalPdTheme provides pdTheme,
    LocalPdFontWeight provides fontWeightOption,
    LocalPdDefaultAvatarStyle provides defaultAvatarStyle,
    LocalPdPhoneTypography provides phoneTypography,
    LocalPdThemeAnimationsEnabled provides themeAnimationsEnabled,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = buildPdTypography(fontStyle.fontFamily, fontWeightOption, fontSizeSp),
      shapes = PdShapes,
      content = content,
    )
  }
}
