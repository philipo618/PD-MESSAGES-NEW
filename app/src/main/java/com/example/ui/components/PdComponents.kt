package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import com.example.domain.ResolvedAvatar
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.AvatarPaletteDark
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdThemeSpec
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun PdGradientHeader(
  title: String,
  subtitle: String? = null,
  onBack: (() -> Unit)? = null,
  leadingContent: (@Composable () -> Unit)? = null,
  actions: (@Composable RowScope.() -> Unit)? = null,
  bottomContent: (@Composable () -> Unit)? = null,
) {
  val theme = LocalPdTheme.current
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .background(Brush.horizontalGradient(listOf(theme.headerStart, theme.headerEnd)))
        .windowInsetsPadding(WindowInsets.statusBars)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (onBack != null) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.testTag("header_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = theme.onHeader,
          )
        }
      }
      if (leadingContent != null) {
        leadingContent()
      }
      Column(
        modifier = Modifier.weight(1f).padding(horizontal = if (onBack == null && leadingContent == null) 12.dp else 4.dp)
      ) {
        Text(
          text = title,
          color = theme.onHeader,
          style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            color = theme.onHeader.copy(alpha = 0.82f),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (actions != null) {
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
      }
    }
    if (bottomContent != null) {
      bottomContent()
    }
  }
}

@Composable
fun ContactAvatar(
  displayName: String,
  photoUri: String?,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
  address: String = displayName,
  isSavedContact: Boolean = true,
  contactId: Long = -1L,
  contactLookupKey: String = "",
  customAvatarRecord: CustomAvatarRecord? = null,
  onAvatarClick: (() -> Unit)? = null,
  onAvatarLongClick: (() -> Unit)? = null,
) {
  val theme = LocalPdTheme.current
  val palette = if (theme.isDark) AvatarPaletteDark else AvatarPalette

  val resolved =
    remember(
      address,
      displayName,
      isSavedContact,
      contactId,
      contactLookupKey,
      photoUri,
      customAvatarRecord,
      palette.size,
    ) {
      ContactAvatarResolver.resolve(
        address = address,
        displayName = displayName,
        isSavedContact = isSavedContact,
        contactId = contactId,
        contactLookupKey = contactLookupKey,
        devicePhotoUri = photoUri,
        paletteSize = palette.size,
        customRecord = customAvatarRecord,
      )
    }

  ResolvedAvatarGraphic(
    resolved = resolved,
    displayName = displayName,
    size = size,
    modifier = modifier,
    onAvatarClick = onAvatarClick,
    onAvatarLongClick = onAvatarLongClick,
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ResolvedAvatarGraphic(
  resolved: ResolvedAvatar,
  displayName: String,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
  onAvatarClick: (() -> Unit)? = null,
  onAvatarLongClick: (() -> Unit)? = null,
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val palette = if (theme.isDark) AvatarPaletteDark else AvatarPalette

  val baseModifier = modifier.size(size).clip(CircleShape)
  val interactiveModifier =
    when {
      onAvatarClick != null && onAvatarLongClick != null ->
        baseModifier.combinedClickable(
          onClick = onAvatarClick,
          onLongClick = onAvatarLongClick,
        )
      onAvatarClick != null -> baseModifier.clickable(onClick = onAvatarClick)
      onAvatarLongClick != null ->
        baseModifier.combinedClickable(
          onClick = {},
          onLongClick = onAvatarLongClick,
        )
      else -> baseModifier
    }

  when (resolved) {
    is ResolvedAvatar.CustomPhoto -> {
      var loadFailed by remember(resolved.filePath) { mutableStateOf(false) }
      val imgReq =
        remember(resolved.filePath) {
          ImageRequest.Builder(context)
            .data(File(resolved.filePath))
            .size(256, 256)
            .crossfade(false)
            .build()
        }
      Box(
        modifier = interactiveModifier.background(theme.incomingBubble),
        contentAlignment = Alignment.Center,
      ) {
        if (!loadFailed) {
          AsyncImage(
            model = imgReq,
            contentDescription = "$displayName custom avatar",
            contentScale = ContentScale.Crop,
            onError = { loadFailed = true },
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          DefaultPersonAvatarContent(size = size)
        }
      }
    }

    is ResolvedAvatar.BuiltIn -> {
      Box(
        modifier = interactiveModifier,
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = resolved.spec.drawableRes),
          contentDescription = "$displayName avatar (${resolved.spec.label})",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    is ResolvedAvatar.ContactPhotoUri -> {
      var loadFailed by remember(resolved.uri) { mutableStateOf(false) }
      val bgColor = palette[resolved.colorIndex % palette.size]
      val imgReq =
        remember(resolved.uri) {
          ImageRequest.Builder(context)
            .data(resolved.uri)
            .size(256, 256)
            .crossfade(false)
            .build()
        }
      Box(
        modifier = interactiveModifier.background(bgColor),
        contentAlignment = Alignment.Center,
      ) {
        if (!loadFailed) {
          AsyncImage(
            model = imgReq,
            contentDescription = "$displayName avatar",
            contentScale = ContentScale.Crop,
            onError = { loadFailed = true },
            modifier = Modifier.fillMaxSize(),
          )
        } else if (!resolved.fallbackInitial.isNullOrBlank()) {
          Text(
            text = resolved.fallbackInitial,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.43f).sp,
            maxLines = 1,
          )
        } else {
          DefaultPersonAvatarContent(size = size)
        }
      }
    }

    is ResolvedAvatar.InitialLetter -> {
      val bgColor = palette[resolved.colorIndex % palette.size]
      Box(
        modifier = interactiveModifier.background(bgColor),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = resolved.initial,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = (size.value * 0.43f).sp,
          maxLines = 1,
        )
      }
    }

    is ResolvedAvatar.DefaultPerson -> {
      val neutralBg =
        if (theme.isDark) theme.incomingBubble else Color(0xFFE5EAF3)
      Box(
        modifier =
          interactiveModifier
            .background(neutralBg)
            .border(1.dp, theme.cardBorder.copy(alpha = 0.85f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        DefaultPersonAvatarContent(size = size)
      }
    }
  }
}

@Composable
private fun DefaultPersonAvatarContent(size: Dp) {
  val theme = LocalPdTheme.current
  Icon(
    imageVector = Icons.Rounded.Person,
    contentDescription = "Default contact avatar",
    tint = theme.textSecondary,
    modifier = Modifier.size(size * 0.56f),
  )
}

@Composable
fun GroupAvatar(
  groupName: String,
  avatarPath: String?,
  size: Dp = 48.dp,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val theme = LocalPdTheme.current
  val palette = if (theme.isDark) AvatarPaletteDark else AvatarPalette
  val bgColor = remember(groupName, palette.size) {
    val idx = abs(groupName.trim().lowercase().hashCode()) % palette.size
    palette[idx]
  }
  val avatarFile = remember(avatarPath) {
    avatarPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
  }
  var loadFailed by remember(avatarPath) { mutableStateOf(false) }

  val baseMod = modifier.size(size).clip(CircleShape)
  val interactiveMod = if (onClick != null) baseMod.clickable(onClick = onClick) else baseMod

  Box(
    modifier = interactiveMod.background(bgColor),
    contentAlignment = Alignment.Center,
  ) {
    if (avatarFile != null && !loadFailed) {
      AsyncImage(
        model = avatarFile,
        contentDescription = "$groupName group photo",
        contentScale = ContentScale.Crop,
        onError = { loadFailed = true },
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      val initial = groupName.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
      Text(
        text = initial,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = (size.value * 0.42f).sp,
        maxLines = 1,
      )
    }
  }
}

@Composable
fun ThemeSwatchCard(
  themeSpec: PdThemeSpec,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeTheme = LocalPdTheme.current
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .padding(4.dp)
        .testTag("theme_card_${themeSpec.id}"),
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .aspectRatio(0.92f)
          .clip(RoundedCornerShape(16.dp))
          .border(
            width = if (selected) 2.5.dp else 1.dp,
            color = if (selected) activeTheme.primary else activeTheme.cardBorder,
            shape = RoundedCornerShape(16.dp),
          )
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
          brush =
            Brush.linearGradient(
              colors = listOf(themeSpec.swatchStart, themeSpec.swatchMid, themeSpec.swatchEnd),
              start = Offset(0f, 0f),
              end = Offset(w, h),
            )
        )
        // Curved glossy wave 1 matching reference swatch style
        val wave1 =
          Path().apply {
            moveTo(0f, h * 0.45f)
            cubicTo(w * 0.32f, h * 0.25f, w * 0.65f, h * 0.65f, w, h * 0.38f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
          }
        drawPath(path = wave1, color = Color.White.copy(alpha = 0.14f))

        val wave2 =
          Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.35f, h * 0.56f, w * 0.70f, h * 0.85f, w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
          }
        drawPath(path = wave2, color = Color.Black.copy(alpha = 0.12f))
      }

      if (selected) {
        Box(
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .padding(6.dp)
              .size(22.dp)
              .clip(CircleShape)
              .background(Color.White)
              .padding(2.dp)
              .clip(CircleShape)
              .background(activeTheme.primary),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Selected theme",
            tint = Color.White,
            modifier = Modifier.size(13.dp),
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = themeSpec.name,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
      color = activeTheme.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (themeSpec.subtitle.isNotBlank()) {
      Text(
        text = themeSpec.subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = activeTheme.textSecondary,
        maxLines = 1,
      )
    }
  }
}

data class BuiltInWallpaper(
  val id: String,
  val label: String,
  val colors: List<Color>,
)

val BUILT_IN_WALLPAPERS =
  listOf(
    BuiltInWallpaper("default", "Theme Default", listOf(Color(0xFFF2F6FC), Color(0xFFE7EFFC))),
    BuiltInWallpaper("ocean_wave", "Ocean Wave", listOf(Color(0xFF0EA5E9), Color(0xFF1D4ED8))),
    BuiltInWallpaper("sunset_dusk", "Warm Dusk", listOf(Color(0xFFF59E0B), Color(0xFF9333EA))),
    BuiltInWallpaper("violet_silk", "Violet Silk", listOf(Color(0xFFC084FC), Color(0xFF6D28D9))),
    BuiltInWallpaper("emerald_leaf", "Forest", listOf(Color(0xFF34D399), Color(0xFF065F46))),
    BuiltInWallpaper("midnight_star", "Midnight", listOf(Color(0xFF0F172A), Color(0xFF1E293B))),
  )

@Composable
fun ChatWallpaperContainer(
  wallpaperId: String,
  customWallpaperPath: String,
  dimAlpha: Float,
  modifier: Modifier = Modifier,
  fitMode: String = "CROP",
  content: @Composable BoxScope.() -> Unit,
) {
  val theme = LocalPdTheme.current
  val scale = if (fitMode == "FIT") ContentScale.Fit else ContentScale.Crop
  var customLoadFailed by remember(customWallpaperPath) { mutableStateOf(false) }

  Box(modifier = modifier.background(theme.chatBackground)) {
    if (
      wallpaperId == "custom" &&
        customWallpaperPath.isNotBlank() &&
        File(customWallpaperPath).exists() &&
        !customLoadFailed
    ) {
      AsyncImage(
        model = File(customWallpaperPath),
        contentDescription = null,
        contentScale = scale,
        onError = { customLoadFailed = true },
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              if (theme.isDark) Color.Black.copy(alpha = dimAlpha.coerceIn(0.15f, 0.7f))
              else Color.White.copy(alpha = dimAlpha.coerceIn(0f, 0.7f))
            )
      )
    } else if (wallpaperId != "default" && wallpaperId != "custom") {
      val wp = BUILT_IN_WALLPAPERS.firstOrNull { it.id == wallpaperId }
      if (wp != null) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Brush.verticalGradient(wp.colors))
              .background(
                if (theme.isDark) Color.Black.copy(alpha = maxOf(0.25f, dimAlpha))
                else Color.White.copy(alpha = maxOf(0.28f, dimAlpha))
              )
        )
      }
    }
    content()
  }
}

object PdDateFormatter {
  private val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
  private val dateShortFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
  private val fullFmt = SimpleDateFormat("EEE, d MMM yyyy • h:mm a", Locale.getDefault())

  fun formatConversationTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val sameDay =
      now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return timeFmt.format(Date(timestampMs))

    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday =
      yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "Yesterday"

    return dateShortFmt.format(Date(timestampMs))
  }

  fun formatBubbleTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return timeFmt.format(Date(timestampMs))
  }

  fun formatFull(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    return fullFmt.format(Date(timestampMs))
  }
}
