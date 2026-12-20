package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.ThemeSwatchCard
import com.example.ui.theme.LocalPdDefaultAvatarStyle
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdMessagesTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.ThemeAppearanceMode

@Composable
fun ThemesScreen(
  activeThemeId: String,
  activeAppearanceMode: ThemeAppearanceMode = ThemeAppearanceMode.CUSTOM,
  showBackButton: Boolean,
  onBack: () -> Unit,
  onSelectTheme: (String) -> Unit,
  onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit = {},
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
  val previewTheme =
    remember(previewMode, previewThemeId, systemDark) {
      PdThemeCatalog.resolveEffectiveTheme(previewMode, previewThemeId, systemDark)
    }

  // Wrap in local theme override so tapping cards previews immediately without persisting until Apply Theme
  PdMessagesTheme(pdTheme = previewTheme, defaultAvatarStyle = currentAvatarStyle) {
    val theme = LocalPdTheme.current
    Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
      PdGradientHeader(
        title = "Choose Theme",
        subtitle = "Active preview: ${previewTheme.name}",
        onBack = if (showBackButton) onBack else null,
        actions = {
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

      // Live Bubble & Surface Preview Strip
      Surface(
        color = theme.chatBackground,
        shape = RoundedCornerShape(16.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
            .testTag("theme_live_preview_card"),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
          ) {
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(14.dp))
                  .background(theme.incomingBubble)
                  .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
              Text(
                text = "Looking great in ${previewTheme.name}!",
                color = theme.incomingText,
                fontSize = 12.5.sp,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(14.dp))
                  .background(Brush.horizontalGradient(listOf(theme.outgoingBubbleStart, theme.outgoingBubbleEnd)))
                  .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
              Text(
                text = "Tap Apply Theme below",
                color = theme.outgoingText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }
      }

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ThemeAppearanceMode.entries.forEach { mode ->
          FilterChip(
            selected = previewMode == mode,
            onClick = { previewMode = mode },
            label = { Text(mode.label, fontSize = 12.sp, maxLines = 1) },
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
        items(PdThemeCatalog.allThemes, key = { it.id }) { spec ->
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

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(theme.surface)
            .border(1.dp, theme.cardBorder)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          shape = RoundedCornerShape(26.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("apply_theme_button"),
        ) {
          Text(
            text = "Apply Theme",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp,
          )
        }
      }
    }
  }
}
