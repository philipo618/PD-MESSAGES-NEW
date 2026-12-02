package com.example.telephony

import com.example.domain.Categorizer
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
)

object ActiveChatTracker {

  private val currentChatKey = AtomicReference<String?>(null)
  private val _incomingEvents = MutableSharedFlow<IncomingSmsVisualEvent>(extraBufferCapacity = 16)
  val incomingEvents: SharedFlow<IncomingSmsVisualEvent> = _incomingEvents.asSharedFlow()

  fun setActiveChatAddress(address: String?) {
    currentChatKey.set(address?.takeIf { it.isNotBlank() }?.let(Categorizer::matchKey))
  }

  fun setActiveGroupId(groupId: String?) {
    currentChatKey.set(groupId?.takeIf { it.isNotBlank() }?.let { "group:$it" })
  }

  fun clearActiveChat() {
    currentChatKey.set(null)
  }

  fun isChatActive(address: String): Boolean {
    val active = currentChatKey.get() ?: return false
    return active == Categorizer.matchKey(address)
  }

  fun emitIncomingSms(senderAddress: String, timestamp: Long, isMuted: Boolean) {
    val key = Categorizer.matchKey(senderAddress)
    val isActive = currentChatKey.get() == key
    _incomingEvents.tryEmit(
      IncomingSmsVisualEvent(
        senderAddress = senderAddress,
        normalizedKey = key,
        timestamp = timestamp,
        isMuted = isMuted,
        isActiveChat = isActive,
      )
    )
  }
}
