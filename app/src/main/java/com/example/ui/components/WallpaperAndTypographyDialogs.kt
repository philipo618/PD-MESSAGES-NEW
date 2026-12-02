package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.domain.ResolvedWallpaper
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import com.example.ui.theme.LocalPdTheme
import kotlin.math.roundToInt

@Composable
fun WallpaperCropPreviewDialog(
  sourceUri: Uri,
  title: String = "Preview & Adjust Wallpaper",
  initialDimAlpha: Float = 0.25f,
  initialFitMode: String = "CROP",
  onDismiss: () -> Unit,
  onApply: (scale: Float, offsetXFrac: Float, offsetYFrac: Float, dimAlpha: Float, fitMode: String) -> Unit,
) {
  val theme = LocalPdTheme.current
  var zoom by remember { mutableFloatStateOf(1.05f) }
  var offsetXFrac by remember { mutableFloatStateOf(0f) }
  var offsetYFrac by remember { mutableFloatStateOf(0f) }
  var dimAlpha by remember { mutableFloatStateOf(initialDimAlpha.coerceIn(0f, 0.7f)) }
  var fitMode by remember { mutableStateOf(if (initialFitMode == "FIT") "FIT" else "CROP") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Crop, contentDescription = null, tint = theme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "Drag to reposition, adjust zoom/fit, and verify bubble readability before applying.",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(
          modifier =
            Modifier.fillMaxWidth(0.72f)
              .heightIn(max = 280.dp)
              .aspectRatio(9f / 15f)
              .clip(RoundedCornerShape(16.dp))
              .border(2.dp, theme.primary, RoundedCornerShape(16.dp))
              .background(theme.chatBackground)
              .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                  change.consume()
                  offsetXFrac = (offsetXFrac + dragAmount.x / 260f).coerceIn(-1f, 1f)
                  offsetYFrac = (offsetYFrac + dragAmount.y / 380f).coerceIn(-1f, 1f)
                }
              }
        ) {
          AsyncImage(
            model = sourceUri,
            contentDescription = "Wallpaper crop preview",
            contentScale = if (fitMode == "FIT") ContentScale.Fit else ContentScale.Crop,
            modifier =
              Modifier.fillMaxSize().graphicsLayer(
                scaleX = zoom,
                scaleY = zoom,
                translationX = offsetXFrac * 120f,
                translationY = offsetYFrac * 180f,
              ),
          )
          Box(
            modifier =
              Modifier.fillMaxSize()
                .background(
                  if (theme.isDark) Color.Black.copy(alpha = dimAlpha.coerceIn(0.15f, 0.7f))
                  else Color.White.copy(alpha = dimAlpha)
                )
          )
          // Live readability preview bubbles inside the crop frame
          Column(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(12.dp))
                  .background(theme.incomingBubble)
                  .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Text("Hello! Readable preview", color = theme.incomingText, fontSize = 11.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              Box(
                modifier =
                  Modifier.clip(RoundedCornerShape(12.dp))
                    .background(
                      Brush.linearGradient(
                        listOf(theme.outgoingBubbleStart, theme.outgoingBubbleEnd)
                      )
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Text("Looks crisp ✓✓", color = theme.outgoingText, fontSize = 11.sp)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = fitMode == "CROP",
            onClick = { fitMode = "CROP" },
            label = { Text("Fill Screen") },
            modifier = Modifier.testTag("wallpaper_fit_crop_chip"),
          )
          FilterChip(
            selected = fitMode == "FIT",
            onClick = {
              fitMode = "FIT"
              zoom = 1f
              offsetXFrac = 0f
              offsetYFrac = 0f
            },
            label = { Text("Fit Image") },
            modifier = Modifier.testTag("wallpaper_fit_fit_chip"),
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Zoom: ${String.format(java.util.Locale.US, "%.1fx", zoom)}",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Slider(
          value = zoom,
          onValueChange = { zoom = it },
          valueRange = 0.7f..3f,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
        )

        Text(
          text = "Readability Overlay: ${(dimAlpha * 100).roundToInt()}%",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Slider(
          value = dimAlpha,
          onValueChange = { dimAlpha = it },
          valueRange = 0f..0.7f,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onApply(zoom, offsetXFrac, offsetYFrac, dimAlpha, fitMode) },
        colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        modifier = Modifier.testTag("apply_cropped_wallpaper_btn"),
      ) {
        Text("Apply Wallpaper", color = Color.White)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
fun ConversationWallpaperDialog(
  contactDisplayName: String,
  resolvedWallpaper: ResolvedWallpaper,
  onDismiss: () -> Unit,
  onSelectBuiltIn: (wallpaperId: String, dimAlpha: Float, fitMode: String) -> Unit,
  onSaveCroppedImage: (uri: Uri, scale: Float, oxFrac: Float, oyFrac: Float, dimAlpha: Float, fitMode: String) -> Unit,
  onUpdateDimAndFit: (dimAlpha: Float, fitMode: String) -> Unit,
  onResetToGlobal: () -> Unit,
) {
  val theme = LocalPdTheme.current
  var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
  var localDim by remember(resolvedWallpaper) { mutableFloatStateOf(resolvedWallpaper.dimAlpha) }
  var localFit by remember(resolvedWallpaper) { mutableStateOf(resolvedWallpaper.fitMode) }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) pendingCropUri = uri
    }

  val documentPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) pendingCropUri = uri
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text("Chat Wallpaper", fontWeight = FontWeight.Bold)
        Text(
          text = contactDisplayName,
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Explicit Global vs Individual scope indicator
        Surface(
          color =
            if (resolvedWallpaper.isIndividualOverride) theme.primary.copy(alpha = 0.1f)
            else theme.background,
          shape = RoundedCornerShape(12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(
                1.dp,
                if (resolvedWallpaper.isIndividualOverride) theme.primary.copy(alpha = 0.45f)
                else theme.cardBorder,
                RoundedCornerShape(12.dp),
              )
              .testTag("conversation_wallpaper_scope_badge"),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text =
                if (resolvedWallpaper.isIndividualOverride) "Using Individual Wallpaper"
                else "Using Global Default Wallpaper",
              fontWeight = FontWeight.Bold,
              color = if (resolvedWallpaper.isIndividualOverride) theme.primary else theme.textPrimary,
              fontSize = 13.5.sp,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text =
                if (resolvedWallpaper.isIndividualOverride)
                  "Changes here affect only this conversation and stay independent of global wallpaper updates."
                else
                  "This chat inherits your global wallpaper. Pick a custom background below to customize only this chat.",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }
        }

        Text(
          text = "Built-in Backgrounds (This Chat Only)",
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = theme.textPrimary,
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          BUILT_IN_WALLPAPERS.forEach { wp ->
            val selected =
              resolvedWallpaper.isIndividualOverride && resolvedWallpaper.wallpaperId == wp.id
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Box(
                modifier =
                  Modifier.size(width = 72.dp, height = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(wp.colors))
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) theme.primary else theme.cardBorder,
                      shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { onSelectBuiltIn(wp.id, localDim, localFit) }
                    .testTag("chat_wallpaper_${wp.id}"),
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
              Text(text = wp.label, fontSize = 11.sp, color = theme.textSecondary)
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("chat_wallpaper_gallery_btn"),
          ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Gallery", fontSize = 12.5.sp)
          }
          OutlinedButton(
            onClick = { documentPicker.launch(arrayOf("image/*")) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("chat_wallpaper_storage_btn"),
          ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Storage", fontSize = 12.5.sp)
          }
        }

        if (resolvedWallpaper.isIndividualOverride && resolvedWallpaper.wallpaperId != "default") {
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          Text(
            text = "Readability Overlay: ${(localDim * 100).roundToInt()}%",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
          )
          Slider(
            value = localDim,
            onValueChange = { localDim = it },
            onValueChangeFinished = { onUpdateDimAndFit(localDim, localFit) },
            valueRange = 0f..0.7f,
            colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
          )
          if (resolvedWallpaper.wallpaperId == "custom") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilterChip(
                selected = localFit == "CROP",
                onClick = {
                  localFit = "CROP"
                  onUpdateDimAndFit(localDim, "CROP")
                },
                label = { Text("Fill Screen") },
              )
              FilterChip(
                selected = localFit == "FIT",
                onClick = {
                  localFit = "FIT"
                  onUpdateDimAndFit(localDim, "FIT")
                },
                label = { Text("Fit Image") },
              )
            }
          }
        }

        if (resolvedWallpaper.isIndividualOverride) {
          OutlinedButton(
            onClick = {
              onResetToGlobal()
              onDismiss()
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("reset_chat_wallpaper_btn"),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset to Global Wallpaper")
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )

  pendingCropUri?.let { uri ->
    WallpaperCropPreviewDialog(
      sourceUri = uri,
      title = "Crop Chat Wallpaper",
      initialDimAlpha = localDim,
      initialFitMode = localFit,
      onDismiss = { pendingCropUri = null },
      onApply = { scale, ox, oy, dim, fit ->
        localDim = dim
        localFit = fit
        onSaveCroppedImage(uri, scale, ox, oy, dim, fit)
        pendingCropUri = null
      },
    )
  }
}

@Composable
fun TypographyPickerDialog(
  initialStyle: FontStyleOption,
  initialWeight: FontWeightOption,
  initialSizeSp: Float,
  onDismiss: () -> Unit,
  onResetDefault: () -> Unit,
  onApply: (FontStyleOption, FontWeightOption, Float) -> Unit,
) {
  val theme = LocalPdTheme.current
  var stagedStyle by remember { mutableStateOf(initialStyle) }
  var stagedWeight by remember { mutableStateOf(initialWeight) }
  var stagedSize by remember { mutableFloatStateOf(initialSizeSp.coerceIn(12f, 22f)) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(22.dp),
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .heightIn(max = 680.dp)
          .border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp)),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Default.TextFields, contentDescription = null, tint = theme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Font Style & Weight",
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
              color = theme.textPrimary,
            )
            Text(
              text = "Preview changes live before applying",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }
          TextButton(
            onClick = {
              stagedStyle = FontStyleOption.SYSTEM_DEFAULT
              stagedWeight = FontWeightOption.REGULAR
              stagedSize = 15f
              onResetDefault()
              onDismiss()
            },
            modifier = Modifier.testTag("typography_reset_default_btn"),
          ) {
            Text("Reset Default", fontSize = 12.sp)
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live Preview Card (Header, Conversation row, STYLE 5 reply bubble)
        Surface(
          color = theme.chatBackground,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
              .testTag("typography_live_preview_card"),
        ) {
          Column {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .background(Brush.horizontalGradient(listOf(theme.headerStart, theme.headerEnd)))
                  .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "PD MESSAGES • Sarah +255 712 345",
                  color = theme.onHeader,
                  fontFamily = stagedStyle.fontFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = stagedStyle.displayName,
                  color = theme.onHeader.copy(alpha = 0.85f),
                  fontSize = 10.5.sp,
                )
              }
            }
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              // Sample STYLE 5 reply bubble preview
              val quoteCardBg =
                if (theme.isDark) Color(0xFF251B42) else Color(0xFFF3EEFF)
              val quoteBarColor =
                if (theme.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
              val quoteTextColor =
                if (theme.isDark) Color(0xFFF3EEFF) else Color(0xFF2B2438)

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Column(
                  modifier =
                    Modifier.fillMaxWidth(0.88f)
                      .clip(RoundedCornerShape(14.dp))
                      .background(
                        Brush.linearGradient(
                          listOf(theme.repliedOutgoingBubbleStart, theme.repliedOutgoingBubbleEnd)
                        )
                      )
                      .padding(10.dp)
                ) {
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(quoteCardBg)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Box(
                      modifier =
                        Modifier.width(3.dp)
                          .height(32.dp)
                          .clip(RoundedCornerShape(2.dp))
                          .background(quoteBarColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                      Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                          imageVector = Icons.Default.SubdirectoryArrowRight,
                          contentDescription = null,
                          tint = quoteBarColor,
                          modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                          text = "In reply to",
                          color = quoteBarColor,
                          fontFamily = stagedStyle.fontFamily,
                          fontWeight = FontWeight.SemiBold,
                          fontSize = 11.sp,
                        )
                      }
                      Text(
                        text = "Tukutane saa moja jioni",
                        color = quoteTextColor,
                        fontFamily = stagedStyle.fontFamily,
                        fontWeight = stagedWeight.fontWeight,
                        fontStyle = FontStyle.Italic,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Sawa, nakuja sasa 👍",
                    color = theme.repliedOutgoingText,
                    fontFamily = stagedStyle.fontFamily,
                    fontWeight = stagedWeight.fontWeight,
                    fontSize = stagedSize.sp,
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Weight selector
        Text(
          text = "Font Weight",
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.5.sp,
          color = theme.textPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FontWeightOption.entries.forEach { weightOpt ->
            FilterChip(
              selected = stagedWeight == weightOpt,
              onClick = { stagedWeight = weightOpt },
              label = {
                Text(
                  text = weightOpt.displayName,
                  fontFamily = stagedStyle.fontFamily,
                  fontWeight = weightOpt.fontWeight,
                  fontSize = 12.sp,
                )
              },
              modifier = Modifier.testTag("font_weight_chip_${weightOpt.id}"),
            )
          }
        }

        // Size slider
        Text(
          text = "Message Size: ${stagedSize.roundToInt()} sp",
          fontSize = 12.sp,
          color = theme.textSecondary,
        )
        Slider(
          value = stagedSize,
          onValueChange = { stagedSize = it },
          valueRange = 12f..22f,
          steps = 9,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
        )

        // Scrollable list of all 11 fonts
        Column(
          modifier = Modifier.weight(1f, fill = false).heightIn(min = 120.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FontStyleOption.entries.forEach { option ->
            val selected = stagedStyle == option
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (selected) theme.primary.copy(alpha = 0.10f) else theme.background
                  )
                  .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) theme.primary else theme.cardBorder,
                    shape = RoundedCornerShape(12.dp),
                  )
                  .clickable { stagedStyle = option }
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("font_picker_item_${option.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(38.dp)
                    .clip(CircleShape)
                    .background(if (selected) theme.primary else theme.surface),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "Aa",
                  fontFamily = option.fontFamily,
                  fontWeight = stagedWeight.fontWeight,
                  fontSize = 16.sp,
                  color = if (selected) Color.White else theme.textPrimary,
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = option.displayName,
                    fontFamily = option.fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Surface(
                    color = theme.primary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(50),
                  ) {
                    Text(
                      text = option.categoryLabel,
                      fontSize = 10.sp,
                      color = theme.primary,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                }
                Text(
                  text = "Sample SMS text • +255 712 345 678",
                  fontFamily = option.fontFamily,
                  fontWeight = stagedWeight.fontWeight,
                  fontSize = 12.sp,
                  color = theme.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (selected) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "Selected font",
                  tint = theme.primary,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              onApply(stagedStyle, stagedWeight, stagedSize)
              onDismiss()
            },
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.testTag("apply_typography_btn"),
          ) {
            Text("Apply Typography", color = Color.White)
          }
        }
      }
    }
  }
}
