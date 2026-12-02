package com.example.telephony

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.core.app.RemoteInput
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
class NotificationActionReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val address = intent.getStringExtra(NotificationHelper.EXTRA_ADDRESS) ?: return
    val threadId = intent.getLongExtra(NotificationHelper.EXTRA_THREAD_ID, -1L)
    val action = intent.action ?: return
    val appContext = context.applicationContext
    val pending = goAsync()

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        when (action) {
          NotificationHelper.ACTION_MARK_READ -> {
            markThreadRead(appContext, address, threadId)
            NotificationHelper.cancelConversationNotification(appContext, address)
          }
          NotificationHelper.ACTION_QUICK_REPLY -> {
            val replyText =
              RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(NotificationHelper.KEY_QUICK_REPLY)
                ?.toString()
                ?.trim()
                .orEmpty()
            if (replyText.isNotEmpty()) {
              val db = PdDatabase.getInstance(appContext)
              val simManager = SimManager(appContext)
              val prefs = PreferencesRepository(appContext).preferencesFlow.first()
              val incomingSubId = intent.getIntExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, -1)
              val effectiveSubId =
                if (incomingSubId > 0) incomingSubId else prefs.defaultSubscriptionId
              val engine =
                SmsEngine(
                  context = appContext,
                  simManager = simManager,
                  localStatusDao = db.localMessageStatusDao(),
                  replyMetaDao = db.messageReplyMetaDao(),
                )
              when (
                val result =
                  engine.sendSms(
                    recipient = address,
                    rawBody = replyText,
                    preferredSubId = effectiveSubId,
                    requestDeliveryReport = prefs.deliveryReportsEnabled,
                  )
              ) {
                is SmsSendResult.Dispatched -> {
                  markThreadRead(appContext, address, threadId)
                  NotificationHelper.postQuickReplySuccessNotification(
                    context = appContext,
                    address = address,
                    threadId = threadId,
                    replyText = replyText,
                  )
                }
                is SmsSendResult.Rejected -> {
                  NotificationHelper.postQuickReplyFailureNotification(
                    context = appContext,
                    address = address,
                    threadId = threadId,
                    reason = result.reason,
                    showPreview = prefs.notificationShowPreview,
                    vibrate = prefs.notificationVibrate,
                  )
                }
              }
            }
          }
        }
      } catch (error: Throwable) {
        if (action == NotificationHelper.ACTION_QUICK_REPLY) {
          val prefs = runCatching { PreferencesRepository(appContext).preferencesFlow.first() }.getOrNull()
          NotificationHelper.postQuickReplyFailureNotification(
            context = appContext,
            address = address,
            threadId = threadId,
            reason = error.localizedMessage ?: "The reply could not be sent. Open the conversation and retry.",
            showPreview = prefs?.notificationShowPreview ?: false,
            vibrate = prefs?.notificationVibrate ?: true,
          )
        }
      } finally {
        pending.finish()
      }
    }
  }

  private fun markThreadRead(context: Context, address: String, threadId: Long) {
    if (!DefaultSmsHelper.isDefaultSmsApp(context)) return
    try {
      val values =
        ContentValues().apply {
          put(Telephony.Sms.READ, 1)
          put(Telephony.Sms.SEEN, 1)
        }
      if (threadId > 0) {
        context.contentResolver.update(
          Telephony.Sms.CONTENT_URI,
          values,
          "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
          arrayOf(threadId.toString()),
        )
      } else {
        context.contentResolver.update(
          Telephony.Sms.CONTENT_URI,
          values,
          "${Telephony.Sms.ADDRESS} = ? AND ${Telephony.Sms.READ} = 0",
          arrayOf(address),
        )
      }
    } catch (_: Throwable) {}
  }
}
