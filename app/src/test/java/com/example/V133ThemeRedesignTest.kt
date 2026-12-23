package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesRepository
import com.example.ui.components.ThemeAmbientBackdrop
import com.example.ui.screens.ThemesScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.ThemeAppearanceMode
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class V133ThemeRedesignTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    runBlocking { PreferencesRepository(context).clearForTest() }
  }

  private fun contrastRatio(fg: Color, bg: Color): Float {
    val l1 = fg.luminance()
    val l2 = bg.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
  }

  @Test
  fun catalogContainsChristmasMidnightPlusAll15RedesignedThemesWithUniqueIdentity() {
    val all = PdThemeCatalog.allThemes
    assertEquals("Expected 16 total themes (Christmas Midnight + 15 redesigned)", 16, all.size)
    assertEquals("All theme IDs must be unique", 16, all.map { it.id }.toSet().size)
    assertEquals("All theme names must be unique", 16, all.map { it.name }.toSet().size)
    assertEquals("All artwork styles must be unique", 16, all.map { it.artworkStyle }.toSet().size)
    assertEquals("All animation kinds must be unique", 16, all.map { it.animationKind }.toSet().size)

    // Preserved default
    val first = all.first()
    assertEquals("christmas_midnight", first.id)
    assertEquals("Christmas Midnight", first.name)
    assertEquals("Default", first.subtitle)
    assertTrue(first.isFestiveChristmas)
    assertTrue(first.isDark)

    // Preserved core themes
    assertTrue(all.any { it.id == "blue" && it.name == "Blue" && !it.isDark })
    assertTrue(all.any { it.id == "black" && it.name == "Black" && it.isDark })
    assertTrue(all.any { it.id == "deep_ocean" && it.name == "Dark Blue" && it.isDark })

    // All 12 new themes
    val expectedNewIds =
      listOf(
        "aurora",
        "cyber_neon",
        "royal_purple",
        "emerald",
        "sunset",
        "ocean",
        "rose_gold",
        "sakura",
        "arctic_frost",
        "lava",
        "desert",
        "pearl_light",
      )
    expectedNewIds.forEach { id ->
      assertTrue("Missing expected redesigned theme: $id", all.any { it.id == id })
    }
  }

  @Test
  fun all16ThemesMeetContrastRequirementsOnPrimarySurfacesAndBubbles() {
    PdThemeCatalog.allThemes.forEach { theme ->
      val textContrast = contrastRatio(theme.textPrimary, theme.background)
      assertTrue(
        "${theme.name} textPrimary/background contrast too low: $textContrast",
        textContrast >= 7.0f,
      )
      val surfaceContrast = contrastRatio(theme.textPrimary, theme.surface)
      assertTrue(
        "${theme.name} textPrimary/surface contrast too low: $surfaceContrast",
        surfaceContrast >= 7.0f,
      )
      val incomingContrast = contrastRatio(theme.incomingText, theme.incomingBubble)
      assertTrue(
        "${theme.name} incomingText/incomingBubble contrast too low: $incomingContrast",
        incomingContrast >= 4.5f,
      )
      val outStartContrast = contrastRatio(theme.outgoingText, theme.outgoingBubbleStart)
      assertTrue(
        "${theme.name} outgoingText/outgoingBubbleStart contrast too low: $outStartContrast",
        outStartContrast >= 3.0f,
      )
      val outEndContrast = contrastRatio(theme.outgoingText, theme.outgoingBubbleEnd)
      assertTrue(
        "${theme.name} outgoingText/outgoingBubbleEnd contrast too low: $outEndContrast",
        outEndContrast >= 4.5f,
      )
      val headerContrast = contrastRatio(theme.onHeader, theme.headerStart)
      assertTrue(
        "${theme.name} onHeader/headerStart contrast too low: $headerContrast",
        headerContrast >= 4.0f,
      )
      assertTrue("${theme.name} tagline should not be blank", theme.tagline.isNotBlank())
    }
  }

  @Test
  fun legacyThemeIdsMigrateGracefullyAndAnimationTogglePersists() = runBlocking {
    val repo = PreferencesRepository(context)
    val initial = repo.preferencesFlow.first()
    assertEquals("christmas_midnight", initial.themeId)
    assertTrue(initial.themeAnimationsEnabled)

    repo.updateTheme("dark_blue")
    assertEquals("deep_ocean", repo.preferencesFlow.first().themeId)

    repo.updateTheme("aurora")
    assertEquals("aurora", repo.preferencesFlow.first().themeId)

    repo.updateTheme("pearl_light")
    assertEquals("pearl_light", repo.preferencesFlow.first().themeId)

    repo.updateThemeAnimationsEnabled(false)
    assertFalse(repo.preferencesFlow.first().themeAnimationsEnabled)

    repo.updateThemeAnimationsEnabled(true)
    assertTrue(repo.preferencesFlow.first().themeAnimationsEnabled)

    // Unknown IDs always safely fall back to Christmas Midnight
    assertEquals("christmas_midnight", PdThemeCatalog.findById("nonexistent_theme_999").id)
  }

  @Test
  fun themesGalleryFiltersCategoriesTogglesMotionAndAppliesSelection() {
    var toggledMotion: Boolean? = null
    var appliedThemeId: String? = null
    var applyCalled = false

    composeRule.setContent {
      PdMessagesTheme(pdTheme = PdThemeCatalog.ChristmasMidnight) {
        ThemesScreen(
          activeThemeId = "christmas_midnight",
          activeAppearanceMode = ThemeAppearanceMode.CUSTOM,
          themeAnimationsEnabled = true,
          showBackButton = true,
          onBack = {},
          onSelectTheme = { appliedThemeId = it },
          onToggleThemeAnimations = { toggledMotion = it },
          onOpenCustomization = {},
          onApplyCompleted = { applyCalled = true },
        )
      }
    }

    composeRule.onNodeWithTag("theme_filter_all").assertIsDisplayed()
    composeRule.onNodeWithText("All (16)").assertIsDisplayed()
    composeRule.onNodeWithTag("theme_animations_toggle").performClick()
    composeRule.waitForIdle()
    assertEquals(false, toggledMotion)

    composeRule.onNodeWithTag("theme_filter_light").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("theme_card_sakura").assertIsDisplayed()
    composeRule.onNodeWithTag("theme_card_arctic_frost").assertIsDisplayed()
    composeRule.onNodeWithTag("theme_card_pearl_light").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("theme_card_sakura").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("apply_theme_button").performClick()
    composeRule.waitForIdle()
    assertEquals("sakura", appliedThemeId)
    assertTrue(applyCalled)
  }

  @Test
  fun all16ThemeAmbientBackdropsRenderCleanlyWithMotionOnAndOff() {
    val activeIdx = androidx.compose.runtime.mutableStateOf(0)
    val motionEnabled = androidx.compose.runtime.mutableStateOf(true)

    composeRule.setContent {
      val theme = PdThemeCatalog.allThemes[activeIdx.value]
      PdMessagesTheme(pdTheme = theme, themeAnimationsEnabled = motionEnabled.value) {
        Box(modifier = Modifier.size(320.dp, 240.dp)) {
          ThemeAmbientBackdrop(
            themeSpec = theme,
            modifier = Modifier.size(320.dp, 240.dp),
            showGreetingWatermark = theme.isFestiveChristmas,
          )
        }
      }
    }

    PdThemeCatalog.allThemes.indices.forEach { idx ->
      motionEnabled.value = true
      activeIdx.value = idx
      composeRule.waitForIdle()

      motionEnabled.value = false
      composeRule.waitForIdle()
    }
  }
}
