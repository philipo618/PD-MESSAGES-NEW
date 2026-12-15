package com.example.telephony

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import com.example.domain.Categorizer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class IncomingSmsVisualEvent(
  val senderAddress: String,
  val normalizedKey: String,
  val timestamp: Long,
  val isMuted: Boolean,
  val isActiveChat: Boolean,
  val effectiveToneId: String = "",
  val effectiveCustomUri: String = "",
)

object ActiveChatTracker {

  private data class ActiveSession(
    val key: String,
    val token: Long,
  )

  private val sessionCounter = AtomicLong(0L)
  private val currentSession = AtomicReference<ActiveSession?>(null)
  private val isAppForeground = AtomicBoolean(false)
  private val _incomingEvents = MutableSharedFlow<IncomingSmsVisualEvent>(extraBufferCapacity = 16)
  val incomingEvents: SharedFlow<IncomingSmsVisualEvent> = _incomingEvents.asSharedFlow()

  fun setAppForeground(foreground: Boolean) {
    isAppForeground.set(foreground)
  }

  fun isAppInForeground(): Boolean = isAppForeground.get()

  fun setActiveChatAddress(address: String?): Long {
    val key = address?.takeIf { it.isNotBlank() }?.let(Categorizer::matchKey)
    if (key.isNullOrBlank()) {
      currentSession.set(null)
      return 0L
    }
    val token = sessionCounter.incrementAndGet()
    currentSession.set(ActiveSession(key = key, token = token))
    return token
  }

  fun setActiveGroupId(groupId: String?): Long {
    val cleanId = groupId?.trim().orEmpty()
    if (cleanId.isBlank()) {
      currentSession.set(null)
      return 0L
    }
    val token = sessionCounter.incrementAndGet()
    currentSession.set(ActiveSession(key = "group:$cleanId", token = token))
    return token
  }

  fun clearActiveChat() {
    currentSession.set(null)
  }

  fun clearActiveChatIfMatches(address: String?, token: Long? = null) {
    val expectedKey = address?.takeIf { it.isNotBlank() }?.let(Categorizer::matchKey) ?: return
    val current = currentSession.get() ?: return
    if (current.key == expectedKey && (token == null || token <= 0L || current.token == token)) {
      currentSession.compareAndSet(current, null)
    }
  }

  fun clearActiveGroupIfMatches(groupId: String?, token: Long? = null) {
    val cleanId = groupId?.trim().orEmpty()
    if (cleanId.isBlank()) return
    val expectedKey = "group:$cleanId"
    val current = currentSession.get() ?: return
    if (current.key == expectedKey && (token == null || token <= 0L || current.token == token)) {
      currentSession.compareAndSet(current, null)
    }
  }

  fun isChatActive(address: String): Boolean {
    if (!isAppForeground.get()) return false
    val active = currentSession.get()?.key ?: return false
    val targetKey = Categorizer.matchKey(address)
    return targetKey.isNotBlank() && active == targetKey
  }

  fun isGroupActive(groupId: String): Boolean {
    if (!isAppForeground.get()) return false
    val active = currentSession.get()?.key ?: return false
    val cleanId = groupId.trim()
    return cleanId.isNotBlank() && active == "group:$cleanId"
  }

  fun isDeviceScreenInteractiveAndUnlocked(context: Context): Boolean {
    val pm = runCatching { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
    if (pm != null && !pm.isInteractive) return false
    val km = runCatching { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }.getOrNull()
    if (km != null && km.isKeyguardLocked) return false
    return true
  }

  fun isConversationVisibleToUser(context: Context, address: String): Boolean =
    isChatActive(address) && isDeviceScreenInteractiveAndUnlocked(context)

  fun isGroupVisibleToUser(context: Context, groupId: String): Boolean =
    isGroupActive(groupId) && isDeviceScreenInteractiveAndUnlocked(context)

  fun emitIncomingSms(
    senderAddress: String,
    timestamp: Long,
    isMuted: Boolean,
    context: Context? = null,
    effectiveToneId: String = "",
    effectiveCustomUri: String = "",
  ) {
    val key = Categorizer.matchKey(senderAddress)
    val isActive =
      if (context != null) isConversationVisibleToUser(context, senderAddress)
      else isChatActive(senderAddress)
    _incomingEvents.tryEmit(
      IncomingSmsVisualEvent(
        senderAddress = senderAddress,
        normalizedKey = key,
        timestamp = timestamp,
        isMuted = isMuted,
        isActiveChat = isActive,
        effectiveToneId = effectiveToneId,
        effectiveCustomUri = effectiveCustomUri,
      )
    )
  }
}
