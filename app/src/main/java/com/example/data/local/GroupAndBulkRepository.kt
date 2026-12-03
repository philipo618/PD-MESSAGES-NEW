package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import com.example.domain.Categorizer
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageStatus
import com.example.domain.ResolvedWallpaper
import com.example.telephony.CarrierMmsCapability
import com.example.telephony.GroupAndBulkStatusSync
import com.example.telephony.MmsHelper
import com.example.telephony.SimManager
import com.example.telephony.SimResolutionResult
import com.example.telephony.SmsEngine
import com.example.telephony.SmsSendResult
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class GroupActionResult {
  data class Success(val groupId: String, val message: String) : GroupActionResult()
  data class Error(val message: String) : GroupActionResult()
}

sealed class GroupSendResult {
  data class Started(val messageId: String, val totalRecipients: Int) : GroupSendResult()
  data class CarrierMmsBlocked(val reason: String, val capability: CarrierMmsCapability) : GroupSendResult()
  data class Error(val reason: String) : GroupSendResult()
}

sealed class MultipleTextStartResult {
  data class Started(
    val operationId: String,
    val acceptedCount: Int,
    val duplicatesSkipped: Int,
    val excludedSelfCount: Int,
  ) : MultipleTextStartResult()

  data class Rejected(val reason: String) : MultipleTextStartResult()
}

class GroupAndBulkRepository(
  private val context: Context,
  private val db: PdDatabase,
  private val simManager: SimManager,
  private val smsEngine: SmsEngine,
  private val wallpaperRepository: WallpaperRepository,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
  private val groupDao = db.groupConversationDao()
  private val memberDao = db.groupMemberDao()
  private val groupMsgDao = db.groupMessageDao()
  private val groupRecipDao = db.groupMessageRecipientDao()
  private val multiOpDao = db.multipleTextOperationDao()
  private val multiRecipDao = db.multipleTextRecipientDao()

  private val cancelledMessageIds = ConcurrentHashMap.newKeySet<String>()
  private val cancelledOperationIds = ConcurrentHashMap.newKeySet<String>()
  private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
  private val activeJobs = ConcurrentHashMap<String, Job>()

  var defaultInterMessageDelayMs: Long = 120L

  fun observeGroups(): Flow<List<GroupConversationEntity>> = groupDao.observeAll()

  fun observeGroup(groupId: String): Flow<GroupConversationEntity?> = groupDao.observeById(groupId)

  fun observeGroupMembers(groupId: String): Flow<List<GroupMemberEntity>> =
    memberDao.observeForGroup(groupId)

  fun observeGroupMessages(groupId: String): Flow<List<GroupMessageEntity>> =
    groupMsgDao.observeForGroup(groupId)

  fun observeGroupMessageRecipients(groupId: String): Flow<List<GroupMessageRecipientEntity>> =
    groupRecipDao.observeForGroup(groupId)

  fun observeMultipleTextOperations(): Flow<List<MultipleTextOperationEntity>> =
    multiOpDao.observeAll()

  fun observeMultipleTextOperation(operationId: String): Flow<MultipleTextOperationEntity?> =
    multiOpDao.observeById(operationId)

  fun observeMultipleTextRecipients(operationId: String): Flow<List<MultipleTextRecipientEntity>> =
    multiRecipDao.observeForOperation(operationId)

  fun ownPhoneNumbers(): Set<String> {
    return simManager.activeSims.value
      .mapNotNull { it.phoneNumber.takeIf { num -> num.isNotBlank() } }
      .toSet()
  }

  fun inspectCarrierMmsCapability(subscriptionId: Int): CarrierMmsCapability =
    MmsHelper.inspectCarrierCapability(context, subscriptionId)

  fun resolveGroupWallpaper(
    globalPrefs: UserPreferences,
    group: GroupConversationEntity?,
  ): ResolvedWallpaper {
    return if (group != null && !group.wallpaperId.isNullOrBlank()) {
      ResolvedWallpaper(
        wallpaperId = group.wallpaperId,
        customWallpaperPath = group.customWallpaperPath.orEmpty(),
        dimAlpha = (group.wallpaperDimAlpha ?: globalPrefs.wallpaperDimAlpha).coerceIn(0f, 0.7f),
        fitMode = group.wallpaperFitMode ?: globalPrefs.wallpaperFitMode,
        isIndividualOverride = true,
      )
    } else {
      ResolvedWallpaper(
        wallpaperId = globalPrefs.wallpaperId,
        customWallpaperPath = globalPrefs.customWallpaperPath,
        dimAlpha = globalPrefs.wallpaperDimAlpha.coerceIn(0f, 0.7f),
        fitMode = globalPrefs.wallpaperFitMode,
        isIndividualOverride = false,
      )
    }
  }

  suspend fun reconcileInterruptedQueuesOnStartup() =
    withContext(ioDispatcher) {
      groupRecipDao.reconcileInterruptedOnStartup()
      multiRecipDao.reconcileInterruptedOnStartup()
      val allGroupMsgs = groupMsgDao.getAllOnce()
      for (msg in allGroupMsgs) {
        if (msg.overallStatus == MessageStatus.QUEUED.name ||
          msg.overallStatus == MessageStatus.SENDING.name
        ) {
          GroupAndBulkStatusSync.recomputeGroupMessageStatus(db, msg.messageId)
        }
      }
      val ops = multiOpDao.getAllOnce()
      for (op in ops) {
        if (!op.isCompleted) {
          multiOpDao.markCompleted(op.operationId, true)
        }
      }
    }

  suspend fun createGroup(
    name: String,
    members: List<Categorizer.RecipientCandidate>,
    deliveryMode: GroupDeliveryMode,
    preferredSubId: Int = -1,
    avatarSourceUri: Uri? = null,
    avatarScale: Float = 1f,
    avatarOffsetX: Float = 0f,
    avatarOffsetY: Float = 0f,
  ): GroupActionResult =
    withContext(ioDispatcher) {
      val cleanName = name.trim()
      if (cleanName.isBlank()) {
        return@withContext GroupActionResult.Error("Please enter a custom Group Name.")
      }
      val validation =
        Categorizer.validateAndDeduplicateRecipients(
          candidates = members,
          ownPhoneNumbers = ownPhoneNumbers(),
          maxRecipients = Categorizer.MAX_BULK_RECIPIENTS,
        )
      if (validation.accepted.isEmpty()) {
        return@withContext GroupActionResult.Error(
          validation.errorMessage ?: "Select at least 1 valid member (excluding your own number)."
        )
      }
      if (validation.exceedsLimit) {
        return@withContext GroupActionResult.Error(
          validation.errorMessage ?: "A group cannot have more than ${Categorizer.MAX_BULK_RECIPIENTS} members."
        )
      }
      if (deliveryMode == GroupDeliveryMode.GROUP_MMS) {
        val mmsCap = MmsHelper.inspectCarrierCapability(context, preferredSubId)
        if (!mmsCap.canSendGroupMmsTo(validation.accepted.size)) {
          return@withContext GroupActionResult.Error(
            mmsCap.limitationReason(validation.accepted.size)
              ?: "Carrier Group MMS limit exceeded. Choose Group SMS (Individual) instead."
          )
        }
      }

      val now = System.currentTimeMillis()
      val groupId = "grp_${now}_${UUID.randomUUID().toString().replace("-", "").take(10)}"
      val avatarPath =
        if (avatarSourceUri != null) {
          saveCroppedGroupAvatarInternal(
            groupId = groupId,
            sourceUri = avatarSourceUri,
            scale = avatarScale,
            offsetXFraction = avatarOffsetX,
            offsetYFraction = avatarOffsetY,
          )
        } else {
          null
        }

      groupDao.upsert(
        GroupConversationEntity(
          groupId = groupId,
          name = cleanName,
          avatarPath = avatarPath,
          deliveryMode = deliveryMode.id,
          preferredSubId = preferredSubId,
          lastMessagePreview = "${validation.accepted.size} members • ${deliveryMode.label}",
          lastMessageTimestamp = now,
          createdAt = now,
          updatedAt = now,
        )
      )

      val entities =
        validation.accepted.mapIndexed { idx, c ->
          GroupMemberEntity(
            groupId = groupId,
            normalizedPhoneKey = c.normalizedKey,
            phoneNumber = c.phoneNumber,
            displayNameSnapshot = c.displayName,
            contactId = c.contactId,
            contactLookupKey = c.contactLookupKey,
            addedAt = now + idx,
          )
        }
      memberDao.upsertAll(entities)

      val extra =
        buildString {
          append("Group \"$cleanName\" created with ${entities.size} member")
          if (entities.size != 1) append("s")
          if (validation.duplicatesSkipped > 0) {
            append(" (${validation.duplicatesSkipped} duplicate skipped)")
          }
        }
      GroupActionResult.Success(groupId, extra)
    }

  suspend fun renameGroup(groupId: String, newName: String): GroupActionResult =
    withContext(ioDispatcher) {
      val clean = newName.trim()
      if (clean.isBlank()) {
        return@withContext GroupActionResult.Error("Group name cannot be empty.")
      }
      val existing = groupDao.getById(groupId)
        ?: return@withContext GroupActionResult.Error("Group not found.")
      groupDao.upsert(existing.copy(name = clean, updatedAt = System.currentTimeMillis()))
      GroupActionResult.Success(groupId, "Group renamed to \"$clean\".")
    }

  suspend fun updateGroupDeliveryMode(
    groupId: String,
    mode: GroupDeliveryMode,
    preferredSubId: Int = -1,
  ): GroupActionResult =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId)
        ?: return@withContext GroupActionResult.Error("Group not found.")
      val members = memberDao.getForGroup(groupId)
      if (mode == GroupDeliveryMode.GROUP_MMS) {
        val effectiveSub = if (preferredSubId > 0) preferredSubId else existing.preferredSubId
        val mmsCap = MmsHelper.inspectCarrierCapability(context, effectiveSub)
        if (!mmsCap.canSendGroupMmsTo(members.size)) {
          return@withContext GroupActionResult.Error(
            mmsCap.limitationReason(members.size)
              ?: "Carrier Group MMS does not support ${members.size} members. Keep Group SMS (Individual) enabled."
          )
        }
      }
      groupDao.upsert(
        existing.copy(
          deliveryMode = mode.id,
          updatedAt = System.currentTimeMillis(),
        )
      )
      GroupActionResult.Success(groupId, "Delivery mode set to ${mode.label}.")
    }

  suspend fun addMembersToGroup(
    groupId: String,
    candidates: List<Categorizer.RecipientCandidate>,
  ): GroupActionResult =
    withContext(ioDispatcher) {
      val existingGroup = groupDao.getById(groupId)
        ?: return@withContext GroupActionResult.Error("Group not found.")
      val existingMembers = memberDao.getForGroup(groupId)
      val existingKeys = existingMembers.map { it.normalizedPhoneKey }.toHashSet()

      val validation =
        Categorizer.validateAndDeduplicateRecipients(
          candidates = candidates,
          ownPhoneNumbers = ownPhoneNumbers(),
          maxRecipients = Categorizer.MAX_BULK_RECIPIENTS,
        )
      val newlyAdded = validation.accepted.filter { !existingKeys.contains(it.normalizedKey) }
      if (newlyAdded.isEmpty()) {
        return@withContext GroupActionResult.Error(
          validation.errorMessage ?: "All selected numbers are already members of this group."
        )
      }
      val projectedTotal = existingMembers.size + newlyAdded.size
      if (projectedTotal > Categorizer.MAX_BULK_RECIPIENTS) {
        return@withContext GroupActionResult.Error(
          "Group limit is ${Categorizer.MAX_BULK_RECIPIENTS} members. Currently ${existingMembers.size} members; cannot add ${newlyAdded.size} more."
        )
      }
      if (GroupDeliveryMode.fromStorage(existingGroup.deliveryMode) == GroupDeliveryMode.GROUP_MMS) {
        val mmsCap = MmsHelper.inspectCarrierCapability(context, existingGroup.preferredSubId)
        if (!mmsCap.canSendGroupMmsTo(projectedTotal)) {
          return@withContext GroupActionResult.Error(
            mmsCap.limitationReason(projectedTotal)
              ?: "Carrier Group MMS limit exceeded. Switch this group to Group SMS (Individual) first."
          )
        }
      }

      val now = System.currentTimeMillis()
      val entities =
        newlyAdded.mapIndexed { idx, c ->
          GroupMemberEntity(
            groupId = groupId,
            normalizedPhoneKey = c.normalizedKey,
            phoneNumber = c.phoneNumber,
            displayNameSnapshot = c.displayName,
            contactId = c.contactId,
            contactLookupKey = c.contactLookupKey,
            addedAt = now + idx,
          )
        }
      memberDao.insertAll(entities)
      groupDao.upsert(existingGroup.copy(updatedAt = now))
      GroupActionResult.Success(groupId, "Added ${entities.size} member(s) to ${existingGroup.name}.")
    }

  suspend fun removeMemberFromGroup(groupId: String, normalizedPhoneKey: String): GroupActionResult =
    withContext(ioDispatcher) {
      val existingGroup = groupDao.getById(groupId)
        ?: return@withContext GroupActionResult.Error("Group not found.")
      val members = memberDao.getForGroup(groupId)
      if (members.size <= 1) {
        return@withContext GroupActionResult.Error(
          "A group must keep at least 1 member. Delete the group instead if no longer needed."
        )
      }
      memberDao.removeMember(groupId, normalizedPhoneKey)
      groupDao.upsert(existingGroup.copy(updatedAt = System.currentTimeMillis()))
      GroupActionResult.Success(groupId, "Removed member from ${existingGroup.name}.")
    }

  suspend fun updateGroupAvatar(
    groupId: String,
    sourceUri: Uri,
    scale: Float = 1f,
    offsetXFraction: Float = 0f,
    offsetYFraction: Float = 0f,
  ): Boolean =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext false
      val newPath =
        saveCroppedGroupAvatarInternal(
          groupId = groupId,
          sourceUri = sourceUri,
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
        ) ?: return@withContext false
      wallpaperRepository.deleteFileSafely(existing.avatarPath, preserve = newPath)
      groupDao.upsert(existing.copy(avatarPath = newPath, updatedAt = System.currentTimeMillis()))
      true
    }

  suspend fun clearGroupAvatar(groupId: String) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      wallpaperRepository.deleteFileSafely(existing.avatarPath)
      groupDao.upsert(existing.copy(avatarPath = null, updatedAt = System.currentTimeMillis()))
    }

  suspend fun setGroupBuiltInWallpaper(
    groupId: String,
    wallpaperId: String,
    dimAlpha: Float = 0.25f,
    fitMode: String = WallpaperRepository.FIT_CROP,
  ) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      wallpaperRepository.deleteFileSafely(existing.customWallpaperPath)
      groupDao.updateWallpaper(
        groupId = groupId,
        wallpaperId = wallpaperId,
        customWallpaperPath = null,
        dimAlpha = dimAlpha.coerceIn(0f, 0.7f),
        fitMode = fitMode,
      )
    }

  suspend fun saveGroupCroppedWallpaper(
    groupId: String,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
    dimAlpha: Float = 0.25f,
    fitMode: String = WallpaperRepository.FIT_CROP,
  ): String? =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext null
      val safeId = groupId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
      val savedPath =
        wallpaperRepository.processAndSaveWallpaperImage(
          sourceUri = sourceUri,
          fileName = "group_wp_${safeId}_${System.currentTimeMillis()}.jpg",
          scale = scale,
          offsetXFraction = offsetXFraction,
          offsetYFraction = offsetYFraction,
          fitMode = fitMode,
        ) ?: return@withContext null
      wallpaperRepository.deleteFileSafely(existing.customWallpaperPath, preserve = savedPath)
      groupDao.updateWallpaper(
        groupId = groupId,
        wallpaperId = "custom",
        customWallpaperPath = savedPath,
        dimAlpha = dimAlpha.coerceIn(0f, 0.7f),
        fitMode = fitMode,
      )
      savedPath
    }

  suspend fun updateGroupWallpaperDimAndFit(groupId: String, dimAlpha: Float, fitMode: String) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      if (existing.wallpaperId != null) {
        groupDao.updateWallpaper(
          groupId = groupId,
          wallpaperId = existing.wallpaperId,
          customWallpaperPath = existing.customWallpaperPath,
          dimAlpha = dimAlpha.coerceIn(0f, 0.7f),
          fitMode = if (fitMode == WallpaperRepository.FIT_CONTAIN) WallpaperRepository.FIT_CONTAIN else WallpaperRepository.FIT_CROP,
        )
      }
    }

  suspend fun resetGroupWallpaper(groupId: String) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      wallpaperRepository.deleteFileSafely(existing.customWallpaperPath)
      groupDao.updateWallpaper(
        groupId = groupId,
        wallpaperId = null,
        customWallpaperPath = null,
        dimAlpha = null,
        fitMode = null,
      )
    }

  suspend fun toggleGroupPin(groupId: String) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      groupDao.upsert(existing.copy(isPinned = !existing.isPinned))
    }

  suspend fun setGroupPin(groupId: String, pinned: Boolean) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      groupDao.upsert(existing.copy(isPinned = pinned))
    }

  suspend fun toggleGroupMute(groupId: String) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      groupDao.upsert(existing.copy(isMuted = !existing.isMuted))
    }

  suspend fun setGroupMute(groupId: String, muted: Boolean) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId) ?: return@withContext
      groupDao.upsert(existing.copy(isMuted = muted))
    }

  suspend fun markGroupRead(groupId: String) =
    withContext(ioDispatcher) {
      groupDao.markRead(groupId)
    }

  suspend fun deleteGroup(groupId: String) =
    withContext(ioDispatcher) {
      val existing = groupDao.getById(groupId)
      wallpaperRepository.deleteFileSafely(existing?.avatarPath)
      wallpaperRepository.deleteFileSafely(existing?.customWallpaperPath)
      cancelledMessageIds.remove(groupId)
      groupDao.deleteById(groupId)
    }

  /**
   * Dispatches a message to a named group either via Group SMS (Individual) queued fan-out
   * or verifies Group MMS carrier limits before handoff. Never silently drops members.
   */
  suspend fun sendGroupSmsMessage(
    groupId: String,
    body: String,
    preferredSubId: Int,
    requestDeliveryReport: Boolean,
    interMessageDelayMs: Long = defaultInterMessageDelayMs,
    onBatchProgressOrComplete: suspend () -> Unit = {},
  ): GroupSendResult =
    withContext(ioDispatcher) {
      val cleanBody = body.trim()
      if (cleanBody.isBlank()) {
        return@withContext GroupSendResult.Error("Message text cannot be empty.")
      }
      val group = groupDao.getById(groupId)
        ?: return@withContext GroupSendResult.Error("Group no longer exists.")
      val members = memberDao.getForGroup(groupId)
      if (members.isEmpty()) {
        return@withContext GroupSendResult.Error("This group has no recipients.")
      }
      if (members.size > Categorizer.MAX_BULK_RECIPIENTS) {
        return@withContext GroupSendResult.Error(
          "Group exceeds the ${Categorizer.MAX_BULK_RECIPIENTS}-member maximum."
        )
      }

      if (GroupDeliveryMode.fromStorage(group.deliveryMode) == GroupDeliveryMode.GROUP_MMS) {
        val cap = MmsHelper.inspectCarrierCapability(context, preferredSubId)
        val reason = cap.limitationReason(members.size)
        if (reason != null) {
          return@withContext GroupSendResult.CarrierMmsBlocked(reason, cap)
        }
      }

      if (!smsEngine.hasSendSmsPermission()) {
        return@withContext GroupSendResult.Error("SMS permission is required to send messages.")
      }
      val simRes = simManager.resolveSendingSubscription(preferredSubId)
      val resolvedSim =
        when (simRes) {
          is SimResolutionResult.Ready -> simRes
          is SimResolutionResult.Unavailable ->
            return@withContext GroupSendResult.Error(simRes.reason)
        }

      val dedupeGuardKey = "grp_send:$groupId:${cleanBody.hashCode()}"
      if (!inFlightKeys.add(dedupeGuardKey)) {
        return@withContext GroupSendResult.Error("This group message is already being sent.")
      }

      val now = System.currentTimeMillis()
      val messageId = "gmsg_${now}_${UUID.randomUUID().toString().replace("-", "").take(10)}"
      val msgEntity =
        GroupMessageEntity(
          messageId = messageId,
          groupId = groupId,
          body = cleanBody,
          deliveryMode = GroupDeliveryMode.GROUP_SMS.id,
          isOutgoing = true,
          timestamp = now,
          subscriptionId = resolvedSim.subscriptionId,
          simDisplayLabel = resolvedSim.sim?.shortLabel.orEmpty(),
          totalRecipients = members.size,
          overallStatus = MessageStatus.QUEUED.name,
          note = "Queued for ${members.size} recipients",
        )
      groupMsgDao.upsert(msgEntity)
      groupDao.updateLatestPreview(groupId, cleanBody, now)

      val recipientRows =
        members.mapIndexed { idx, m ->
          val tk = "grp_${now}_${idx}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
          GroupMessageRecipientEntity(
            messageId = messageId,
            groupId = groupId,
            normalizedPhoneKey = m.normalizedPhoneKey,
            recipientNumber = m.phoneNumber,
            recipientName = m.displayNameSnapshot,
            trackingKey = tk,
            status = MessageStatus.QUEUED.name,
          )
        }
      groupRecipDao.upsertAll(recipientRows)

      val job =
        scope.launch {
          try {
            dispatchGroupRecipientQueue(
              messageId = messageId,
              body = cleanBody,
              preferredSubId = resolvedSim.subscriptionId,
              requestDeliveryReport = requestDeliveryReport,
              recipients = recipientRows,
              interMessageDelayMs = interMessageDelayMs,
            )
            onBatchProgressOrComplete()
          } finally {
            inFlightKeys.remove(dedupeGuardKey)
            activeJobs.remove(messageId)
          }
        }
      activeJobs[messageId] = job

      GroupSendResult.Started(messageId = messageId, totalRecipients = members.size)
    }

  private suspend fun dispatchGroupRecipientQueue(
    messageId: String,
    body: String,
    preferredSubId: Int,
    requestDeliveryReport: Boolean,
    recipients: List<GroupMessageRecipientEntity>,
    interMessageDelayMs: Long,
  ) {
    for ((index, r) in recipients.withIndex()) {
      if (cancelledMessageIds.contains(messageId)) {
        break
      }
      groupRecipDao.updateByTrackingKey(r.trackingKey, MessageStatus.SENDING.name, null, null)
      GroupAndBulkStatusSync.recomputeGroupMessageStatus(db, messageId)

      val res =
        smsEngine.sendSms(
          recipient = r.recipientNumber,
          rawBody = body,
          preferredSubId = preferredSubId,
          requestDeliveryReport = requestDeliveryReport,
          overrideTrackingKey = r.trackingKey,
        )
      if (res is SmsSendResult.Rejected) {
        GroupAndBulkStatusSync.propagateTrackingStatus(
          db = db,
          trackingKey = r.trackingKey,
          status = MessageStatus.FAILED,
          errorDetail = res.reason,
        )
      }
      if (index < recipients.lastIndex && interMessageDelayMs > 0 && !cancelledMessageIds.contains(messageId)) {
        delay(interMessageDelayMs)
      }
    }
    cancelledMessageIds.remove(messageId)
    GroupAndBulkStatusSync.recomputeGroupMessageStatus(db, messageId)
  }

  suspend fun cancelGroupMessageQueue(messageId: String): Int =
    withContext(ioDispatcher) {
      cancelledMessageIds.add(messageId)
      val cancelledCount = groupRecipDao.cancelQueuedForMessage(messageId)
      GroupAndBulkStatusSync.recomputeGroupMessageStatus(db, messageId)
      cancelledCount
    }

  suspend fun retryFailedGroupRecipients(
    messageId: String,
    preferredSubId: Int,
    requestDeliveryReport: Boolean,
    interMessageDelayMs: Long = defaultInterMessageDelayMs,
    onCompleted: suspend () -> Unit = {},
  ): GroupSendResult =
    withContext(ioDispatcher) {
      val msg = groupMsgDao.getById(messageId)
        ?: return@withContext GroupSendResult.Error("Group message not found.")
      val allRecips = groupRecipDao.getForMessage(messageId)
      val failedOnly = allRecips.filter { it.status == MessageStatus.FAILED.name }
      if (failedOnly.isEmpty()) {
        return@withContext GroupSendResult.Error("No failed recipients to retry.")
      }
      val guardKey = "grp_retry:$messageId"
      if (!inFlightKeys.add(guardKey)) {
        return@withContext GroupSendResult.Error("Retry already in progress for this message.")
      }

      val effectiveSub = if (preferredSubId > 0) preferredSubId else msg.subscriptionId
      val simRes = simManager.resolveSendingSubscription(effectiveSub)
      val resolved =
        when (simRes) {
          is SimResolutionResult.Ready -> simRes
          is SimResolutionResult.Unavailable -> {
            inFlightKeys.remove(guardKey)
            return@withContext GroupSendResult.Error(simRes.reason)
          }
        }

      cancelledMessageIds.remove(messageId)
      val now = System.currentTimeMillis()
      val updatedRows =
        failedOnly.mapIndexed { idx, r ->
          val newKey = "grpr_${now}_${idx}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
          groupRecipDao.prepareRetry(
            id = r.id,
            newTrackingKey = newKey,
            newStatus = MessageStatus.QUEUED.name,
            errorDetail = null,
          )
          r.copy(trackingKey = newKey, status = MessageStatus.QUEUED.name, errorDetail = null)
        }
      GroupAndBulkStatusSync.recomputeGroupMessageStatus(db, messageId)

      val job =
        scope.launch {
          try {
            dispatchGroupRecipientQueue(
              messageId = messageId,
              body = msg.body,
              preferredSubId = resolved.subscriptionId,
              requestDeliveryReport = requestDeliveryReport,
              recipients = updatedRows,
              interMessageDelayMs = interMessageDelayMs,
            )
            onCompleted()
          } finally {
            inFlightKeys.remove(guardKey)
            activeJobs.remove(messageId)
          }
        }
      activeJobs[messageId] = job
      GroupSendResult.Started(messageId = messageId, totalRecipients = updatedRows.size)
    }

  suspend fun recordGroupMmsHandoff(
    groupId: String,
    body: String,
    attachmentUri: Uri?,
    attachmentMimeType: String?,
    preferredSubId: Int,
  ): GroupSendResult =
    withContext(ioDispatcher) {
      val group = groupDao.getById(groupId)
        ?: return@withContext GroupSendResult.Error("Group not found.")
      val members = memberDao.getForGroup(groupId)
      if (members.isEmpty()) {
        return@withContext GroupSendResult.Error("Group has no members.")
      }
      val cap = MmsHelper.inspectCarrierCapability(context, preferredSubId)
      val limitReason = cap.limitationReason(members.size)
      if (limitReason != null) {
        return@withContext GroupSendResult.CarrierMmsBlocked(limitReason, cap)
      }

      val now = System.currentTimeMillis()
      val messageId = "gmms_${now}_${UUID.randomUUID().toString().replace("-", "").take(10)}"
      val displayPreview =
        body.trim().ifBlank { "[Media MMS attachment]" }
      groupMsgDao.upsert(
        GroupMessageEntity(
          messageId = messageId,
          groupId = groupId,
          body = displayPreview,
          deliveryMode = GroupDeliveryMode.GROUP_MMS.id,
          isOutgoing = true,
          timestamp = now,
          subscriptionId = preferredSubId,
          attachmentUri = attachmentUri?.toString(),
          attachmentMimeType = attachmentMimeType,
          totalRecipients = members.size,
          overallStatus = MessageStatus.UNCONFIRMED.name,
          note =
            "Handed off to device MMS composer for all ${members.size} members (carrier MMS delivery reports depend on network support).",
        )
      )
      groupRecipDao.upsertAll(
        members.mapIndexed { idx, m ->
          GroupMessageRecipientEntity(
            messageId = messageId,
            groupId = groupId,
            normalizedPhoneKey = m.normalizedPhoneKey,
            recipientNumber = m.phoneNumber,
            recipientName = m.displayNameSnapshot,
            trackingKey = "gmms_${now}_${idx}",
            status = MessageStatus.UNCONFIRMED.name,
            errorDetail = "Handed off to system MMS composer",
          )
        }
      )
      groupDao.updateLatestPreview(groupId, displayPreview, now)
      GroupSendResult.Started(messageId = messageId, totalRecipients = members.size)
    }

  // =====================================================================
  // Multiple Text (Broadcast SMS) — Private 1-on-1 Individual SMS Fan-out
  // =====================================================================

  suspend fun startMultipleTextSend(
    candidates: List<Categorizer.RecipientCandidate>,
    body: String,
    preferredSubId: Int,
    requestDeliveryReport: Boolean,
    interMessageDelayMs: Long = defaultInterMessageDelayMs,
    onComplete: suspend () -> Unit = {},
  ): MultipleTextStartResult =
    withContext(ioDispatcher) {
      val cleanBody = body.trim()
      if (cleanBody.isBlank()) {
        return@withContext MultipleTextStartResult.Rejected("Enter a message before sending.")
      }
      val validation =
        Categorizer.validateAndDeduplicateRecipients(
          candidates = candidates,
          ownPhoneNumbers = ownPhoneNumbers(),
          maxRecipients = Categorizer.MAX_BULK_RECIPIENTS,
        )
      if (validation.accepted.isEmpty()) {
        return@withContext MultipleTextStartResult.Rejected(
          validation.errorMessage ?: "Select at least 1 valid recipient."
        )
      }
      if (validation.exceedsLimit) {
        return@withContext MultipleTextStartResult.Rejected(
          validation.errorMessage
            ?: "Maximum ${Categorizer.MAX_BULK_RECIPIENTS} recipients allowed per Multiple Text send."
        )
      }
      if (!smsEngine.hasSendSmsPermission()) {
        return@withContext MultipleTextStartResult.Rejected(
          "SMS permission is required to send Multiple Text messages."
        )
      }
      val simRes = simManager.resolveSendingSubscription(preferredSubId)
      val resolvedSim =
        when (simRes) {
          is SimResolutionResult.Ready -> simRes
          is SimResolutionResult.Unavailable ->
            return@withContext MultipleTextStartResult.Rejected(simRes.reason)
        }

      val recipientDigest =
        validation.accepted.map { it.normalizedKey }.sorted().joinToString(",").hashCode()
      val guardKey = "multi_send:${cleanBody.hashCode()}:$recipientDigest"
      if (!inFlightKeys.add(guardKey)) {
        return@withContext MultipleTextStartResult.Rejected(
          "This identical Multiple Text campaign is already sending."
        )
      }

      val now = System.currentTimeMillis()
      val operationId = "mtxt_${now}_${UUID.randomUUID().toString().replace("-", "").take(10)}"
      val opEntity =
        MultipleTextOperationEntity(
          operationId = operationId,
          body = cleanBody,
          subscriptionId = resolvedSim.subscriptionId,
          simDisplayLabel = resolvedSim.sim?.shortLabel.orEmpty(),
          requestDeliveryReport = requestDeliveryReport,
          createdAt = now,
          totalRecipients = validation.accepted.size,
          isCancelled = false,
          isCompleted = false,
        )
      multiOpDao.upsert(opEntity)

      val recipientRows =
        validation.accepted.mapIndexed { idx, c ->
          MultipleTextRecipientEntity(
            operationId = operationId,
            normalizedPhoneKey = c.normalizedKey,
            recipientNumber = c.phoneNumber,
            recipientName = c.displayName,
            trackingKey = "m_${now}_${idx}_${UUID.randomUUID().toString().replace("-", "").take(8)}",
            status = MessageStatus.QUEUED.name,
          )
        }
      multiRecipDao.upsertAll(recipientRows)

      val job =
        scope.launch {
          try {
            dispatchMultipleTextQueue(
              operationId = operationId,
              body = cleanBody,
              preferredSubId = resolvedSim.subscriptionId,
              requestDeliveryReport = requestDeliveryReport,
              recipients = recipientRows,
              interMessageDelayMs = interMessageDelayMs,
            )
            onComplete()
          } finally {
            inFlightKeys.remove(guardKey)
            activeJobs.remove(operationId)
          }
        }
      activeJobs[operationId] = job

      MultipleTextStartResult.Started(
        operationId = operationId,
        acceptedCount = validation.accepted.size,
        duplicatesSkipped = validation.duplicatesSkipped,
        excludedSelfCount = validation.excludedSelfCount,
      )
    }

  private suspend fun dispatchMultipleTextQueue(
    operationId: String,
    body: String,
    preferredSubId: Int,
    requestDeliveryReport: Boolean,
    recipients: List<MultipleTextRecipientEntity>,
    interMessageDelayMs: Long,
  ) {
    for ((idx, r) in recipients.withIndex()) {
      if (cancelledOperationIds.contains(operationId)) {
        break
      }
      multiRecipDao.updateByTrackingKey(r.trackingKey, MessageStatus.SENDING.name, null, null)
      val res =
        smsEngine.sendSms(
          recipient = r.recipientNumber,
          rawBody = body,
          preferredSubId = preferredSubId,
          requestDeliveryReport = requestDeliveryReport,
          overrideTrackingKey = r.trackingKey,
        )
      if (res is SmsSendResult.Rejected) {
        GroupAndBulkStatusSync.propagateTrackingStatus(
          db = db,
          trackingKey = r.trackingKey,
          status = MessageStatus.FAILED,
          errorDetail = res.reason,
        )
      }
      if (idx < recipients.lastIndex && interMessageDelayMs > 0 && !cancelledOperationIds.contains(operationId)) {
        delay(interMessageDelayMs)
      }
    }
    cancelledOperationIds.remove(operationId)
    multiOpDao.markCompleted(operationId, true)
  }

  suspend fun cancelMultipleText(operationId: String): Int =
    withContext(ioDispatcher) {
      cancelledOperationIds.add(operationId)
      val cancelled = multiRecipDao.cancelQueuedForOperation(operationId)
      multiOpDao.markCancelled(operationId)
      cancelled
    }

  suspend fun retryFailedMultipleText(
    operationId: String,
    interMessageDelayMs: Long = defaultInterMessageDelayMs,
    onComplete: suspend () -> Unit = {},
  ): MultipleTextStartResult =
    withContext(ioDispatcher) {
      val op = multiOpDao.getById(operationId)
        ?: return@withContext MultipleTextStartResult.Rejected("Broadcast operation not found.")
      val allRecips = multiRecipDao.getForOperation(operationId)
      val failedOnly = allRecips.filter { it.status == MessageStatus.FAILED.name }
      if (failedOnly.isEmpty()) {
        return@withContext MultipleTextStartResult.Rejected("No failed recipients to retry.")
      }
      val guardKey = "multi_retry:$operationId"
      if (!inFlightKeys.add(guardKey)) {
        return@withContext MultipleTextStartResult.Rejected("Retry already in progress.")
      }
      val simRes = simManager.resolveSendingSubscription(op.subscriptionId)
      val resolved =
        when (simRes) {
          is SimResolutionResult.Ready -> simRes
          is SimResolutionResult.Unavailable -> {
            inFlightKeys.remove(guardKey)
            return@withContext MultipleTextStartResult.Rejected(simRes.reason)
          }
        }

      cancelledOperationIds.remove(operationId)
      multiOpDao.reopenForRetry(operationId)
      val now = System.currentTimeMillis()
      val updatedRows =
        failedOnly.mapIndexed { idx, r ->
          val newKey = "mr_${now}_${idx}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
          multiRecipDao.prepareRetry(
            id = r.id,
            newTrackingKey = newKey,
            newStatus = MessageStatus.QUEUED.name,
            errorDetail = null,
          )
          r.copy(trackingKey = newKey, status = MessageStatus.QUEUED.name, errorDetail = null)
        }

      val job =
        scope.launch {
          try {
            dispatchMultipleTextQueue(
              operationId = operationId,
              body = op.body,
              preferredSubId = resolved.subscriptionId,
              requestDeliveryReport = op.requestDeliveryReport,
              recipients = updatedRows,
              interMessageDelayMs = interMessageDelayMs,
            )
            onComplete()
          } finally {
            inFlightKeys.remove(guardKey)
            activeJobs.remove(operationId)
          }
        }
      activeJobs[operationId] = job

      MultipleTextStartResult.Started(
        operationId = operationId,
        acceptedCount = updatedRows.size,
        duplicatesSkipped = 0,
        excludedSelfCount = 0,
      )
    }

  suspend fun deleteMultipleTextOperation(operationId: String) =
    withContext(ioDispatcher) {
      cancelMultipleText(operationId)
      multiOpDao.deleteById(operationId)
    }

  suspend fun awaitActiveDispatchesForTesting() {
    activeJobs.values.toList().forEach { job ->
      runCatching { job.join() }
    }
  }

  private fun saveCroppedGroupAvatarInternal(
    groupId: String,
    sourceUri: Uri,
    scale: Float,
    offsetXFraction: Float,
    offsetYFraction: Float,
  ): String? {
    return runCatching {
      val decoded = decodeDownsampledBitmap(sourceUri, maxDim = 1024) ?: return@runCatching null
      val sizePx = 512
      val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(output)
      val baseScale = maxOf(sizePx.toFloat() / decoded.width, sizePx.toFloat() / decoded.height)
      val finalScale = baseScale * scale.coerceIn(1f, 3.5f)
      val scaledW = decoded.width * finalScale
      val scaledH = decoded.height * finalScale
      val maxDx = ((scaledW - sizePx) / 2f).coerceAtLeast(0f)
      val maxDy = ((scaledH - sizePx) / 2f).coerceAtLeast(0f)
      val dx = (sizePx - scaledW) / 2f + (offsetXFraction.coerceIn(-1f, 1f) * maxDx)
      val dy = (sizePx - scaledH) / 2f + (offsetYFraction.coerceIn(-1f, 1f) * maxDy)

      val matrix =
        Matrix().apply {
          postScale(finalScale, finalScale)
          postTranslate(dx, dy)
        }
      canvas.drawBitmap(decoded, matrix, null)
      if (!decoded.isRecycled) decoded.recycle()

      val dir = File(context.filesDir, "group_avatars").apply { mkdirs() }
      val safeId = groupId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
      val outFile = File(dir, "gavatar_${safeId}_${System.currentTimeMillis()}.jpg")
      FileOutputStream(outFile).use { fos ->
        output.compress(Bitmap.CompressFormat.JPEG, 90, fos)
      }
      if (!output.isRecycled) output.recycle()
      outFile.absolutePath
    }.getOrNull()
  }

  private fun decodeDownsampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val decodedWithImageDecoder =
        runCatching {
          val source = ImageDecoder.createSource(context.contentResolver, uri)
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val maxSide = maxOf(w, h)
            if (maxSide > maxDim) {
              val ratio = maxDim.toFloat() / maxSide.toFloat()
              decoder.setTargetSize(
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1),
              )
            }
          }
        }.getOrNull()
      if (decodedWithImageDecoder != null) return decodedWithImageDecoder
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sampleSize = 1
    if (bounds.outWidth > 0 && bounds.outHeight > 0) {
      while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
        sampleSize *= 2
      }
    }
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
  }
}
