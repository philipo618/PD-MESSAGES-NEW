package com.example.telecom

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class CallCardStyle(
  val id: String,
  val label: String,
  val description: String,
  val cornerRadius: Dp,
  val cardTopColor: Color,
  val cardBottomColor: Color,
  val borderColor: Color,
  val borderWidth: Dp,
  val accentColor: Color,
  val statusConnectedColor: Color,
  val statusCallingColor: Color,
  val statusHoldColor: Color,
) {
  DARK_GLASS(
    id = "dark_glass",
    label = "Dark Glass",
    description = "Refined translucent dark card matching Reference B",
    cornerRadius = 24.dp,
    cardTopColor = Color(0xBF1E2538),
    cardBottomColor = Color(0xAD111726),
    borderColor = Color(0x47FFFFFF),
    borderWidth = 1.dp,
    accentColor = Color(0xFF38BDF8),
    statusConnectedColor = Color(0xFF34D399),
    statusCallingColor = Color(0xFF93C5FD),
    statusHoldColor = Color(0xFFFBBF24),
  ),
  MIDNIGHT_BLUR(
    id = "midnight_blur",
    label = "Midnight Blur",
    description = "Deep indigo frosted card with crisp highlights",
    cornerRadius = 26.dp,
    cardTopColor = Color(0xD6121633),
    cardBottomColor = Color(0xCC090B1C),
    borderColor = Color(0x52818CF8),
    borderWidth = 1.2.dp,
    accentColor = Color(0xFF818CF8),
    statusConnectedColor = Color(0xFF4ADE80),
    statusCallingColor = Color(0xFFC7D2FE),
    statusHoldColor = Color(0xFFFBBF24),
  ),
  NEON_EDGE(
    id = "neon_edge",
    label = "Neon Edge",
    description = "Vibrant galaxy violet-pink luminous frame",
    cornerRadius = 24.dp,
    cardTopColor = Color(0xCC221044),
    cardBottomColor = Color(0xBF140729),
    borderColor = Color(0x99E879F9),
    borderWidth = 1.5.dp,
    accentColor = Color(0xFFE879F9),
    statusConnectedColor = Color(0xFF34D399),
    statusCallingColor = Color(0xFFF0ABFC),
    statusHoldColor = Color(0xFFFCD34D),
  ),
  FROSTED_PRISM(
    id = "frosted_prism",
    label = "Frosted Prism",
    description = "Airy high-clarity mist glass with cyan trim",
    cornerRadius = 28.dp,
    cardTopColor = Color(0x9C283750),
    cardBottomColor = Color(0x8A172233),
    borderColor = Color(0x6667E8F9),
    borderWidth = 1.dp,
    accentColor = Color(0xFF22D3EE),
    statusConnectedColor = Color(0xFF2DD4BF),
    statusCallingColor = Color(0xFFA5F3FC),
    statusHoldColor = Color(0xFFFDE047),
  ),
  MINIMAL_SLATE(
    id = "minimal_slate",
    label = "Minimal Slate",
    description = "Clean matte graphite card with subtle hairline border",
    cornerRadius = 20.dp,
    cardTopColor = Color(0xE016181D),
    cardBottomColor = Color(0xE0111317),
    borderColor = Color(0x33FFFFFF),
    borderWidth = 1.dp,
    accentColor = Color(0xFFE5E7EB),
    statusConnectedColor = Color(0xFF4ADE80),
    statusCallingColor = Color(0xFFD1D5DB),
    statusHoldColor = Color(0xFFFBBF24),
  ),
  ;

  companion object {
    fun fromId(id: String?): CallCardStyle =
      entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: DARK_GLASS
  }
}

enum class CallBackgroundOption(
  val id: String,
  val label: String,
  val description: String,
) {
  SPACE_EARTH("space_earth", "Earth Horizon", "Starfield & atmospheric Earth glow"),
  NEBULA_PURPLE("nebula_purple", "Galaxy Nebula", "Deep violet & magenta cosmic dusk"),
  DEEP_OCEAN("deep_ocean", "Midnight Ocean", "Calm teal & abyssal blue aura"),
  OBSIDIAN_GLOW("obsidian_glow", "Onyx Minimal", "AMOLED deep black with subtle rim glow"),
  CUSTOM("custom", "Custom Photo", "Your chosen gallery image"),
  ;

  companion object {
    fun fromId(id: String?): CallBackgroundOption =
      entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: SPACE_EARTH
  }
}
