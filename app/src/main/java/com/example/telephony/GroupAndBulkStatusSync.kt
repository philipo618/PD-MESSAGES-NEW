package com.example.telephony

import com.example.data.local.GroupMessageRecipientEntity
import com.example.data.local.PdDatabase
import com.example.domain.MessageStatus

/**
 * Keeps Group SMS per-recipient tracking and Multiple Text broadcast recipient rows in sync
 * whenever a real carrier callback (SmsStatusReceiver) or Telephony provider reconciliation
 * transitions a message trackingKey.
 */
object GroupAndBulkStatusSync {

  suspend fun propagateTrackingStatus(
    db: PdDatabase,
    trackingKey: String,
    status: MessageStatus,
    errorDetail: String? = null,
    deliveryTimestamp: Long? = null,
  ) {
    // 1. Update Group SMS recipient row if applicable
    val groupRecipDao = db.groupMessageRecipientDao()
    val existingGroupRecip = groupRecipDao.getByTrackingKey(trackingKey)
    if (existingGroupRecip != null) {
      val currentStatus = MessageStatus.fromStorage(existingGroupRecip.status)
      if (!shouldIgnoreTransition(currentStatus, status)) {
        groupRecipDao.updateByTrackingKey(
          trackingKey = trackingKey,
          status = status.name,
          errorDetail = errorDetail,
          deliveryTimestamp = deliveryTimestamp,
        )
        recomputeGroupMessageStatus(db, existingGroupRecip.messageId)
      }
    }

    // 2. Update Multiple Text recipient row if applicable
    val multiRecipDao = db.multipleTextRecipientDao()
    val existingMultiRecip = multiRecipDao.getByTrackingKey(trackingKey)
    if (existingMultiRecip != null) {
      val currentStatus = MessageStatus.fromStorage(existingMultiRecip.status)
      if (!shouldIgnoreTransition(currentStatus, status)) {
        multiRecipDao.updateByTrackingKey(
          trackingKey = trackingKey,
          status = status.name,
          errorDetail = errorDetail,
          deliveryTimestamp = deliveryTimestamp,
        )
      }
    }
  }

  private fun shouldIgnoreTransition(current: MessageStatus, next: MessageStatus): Boolean {
    if (current == MessageStatus.DELIVERED && next != MessageStatus.DELIVERED) return true
    if (current == MessageStatus.FAILED && next != MessageStatus.FAILED && next != MessageStatus.QUEUED && next != MessageStatus.SENDING) {
      return true
    }
    return false
  }

  suspend fun recomputeGroupMessageStatus(db: PdDatabase, messageId: String) {
    val msgDao = db.groupMessageDao()
    val recipDao = db.groupMessageRecipientDao()
    val msg = msgDao.getById(messageId) ?: return
    val recipients = recipDao.getForMessage(messageId)
    if (recipients.isEmpty()) return

    val computed = computeAggregateStatus(recipients)
    msgDao.updateOverallStatus(messageId, computed.first.name, computed.second)
  }

  fun computeAggregateStatus(
    recipients: List<GroupMessageRecipientEntity>,
  ): Pair<MessageStatus, String> {
    if (recipients.isEmpty()) return MessageStatus.SENT to ""
    val total = recipients.size
    var queued = 0
    var sending = 0
    var sent = 0
    var pending = 0
    var delivered = 0
    var failed = 0
    var unconfirmed = 0
    var cancelled = 0

    for (r in recipients) {
      when (r.status.uppercase()) {
        "QUEUED" -> queued++
        "SENDING" -> sending++
        "SENT" -> sent++
        "PENDING" -> pending++
        "DELIVERED" -> delivered++
        "FAILED" -> failed++
        "UNCONFIRMED", "DELIVERY_UNAVAILABLE" -> unconfirmed++
        "CANCELLED" -> cancelled++
      }
    }

    val activeRemaining = queued + sending
    val totalSentDisplay = sent + unconfirmed
    val noteParts = mutableListOf<String>()
    if (delivered > 0) noteParts.add("$delivered/$total delivered")
    if (totalSentDisplay > 0) noteParts.add("$totalSentDisplay sent")
    if (pending > 0) noteParts.add("$pending pending")
    if (failed > 0) noteParts.add("$failed failed")
    if (cancelled > 0) noteParts.add("$cancelled cancelled")
    if (activeRemaining > 0) noteParts.add("$activeRemaining queued")

    val overall =
      when {
        sending > 0 || (queued > 0 && queued < total) -> MessageStatus.SENDING
        queued == total -> MessageStatus.QUEUED
        delivered == total -> MessageStatus.DELIVERED
        failed == total -> MessageStatus.FAILED
        pending > 0 -> MessageStatus.PENDING
        sent > 0 || delivered > 0 -> MessageStatus.SENT
        unconfirmed > 0 -> MessageStatus.UNCONFIRMED
        failed > 0 -> MessageStatus.FAILED
        else -> MessageStatus.UNCONFIRMED
      }

    return overall to noteParts.joinToString(" • ")
  }
}
