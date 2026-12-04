package com.example.telephony

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.example.PdMessagesApp
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles quick-respond-via-message requests (e.g., declining an incoming call with an SMS).
 */
class HeadlessSmsSendService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
      stopSelf(startId)
      return START_NOT_STICKY
    }

    val rawRecipient = intent.data?.schemeSpecificPart?.substringBefore("?")?.trim().orEmpty()
    val recipient = runCatching { android.net.Uri.decode(rawRecipient) }.getOrDefault(rawRecipient).trim()
    val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()

    if (recipient.isNotBlank() && body.isNotBlank()) {
      CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
          val app = applicationContext as? PdMessagesApp
          val db = app?.database ?: PdDatabase.getInstance(applicationContext)
          val prefs = (app?.preferencesRepository ?: PreferencesRepository(applicationContext)).preferencesFlow.first()
          val engine =
            app?.smsEngine
              ?: SmsEngine(
                context = applicationContext,
                simManager = SimManager(applicationContext),
                localStatusDao = db.localMessageStatusDao(),
                replyMetaDao = db.messageReplyMetaDao(),
              )
          engine.sendSms(
            recipient = recipient,
            rawBody = body,
            preferredSubId = prefs.defaultSubscriptionId,
            requestDeliveryReport = prefs.deliveryReportsEnabled,
          )
        } finally {
          stopSelf(startId)
        }
      }
    } else {
      stopSelf(startId)
    }

    return START_NOT_STICKY
  }
}
