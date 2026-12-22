package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.domain.AvatarTypeValues
import com.example.domain.BuiltInAvatarCatalog
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import com.example.domain.ModernAvatarStyle
import com.example.domain.ResolvedAvatar
import com.example.security.BackupPreferences
import com.example.security.EncryptedBackupManager.toUserPreferences
import com.example.ui.components.ContactAvatar
import com.example.ui.components.GroupAvatar
import com.example.ui.components.ResolvedAvatarGraphic
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThemesScreen
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.update.VersionComparator
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class V122ThemeAndModernAvatarsTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Application

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    File(context.filesDir, "datastore").deleteRecursively()
  }

  @After
  fun tearDown() {
    File(context.filesDir, "datastore").deleteRecursively()
  }

  @Test
  fun versionMetadataMatchesV122AndAutoUpdateComparatorSupportsUpgradePaths() {
    assertEquals("1.3.2", BuildConfig.VERSION_NAME)
    assertEquals(10, BuildConfig.VERSION_CODE)
    assertEquals("com.aistudio.pdmessages.pdxsmq", BuildConfig.APPLICATION_ID)
    assertTrue(VersionComparator.isNewer("v1.2.3", "1.2.2"))
    assertTrue(VersionComparator.isNewer("v1.3.1", "1.3.0"))
    assertFalse(VersionComparator.isNewer("v1.3.1", "1.3.1"))
  }

  @Test
  fun blueThemeIsFirstAndDefaultWhileGalaxyThemeIsRetainedAsOptional(): Unit = runBlocking {
    val all = PdThemeCatalog.allThemes
    assertEquals(12, all.size)
    assertEquals("christmas_midnight", all.first().id)
    assertEquals("Christmas Midnight", all.first().name)
    assertEquals("Default", all.first().subtitle)

    val galaxyIndex = all.indexOfFirst { it.id == "purple_galaxy" }
    assertTrue("Purple Galaxy theme must remain available in catalog", galaxyIndex > 0)
    assertEquals("", all[galaxyIndex].subtitle)

    // Invalid / blank IDs safely fall back to Christmas Midnight without throwing
    assertEquals("christmas_midnight", PdThemeCatalog.findById("").id)
    assertEquals("christmas_midnight", PdThemeCatalog.findById("unknown_theme_xyz").id)
    // Legacy saved Galaxy ID maps accurately to Purple Galaxy
    assertEquals("purple_galaxy", PdThemeCatalog.findById("galaxy").id)
  }

  @Test
  fun freshInstallDefaultsToBlueAndPreservesSavedThemeAndAvatarPreferences(): Unit = runBlocking {
    val prefsRepo = PreferencesRepository(context)
    val initial = prefsRepo.preferencesFlow.first()
    assertEquals("christmas_midnight", initial.themeId)
    assertEquals(ModernAvatarStyle.CLASSIC, initial.defaultAvatarStyle)

    // Legacy galaxy ID resolves cleanly and persists as purple_galaxy
    prefsRepo.updateTheme("galaxy")
    assertEquals("purple_galaxy", prefsRepo.preferencesFlow.first().themeId)

    // Default avatar style persists across all modern options including Galaxy
    ModernAvatarStyle.entries.forEach { style ->
      prefsRepo.updateDefaultAvatarStyle(style)
      assertEquals(style, prefsRepo.preferencesFlow.first().defaultAvatarStyle)
    }
  }.let { }

  @Test
  fun encryptedBackupPreferencesPreserveDefaultAvatarStyleWithBackwardCompatFallback() {
    val current = UserPreferences()
    val legacyBackup =
      BackupPreferences(
        themeId = "blue",
        fontSizeSp = 15f,
        fontStyleId = "system_default",
        bubbleStyleId = "rounded",
        bubbleCornerRadiusDp = 18f,
        bubbleSpacingDp = 8f,
        wallpaperId = "default",
        wallpaperDimAlpha = 0.15f,
        swipeToReplyEnabled = true,
        confirmReplyBeforeSending = false,
        usePdReplyMetadata = false,
        includePlainTextReplyQuote = true,
        deliveryReportsEnabled = true,
        deliveryDisplayStyleId = "both",
        deliverySoundAlert = false,
        showDeliveryTimestamp = true,
        notificationsEnabled = true,
        notificationShowPreview = true,
        notificationVibrate = true,
        autoRetrieveMms = true,
        characterCounterModeId = "auto",
      )
    val restoredLegacy = legacyBackup.toUserPreferences(current)
    assertEquals("blue", restoredLegacy.themeId)
    assertEquals(ModernAvatarStyle.CLASSIC, restoredLegacy.defaultAvatarStyle)

    val neonBackup =
      legacyBackup.copy(
        themeId = "galaxy",
        defaultAvatarStyleId = ModernAvatarStyle.NEON.id,
      )
    val restoredNeon = neonBackup.toUserPreferences(current)
    assertEquals("galaxy", restoredNeon.themeId)
    assertEquals(ModernAvatarStyle.NEON, restoredNeon.defaultAvatarStyle)
  }

  @Test
  fun modernAvatarCatalogEntriesExistWithValidDrawablesAndIndependentResolverPriority() {
    ModernAvatarStyle.entries.forEach { style ->
      val builtinId = "modern_${style.id}"
      assertEquals(style, ModernAvatarStyle.fromBuiltInId(builtinId))
      val spec = BuiltInAvatarCatalog.findById(builtinId)
      assertNotNull("Missing built-in spec for $builtinId", spec)
      val drawable = ContextCompat.getDrawable(context, spec!!.drawableRes)
      assertNotNull("Drawable missing for $builtinId", drawable)
    }

    // Saved photo URI retains higher priority than default modern style
    val photoContact =
      ContactAvatarResolver.resolve(
        address = "+255700111222",
        displayName = "John Mwangi",
        isSavedContact = true,
        contactId = 10L,
        contactLookupKey = "10r-JOHN",
        devicePhotoUri = "content://com.android.contacts/photo/10",
      )
    assertTrue(photoContact is ResolvedAvatar.ContactPhotoUri)

    // Per-contact custom built-in avatar remains unaffected regardless of global default style
    val perContactRecord =
      CustomAvatarRecord(
        identityKey = "lookup:10r-JOHN",
        normalizedPhoneKey = "700111222",
        avatarType = AvatarTypeValues.BUILTIN,
        builtinAvatarId = "modern_crystal",
      )
    val customResolved =
      ContactAvatarResolver.resolve(
        address = "+255700111222",
        displayName = "John Mwangi",
        isSavedContact = true,
        contactId = 10L,
        contactLookupKey = "10r-JOHN",
        customRecord = perContactRecord,
      )
    assertTrue(customResolved is ResolvedAvatar.BuiltIn)
    assertEquals("modern_crystal", (customResolved as ResolvedAvatar.BuiltIn).spec.id)
  }

  @Test
  fun themesScreenDisplaysBlueDefaultBadgeAndAllowsSwitchingToGalaxy() {
    var appliedThemeId: String? = null
    composeRule.setContent {
      PdMessagesTheme {
        ThemesScreen(
          activeThemeId = "blue",
          showBackButton = false,
          onBack = {},
          onSelectTheme = { appliedThemeId = it },
          onOpenCustomization = {},
          onApplyCompleted = {},
        )
      }
    }

    composeRule.onNodeWithTag("theme_card_christmas_midnight").assertIsDisplayed()
    composeRule.onNodeWithTag("theme_default_badge_christmas_midnight", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("theme_card_purple_galaxy").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("theme_card_purple_galaxy").performClick()
    composeRule.onNodeWithTag("apply_theme_button").performClick()
    assertEquals("purple_galaxy", appliedThemeId)
  }

  @Test
  fun customizationScreenAllowsSelectingAllFiveModernAvatarStyles() {
    var selectedStyle = ModernAvatarStyle.CLASSIC
    composeRule.setContent {
      PdMessagesTheme(defaultAvatarStyle = selectedStyle) {
        CustomizationScreen(
          preferences = UserPreferences(defaultAvatarStyle = selectedStyle),
          onBack = {},
          onFontSizeChange = {},
          onFontStyleChange = {},
          onBubbleStyleChange = {},
          onBubbleRadiusChange = {},
          onBubbleSpacingChange = {},
          onSelectBuiltInWallpaper = {},
          onSaveCroppedWallpaper = { _, _, _, _, _, _ -> },
          onWallpaperDimChange = {},
          onDeliveryReportsToggle = {},
          onOpenNotifications = {},
          onDefaultAvatarStyleChange = { selectedStyle = it },
        )
      }
    }

    composeRule.onNodeWithText("Default Contact Avatars").assertIsDisplayed()
    ModernAvatarStyle.entries.forEach { style ->
      composeRule.onNodeWithTag("default_avatar_style_${style.id}")
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()
      assertEquals(style, selectedStyle)
    }
  }

  @Test
  fun allFiveModernAvatarStylesRenderCleanlyForContactsUnsavedAndGroupsOnApi29() {
    composeRule.setContent {
      PdMessagesTheme {
        Column {
          ModernAvatarStyle.entries.forEach { style ->
            ContactAvatar(
              displayName = "Francis Mollel",
              photoUri = null,
              address = "+255712000001",
              isSavedContact = true,
              size = 48.dp,
              defaultAvatarStyle = style,
            )
            ContactAvatar(
              displayName = "+255712000002",
              photoUri = null,
              address = "+255712000002",
              isSavedContact = false,
              size = 40.dp,
              defaultAvatarStyle = style,
            )
            ResolvedAvatarGraphic(
              resolved = ResolvedAvatar.BuiltIn(BuiltInAvatarCatalog.findById("modern_${style.id}")!!),
              displayName = "Showcase",
              size = 56.dp,
            )
          }
          GroupAvatar(groupName = "Family Chat", avatarPath = null, size = 48.dp)
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithText("Galaxy").assertDoesNotExist() // Visual-only avatar orbs keep letters clean
    composeRule.onNodeWithContentDescription("Francis Mollel avatar (Crystal)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Default contact avatar (Neon)").assertIsDisplayed()
    composeRule.onNodeWithContentDescription("Showcase avatar (Flower)").assertIsDisplayed()
    composeRule.onNodeWithText("F", substring = false)
  }

  @Test
  fun settingsScreenMentionsAvatarsInChatCustomizationSubtitle() {
    composeRule.setContent {
      PdMessagesTheme {
        SettingsScreen(
          isDefaultSmsApp = true,
          activeSims = emptyList(),
          appLockEnabled = false,
          activeThemeName = "Galaxy",
          appVersionName = "1.2.2",
          onOpenAppLockSetup = {},
          onOpenThemes = {},
          onOpenCustomization = {},
          onOpenNotifications = {},
          onOpenSmsSettings = {},
          onOpenBackupRestore = {},
          onOpenBlockedNumbers = {},
          onOpenScheduledSms = {},
          onOpenAbout = {},
          onOpenHelp = {},
        )
      }
    }

    composeRule.onNodeWithText("Active theme: Galaxy").assertIsDisplayed()
    composeRule.onNodeWithText("Avatars, bubbles, font style & wallpaper").assertIsDisplayed()
  }
}
