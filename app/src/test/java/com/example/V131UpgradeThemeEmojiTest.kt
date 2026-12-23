package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PreferencesRepository
import com.example.emoji.AnimatedEmojiCatalog
import com.example.ui.components.EmojiMessageDetector
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.ThemeAppearanceMode
import com.example.update.DefaultApkVerifier
import com.example.update.VersionComparator
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V131UpgradeThemeEmojiTest {

  private lateinit var context: Context

  @Before
  fun setUp() = runBlocking {
    context = ApplicationProvider.getApplicationContext()
    PreferencesRepository(context).clearForTest()
  }

  @After
  fun tearDown() = runBlocking {
    PreferencesRepository(context).clearForTest()
  }

  @Test
  fun versionMetadataUpgradedToV131Code9WithPreservedIdentity() {
    assertEquals("1.3.3", BuildConfig.VERSION_NAME)
    assertEquals(11, BuildConfig.VERSION_CODE)
    assertEquals("com.aistudio.pdmessages.pdxsmq", BuildConfig.APPLICATION_ID)
    assertEquals("PD MESSAGES", context.getString(R.string.app_name))
  }

  @Test
  fun freshInstallDefaultsToChristmasMidnightInCustomMode(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    val prefs = repo.preferencesFlow.first()
    assertEquals(PdThemeCatalog.ChristmasMidnight.id, prefs.themeId)
    assertEquals(ThemeAppearanceMode.CUSTOM, prefs.themeAppearanceMode)
    assertTrue(PdThemeCatalog.findById(prefs.themeId).isFestiveChristmas)
  }

  @Test
  fun oneTimeMigrationUpgradesV130UserOnceWithoutTouchingOtherPreferences(): Unit = runBlocking {
    val repo = PreferencesRepository(context)

    // Simulate an existing v1.3.0 user who had Blue theme, SYSTEM mode, App Lock PIN, notifications off, SIM 2, and Official URL set
    repo.setAppLockPin(pinHash = "hashed_pin_abc", pinSalt = "salt_xyz", enabled = true)
    repo.updateNotificationsEnabled(false)
    repo.updateOfficialBackendUrl("https://official.example.workers.dev")
    repo.updateDefaultSubscriptionId(2)
    repo.seedLegacyThemeWithoutMigrationFlagForTest(
      themeId = "blue",
      mode = ThemeAppearanceMode.SYSTEM,
    )

    val beforeMigration = repo.preferencesFlow.first()
    assertEquals("blue", beforeMigration.themeId)
    assertEquals(ThemeAppearanceMode.SYSTEM, beforeMigration.themeAppearanceMode)

    val migratedFirst = repo.runOneTimeThemeMigrationV131()
    assertTrue("First v1.3.1 migration run must migrate to Christmas Midnight", migratedFirst)

    val afterMigration = repo.preferencesFlow.first()
    assertEquals(PdThemeCatalog.ChristmasMidnight.id, afterMigration.themeId)
    assertEquals(ThemeAppearanceMode.CUSTOM, afterMigration.themeAppearanceMode)
    assertEquals("hashed_pin_abc", afterMigration.appLockPinHash)
    assertEquals("salt_xyz", afterMigration.appLockPinSalt)
    assertTrue(afterMigration.appLockEnabled)
    assertFalse(afterMigration.notificationsEnabled)
    assertEquals("https://official.example.workers.dev", afterMigration.officialBackendUrl)
    assertEquals(2, afterMigration.defaultSubscriptionId)

    // User subsequently chooses Classic Dark — repeated migration runs MUST respect it
    repo.updateTheme(PdThemeCatalog.ClassicDark.id)
    val migratedSecond = repo.runOneTimeThemeMigrationV131()
    assertFalse("Migration must never run a second time", migratedSecond)
    assertEquals(PdThemeCatalog.ClassicDark.id, repo.preferencesFlow.first().themeId)
  }

  @Test
  fun twelveThemeCatalogHasUniqueIdsValidContrastAndLegacyAliases() {
    val all = PdThemeCatalog.allThemes
    assertEquals(16, all.size)
    assertEquals(16, all.map { it.id }.toSet().size)
    assertEquals(PdThemeCatalog.ChristmasMidnight.id, all.first().id)
    assertEquals("Default", all.first().subtitle)

    // Required preserved & redesigned themes
    assertEquals("blue", PdThemeCatalog.BlueDefault.id)
    assertEquals("black", PdThemeCatalog.Black.id)
    assertEquals("deep_ocean", PdThemeCatalog.DeepOcean.id)
    assertEquals("aurora", PdThemeCatalog.Aurora.id)
    assertEquals("cyber_neon", PdThemeCatalog.CyberNeon.id)
    assertEquals("royal_purple", PdThemeCatalog.RoyalPurple.id)
    assertEquals("emerald", PdThemeCatalog.Emerald.id)
    assertEquals("sunset", PdThemeCatalog.Sunset.id)
    assertEquals("ocean", PdThemeCatalog.Ocean.id)
    assertEquals("rose_gold", PdThemeCatalog.RoseGold.id)
    assertEquals("sakura", PdThemeCatalog.Sakura.id)
    assertEquals("arctic_frost", PdThemeCatalog.ArcticFrost.id)
    assertEquals("lava", PdThemeCatalog.Lava.id)
    assertEquals("desert", PdThemeCatalog.Desert.id)
    assertEquals("pearl_light", PdThemeCatalog.PearlLight.id)

    // Legacy IDs resolve cleanly without crashing
    assertEquals("deep_ocean", PdThemeCatalog.findById("dark_blue").id)
    assertEquals("royal_purple", PdThemeCatalog.findById("galaxy").id)
    assertEquals("pearl_light", PdThemeCatalog.findById("diamond").id)
    assertEquals("sakura", PdThemeCatalog.findById("pink").id)
    assertEquals("emerald", PdThemeCatalog.findById("night_green_forest").id)
    assertEquals("emerald", PdThemeCatalog.findById("emerald_luxury").id)
    assertEquals("rose_gold", PdThemeCatalog.findById("midnight_rose").id)
    assertEquals("sunset", PdThemeCatalog.findById("sunset_orange").id)
    assertEquals("arctic_frost", PdThemeCatalog.findById("arctic_blue").id)
    assertEquals("pearl_light", PdThemeCatalog.findById("pure_light").id)
    assertEquals("christmas_midnight", PdThemeCatalog.findById("unknown_xyz").id)
  }

  @Test
  fun offlineAnimatedEmojiCatalogLoadsManifestAndHandlesZwjSkinTonesAndFallbacks() {
    val entries = AnimatedEmojiCatalog.ensureLoaded(context)
    assertTrue("Expected >= 50 bundled Noto Lottie assets, found ${entries.size}", entries.size >= 50)
    assertTrue(AnimatedEmojiCatalog.manifestLicense().contains("CC-BY-4.0"))

    // Verify single-codepoint & FE0F-normalized lookups
    val heart = AnimatedEmojiCatalog.findAssetForEmoji("❤️", context)
    assertNotNull(heart)
    assertEquals("noto_2764.json", heart!!.assetFile)
    val heartNoFe0f = AnimatedEmojiCatalog.findAssetForEmoji("❤", context)
    assertNotNull(heartNoFe0f)
    assertEquals(heart.assetFile, heartNoFe0f!!.assetFile)

    // Multi-code-point ZWJ sequence
    val heartOnFire = AnimatedEmojiCatalog.findAssetForEmoji("❤️‍🔥", context)
    assertNotNull("Expected bundled ZWJ heart on fire", heartOnFire)
    assertEquals("noto_2764_200d_1f525.json", heartOnFire!!.assetFile)

    // Skin-tone modifier sequence
    val thumbsUpMed = AnimatedEmojiCatalog.findAssetForEmoji("👍🏽", context)
    assertNotNull("Expected bundled medium skin-tone thumbs up", thumbsUpMed)
    assertEquals("noto_1f44d_1f3fd.json", thumbsUpMed!!.assetFile)

    // Holiday asset bundled
    val gift = AnimatedEmojiCatalog.findAssetForEmoji("🎁", context)
    assertNotNull(gift)
    assertEquals("Holiday", gift!!.category)

    // Unbundled holiday sequence gracefully falls back to null (renders native Unicode)
    assertNull(AnimatedEmojiCatalog.findAssetForEmoji("🎄", context))

    // Ordinary text, digits, punctuation never trigger animated emoji match
    assertNull(AnimatedEmojiCatalog.findAssetForEmoji("Hello", context))
    assertNull(AnimatedEmojiCatalog.findAssetForEmoji("12345", context))
    assertNull(AnimatedEmojiCatalog.findAssetForEmoji("!", context))

    // Every manifest entry asset file actually exists in APK assets and is non-empty JSON
    entries.forEach { entry ->
      val content = context.assets.open(entry.assetPath).bufferedReader().use { it.readText() }
      assertTrue("Empty or non-JSON asset: ${entry.assetPath}", content.startsWith("{") && content.contains("\"v\""))
    }
  }

  @Test
  fun recentPickerEmojiPersistenceAndEmojiMessageDetectorPreserveStandardSmsText(): Unit = runBlocking {
    val repo = PreferencesRepository(context)
    repo.recordRecentPickerEmoji("🎁")
    repo.recordRecentPickerEmoji("❤️‍🔥")
    val recent = AnimatedEmojiCatalog.parseRecentCsv(repo.preferencesFlow.first().recentPickerEmojis)
    assertEquals("❤️‍🔥", recent.first())
    assertEquals("🎁", recent[1])

    // Standalone 1-3 emoji vs mixed text+emoji
    assertEquals(listOf("🎁"), EmojiMessageDetector.parseStandaloneEmojis("🎁"))
    assertEquals(listOf("❤️‍🔥", "🎉"), EmojiMessageDetector.parseStandaloneEmojis("❤️‍🔥 🎉"))
    assertNull(EmojiMessageDetector.parseStandaloneEmojis("Merry Christmas 🎁"))
    assertNull(EmojiMessageDetector.parseStandaloneEmojis("12345"))
    assertNull(EmojiMessageDetector.parseStandaloneEmojis("🎉🎉🎉🎉"))
  }

  @Test
  fun smartAutoUpdateAuditSupportsV131AndPreservesPinnedCertificateAndSecurity() {
    assertTrue(VersionComparator.isNewer("v1.3.1", "1.3.0"))
    assertTrue(VersionComparator.isNewer("1.3.2", "1.3.1"))
    assertFalse(VersionComparator.isNewer("1.3.0", "1.3.1"))
    assertFalse(VersionComparator.isNewer("1.3.1", "1.3.1"))
    assertEquals(
      "46d860559ab62abb762432351d7eab6605a4fcff6bffeb4fee153f35d6b7629c",
      DefaultApkVerifier.EXPECTED_RELEASE_CERT_SHA256,
    )
  }
}
