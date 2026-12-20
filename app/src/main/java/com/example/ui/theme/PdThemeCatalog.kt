package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class ThemeArtworkStyle {
  CHRISTMAS_MIDNIGHT,
  BLACK_WAVES,
  MIDNIGHT,
  BLUE_WAVES,
  NIGHT_FOREST,
  DARK_BLUE_WAVES,
  GALAXY,
  GREEN_EMERALD,
  ROSE_GARDEN,
  SUNSET_GLOW,
  OCEAN_BREEZE,
  DIAMOND,
}

data class PdThemeSpec(
  val id: String,
  val name: String,
  val subtitle: String = "",
  val isDark: Boolean,
  val artworkStyle: ThemeArtworkStyle,
  val isFestiveChristmas: Boolean = false,
  val headerStart: Color,
  val headerEnd: Color,
  val primary: Color,
  val secondary: Color,
  val accent: Color,
  val background: Color,
  val chatBackground: Color,
  val surface: Color,
  val cardBorder: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val onHeader: Color,
  val navBarBackground: Color,
  val navSelected: Color,
  val navUnselected: Color,
  // Ordinary bubbles
  val incomingBubble: Color,
  val incomingText: Color,
  val outgoingBubbleStart: Color,
  val outgoingBubbleEnd: Color,
  val outgoingText: Color,
  // Replied bubbles (distinct per theme)
  val repliedIncomingBubble: Color,
  val repliedIncomingAccent: Color,
  val repliedIncomingText: Color,
  val repliedOutgoingBubbleStart: Color,
  val repliedOutgoingBubbleEnd: Color,
  val repliedOutgoingAccent: Color,
  val repliedOutgoingText: Color,
  // Theme preview swatch colors
  val swatchStart: Color,
  val swatchMid: Color,
  val swatchEnd: Color,
  // Optional secondary festive highlight (gold/champagne for Christmas & luxury themes)
  val highlightGold: Color = Color(0xFFF5C451),
)

object PdThemeCatalog {

  // 1. NEW v1.3.1 DEFAULT — Premium dark Christmas Midnight inspired by festive reference
  val ChristmasMidnight =
    PdThemeSpec(
      id = "christmas_midnight",
      name = "Christmas Midnight",
      subtitle = "Default",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.CHRISTMAS_MIDNIGHT,
      isFestiveChristmas = true,
      headerStart = Color(0xFF041D11),
      headerEnd = Color(0xFF0B3B21),
      primary = Color(0xFFC81E1E),       // Luxury Christmas Red
      secondary = Color(0xFF15803D),     // Rich Forest Green
      accent = Color(0xFFF5C451),        // Champagne Gold
      background = Color(0xFF03140B),    // Deepest Midnight Green
      chatBackground = Color(0xFF041A0F),
      surface = Color(0xFF0B2919),       // Deep Christmas Card Surface
      cardBorder = Color(0xFF1B4B30),    // Subtle Emerald Trim
      textPrimary = Color(0xFFF8F5EC),   // Soft Ivory
      textSecondary = Color(0xFFA7C4B3), // Muted Pine Sage
      onHeader = Color(0xFFFAF7F0),
      navBarBackground = Color(0xFF03130A),
      navSelected = Color(0xFFEF4444),   // Festive Red Active Tab
      navUnselected = Color(0xFF8AA896),
      incomingBubble = Color(0xFF114426),      // Deep Forest Green incoming bubble
      incomingText = Color(0xFFF8F5EC),
      outgoingBubbleStart = Color(0xFFB91C1C), // Luxury Christmas Red outgoing bubble
      outgoingBubbleEnd = Color(0xFF7F1D1D),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF185631),
      repliedIncomingAccent = Color(0xFFF5C451), // Champagne Gold reply bar
      repliedIncomingText = Color(0xFFFFFCF5),
      repliedOutgoingBubbleStart = Color(0xFF991B1B),
      repliedOutgoingBubbleEnd = Color(0xFF5E1212),
      repliedOutgoingAccent = Color(0xFFFDE68A),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF0F4C29),
      swatchMid = Color(0xFF072B17),
      swatchEnd = Color(0xFF7F1D1D),
      highlightGold = Color(0xFFF5C451),
    )

  // 2. Preserved: Black AMOLED
  val Black =
    PdThemeSpec(
      id = "black",
      name = "Black AMOLED",
      subtitle = "AMOLED",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.BLACK_WAVES,
      headerStart = Color(0xFF000000),
      headerEnd = Color(0xFF10131A),
      primary = Color(0xFF3B82F6),
      secondary = Color(0xFF60A5FA),
      accent = Color(0xFF22D3EE),
      background = Color(0xFF000000),
      chatBackground = Color(0xFF000000),
      surface = Color(0xFF0E1015),
      cardBorder = Color(0xFF222633),
      textPrimary = Color(0xFFF5F7FA),
      textSecondary = Color(0xFF9CA3AF),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFF050608),
      navSelected = Color(0xFF60A5FA),
      navUnselected = Color(0xFF7A8190),
      incomingBubble = Color(0xFF191C24),
      incomingText = Color(0xFFF3F4F6),
      outgoingBubbleStart = Color(0xFF2563EB),
      outgoingBubbleEnd = Color(0xFF1D4ED8),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF242A38),
      repliedIncomingAccent = Color(0xFF60A5FA),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFF0E7490),
      repliedOutgoingBubbleEnd = Color(0xFF155E75),
      repliedOutgoingAccent = Color(0xFF67E8F9),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF334155),
      swatchMid = Color(0xFF0F172A),
      swatchEnd = Color(0xFF000000),
    )

  // 3. Preserved: Classic Dark / Dark Mode
  val ClassicDark =
    PdThemeSpec(
      id = "classic_dark",
      name = "Classic Dark",
      subtitle = "Dark Mode",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.MIDNIGHT,
      headerStart = Color(0xFF111827),
      headerEnd = Color(0xFF1F2937),
      primary = Color(0xFF6366F1),
      secondary = Color(0xFF818CF8),
      accent = Color(0xFF38BDF8),
      background = Color(0xFF0F141E),
      chatBackground = Color(0xFF121826),
      surface = Color(0xFF1A2233),
      cardBorder = Color(0xFF2B354D),
      textPrimary = Color(0xFFF1F5F9),
      textSecondary = Color(0xFF94A3B8),
      onHeader = Color(0xFFF8FAFC),
      navBarBackground = Color(0xFF131A26),
      navSelected = Color(0xFF818CF8),
      navUnselected = Color(0xFF7C8CA3),
      incomingBubble = Color(0xFF222C42),
      incomingText = Color(0xFFE8EEF7),
      outgoingBubbleStart = Color(0xFF4F46E5),
      outgoingBubbleEnd = Color(0xFF3730A3),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF2B3854),
      repliedIncomingAccent = Color(0xFF818CF8),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFF4338CA),
      repliedOutgoingBubbleEnd = Color(0xFF312E81),
      repliedOutgoingAccent = Color(0xFFC7D2FE),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF475569),
      swatchMid = Color(0xFF1E293B),
      swatchEnd = Color(0xFF0B1120),
    )

  // 4. Preserved: PD Blue (classic signature look)
  val BlueDefault =
    PdThemeSpec(
      id = "blue",
      name = "PD Blue",
      subtitle = "Classic",
      isDark = false,
      artworkStyle = ThemeArtworkStyle.BLUE_WAVES,
      headerStart = Color(0xFF0D47C5),
      headerEnd = Color(0xFF1967E8),
      primary = Color(0xFF1352D8),
      secondary = Color(0xFF3A8BFF),
      accent = Color(0xFF00B4FF),
      background = Color(0xFFF5F8FF),
      chatBackground = Color(0xFFEFF4FC),
      surface = Color(0xFFFFFFFF),
      cardBorder = Color(0xFFDAE5F7),
      textPrimary = Color(0xFF121A2B),
      textSecondary = Color(0xFF5D6B82),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFFFFFFFF),
      navSelected = Color(0xFF1352D8),
      navUnselected = Color(0xFF6B788E),
      incomingBubble = Color(0xFFE7EEF9),
      incomingText = Color(0xFF162136),
      outgoingBubbleStart = Color(0xFF3E94FF),
      outgoingBubbleEnd = Color(0xFF1352D8),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFFD8E6FF),
      repliedIncomingAccent = Color(0xFF0D47C5),
      repliedIncomingText = Color(0xFF102247),
      repliedOutgoingBubbleStart = Color(0xFF1A46B8),
      repliedOutgoingBubbleEnd = Color(0xFF0E2F8A),
      repliedOutgoingAccent = Color(0xFF7CE8FF),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF38BDF8),
      swatchMid = Color(0xFF1352D8),
      swatchEnd = Color(0xFF072B80),
    )

  // 5. Night Green Forest (Samsung Night Green Forest mood)
  val NightGreenForest =
    PdThemeSpec(
      id = "night_green_forest",
      name = "Night Green Forest",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.NIGHT_FOREST,
      headerStart = Color(0xFF051C16),
      headerEnd = Color(0xFF0D3A2D),
      primary = Color(0xFF10B981),
      secondary = Color(0xFF34D399),
      accent = Color(0xFF6EE7B7),
      background = Color(0xFF041410),
      chatBackground = Color(0xFF061B15),
      surface = Color(0xFF0C2A21),
      cardBorder = Color(0xFF1A4738),
      textPrimary = Color(0xFFECFDF5),
      textSecondary = Color(0xFF8CB9A8),
      onHeader = Color(0xFFF0FDF4),
      navBarBackground = Color(0xFF051712),
      navSelected = Color(0xFF34D399),
      navUnselected = Color(0xFF6A9484),
      incomingBubble = Color(0xFF13382C),
      incomingText = Color(0xFFE6FBF2),
      outgoingBubbleStart = Color(0xFF059669),
      outgoingBubbleEnd = Color(0xFF047857),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF1B4B3C),
      repliedIncomingAccent = Color(0xFF6EE7B7),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFF065F46),
      repliedOutgoingBubbleEnd = Color(0xFF064E3B),
      repliedOutgoingAccent = Color(0xFFA7F3D0),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF10B981),
      swatchMid = Color(0xFF064E3B),
      swatchEnd = Color(0xFF02140E),
    )

  // 6. Deep Ocean
  val DeepOcean =
    PdThemeSpec(
      id = "deep_ocean",
      name = "Deep Ocean",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.DARK_BLUE_WAVES,
      headerStart = Color(0xFF061A30),
      headerEnd = Color(0xFF0B3B5E),
      primary = Color(0xFF0EA5E9),
      secondary = Color(0xFF38BDF8),
      accent = Color(0xFF2DD4BF),
      background = Color(0xFF04111F),
      chatBackground = Color(0xFF06182B),
      surface = Color(0xFF0C2640),
      cardBorder = Color(0xFF1B3E61),
      textPrimary = Color(0xFFECFEFF),
      textSecondary = Color(0xFF8FB4D1),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFF051324),
      navSelected = Color(0xFF38BDF8),
      navUnselected = Color(0xFF6E92AF),
      incomingBubble = Color(0xFF133352),
      incomingText = Color(0xFFEBF7FF),
      outgoingBubbleStart = Color(0xFF0284C7),
      outgoingBubbleEnd = Color(0xFF0369A1),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF1B456B),
      repliedIncomingAccent = Color(0xFF2DD4BF),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFF0F766E),
      repliedOutgoingBubbleEnd = Color(0xFF0E4D5F),
      repliedOutgoingAccent = Color(0xFF99F6E4),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF0EA5E9),
      swatchMid = Color(0xFF0C4A6E),
      swatchEnd = Color(0xFF03101F),
    )

  // 7. Purple Galaxy
  val PurpleGalaxy =
    PdThemeSpec(
      id = "purple_galaxy",
      name = "Purple Galaxy",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.GALAXY,
      headerStart = Color(0xFF180A33),
      headerEnd = Color(0xFF3B156E),
      primary = Color(0xFFA855F7),
      secondary = Color(0xFFC084FC),
      accent = Color(0xFFF472B6),
      background = Color(0xFF0B0518),
      chatBackground = Color(0xFF100724),
      surface = Color(0xFF1B1036),
      cardBorder = Color(0xFF362163),
      textPrimary = Color(0xFFFAF5FF),
      textSecondary = Color(0xFFBEA9E0),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFF0D061C),
      navSelected = Color(0xFFD946EF),
      navUnselected = Color(0xFF8E79B5),
      incomingBubble = Color(0xFF28184D),
      incomingText = Color(0xFFF6F0FF),
      outgoingBubbleStart = Color(0xFF9333EA),
      outgoingBubbleEnd = Color(0xFF6B21A8),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF382269),
      repliedIncomingAccent = Color(0xFFF472B6),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFFBE185D),
      repliedOutgoingBubbleEnd = Color(0xFF6B21A8),
      repliedOutgoingAccent = Color(0xFFF5D0FE),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFFEC4899),
      swatchMid = Color(0xFF7E22CE),
      swatchEnd = Color(0xFF110524),
    )

  // 8. Emerald Luxury (Dark Emerald + Champagne Gold)
  val EmeraldLuxury =
    PdThemeSpec(
      id = "emerald_luxury",
      name = "Emerald Luxury",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.GREEN_EMERALD,
      headerStart = Color(0xFF06261C),
      headerEnd = Color(0xFF0F4C3A),
      primary = Color(0xFFD4AF37),
      secondary = Color(0xFF10B981),
      accent = Color(0xFFFDE68A),
      background = Color(0xFF041711),
      chatBackground = Color(0xFF071F18),
      surface = Color(0xFF0D2E24),
      cardBorder = Color(0xFF3D4B2D),
      textPrimary = Color(0xFFFFFCF2),
      textSecondary = Color(0xFFB3C7B9),
      onHeader = Color(0xFFFFFBEB),
      navBarBackground = Color(0xFF051A14),
      navSelected = Color(0xFFF5C451),
      navUnselected = Color(0xFF7C9E8D),
      incomingBubble = Color(0xFF123D30),
      incomingText = Color(0xFFFAF7EE),
      outgoingBubbleStart = Color(0xFFB4861C),
      outgoingBubbleEnd = Color(0xFF7A560D),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF195240),
      repliedIncomingAccent = Color(0xFFFDE68A),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFF0E6B50),
      repliedOutgoingBubbleEnd = Color(0xFF064E3B),
      repliedOutgoingAccent = Color(0xFFFEF08A),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFF10B981),
      swatchMid = Color(0xFF064E3B),
      swatchEnd = Color(0xFFB4861C),
      highlightGold = Color(0xFFF5C451),
    )

  // 9. Midnight Rose
  val MidnightRose =
    PdThemeSpec(
      id = "midnight_rose",
      name = "Midnight Rose",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.ROSE_GARDEN,
      headerStart = Color(0xFF2B0A19),
      headerEnd = Color(0xFF5A1432),
      primary = Color(0xFFE11D48),
      secondary = Color(0xFFFB7185),
      accent = Color(0xFFFDA4AF),
      background = Color(0xFF16050D),
      chatBackground = Color(0xFF1D0711),
      surface = Color(0xFF2D0E1C),
      cardBorder = Color(0xFF522036),
      textPrimary = Color(0xFFFFF1F2),
      textSecondary = Color(0xFFD6A4B4),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFF18060E),
      navSelected = Color(0xFFFB7185),
      navUnselected = Color(0xFF9F6F80),
      incomingBubble = Color(0xFF3D1627),
      incomingText = Color(0xFFFFECF0),
      outgoingBubbleStart = Color(0xFFE11D48),
      outgoingBubbleEnd = Color(0xFF9F1239),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF521E34),
      repliedIncomingAccent = Color(0xFFFDA4AF),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFFBE123C),
      repliedOutgoingBubbleEnd = Color(0xFF70102D),
      repliedOutgoingAccent = Color(0xFFFECDD3),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFFFB7185),
      swatchMid = Color(0xFF9F1239),
      swatchEnd = Color(0xFF1E0611),
    )

  // 10. Sunset Orange
  val SunsetOrange =
    PdThemeSpec(
      id = "sunset_orange",
      name = "Sunset Orange",
      isDark = true,
      artworkStyle = ThemeArtworkStyle.SUNSET_GLOW,
      headerStart = Color(0xFF2B1206),
      headerEnd = Color(0xFF7C2D12),
      primary = Color(0xFFF97316),
      secondary = Color(0xFFFB923C),
      accent = Color(0xFFFACC15),
      background = Color(0xFF160B05),
      chatBackground = Color(0xFF1E0F07),
      surface = Color(0xFF2E180B),
      cardBorder = Color(0xFF572D14),
      textPrimary = Color(0xFFFFF7ED),
      textSecondary = Color(0xFFD6B094),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFF1A0D06),
      navSelected = Color(0xFFFB923C),
      navUnselected = Color(0xFFA07A60),
      incomingBubble = Color(0xFF3E2212),
      incomingText = Color(0xFFFFF2E5),
      outgoingBubbleStart = Color(0xFFEA580C),
      outgoingBubbleEnd = Color(0xFFB45309),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFF542E18),
      repliedIncomingAccent = Color(0xFFFACC15),
      repliedIncomingText = Color(0xFFFFFFFF),
      repliedOutgoingBubbleStart = Color(0xFFC2410C),
      repliedOutgoingBubbleEnd = Color(0xFF7C2D12),
      repliedOutgoingAccent = Color(0xFFFDE68A),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFFFACC15),
      swatchMid = Color(0xFFEA580C),
      swatchEnd = Color(0xFF2B0F05),
    )

  // 11. Arctic Blue (Crisp Light)
  val ArcticBlue =
    PdThemeSpec(
      id = "arctic_blue",
      name = "Arctic Blue",
      isDark = false,
      artworkStyle = ThemeArtworkStyle.OCEAN_BREEZE,
      headerStart = Color(0xFF0369A1),
      headerEnd = Color(0xFF0EA5E9),
      primary = Color(0xFF0284C7),
      secondary = Color(0xFF38BDF8),
      accent = Color(0xFF14B8A6),
      background = Color(0xFFF0F9FF),
      chatBackground = Color(0xFFE6F5FD),
      surface = Color(0xFFFFFFFF),
      cardBorder = Color(0xFFCAE7F7),
      textPrimary = Color(0xFF0B253A),
      textSecondary = Color(0xFF4B6E87),
      onHeader = Color(0xFFFFFFFF),
      navBarBackground = Color(0xFFFFFFFF),
      navSelected = Color(0xFF0284C7),
      navUnselected = Color(0xFF648299),
      incomingBubble = Color(0xFFD9EEF9),
      incomingText = Color(0xFF0B253A),
      outgoingBubbleStart = Color(0xFF0EA5E9),
      outgoingBubbleEnd = Color(0xFF0369A1),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFFC0E3F5),
      repliedIncomingAccent = Color(0xFF0369A1),
      repliedIncomingText = Color(0xFF072338),
      repliedOutgoingBubbleStart = Color(0xFF0369A1),
      repliedOutgoingBubbleEnd = Color(0xFF0C4A6E),
      repliedOutgoingAccent = Color(0xFFBAE6FD),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFFE0F2FE),
      swatchMid = Color(0xFF38BDF8),
      swatchEnd = Color(0xFF0369A1),
    )

  // 12. Pure Light (Minimal Clean Light)
  val PureLight =
    PdThemeSpec(
      id = "pure_light",
      name = "Pure Light",
      isDark = false,
      artworkStyle = ThemeArtworkStyle.DIAMOND,
      headerStart = Color(0xFFFFFFFF),
      headerEnd = Color(0xFFF1F5F9),
      primary = Color(0xFF0F172A),
      secondary = Color(0xFF2563EB),
      accent = Color(0xFF3B82F6),
      background = Color(0xFFFFFFFF),
      chatBackground = Color(0xFFF6F8FB),
      surface = Color(0xFFFFFFFF),
      cardBorder = Color(0xFFE2E8F0),
      textPrimary = Color(0xFF0F172A),
      textSecondary = Color(0xFF5A6B82),
      onHeader = Color(0xFF0F172A),
      navBarBackground = Color(0xFFFFFFFF),
      navSelected = Color(0xFF0F172A),
      navUnselected = Color(0xFF64748B),
      incomingBubble = Color(0xFFEDF1F7),
      incomingText = Color(0xFF0F172A),
      outgoingBubbleStart = Color(0xFF1E293B),
      outgoingBubbleEnd = Color(0xFF0F172A),
      outgoingText = Color(0xFFFFFFFF),
      repliedIncomingBubble = Color(0xFFDFE6F0),
      repliedIncomingAccent = Color(0xFF2563EB),
      repliedIncomingText = Color(0xFF0F172A),
      repliedOutgoingBubbleStart = Color(0xFF2563EB),
      repliedOutgoingBubbleEnd = Color(0xFF1D4ED8),
      repliedOutgoingAccent = Color(0xFFBFDBFE),
      repliedOutgoingText = Color(0xFFFFFFFF),
      swatchStart = Color(0xFFFFFFFF),
      swatchMid = Color(0xFFE2E8F0),
      swatchEnd = Color(0xFF94A3B8),
    )

  // Compatibility aliases for older references & tests
  val DarkBlue: PdThemeSpec get() = DeepOcean
  val Galaxy: PdThemeSpec get() = PurpleGalaxy
  val Diamond: PdThemeSpec get() = PureLight

  val allThemes: List<PdThemeSpec> =
    listOf(
      ChristmasMidnight,
      Black,
      ClassicDark,
      BlueDefault,
      NightGreenForest,
      DeepOcean,
      PurpleGalaxy,
      EmeraldLuxury,
      MidnightRose,
      SunsetOrange,
      ArcticBlue,
      PureLight,
    )

  fun findById(id: String): PdThemeSpec {
    val clean = id.trim().lowercase()
    allThemes.firstOrNull { it.id == clean }?.let { return it }
    return when (clean) {
      "christmas" -> ChristmasMidnight
      "dark_blue" -> DeepOcean
      "midnight", "grey" -> ClassicDark
      "galaxy", "purple", "purple_royal" -> PurpleGalaxy
      "green", "green_emerald", "gold_luxury" -> EmeraldLuxury
      "red", "rose_garden", "pink", "neon_rose", "floral_elegance" -> MidnightRose
      "orange", "sunset_glow" -> SunsetOrange
      "teal", "ocean_breeze", "aurora" -> ArcticBlue
      "diamond", "light_white", "iphone", "samsung" -> PureLight
      "blue" -> BlueDefault
      "black" -> Black
      else -> ChristmasMidnight
    }
  }

  fun resolveEffectiveTheme(
    appearanceMode: ThemeAppearanceMode,
    themeId: String,
    systemIsDark: Boolean,
  ): PdThemeSpec {
    val selected = findById(themeId)
    return when (appearanceMode) {
      ThemeAppearanceMode.CUSTOM -> selected
      ThemeAppearanceMode.LIGHT -> if (!selected.isDark) selected else BlueDefault
      ThemeAppearanceMode.DARK -> if (selected.isDark) selected else ClassicDark
      ThemeAppearanceMode.SYSTEM -> {
        if (systemIsDark) {
          if (selected.isDark) selected else ClassicDark
        } else {
          if (!selected.isDark) selected else BlueDefault
        }
      }
    }
  }
}

enum class ThemeAppearanceMode(val id: String, val label: String) {
  SYSTEM("system", "System Default"),
  LIGHT("light", "Light Mode"),
  DARK("dark", "Dark Mode"),
  CUSTOM("custom", "Custom Theme"),
  ;

  companion object {
    fun fromId(id: String?): ThemeAppearanceMode =
      entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: CUSTOM
  }
}
