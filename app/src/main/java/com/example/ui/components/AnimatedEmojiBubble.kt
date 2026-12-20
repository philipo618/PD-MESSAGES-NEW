package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalPdTheme

object EmojiMessageDetector {

  /**
   * Parses [text] into individual Unicode emoji grapheme clusters if and only if:
   * - All non-whitespace content consists strictly of emoji clusters (no letters, digits, or text)
   * - There are between 1 and 3 emoji clusters
   *
   * Returns null for mixed text+emoji, empty strings, pure punctuation, or 4+ emojis.
   */
  fun parseStandaloneEmojis(text: String): List<String>? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null

    val clusters = mutableListOf<String>()
    var i = 0
    val len = trimmed.length

    while (i < len) {
      val cp = trimmed.codePointAt(i)
      if (Character.isWhitespace(cp)) {
        i += Character.charCount(cp)
        continue
      }

      // Check for keycap sequence: [#*0-9] + optional FE0F + 20E3
      if (isKeycapStarter(cp)) {
        val start = i
        var j = i + Character.charCount(cp)
        if (j < len && trimmed.codePointAt(j) == 0xFE0F) {
          j += 1
        }
        if (j < len && trimmed.codePointAt(j) == 0x20E3) {
          j += 1
          clusters.add(trimmed.substring(start, j))
          i = j
          continue
        }
        return null
      }

      // Check for regional indicator flag pair (2 regional indicators)
      if (isRegionalIndicator(cp)) {
        val start = i
        val firstAdvance = Character.charCount(cp)
        val nextIdx = i + firstAdvance
        if (nextIdx < len && isRegionalIndicator(trimmed.codePointAt(nextIdx))) {
          val end = nextIdx + Character.charCount(trimmed.codePointAt(nextIdx))
          clusters.add(trimmed.substring(start, end))
          i = end
          continue
        }
        return null
      }

      if (!isEmojiBaseCodePoint(cp)) {
        return null
      }

      val clusterStart = i
      i += Character.charCount(cp)

      // Consume variation selectors, skin tone modifiers, combining keycaps, and ZWJ chains
      while (i < len) {
        val nextCp = trimmed.codePointAt(i)
        when {
          nextCp == 0xFE0F || nextCp == 0xFE0E -> {
            i += 1
          }
          isSkinToneModifier(nextCp) -> {
            i += Character.charCount(nextCp)
          }
          nextCp == 0x200D -> {
            val afterZwj = i + 1
            if (afterZwj >= len) return null
            val joinCp = trimmed.codePointAt(afterZwj)
            if (!isEmojiBaseCodePoint(joinCp) && !isRegionalIndicator(joinCp)) {
              return null
            }
            i = afterZwj + Character.charCount(joinCp)
          }
          else -> break
        }
      }

      clusters.add(trimmed.substring(clusterStart, i))
      if (clusters.size > 3) return null
    }

    return if (clusters.size in 1..3) clusters else null
  }

  fun isStandaloneEmojiMessage(text: String): Boolean = parseStandaloneEmojis(text) != null

  private fun isKeycapStarter(cp: Int): Boolean =
    cp == '#'.code || cp == '*'.code || (cp in '0'.code..'9'.code)

  private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

  private fun isSkinToneModifier(cp: Int): Boolean = cp in 0x1F3FB..0x1F3FF

  private fun isEmojiBaseCodePoint(cp: Int): Boolean =
    cp in 0x1F300..0x1FAFF ||
      cp in 0x2600..0x27BF ||
      cp in 0x231A..0x23FA ||
      cp in 0x25AA..0x25FE ||
      cp in 0x2B00..0x2BFF ||
      cp in 0x2194..0x21AA ||
      cp == 0x203C ||
      cp == 0x2049 ||
      cp == 0x2122 ||
      cp == 0x2139 ||
      cp == 0x24C2 ||
      cp == 0x2934 ||
      cp == 0x2935 ||
      cp == 0x3030 ||
      cp == 0x303D ||
      cp == 0x3297 ||
      cp == 0x3299 ||
      cp == 0x00A9 ||
      cp == 0x00AE
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimatedEmojiBubble(
  emojis: List<String>,
  isOutgoing: Boolean,
  senderName: String? = null,
  replyToSnippet: String? = null,
  testTagPrefix: String,
  messageTagId: String,
  isSelected: Boolean = false,
  isReactionHighlighted: Boolean = false,
  isPlaying: Boolean = true,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  footerContent: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalPdTheme.current
  val isReducedMotion = rememberReducedMotion()
  val hasBundledLottie =
    remember(emojis) {
      emojis.any { com.example.emoji.AnimatedEmojiCatalog.findAssetForEmoji(it) != null }
    }

  val infiniteTransition = rememberInfiniteTransition(label = "standalone_emoji")
  val pulseProgress by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "emoji_pulse",
    )

  val emojiSizeDp = if (emojis.size == 1) 76.dp else if (emojis.size == 2) 56.dp else 46.dp
  val auraSize = if (emojis.size == 1) 88.dp else 66.dp

  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(20.dp))
        .then(
          if (isSelected || isReactionHighlighted) {
            Modifier.border(2.dp, theme.primary.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
              .background(theme.primary.copy(alpha = 0.10f))
          } else {
            Modifier
          }
        )
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .padding(horizontal = 8.dp, vertical = 4.dp)
        .testTag("${testTagPrefix}_${messageTagId}"),
    horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
  ) {
    if (!senderName.isNullOrBlank() && !isOutgoing) {
      Surface(
        color = theme.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.padding(bottom = 4.dp),
      ) {
        Text(
          text = senderName,
          color = theme.primary,
          fontSize = 11.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
      }
    }

    if (!replyToSnippet.isNullOrBlank()) {
      val quoteBoxBg =
        when {
          theme.isFestiveChristmas -> Color(0xCC0D3820)
          theme.isDark -> Color(0xCC251B42)
          else -> Color(0xEEF3EEFF)
        }
      val quoteAccent =
        when {
          theme.isFestiveChristmas -> theme.highlightGold
          theme.isDark -> Color(0xFFC4B5FD)
          else -> Color(0xFF7C3AED)
        }
      Row(
        modifier =
          Modifier.widthIn(max = 260.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(quoteBoxBg)
            .border(1.dp, quoteAccent.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.SubdirectoryArrowRight,
          contentDescription = null,
          tint = quoteAccent,
          modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = replyToSnippet,
          color = if (theme.isDark) Color(0xFFF3EEFF) else Color(0xFF2B2438),
          fontStyle = FontStyle.Italic,
          fontSize = 12.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
    }

    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(vertical = 2.dp).testTag("animated_emoji_content_$messageTagId"),
    ) {
      val auraPrimary = if (theme.isFestiveChristmas) theme.highlightGold else theme.primary
      val auraSecondary = if (theme.isFestiveChristmas) theme.primary else theme.secondary
      Box(
        modifier =
          Modifier.size(width = auraSize * emojis.size.coerceAtLeast(1) * 0.85f, height = auraSize)
            .scale(if (isReducedMotion || !isPlaying) 1f else 0.94f + 0.10f * pulseProgress)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                listOf(
                  auraPrimary.copy(alpha = if (theme.isFestiveChristmas) 0.24f else 0.20f),
                  auraSecondary.copy(alpha = 0.09f),
                  Color.Transparent,
                )
              )
            )
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        emojis.forEachIndexed { idx, emoji ->
          val phaseFactor = if (idx % 2 == 0) pulseProgress else (1f - pulseProgress)
          val applyFallbackTransform = !hasBundledLottie && !isReducedMotion && isPlaying
          val itemScale = if (applyFallbackTransform) 0.96f + 0.10f * phaseFactor else 1f
          val itemTranslationY = if (applyFallbackTransform) (0.5f - phaseFactor) * 6f else 0f
          val itemRotation =
            if (applyFallbackTransform) (phaseFactor - 0.5f) * (if (idx % 2 == 0) 5f else -5f) else 0f

          Box(
            modifier =
              Modifier.graphicsLayer {
                scaleX = itemScale
                scaleY = itemScale
                translationY = itemTranslationY
                rotationZ = itemRotation
              }
          ) {
            com.example.emoji.NotoAnimatedEmoji(
              emoji = emoji,
              size = emojiSizeDp,
              isPlaying = isPlaying,
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(3.dp))
    Surface(
      color =
        if (theme.isDark) theme.surface.copy(alpha = 0.86f)
        else Color.White.copy(alpha = 0.88f),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.border(0.75.dp, theme.cardBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
    ) {
      Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
        footerContent()
      }
    }
  }
}
