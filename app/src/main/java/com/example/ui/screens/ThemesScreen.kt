package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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

@Composable
fun ThemesScreen(
  activeThemeId: String,
  showBackButton: Boolean,
  onBack: () -> Unit,
  onSelectTheme: (String) -> Unit,
  onOpenCustomization: () -> Unit,
  onApplyCompleted: () -> Unit,
) {
  val currentAvatarStyle = LocalPdDefaultAvatarStyle.current
  var previewThemeId by remember(activeThemeId) { mutableStateOf(PdThemeCatalog.findById(activeThemeId).id) }
  val previewTheme = remember(previewThemeId) { PdThemeCatalog.findById(previewThemeId) }

  // Wrap in local theme override so tapping cards previews immediately without persisting until Apply Theme
  PdMessagesTheme(pdTheme = previewTheme, defaultAvatarStyle = currentAvatarStyle) {
    val theme = LocalPdTheme.current
    Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
      PdGradientHeader(
        title = "Choose Theme",
        subtitle = "Select your favourite theme",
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

      LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(PdThemeCatalog.allThemes, key = { it.id }) { spec ->
          ThemeSwatchCard(
            themeSpec = spec,
            selected = previewThemeId == spec.id,
            onClick = { previewThemeId = spec.id },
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
            onSelectTheme(previewThemeId)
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
