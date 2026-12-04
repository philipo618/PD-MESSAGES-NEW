package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.AvatarTarget
import com.example.domain.AvatarTypeValues
import com.example.domain.BuiltInAvatarCatalog
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import com.example.domain.ModernAvatarStyle
import com.example.domain.ResolvedAvatar
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.AvatarPaletteDark
import com.example.ui.theme.LocalPdTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactAvatarCustomizerSheet(
  target: AvatarTarget,
  currentRecord: CustomAvatarRecord?,
  onDismiss: () -> Unit,
  onSelectBuiltIn: (builtinAvatarId: String) -> Unit,
  onSaveCroppedGallery: (uri: Uri, scale: Float, offsetXFraction: Float, offsetYFraction: Float) -> Unit,
  onRestoreAutomaticInitial: () -> Unit,
  onRemoveCustomAvatar: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val paletteSize = if (theme.isDark) AvatarPaletteDark.size else AvatarPalette.size

  var previewBuiltInId by remember(currentRecord) {
    mutableStateOf(
      if (currentRecord?.avatarType == AvatarTypeValues.BUILTIN) currentRecord.builtinAvatarId
      else null
    )
  }
  var pendingGalleryCropUri by remember { mutableStateOf<Uri?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pendingGalleryCropUri = uri
      }
    }

  val previewRecord =
    remember(currentRecord, previewBuiltInId) {
      if (previewBuiltInId != null) {
        CustomAvatarRecord(
          identityKey = currentRecord?.identityKey.orEmpty(),
          normalizedPhoneKey = currentRecord?.normalizedPhoneKey.orEmpty(),
          avatarType = AvatarTypeValues.BUILTIN,
          builtinAvatarId = previewBuiltInId,
        )
      } else {
        currentRecord
      }
    }

  val resolvedPreview =
    remember(target, previewRecord, paletteSize) {
      ContactAvatarResolver.resolve(
        address = target.address,
        displayName = target.displayName,
        isSavedContact = target.isSavedContact,
        contactId = target.contactId,
        contactLookupKey = target.contactLookupKey,
        devicePhotoUri = target.devicePhotoUri,
        paletteSize = paletteSize,
        customRecord = previewRecord,
      )
    }

  val hasCustomApplied =
    currentRecord?.avatarType == AvatarTypeValues.GALLERY ||
      currentRecord?.avatarType == AvatarTypeValues.BUILTIN
  val hasBuiltInPendingSave =
    previewBuiltInId != null &&
      (currentRecord?.avatarType != AvatarTypeValues.BUILTIN ||
        currentRecord.builtinAvatarId != previewBuiltInId)

  val statusBadgeText =
    when (resolvedPreview) {
      is ResolvedAvatar.CustomPhoto -> "Custom Gallery Photo"
      is ResolvedAvatar.BuiltIn ->
        if (hasBuiltInPendingSave) "Preview: ${resolvedPreview.spec.label} (${resolvedPreview.spec.style})"
        else "Built-in: ${resolvedPreview.spec.label}"
      is ResolvedAvatar.ContactPhotoUri -> "Saved Contact Photo"
      is ResolvedAvatar.InitialLetter -> "Automatic Initial (${resolvedPreview.initial})"
      is ResolvedAvatar.DefaultPerson ->
        if (target.isSavedContact) "Default Person Avatar"
        else "Unsaved Number • Default Avatar"
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = theme.surface,
    contentColor = theme.textPrimary,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = "Contact Avatar",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = theme.textPrimary,
      )
      Spacer(modifier = Modifier.height(14.dp))

      // Live circular preview
      ResolvedAvatarGraphic(
        resolved = resolvedPreview,
        displayName = target.displayName,
        size = 86.dp,
        modifier =
          Modifier.border(2.5.dp, theme.primary.copy(alpha = 0.85f), CircleShape)
            .testTag("avatar_preview_circle"),
      )
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = target.displayName,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = theme.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (target.displayName != target.address) {
        Text(
          text = target.address,
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        color = theme.primary.copy(alpha = 0.1f),
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = statusBadgeText,
          color = theme.primary,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }

      if (hasBuiltInPendingSave) {
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = {
            previewBuiltInId?.let { id ->
              onSelectBuiltIn(id)
              onDismiss()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("apply_builtin_avatar_btn"),
        ) {
          Icon(Icons.Default.Check, contentDescription = null, tint = Color.White)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Apply Selected Avatar", color = Color.White, fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Gallery Picker + Restore Initial / Remove Actions
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
          modifier = Modifier.weight(1f).testTag("choose_avatar_gallery_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.PhotoLibrary,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Choose from Gallery", color = Color.White, fontSize = 13.sp, maxLines = 1)
        }

        if (target.isSavedContact) {
          OutlinedButton(
            onClick = {
              onRestoreAutomaticInitial()
              onDismiss()
            },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.weight(1f).testTag("restore_initial_avatar_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Use Initial", color = theme.primary, fontSize = 13.sp, maxLines = 1)
          }
        }
      }

      if (hasCustomApplied) {
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            onRemoveCustomAvatar()
            onDismiss()
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("remove_custom_avatar_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = null,
            tint = Color(0xFFDC2626),
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Remove Custom Avatar", color = Color(0xFFDC2626), fontSize = 13.sp)
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.7f))
      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Built-in Avatars (${BuiltInAvatarCatalog.ALL.size})",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = theme.textPrimary,
        )
        Text(
          text = "Tap to preview",
          style = MaterialTheme.typography.labelSmall,
          color = theme.textSecondary,
        )
      }
      Spacer(modifier = Modifier.height(12.dp))

      // Clean 4-column grid of built-in avatars
      BuiltInAvatarCatalog.ALL.chunked(4).forEach { rowSpecs ->
        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          rowSpecs.forEach { spec ->
            val selected = previewBuiltInId == spec.id
            Column(
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { previewBuiltInId = spec.id }
                  .padding(vertical = 4.dp, horizontal = 2.dp)
                  .testTag("builtin_avatar_${spec.id}"),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(contentAlignment = Alignment.BottomEnd) {
                val modernStyle = ModernAvatarStyle.fromBuiltInId(spec.id)
                val thumbModifier =
                  Modifier.size(56.dp)
                    .clip(CircleShape)
                    .border(
                      width = if (selected) 2.5.dp else 1.dp,
                      color = if (selected) theme.primary else theme.cardBorder,
                      shape = CircleShape,
                    )
                if (modernStyle != null) {
                  ModernAvatarOrb(
                    style = modernStyle,
                    modifier = thumbModifier,
                  )
                } else {
                  Image(
                    painter = painterResource(id = spec.drawableRes),
                    contentDescription = "${spec.label} (${spec.style})",
                    contentScale = ContentScale.Crop,
                    modifier = thumbModifier,
                  )
                }
                if (selected) {
                  Box(
                    modifier =
                      Modifier.size(20.dp)
                        .clip(CircleShape)
                        .background(theme.primary)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.Check,
                      contentDescription = "Selected",
                      tint = Color.White,
                      modifier = Modifier.size(12.dp),
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = spec.label,
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) theme.primary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
              )
            }
          }
          repeat(4 - rowSpecs.size) {
            Spacer(modifier = Modifier.weight(1f))
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }

  pendingGalleryCropUri?.let { cropUri ->
    AvatarCircularCropDialog(
      sourceUri = cropUri,
      contactDisplayName = target.displayName,
      onCancel = { pendingGalleryCropUri = null },
      onSave = { scale, offsetXFraction, offsetYFraction ->
        onSaveCroppedGallery(cropUri, scale, offsetXFraction, offsetYFraction)
        pendingGalleryCropUri = null
        onDismiss()
      },
    )
  }
}

@Composable
private fun AvatarCircularCropDialog(
  sourceUri: Uri,
  contactDisplayName: String,
  onCancel: () -> Unit,
  onSave: (scale: Float, offsetXFraction: Float, offsetYFraction: Float) -> Unit,
) {
  val theme = LocalPdTheme.current
  var zoom by remember { mutableFloatStateOf(1.1f) }
  var offsetXFraction by remember { mutableFloatStateOf(0f) }
  var offsetYFraction by remember { mutableFloatStateOf(0f) }

  AlertDialog(
    onDismissRequest = onCancel,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Crop, contentDescription = null, tint = theme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Crop Contact Photo")
      }
    },
    text = {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "Drag or pinch to center the photo for $contactDisplayName.",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Box(
          modifier =
            Modifier.fillMaxWidth(0.82f)
              .aspectRatio(1f)
              .clip(RoundedCornerShape(16.dp))
              .background(Color.Black)
              .pointerInput(Unit) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                  zoom = (zoom * gestureZoom).coerceIn(1f, 3.5f)
                  offsetXFraction = (offsetXFraction + pan.x / 180f).coerceIn(-1f, 1f)
                  offsetYFraction = (offsetYFraction + pan.y / 180f).coerceIn(-1f, 1f)
                }
              },
          contentAlignment = Alignment.Center,
        ) {
          AsyncImage(
            model = sourceUri,
            contentDescription = "Avatar crop preview",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.fillMaxSize().graphicsLayer(
                scaleX = zoom,
                scaleY = zoom,
                translationX = offsetXFraction * 120f,
                translationY = offsetYFraction * 120f,
              ),
          )
          // Circular aperture scrim overlay showing exact circular avatar crop
          Canvas(
            modifier =
              Modifier.fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
          ) {
            drawRect(color = Color.Black.copy(alpha = 0.56f), size = size)
            val radius = size.minDimension * 0.44f
            drawCircle(
              color = Color.Transparent,
              radius = radius,
              center = Offset(size.width / 2f, size.height / 2f),
              blendMode = BlendMode.Clear,
            )
            drawCircle(
              color = Color.White.copy(alpha = 0.9f),
              radius = radius,
              center = Offset(size.width / 2f, size.height / 2f),
              style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f),
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Zoom: ${String.format(java.util.Locale.US, "%.1fx", zoom)}",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
          )
          TextButton(
            onClick = {
              zoom = 1.1f
              offsetXFraction = 0f
              offsetYFraction = 0f
            }
          ) {
            Icon(
              imageVector = Icons.Default.Refresh,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reset", fontSize = 12.sp)
          }
        }
        Slider(
          value = zoom,
          onValueChange = { zoom = it },
          valueRange = 1f..3.5f,
          colors = SliderDefaults.colors(thumbColor = theme.primary, activeTrackColor = theme.primary),
          modifier = Modifier.testTag("avatar_crop_zoom_slider"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(zoom, offsetXFraction, offsetYFraction) },
        colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        modifier = Modifier.testTag("save_cropped_avatar_btn"),
      ) {
        Text("Save Avatar", color = Color.White)
      }
    },
    dismissButton = {
      TextButton(onClick = onCancel) { Text("Cancel") }
    },
  )
}
