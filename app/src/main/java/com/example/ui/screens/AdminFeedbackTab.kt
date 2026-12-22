package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.official.AdminFeedbackItem
import com.example.official.AdminFeedbackState
import com.example.official.OfficialReactionType
import com.example.ui.components.PdDateFormatter
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdSuccessGreen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminFeedbackManagementSection(
  state: AdminFeedbackState,
  is24Hour: Boolean,
  onFilterAndRefresh: (statusFilter: String, reactionFilter: String, searchQuery: String) -> Unit,
  onToggleReviewed: (id: String, reviewed: Boolean) -> Unit,
  onDelete: (id: String) -> Unit,
) {
  val theme = LocalPdTheme.current
  var statusFilter by remember { mutableStateOf("all") }
  var reactionFilter by remember { mutableStateOf("all") }
  var searchQuery by remember { mutableStateOf("") }
  var pendingDelete by remember { mutableStateOf<AdminFeedbackItem?>(null) }

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    // Aggregate Stats
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Feedback Summary",
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            color = theme.textPrimary,
          )
          if (state.stats.sentiment.isNotBlank()) {
            Surface(
              color = theme.primary.copy(alpha = 0.14f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = state.stats.sentiment,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          FeedbackStatMini("Total", state.stats.totalSubmissions.toString(), theme.textPrimary)
          FeedbackStatMini("Pending", state.stats.pendingReview.toString(), Color(0xFFF59E0B))
          FeedbackStatMini("Reviewed", state.stats.reviewedCount.toString(), PdSuccessGreen)
          FeedbackStatMini("Reactions", state.stats.totalReactions.toString(), theme.primary)
        }
      }
    }

    // Filters & Search
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search feedback") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("admin_fb_search_input"),
          )
          IconButton(
            onClick = { onFilterAndRefresh(statusFilter, reactionFilter, searchQuery) },
            enabled = !state.isLoading,
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("admin_fb_refresh_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh feedback list",
              tint = theme.primary,
            )
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf("all" to "All", "pending" to "Pending", "reviewed" to "Reviewed").forEach { (key, label) ->
            FilterChip(
              selected = statusFilter == key,
              onClick = {
                statusFilter = key
                onFilterAndRefresh(key, reactionFilter, searchQuery)
              },
              label = { Text(label, fontSize = 12.sp) },
              modifier = Modifier.testTag("admin_fb_status_$key"),
            )
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          FilterChip(
            selected = reactionFilter == "all",
            onClick = {
              reactionFilter = "all"
              onFilterAndRefresh(statusFilter, "all", searchQuery)
            },
            label = { Text("All", fontSize = 12.sp) },
          )
          OfficialReactionType.entries.forEach { rx ->
            FilterChip(
              selected = reactionFilter == rx.apiKey,
              onClick = {
                reactionFilter = rx.apiKey
                onFilterAndRefresh(statusFilter, rx.apiKey, searchQuery)
              },
              label = { Text(rx.emoji, fontSize = 13.sp) },
            )
          }
          FilterChip(
            selected = reactionFilter == "comment_only",
            onClick = {
              reactionFilter = "comment_only"
              onFilterAndRefresh(statusFilter, "comment_only", searchQuery)
            },
            label = { Text("Comments", fontSize = 12.sp) },
          )
        }
      }
    }

    if (!state.error.isNullOrBlank()) {
      Surface(
        color = Color(0xFFDC2626).copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = state.error,
          color = Color(0xFFDC2626),
          fontSize = 12.5.sp,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    if (state.isLoading && state.items.isEmpty()) {
      Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = theme.primary)
      }
    } else if (state.items.isEmpty()) {
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Text(
          text = "No feedback entries match the current filters.",
          color = theme.textSecondary,
          fontSize = 13.sp,
          modifier = Modifier.padding(20.dp),
        )
      }
    } else {
      state.items.forEach { item ->
        val isBusy = state.busyItemId == item.id
        val rxObj = OfficialReactionType.fromApiKey(item.reaction)
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(
                width = if (item.isReviewed) 1.dp else 1.5.dp,
                color = if (item.isReviewed) theme.cardBorder else theme.primary.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp),
              )
              .testTag("admin_fb_item_${item.id}"),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = item.authorLabel,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.5.sp,
                  color = theme.textPrimary,
                )
                if (rxObj != null) {
                  Text(text = rxObj.emoji, fontSize = 15.sp)
                }
              }
              Surface(
                color = if (item.isReviewed) PdSuccessGreen.copy(alpha = 0.14f) else Color(0xFFF59E0B).copy(alpha = 0.14f),
                shape = RoundedCornerShape(8.dp),
              ) {
                Text(
                  text = if (item.isReviewed) "Reviewed" else "Pending",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (item.isReviewed) PdSuccessGreen else Color(0xFFD97706),
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }

            if (item.comment.isNotBlank()) {
              Text(
                text = item.comment,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                color = theme.textPrimary,
              )
            } else if (rxObj != null) {
              Text(
                text = "Reaction only: ${rxObj.emoji} ${rxObj.label}",
                fontSize = 12.5.sp,
                color = theme.textSecondary,
              )
            }

            if (item.reactions.total > 0) {
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OfficialReactionType.entries.forEach { rx ->
                  val count = item.reactions.countFor(rx)
                  if (count > 0) {
                    Text(
                      text = "${rx.emoji} $count",
                      fontSize = 11.5.sp,
                      color = theme.textSecondary,
                    )
                  }
                }
              }
            }

            Text(
              text = PdDateFormatter.formatConversationTime(item.createdAt, is24Hour),
              fontSize = 11.sp,
              color = theme.textSecondary,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedButton(
                onClick = { onToggleReviewed(item.id, !item.isReviewed) },
                enabled = !isBusy,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("admin_fb_review_${item.id}"),
              ) {
                if (isBusy) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                  Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (item.isReviewed) theme.textSecondary else PdSuccessGreen,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(if (item.isReviewed) "Mark Pending" else "Mark Reviewed")
                }
              }

              IconButton(
                onClick = { pendingDelete = item },
                enabled = !isBusy,
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("admin_fb_delete_${item.id}"),
              ) {
                Icon(
                  imageVector = Icons.Default.DeleteOutline,
                  contentDescription = "Delete feedback",
                  tint = Color(0xFFDC2626),
                )
              }
            }
          }
        }
      }
    }
  }

  pendingDelete?.let { item ->
    AlertDialog(
      onDismissRequest = { pendingDelete = null },
      title = { Text("Delete feedback?") },
      text = {
        Text(
          "Delete feedback from \"${item.authorLabel}\"? This removes it permanently from the server database."
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDelete(item.id)
            pendingDelete = null
          },
          colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626)),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun FeedbackStatMini(label: String, value: String, color: Color) {
  val theme = LocalPdTheme.current
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(text = value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = color)
    Text(text = label, fontSize = 11.sp, color = theme.textSecondary)
  }
}

@Composable
fun AdminSectionTabButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalPdTheme.current
  Box(
    modifier =
      modifier
        .defaultMinSize(minHeight = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected) theme.primary else theme.surface)
        .border(
          width = 1.dp,
          color = if (selected) theme.primary else theme.cardBorder,
          shape = RoundedCornerShape(12.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = if (selected) Color.White else theme.textPrimary,
      maxLines = 1,
    )
  }
}
