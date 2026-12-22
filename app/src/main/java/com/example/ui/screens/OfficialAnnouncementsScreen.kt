package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.OfficialAnnouncementEntity
import com.example.official.OfficialFeedbackState
import com.example.official.OfficialReactionSummary
import com.example.official.OfficialReactionType
import com.example.official.OfficialSanitizer
import com.example.official.OfficialSyncStatus
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdSuccessGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficialAnnouncementsScreen(
  announcements: List<OfficialAnnouncementEntity>,
  syncStatus: OfficialSyncStatus,
  onBack: () -> Unit,
  onSyncNow: () -> Unit,
  onMarkRead: (String) -> Unit,
  onMarkAllRead: () -> Unit,
  onDeleteLocally: (String) -> Unit,
  onClearAllLocally: () -> Unit,
  onShowNotice: (String) -> Unit,
  channelDisplayName: String = "PD MESSAGES OFFICIAL",
  channelAvatarUrl: String = "",
  announcementReactions: Map<String, OfficialReactionSummary> = emptyMap(),
  feedbackState: OfficialFeedbackState = OfficialFeedbackState(),
  onReactToAnnouncement: (String, OfficialReactionType) -> Unit = { _, _ -> },
  onOpenFeedback: () -> Unit = {},
  onSubmitFeedback: (String, OfficialReactionType?, String, () -> Unit) -> Unit = { _, _, _, _ -> },
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val is24Hour = rememberIs24HourFormat()

  var confirmClearAll by remember { mutableStateOf(false) }
  var pendingDeleteItem by remember { mutableStateOf<OfficialAnnouncementEntity?>(null) }
  var showFeedbackDialog by remember { mutableStateOf(false) }

  LaunchedEffect(announcements.size) {
    if (announcements.any { !it.isRead }) {
      onMarkAllRead()
    }
  }

  val effectiveChannelName = channelDisplayName.ifBlank { "PD MESSAGES OFFICIAL" }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = effectiveChannelName,
      subtitle = "Verified App Announcements • Not Carrier SMS",
      onBack = onBack,
      actions = {
        IconButton(
          onClick = {
            showFeedbackDialog = true
            onOpenFeedback()
          },
          modifier = Modifier.testTag("official_feedback_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Feedback,
            contentDescription = "Send feedback",
            tint = theme.onHeader,
          )
        }
        IconButton(
          onClick = onSyncNow,
          enabled = !syncStatus.isSyncing,
          modifier = Modifier.testTag("official_sync_btn"),
        ) {
          if (syncStatus.isSyncing) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = theme.onHeader,
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh official announcements",
              tint = theme.onHeader,
            )
          }
        }
        if (announcements.isNotEmpty()) {
          IconButton(
            onClick = { confirmClearAll = true },
            modifier = Modifier.testTag("official_clear_all_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteSweep,
              contentDescription = "Clear local announcements",
              tint = theme.onHeader,
            )
          }
        }
      },
    )

    // Channel honesty & verified identity banner
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(14.dp),
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp)
          .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp)),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (channelAvatarUrl.isNotBlank()) {
          AsyncImage(
            model = channelAvatarUrl,
            contentDescription = effectiveChannelName,
            placeholder = painterResource(R.drawable.pd_messages_logo),
            error = painterResource(R.drawable.pd_messages_logo),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(CircleShape),
          )
        } else {
          Image(
            painter = painterResource(R.drawable.pd_messages_logo),
            contentDescription = effectiveChannelName,
            modifier = Modifier.size(40.dp).clip(CircleShape),
          )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Official Channel",
              fontWeight = FontWeight.Bold,
              fontSize = 13.5.sp,
              color = theme.textPrimary,
            )
            Icon(
              imageVector = Icons.Default.Verified,
              contentDescription = "Verified official channel",
              tint = theme.primary,
              modifier = Modifier.size(16.dp),
            )
          }
          Text(
            text =
              when {
                !syncStatus.isConfigured ->
                  "Official server URL is not configured yet. Messages are stored separately from your SIM SMS inbox."
                !syncStatus.lastError.isNullOrBlank() -> "Sync issue: ${syncStatus.lastError}"
                syncStatus.lastSyncMs > 0L ->
                  "Last synced ${PdDateFormatter.formatConversationTime(syncStatus.lastSyncMs, is24Hour)} • Separate from carrier SMS"
                else -> "Independent announcement feed • Separate from carrier SMS & Smart Update"
              },
            fontSize = 11.5.sp,
            color = if (!syncStatus.lastError.isNullOrBlank()) Color(0xFFDC2626) else theme.textSecondary,
          )
        }
      }
    }

    if (announcements.isEmpty()) {
      Box(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(28.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            modifier =
              Modifier.size(72.dp)
                .clip(CircleShape)
                .background(theme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Campaign,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(34.dp),
            )
          }
          Spacer(modifier = Modifier.height(14.dp))
          Text(
            text = "No official announcements",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = theme.textPrimary,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "Official updates, release notes, security notices, and support messages from PD MESSAGES appear here without touching your SIM SMS inbox.",
            fontSize = 12.5.sp,
            color = theme.textSecondary,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(16.dp))
          OutlinedButton(
            onClick = onSyncNow,
            enabled = !syncStatus.isSyncing,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("official_empty_sync_btn"),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Check for Announcements")
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(announcements, key = { it.id }) { item ->
          val safeActionUrl = remember(item.actionUrl) { OfficialSanitizer.sanitizeHttpsUrl(item.actionUrl) }
          val safeAttachmentUrl = remember(item.attachmentUrl) { OfficialSanitizer.sanitizeHttpsUrl(item.attachmentUrl) }
          val priorityColor =
            when (OfficialSanitizer.normalizePriority(item.priority)) {
              "URGENT" -> Color(0xFFDC2626)
              "HIGH" -> Color(0xFFF59E0B)
              "LOW" -> theme.textSecondary
              else -> theme.primary
            }

          Surface(
            color = theme.surface,
            shape = RoundedCornerShape(18.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(
                  width = if (item.isPinned) 1.5.dp else 1.dp,
                  color = if (item.isPinned) theme.primary.copy(alpha = 0.55f) else theme.cardBorder,
                  shape = RoundedCornerShape(18.dp),
                )
                .testTag("official_item_${item.id}"),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FlowRow(
                  modifier = Modifier.weight(1f),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  if (item.isPinned) {
                    Icon(
                      imageVector = Icons.Default.PushPin,
                      contentDescription = "Pinned",
                      tint = theme.primary,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                  Surface(
                    color = theme.primary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                  ) {
                    Text(
                      text = OfficialSanitizer.categoryLabel(item.category),
                      fontSize = 11.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = theme.primary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                  if (item.priority != "NORMAL") {
                    Surface(
                      color = priorityColor.copy(alpha = 0.14f),
                      shape = RoundedCornerShape(8.dp),
                    ) {
                      Text(
                        text = OfficialSanitizer.priorityLabel(item.priority),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = priorityColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                      )
                    }
                  }
                }
                IconButton(
                  onClick = { pendingDeleteItem = item },
                  modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("official_delete_${item.id}"),
                ) {
                  Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove announcement from this device",
                    tint = theme.textSecondary,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }

              Text(
                text = OfficialSanitizer.sanitizeText(item.title, 160),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = theme.textPrimary,
              )

              if (safeAttachmentUrl.isNotBlank()) {
                AsyncImage(
                  model = safeAttachmentUrl,
                  contentDescription = item.title,
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(170.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(theme.background),
                )
              }

              Text(
                text = OfficialSanitizer.sanitizeText(item.body, 4000),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = theme.textPrimary.copy(alpha = 0.92f),
              )

              if (safeActionUrl.isNotBlank()) {
                OutlinedButton(
                  onClick = {
                    onMarkRead(item.id)
                    runCatching {
                      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeActionUrl)))
                    }.onFailure {
                      onShowNotice("No app available to open this link.")
                    }
                  },
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("official_action_${item.id}"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(item.actionLabel.ifBlank { "Open Details" })
                }
              }

              AnnouncementReactionBar(
                announcementId = item.id,
                summary = announcementReactions[item.id],
                onReact = onReactToAnnouncement,
              )

              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text =
                    buildString {
                      append(PdDateFormatter.formatConversationTime(item.publishedAt, is24Hour))
                      if (item.editedAt != null && item.editedAt > item.publishedAt) {
                        append(" • Edited")
                      }
                    },
                  fontSize = 11.5.sp,
                  color = theme.textSecondary,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Icon(
                    imageVector = Icons.Default.DoneAll,
                    contentDescription = null,
                    tint = if (item.isRead) PdSuccessGreen else theme.textSecondary,
                    modifier = Modifier.size(14.dp),
                  )
                  Text(
                    text = if (item.isRead) "Read" else "New",
                    fontSize = 11.sp,
                    color = if (item.isRead) PdSuccessGreen else theme.primary,
                    fontWeight = FontWeight.Medium,
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  pendingDeleteItem?.let { item ->
    AlertDialog(
      onDismissRequest = { pendingDeleteItem = null },
      title = { Text("Remove on this device?") },
      text = {
        Text(
          "\"${item.title}\" will be removed from your device and will not reappear during future syncs. The server record stays intact."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteLocally(item.id)
            pendingDeleteItem = null
          },
          colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626)),
        ) {
          Text("Remove")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteItem = null }) { Text("Cancel") }
      },
    )
  }

  if (confirmClearAll) {
    AlertDialog(
      onDismissRequest = { confirmClearAll = false },
      title = { Text("Clear local official messages?") },
      text = {
        Text(
          "Removes all currently visible PD MESSAGES OFFICIAL announcements from this device. Removed messages will not reappear on future syncs; server records are unaffected."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onClearAllLocally()
            confirmClearAll = false
            onBack()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626)),
        ) {
          Text("Clear Local Copy")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
      },
    )
  }

  if (showFeedbackDialog) {
    OfficialFeedbackDialog(
      state = feedbackState,
      is24Hour = is24Hour,
      onDismiss = { showFeedbackDialog = false },
      onRefresh = onOpenFeedback,
      onSubmit = onSubmitFeedback,
    )
  }
}
