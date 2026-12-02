package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

enum class FontStyleOption(
  val id: String,
  val label: String,
  val category: String,
  val fontFamily: FontFamily,
  val isSystemDefault: Boolean = false,
) {
  SYSTEM_DEFAULT("system_default", "System Default", "Device Font", FontFamily.Default, isSystemDefault = true),
  INTER("inter", "Inter", "Modern Sans", FontFamily(Font(R.font.inter, FontWeight.Normal))),
  NUNITO("nunito", "Nunito", "Rounded Sans", FontFamily(Font(R.font.nunito, FontWeight.Normal))),
  OUTFIT("outfit", "Outfit", "Geometric Sans", FontFamily(Font(R.font.outfit, FontWeight.Normal))),
  PLUS_JAKARTA("plus_jakarta", "Plus Jakarta", "Humanist Sans", FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))),
  LORA("lora", "Lora", "Serif", FontFamily(Font(R.font.lora, FontWeight.Normal))),
  PLAYFAIR("playfair", "Playfair Display", "Elegant Serif", FontFamily(Font(R.font.playfair_display, FontWeight.Normal))),
  JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", "Monospace", FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))),
  PATRICK_HAND("patrick_hand", "Patrick Hand", "Handwritten", FontFamily(Font(R.font.patrick_hand, FontWeight.Normal))),
  SPACE_GROTESK("space_grotesk", "Space Grotesk", "Display", FontFamily(Font(R.font.space_grotesk, FontWeight.Normal))),
  DM_SANS("dm_sans", "DM Sans", "Clean Minimal", FontFamily(Font(R.font.dm_sans, FontWeight.Normal))),
  ;

  val displayName: String
    get() = label

  val categoryLabel: String
    get() = category

  companion object {
    // Backward-compatible mapping from old 3-font IDs ("classic", "rounded", "modern")
    fun fromId(id: String): FontStyleOption =
      when (id) {
        "classic" -> SYSTEM_DEFAULT
        "rounded" -> NUNITO
        "modern" -> LORA
        else -> entries.firstOrNull { it.id == id } ?: SYSTEM_DEFAULT
      }
  }
}

enum class FontWeightOption(
  val id: String,
  val label: String,
  val bodyWeight: FontWeight,
  val emphasisWeight: FontWeight,
  val headerWeight: FontWeight,
) {
  REGULAR("regular", "Regular", FontWeight.Normal, FontWeight.SemiBold, FontWeight.Bold),
  MEDIUM("medium", "Medium", FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold),
  SEMI_BOLD("semi_bold", "Semi-Bold", FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold),
  BOLD("bold", "Bold", FontWeight.Bold, FontWeight.ExtraBold, FontWeight.ExtraBold),
  ;

  val displayName: String
    get() = label

  val fontWeight: FontWeight
    get() = bodyWeight

  companion object {
    fun fromId(id: String): FontWeightOption = entries.firstOrNull { it.id == id } ?: REGULAR
  }
}

fun buildPdTypography(
  fontFamily: FontFamily,
  weightOption: FontWeightOption = FontWeightOption.REGULAR,
  bodySizeSp: Float = 15f,
): Typography =
  Typography(
    headlineMedium =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.headerWeight,
        fontSize = 24.sp,
        lineHeight = 30.sp,
      ),
    titleLarge =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.headerWeight,
        fontSize = 20.sp,
        lineHeight = 26.sp,
      ),
    titleMedium =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.emphasisWeight,
        fontSize = 16.sp,
        lineHeight = 22.sp,
      ),
    titleSmall =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.emphasisWeight,
        fontSize = 14.sp,
        lineHeight = 19.sp,
      ),
    bodyLarge =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.bodyWeight,
        fontSize = bodySizeSp.sp,
        lineHeight = (bodySizeSp * 1.4f).sp,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.bodyWeight,
        fontSize = 14.sp,
        lineHeight = 20.sp,
      ),
    bodySmall =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.bodyWeight,
        fontSize = 12.sp,
        lineHeight = 16.sp,
      ),
    labelLarge =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.emphasisWeight,
        fontSize = 14.sp,
        lineHeight = 18.sp,
      ),
    labelMedium =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = weightOption.emphasisWeight,
        fontSize = 12.sp,
        lineHeight = 16.sp,
      ),
    labelSmall =
      TextStyle(
        fontFamily = fontFamily,
        fontWeight = if (weightOption == FontWeightOption.REGULAR) FontWeight.Medium else weightOption.bodyWeight,
        fontSize = 11.sp,
        lineHeight = 14.sp,
      ),
  )
