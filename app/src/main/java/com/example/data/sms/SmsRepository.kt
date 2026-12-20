package com.example.data.sms

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.example.data.contacts.ContactsRepository
import com.example.data.local.BlockedNumberDao
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.GroupConversationDao
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberDao
import com.example.data.local.GroupMemberEntity
import com.example.data.local.LocalMessageStatusDao
import com.example.data.local.LocalMessageStatusEntity
import com.example.data.local.MessageReactionEntity
import com.example.data.local.MessageReplyMetaDao
import com.example.data.local.PdDatabase
import com.example.data.local.ThreadPreferenceDao
import com.example.data.local.ThreadPreferenceEntity
import com.example.domain.Categorizer
import com.example.domain.ChatMessage
import com.example.domain.ContactInfo
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageReactionItem
import com.example.domain.MessageStatus
import com.example.domain.ReactionProtocol
import com.example.domain.ReplyProtocol
import com.example.security.BackupSmsRecord
import com.example.telephony.DefaultSmsHelper
import com.example.telephony.GroupAndBulkStatusSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RawProviderSms(
  val id: Long,
  val threadId: Long,
  val address: String,
  val body: String,
  val timestamp: Long,
  val type: Int,
  val isRead: Boolean,
  val status: Int,
  val subscriptionId: Int,
)

class SmsRepository(
  private val context: Context,
  private val contactsRepo: ContactsRepository,
  private val threadPrefDao: ThreadPreferenceDao,
  private val replyMetaDao: MessageReplyMetaDao,
  private val localStatusDao: LocalMessageStatusDao,
  private val blockedNumberDao: BlockedNumberDao,
  private val groupConversationDao: GroupConversationDao? = null,
  private val groupMemberDao: GroupMemberDao? = null,
  private val database: PdDatabase? = null,
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _providerMessages = MutableStateFlow<List<RawProviderSms>>(emptyList())
  private val _suppressedReactionIds = MutableStateFlow<Set<Long>>(emptySet())
  private val _isRefreshing = MutableStateFlow(false)
  val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

  private var observerRegistered = false
  private var observerRefreshJob: Job? = null
  private val smsObserver =
    object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        super.onChange(selfChange)
        observerRefreshJob?.cancel()
        observerRefreshJob =
          scope.launch {
            delay(280L)
            refreshFromProvider()
          }
      }
    }

  fun hasReadSmsPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
      PackageManager.PERMISSION_GRANTED

  fun startObserving() {
    if (!observerRegistered && hasReadSmsPermission()) {
      try {
        context.contentResolver.registerContentObserver(
          Telephony.Sms.CONTENT_URI,
          true,
          smsObserver,
        )
        observerRegistered = true
      } catch (_: SecurityException) {}
    }
    scope.launch { refreshFromProvider() }
  }

  fun stopObserving() {
    observerRefreshJob?.cancel()
    observerRefreshJob = null
    if (observerRegistered) {
      try {
        context.contentResolver.unregisterContentObserver(smsObserver)
      } catch (_: Throwable) {}
      observerRegistered = false
    }
  }

  suspend fun refreshFromProvider() =
    withContext(Dispatchers.IO) {
      if (!hasReadSmsPermission()) {
        _providerMessages.value = emptyList()
        return@withContext
      }
      _isRefreshing.value = true
      val rows = mutableListOf<RawProviderSms>()
      try {
        val projection =
          arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.STATUS,
            Telephony.Sms.SUBSCRIPTION_ID,
          )
        context.contentResolver
          .query(
            Telephony.Sms.CONTENT_URI,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC",
          )
          ?.use { cursor ->
            val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
            val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
            val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
            val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
            val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
            val statusIdx = cursor.getColumnIndex(Telephony.Sms.STATUS)
            val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

            while (cursor.moveToNext() && rows.size < 1500) {
              val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
              if (addr.isBlank()) continue
              rows.add(
                RawProviderSms(
                  id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L,
                  threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else 0L,
                  address = addr,
                  body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else "",
                  timestamp = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L,
                  type = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX,
                  isRead = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true,
                  status = if (statusIdx >= 0) cursor.getInt(statusIdx) else Telephony.Sms.STATUS_NONE,
                  subscriptionId = if (subIdx >= 0) cursor.getInt(subIdx) else -1,
                )
              )
            }
          }
      } catch (_: SecurityException) {
        rows.clear()
      } catch (_: Throwable) {}
      reconcileIncomingReactionsFromProvider(rows)
      _providerMessages.value = rows
      reconcileLocalStatusesFromProvider(rows)
      _isRefreshing.value = false
    }

  private fun isReactionMessageHidden(
    raw: RawProviderSms,
    suppressedIds: Set<Long>,
  ): Boolean {
    if (suppressedIds.contains(raw.id)) return true
    if (ReactionProtocol.isRawPdReactionPayload(raw.body)) return true
    if (raw.type != Telephony.Sms.MESSAGE_TYPE_INBOX &&
      ReactionProtocol.isAnyReactionPayload(ReplyProtocol.decodeIncomingBody(raw.body).displayBody)
    ) {
      return true
    }
    return false
  }

  private suspend fun reconcileIncomingReactionsFromProvider(rows: List<RawProviderSms>) {
    if (rows.isEmpty()) {
      _suppressedReactionIds.value = emptySet()
      return
    }
    val reactionDao = database?.messageReactionDao()
    val locals = localStatusDao.observeAllOnce()
    val contacts = contactsRepo.lookupMap.value
    val byAddressKey = LinkedHashMap<String, MutableList<ChatMessage>>()

    for (raw in rows) {
      if (ReactionProtocol.isRawPdReactionPayload(raw.body)) continue
      val key = Categorizer.matchKey(raw.address)
      byAddressKey.getOrPut(key) { mutableListOf() }.add(mapProviderToChatMessage(raw, locals, emptyMap()))
    }
    for (local in locals) {
      if (isGroupDispatchTrackingKey(local.trackingKey)) continue
      if (ReactionProtocol.isAnyReactionPayload(local.displayBody)) continue
      val key = Categorizer.matchKey(local.address)
      val list = byAddressKey.getOrPut(key) { mutableListOf() }
      val dup = list.any { local.smsProviderId > 0 && it.id == local.smsProviderId }
      if (!dup) list.add(mapLocalToChatMessage(local, emptyMap()))
    }

    val suppressed = HashSet<Long>()
    // Process chronologically so SET / CHANGE / REMOVE order matches message timeline
    for (raw in rows.sortedBy { it.timestamp }) {
      if (ReactionProtocol.isRawPdReactionPayload(raw.body)) {
        suppressed.add(raw.id)
        if (raw.type == Telephony.Sms.MESSAGE_TYPE_INBOX && reactionDao != null) {
          val packet = ReactionProtocol.parsePdReactionPacket(raw.body) ?: continue
          val key = Categorizer.matchKey(raw.address)
          threadPrefDao.setPdReactionCompatible(key, raw.threadId, true)
          val contactName = contacts[key]?.name ?: raw.address
          val target =
            ReactionProtocol.findBestMatchingTargetMessage(
              snippet = packet.targetSnippet,
              candidates = byAddressKey[key].orEmpty(),
              reactionTimestamp = raw.timestamp,
              targetTimestampHint = packet.targetTimestamp,
            ) ?: continue
          when (packet.op) {
            ReactionProtocol.ReactionOp.SET -> {
              reactionDao.applyReactionEvent(
                MessageReactionEntity(
                  eventId = "rx_pd_${raw.id}_${packet.emoji}",
                  messageTrackingKey = target.trackingKey,
                  messageProviderId = target.id,
                  threadId = raw.threadId,
                  addressKey = key,
                  reactorKey = key,
                  reactorName = contactName,
                  emoji = packet.emoji,
                  isFromMe = false,
                  targetPreview = packet.targetSnippet,
                  timestamp = raw.timestamp,
                  sourceProtocol = "PD_REACT_V1",
                  deliveryState = "RECEIVED_PD",
                )
              )
            }
            ReactionProtocol.ReactionOp.REMOVE -> {
              reactionDao.applyRemoveReaction(
                messageTrackingKey = target.trackingKey,
                reactorKey = key,
                timestamp = raw.timestamp,
              )
            }
          }
        }
        continue
      }

      val decodedBody = ReplyProtocol.decodeIncomingBody(raw.body).displayBody
      if (raw.type != Telephony.Sms.MESSAGE_TYPE_INBOX) {
        if (ReactionProtocol.isAnyReactionPayload(decodedBody)) {
          suppressed.add(raw.id)
        }
        continue
      }

      val key = Categorizer.matchKey(raw.address)
      val contactName = contacts[key]?.name ?: raw.address
      val parsed = ReactionProtocol.parseReactionSms(decodedBody, contactName) ?: continue
      val candidates = byAddressKey[key].orEmpty()
      val target =
        ReactionProtocol.findBestMatchingTargetMessage(
          snippet = parsed.targetSnippet,
          candidates = candidates,
          reactionTimestamp = raw.timestamp,
        ) ?: continue

      suppressed.add(raw.id)
      reactionDao?.applyReactionEvent(
        MessageReactionEntity(
          eventId = "rx_sms_${raw.id}_${parsed.emoji}",
          messageTrackingKey = target.trackingKey,
          messageProviderId = target.id,
          threadId = raw.threadId,
          addressKey = key,
          reactorKey = key,
          reactorName = parsed.reactorName,
          emoji = parsed.emoji,
          isFromMe = false,
          targetPreview = parsed.targetSnippet,
          timestamp = raw.timestamp,
          sourceProtocol = "SMS_FALLBACK",
          deliveryState = "RECEIVED_FALLBACK",
        )
      )
    }
    _suppressedReactionIds.value = suppressed
  }

  private suspend fun reconcileLocalStatusesFromProvider(rows: List<RawProviderSms>) {
    if (rows.isEmpty()) return
    val locals = localStatusDao.observeAllOnce()
    if (locals.isEmpty()) return

    for (raw in rows) {
      if (raw.type == Telephony.Sms.MESSAGE_TYPE_INBOX) continue
      val matchedLocal = findMatchingLocalStatus(raw, locals) ?: continue
      val currentStatus = MessageStatus.fromStorage(matchedLocal.status)

      // Link provider ID if missing
      if (matchedLocal.smsProviderId <= 0 && raw.id > 0) {
        localStatusDao.linkProviderId(matchedLocal.trackingKey, raw.id, raw.threadId)
      }

      // Reconcile definitive provider confirmations without ever downgrading DELIVERED or FAILED
      val reconciled: MessageStatus? =
        when {
          currentStatus == MessageStatus.DELIVERED -> null
          raw.status == Telephony.Sms.STATUS_COMPLETE -> MessageStatus.DELIVERED
          currentStatus == MessageStatus.FAILED -> null
          raw.type == Telephony.Sms.MESSAGE_TYPE_FAILED -> MessageStatus.FAILED
          raw.type == Telephony.Sms.MESSAGE_TYPE_SENT &&
            (currentStatus == MessageStatus.QUEUED || currentStatus == MessageStatus.SENDING) ->
            MessageStatus.SENT
          else -> null
        }

      if (reconciled != null) {
        val delivTs =
          if (reconciled == MessageStatus.DELIVERED) {
            matchedLocal.deliveryTimestamp ?: System.currentTimeMillis()
          } else {
            null
          }
        val detail =
          when (reconciled) {
            MessageStatus.DELIVERED ->
              matchedLocal.errorDetail?.takeIf { it.isNotBlank() }
                ?: "Delivered (Confirmed by Android SMS database)"
            MessageStatus.FAILED ->
              matchedLocal.errorDetail?.takeIf { it.isNotBlank() }
                ?: "Carrier reported send failure"
            else -> matchedLocal.errorDetail
          }
        localStatusDao.updateStatus(
          trackingKey = matchedLocal.trackingKey,
          status = reconciled.name,
          errorDetail = detail,
          deliveryTimestamp = delivTs,
        )
        database?.let { db ->
          GroupAndBulkStatusSync.propagateTrackingStatus(
            db = db,
            trackingKey = matchedLocal.trackingKey,
            status = reconciled,
            errorDetail = detail,
            deliveryTimestamp = delivTs,
          )
        }
      }
    }
  }

  private fun findMatchingLocalStatus(
    raw: RawProviderSms,
    localStatuses: List<LocalMessageStatusEntity>,
  ): LocalMessageStatusEntity? {
    val rawKey = Categorizer.matchKey(raw.address)
    return localStatuses.firstOrNull { local ->
      (local.smsProviderId > 0 && local.smsProviderId == raw.id) ||
        (local.isOutgoing &&
          Categorizer.matchKey(local.address) == rawKey &&
          kotlin.math.abs(local.timestamp - raw.timestamp) < 30_000L &&
          (local.wireBody == raw.body || local.displayBody == raw.body))
    }
  }

  private val groupsWithMembersFlow: Flow<List<Pair<GroupConversationEntity, List<GroupMemberEntity>>>> =
    combine(
      groupConversationDao?.observeAll() ?: flowOf(emptyList()),
      groupMemberDao?.observeAll() ?: flowOf(emptyList()),
    ) { groups, members ->
      val membersByGroup = members.groupBy { it.groupId }
      groups.map { g -> g to membersByGroup[g.groupId].orEmpty() }
    }

  private val smsAndPrefsFlow =
    combine(
      _providerMessages,
      contactsRepo.lookupMap,
      threadPrefDao.observeAll(),
      blockedNumberDao.observeAll(),
      localStatusDao.observeAll(),
    ) { providerMsgs, contactsMap, threadPrefs, blockedList, localStatuses ->
      Tuple5(providerMsgs, contactsMap, threadPrefs, blockedList, localStatuses)
    }

  private data class Tuple5(
    val providerMsgs: List<RawProviderSms>,
    val contactsMap: Map<String, ContactInfo>,
    val threadPrefs: List<ThreadPreferenceEntity>,
    val blockedList: List<BlockedNumberEntity>,
    val localStatuses: List<LocalMessageStatusEntity>,
  )

  val conversationsFlow: Flow<List<ConversationSummary>> =
    combine(smsAndPrefsFlow, groupsWithMembersFlow, _suppressedReactionIds) { tuple, namedGroups, suppressedIds ->
      val providerMsgs = tuple.providerMsgs
      val contactsMap = tuple.contactsMap
      val threadPrefs = tuple.threadPrefs
      val blockedList = tuple.blockedList
      val localStatuses = tuple.localStatuses

      val blockedKeys = blockedList.map { it.normalizedKey }.toHashSet()
      val prefByKey = threadPrefs.associateBy { it.addressKey }
      val linkedCarrierThreadIds =
        namedGroups.mapNotNull { it.first.carrierThreadId.takeIf { tid -> tid > 0L } }.toHashSet()
      val groupDispatchContext = buildGroupDispatchFilterContext(localStatuses)

      val grouped = LinkedHashMap<String, MutableList<ChatMessage>>()

      for (raw in providerMsgs) {
        if (linkedCarrierThreadIds.contains(raw.threadId)) continue
        if (isGroupDispatchProviderRow(raw, groupDispatchContext)) continue
        if (isReactionMessageHidden(raw, suppressedIds)) continue
        val key = Categorizer.matchKey(raw.address)
        if (blockedKeys.contains(key)) continue
        val msg = mapProviderToChatMessage(raw, localStatuses, emptyMap())
        grouped.getOrPut(key) { mutableListOf() }.add(msg)
      }

      // Include locally tracked 1-on-1 outgoing messages not yet synced into provider
      // (Group SMS dispatches stay inside the named group conversation and must never create 1-on-1 entries)
      for (local in localStatuses) {
        if (isGroupDispatchTrackingKey(local.trackingKey)) continue
        if (ReactionProtocol.isAnyReactionPayload(local.displayBody) ||
          ReactionProtocol.isAnyReactionPayload(local.wireBody)
        ) {
          continue
        }
        val key = Categorizer.matchKey(local.address)
        if (blockedKeys.contains(key)) continue
        val existingList = grouped.getOrPut(key) { mutableListOf() }
        val alreadyPresent =
          existingList.any {
            (local.smsProviderId > 0 && it.id == local.smsProviderId) ||
              (it.isOutgoing && kotlin.math.abs(it.timestamp - local.timestamp) < 30_000L &&
                it.body == local.displayBody)
          }
        if (!alreadyPresent) {
          existingList.add(mapLocalToChatMessage(local, emptyMap()))
        }
      }

      val oneToOneAndCarrierSummaries =
        grouped.entries
          .mapNotNull { (key, msgs) ->
            val sorted = msgs.sortedByDescending { it.timestamp }
            val latest = sorted.firstOrNull() ?: return@mapNotNull null
            val contact: ContactInfo? = contactsMap[key]
            val pref = prefByKey[key]
            val unreadCount = sorted.count { !it.isOutgoing && !it.isRead }
            val isGroup = latest.address.contains(",") || latest.address.contains(";")
            val cleanGroupFallbackName =
              if (isGroup) {
                val memberCount =
                  latest.address.split(',', ';').count { it.isNotBlank() }.coerceAtLeast(2)
                "Group MMS ($memberCount members)"
              } else {
                contact?.name
              }
            val category =
              Categorizer.classifyConversation(
                address = latest.address,
                hasContact = contact != null,
                isGroup = isGroup,
                lastBody = latest.body,
              )

            ConversationSummary(
              threadId = latest.threadId,
              address = latest.address,
              contactName = cleanGroupFallbackName,
              contactPhotoUri = if (isGroup) null else contact?.photoUri,
              lastMessageBody = latest.body,
              lastMessageTimestamp = latest.timestamp,
              unreadCount = unreadCount,
              isPinned = pref?.isPinned == true,
              isMuted = pref?.isMuted == true,
              isGroup = isGroup,
              category = category,
              lastMessageStatus = latest.status,
              lastMessageIsOutgoing = latest.isOutgoing,
              isSavedContact = !isGroup && contact != null,
              contactId = if (isGroup) -1L else (contact?.contactId ?: -1L),
              contactLookupKey = if (isGroup) "" else contact?.lookupKey.orEmpty(),
            )
          }

      val namedGroupSummaries =
        namedGroups.map { (group, members) ->
          val mode = GroupDeliveryMode.fromStorage(group.deliveryMode)
          val defaultPreview = "${members.size} members • ${mode.label}"
          val searchIdx =
            members.joinToString(" ") { m ->
              val liveName = contactsMap[m.normalizedPhoneKey]?.name
              listOfNotNull(liveName, m.displayNameSnapshot, m.phoneNumber).joinToString(" ")
            }
          ConversationSummary(
            threadId = if (group.carrierThreadId > 0) group.carrierThreadId else -(group.groupId.hashCode().toLong()),
            address = "group:${group.groupId}",
            contactName = group.name,
            contactPhotoUri = null,
            lastMessageBody = group.lastMessagePreview.ifBlank { defaultPreview },
            lastMessageTimestamp = maxOf(group.lastMessageTimestamp, group.createdAt),
            unreadCount = group.unreadCount,
            isPinned = group.isPinned,
            isMuted = group.isMuted,
            isGroup = true,
            category = ConversationCategory.GROUPS,
            lastMessageStatus = MessageStatus.SENT,
            lastMessageIsOutgoing = false,
            isSavedContact = false,
            groupId = group.groupId,
            groupMemberCount = members.size,
            groupDeliveryMode = mode,
            groupAvatarPath = group.avatarPath,
            memberSearchIndex = searchIdx,
          )
        }

      (oneToOneAndCarrierSummaries + namedGroupSummaries)
        .sortedWith(
          compareByDescending<ConversationSummary> { it.isPinned }
            .thenByDescending { it.lastMessageTimestamp }
        )
    }

  fun observeMessagesForAddress(address: String): Flow<List<ChatMessage>> {
    val targetKey = Categorizer.matchKey(address)
    val reactionsFlow =
      database?.messageReactionDao()?.observeForAddressKey(targetKey) ?: flowOf(emptyList())
    return combine(
      _providerMessages,
      localStatusDao.observeAll(),
      replyMetaDao.observeAll(),
      reactionsFlow,
      _suppressedReactionIds,
    ) { providerMsgs, localStatuses, replyMetas, reactionEntities, suppressedIds ->
      val replyByKey = replyMetas.associateBy { it.messageKey }
      val reactionsByTrackingKey = reactionEntities.groupBy { it.messageTrackingKey }
      val groupDispatchContext = buildGroupDispatchFilterContext(localStatuses)
      val result = mutableListOf<ChatMessage>()

      for (raw in providerMsgs) {
        if (Categorizer.matchKey(raw.address) != targetKey) continue
        if (isGroupDispatchProviderRow(raw, groupDispatchContext)) continue
        if (isReactionMessageHidden(raw, suppressedIds)) continue
        val base = mapProviderToChatMessage(raw, localStatuses, replyByKey)
        val matchedReactions =
          (reactionsByTrackingKey[base.trackingKey].orEmpty() +
            reactionsByTrackingKey["sms_${base.id}"].orEmpty())
            .distinctBy { it.eventId }
        result.add(base.copy(reactions = aggregateReactions(matchedReactions)))
      }

      for (local in localStatuses) {
        if (isGroupDispatchTrackingKey(local.trackingKey)) continue
        if (ReactionProtocol.isAnyReactionPayload(local.displayBody) ||
          ReactionProtocol.isAnyReactionPayload(local.wireBody)
        ) {
          continue
        }
        if (Categorizer.matchKey(local.address) != targetKey) continue
        val alreadyPresent =
          result.any {
            (local.smsProviderId > 0 && it.id == local.smsProviderId) ||
              (it.isOutgoing && kotlin.math.abs(it.timestamp - local.timestamp) < 30_000L &&
                it.body == local.displayBody)
          }
        if (!alreadyPresent) {
          val base = mapLocalToChatMessage(local, replyByKey)
          val matchedReactions = reactionsByTrackingKey[base.trackingKey].orEmpty()
          result.add(base.copy(reactions = aggregateReactions(matchedReactions)))
        }
      }

      result.sortedBy { it.timestamp }
    }
  }

  fun observeGroupReactions(groupId: String): Flow<Map<String, List<MessageReactionItem>>> {
    val dao = database?.messageReactionDao() ?: return flowOf(emptyMap())
    return combine(dao.observeForAddressKey("group:$groupId"), flowOf(Unit)) { list, _ ->
      list.groupBy { it.messageTrackingKey }.mapValues { (_, items) -> aggregateReactions(items) }
    }
  }

  private data class GroupDispatchFilterContext(
    val providerIds: Set<Long>,
    val groupLocals: List<LocalMessageStatusEntity>,
  )

  private fun isGroupDispatchTrackingKey(trackingKey: String): Boolean =
    trackingKey.startsWith("grp_") || trackingKey.startsWith("grpr_")

  private fun buildGroupDispatchFilterContext(
    localStatuses: List<LocalMessageStatusEntity>,
  ): GroupDispatchFilterContext {
    val groupLocals = localStatuses.filter { isGroupDispatchTrackingKey(it.trackingKey) }
    val providerIds = groupLocals.mapNotNull { it.smsProviderId.takeIf { id -> id > 0L } }.toHashSet()
    return GroupDispatchFilterContext(providerIds = providerIds, groupLocals = groupLocals)
  }

  private fun isGroupDispatchProviderRow(
    raw: RawProviderSms,
    ctx: GroupDispatchFilterContext,
  ): Boolean {
    if (ctx.providerIds.contains(raw.id)) return true
    if (raw.type == Telephony.Sms.MESSAGE_TYPE_INBOX || ctx.groupLocals.isEmpty()) return false
    val rawKey = Categorizer.matchKey(raw.address)
    return ctx.groupLocals.any { local ->
      local.isOutgoing &&
        Categorizer.matchKey(local.address) == rawKey &&
        kotlin.math.abs(local.timestamp - raw.timestamp) < 60_000L &&
        (local.wireBody == raw.body || local.displayBody == raw.body)
    }
  }

  private fun aggregateReactions(entities: List<MessageReactionEntity>): List<MessageReactionItem> {
    if (entities.isEmpty()) return emptyList()
    return entities
      .groupBy { it.emoji }
      .entries
      .sortedWith(
        compareByDescending<Map.Entry<String, List<MessageReactionEntity>>> { it.value.size }
          .thenBy { it.value.minOfOrNull { r -> r.timestamp } ?: Long.MAX_VALUE }
      )
      .map { (emoji, items) ->
        MessageReactionItem(
          emoji = emoji,
          count = items.size,
          reactedByMe = items.any { it.isFromMe },
          reactorNames = items.map { if (it.isFromMe) "You" else it.reactorName }.distinct(),
        )
      }
  }

  private fun mapProviderToChatMessage(
    raw: RawProviderSms,
    localStatuses: List<LocalMessageStatusEntity>,
    replyByKey: Map<String, com.example.data.local.MessageReplyMetaEntity>,
  ): ChatMessage {
    val isOutgoing = raw.type != Telephony.Sms.MESSAGE_TYPE_INBOX
    val decoded = ReplyProtocol.decodeIncomingBody(raw.body)

    val matchedLocal = findMatchingLocalStatus(raw, localStatuses)
    val localEnum = matchedLocal?.let { MessageStatus.fromStorage(it.status) }

    val status =
      when {
        !isOutgoing -> MessageStatus.RECEIVED
        localEnum == MessageStatus.DELIVERED -> MessageStatus.DELIVERED
        raw.status == Telephony.Sms.STATUS_COMPLETE -> MessageStatus.DELIVERED
        localEnum == MessageStatus.FAILED -> MessageStatus.FAILED
        raw.type == Telephony.Sms.MESSAGE_TYPE_FAILED -> MessageStatus.FAILED
        localEnum != null -> {
          if ((localEnum == MessageStatus.QUEUED || localEnum == MessageStatus.SENDING) &&
            raw.type == Telephony.Sms.MESSAGE_TYPE_SENT
          ) {
            MessageStatus.SENT
          } else {
            localEnum
          }
        }
        raw.type == Telephony.Sms.MESSAGE_TYPE_QUEUED -> MessageStatus.QUEUED
        raw.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX -> MessageStatus.SENDING
        raw.status == Telephony.Sms.STATUS_PENDING -> MessageStatus.PENDING
        raw.status >= Telephony.Sms.STATUS_FAILED -> MessageStatus.FAILED
        else -> MessageStatus.SENT
      }

    val replyMeta =
      replyByKey["sms_${raw.id}"]
        ?: matchedLocal?.let { replyByKey[it.trackingKey] }
        ?: replyByKey["rx_${Categorizer.matchKey(raw.address)}_${raw.timestamp}"]

    return ChatMessage(
      id = raw.id,
      trackingKey = matchedLocal?.trackingKey ?: "sms_${raw.id}",
      threadId = raw.threadId,
      address = raw.address,
      body = decoded.displayBody,
      timestamp = raw.timestamp,
      isOutgoing = isOutgoing,
      isRead = raw.isRead,
      status = status,
      subscriptionId = matchedLocal?.subscriptionId ?: raw.subscriptionId,
      simSlotIndex = matchedLocal?.simSlotIndex ?: -1,
      simDisplayLabel = matchedLocal?.simDisplayLabel.orEmpty(),
      isEmulatorSimulated = matchedLocal?.isEmulatorSimulated ?: false,
      errorDetail = matchedLocal?.errorDetail,
      deliveryTimestamp = matchedLocal?.deliveryTimestamp,
      replyToMessageId = replyMeta?.replyToMessageId ?: decoded.replyToMessageId,
      replyToSender = replyMeta?.replyToSender,
      replyToSnippet = replyMeta?.replyToSnippet ?: decoded.replyToSnippet,
      isPdProtocolReply = replyMeta?.isPdProtocolReply ?: decoded.isPdProtocolReply,
      attachmentUri = matchedLocal?.attachmentUri,
      attachmentMimeType = matchedLocal?.attachmentMimeType,
    )
  }

  private fun mapLocalToChatMessage(
    local: LocalMessageStatusEntity,
    replyByKey: Map<String, com.example.data.local.MessageReplyMetaEntity>,
  ): ChatMessage {
    val replyMeta = replyByKey[local.trackingKey]
    val decoded = ReplyProtocol.decodeIncomingBody(local.wireBody)
    val status = MessageStatus.fromStorage(local.status)
    return ChatMessage(
      id = if (local.smsProviderId > 0) local.smsProviderId else -kotlin.math.abs(local.trackingKey.hashCode().toLong()),
      trackingKey = local.trackingKey,
      threadId = local.threadId,
      address = local.address,
      body = local.displayBody.ifBlank { decoded.displayBody },
      timestamp = local.timestamp,
      isOutgoing = local.isOutgoing,
      isRead = true,
      status = status,
      subscriptionId = local.subscriptionId,
      simSlotIndex = local.simSlotIndex,
      simDisplayLabel = local.simDisplayLabel,
      isEmulatorSimulated = local.isEmulatorSimulated,
      errorDetail = local.errorDetail,
      deliveryTimestamp = local.deliveryTimestamp,
      replyToMessageId = replyMeta?.replyToMessageId ?: decoded.replyToMessageId,
      replyToSender = replyMeta?.replyToSender,
      replyToSnippet = replyMeta?.replyToSnippet ?: decoded.replyToSnippet,
      isPdProtocolReply = replyMeta?.isPdProtocolReply ?: decoded.isPdProtocolReply,
      attachmentUri = local.attachmentUri,
      attachmentMimeType = local.attachmentMimeType,
    )
  }

  suspend fun markConversationRead(address: String, threadId: Long, read: Boolean) =
    withContext(Dispatchers.IO) {
      if (!DefaultSmsHelper.isDefaultSmsApp(context)) return@withContext
      try {
        val values =
          ContentValues().apply {
            put(Telephony.Sms.READ, if (read) 1 else 0)
            put(Telephony.Sms.SEEN, if (read) 1 else 0)
          }
        if (threadId > 0) {
          context.contentResolver.update(
            Telephony.Sms.CONTENT_URI,
            values,
            "${Telephony.Sms.THREAD_ID} = ?",
            arrayOf(threadId.toString()),
          )
        } else {
          context.contentResolver.update(
            Telephony.Sms.CONTENT_URI,
            values,
            "${Telephony.Sms.ADDRESS} = ?",
            arrayOf(address),
          )
        }
        refreshFromProvider()
      } catch (_: Throwable) {}
    }

  suspend fun deleteConversation(address: String, threadId: Long): Boolean =
    deleteConversations(listOf(address to threadId))

  suspend fun deleteConversations(targets: List<Pair<String, Long>>): Boolean =
    withContext(Dispatchers.IO) {
      if (targets.isEmpty()) return@withContext true
      targets.forEach { (address, threadId) ->
        localStatusDao.deleteForConversation(address, threadId)
        database?.messageReactionDao()?.deleteAllForAddress(Categorizer.matchKey(address))
      }
      if (!DefaultSmsHelper.isDefaultSmsApp(context)) {
        refreshFromProvider()
        return@withContext false
      }
      var allDeleted = true
      targets.forEach { (address, threadId) ->
        val deleted =
          try {
            if (threadId > 0) {
              context.contentResolver.delete(
                Uri.parse("content://sms/conversations/$threadId"),
                null,
                null,
              ) >= 0
            } else {
              context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.ADDRESS} = ?",
                arrayOf(address),
              ) >= 0
            }
          } catch (_: Throwable) {
            false
          }
        if (!deleted) allDeleted = false
      }
      refreshFromProvider()
      allDeleted
    }

  suspend fun deleteMessage(message: ChatMessage): Boolean =
    deleteMessages(listOf(message))

  suspend fun deleteMessages(messages: List<ChatMessage>): Boolean =
    withContext(Dispatchers.IO) {
      if (messages.isEmpty()) return@withContext true
      messages.forEach { message ->
        localStatusDao.deleteByKey(message.trackingKey)
        replyMetaDao.deleteByKey(message.trackingKey)
        replyMetaDao.deleteByKey("sms_${message.id}")
        database?.messageReactionDao()?.deleteForMessage(message.trackingKey, message.id)
      }
      val hasProviderRows = messages.any { it.id > 0 }
      if (!DefaultSmsHelper.isDefaultSmsApp(context) || !hasProviderRows) {
        refreshFromProvider()
        return@withContext !hasProviderRows
      }
      var allDeleted = true
      messages.filter { it.id > 0 }.forEach { message ->
        val deleted =
          try {
            context.contentResolver.delete(
              Telephony.Sms.CONTENT_URI,
              "${Telephony.Sms._ID} = ?",
              arrayOf(message.id.toString()),
            ) > 0
          } catch (_: Throwable) {
            false
          }
        if (!deleted) allDeleted = false
      }
      refreshFromProvider()
      allDeleted
    }

  suspend fun togglePin(address: String, threadId: Long) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      val existing = threadPrefDao.getByKey(key)
      threadPrefDao.upsert(
        (existing ?: ThreadPreferenceEntity(addressKey = key, threadId = threadId)).copy(
          isPinned = !(existing?.isPinned ?: false)
        )
      )
    }

  suspend fun setPin(address: String, threadId: Long, pinned: Boolean) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      val existing = threadPrefDao.getByKey(key)
      threadPrefDao.upsert(
        (existing ?: ThreadPreferenceEntity(addressKey = key, threadId = threadId)).copy(
          isPinned = pinned
        )
      )
    }

  suspend fun toggleMute(address: String, threadId: Long) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      val existing = threadPrefDao.getByKey(key)
      threadPrefDao.upsert(
        (existing ?: ThreadPreferenceEntity(addressKey = key, threadId = threadId)).copy(
          isMuted = !(existing?.isMuted ?: false)
        )
      )
    }

  suspend fun setMute(address: String, threadId: Long, muted: Boolean) =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(address)
      val existing = threadPrefDao.getByKey(key)
      threadPrefDao.upsert(
        (existing ?: ThreadPreferenceEntity(addressKey = key, threadId = threadId)).copy(
          isMuted = muted
        )
      )
    }

  suspend fun blockNumber(number: String, label: String = "") =
    withContext(Dispatchers.IO) {
      val key = Categorizer.matchKey(number)
      if (key.isBlank()) return@withContext
      blockedNumberDao.insert(
        BlockedNumberEntity(
          normalizedKey = key,
          displayNumber = number.trim(),
          label = label,
        )
      )
    }

  suspend fun unblockNumber(normalizedKey: String) =
    withContext(Dispatchers.IO) { blockedNumberDao.deleteByKey(normalizedKey) }

  suspend fun exportDeviceSmsSnapshot(): List<BackupSmsRecord> =
    withContext(Dispatchers.IO) {
      _providerMessages.value.map {
        BackupSmsRecord(
          address = it.address,
          body = it.body,
          timestamp = it.timestamp,
          type = it.type,
          read = it.isRead,
        )
      }
    }
}
