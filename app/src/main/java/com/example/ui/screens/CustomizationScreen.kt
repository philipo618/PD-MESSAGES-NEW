package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserPreferences
import com.example.domain.BubbleStyleOption
import com.example.domain.ModernAvatarStyle
import com.example.ui.components.BUILT_IN_WALLPAPERS
import com.example.ui.components.DefaultAvatarStyleSelectorSection
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.TypographyPickerDialog
import com.example.ui.components.WallpaperCropPreviewDialog
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import com.example.ui.theme.LocalPdFontWeight
import com.example.ui.theme.LocalPdTheme
import kotlin.math.roundToInt

@Composable
fun CustomizationScreen(
  preferences: UserPreferences,
  individualWallpaperCount: Int = 0,
  onBack: () -> Unit,
  onFontSizeChange: (Float) -> Unit,
  onFontStyleChange: (FontStyleOption) -> Unit,
  onFontWeightChange: (FontWeightOption) -> Unit = {},
  onApplyTypography: (FontStyleOption, FontWeightOption, Float) -> Unit = { s, w, sz ->
    onFontStyleChange(s)
    onFontWeightChange(w)
    onFontSizeChange(sz)
  },
  onResetTypography: () -> Unit = {
    onFontStyleChange(FontStyleOption.SYSTEM_DEFAULT)
    onFontWeightChange(FontWeightOption.REGULAR)
    onFontSizeChange(15f)
  },
  onBubbleStyleChange: (BubbleStyleOption) -> Unit,
  onBubbleRadiusChange: (Float) -> Unit,
  onBubbleSpacingChange: (Float) -> Unit,
  onSelectBuiltInWallpaper: (String) -> Unit,
  onSaveCroppedWallpaper: (uri: Uri, scale: Float, offsetXFrac: Float, offsetYFrac: Float, dimAlpha: Float, fitMode: String) -> Unit,
  onWallpaperDimChange: (Float) -> Unit,
  onWallpaperFitModeChange: (String) -> Unit = {},
  onResetAllConversationWallpapers: () -> Unit = {},
  onDeliveryReportsToggle: (Boolean) -> Unit,
  onOpenNotifications: () -> Unit,
  onDefaultAvatarStyleChange: (ModernAvatarStyle) -> Unit = {},
  onSendReactionsAsSmsToggle: (Boolean) -> Unit = {},
) {
  val theme = LocalPdTheme.current
  val activeWeight = LocalPdFontWeight.current.fontWeight
  var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
  var showTypographyPicker by remember { mutableStateOf(false) }
  var showResetAllWallpapersDialog by remember { mutableStateOf(false) }

  BackHandler {
    when {
      pendingCropUri != null -> pendingCropUri = null
      showTypographyPicker -> showTypographyPicker = false
      showResetAllWallpapersDialog -> showResetAllWallpapersDialog = false
      else -> onBack()
    }
  }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pendingCropUri = uri
      }
    }

  val documentPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        pendingCropUri = uri
      }
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "Customization", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      DefaultAvatarStyleSelectorSection(
        selectedStyle = preferences.defaultAvatarStyle,
        onSelectStyle = onDefaultAvatarStyleChange,
      )

      // Message Bubbles Preview & Controls
      Column {
        Text(
          text = "Message Bubbles",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = theme.textPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        val previewRadius =
          when (preferences.bubbleStyle) {
            BubbleStyleOption.ROUNDED -> preferences.bubbleCornerRadiusDp.dp
            BubbleStyleOption.CLASSIC -> 12.dp
            BubbleStyleOption.PILL -> 24.dp
            BubbleStyleOption.MINIMAL -> 6.dp
          }

        Surface(
          color = theme.chatBackground,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.bubbleSpacingDp.dp),
          ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
              Box(
                modifier =
                  Modifier.clip(RoundedCornerShape(previewRadius))
                    .background(theme.incomingBubble)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
              ) {
                Text(
                  text = "Ordinary incoming SMS",
                  color = theme.incomingText,
                  fontSize = preferences.fontSizeSp.sp,
                  fontWeight = activeWeight,
                )
              }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              Box(
                modifier =
                  Modifier.clip(RoundedCornerShape(previewRadius))
                    .background(
                      Brush.linearGradient(
                        listOf(theme.outgoingBubbleStart, theme.outgoingBubbleEnd)
                      )
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp)
              ) {
                Text(
                  text = "Ordinary outgoing SMS ✓✓",
                  color = theme.outgoingText,
                  fontSize = preferences.fontSizeSp.sp,
                  fontWeight = activeWeight,
                )
              }
            }
            // Replied outgoing bubble with STYLE 5 quote card
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              val quoteCardBg =
                if (theme.isDark) Color(0xFF251B42) else Color(0xFFF3EEFF)
              val quoteAccent =
                if (theme.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
              val quoteSnippetColor =
                if (theme.isDark) Color(0xFFF3EEFF) else Color(0xFF2B2438)

              Column(
                modifier =
                  Modifier.clip(RoundedCornerShape(previewRadius))
                    .background(
                      Brush.linearGradient(
                        listOf(theme.repliedOutgoingBubbleStart, theme.repliedOutgoingBubbleEnd)
                      )
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp)
              ) {
                Row(
                  modifier =
                    Modifier.clip(RoundedCornerShape(8.dp))
                      .background(quoteCardBg)
                      .padding(horizontal = 8.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    modifier =
                      Modifier.width(3.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(quoteAccent)
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(
                        imageVector = Icons.Default.SubdirectoryArrowRight,
                        contentDescription = null,
                        tint = quoteAccent,
                        modifier = Modifier.size(13.dp),
                      )
                      Spacer(modifier = Modifier.width(3.dp))
                      Text(
                        text = "In reply to",
                        color = quoteAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                    Text(
                      text = "Ordinary incoming SMS",
                      color = quoteSnippetColor,
                      fontSize = 12.sp,
                      fontStyle = FontStyle.Italic,
                      fontWeight = activeWeight,
                    )
                  }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "Replied message style",
                  color = theme.repliedOutgoingText,
                  fontSize = preferences.fontSizeSp.sp,
                  fontWeight = activeWeight,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          BubbleStyleOption.entries.forEach { option ->
            FilterChip(
              selected = preferences.bubbleStyle == option,
              onClick = { onBubbleStyleChange(option) },
              label = { Text(option.label) },
              modifier = Modifier.testTag("bubble_style_${option.id}"),
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Corner Radius: ${preferences.bubbleCornerRadiusDp.roundToInt()} dp",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Slider(
          value = preferences.bubbleCornerRadiusDp,
          onValueChange = onBubbleRadiusChange,
          valueRange = 8f..26f,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
        )

        Text(
          text = "Bubble Spacing: ${preferences.bubbleSpacingDp.roundToInt()} dp",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Slider(
          value = preferences.bubbleSpacingDp,
          onValueChange = onBubbleSpacingChange,
          valueRange = 4f..16f,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
        )
      }

      // Expanded Font Style, Weight & Size
      Column {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Font Style, Weight & Size",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = theme.textPrimary,
            )
            Text(
              text = "Active: ${preferences.fontStyle.displayName} • ${preferences.fontWeight.displayName}",
              style = MaterialTheme.typography.bodySmall,
              color = theme.textSecondary,
            )
          }
          OutlinedButton(
            onClick = { showTypographyPicker = true },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("open_typography_picker_btn"),
          ) {
            Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("All 11 Fonts", fontSize = 12.5.sp)
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FontStyleOption.entries.forEach { style ->
            val selected = preferences.fontStyle == style
            Column(
              modifier =
                Modifier.width(98.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    if (selected) theme.primary.copy(alpha = 0.08f) else theme.surface
                  )
                  .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) theme.primary else theme.cardBorder,
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable { onFontStyleChange(style) }
                  .padding(vertical = 10.dp, horizontal = 8.dp)
                  .testTag("font_style_${style.id}"),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "Aa",
                fontFamily = style.fontFamily,
                fontSize = 22.sp,
                fontWeight = if (selected) FontWeight.Bold else preferences.fontWeight.fontWeight,
                color = if (selected) theme.primary else theme.textPrimary,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = style.label,
                fontFamily = style.fontFamily,
                fontSize = 11.5.sp,
                color = if (selected) theme.primary else theme.textSecondary,
                maxLines = 1,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Text Weight",
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = theme.textSecondary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FontWeightOption.entries.forEach { weightOpt ->
            FilterChip(
              selected = preferences.fontWeight == weightOpt,
              onClick = { onFontWeightChange(weightOpt) },
              label = {
                Text(
                  text = weightOpt.displayName,
                  fontWeight = weightOpt.fontWeight,
                )
              },
              modifier = Modifier.testTag("custom_font_weight_${weightOpt.id}"),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Bold Message Text",
              fontWeight = FontWeight.SemiBold,
              color = theme.textPrimary,
              fontSize = 14.sp,
            )
            Text(
              text = "Boost clarity on patterned chat wallpapers",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }
          Switch(
            checked =
              preferences.fontWeight == FontWeightOption.SEMI_BOLD ||
                preferences.fontWeight == FontWeightOption.BOLD,
            onCheckedChange = { boldOn ->
              onFontWeightChange(if (boldOn) FontWeightOption.BOLD else FontWeightOption.REGULAR)
            },
            modifier = Modifier.testTag("bold_text_toggle"),
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Message Text Size: ${preferences.fontSizeSp.roundToInt()} sp",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Slider(
          value = preferences.fontSizeSp,
          onValueChange = onFontSizeChange,
          valueRange = 12f..22f,
          steps = 9,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
          modifier = Modifier.testTag("font_size_slider"),
        )
      }

      // Global Default Chat Wallpaper + Per-Conversation Reset Overview
      Column {
        Text(
          text = "Global Default Wallpaper",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = theme.textPrimary,
        )
        Text(
          text = "Applies to all chats without an individual wallpaper (set per chat inside any conversation menu).",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          BUILT_IN_WALLPAPERS.forEach { wp ->
            val selected = preferences.wallpaperId == wp.id
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Box(
                modifier =
                  Modifier.size(width = 76.dp, height = 56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(wp.colors))
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) theme.primary else theme.cardBorder,
                      shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { onSelectBuiltInWallpaper(wp.id) }
                    .testTag("wallpaper_${wp.id}"),
                contentAlignment = Alignment.Center,
              ) {
                if (selected) {
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected wallpaper",
                    tint = if (wp.id == "default") theme.primary else Color.White,
                  )
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = wp.label,
                fontSize = 11.sp,
                color = theme.textSecondary,
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("choose_wallpaper_gallery_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.PhotoLibrary,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Gallery", color = theme.primary, fontSize = 13.sp)
          }
          OutlinedButton(
            onClick = { documentPicker.launch(arrayOf("image/*")) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("choose_wallpaper_storage_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.FolderOpen,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Files", color = theme.primary, fontSize = 13.sp)
          }
          if (preferences.wallpaperId != "default") {
            OutlinedButton(
              onClick = { onSelectBuiltInWallpaper("default") },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.testTag("reset_wallpaper_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Reset global wallpaper",
                tint = theme.textSecondary,
                modifier = Modifier.size(17.dp),
              )
            }
          }
        }

        if (preferences.wallpaperId != "default") {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Global Readability Overlay: ${(preferences.wallpaperDimAlpha * 100).roundToInt()}%",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
          )
          Slider(
            value = preferences.wallpaperDimAlpha,
            onValueChange = onWallpaperDimChange,
            valueRange = 0f..0.7f,
            colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
          )
          if (preferences.wallpaperId == "custom") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = preferences.wallpaperFitMode != "FIT",
                onClick = { onWallpaperFitModeChange("CROP") },
                label = { Text("Fill Screen") },
              )
              FilterChip(
                selected = preferences.wallpaperFitMode == "FIT",
                onClick = { onWallpaperFitModeChange("FIT") },
                label = { Text("Fit Image") },
              )
            }
          }
        }

        if (individualWallpaperCount > 0) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            color = theme.surface,
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "$individualWallpaperCount custom conversation wallpaper(s)",
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 13.sp,
                  color = theme.textPrimary,
                )
                Text(
                  text = "Reset all individual chats back to the Global Default wallpaper.",
                  fontSize = 11.5.sp,
                  color = theme.textSecondary,
                )
              }
              TextButton(
                onClick = { showResetAllWallpapersDialog = true },
                modifier = Modifier.testTag("reset_all_wallpapers_btn"),
              ) {
                Text("Reset All", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // Delivery Reports & Notifications quick rows
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Delivery Reports",
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary,
              )
              Text(
                text = "Show real carrier delivery status on sent SMS",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
            Switch(
              checked = preferences.deliveryReportsEnabled,
              onCheckedChange = onDeliveryReportsToggle,
              modifier = Modifier.testTag("custom_delivery_reports_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Share Reactions via SMS",
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary,
              )
              Text(
                text = "Send compatible reaction updates to PD users, or readable SMS text to external SMS apps (shown inline here)",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
            Switch(
              checked = preferences.sendReactionsAsSms,
              onCheckedChange = onSendReactionsAsSmsToggle,
              modifier = Modifier.testTag("custom_send_reactions_sms_switch"),
            )
          }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenNotifications)
                .padding(vertical = 10.dp)
                .testTag("custom_notifications_row"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Notifications,
              contentDescription = null,
              tint = theme.primary,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Notifications",
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary,
              )
              Text(
                text = "Customize notifications & previews",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = theme.textSecondary,
            )
          }
        }
      }
    }
  }

  pendingCropUri?.let { uri ->
    WallpaperCropPreviewDialog(
      sourceUri = uri,
      title = "Crop Global Wallpaper",
      initialDimAlpha = preferences.wallpaperDimAlpha,
      initialFitMode = preferences.wallpaperFitMode,
      onDismiss = { pendingCropUri = null },
      onApply = { scale, ox, oy, dim, fit ->
        onSaveCroppedWallpaper(uri, scale, ox, oy, dim, fit)
        pendingCropUri = null
      },
    )
  }

  if (showTypographyPicker) {
    TypographyPickerDialog(
      initialStyle = preferences.fontStyle,
      initialWeight = preferences.fontWeight,
      initialSizeSp = preferences.fontSizeSp,
      onDismiss = { showTypographyPicker = false },
      onResetDefault = onResetTypography,
      onApply = onApplyTypography,
    )
  }

  if (showResetAllWallpapersDialog) {
    AlertDialog(
      onDismissRequest = { showResetAllWallpapersDialog = false },
      title = { Text("Reset all chat wallpapers?") },
      text = {
        Text(
          "This will remove individual wallpaper overrides from $individualWallpaperCount conversation(s) so every chat uses your Global Default wallpaper."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onResetAllConversationWallpapers()
            showResetAllWallpapersDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          modifier = Modifier.testTag("confirm_reset_all_wallpapers_btn"),
        ) {
          Text("Reset All", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showResetAllWallpapersDialog = false }) { Text("Cancel") }
      },
    )
  }
}
