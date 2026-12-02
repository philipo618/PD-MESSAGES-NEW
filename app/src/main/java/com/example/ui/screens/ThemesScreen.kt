package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.ThemeSwatchCard
import com.example.ui.theme.LocalPdTheme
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
  val theme = LocalPdTheme.current
  var previewThemeId by remember(activeThemeId) { mutableStateOf(activeThemeId) }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Manage Themes",
      onBack = if (showBackButton) onBack else null,
    )

    // Hero banner card matching Reference Screen 9
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp)
          .clip(RoundedCornerShape(18.dp))
          .background(Brush.horizontalGradient(listOf(theme.headerStart, theme.headerEnd)))
          .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
      Column {
        Text(
          text = "14 Beautiful Themes",
          color = theme.onHeader,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Personalize your PD MESSAGES appearance",
          color = theme.onHeader.copy(alpha = 0.86f),
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }

    LazyVerticalGrid(
      columns = GridCells.Fixed(3),
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(PdThemeCatalog.allThemes, key = { it.id }) { spec ->
        ThemeSwatchCard(
          themeSpec = spec,
          selected = previewThemeId == spec.id,
          onClick = {
            previewThemeId = spec.id
            onSelectTheme(spec.id)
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
      OutlinedButton(
        onClick = onOpenCustomization,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).height(48.dp).testTag("open_customization_from_themes"),
      ) {
        Text("Customize", color = theme.primary, fontWeight = FontWeight.SemiBold)
      }
      Button(
        onClick = {
          onSelectTheme(previewThemeId)
          onApplyCompleted()
        },
        colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1.3f).height(48.dp).testTag("apply_theme_button"),
      ) {
        Text("Apply Theme", color = Color.White, fontWeight = FontWeight.Bold)
      }
    }
  }
}
