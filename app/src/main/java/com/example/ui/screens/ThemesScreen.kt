package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.ThemeAmbientBackdrop
import com.example.ui.components.ThemeSwatchCard
import com.example.ui.theme.LocalPdDefaultAvatarStyle
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.ThemeAppearanceMode
import com.example.ui.theme.ThemeCategory

@Composable
fun ThemesScreen(
  activeThemeId: String,
  activeAppearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.CUSTOM,
  themeAnimationsEnabled: Boolean = true,
  showBackButton: Boolean,
  onBack: () -> Unit,
  onSelectTheme: (String) -> Unit,
  onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit = {},
  onToggleThemeAnimations: (Boolean) -> Unit = {},
  onOpenCustomization: () -> Unit,
  onApplyCompleted: () -> Unit,
) {
  if (showBackButton) {
    BackHandler(onBack = onBack)
  }
  val currentAvatarStyle = LocalPdDefaultAvatarStyle.current
  val systemDark = isSystemInDarkTheme()
  var previewThemeId by remember(activeThemeId) { mutableStateOf(PdThemeCatalog.findById(activeThemeId).id) }
  var previewMode by remember(activeAppearanceMode) { mutableStateOf(activeAppearanceMode) }
  var selectedCategory by remember { mutableStateOf(ThemeCategory.ALL) }
  var localMotionEnabled by remember(themeAnimationsEnabled) { mutableStateOf(themeAnimationsEnabled) }

  val previewTheme =
    remember(previewMode, previewThemeId, systemDark) {
      PdThemeCatalog.resolveEffectiveTheme(previewMode, previewThemeId, systemDark)
    }

  val visibleThemes =
    remember(selectedCategory) {
      if (selectedCategory == ThemeCategory.ALL) {
        PdThemeCatalog.allThemes
      } else {
        PdThemeCatalog.allThemes.filter { it.category == selectedCategory }
      }
    }

  // Wrap in local theme override so tapping cards previews immediately without persisting until Apply Theme
  PdMessagesTheme(
    pdTheme = previewTheme,
    defaultAvatarStyle = currentAvatarStyle,
    themeAnimationsEnabled = localMotionEnabled,
  ) {
    val theme = LocalPdTheme.current
    val animatedBg by animateColorAsState(theme.background, tween(280), label = "gallery_bg")
    val animatedChatBg by animateColorAsState(theme.chatBackground, tween(280), label = "gallery_chat_bg")
    val animatedIncoming by animateColorAsState(theme.incomingBubble, tween(240), label = "preview_in")
    val animatedOutStart by animateColorAsState(theme.outgoingBubbleStart, tween(240), label = "preview_out_s")
    val animatedOutEnd by animateColorAsState(theme.outgoingBubbleEnd, tween(240), label = "preview_out_e")
    val animatedBorder by animateColorAsState(
      if (theme.isFestiveChristmas) theme.highlightGold.copy(alpha = 0.50f) else theme.cardBorder,
      tween(260),
      label = "preview_border",
    )
    val applyTextColor = if (theme.primary.luminance() > 0.55f) Color(0xFF0F172A) else Color.White

    Column(
      modifier = Modifier.fillMaxSize().background(animatedBg),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      PdGradientHeader(
        title = "Themes & Style",
        subtitle = "Previewing: ${previewTheme.name}",
        onBack = if (showBackButton) onBack else null,
        actions = {
          IconButton(
            onClick = {
              val next = !localMotionEnabled
              localMotionEnabled = next
              onToggleThemeAnimations(next)
            },
            modifier = Modifier.testTag("theme_animations_toggle"),
          ) {
            Icon(
              imageVector = if (localMotionEnabled) Icons.Default.AutoAwesome else Icons.Default.Pause,
              contentDescription = if (localMotionEnabled) "Pause theme animations" else "Enable theme animations",
              tint = theme.onHeader,
            )
          }
          IconButton(
            onClick = onOpenCustomization,
            modifier = Modifier.testTag("open_customization_from_themes"),
          ) {
            Icon(
              imageVector = Icons.Default.Tune,
              contentDescription = "Customize Bubbles, Fonts & Wallpaper",
              tint = theme.onHeader,
            )
          }
        },
      )

      Column(
        modifier = Modifier.weight(1f).widthIn(max = 680.dp).fillMaxWidth(),
      ) {
        // Live Animated Hero Preview Card
        Surface(
          color = animatedChatBg,
          shape = RoundedCornerShape(20.dp),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp)
              .border(width = 1.dp, color = animatedBorder, shape = RoundedCornerShape(20.dp))
              .testTag("theme_live_preview_card"),
        ) {
          Box(modifier = Modifier.fillMaxWidth().height(152.dp)) {
            ThemeAmbientBackdrop(
              themeSpec = previewTheme,
              modifier = Modifier.fillMaxSize(),
              intensity = 1.15f,
              showGreetingWatermark = false,
            )

            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.SpaceBetween,
            ) {
              // Mini themed app bar inside the hero preview
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(theme.headerStart.copy(alpha = 0.90f), theme.headerEnd.copy(alpha = 0.90f))))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                  Box(
                    modifier =
                      Modifier.size(10.dp)
                        .clip(CircleShape)
                        .background(if (theme.isFestiveChristmas) theme.highlightGold else theme.accent)
                  )
                  Text(
                    text = if (theme.isFestiveChristmas) "Merry Christmas • ${previewTheme.name}" else previewTheme.name,
                    color = theme.onHeader,
                    fontFamily = if (theme.isFestiveChristmas) FontFamily.Serif else FontFamily.SansSerif,
                    fontStyle = if (theme.isFestiveChristmas) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                val badgeText = previewTheme.subtitle.ifBlank { previewTheme.category.label }
                Box(
                  modifier =
                    Modifier.clip(RoundedCornerShape(8.dp))
                      .background(theme.onHeader.copy(alpha = 0.16f))
                      .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                  Text(
                    text = badgeText,
                    color = if (theme.isFestiveChristmas) Color(0xFFFEF3C7) else theme.onHeader,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                  )
                }
              }

              // Animated message bubble sample
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                  Box(
                    modifier =
                      Modifier.clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp))
                        .background(animatedIncoming)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                  ) {
                    Text(
                      text = "Hello from ${previewTheme.name}!",
                      color = theme.incomingText,
                      fontSize = 12.sp,
                    )
                  }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                  Box(
                    modifier =
                      Modifier.clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 4.dp))
                        .background(Brush.horizontalGradient(listOf(animatedOutStart, animatedOutEnd)))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Box(
                        modifier = Modifier.width(2.5.dp).height(14.dp).background(theme.repliedOutgoingAccent, RoundedCornerShape(2.dp))
                      )
                      Text(
                        text = if (localMotionEnabled) "Live ambient motion active" else "Motion paused • Clean static",
                        color = theme.outgoingText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                      )
                    }
                  }
                }
              }

              // Tagline footer strip
              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .background(theme.surface.copy(alpha = 0.68f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
              ) {
                Text(
                  text = previewTheme.tagline,
                  color = theme.textSecondary,
                  fontSize = 10.5.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // Theme Category Filter Chips
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 14.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ThemeCategory.entries.forEach { category ->
            FilterChip(
              selected = selectedCategory == category,
              onClick = { selectedCategory = category },
              label = { Text(category.label, fontSize = 11.5.sp, maxLines = 1) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = theme.primary.copy(alpha = if (theme.isDark) 0.28f else 0.16f),
                  selectedLabelColor = if (theme.isDark) Color.White else theme.primary,
                ),
              modifier = Modifier.testTag("theme_filter_${category.id}"),
            )
          }
        }

        // Appearance Mode Selector Chips
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 14.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ThemeAppearanceMode.entries.forEach { mode ->
            FilterChip(
              selected = previewMode == mode,
              onClick = { previewMode = mode },
              label = { Text(mode.label, fontSize = 11.5.sp, maxLines = 1) },
              modifier = Modifier.testTag("theme_mode_${mode.id}"),
            )
          }
        }

        LazyVerticalGrid(
          columns = GridCells.Fixed(3),
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(visibleThemes, key = { it.id }) { spec ->
            ThemeSwatchCard(
              themeSpec = spec,
              selected = previewThemeId == spec.id,
              onClick = {
                previewThemeId = spec.id
                previewMode = ThemeAppearanceMode.CUSTOM
              },
            )
          }
        }
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(theme.surface)
            .border(1.dp, theme.cardBorder)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = {
            if (previewMode == ThemeAppearanceMode.CUSTOM) {
              onSelectTheme(previewThemeId)
            } else {
              onSelectAppearanceMode(previewMode)
            }
            onApplyCompleted()
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = applyTextColor),
          shape = RoundedCornerShape(26.dp),
          modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth().height(50.dp).testTag("apply_theme_button"),
        ) {
          Text(
            text = "Apply ${previewTheme.name}",
            color = applyTextColor,
            fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
