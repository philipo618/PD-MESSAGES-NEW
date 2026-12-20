package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.emoji.AnimatedEmojiCatalog
import com.example.emoji.NotoAnimatedEmoji
import com.example.ui.theme.LocalPdTheme

/**
 * Dual-section offline Emoji Picker inspired by modern messaging apps & Christmas Midnight mockup:
 * - "Animated Emojis" (with "New" badge) rendered offline from bundled Google Noto Lottie JSONs
 * - "Regular Emojis" Unicode grid (including holiday sequences not bundled as Lottie)
 * - Category filter tabs (Recent, All, Smileys, Hearts, Gestures, Holiday) + search
 * - Inserts standard Unicode text only — never Lottie JSON, never silent MMS conversion
 */
@Composable
fun EmojiPickerPanel(
  recentEmojisCsv: String,
  onSelectEmoji: (String) -> Unit,
  onBackspace: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val animatedEntries = remember(context) { AnimatedEmojiCatalog.allEntries(context) }
  val recentList = remember(recentEmojisCsv) { AnimatedEmojiCatalog.parseRecentCsv(recentEmojisCsv) }

  var searchQuery by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf("All") }
  var showAllRegular by remember { mutableStateOf(false) }

  val filteredAnimated by remember(animatedEntries, searchQuery, selectedCategory, recentList) {
    derivedStateOf {
      AnimatedEmojiCatalog.searchAnimated(
        entries = animatedEntries,
        query = searchQuery,
        category = selectedCategory,
        recentEmojis = recentList,
      )
    }
  }
  val filteredRegular by remember(searchQuery) {
    derivedStateOf { AnimatedEmojiCatalog.searchRegular(searchQuery) }
  }

  val gridState = rememberLazyGridState()
  val isGridScrolling by remember { derivedStateOf { gridState.isScrollInProgress } }

  Surface(
    color = if (theme.isFestiveChristmas) Color(0xFF061E11) else theme.surface,
    modifier =
      modifier
        .fillMaxWidth()
        .border(1.dp, theme.cardBorder)
        .testTag("emoji_picker_panel"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
      // Top Category Tabs + Backspace + Close
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AnimatedEmojiCatalog.CATEGORIES.forEach { category ->
            val selected = !showAllRegular && selectedCategory == category
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    when {
                      selected && theme.isFestiveChristmas -> theme.primary.copy(alpha = 0.28f)
                      selected -> theme.primary.copy(alpha = 0.18f)
                      else -> Color.Transparent
                    }
                  )
                  .border(
                    width = if (selected) 1.dp else 0.dp,
                    color =
                      if (selected) {
                        if (theme.isFestiveChristmas) theme.highlightGold.copy(alpha = 0.65f)
                        else theme.primary.copy(alpha = 0.55f)
                      } else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                  )
                  .clickable {
                    showAllRegular = false
                    selectedCategory = category
                  }
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("emoji_cat_${category.lowercase()}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = category,
                color = if (selected) theme.textPrimary else theme.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }
        IconButton(
          onClick = onBackspace,
          modifier = Modifier.testTag("emoji_picker_backspace"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "Delete last character",
            tint = theme.textSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
        IconButton(
          onClick = onClose,
          modifier = Modifier.testTag("emoji_picker_close"),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close emoji picker",
            tint = theme.textSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      // Search Input
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = { Text("Search emojis (heart, gift, joy…)", fontSize = 12.5.sp, color = theme.textSecondary) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(onClick = { searchQuery = "" }) {
              Icon(Icons.Default.Close, contentDescription = "Clear emoji search", tint = theme.textSecondary, modifier = Modifier.size(16.dp))
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = if (theme.isFestiveChristmas) theme.highlightGold else theme.primary,
            unfocusedBorderColor = theme.cardBorder,
            focusedTextColor = theme.textPrimary,
            unfocusedTextColor = theme.textPrimary,
            cursorColor = theme.primary,
          ),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("emoji_picker_search"),
      )

      if (!showAllRegular) {
        // Section 1: Animated Emojis [New]
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Animated Emojis",
            color = theme.textPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(6.dp))
                .background(if (theme.isFestiveChristmas) Color(0xFFDC2626) else theme.primary)
                .padding(horizontal = 6.dp, vertical = 1.dp)
          ) {
            Text(
              text = "New",
              color = Color.White,
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(modifier = Modifier.weight(1f))
          Text(
            text = "${filteredAnimated.size} offline",
            color = theme.textSecondary,
            fontSize = 11.sp,
          )
        }

        if (filteredAnimated.isEmpty()) {
          Text(
            text = "No animated emoji matched \"$searchQuery\". Try Regular Emojis below.",
            color = theme.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          )
        } else {
          LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(152.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredAnimated, key = { it.codepoints }) { entry ->
              val tileBg =
                if (theme.isFestiveChristmas) Color(0xFF0E331F)
                else theme.background
              val tileBorder =
                if (theme.isFestiveChristmas) Color(0xFF1E5637)
                else theme.cardBorder
              Box(
                modifier =
                  Modifier.minimumInteractiveComponentSize()
                    .height(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tileBg)
                    .border(1.dp, tileBorder, RoundedCornerShape(14.dp))
                    .clickable { onSelectEmoji(entry.emoji) }
                    .semantics { contentDescription = "Insert ${entry.name.replace('_', ' ')} emoji" }
                    .testTag("picker_animated_${entry.codepoints}"),
                contentAlignment = Alignment.Center,
              ) {
                NotoAnimatedEmoji(
                  emoji = entry.emoji,
                  size = 44.dp,
                  isPlaying = !isGridScrolling,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(
        color = theme.cardBorder.copy(alpha = 0.6f),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
      )

      // Section 2: Regular Emojis
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Regular Emojis",
          color = theme.textPrimary,
          fontWeight = FontWeight.Bold,
          fontSize = 13.sp,
          modifier = Modifier.weight(1f),
        )
        Box(
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(8.dp))
              .clickable { showAllRegular = !showAllRegular }
              .padding(horizontal = 8.dp, vertical = 4.dp)
              .testTag("emoji_toggle_all_regular"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (showAllRegular) "Show Animated" else "View All",
            color = if (theme.isFestiveChristmas) theme.highlightGold else theme.primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (showAllRegular) {
        LazyVerticalGrid(
          columns = GridCells.Fixed(7),
          modifier = Modifier.fillMaxWidth().height(176.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          items(filteredRegular, key = { it }) { emoji ->
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .clip(CircleShape)
                  .clickable { onSelectEmoji(emoji) }
                  .semantics { contentDescription = "Insert emoji $emoji" }
                  .padding(4.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(text = emoji, fontSize = 24.sp)
            }
          }
        }
      } else {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 10.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          filteredRegular.take(24).forEach { emoji ->
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .clip(CircleShape)
                  .clickable { onSelectEmoji(emoji) }
                  .semantics { contentDescription = "Insert emoji $emoji" }
                  .padding(6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(text = emoji, fontSize = 24.sp)
            }
          }
        }
      }

      // Clear honesty note: SMS remains standard Unicode text
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Sent as standard Unicode SMS text • Offline animations inside PD MESSAGES",
          color = theme.textSecondary,
          fontSize = 10.5.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
