package com.example.telephony

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.PdMessagesApp
import com.example.data.local.PdDatabase
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles incoming WAP_PUSH_DELIVER for MMS (required for Default SMS App role) and
 * alerts the user cleanly when an MMS push arrives so MMS threads stay visible.
 */
class MmsWapPushReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (action != "android.provider.Telephony.WAP_PUSH_DELIVER") return
    val mime = intent.type.orEmpty()
    if (!mime.equals("application/vnd.wap.mms-message", ignoreCase = true)) return

    val pending = goAsync()
    val appContext = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(8_500L) {
          val app = appContext as? PdMessagesApp
          val prefs =
            (app?.preferencesRepository ?: PreferencesRepository(appContext))
              .preferencesFlow
              .first()
          // Notify only when enabled; carrier MMSC download/parsing of binary WAP MMS PDUs
          // is handled by Android's MmsService when autoRetrieveMms / system MMS is active.
          if (prefs.notificationsEnabled) {
            val deliverySound = NotificationHelper.resolveNotificationSoundForDelivery(prefs, null)
            NotificationHelper.postIncomingSmsNotification(
              context = appContext,
              address = "mms_incoming",
              senderTitle = "New MMS Message",
              messagePreview =
                if (prefs.autoRetrieveMms) "Carrier MMS push received on device."
                else "MMS notification received (open your device MMS viewer to download).",
              threadId = -1L,
              showPreview = prefs.notificationShowPreview,
              vibrate = prefs.notificationVibrate,
              soundEnabled = deliverySound.soundEnabled,
              toneId = deliverySound.toneId,
              customToneUri = deliverySound.customUri,
            )
          }
          // Touch DB safely to ensure instance stays initialized if needed
          app?.database ?: PdDatabase.getInstance(appContext)
        }
      } finally {
        pending.finish()
      }
    }
  }
}
