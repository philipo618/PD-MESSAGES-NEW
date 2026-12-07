package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.MessageTonePlayer
import com.example.domain.MessageReactionItem
import com.example.domain.ReactionProtocol
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed

/**
 * WhatsApp-style compact inline reaction badge attached cleanly to the lower edge corner of a
 * message bubble without replacing the bubble or covering message text.
 */
@Composable
fun InlineReactionBadge(
  reactions: List<MessageReactionItem>,
  isOutgoing: Boolean,
  messageKey: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (reactions.isEmpty()) return
  val theme = LocalPdTheme.current
  val anyByMe = remember(reactions) { reactions.any { it.reactedByMe } }
  val totalCount = remember(reactions) { reactions.sumOf { it.count } }
  val visibleItems = remember(reactions) { reactions.take(4) }
  val overflowCount = (reactions.size - visibleItems.size).coerceAtLeast(0)

  val badgeBg =
    if (anyByMe) {
      if (theme.isDark) theme.surface else theme.surface
    } else {
      theme.surface
    }
  val borderColor =
    if (anyByMe) theme.primary.copy(alpha = 0.65f) else theme.cardBorder

  val summaryDescription =
    remember(reactions, totalCount) {
      val emojisText = reactions.joinToString(", ") { "${it.emoji} ${it.count}" }
      "Reactions: $emojisText. Tap for details."
    }

  Surface(
    color = badgeBg.copy(alpha = 0.96f),
    shape = RoundedCornerShape(16.dp),
    shadowElevation = 3.dp,
    modifier =
      modifier
        .border(1.dp, borderColor, RoundedCornerShape(16.dp))
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .semantics { contentDescription = summaryDescription }
        .testTag("reaction_badge_$messageKey"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      visibleItems.forEach { reaction ->
        Text(
          text = reaction.emoji,
          fontSize = 13.5.sp,
          modifier = Modifier.testTag("reaction_emoji_item_${messageKey}_${reaction.emoji}"),
        )
      }
      if (overflowCount > 0) {
        Text(
          text = "+$overflowCount",
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = theme.textSecondary,
        )
      }
      if (totalCount > 1) {
        Text(
          text = totalCount.toString(),
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          color = if (anyByMe) theme.primary else theme.textPrimary,
          modifier = Modifier.padding(start = 1.dp),
        )
      }
    }
  }
}

/**
 * Floating Double-Border Horizontal Reaction Bar shown on long-press of a message bubble.
 */
@Composable
fun DoubleBorderReactionBar(
  quickEmojis: List<String>,
  currentReactions: List<MessageReactionItem>,
  onSelectEmoji: (String) -> Unit,
  onMoreClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val innerReactionBorderColor =
    if (theme.isDark) Color.White.copy(alpha = 0.48f) else theme.primary.copy(alpha = 0.36f)

  Surface(
    color = theme.surface.copy(alpha = 0.98f),
    shape = RoundedCornerShape(32.dp),
    shadowElevation = 10.dp,
    modifier =
      modifier
        .border(1.5.dp, theme.primary, RoundedCornerShape(32.dp))
        .padding(3.dp)
        .testTag("reaction_bar_double_border"),
  ) {
    Row(
      modifier =
        Modifier.clip(RoundedCornerShape(29.dp))
          .border(1.2.dp, innerReactionBorderColor, RoundedCornerShape(29.dp))
          .background(theme.surface)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      quickEmojis.forEachIndexed { idx, emoji ->
        val alreadyReacted = currentReactions.any { it.emoji == emoji && it.reactedByMe }
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(
                if (alreadyReacted) theme.primary.copy(alpha = 0.2f) else Color.Transparent
              )
              .border(
                width = if (alreadyReacted) 1.dp else 0.dp,
                color = if (alreadyReacted) theme.primary else Color.Transparent,
                shape = CircleShape,
              )
              .clickable {
                MessageTonePlayer.triggerReactionHaptic(context) {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onSelectEmoji(emoji)
              }
              .semantics {
                contentDescription =
                  if (alreadyReacted) "Remove $emoji reaction" else "React with $emoji"
              }
              .testTag("reaction_emoji_btn_$idx"),
          contentAlignment = Alignment.Center,
        ) {
          Text(text = emoji, fontSize = 20.sp)
        }
      }
      Box(
        modifier =
          Modifier.size(40.dp)
            .clip(CircleShape)
            .background(theme.primary.copy(alpha = 0.14f))
            .border(1.dp, theme.primary.copy(alpha = 0.45f), CircleShape)
            .clickable {
              MessageTonePlayer.triggerReactionHaptic(context) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              }
              onMoreClick()
            }
            .testTag("reaction_more_emojis_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = "More reaction emojis",
          tint = theme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

/**
 * Categorized extended Emoji Picker dialog opened via the '+' button on the reaction bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtendedReactionEmojiPickerDialog(
  recentReactionEmojisCsv: String,
  currentReactions: List<MessageReactionItem>,
  onSelectEmoji: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val recentList =
    remember(recentReactionEmojisCsv) {
      ReactionProtocol.parseRecentEmojisCsv(recentReactionEmojisCsv)
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(24.dp),
      shadowElevation = 10.dp,
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .widthIn(max = 400.dp)
          .border(1.5.dp, theme.primary.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
          .testTag("reaction_emoji_picker_dialog"),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(max = 460.dp)
            .padding(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Choose Reaction",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(36.dp),
          ) {
            Icon(
              Icons.Default.Close,
              contentDescription = "Close emoji picker",
              tint = theme.textSecondary,
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Column(
          modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Recent",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = theme.primary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            recentList.forEach { emoji ->
              val selected = currentReactions.any { it.emoji == emoji && it.reactedByMe }
              Box(
                modifier =
                  Modifier.size(46.dp)
                    .clip(CircleShape)
                    .background(if (selected) theme.primary.copy(alpha = 0.18f) else theme.background)
                    .border(
                      1.dp,
                      if (selected) theme.primary else theme.cardBorder,
                      CircleShape,
                    )
                    .clickable {
                      MessageTonePlayer.triggerReactionHaptic(context) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                      }
                      onSelectEmoji(emoji)
                    }
                    .semantics { contentDescription = "Pick $emoji" }
                    .testTag("picker_emoji_$emoji"),
                contentAlignment = Alignment.Center,
              ) {
                Text(text = emoji, fontSize = 22.sp)
              }
            }
          }

          ReactionProtocol.EXTENDED_EMOJI_CATEGORIES.forEach { (categoryName, categoryEmojis) ->
            Text(
              text = categoryName,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = theme.primary,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              categoryEmojis.forEach { emoji ->
                val selected = currentReactions.any { it.emoji == emoji && it.reactedByMe }
                Box(
                  modifier =
                    Modifier.size(46.dp)
                      .clip(CircleShape)
                      .background(if (selected) theme.primary.copy(alpha = 0.18f) else theme.background)
                      .border(
                        1.dp,
                        if (selected) theme.primary else theme.cardBorder,
                        CircleShape,
                      )
                      .clickable {
                        MessageTonePlayer.triggerReactionHaptic(context) {
                          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onSelectEmoji(emoji)
                      }
                      .semantics { contentDescription = "Pick $emoji" }
                      .testTag("picker_emoji_$emoji"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(text = emoji, fontSize = 22.sp)
                }
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Reaction Details dialog opened when tapping a bubble's inline reaction badge.
 * Shows every emoji, count, reactor names, and allows the user to remove their own reaction.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReactionDetailsDialog(
  reactions: List<MessageReactionItem>,
  onRemoveReaction: (emoji: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val totalCount = remember(reactions) { reactions.sumOf { it.count } }
  var selectedFilterEmoji by remember { mutableStateOf<String?>(null) }

  val filteredEntries =
    remember(reactions, selectedFilterEmoji) {
      val list =
        if (selectedFilterEmoji == null) reactions
        else reactions.filter { it.emoji == selectedFilterEmoji }
      list.flatMap { item ->
        item.reactorNames.map { reactor -> reactor to item.emoji }
      }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(22.dp),
      shadowElevation = 10.dp,
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 24.dp)
          .widthIn(max = 380.dp)
          .border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp))
          .testTag("reaction_details_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "$totalCount ${if (totalCount == 1) "Reaction" else "Reactions"}",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
          )
          IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Close reactions", tint = theme.textSecondary)
          }
        }

        if (reactions.size > 1) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val allActive = selectedFilterEmoji == null
            Surface(
              color = if (allActive) theme.primary.copy(alpha = 0.16f) else theme.background,
              shape = RoundedCornerShape(50),
              modifier =
                Modifier.border(
                    1.dp,
                    if (allActive) theme.primary else theme.cardBorder,
                    RoundedCornerShape(50),
                  )
                  .clip(RoundedCornerShape(50))
                  .clickable { selectedFilterEmoji = null },
            ) {
              Text(
                text = "All $totalCount",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (allActive) theme.primary else theme.textPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            reactions.forEach { item ->
              val active = selectedFilterEmoji == item.emoji
              Surface(
                color = if (active) theme.primary.copy(alpha = 0.16f) else theme.background,
                shape = RoundedCornerShape(50),
                modifier =
                  Modifier.border(
                      1.dp,
                      if (active) theme.primary else theme.cardBorder,
                      RoundedCornerShape(50),
                    )
                    .clip(RoundedCornerShape(50))
                    .clickable { selectedFilterEmoji = item.emoji },
              ) {
                Text(
                  text = "${item.emoji} ${item.count}",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = if (active) theme.primary else theme.textPrimary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }

        HorizontalDivider(color = theme.cardBorder)

        Column(
          modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          filteredEntries.forEach { (reactorName, emoji) ->
            val isMe = reactorName == "You"
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .then(
                    if (isMe) {
                      Modifier.clickable {
                        onRemoveReaction(emoji)
                        onDismiss()
                      }
                    } else {
                      Modifier
                    }
                  )
                  .padding(horizontal = 8.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = reactorName,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 14.sp,
                  color = theme.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (isMe) {
                  Text(
                    text = "Tap to remove reaction",
                    fontSize = 11.5.sp,
                    color = theme.textSecondary,
                  )
                }
              }
              Text(text = emoji, fontSize = 20.sp)
              if (isMe) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                  imageVector = Icons.Default.DeleteOutline,
                  contentDescription = "Remove reaction",
                  tint = PdDangerRed,
                  modifier = Modifier.size(18.dp).testTag("reaction_details_remove_btn"),
                )
              }
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Close") }
        }
      }
    }
  }
}
