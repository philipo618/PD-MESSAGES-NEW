package com.example.telephony

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.core.app.RemoteInput
import com.example.PdMessagesApp
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class NotificationActionReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(8_500L) {
          handleAction(appContext, intent)
        }
      } finally {
        pending.finish()
      }
    }
  }

  internal suspend fun handleAction(appContext: Context, intent: Intent) {
    val address = intent.getStringExtra(NotificationHelper.EXTRA_ADDRESS) ?: return
    val threadId = intent.getLongExtra(NotificationHelper.EXTRA_THREAD_ID, -1L)
    val senderTitle =
      intent.getStringExtra(NotificationHelper.EXTRA_SENDER_TITLE)?.takeIf { it.isNotBlank() }
        ?: address
    val previousPreview = intent.getStringExtra(NotificationHelper.EXTRA_MESSAGE_PREVIEW).orEmpty()
    val incomingSubId = intent.getIntExtra(SmsEngine.EXTRA_SUBSCRIPTION_ID, -1)
    val action = intent.action ?: return

    val appInstance = appContext as? PdMessagesApp
    val prefsRepo = appInstance?.preferencesRepository ?: PreferencesRepository(appContext)

    try {
      when (action) {
        NotificationHelper.ACTION_MARK_READ -> {
          markThreadRead(appContext, address, threadId)
          NotificationHelper.cancelConversationNotification(appContext, address)
          appInstance?.let { app ->
            runCatching { app.smsRepository.refreshFromProvider() }
          }
        }
        NotificationHelper.ACTION_QUICK_REPLY -> {
          val rawReply =
            RemoteInput.getResultsFromIntent(intent)
              ?.getCharSequence(NotificationHelper.KEY_QUICK_REPLY)
              ?.toString()
          val replyText = rawReply?.trim().orEmpty()
          val prefs = prefsRepo.preferencesFlow.first()

          if (replyText.isEmpty()) {
            // Re-post the notification silently (onlyAlertOnce=true) so Android clears the stuck
            // RemoteInput loading spinner without sending a blank message or discarding context.
            NotificationHelper.postIncomingSmsNotification(
              context = appContext,
              address = address,
              senderTitle = senderTitle,
              messagePreview = previousPreview.ifBlank { "Tap to open conversation or enter a reply." },
              threadId = threadId,
              showPreview = prefs.notificationShowPreview,
              vibrate = false,
              soundEnabled = false,
              subscriptionId = incomingSubId,
              onlyAlertOnce = true,
            )
            return
          }

          val db = appInstance?.database ?: PdDatabase.getInstance(appContext)
          val effectiveSubId =
            if (incomingSubId > 0) incomingSubId else prefs.defaultSubscriptionId
          val engine =
            appInstance?.smsEngine
              ?: SmsEngine(
                context = appContext,
                simManager = SimManager(appContext),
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
              (appContext as? PdMessagesApp)?.let { app ->
                runCatching { app.smsRepository.refreshFromProvider() }
              }
              NotificationHelper.postQuickReplySuccessNotification(
                context = appContext,
                address = address,
                senderTitle = senderTitle,
                previousIncomingPreview = previousPreview,
                threadId = threadId,
                replyText = replyText,
                subscriptionId = effectiveSubId,
              )
            }
            is SmsSendResult.Rejected -> {
              NotificationHelper.postQuickReplyFailureNotification(
                context = appContext,
                address = address,
                senderTitle = senderTitle,
                previousIncomingPreview = previousPreview,
                threadId = threadId,
                reason = result.reason,
                showPreview = prefs.notificationShowPreview,
                vibrate = prefs.notificationVibrate,
                subscriptionId = effectiveSubId,
              )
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
          senderTitle = senderTitle,
          previousIncomingPreview = previousPreview,
          threadId = threadId,
          reason = error.localizedMessage ?: "The reply could not be sent. Open the conversation and retry.",
          showPreview = prefs?.notificationShowPreview ?: false,
          vibrate = prefs?.notificationVibrate ?: true,
          subscriptionId = incomingSubId,
        )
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
