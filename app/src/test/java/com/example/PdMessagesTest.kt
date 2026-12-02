package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.UserPreferences
import com.example.domain.Categorizer
import com.example.domain.ConversationCategory
import com.example.domain.ReplyProtocol
import com.example.domain.ReplyTarget
import com.example.security.AppLockManager
import com.example.security.BackupSmsRecord
import com.example.security.EncryptedBackupManager
import com.example.ui.theme.PdThemeCatalog
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdMessagesTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun appLaunchesToSplashAndRendersLogo() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("splash_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_logo").assertIsDisplayed()
  }

  @Test
  fun allBuiltInThemesHaveDistinctColorsAndOrdinaryVsRepliedContrast() {
    val themes = PdThemeCatalog.allThemes
    assertTrue("Expected at least 10 themes", themes.size >= 10)
    val ids = themes.map { it.id }.toSet()
    assertEquals(themes.size, ids.size)

    for (t in themes) {
      assertNotEquals(
        "Ordinary vs Replied incoming bubble must differ in ${t.name}",
        t.incomingBubble,
        t.repliedIncomingBubble,
      )
      assertNotEquals(
        "Ordinary vs Replied outgoing bubble must differ in ${t.name}",
        t.outgoingBubbleStart,
        t.repliedOutgoingBubbleStart,
      )
    }
  }

  @Test
  fun replyProtocolEncodesDecodesWithoutFalsePositives() {
    val target = ReplyTarget(messageId = 42L, senderLabel = "Sarah", originalBody = "Are you coming today?")
    val encoded =
      ReplyProtocol.encodeOutgoingReply(
        userText = "Yes, I will be there!",
        replyTarget = target,
        usePdMetadata = true,
        includePlainTextFallback = true,
      )
    assertFalse(encoded.isPdProtocol)
    assertFalse(encoded.wireBody.contains("[[PD:R:"))
    assertTrue(encoded.wireBody.startsWith("↩ Replying to: Are you coming today?"))

    val decoded = ReplyProtocol.decodeIncomingBody(encoded.wireBody)
    assertEquals("Yes, I will be there!", decoded.displayBody)
    assertEquals("Are you coming today?", decoded.replyToSnippet)
    assertFalse(decoded.isPdProtocolReply)

    val legacyDecoded = ReplyProtocol.decodeIncomingBody("[[PD:R:42:Are you coming today?]]\nOn my way")
    assertEquals("On my way", legacyDecoded.displayBody)
    assertEquals(42L, legacyDecoded.replyToMessageId)
    assertEquals("Are you coming today?", legacyDecoded.replyToSnippet)
    assertTrue(legacyDecoded.isPdProtocolReply)

    // Ordinary text containing brackets should NOT be treated as reply metadata
    val normalText = "See you at [[home]] soon!"
    val decodedNormal = ReplyProtocol.decodeIncomingBody(normalText)
    assertEquals(normalText, decodedNormal.displayBody)
    assertNull(decodedNormal.replyToSnippet)
  }

  @Test
  fun phoneValidationAndCategorizerWorkForInternationalAndOtp() {
    assertTrue(Categorizer.isValidRecipient("+255712345678"))
    assertTrue(Categorizer.isValidRecipient("15012"))
    assertFalse(Categorizer.isValidRecipient("abc"))
    assertFalse(Categorizer.isValidRecipient(""))

    assertEquals(
      ConversationCategory.TRANSACTIONS,
      Categorizer.classifyConversation("MPESA", hasContact = false, isGroup = false, lastBody = "Your verification code is 4921"),
    )
    assertEquals(
      ConversationCategory.GROUPS,
      Categorizer.classifyConversation("+255711111111,+255722222222", hasContact = false, isGroup = true, lastBody = "Meeting at 2pm"),
    )
    assertEquals(
      ConversationCategory.CONTACTS,
      Categorizer.classifyConversation("+255712345678", hasContact = true, isGroup = false, lastBody = "See you later!"),
    )
  }

  @Test
  fun appLockPinHashingVerifiesCorrectlyAndNeverStoresPlaintext() {
    val result = AppLockManager.hashPin("4829")
    assertNotEquals("4829", result.hashBase64)
    assertTrue(AppLockManager.verifyPin("4829", result.hashBase64, result.saltBase64))
    assertFalse(AppLockManager.verifyPin("0000", result.hashBase64, result.saltBase64))
  }

  @Test
  fun encryptedBackupRoundTripPreservesPreferencesAndSms(): Unit = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tmpFile = File(context.cacheDir, "test_backup.pdbak")
    val uri = Uri.fromFile(tmpFile)

    val prefs = UserPreferences(themeId = "neon_rose", fontSizeSp = 18f, swipeToReplyEnabled = true)
    val exportRes =
      EncryptedBackupManager.exportEncryptedBackup(
        context = context,
        destUri = uri,
        passphrase = "strong-passphrase",
        preferences = prefs,
        blockedNumbers = listOf(BlockedNumberEntity("700112233", "+255700112233", "Spam")),
        threadPrefs = emptyList(),
        scheduledSms = emptyList(),
        replyMeta = emptyList(),
        smsSnapshot = listOf(BackupSmsRecord("+255712345678", "Hello PD", 1700000000L, 1, true)),
      )
    assertTrue(exportRes.isSuccess)

    val wrongPass = EncryptedBackupManager.importEncryptedBackup(context, uri, "wrong-pass")
    assertTrue(wrongPass.isFailure)

    val importRes = EncryptedBackupManager.importEncryptedBackup(context, uri, "strong-passphrase")
    assertTrue(importRes.isSuccess)
    val payload = importRes.getOrThrow()
    assertEquals("neon_rose", payload.preferences.themeId)
    assertEquals(18f, payload.preferences.fontSizeSp)
    assertEquals(1, payload.blockedNumbers.size)
    assertEquals(1, payload.smsSnapshot.size)
    assertEquals("Hello PD", payload.smsSnapshot.first().body)

    tmpFile.delete()
  }.let { }
}
