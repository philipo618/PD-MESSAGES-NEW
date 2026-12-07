package com.example.domain

enum class ConversationCategory(val id: String, val label: String) {
  ALL("all", "All"),
  UNREAD("unread", "Unread"),
  CONTACTS("contacts", "Contacts"),
  GROUPS("groups", "Groups"),
  TRANSACTIONS("transactions", "Alerts & OTP"),
}

enum class MessageStatus {
  RECEIVED,
  QUEUED,
  SENDING,
  SENT,
  PENDING,
  DELIVERED,
  FAILED,
  UNCONFIRMED,
  ;

  fun userFriendlyLabel(isEmulatorSimulated: Boolean = false): String =
    when (this) {
      RECEIVED -> "Received"
      QUEUED -> "Queued"
      SENDING -> "Sending"
      PENDING -> "Pending"
      SENT -> "Sent"
      DELIVERED -> if (isEmulatorSimulated) "Delivered (Emulator)" else "Delivered"
      FAILED -> "Failed"
      UNCONFIRMED -> "Sent"
    }

  companion object {
    fun fromStorage(raw: String?): MessageStatus {
      return when (raw?.trim()?.uppercase()) {
        null, "" -> SENT
        "DELIVERY_UNAVAILABLE" -> UNCONFIRMED
        else -> entries.firstOrNull { it.name == raw.trim().uppercase() } ?: SENT
      }
    }
  }
}

enum class GroupDeliveryMode(val id: String, val label: String) {
  GROUP_MMS("GROUP_MMS", "Group MMS"),
  GROUP_SMS("GROUP_SMS", "Group SMS (Individual)"),
  ;

  companion object {
    fun fromStorage(raw: String?): GroupDeliveryMode {
      return entries.firstOrNull {
        it.name.equals(raw?.trim(), ignoreCase = true) ||
          it.id.equals(raw?.trim(), ignoreCase = true)
      } ?: GROUP_SMS
    }
  }
}

data class ResolvedWallpaper(
  val wallpaperId: String,
  val customWallpaperPath: String,
  val dimAlpha: Float,
  val fitMode: String = "CROP",
  val isIndividualOverride: Boolean,
)

enum class BubbleStyleOption(val id: String, val label: String) {
  ROUNDED("rounded", "Rounded"),
  CLASSIC("classic", "Classic"),
  PILL("pill", "Pill"),
  MINIMAL("minimal", "Minimal"),
  ;

  companion object {
    fun fromId(id: String): BubbleStyleOption = entries.firstOrNull { it.id == id } ?: ROUNDED
  }
}

enum class DeliveryDisplayStyle(val id: String, val label: String) {
  TICKS("ticks", "Checkmarks (✓ / ✓✓)"),
  TEXT("text", "Status Labels (Sent / Delivered)"),
  BOTH("both", "Checkmarks + Labels"),
  ;

  companion object {
    fun fromId(id: String): DeliveryDisplayStyle = entries.firstOrNull { it.id == id } ?: BOTH
  }
}

enum class CharacterCounterMode(val id: String, val label: String) {
  AUTO("auto", "Show on multi-part SMS"),
  ALWAYS("always", "Always show"),
  ;

  companion object {
    fun fromId(id: String): CharacterCounterMode = entries.firstOrNull { it.id == id } ?: AUTO
  }
}

data class ReplyTarget(
  val messageId: Long,
  val senderLabel: String,
  val originalBody: String,
)

data class MessageReactionItem(
  val emoji: String,
  val count: Int,
  val reactedByMe: Boolean,
  val reactorNames: List<String> = emptyList(),
)

data class ChatMessage(
  val id: Long,
  val trackingKey: String,
  val threadId: Long,
  val address: String,
  val body: String,
  val timestamp: Long,
  val isOutgoing: Boolean,
  val isRead: Boolean,
  val status: MessageStatus,
  val subscriptionId: Int = -1,
  val simSlotIndex: Int = -1,
  val simDisplayLabel: String = "",
  val isEmulatorSimulated: Boolean = false,
  val errorDetail: String? = null,
  val deliveryTimestamp: Long? = null,
  val replyToMessageId: Long? = null,
  val replyToSender: String? = null,
  val replyToSnippet: String? = null,
  val isPdProtocolReply: Boolean = false,
  val attachmentUri: String? = null,
  val attachmentMimeType: String? = null,
  val reactions: List<MessageReactionItem> = emptyList(),
)

data class ConversationSummary(
  val threadId: Long,
  val address: String,
  val contactName: String?,
  val contactPhotoUri: String?,
  val lastMessageBody: String,
  val lastMessageTimestamp: Long,
  val unreadCount: Int,
  val isPinned: Boolean = false,
  val isMuted: Boolean = false,
  val isGroup: Boolean = false,
  val category: ConversationCategory = ConversationCategory.CONTACTS,
  val lastMessageStatus: MessageStatus = MessageStatus.RECEIVED,
  val lastMessageIsOutgoing: Boolean = false,
  val isSavedContact: Boolean = false,
  val contactId: Long = -1L,
  val contactLookupKey: String = "",
  val groupId: String? = null,
  val groupMemberCount: Int = 0,
  val groupDeliveryMode: GroupDeliveryMode? = null,
  val groupAvatarPath: String? = null,
  val memberSearchIndex: String = "",
) {
  val displayName: String
    get() = contactName?.takeIf { it.isNotBlank() } ?: address
}

data class ContactInfo(
  val id: Long,
  val name: String,
  val phoneNumber: String,
  val normalizedNumber: String,
  val photoUri: String?,
  val label: String?,
  val contactId: Long = id,
  val lookupKey: String = "",
  val hasUsableName: Boolean = true,
)

data class SimCardInfo(
  val subscriptionId: Int,
  val slotIndex: Int,
  val displayName: String,
  val carrierName: String,
  val phoneNumber: String,
  val mccMnc: String = "",
  val countryIso: String = "",
  val isEmbedded: Boolean = false,
  val isDefaultSms: Boolean = false,
  val isSimulatedEmulator: Boolean = false,
) {
  val shortLabel: String
    get() {
      val slotNum = slotIndex + 1
      val carrier = carrierName.ifBlank { displayName }.ifBlank { "SIM $slotNum" }
      return "SIM $slotNum ($carrier)"
    }
}

data class SmsSegmentInfo(
  val charCount: Int,
  val segmentCount: Int,
  val remainingInSegment: Int,
  val isUnicode: Boolean,
)
