package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "thread_preferences")
data class ThreadPreferenceEntity(
  @PrimaryKey val addressKey: String,
  val threadId: Long,
  val isPinned: Boolean = false,
  val isMuted: Boolean = false,
  val isArchived: Boolean = false,
  val customNotificationSoundUri: String? = null,
  val customNotificationSoundLabel: String? = null,
  val customInChatSoundUri: String? = null,
  val customInChatSoundLabel: String? = null,
  val wallpaperId: String? = null,
  val customWallpaperPath: String? = null,
  val wallpaperDimAlpha: Float? = null,
  val wallpaperFitMode: String? = null,
  val isPdReactionCompatible: Boolean = false,
)

@Entity(tableName = "message_reply_meta")
data class MessageReplyMetaEntity(
  @PrimaryKey val messageKey: String,
  val threadId: Long,
  val replyToMessageId: Long,
  val replyToSender: String,
  val replyToSnippet: String,
  val isPdProtocolReply: Boolean,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "local_message_status")
data class LocalMessageStatusEntity(
  @PrimaryKey val trackingKey: String,
  val smsProviderId: Long = -1L,
  val threadId: Long = -1L,
  val address: String,
  val displayBody: String,
  val wireBody: String,
  val timestamp: Long,
  val isOutgoing: Boolean = true,
  val status: String, // PENDING, SENDING, SENT, DELIVERED, FAILED, DELIVERY_UNAVAILABLE
  val subscriptionId: Int = -1,
  val errorDetail: String? = null,
  val deliveryTimestamp: Long? = null,
  val attachmentUri: String? = null,
  val attachmentMimeType: String? = null,
  val isMms: Boolean = false,
  val totalParts: Int = 1,
  val sentPartsMask: Long = 0L,
  val deliveredPartsMask: Long = 0L,
  val isEmulatorSimulated: Boolean = false,
  val simSlotIndex: Int = -1,
  val simDisplayLabel: String = "",
)

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
  @PrimaryKey val normalizedKey: String,
  val displayNumber: String,
  val label: String = "",
  val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "filtered_messages")
data class FilteredMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val senderAddress: String,
  val normalizedKey: String,
  val body: String,
  val timestamp: Long,
  val reason: String,
)

@Entity(tableName = "scheduled_sms")
data class ScheduledSmsEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val recipientNumber: String,
  val recipientName: String,
  val body: String,
  val scheduledAtMillis: Long,
  val subscriptionId: Int = -1,
  val status: String = "SCHEDULED", // SCHEDULED, SENT, FAILED, CANCELLED
  val errorMessage: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "contact_avatars")
data class ContactAvatarEntity(
  @PrimaryKey val identityKey: String,
  val normalizedPhoneKey: String,
  val contactLookupKey: String = "",
  val contactId: Long = -1L,
  val avatarType: String, // GALLERY, BUILTIN, AUTO_INITIAL
  val builtinAvatarId: String? = null,
  val customImagePath: String? = null,
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "message_reactions",
  indices = [
    androidx.room.Index(value = ["addressKey", "messageTrackingKey"]),
    androidx.room.Index(value = ["eventId"], unique = true),
  ],
)
data class MessageReactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val eventId: String,
  val messageTrackingKey: String,
  val messageProviderId: Long = -1L,
  val threadId: Long = -1L,
  val addressKey: String,
  val reactorKey: String,
  val reactorName: String,
  val emoji: String,
  val isFromMe: Boolean,
  val targetPreview: String = "",
  val timestamp: Long,
  val sourceProtocol: String = "LOCAL", // LOCAL, PD_REACT_V1, SMS_FALLBACK
  val deliveryState: String = "LOCAL", // LOCAL, SENT_PD, SENT_FALLBACK, RECEIVED_PD, RECEIVED_FALLBACK
)

@Entity(
  tableName = "official_announcements",
  indices = [
    androidx.room.Index(value = ["publishedAt"]),
    androidx.room.Index(value = ["isRead"]),
  ],
)
data class OfficialAnnouncementEntity(
  @PrimaryKey val id: String,
  val title: String,
  val body: String,
  val category: String = "ANNOUNCEMENT",
  val priority: String = "NORMAL",
  val audience: String = "ALL",
  val attachmentUrl: String = "",
  val actionUrl: String = "",
  val actionLabel: String = "",
  val publishedAt: Long,
  val updatedAt: Long,
  val editedAt: Long? = null,
  val status: String = "PUBLISHED",
  val isRead: Boolean = false,
  val isPinned: Boolean = false,
  val senderLabel: String = "PD MESSAGES OFFICIAL",
)

@Entity(tableName = "official_announcement_tombstones")
data class OfficialAnnouncementTombstoneEntity(
  @PrimaryKey val announcementId: String,
  val deletedAt: Long = System.currentTimeMillis(),
)
