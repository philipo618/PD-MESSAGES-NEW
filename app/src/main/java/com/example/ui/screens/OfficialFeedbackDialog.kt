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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.official.OfficialFeedbackParser
import com.example.official.OfficialFeedbackState
import com.example.official.OfficialReactionSummary
import com.example.official.OfficialReactionType
import com.example.ui.components.PdDateFormatter
import com.example.ui.theme.LocalPdTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnouncementReactionBar(
  announcementId: String,
  summary: OfficialReactionSummary?,
  onReact: (String, OfficialReactionType) -> Unit,
) {
  val theme = LocalPdTheme.current
  val myReaction = summary?.myReaction

  FlowRow(
    modifier = Modifier.fillMaxWidth().testTag("official_reactions_$announcementId"),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    OfficialReactionType.entries.forEach { rx ->
      val count = summary?.countFor(rx) ?: 0
      val isSelected = myReaction == rx.apiKey
      Surface(
        color = if (isSelected) theme.primary.copy(alpha = 0.22f) else theme.background.copy(alpha = 0.7f),
        shape = RoundedCornerShape(16.dp),
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .border(
              width = if (isSelected) 1.5.dp else 1.dp,
              color = if (isSelected) theme.primary else theme.cardBorder,
              shape = RoundedCornerShape(16.dp),
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable { onReact(announcementId, rx) }
            .testTag("official_rx_${announcementId}_${rx.apiKey}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Text(text = rx.emoji, fontSize = 13.sp)
          if (count > 0) {
            Text(
              text = count.toString(),
              fontSize = 11.5.sp,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              color = if (isSelected) theme.primary else theme.textSecondary,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OfficialFeedbackDialog(
  state: OfficialFeedbackState,
  is24Hour: Boolean,
  onDismiss: () -> Unit,
  onRefresh: () -> Unit,
  onSubmit: (authorLabel: String, reaction: OfficialReactionType?, comment: String, onSuccess: () -> Unit) -> Unit,
) {
  val theme = LocalPdTheme.current
  var authorLabel by remember { mutableStateOf("") }
  var selectedReaction by remember { mutableStateOf<OfficialReactionType?>(null) }
  var comment by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }
  var sentBanner by remember { mutableStateOf(false) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(22.dp),
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 24.dp)
          .border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp))
          .testTag("official_feedback_dialog"),
    ) {
      Column(
        modifier =
          Modifier.padding(16.dp)
            .heightIn(max = 620.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Feedback & Reactions",
              fontSize = 18.sp,
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )
            Text(
              text = "Share your thoughts with PD MESSAGES OFFICIAL",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }
          IconButton(onClick = onRefresh, enabled = !state.isLoading) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = "Refresh feedback",
              tint = theme.textSecondary,
            )
          }
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Close feedback dialog",
              tint = theme.textSecondary,
            )
          }
        }

        if (sentBanner) {
          Surface(
            color = Color(0xFF16A34A).copy(alpha = 0.14f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "Thank you! Your feedback was submitted.",
              color = Color(0xFF15803D),
              fontSize = 12.5.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        val err = localError ?: state.error
        if (!err.isNullOrBlank()) {
          Surface(
            color = Color(0xFFDC2626).copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = err,
              color = Color(0xFFDC2626),
              fontSize = 12.sp,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }

        Text(
          text = "Pick a reaction (optional)",
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
          color = theme.textSecondary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OfficialReactionType.entries.forEach { rx ->
            val selected = selectedReaction == rx
            Surface(
              color = if (selected) theme.primary.copy(alpha = 0.22f) else theme.background,
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) theme.primary else theme.cardBorder,
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { selectedReaction = if (selected) null else rx }
                  .testTag("feedback_rx_${rx.apiKey}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(text = rx.emoji, fontSize = 14.sp)
                Text(
                  text = rx.label,
                  fontSize = 12.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                  color = if (selected) theme.primary else theme.textPrimary,
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = authorLabel,
          onValueChange = {
            if (it.length <= OfficialFeedbackParser.MAX_FEEDBACK_AUTHOR_LENGTH) {
              authorLabel = it
            }
          },
          label = { Text("Your name (optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("feedback_author_input"),
        )

        OutlinedTextField(
          value = comment,
          onValueChange = {
            if (it.length <= OfficialFeedbackParser.MAX_FEEDBACK_COMMENT_LENGTH) {
              comment = it
              localError = null
              sentBanner = false
            }
          },
          label = { Text("Write feedback or suggestion") },
          minLines = 3,
          maxLines = 5,
          supportingText = {
            Text("${comment.length} / ${OfficialFeedbackParser.MAX_FEEDBACK_COMMENT_LENGTH}")
          },
          modifier = Modifier.fillMaxWidth().testTag("feedback_comment_input"),
        )

        Button(
          onClick = {
            if (comment.isBlank() && selectedReaction == null) {
              localError = "Choose a reaction or write a feedback comment."
              return@Button
            }
            localError = null
            sentBanner = false
            onSubmit(authorLabel, selectedReaction, comment) {
              comment = ""
              selectedReaction = null
              sentBanner = true
            }
          },
          enabled = !state.isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("feedback_submit_btn"),
        ) {
          if (state.isSubmitting) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = Color.White,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sending…", color = Color.White)
          } else {
            Text("Send Feedback", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }

        if (state.items.isNotEmpty() || state.isLoading) {
          Spacer(modifier = Modifier.height(4.dp))
          HorizontalDivider(color = theme.cardBorder)
          Text(
            text = "Recent Community Feedback (${state.summary.totalSubmissions})",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = theme.textPrimary,
          )
        }

        if (state.isLoading && state.items.isEmpty()) {
          Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = theme.primary)
          }
        } else {
          state.items.take(8).forEach { item ->
            val rxObj = OfficialReactionType.fromApiKey(item.reaction)
            Surface(
              color = theme.background.copy(alpha = 0.7f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp)),
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = item.authorLabel + (if (rxObj != null) "  ${rxObj.emoji}" else ""),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                  )
                  Text(
                    text = PdDateFormatter.formatConversationTime(item.createdAt, is24Hour),
                    fontSize = 10.5.sp,
                    color = theme.textSecondary,
                  )
                }
                if (item.comment.isNotBlank()) {
                  Text(
                    text = item.comment,
                    fontSize = 12.5.sp,
                    color = theme.textPrimary.copy(alpha = 0.9f),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
