package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ThreadPreferenceDao {
  @Query("SELECT * FROM thread_preferences")
  fun observeAll(): Flow<List<ThreadPreferenceEntity>>

  @Query("SELECT * FROM thread_preferences WHERE addressKey = :addressKey LIMIT 1")
  fun observeByKey(addressKey: String): Flow<ThreadPreferenceEntity?>

  @Query("SELECT * FROM thread_preferences WHERE addressKey = :addressKey LIMIT 1")
  suspend fun getByKey(addressKey: String): ThreadPreferenceEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ThreadPreferenceEntity)

  @Query(
    "UPDATE thread_preferences SET wallpaperId = NULL, customWallpaperPath = NULL, wallpaperDimAlpha = NULL, wallpaperFitMode = NULL WHERE addressKey = :addressKey"
  )
  suspend fun clearWallpaperForKey(addressKey: String)

  @Query(
    "UPDATE thread_preferences SET wallpaperId = NULL, customWallpaperPath = NULL, wallpaperDimAlpha = NULL, wallpaperFitMode = NULL"
  )
  suspend fun clearAllIndividualWallpapers()

  @Query("SELECT customWallpaperPath FROM thread_preferences WHERE customWallpaperPath IS NOT NULL")
  suspend fun getAllCustomWallpaperPaths(): List<String>

  @Transaction
  suspend fun setPdReactionCompatible(
    addressKey: String,
    threadId: Long,
    compatible: Boolean = true,
  ) {
    val existing = getByKey(addressKey)
    if (existing != null) {
      if (existing.isPdReactionCompatible != compatible) {
        upsert(existing.copy(isPdReactionCompatible = compatible))
      }
    } else {
      upsert(
        ThreadPreferenceEntity(
          addressKey = addressKey,
          threadId = threadId,
          isPdReactionCompatible = compatible,
        )
      )
    }
  }

  @Transaction
  suspend fun setCustomNotificationSound(
    addressKey: String,
    threadId: Long,
    soundUri: String?,
    soundLabel: String?,
  ) {
    val existing = getByKey(addressKey)
    if (existing != null) {
      upsert(
        existing.copy(
          customNotificationSoundUri = soundUri?.takeIf { it.isNotBlank() },
          customNotificationSoundLabel = soundLabel?.takeIf { it.isNotBlank() },
        )
      )
    } else if (!soundUri.isNullOrBlank()) {
      upsert(
        ThreadPreferenceEntity(
          addressKey = addressKey,
          threadId = threadId,
          customNotificationSoundUri = soundUri,
          customNotificationSoundLabel = soundLabel?.takeIf { it.isNotBlank() },
        )
      )
    }
  }

  @Transaction
  suspend fun setCustomInChatSound(
    addressKey: String,
    threadId: Long,
    soundUri: String?,
    soundLabel: String?,
  ) {
    val existing = getByKey(addressKey)
    if (existing != null) {
      upsert(
        existing.copy(
          customInChatSoundUri = soundUri?.takeIf { it.isNotBlank() },
          customInChatSoundLabel = soundLabel?.takeIf { it.isNotBlank() },
        )
      )
    } else if (!soundUri.isNullOrBlank()) {
      upsert(
        ThreadPreferenceEntity(
          addressKey = addressKey,
          threadId = threadId,
          customInChatSoundUri = soundUri,
          customInChatSoundLabel = soundLabel?.takeIf { it.isNotBlank() },
        )
      )
    }
  }
}

@Dao
interface MessageReplyMetaDao {
  @Query("SELECT * FROM message_reply_meta")
  fun observeAll(): Flow<List<MessageReplyMetaEntity>>

  @Query("SELECT * FROM message_reply_meta WHERE threadId = :threadId")
  fun observeForThread(threadId: Long): Flow<List<MessageReplyMetaEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: MessageReplyMetaEntity)

  @Query("DELETE FROM message_reply_meta WHERE messageKey = :messageKey")
  suspend fun deleteByKey(messageKey: String)
}

@Dao
interface LocalMessageStatusDao {
  @Query("SELECT * FROM local_message_status ORDER BY timestamp ASC")
  fun observeAll(): Flow<List<LocalMessageStatusEntity>>

  @Query("SELECT * FROM local_message_status ORDER BY timestamp ASC")
  suspend fun observeAllOnce(): List<LocalMessageStatusEntity>

  @Query("SELECT * FROM local_message_status WHERE trackingKey = :trackingKey LIMIT 1")
  suspend fun getByTrackingKey(trackingKey: String): LocalMessageStatusEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: LocalMessageStatusEntity)

  @Query(
    "UPDATE local_message_status SET status = :status, errorDetail = :errorDetail, deliveryTimestamp = :deliveryTimestamp WHERE trackingKey = :trackingKey"
  )
  suspend fun updateStatus(
    trackingKey: String,
    status: String,
    errorDetail: String? = null,
    deliveryTimestamp: Long? = null,
  )

  @Query(
    "UPDATE local_message_status SET status = :status, errorDetail = :errorDetail, deliveryTimestamp = :deliveryTimestamp, sentPartsMask = :sentPartsMask, deliveredPartsMask = :deliveredPartsMask WHERE trackingKey = :trackingKey"
  )
  suspend fun updatePartProgress(
    trackingKey: String,
    status: String,
    errorDetail: String? = null,
    deliveryTimestamp: Long? = null,
    sentPartsMask: Long,
    deliveredPartsMask: Long,
  )

  @Query("UPDATE local_message_status SET smsProviderId = :smsProviderId, threadId = :threadId WHERE trackingKey = :trackingKey")
  suspend fun linkProviderId(trackingKey: String, smsProviderId: Long, threadId: Long)

  @Query("DELETE FROM local_message_status WHERE trackingKey = :trackingKey")
  suspend fun deleteByKey(trackingKey: String)

  @Query("DELETE FROM local_message_status WHERE address = :address OR threadId = :threadId")
  suspend fun deleteForConversation(address: String, threadId: Long)
}

@Dao
interface BlockedNumberDao {
  @Query("SELECT * FROM blocked_numbers ORDER BY addedAt DESC")
  fun observeAll(): Flow<List<BlockedNumberEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM blocked_numbers WHERE normalizedKey = :normalizedKey)")
  suspend fun isBlocked(normalizedKey: String): Boolean

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: BlockedNumberEntity)

  @Query("DELETE FROM blocked_numbers WHERE normalizedKey = :normalizedKey")
  suspend fun deleteByKey(normalizedKey: String)
}

@Dao
interface FilteredMessageDao {
  @Query("SELECT * FROM filtered_messages ORDER BY timestamp DESC")
  fun observeAll(): Flow<List<FilteredMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: FilteredMessageEntity)

  @Query("DELETE FROM filtered_messages WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM filtered_messages")
  suspend fun clearAll()
}

@Dao
interface ScheduledSmsDao {
  @Query("SELECT * FROM scheduled_sms ORDER BY scheduledAtMillis ASC")
  fun observeAll(): Flow<List<ScheduledSmsEntity>>

  @Query("SELECT * FROM scheduled_sms WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): ScheduledSmsEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: ScheduledSmsEntity): Long

  @Query("UPDATE scheduled_sms SET status = :status, errorMessage = :errorMessage WHERE id = :id")
  suspend fun updateStatus(id: Long, status: String, errorMessage: String? = null)

  @Query("DELETE FROM scheduled_sms WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface ContactAvatarDao {
  @Query("SELECT * FROM contact_avatars ORDER BY updatedAt DESC")
  fun observeAll(): Flow<List<ContactAvatarEntity>>

  @Query("SELECT * FROM contact_avatars WHERE identityKey = :identityKey LIMIT 1")
  suspend fun getByIdentityKey(identityKey: String): ContactAvatarEntity?

  @Query("SELECT * FROM contact_avatars WHERE normalizedPhoneKey = :phoneKey LIMIT 1")
  suspend fun getByPhoneKey(phoneKey: String): ContactAvatarEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: ContactAvatarEntity)

  @Query("DELETE FROM contact_avatars WHERE identityKey = :identityKey")
  suspend fun deleteByIdentityKey(identityKey: String)

  @Query("DELETE FROM contact_avatars WHERE normalizedPhoneKey = :phoneKey")
  suspend fun deleteByPhoneKey(phoneKey: String)
}

@Dao
interface MessageReactionDao {
  @Query("SELECT * FROM message_reactions ORDER BY timestamp ASC")
  fun observeAll(): Flow<List<MessageReactionEntity>>

  @Query("SELECT * FROM message_reactions WHERE addressKey = :addressKey ORDER BY timestamp ASC")
  fun observeForAddressKey(addressKey: String): Flow<List<MessageReactionEntity>>

  @Query("SELECT * FROM message_reactions WHERE eventId = :eventId LIMIT 1")
  suspend fun getByEventId(eventId: String): MessageReactionEntity?

  @Query(
    "SELECT * FROM message_reactions WHERE messageTrackingKey = :messageTrackingKey AND reactorKey = :reactorKey LIMIT 1"
  )
  suspend fun getForMessageAndReactor(
    messageTrackingKey: String,
    reactorKey: String,
  ): MessageReactionEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(entity: MessageReactionEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: MessageReactionEntity)

  @Query(
    "DELETE FROM message_reactions WHERE messageTrackingKey = :messageTrackingKey AND reactorKey = :reactorKey"
  )
  suspend fun deleteForMessageAndReactor(messageTrackingKey: String, reactorKey: String)

  @Query(
    "DELETE FROM message_reactions WHERE messageTrackingKey = :messageTrackingKey OR (:providerId > 0 AND messageProviderId = :providerId)"
  )
  suspend fun deleteForMessage(messageTrackingKey: String, providerId: Long)

  @Query("DELETE FROM message_reactions WHERE addressKey = :addressKey")
  suspend fun deleteAllForAddress(addressKey: String)

  @Transaction
  suspend fun applyReactionEvent(entity: MessageReactionEntity): Boolean {
    if (getByEventId(entity.eventId) != null) return false
    val existing = getForMessageAndReactor(entity.messageTrackingKey, entity.reactorKey)
    if (existing == null) {
      return insertIgnore(entity) > 0L
    }
    if (entity.timestamp < existing.timestamp) {
      return false
    }
    upsert(entity.copy(id = existing.id))
    return true
  }

  @Transaction
  suspend fun applyRemoveReaction(
    messageTrackingKey: String,
    reactorKey: String,
    timestamp: Long,
  ): Boolean {
    val existing = getForMessageAndReactor(messageTrackingKey, reactorKey) ?: return false
    if (timestamp < existing.timestamp) return false
    deleteForMessageAndReactor(messageTrackingKey, reactorKey)
    return true
  }
}

@Dao
interface OfficialAnnouncementDao {
  @Query(
    """
    SELECT * FROM official_announcements
    WHERE id NOT IN (SELECT announcementId FROM official_announcement_tombstones)
    ORDER BY isPinned DESC, publishedAt DESC
    """
  )
  fun observeVisible(): Flow<List<OfficialAnnouncementEntity>>

  @Query(
    """
    SELECT COUNT(*) FROM official_announcements
    WHERE isRead = 0
      AND id NOT IN (SELECT announcementId FROM official_announcement_tombstones)
    """
  )
  fun observeUnreadCount(): Flow<Int>

  @Query("SELECT * FROM official_announcements WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): OfficialAnnouncementEntity?

  @Query("SELECT announcementId FROM official_announcement_tombstones")
  suspend fun getTombstonedIds(): List<String>

  @Query("SELECT id FROM official_announcements")
  suspend fun getAllAnnouncementIds(): List<String>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<OfficialAnnouncementEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTombstone(tombstone: OfficialAnnouncementTombstoneEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertTombstones(tombstones: List<OfficialAnnouncementTombstoneEntity>)

  @Query("UPDATE official_announcements SET isRead = 1 WHERE id = :id")
  suspend fun markRead(id: String)

  @Query("UPDATE official_announcements SET isRead = 1")
  suspend fun markAllRead()

  @Query("DELETE FROM official_announcements WHERE id = :id")
  suspend fun deleteRowById(id: String)

  @Query("DELETE FROM official_announcements")
  suspend fun deleteAllRows()

  @Transaction
  suspend fun upsertSyncedBatch(items: List<OfficialAnnouncementEntity>): List<OfficialAnnouncementEntity> {
    if (items.isEmpty()) return emptyList()
    val deletedSet = getTombstonedIds().toHashSet()
    val existingMap =
      items.mapNotNull { candidate -> getById(candidate.id)?.let { candidate.id to it } }.toMap()
    val allowed =
      items
        .filterNot { it.id in deletedSet }
        .map { incoming ->
          val existing = existingMap[incoming.id]
          if (existing != null) incoming.copy(isRead = existing.isRead) else incoming
        }
    if (allowed.isNotEmpty()) {
      upsertAll(allowed)
    }
    return allowed.filter { it.id !in existingMap }
  }

  @Transaction
  suspend fun deleteLocallyWithTombstone(id: String) {
    upsertTombstone(OfficialAnnouncementTombstoneEntity(announcementId = id))
    deleteRowById(id)
  }

  @Transaction
  suspend fun clearAllLocallyWithTombstones() {
    val ids = getAllAnnouncementIds()
    if (ids.isNotEmpty()) {
      val now = System.currentTimeMillis()
      upsertTombstones(ids.map { OfficialAnnouncementTombstoneEntity(announcementId = it, deletedAt = now) })
    }
    deleteAllRows()
  }
}
