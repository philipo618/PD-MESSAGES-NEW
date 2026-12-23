package com.example.security

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.GroupMessageRecipientEntity
import com.example.data.local.MessageReplyMetaEntity
import com.example.data.local.MultipleTextOperationEntity
import com.example.data.local.MultipleTextRecipientEntity
import com.example.data.local.ScheduledSmsEntity
import com.example.data.local.ThreadPreferenceEntity
import com.example.data.local.UserPreferences
import com.example.domain.BubbleStyleOption
import com.example.domain.CharacterCounterMode
import com.example.domain.DeliveryDisplayStyle
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupPayload(
  val schemaVersion: Int = 2,
  val exportedAt: Long,
  val appName: String = "PD MESSAGES",
  val preferences: BackupPreferences,
  val blockedNumbers: List<BackupBlockedNumber>,
  val threadPreferences: List<BackupThreadPref>,
  val scheduledMessages: List<BackupScheduledSms>,
  val replyMetadata: List<BackupReplyMeta>,
  val smsSnapshot: List<BackupSmsRecord> = emptyList(),
  val groupConversations: List<BackupGroupConversation> = emptyList(),
  val groupMembers: List<BackupGroupMember> = emptyList(),
  val groupMessages: List<BackupGroupMessage> = emptyList(),
  val groupMessageRecipients: List<BackupGroupMessageRecipient> = emptyList(),
  val multipleTextOperations: List<BackupMultipleTextOperation> = emptyList(),
  val multipleTextRecipients: List<BackupMultipleTextRecipient> = emptyList(),
)

@Serializable
data class BackupGroupConversation(
  val groupId: String,
  val name: String,
  val deliveryMode: String,
  val preferredSubId: Int = -1,
  val isPinned: Boolean = false,
  val isMuted: Boolean = false,
  val wallpaperId: String? = null,
  val wallpaperDimAlpha: Float? = null,
  val wallpaperFitMode: String? = null,
  val carrierThreadId: Long = -1L,
  val lastMessagePreview: String = "",
  val lastMessageTimestamp: Long = 0L,
  val unreadCount: Int = 0,
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)

@Serializable
data class BackupGroupMember(
  val groupId: String,
  val normalizedPhoneKey: String,
  val phoneNumber: String,
  val displayNameSnapshot: String,
  val contactId: Long = -1L,
  val contactLookupKey: String = "",
  val addedAt: Long = 0L,
)

@Serializable
data class BackupGroupMessage(
  val messageId: String,
  val groupId: String,
  val body: String,
  val deliveryMode: String,
  val isOutgoing: Boolean = true,
  val senderAddress: String = "",
  val senderName: String = "",
  val timestamp: Long,
  val subscriptionId: Int = -1,
  val simDisplayLabel: String = "",
  val totalRecipients: Int = 0,
  val overallStatus: String = "SENT",
  val note: String? = null,
)

@Serializable
data class BackupGroupMessageRecipient(
  val messageId: String,
  val groupId: String,
  val normalizedPhoneKey: String,
  val recipientNumber: String,
  val recipientName: String,
  val trackingKey: String,
  val status: String,
  val errorDetail: String? = null,
  val deliveryTimestamp: Long? = null,
  val retryCount: Int = 0,
)

@Serializable
data class BackupMultipleTextOperation(
  val operationId: String,
  val body: String,
  val subscriptionId: Int = -1,
  val simDisplayLabel: String = "",
  val requestDeliveryReport: Boolean = true,
  val createdAt: Long = 0L,
  val totalRecipients: Int = 0,
  val isCancelled: Boolean = false,
  val isCompleted: Boolean = true,
)

@Serializable
data class BackupMultipleTextRecipient(
  val operationId: String,
  val normalizedPhoneKey: String,
  val recipientNumber: String,
  val recipientName: String,
  val trackingKey: String,
  val status: String,
  val errorDetail: String? = null,
  val deliveryTimestamp: Long? = null,
  val retryCount: Int = 0,
)

@Serializable
data class BackupPreferences(
  val themeId: String,
  val defaultAvatarStyleId: String = com.example.domain.ModernAvatarStyle.DEFAULT.id,
  val fontSizeSp: Float,
  val fontStyleId: String,
  val fontWeightId: String = FontWeightOption.REGULAR.id,
  val bubbleStyleId: String,
  val bubbleCornerRadiusDp: Float,
  val bubbleSpacingDp: Float,
  val wallpaperId: String,
  val wallpaperDimAlpha: Float,
  val wallpaperFitMode: String = "CROP",
  val swipeToReplyEnabled: Boolean,
  val confirmReplyBeforeSending: Boolean,
  val usePdReplyMetadata: Boolean,
  val includePlainTextReplyQuote: Boolean,
  val deliveryReportsEnabled: Boolean,
  val deliveryDisplayStyleId: String,
  val deliverySoundAlert: Boolean,
  val showDeliveryTimestamp: Boolean,
  val notificationsEnabled: Boolean,
  val notificationSoundEnabled: Boolean = true,
  val notificationShowPreview: Boolean,
  val notificationVibrate: Boolean,
  val sentMessageSoundEnabled: Boolean = true,
  val outgoingHapticEnabled: Boolean = true,
  val inChatIncomingSoundEnabled: Boolean = true,
  val messageToneStyle: String = "classic",
  val sentToneId: String = "soft_digital_tap",
  val receivedToneId: String = "soft_incoming_chime",
  val receivedToneCustomLabel: String = "",
  val inChatReceivedToneId: String = "soft_incoming_chime",
  val inChatReceivedToneCustomLabel: String = "",
  val recentReactionEmojis: String = "❤️,👍,😂,😮,😢,🙏",
  val sendReactionsAsSms: Boolean = true,
  val edgeLightingEnabled: Boolean = true,
  val edgeLightingStyle: String = "theme",
  val autoRetrieveMms: Boolean,
  val characterCounterModeId: String,
)

@Serializable
data class BackupBlockedNumber(
  val normalizedKey: String,
  val displayNumber: String,
  val label: String,
  val addedAt: Long,
)

@Serializable
data class BackupThreadPref(
  val addressKey: String,
  val threadId: Long,
  val isPinned: Boolean,
  val isMuted: Boolean,
  val isArchived: Boolean,
  val wallpaperId: String? = null,
  val wallpaperDimAlpha: Float? = null,
  val wallpaperFitMode: String? = null,
)

@Serializable
data class BackupScheduledSms(
  val recipientNumber: String,
  val recipientName: String,
  val body: String,
  val scheduledAtMillis: Long,
  val subscriptionId: Int,
  val status: String,
)

@Serializable
data class BackupReplyMeta(
  val messageKey: String,
  val threadId: Long,
  val replyToMessageId: Long,
  val replyToSender: String,
  val replyToSnippet: String,
  val isPdProtocolReply: Boolean,
)

@Serializable
data class BackupSmsRecord(
  val address: String,
  val body: String,
  val timestamp: Long,
  val type: Int,
  val read: Boolean,
)

object EncryptedBackupManager {

  private const val MAGIC_HEADER = "PDBAK1"
  private const val SALT_LEN = 16
  private const val IV_LEN = 12
  private const val PBKDF2_ITERS = 30_000
  private val json = Json { ignoreUnknownKeys = true }

  suspend fun exportEncryptedBackup(
    context: Context,
    destUri: Uri,
    passphrase: String,
    preferences: UserPreferences,
    blockedNumbers: List<BlockedNumberEntity>,
    threadPrefs: List<ThreadPreferenceEntity>,
    scheduledSms: List<ScheduledSmsEntity>,
    replyMeta: List<MessageReplyMetaEntity>,
    smsSnapshot: List<BackupSmsRecord>,
    groupConversations: List<GroupConversationEntity> = emptyList(),
    groupMembers: List<GroupMemberEntity> = emptyList(),
    groupMessages: List<GroupMessageEntity> = emptyList(),
    groupMessageRecipients: List<GroupMessageRecipientEntity> = emptyList(),
    multipleTextOperations: List<MultipleTextOperationEntity> = emptyList(),
    multipleTextRecipients: List<MultipleTextRecipientEntity> = emptyList(),
  ): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters." }
        val payload =
          BackupPayload(
            schemaVersion = 2,
            exportedAt = System.currentTimeMillis(),
            preferences =
              BackupPreferences(
                themeId = preferences.themeId,
                defaultAvatarStyleId = preferences.defaultAvatarStyle.id,
                fontSizeSp = preferences.fontSizeSp,
                fontStyleId = preferences.fontStyle.id,
                fontWeightId = preferences.fontWeight.id,
                bubbleStyleId = preferences.bubbleStyle.id,
                bubbleCornerRadiusDp = preferences.bubbleCornerRadiusDp,
                bubbleSpacingDp = preferences.bubbleSpacingDp,
                wallpaperId =
                  if (preferences.wallpaperId == "custom") "default" else preferences.wallpaperId,
                wallpaperDimAlpha = preferences.wallpaperDimAlpha,
                wallpaperFitMode = preferences.wallpaperFitMode,
                swipeToReplyEnabled = preferences.swipeToReplyEnabled,
                confirmReplyBeforeSending = preferences.confirmReplyBeforeSending,
                usePdReplyMetadata = false,
                includePlainTextReplyQuote = true,
                deliveryReportsEnabled = preferences.deliveryReportsEnabled,
                deliveryDisplayStyleId = preferences.deliveryDisplayStyle.id,
                deliverySoundAlert = preferences.deliverySoundAlert,
                showDeliveryTimestamp = preferences.showDeliveryTimestamp,
                notificationsEnabled = preferences.notificationsEnabled,
                notificationSoundEnabled = preferences.notificationSoundEnabled,
                notificationShowPreview = preferences.notificationShowPreview,
                notificationVibrate = preferences.notificationVibrate,
                sentMessageSoundEnabled = preferences.sentMessageSoundEnabled,
                outgoingHapticEnabled = preferences.outgoingHapticEnabled,
                inChatIncomingSoundEnabled = preferences.inChatIncomingSoundEnabled,
                messageToneStyle = preferences.messageToneStyle,
                sentToneId = preferences.sentToneId,
                receivedToneId = preferences.receivedToneId,
                receivedToneCustomLabel = preferences.receivedToneCustomLabel,
                inChatReceivedToneId = preferences.inChatReceivedToneId,
                inChatReceivedToneCustomLabel = preferences.inChatReceivedToneCustomLabel,
                recentReactionEmojis = preferences.recentReactionEmojis,
                sendReactionsAsSms = preferences.sendReactionsAsSms,
                edgeLightingEnabled = preferences.edgeLightingEnabled,
                edgeLightingStyle = preferences.edgeLightingStyle,
                autoRetrieveMms = preferences.autoRetrieveMms,
                characterCounterModeId = preferences.characterCounterMode.id,
              ),
            blockedNumbers =
              blockedNumbers.map {
                BackupBlockedNumber(it.normalizedKey, it.displayNumber, it.label, it.addedAt)
              },
            threadPreferences =
              threadPrefs.map {
                BackupThreadPref(
                  addressKey = it.addressKey,
                  threadId = it.threadId,
                  isPinned = it.isPinned,
                  isMuted = it.isMuted,
                  isArchived = it.isArchived,
                  wallpaperId = if (it.wallpaperId == "custom") null else it.wallpaperId,
                  wallpaperDimAlpha = it.wallpaperDimAlpha,
                  wallpaperFitMode = it.wallpaperFitMode,
                )
              },
            scheduledMessages =
              scheduledSms
                .filter { it.status == "SCHEDULED" }
                .map {
                  BackupScheduledSms(
                    it.recipientNumber,
                    it.recipientName,
                    it.body,
                    it.scheduledAtMillis,
                    it.subscriptionId,
                    it.status,
                  )
                },
            replyMetadata =
              replyMeta.map {
                BackupReplyMeta(
                  it.messageKey,
                  it.threadId,
                  it.replyToMessageId,
                  it.replyToSender,
                  it.replyToSnippet,
                  it.isPdProtocolReply,
                )
              },
            smsSnapshot = smsSnapshot,
            groupConversations =
              groupConversations.map {
                BackupGroupConversation(
                  groupId = it.groupId,
                  name = it.name,
                  deliveryMode = it.deliveryMode,
                  preferredSubId = it.preferredSubId,
                  isPinned = it.isPinned,
                  isMuted = it.isMuted,
                  wallpaperId = if (it.wallpaperId == "custom") null else it.wallpaperId,
                  wallpaperDimAlpha = it.wallpaperDimAlpha,
                  wallpaperFitMode = it.wallpaperFitMode,
                  carrierThreadId = it.carrierThreadId,
                  lastMessagePreview = it.lastMessagePreview,
                  lastMessageTimestamp = it.lastMessageTimestamp,
                  unreadCount = it.unreadCount,
                  createdAt = it.createdAt,
                  updatedAt = it.updatedAt,
                )
              },
            groupMembers =
              groupMembers.map {
                BackupGroupMember(
                  groupId = it.groupId,
                  normalizedPhoneKey = it.normalizedPhoneKey,
                  phoneNumber = it.phoneNumber,
                  displayNameSnapshot = it.displayNameSnapshot,
                  contactId = it.contactId,
                  contactLookupKey = it.contactLookupKey,
                  addedAt = it.addedAt,
                )
              },
            groupMessages =
              groupMessages.map {
                BackupGroupMessage(
                  messageId = it.messageId,
                  groupId = it.groupId,
                  body = it.body,
                  deliveryMode = it.deliveryMode,
                  isOutgoing = it.isOutgoing,
                  senderAddress = it.senderAddress,
                  senderName = it.senderName,
                  timestamp = it.timestamp,
                  subscriptionId = it.subscriptionId,
                  simDisplayLabel = it.simDisplayLabel,
                  totalRecipients = it.totalRecipients,
                  overallStatus = it.overallStatus,
                  note = it.note,
                )
              },
            groupMessageRecipients =
              groupMessageRecipients.map {
                BackupGroupMessageRecipient(
                  messageId = it.messageId,
                  groupId = it.groupId,
                  normalizedPhoneKey = it.normalizedPhoneKey,
                  recipientNumber = it.recipientNumber,
                  recipientName = it.recipientName,
                  trackingKey = it.trackingKey,
                  status = it.status,
                  errorDetail = it.errorDetail,
                  deliveryTimestamp = it.deliveryTimestamp,
                  retryCount = it.retryCount,
                )
              },
            multipleTextOperations =
              multipleTextOperations.map {
                BackupMultipleTextOperation(
                  operationId = it.operationId,
                  body = it.body,
                  subscriptionId = it.subscriptionId,
                  simDisplayLabel = it.simDisplayLabel,
                  requestDeliveryReport = it.requestDeliveryReport,
                  createdAt = it.createdAt,
                  totalRecipients = it.totalRecipients,
                  isCancelled = it.isCancelled,
                  isCompleted = it.isCompleted,
                )
              },
            multipleTextRecipients =
              multipleTextRecipients.map {
                BackupMultipleTextRecipient(
                  operationId = it.operationId,
                  normalizedPhoneKey = it.normalizedPhoneKey,
                  recipientNumber = it.recipientNumber,
                  recipientName = it.recipientName,
                  trackingKey = it.trackingKey,
                  status = it.status,
                  errorDetail = it.errorDetail,
                  deliveryTimestamp = it.deliveryTimestamp,
                  retryCount = it.retryCount,
                )
              },
          )

        val plaintext = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
        val key = deriveAesKey(passphrase.toCharArray(), salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext)

        val magic = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        val outBytes =
          ByteBuffer.allocate(magic.size + salt.size + iv.size + ciphertext.size)
            .put(magic)
            .put(salt)
            .put(iv)
            .put(ciphertext)
            .array()

        context.contentResolver.openOutputStream(destUri)?.use { os ->
          os.write(outBytes)
          os.flush()
        } ?: error("Unable to open destination file for writing.")

        outBytes.size
      }
    }

  suspend fun importEncryptedBackup(
    context: Context,
    srcUri: Uri,
    passphrase: String,
  ): Result<BackupPayload> =
    withContext(Dispatchers.IO) {
      runCatching {
        require(passphrase.isNotEmpty()) { "Enter your backup passphrase." }
        val bytes =
          context.contentResolver.openInputStream(srcUri)?.use { it.readBytes() }
            ?: error("Unable to open backup file.")

        val magicBytes = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        require(bytes.size > magicBytes.size + SALT_LEN + IV_LEN + 16) {
          "Invalid or corrupted PD MESSAGES backup file."
        }
        val header = bytes.copyOfRange(0, magicBytes.size)
        require(header.contentEquals(magicBytes)) {
          "Unrecognized backup file format."
        }

        var offset = magicBytes.size
        val salt = bytes.copyOfRange(offset, offset + SALT_LEN)
        offset += SALT_LEN
        val iv = bytes.copyOfRange(offset, offset + IV_LEN)
        offset += IV_LEN
        val ciphertext = bytes.copyOfRange(offset, bytes.size)

        val key = deriveAesKey(passphrase.toCharArray(), salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plaintext =
          try {
            cipher.doFinal(ciphertext)
          } catch (_: Throwable) {
            error("Incorrect passphrase or tampered backup file.")
          }

        val jsonStr = String(plaintext, Charsets.UTF_8)
        json.decodeFromString<BackupPayload>(jsonStr)
      }
    }

  fun BackupPreferences.toUserPreferences(current: UserPreferences): UserPreferences =
    current.copy(
      themeId = themeId,
      defaultAvatarStyle = com.example.domain.ModernAvatarStyle.fromId(defaultAvatarStyleId),
      fontSizeSp = fontSizeSp.coerceIn(12f, 22f),
      fontStyle = FontStyleOption.fromId(fontStyleId),
      fontWeight = FontWeightOption.fromId(fontWeightId),
      bubbleStyle = BubbleStyleOption.fromId(bubbleStyleId),
      bubbleCornerRadiusDp = bubbleCornerRadiusDp.coerceIn(8f, 26f),
      bubbleSpacingDp = bubbleSpacingDp.coerceIn(4f, 16f),
      wallpaperId = wallpaperId,
      wallpaperDimAlpha = wallpaperDimAlpha.coerceIn(0f, 0.7f),
      wallpaperFitMode = wallpaperFitMode.ifBlank { "CROP" },
      swipeToReplyEnabled = swipeToReplyEnabled,
      confirmReplyBeforeSending = confirmReplyBeforeSending,
      usePdReplyMetadata = false,
      includePlainTextReplyQuote = true,
      deliveryReportsEnabled = deliveryReportsEnabled,
      deliveryDisplayStyle = DeliveryDisplayStyle.fromId(deliveryDisplayStyleId),
      deliverySoundAlert = deliverySoundAlert,
      showDeliveryTimestamp = showDeliveryTimestamp,
      notificationsEnabled = notificationsEnabled,
      notificationSoundEnabled = notificationSoundEnabled,
      notificationShowPreview = notificationShowPreview,
      notificationVibrate = notificationVibrate,
      sentMessageSoundEnabled = sentMessageSoundEnabled,
      outgoingHapticEnabled = outgoingHapticEnabled,
      inChatIncomingSoundEnabled = inChatIncomingSoundEnabled,
      messageToneStyle = messageToneStyle,
      sentToneId = sentToneId,
      receivedToneId = receivedToneId,
      receivedToneCustomLabel = receivedToneCustomLabel,
      inChatReceivedToneId = inChatReceivedToneId,
      inChatReceivedToneCustomLabel = inChatReceivedToneCustomLabel,
      recentReactionEmojis = recentReactionEmojis,
      sendReactionsAsSms = sendReactionsAsSms,
      edgeLightingEnabled = edgeLightingEnabled,
      edgeLightingStyle = edgeLightingStyle,
      autoRetrieveMms = autoRetrieveMms,
      characterCounterMode = CharacterCounterMode.fromId(characterCounterModeId),
    )

  private fun deriveAesKey(chars: CharArray, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(chars, salt, PBKDF2_ITERS, 256)
    return try {
      val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
      val encoded = factory.generateSecret(spec).encoded
      SecretKeySpec(encoded, "AES")
    } finally {
      spec.clearPassword()
    }
  }

  fun encodePinHintForDebugOnly(): String = Base64.encodeToString(byteArrayOf(), Base64.NO_WRAP)
}
