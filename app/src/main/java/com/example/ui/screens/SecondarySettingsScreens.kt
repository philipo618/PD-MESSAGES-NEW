package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.audio.SentToneOption
import com.example.data.local.BlockedNumberEntity
import com.example.data.local.FilteredMessageEntity
import com.example.data.local.UserPreferences
import com.example.domain.Categorizer
import com.example.security.AppLockManager
import com.example.telephony.NotificationHelper
import com.example.ui.components.EdgeLightingPattern
import com.example.ui.components.EdgeLightingStyle
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed
import com.example.ui.theme.PdSuccessGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationSettingsScreen(
  preferences: UserPreferences,
  hasNotificationPermission: Boolean,
  onBack: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onToggleNotificationSound: (Boolean) -> Unit = {},
  onTogglePreview: (Boolean) -> Unit,
  onToggleVibrate: (Boolean) -> Unit,
  onToggleSentSound: (Boolean) -> Unit,
  onToggleOutgoingHaptic: (Boolean) -> Unit = {},
  onToggleInChatIncomingSound: (Boolean) -> Unit,
  onSelectMessageToneStyle: (String) -> Unit = {},
  onSelectSentTone: (toneId: String, customUri: String?) -> Unit = { _, _ -> },
  onSelectReceivedTone: (toneId: String, customUri: String?) -> Unit = { _, _ -> },
  onRestoreDefaultSentTone: () -> Unit = {},
  onRestoreDefaultReceivedTone: () -> Unit = {},
  onSelectInChatReceivedTone: (toneId: String, customUri: String?) -> Unit = { _, _ -> },
  onSelectCustomInChatIncomingSound: (uri: String, label: String) -> Unit = { _, _ -> },
  onRestoreDefaultInChatReceivedTone: () -> Unit = {},
  onToggleEdgeLighting: (Boolean) -> Unit = {},
  onSelectEdgeLightingStyle: (String) -> Unit = {},
  onSelectEdgeLightingPattern: (String) -> Unit = {},
  onOpenCallSettings: () -> Unit = {},
  onPreviewEdgeLighting: () -> Unit = {},
  onSelectCustomIncomingSound: (uri: String, label: String) -> Unit = { _, _ -> },
  onToneNotice: (String) -> Unit = {},
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val activePreviewKey by MessageTonePlayer.activePreviewKey.collectAsStateWithLifecycle()

  val pickIncomingAudioLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val displayLabel = resolveAudioDisplayName(context, uri)
        onSelectCustomIncomingSound(uri.toString(), displayLabel)
      }
    }

  val pickInChatIncomingAudioLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val displayLabel = resolveAudioDisplayName(context, uri)
        onSelectCustomInChatIncomingSound(uri.toString(), displayLabel)
      }
    }

  DisposableEffect(Unit) {
    MessageTonePlayer.warmUp(context)
    onDispose {
      MessageTonePlayer.stopPlayback()
    }
  }

  val currentSentOption = remember(preferences.sentToneId) { SentToneOption.fromId(preferences.sentToneId) }
  val isCustomStorageIncoming =
    remember(preferences.receivedToneId) { ReceivedToneOption.isCustomStorage(preferences.receivedToneId) }
  val currentReceivedOption =
    remember(preferences.receivedToneId) { ReceivedToneOption.fromId(preferences.receivedToneId) }
  val activeReceivedToneId =
    if (isCustomStorageIncoming) ReceivedToneOption.CUSTOM_STORAGE_ID else currentReceivedOption.id
  val isCustomStorageInChat =
    remember(preferences.inChatReceivedToneId) { ReceivedToneOption.isCustomStorage(preferences.inChatReceivedToneId) }
  val currentInChatReceivedOption =
    remember(preferences.inChatReceivedToneId) { ReceivedToneOption.fromId(preferences.inChatReceivedToneId) }
  val activeInChatReceivedToneId =
    if (isCustomStorageInChat) ReceivedToneOption.CUSTOM_STORAGE_ID else currentInChatReceivedOption.id
  val currentEdgeStyle =
    remember(preferences.edgeLightingStyle) { EdgeLightingStyle.fromId(preferences.edgeLightingStyle) }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "Notifications & Tones", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Surface(
          color = theme.primary.copy(alpha = 0.1f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text(
              text = "Notification Permission Required",
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Android 13+ requires permission to show incoming SMS alerts.",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
              onClick = onRequestNotificationPermission,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            ) {
              Text("Grant Notification Permission", color = Color.White)
            }
          }
        }
      }

      // General Notification Alerts Card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          SettingsSwitchRow(
            title = "Incoming SMS Notifications",
            subtitle = "Messages are still received and saved even if notifications are off",
            checked = preferences.notificationsEnabled,
            onCheckedChange = onToggleNotifications,
            tag = "notif_enable_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Show Message Preview",
            subtitle = "Hide SMS text on lock screen when disabled for privacy",
            checked = preferences.notificationShowPreview,
            enabled = preferences.notificationsEnabled,
            onCheckedChange = onTogglePreview,
            tag = "notif_preview_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Notification Sound",
            subtitle = "Play sound for incoming notifications. When off, alerts stay visible and silent (vibration stays independent) while per-conversation sounds are preserved.",
            checked = preferences.notificationSoundEnabled,
            enabled = preferences.notificationsEnabled,
            onCheckedChange = onToggleNotificationSound,
            tag = "notif_sound_enable_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Vibrate on Incoming SMS",
            subtitle = "Haptic alert for new messages",
            checked = preferences.notificationVibrate,
            enabled = preferences.notificationsEnabled,
            onCheckedChange = onToggleVibrate,
            tag = "notif_vibrate_switch",
          )
        }
      }

      // Outgoing / Sent Message Sound & Instant Haptic Card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SettingsSwitchRow(
            title = "Outgoing / Sent Message Sound",
            subtitle = "Soft in-app confirmation tone when sending inside an open chat (subtle and shorter than incoming alerts)",
            checked = preferences.sentMessageSoundEnabled,
            onCheckedChange = onToggleSentSound,
            tag = "notif_sent_sound_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Instant Send Button Haptics",
            subtitle = "Short tactile feedback immediately when tapping Send",
            checked = preferences.outgoingHapticEnabled,
            onCheckedChange = onToggleOutgoingHaptic,
            tag = "outgoing_haptic_switch",
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Selected Outgoing Sound",
                fontSize = 11.5.sp,
                color = theme.primary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = currentSentOption.label,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
            }
            OutlinedButton(
              onClick = {
                MessageTonePlayer.previewSentTone(
                  context = context,
                  toneId = currentSentOption.id,
                )
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("preview_sent_tone_btn"),
            ) {
              val isPlayingCurrent = activePreviewKey == "sent:${currentSentOption.id}"
              Icon(
                imageVector = if (isPlayingCurrent) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (isPlayingCurrent) "Stop preview" else "Preview selected sent tone",
                tint = theme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (isPlayingCurrent) "Stop" else "Preview", color = theme.primary)
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SentToneOption.entries.forEach { option ->
              key(option.id) {
                val isSelected = currentSentOption == option
                val isPlaying = activePreviewKey == "sent:${option.id}"
                ToneOptionSelectorRow(
                  label = option.label,
                  description = option.description,
                  selected = isSelected,
                  isPlaying = isPlaying,
                  onSelect = {
                    onSelectSentTone(option.id, null)
                  },
                  onPreviewClick = {
                    MessageTonePlayer.previewSentTone(
                      context = context,
                      toneId = option.id,
                    )
                  },
                  rowTag = "sent_tone_chip_${option.id}",
                  previewTag = "preview_sent_tone_${option.id}",
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            OutlinedButton(
              onClick = {
                MessageTonePlayer.stopPlayback()
                onRestoreDefaultSentTone()
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("restore_default_sent_tone_btn"),
            ) {
              Text("Restore Default", color = theme.textPrimary, fontSize = 12.5.sp)
            }
          }
        }
      }

      // Outside-App Notification Sound Card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = "Outside-App Notification Sound",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              color = theme.textPrimary,
            )
            Text(
              text = "Played when you are in another app, outside the chat, or when the screen is off. Per-chat outside-app sounds override this.",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Selected Outside-App Sound",
                fontSize = 11.5.sp,
                color = theme.primary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (isCustomStorageIncoming) {
                    if (preferences.receivedToneCustomLabel.isNotBlank()) {
                      "${ReceivedToneOption.CUSTOM_STORAGE_LABEL} (${preferences.receivedToneCustomLabel})"
                    } else {
                      ReceivedToneOption.CUSTOM_STORAGE_LABEL
                    }
                  } else {
                    currentReceivedOption.label
                  },
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
            }
            OutlinedButton(
              onClick = {
                MessageTonePlayer.previewReceivedTone(
                  context = context,
                  toneId = activeReceivedToneId,
                  customUri = preferences.receivedToneCustomUri,
                  onErrorFallback = {
                    onToneNotice("Could not play chosen audio file. Falling back to Default Sound.")
                  },
                )
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("preview_received_tone_btn"),
            ) {
              val isPlayingCurrent = activePreviewKey == "received:$activeReceivedToneId"
              Icon(
                imageVector = if (isPlayingCurrent) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (isPlayingCurrent) "Stop preview" else "Preview selected incoming tone",
                tint = theme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (isPlayingCurrent) "Stop" else "Preview", color = theme.primary)
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReceivedToneOption.entries.forEach { option ->
              key(option.id) {
                val isSelected = !isCustomStorageIncoming && currentReceivedOption == option
                val isPlaying = activePreviewKey == "received:${option.id}"
                ToneOptionSelectorRow(
                  label = option.label,
                  description = option.description,
                  selected = isSelected,
                  isPlaying = isPlaying,
                  onSelect = {
                    onSelectReceivedTone(option.id, null)
                  },
                  onPreviewClick = {
                    MessageTonePlayer.previewReceivedTone(
                      context = context,
                      toneId = option.id,
                    )
                  },
                  rowTag = "received_tone_chip_${option.id}",
                  previewTag = "preview_received_tone_${option.id}",
                )
              }
            }

            // Custom Storage Option ("From storage") for Incoming SMS only
            key(ReceivedToneOption.CUSTOM_STORAGE_ID) {
              val customDescription =
                when {
                  preferences.receivedToneCustomLabel.isNotBlank() ->
                    "Selected audio: ${preferences.receivedToneCustomLabel}"
                  preferences.receivedToneCustomUri.isNotBlank() ->
                    "Storage audio file selected"
                  else -> "Pick an audio file from device storage"
                }
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToneOptionSelectorRow(
                  label = ReceivedToneOption.CUSTOM_STORAGE_LABEL,
                  description = customDescription,
                  selected = isCustomStorageIncoming,
                  isPlaying = activePreviewKey == "received:${ReceivedToneOption.CUSTOM_STORAGE_ID}",
                  onSelect = {
                    onSelectReceivedTone(
                      ReceivedToneOption.CUSTOM_STORAGE_ID,
                      preferences.receivedToneCustomUri.ifBlank { null },
                    )
                  },
                  onPreviewClick = {
                    if (preferences.receivedToneCustomUri.isBlank()) {
                      pickIncomingAudioLauncher.launch(arrayOf("audio/*"))
                    } else {
                      MessageTonePlayer.previewReceivedTone(
                        context = context,
                        toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
                        customUri = preferences.receivedToneCustomUri,
                        onErrorFallback = {
                          onToneNotice("Could not play chosen audio file. Falling back to Default Sound.")
                        },
                      )
                    }
                  },
                  rowTag = "received_tone_chip_${ReceivedToneOption.CUSTOM_STORAGE_ID}",
                  previewTag = "preview_received_tone_${ReceivedToneOption.CUSTOM_STORAGE_ID}",
                )
                OutlinedButton(
                  onClick = { pickIncomingAudioLauncher.launch(arrayOf("audio/*")) },
                  shape = RoundedCornerShape(12.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(start = 12.dp)
                      .testTag("choose_incoming_storage_sound_btn"),
                ) {
                  Text(
                    text =
                      if (preferences.receivedToneCustomLabel.isNotBlank()) {
                        "Change Audio File (${preferences.receivedToneCustomLabel})"
                      } else {
                        "Choose Audio File From Storage"
                      },
                    color = theme.primary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            OutlinedButton(
              onClick = {
                MessageTonePlayer.stopPlayback()
                onRestoreDefaultReceivedTone()
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("restore_default_received_tone_btn"),
            ) {
              Text("Restore Default", color = theme.textPrimary, fontSize = 12.5.sp)
            }
          }
        }
      }

      // Inside-Chat Incoming Sound Card (independent from Outside-App Notification Sound)
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SettingsSwitchRow(
            title = "In-Chat Incoming Sound",
            subtitle = "Soft sound played only while actively viewing a conversation. Completely separate from outside-app notifications above.",
            checked = preferences.inChatIncomingSoundEnabled,
            onCheckedChange = onToggleInChatIncomingSound,
            tag = "notif_chat_incoming_sound_switch",
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Selected Inside-Chat Sound",
                fontSize = 11.5.sp,
                color = theme.primary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (isCustomStorageInChat) {
                    if (preferences.inChatReceivedToneCustomLabel.isNotBlank()) {
                      "${ReceivedToneOption.CUSTOM_STORAGE_LABEL} (${preferences.inChatReceivedToneCustomLabel})"
                    } else {
                      ReceivedToneOption.CUSTOM_STORAGE_LABEL
                    }
                  } else {
                    currentInChatReceivedOption.label
                  },
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
            }
            OutlinedButton(
              onClick = {
                MessageTonePlayer.previewReceivedTone(
                  context = context,
                  toneId = activeInChatReceivedToneId,
                  customUri = preferences.inChatReceivedToneCustomUri,
                  previewKeyPrefix = "in_chat",
                  onErrorFallback = {
                    onToneNotice("Could not play chosen audio file. Falling back to Default Sound.")
                  },
                )
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("preview_in_chat_received_tone_btn"),
            ) {
              val isPlayingCurrent = activePreviewKey == "in_chat:$activeInChatReceivedToneId"
              Icon(
                imageVector = if (isPlayingCurrent) Icons.Default.Stop else Icons.Default.PlayArrow,
                contentDescription = if (isPlayingCurrent) "Stop preview" else "Preview selected in-chat tone",
                tint = theme.primary,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (isPlayingCurrent) "Stop" else "Preview", color = theme.primary)
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ReceivedToneOption.entries.forEach { option ->
              key("in_chat_${option.id}") {
                val isSelected = !isCustomStorageInChat && currentInChatReceivedOption == option
                val isPlaying = activePreviewKey == "in_chat:${option.id}"
                ToneOptionSelectorRow(
                  label = option.label,
                  description = option.description,
                  selected = isSelected,
                  isPlaying = isPlaying,
                  onSelect = { onSelectInChatReceivedTone(option.id, null) },
                  onPreviewClick = {
                    MessageTonePlayer.previewReceivedTone(
                      context = context,
                      toneId = option.id,
                      previewKeyPrefix = "in_chat",
                    )
                  },
                  rowTag = "in_chat_received_tone_chip_${option.id}",
                  previewTag = "preview_in_chat_received_tone_${option.id}",
                )
              }
            }

            key("in_chat_${ReceivedToneOption.CUSTOM_STORAGE_ID}") {
              val customDescription =
                when {
                  preferences.inChatReceivedToneCustomLabel.isNotBlank() ->
                    "Selected audio: ${preferences.inChatReceivedToneCustomLabel}"
                  preferences.inChatReceivedToneCustomUri.isNotBlank() ->
                    "Storage audio file selected"
                  else -> "Pick a soft audio file from device storage"
                }
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ToneOptionSelectorRow(
                  label = ReceivedToneOption.CUSTOM_STORAGE_LABEL,
                  description = customDescription,
                  selected = isCustomStorageInChat,
                  isPlaying = activePreviewKey == "in_chat:${ReceivedToneOption.CUSTOM_STORAGE_ID}",
                  onSelect = {
                    onSelectInChatReceivedTone(
                      ReceivedToneOption.CUSTOM_STORAGE_ID,
                      preferences.inChatReceivedToneCustomUri.ifBlank { null },
                    )
                  },
                  onPreviewClick = {
                    if (preferences.inChatReceivedToneCustomUri.isBlank()) {
                      pickInChatIncomingAudioLauncher.launch(arrayOf("audio/*"))
                    } else {
                      MessageTonePlayer.previewReceivedTone(
                        context = context,
                        toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
                        customUri = preferences.inChatReceivedToneCustomUri,
                        previewKeyPrefix = "in_chat",
                        onErrorFallback = {
                          onToneNotice("Could not play chosen audio file. Falling back to Default Sound.")
                        },
                      )
                    }
                  },
                  rowTag = "in_chat_received_tone_chip_${ReceivedToneOption.CUSTOM_STORAGE_ID}",
                  previewTag = "preview_in_chat_received_tone_${ReceivedToneOption.CUSTOM_STORAGE_ID}",
                )
                OutlinedButton(
                  onClick = { pickInChatIncomingAudioLauncher.launch(arrayOf("audio/*")) },
                  shape = RoundedCornerShape(12.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(start = 12.dp)
                      .testTag("choose_in_chat_storage_sound_btn"),
                ) {
                  Text(
                    text =
                      if (preferences.inChatReceivedToneCustomLabel.isNotBlank()) {
                        "Change In-Chat Audio (${preferences.inChatReceivedToneCustomLabel})"
                      } else {
                        "Choose In-Chat Audio File"
                      },
                    color = theme.primary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            OutlinedButton(
              onClick = {
                MessageTonePlayer.stopPlayback()
                onRestoreDefaultInChatReceivedTone()
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("restore_default_in_chat_received_tone_btn"),
            ) {
              Text("Restore Default", color = theme.textPrimary, fontSize = 12.5.sp)
            }
          }
        }
      }

      // Incoming SMS Edge Lighting Card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SettingsSwitchRow(
            title = "Incoming SMS Edge Lighting",
            subtitle = "Animated glowing perimeter light effect when a new SMS arrives",
            checked = preferences.edgeLightingEnabled,
            onCheckedChange = onToggleEdgeLighting,
            tag = "edge_lighting_switch",
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            EdgeLightingStyle.entries.forEach { style ->
              FilterChip(
                selected = currentEdgeStyle == style,
                onClick = { onSelectEdgeLightingStyle(style.id) },
                label = { Text(style.label, fontSize = 12.sp) },
                modifier = Modifier.testTag("edge_style_chip_${style.id}"),
              )
            }
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            EdgeLightingPattern.entries.forEach { pat ->
              FilterChip(
                selected = preferences.edgeLightingPatternId == pat.id,
                onClick = { onSelectEdgeLightingPattern(pat.id) },
                label = { Text(pat.label, fontSize = 12.sp) },
                modifier = Modifier.testTag("edge_pattern_chip_${pat.id}"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = onPreviewEdgeLighting,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).testTag("preview_edge_lighting_btn"),
            ) {
              Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Preview", color = theme.primary, fontSize = 12.5.sp)
            }
            OutlinedButton(
              onClick = onOpenCallSettings,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.weight(1f).testTag("open_call_edge_settings_btn"),
            ) {
              Text("Speed & Call Glow", color = theme.primary, fontSize = 12.5.sp, maxLines = 1)
            }
          }

          Text(
            text =
              "In-app Edge Lighting animates around the PD MESSAGES screen when open. When your screen is off or locked on Samsung / One UI devices (such as Galaxy S9+ Android 10), enable PD MESSAGES under Android Settings -> Display -> Edge screen -> Edge lighting -> Choose apps, and ensure Notification Importance is Alerting with Pop-up enabled.",
            fontSize = 11.5.sp,
            color = theme.textSecondary,
          )
        }
      }

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        OutlinedButton(
          onClick = {
            val channelIntent =
              Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, NotificationHelper.CHANNEL_INCOMING_SMS)
              }
            val openedChannel = runCatching { context.startActivity(channelIntent) }.isSuccess
            if (!openedChannel) {
              val appNotifIntent =
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                  putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
              runCatching { context.startActivity(appNotifIntent) }
            }
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("open_system_notification_channel_btn"),
        ) {
          Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = theme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("System Notification Sound & Channel Settings", color = theme.primary)
        }
      }
    }
  }
}

@Composable
private fun ToneOptionSelectorRow(
  label: String,
  description: String,
  selected: Boolean,
  isPlaying: Boolean,
  onSelect: () -> Unit,
  onPreviewClick: () -> Unit,
  rowTag: String,
  previewTag: String,
) {
  val theme = LocalPdTheme.current
  val containerColor =
    if (selected) theme.primary.copy(alpha = 0.09f) else theme.background.copy(alpha = 0.55f)
  val borderColor = if (selected) theme.primary else theme.cardBorder

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(containerColor)
        .border(if (selected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
        .clickable(onClick = onSelect)
        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp)
        .testTag(rowTag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
      contentDescription = if (selected) "Selected" else "Select $label",
      tint = if (selected) theme.primary else theme.textSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.width(10.dp))
    Column(modifier = Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = label,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
          fontSize = 13.5.sp,
          color = theme.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
          Surface(
            color = theme.primary.copy(alpha = 0.16f),
            shape = RoundedCornerShape(50),
          ) {
            Text(
              text = "Selected",
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
              color = theme.primary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }
      Text(
        text = description,
        fontSize = 11.5.sp,
        color = theme.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(
      onClick = onPreviewClick,
      modifier = Modifier.size(48.dp).testTag(previewTag),
    ) {
      Icon(
        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
        contentDescription = if (isPlaying) "Stop $label preview" else "Preview $label",
        tint = if (isPlaying) PdDangerRed else theme.primary,
      )
    }
  }
}

@Composable
fun BlockedNumbersScreen(
  blockedNumbers: List<BlockedNumberEntity>,
  filteredMessages: List<FilteredMessageEntity>,
  onBack: () -> Unit,
  onBlockNumber: (number: String, label: String) -> Unit,
  onUnblockNumber: (normalizedKey: String) -> Unit,
  onDeleteFilteredMessage: (Long) -> Unit,
  onClearFiltered: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val is24Hour = rememberIs24HourFormat()
  var selectedTab by remember { mutableIntStateOf(0) }
  var showAddDialog by remember { mutableStateOf(false) }
  var newNumber by remember { mutableStateOf("") }
  var newLabel by remember { mutableStateOf("") }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Blocked Numbers",
      onBack = onBack,
      actions = {
        IconButton(
          onClick = { showAddDialog = true },
          modifier = Modifier.testTag("add_blocked_number_btn"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Block a number", tint = theme.onHeader)
        }
      },
    )

    Surface(
      color = theme.primary.copy(alpha = 0.08f),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
      shape = RoundedCornerShape(12.dp),
    ) {
      Text(
        text =
          "Local Filter Notice: Numbers listed here are filtered locally inside PD MESSAGES (hidden from your inbox & muted from notifications). Carrier/network-level blocking is managed by your mobile operator.",
        fontSize = 11.5.sp,
        color = theme.textSecondary,
        modifier = Modifier.padding(12.dp),
      )
    }

    TabRow(selectedTabIndex = selectedTab, containerColor = theme.surface) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        text = { Text("Blocked (${blockedNumbers.size})") },
      )
      Tab(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        text = { Text("Filtered (${filteredMessages.size})") },
      )
    }

    if (selectedTab == 0) {
      if (blockedNumbers.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              Icons.Default.Block,
              contentDescription = null,
              tint = theme.textSecondary,
              modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("No blocked numbers", color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = { showAddDialog = true },
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            ) {
              Text("Add Number to Filter", color = Color.White)
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(blockedNumbers, key = { it.normalizedKey }) { entry ->
            Surface(
              color = theme.surface,
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp)),
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(entry.displayNumber, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                  if (entry.label.isNotBlank()) {
                    Text(entry.label, fontSize = 12.sp, color = theme.textSecondary)
                  }
                }
                TextButton(onClick = { onUnblockNumber(entry.normalizedKey) }) {
                  Text("Unblock", color = theme.primary)
                }
              }
            }
          }
        }
      }
    } else {
      if (filteredMessages.isEmpty()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Text("No locally filtered messages", color = theme.textSecondary)
        }
      } else {
        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(onClick = onClearFiltered) {
              Text("Clear All", color = PdDangerRed)
            }
          }
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredMessages, key = { it.id }) { msg ->
              Surface(
                color = theme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp)),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(msg.senderAddress, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                    Text(msg.body, fontSize = 13.sp, color = theme.textSecondary)
                    Text(
                      PdDateFormatter.formatFull(msg.timestamp, is24Hour),
                      fontSize = 11.sp,
                      color = theme.textSecondary,
                    )
                  }
                  IconButton(onClick = { onDeleteFilteredMessage(msg.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = PdDangerRed)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showAddDialog) {
    AlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text("Block Number Locally") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = newNumber,
            onValueChange = { newNumber = it },
            label = { Text("Phone number or sender ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("block_number_input"),
          )
          OutlinedTextField(
            value = newLabel,
            onValueChange = { newLabel = it },
            label = { Text("Note (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newNumber.isNotBlank()) {
              onBlockNumber(newNumber.trim(), newLabel.trim())
              newNumber = ""
              newLabel = ""
              showAddDialog = false
            }
          },
          enabled = Categorizer.isValidRecipient(newNumber) || newNumber.trim().length >= 3,
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Block", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun AppLockSetupScreen(
  preferences: UserPreferences,
  onBack: () -> Unit,
  onEnableWithPin: (String) -> Unit,
  onDisableAppLock: () -> Unit,
  onToggleBiometrics: (Boolean) -> Unit,
  onVerifyCurrentPin: (String) -> Boolean,
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val activity = context as? FragmentActivity
  var showSetPinDialog by remember { mutableStateOf(false) }
  var showVerifyToDisableDialog by remember { mutableStateOf(false) }
  var pin1 by remember { mutableStateOf("") }
  var pin2 by remember { mutableStateOf("") }
  var disablePinInput by remember { mutableStateOf("") }
  var pinError by remember { mutableStateOf<String?>(null) }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "Account & Privacy", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              Icons.Default.Lock,
              contentDescription = null,
              tint = if (preferences.appLockEnabled) PdSuccessGreen else theme.primary,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (preferences.appLockEnabled) "App Lock is Enabled" else "App Lock is Off",
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
              )
              Text(
                text =
                  "Your PIN is hashed locally using PBKDF2-SHA256 with a random 16-byte salt (never stored as plaintext).",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
              onClick = {
                pin1 = ""
                pin2 = ""
                pinError = null
                showSetPinDialog = true
              },
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.weight(1f).testTag("setup_pin_btn"),
            ) {
              Text(
                if (preferences.appLockEnabled) "Change PIN" else "Enable App Lock",
                color = Color.White,
              )
            }
            if (preferences.appLockEnabled) {
              OutlinedButton(
                onClick = {
                  if (
                    preferences.appLockUseBiometrics &&
                      activity != null &&
                      AppLockManager.canAuthenticateWithBiometricOrCredential(context)
                  ) {
                    AppLockManager.showBiometricPrompt(
                      activity = activity,
                      title = "Disable App Lock",
                      subtitle = "Authenticate to disable PD MESSAGES App Lock",
                      onSuccess = onDisableAppLock,
                      onError = { showVerifyToDisableDialog = true },
                    )
                  } else {
                    disablePinInput = ""
                    pinError = null
                    showVerifyToDisableDialog = true
                  }
                },
                modifier = Modifier.weight(1f).testTag("disable_app_lock_btn"),
              ) {
                Text("Disable", color = PdDangerRed)
              }
            }
          }
        }
      }

      if (preferences.appLockEnabled) {
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            SettingsSwitchRow(
              title = "Biometric & Device Unlock",
              subtitle = "Allow fingerprint, face, or device credential via BiometricPrompt",
              checked = preferences.appLockUseBiometrics,
              onCheckedChange = onToggleBiometrics,
              tag = "app_lock_biometrics_switch",
            )
          }
        }
      }
    }
  }

  if (showSetPinDialog) {
    AlertDialog(
      onDismissRequest = { showSetPinDialog = false },
      title = { Text("Set 4-Digit App Lock PIN") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = pin1,
            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin1 = it },
            label = { Text("Enter 4-digit PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("set_pin_input_1"),
          )
          OutlinedTextField(
            value = pin2,
            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin2 = it },
            label = { Text("Confirm 4-digit PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("set_pin_input_2"),
          )
          if (pinError != null) {
            Text(pinError!!, color = PdDangerRed, fontSize = 12.sp)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            when {
              pin1.length != 4 -> pinError = "PIN must be exactly 4 digits."
              pin1 != pin2 -> pinError = "PINs do not match."
              else -> {
                onEnableWithPin(pin1)
                showSetPinDialog = false
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          modifier = Modifier.testTag("confirm_set_pin_btn"),
        ) {
          Text("Save PIN", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showSetPinDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showVerifyToDisableDialog) {
    AlertDialog(
      onDismissRequest = { showVerifyToDisableDialog = false },
      title = { Text("Verify Current PIN") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = disablePinInput,
            onValueChange = {
              if (it.length <= 4 && it.all { c -> c.isDigit() }) disablePinInput = it
            },
            label = { Text("Current 4-digit PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          if (pinError != null) {
            Text(pinError!!, color = PdDangerRed, fontSize = 12.sp)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (onVerifyCurrentPin(disablePinInput)) {
              onDisableAppLock()
              showVerifyToDisableDialog = false
            } else {
              pinError = "Incorrect PIN."
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PdDangerRed),
        ) {
          Text("Disable Lock", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showVerifyToDisableDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun AboutScreen(
  onBack: () -> Unit,
  onCheckUpdates: () -> Unit = {},
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val installedVersion =
    remember(context) {
      runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
          ?.takeIf { it.isNotBlank() }
      }.getOrNull() ?: com.example.BuildConfig.VERSION_NAME
    }
  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "About PD MESSAGES", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(modifier = Modifier.height(12.dp))
      Image(
        painter = painterResource(id = R.drawable.pd_messages_logo),
        contentDescription = stringResource(R.string.app_name),
        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        modifier = Modifier.size(128.dp),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = theme.textPrimary,
      )
      Text(
        text = "Version $installedVersion (Native Android SMS)",
        style = MaterialTheme.typography.bodySmall,
        color = theme.textSecondary,
      )
      Spacer(modifier = Modifier.height(20.dp))
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Developer", fontSize = 12.sp, color = theme.textSecondary)
          Text(
            text = stringResource(R.string.developer_name),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = theme.textPrimary,
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          Text(
            text =
              "PD MESSAGES is a native offline-first Android SMS application built with Kotlin, Jetpack Compose, Android Telephony APIs, Room, and DataStore. Ordinary SMS messages use your SIM card and mobile operator network with zero cloud servers or message tracking.",
            fontSize = 13.sp,
            color = theme.textSecondary,
            lineHeight = 19.sp,
          )
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
      Button(
        onClick = onCheckUpdates,
        colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("about_check_updates_btn"),
      ) {
        Icon(Icons.Default.SystemUpdateAlt, contentDescription = null, tint = Color.White)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Check for App Updates", color = Color.White, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@Composable
fun HelpSupportScreen(onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "Help & Support", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      HelpCard(
        title = "Default SMS App Role",
        body =
          "Android allows only one Default SMS App at a time to write incoming SMS, delete threads, or mark messages read in the system SMS database. You can still compose and send SMS anytime, and promote PD MESSAGES to Default SMS in SMS Settings.",
      )
      HelpCard(
        title = "Swipe-to-Reply & SMS Protocol",
        body = stringResource(R.string.reply_protocol_disclaimer),
      )
      HelpCard(
        title = "Delivery Reports",
        body =
          "Sent (✓) means your SIM handed the SMS to your carrier. Delivered (✓✓) appears ONLY when your mobile carrier sends back a real delivery report. Some carriers or prepaid plans do not support SMS delivery reports.",
      )
      HelpCard(
        title = "Encrypted Local Backup",
        body =
          "Backups (.pdbak) are encrypted locally on your device using AES-256-GCM and a key derived from your passphrase via PBKDF2-SHA256. Keep your passphrase safe—it cannot be recovered if lost.",
      )
    }
  }
}

@Composable
private fun HelpCard(title: String, body: String) {
  val theme = LocalPdTheme.current
  Surface(
    color = theme.surface,
    shape = RoundedCornerShape(16.dp),
    modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Text(title, fontWeight = FontWeight.Bold, color = theme.textPrimary)
      Spacer(modifier = Modifier.height(6.dp))
      Text(body, fontSize = 13.sp, color = theme.textSecondary, lineHeight = 19.sp)
    }
  }
}

internal fun resolveAudioDisplayName(context: Context, uri: Uri): String {
  val queriedName =
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index >= 0) cursor.getString(index) else null
        } else {
          null
        }
      }
    }.getOrNull()
  val candidate = queriedName?.trim().takeUnless { it.isNullOrBlank() }
    ?: uri.lastPathSegment?.substringAfterLast('/')?.trim()
  return candidate?.takeIf { it.isNotBlank() } ?: "Selected audio file"
}
