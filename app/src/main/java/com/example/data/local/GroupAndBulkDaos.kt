package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GroupConversationDao {
  @Query("SELECT * FROM group_conversations ORDER BY isPinned DESC, lastMessageTimestamp DESC")
  fun observeAll(): Flow<List<GroupConversationEntity>>

  @Query("SELECT * FROM group_conversations ORDER BY isPinned DESC, lastMessageTimestamp DESC")
  suspend fun getAllOnce(): List<GroupConversationEntity>

  @Query("SELECT * FROM group_conversations WHERE groupId = :groupId LIMIT 1")
  fun observeById(groupId: String): Flow<GroupConversationEntity?>

  @Query("SELECT * FROM group_conversations WHERE groupId = :groupId LIMIT 1")
  suspend fun getById(groupId: String): GroupConversationEntity?

  @Query("SELECT * FROM group_conversations WHERE carrierThreadId = :threadId AND carrierThreadId > 0 LIMIT 1")
  suspend fun getByCarrierThreadId(threadId: Long): GroupConversationEntity?

  @Upsert
  suspend fun upsert(entity: GroupConversationEntity)

  @Query("UPDATE group_conversations SET unreadCount = 0 WHERE groupId = :groupId")
  suspend fun markRead(groupId: String)

  @Query(
    "UPDATE group_conversations SET lastMessagePreview = :preview, lastMessageTimestamp = :timestamp, updatedAt = :timestamp WHERE groupId = :groupId"
  )
  suspend fun updateLatestPreview(groupId: String, preview: String, timestamp: Long)

  @Query(
    "UPDATE group_conversations SET wallpaperId = :wallpaperId, customWallpaperPath = :customWallpaperPath, wallpaperDimAlpha = :dimAlpha, wallpaperFitMode = :fitMode, updatedAt = :updatedAt WHERE groupId = :groupId"
  )
  suspend fun updateWallpaper(
    groupId: String,
    wallpaperId: String?,
    customWallpaperPath: String?,
    dimAlpha: Float?,
    fitMode: String?,
    updatedAt: Long = System.currentTimeMillis(),
  )

  @Query("DELETE FROM group_conversations WHERE groupId = :groupId")
  suspend fun deleteById(groupId: String)
}

@Dao
interface GroupMemberDao {
  @Query("SELECT * FROM group_members ORDER BY addedAt ASC, id ASC")
  fun observeAll(): Flow<List<GroupMemberEntity>>

  @Query("SELECT * FROM group_members WHERE groupId = :groupId ORDER BY displayNameSnapshot ASC, id ASC")
  fun observeForGroup(groupId: String): Flow<List<GroupMemberEntity>>

  @Query("SELECT * FROM group_members WHERE groupId = :groupId ORDER BY displayNameSnapshot ASC, id ASC")
  suspend fun getForGroup(groupId: String): List<GroupMemberEntity>

  @Query("SELECT * FROM group_members")
  suspend fun getAllOnce(): List<GroupMemberEntity>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAll(members: List<GroupMemberEntity>): List<Long>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(members: List<GroupMemberEntity>)

  @Query("DELETE FROM group_members WHERE groupId = :groupId AND normalizedPhoneKey = :normalizedKey")
  suspend fun removeMember(groupId: String, normalizedKey: String)

  @Query("DELETE FROM group_members WHERE groupId = :groupId")
  suspend fun clearGroup(groupId: String)
}

@Dao
interface GroupMessageDao {
  @Query("SELECT * FROM group_messages WHERE groupId = :groupId ORDER BY timestamp ASC")
  fun observeForGroup(groupId: String): Flow<List<GroupMessageEntity>>

  @Query("SELECT * FROM group_messages ORDER BY timestamp DESC")
  fun observeAll(): Flow<List<GroupMessageEntity>>

  @Query("SELECT * FROM group_messages ORDER BY timestamp DESC")
  suspend fun getAllOnce(): List<GroupMessageEntity>

  @Query("SELECT * FROM group_messages WHERE messageId = :messageId LIMIT 1")
  suspend fun getById(messageId: String): GroupMessageEntity?

  @Upsert
  suspend fun upsert(entity: GroupMessageEntity)

  @Query("UPDATE group_messages SET overallStatus = :status, note = :note WHERE messageId = :messageId")
  suspend fun updateOverallStatus(messageId: String, status: String, note: String? = null)

  @Query("DELETE FROM group_messages WHERE messageId = :messageId")
  suspend fun deleteById(messageId: String)
}

@Dao
interface GroupMessageRecipientDao {
  @Query("SELECT * FROM group_message_recipients WHERE groupId = :groupId ORDER BY id ASC")
  fun observeForGroup(groupId: String): Flow<List<GroupMessageRecipientEntity>>

  @Query("SELECT * FROM group_message_recipients WHERE messageId = :messageId ORDER BY id ASC")
  fun observeForMessage(messageId: String): Flow<List<GroupMessageRecipientEntity>>

  @Query("SELECT * FROM group_message_recipients WHERE messageId = :messageId ORDER BY id ASC")
  suspend fun getForMessage(messageId: String): List<GroupMessageRecipientEntity>

  @Query("SELECT * FROM group_message_recipients WHERE trackingKey = :trackingKey LIMIT 1")
  suspend fun getByTrackingKey(trackingKey: String): GroupMessageRecipientEntity?

  @Query("SELECT * FROM group_message_recipients")
  suspend fun getAllOnce(): List<GroupMessageRecipientEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<GroupMessageRecipientEntity>)

  @Query(
    "UPDATE group_message_recipients SET status = :status, errorDetail = :errorDetail, deliveryTimestamp = :deliveryTimestamp WHERE trackingKey = :trackingKey"
  )
  suspend fun updateByTrackingKey(
    trackingKey: String,
    status: String,
    errorDetail: String? = null,
    deliveryTimestamp: Long? = null,
  )

  @Query(
    "UPDATE group_message_recipients SET status = :newStatus, trackingKey = :newTrackingKey, errorDetail = :errorDetail, retryCount = retryCount + 1 WHERE id = :id"
  )
  suspend fun prepareRetry(
    id: Long,
    newTrackingKey: String,
    newStatus: String,
    errorDetail: String? = null,
  )

  @Query(
    "UPDATE group_message_recipients SET status = 'CANCELLED', errorDetail = 'Cancelled before dispatch' WHERE messageId = :messageId AND status = 'QUEUED'"
  )
  suspend fun cancelQueuedForMessage(messageId: String): Int

  @Query(
    "UPDATE group_message_recipients SET status = 'UNCONFIRMED', errorDetail = 'Interrupted before completion; delivery unconfirmed' WHERE status IN ('QUEUED', 'SENDING')"
  )
  suspend fun reconcileInterruptedOnStartup(): Int
}

@Dao
interface MultipleTextOperationDao {
  @Query("SELECT * FROM multiple_text_operations ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<MultipleTextOperationEntity>>

  @Query("SELECT * FROM multiple_text_operations WHERE operationId = :operationId LIMIT 1")
  fun observeById(operationId: String): Flow<MultipleTextOperationEntity?>

  @Query("SELECT * FROM multiple_text_operations WHERE operationId = :operationId LIMIT 1")
  suspend fun getById(operationId: String): MultipleTextOperationEntity?

  @Query("SELECT * FROM multiple_text_operations ORDER BY createdAt DESC")
  suspend fun getAllOnce(): List<MultipleTextOperationEntity>

  @Upsert
  suspend fun upsert(entity: MultipleTextOperationEntity)

  @Query("UPDATE multiple_text_operations SET isCancelled = 1, isCompleted = 1 WHERE operationId = :operationId")
  suspend fun markCancelled(operationId: String)

  @Query("UPDATE multiple_text_operations SET isCancelled = 0, isCompleted = 0 WHERE operationId = :operationId")
  suspend fun reopenForRetry(operationId: String)

  @Query("UPDATE multiple_text_operations SET isCompleted = :completed WHERE operationId = :operationId")
  suspend fun markCompleted(operationId: String, completed: Boolean)

  @Query("DELETE FROM multiple_text_operations WHERE operationId = :operationId")
  suspend fun deleteById(operationId: String)
}

@Dao
interface MultipleTextRecipientDao {
  @Query("SELECT * FROM multiple_text_recipients WHERE operationId = :operationId ORDER BY id ASC")
  fun observeForOperation(operationId: String): Flow<List<MultipleTextRecipientEntity>>

  @Query("SELECT * FROM multiple_text_recipients WHERE operationId = :operationId ORDER BY id ASC")
  suspend fun getForOperation(operationId: String): List<MultipleTextRecipientEntity>

  @Query("SELECT * FROM multiple_text_recipients WHERE trackingKey = :trackingKey LIMIT 1")
  suspend fun getByTrackingKey(trackingKey: String): MultipleTextRecipientEntity?

  @Query("SELECT * FROM multiple_text_recipients")
  suspend fun getAllOnce(): List<MultipleTextRecipientEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<MultipleTextRecipientEntity>)

  @Query(
    "UPDATE multiple_text_recipients SET status = :status, errorDetail = :errorDetail, deliveryTimestamp = :deliveryTimestamp WHERE trackingKey = :trackingKey"
  )
  suspend fun updateByTrackingKey(
    trackingKey: String,
    status: String,
    errorDetail: String? = null,
    deliveryTimestamp: Long? = null,
  )

  @Query(
    "UPDATE multiple_text_recipients SET status = :newStatus, trackingKey = :newTrackingKey, errorDetail = :errorDetail, retryCount = retryCount + 1 WHERE id = :id"
  )
  suspend fun prepareRetry(
    id: Long,
    newTrackingKey: String,
    newStatus: String,
    errorDetail: String? = null,
  )

  @Query(
    "UPDATE multiple_text_recipients SET status = 'CANCELLED', errorDetail = 'Cancelled before dispatch' WHERE operationId = :operationId AND status = 'QUEUED'"
  )
  suspend fun cancelQueuedForOperation(operationId: String): Int

  @Query(
    "UPDATE multiple_text_recipients SET status = 'UNCONFIRMED', errorDetail = 'Interrupted before completion; delivery unconfirmed' WHERE status IN ('QUEUED', 'SENDING')"
  )
  suspend fun reconcileInterruptedOnStartup(): Int
}
