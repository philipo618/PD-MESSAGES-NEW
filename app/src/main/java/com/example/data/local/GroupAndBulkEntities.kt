package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "group_conversations")
data class GroupConversationEntity(
  @PrimaryKey val groupId: String,
  val name: String,
  val avatarPath: String? = null,
  val deliveryMode: String = "GROUP_SMS", // GROUP_MMS or GROUP_SMS
  val preferredSubId: Int = -1,
  val isPinned: Boolean = false,
  val isMuted: Boolean = false,
  val wallpaperId: String? = null,
  val customWallpaperPath: String? = null,
  val wallpaperDimAlpha: Float? = null,
  val wallpaperFitMode: String? = null,
  val carrierThreadId: Long = -1L,
  val lastMessagePreview: String = "",
  val lastMessageTimestamp: Long = 0L,
  val unreadCount: Int = 0,
  val createdAt: Long = 0L,
  val updatedAt: Long = 0L,
)

@Entity(
  tableName = "group_members",
  foreignKeys =
    [
      ForeignKey(
        entity = GroupConversationEntity::class,
        parentColumns = ["groupId"],
        childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["groupId", "normalizedPhoneKey"], unique = true),
      Index(value = ["normalizedPhoneKey"]),
    ],
)
data class GroupMemberEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val groupId: String,
  val normalizedPhoneKey: String,
  val phoneNumber: String,
  val displayNameSnapshot: String,
  val contactId: Long = -1L,
  val contactLookupKey: String = "",
  val addedAt: Long = 0L,
)

@Entity(
  tableName = "group_messages",
  foreignKeys =
    [
      ForeignKey(
        entity = GroupConversationEntity::class,
        parentColumns = ["groupId"],
        childColumns = ["groupId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["groupId", "timestamp"])],
)
data class GroupMessageEntity(
  @PrimaryKey val messageId: String,
  val groupId: String,
  val body: String,
  val deliveryMode: String,
  val isOutgoing: Boolean = true,
  val senderAddress: String = "",
  val senderName: String = "",
  val timestamp: Long,
  val subscriptionId: Int = -1,
  val simDisplayLabel: String = "",
  val attachmentUri: String? = null,
  val attachmentMimeType: String? = null,
  val totalRecipients: Int = 0,
  val overallStatus: String = "SENT",
  val note: String? = null,
)

@Entity(
  tableName = "group_message_recipients",
  foreignKeys =
    [
      ForeignKey(
        entity = GroupMessageEntity::class,
        parentColumns = ["messageId"],
        childColumns = ["messageId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["messageId", "normalizedPhoneKey"], unique = true),
      Index(value = ["trackingKey"]),
      Index(value = ["groupId"]),
    ],
)
data class GroupMessageRecipientEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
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

@Entity(tableName = "multiple_text_operations")
data class MultipleTextOperationEntity(
  @PrimaryKey val operationId: String,
  val body: String,
  val subscriptionId: Int = -1,
  val simDisplayLabel: String = "",
  val requestDeliveryReport: Boolean = true,
  val createdAt: Long = 0L,
  val totalRecipients: Int = 0,
  val isCancelled: Boolean = false,
  val isCompleted: Boolean = false,
)

@Entity(
  tableName = "multiple_text_recipients",
  foreignKeys =
    [
      ForeignKey(
        entity = MultipleTextOperationEntity::class,
        parentColumns = ["operationId"],
        childColumns = ["operationId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["operationId", "normalizedPhoneKey"], unique = true),
      Index(value = ["trackingKey"]),
    ],
)
data class MultipleTextRecipientEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
