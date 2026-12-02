package com.example

import com.example.domain.Categorizer
import com.example.domain.ConversationCategory
import com.example.domain.ReplyProtocol
import com.example.domain.ReplyTarget
import com.example.security.AppLockManager
import com.example.ui.theme.PdThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PdCoreUnitTest {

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
    // Even if legacy flag usePdMetadata=true is passed, outgoing SMS NEVER emit [[PD:R:...]] headers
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

    // Legacy [[PD:R:...]] incoming history still decodes cleanly
    val legacyDecoded = ReplyProtocol.decodeIncomingBody("[[PD:R:42:Are you coming today?]]\nYes, I will be there!")
    assertEquals("Yes, I will be there!", legacyDecoded.displayBody)
    assertEquals(42L, legacyDecoded.replyToMessageId)
    assertEquals("Are you coming today?", legacyDecoded.replyToSnippet)
    assertTrue(legacyDecoded.isPdProtocolReply)

    val normalText = "See you at [[home]] soon!"
    val decodedNormal = ReplyProtocol.decodeIncomingBody(normalText)
    assertEquals(normalText, decodedNormal.displayBody)
    assertNull(decodedNormal.replyToSnippet)
  }

  @Test
  fun smsSegmentCalculationHandlesGsmAndUnicode() {
    val gsm = ReplyProtocol.calculateSegments("Hello PD MESSAGES")
    assertEquals(1, gsm.segmentCount)
    assertFalse(gsm.isUnicode)

    val unicode = ReplyProtocol.calculateSegments("Hello 😊")
    assertEquals(1, unicode.segmentCount)
    assertTrue(unicode.isUnicode)

    val longMsg = "A".repeat(170)
    val multi = ReplyProtocol.calculateSegments(longMsg)
    assertEquals(2, multi.segmentCount)
  }

  @Test
  fun phoneValidationAndCategorizerWorkForInternationalAndOtp() {
    assertTrue(Categorizer.isValidRecipient("+255712345678"))
    assertTrue(Categorizer.isValidRecipient("15012"))
    assertFalse(Categorizer.isValidRecipient("abc"))
    assertFalse(Categorizer.isValidRecipient(""))

    assertEquals(
      ConversationCategory.TRANSACTIONS,
      Categorizer.classifyConversation(
        "MPESA",
        hasContact = false,
        isGroup = false,
        lastBody = "Your verification code is 4921",
      ),
    )
    assertEquals(
      ConversationCategory.GROUPS,
      Categorizer.classifyConversation(
        "+255711111111,+255722222222",
        hasContact = false,
        isGroup = true,
        lastBody = "Meeting at 2pm",
      ),
    )
    assertEquals(
      ConversationCategory.CONTACTS,
      Categorizer.classifyConversation(
        "+255712345678",
        hasContact = true,
        isGroup = false,
        lastBody = "See you later!",
      ),
    )
  }

  @Test
  fun appLockPinHashingVerifiesCorrectlyAndNeverStoresPlaintext() {
    val result = AppLockManager.hashPin("4829")
    assertNotEquals("4829", result.hashBase64)
    assertTrue(AppLockManager.verifyPin("4829", result.hashBase64, result.saltBase64))
    assertFalse(AppLockManager.verifyPin("0000", result.hashBase64, result.saltBase64))
  }
}
