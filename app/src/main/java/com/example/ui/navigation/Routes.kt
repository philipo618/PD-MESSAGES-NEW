package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface PdRoute {
  @Serializable data object Splash : PdRoute

  @Serializable data object AppLockGate : PdRoute

  @Serializable data class MainTabs(val initialTab: Int = 0) : PdRoute

  @Serializable
  data class Conversation(
    val address: String,
    val threadId: Long = -1L,
    val initialDraft: String = "",
  ) : PdRoute

  @Serializable data class NewMessage(val initialDraft: String = "") : PdRoute

  @Serializable
  data class ShareTarget(
    val initialDraft: String = "",
    val previewTitle: String = "",
    val previewSubtitle: String = "",
    val notice: String = "",
  ) : PdRoute

  @Serializable data object CreateGroup : PdRoute

  @Serializable data class GroupConversation(val groupId: String) : PdRoute

  @Serializable data class GroupInfo(val groupId: String) : PdRoute

  @Serializable data object MultipleText : PdRoute

  @Serializable data object Themes : PdRoute

  @Serializable data object Customization : PdRoute

  @Serializable data object SmsSettings : PdRoute

  @Serializable data object NotificationSettings : PdRoute

  @Serializable data object CallSettings : PdRoute

  @Serializable data object BlockedNumbers : PdRoute

  @Serializable data object ScheduledSms : PdRoute

  @Serializable data object BackupRestore : PdRoute

  @Serializable data object AppLockSetup : PdRoute

  @Serializable data object About : PdRoute

  @Serializable data object HelpSupport : PdRoute

  @Serializable data object ApplicationUpdate : PdRoute

  @Serializable data object OfficialAnnouncements : PdRoute

  @Serializable data object AdminCenter : PdRoute
}
