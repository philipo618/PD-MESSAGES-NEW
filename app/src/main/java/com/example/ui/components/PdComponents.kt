package com.example.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import com.example.domain.ModernAvatarStyle
import com.example.domain.ResolvedAvatar
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.AvatarPaletteDark
import com.example.ui.theme.LocalPdDefaultAvatarStyle
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdThemeCatalog
import com.example.ui.theme.PdThemeSpec
import com.example.ui.theme.ThemeArtworkStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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
  defaultAvatarStyle: ModernAvatarStyle = LocalPdDefaultAvatarStyle.current,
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
    defaultAvatarStyle = defaultAvatarStyle,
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
  defaultAvatarStyle: ModernAvatarStyle = LocalPdDefaultAvatarStyle.current,
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current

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
          ModernAvatarOrb(
            style = defaultAvatarStyle,
            showContrastScrim = true,
            modifier = Modifier.fillMaxSize(),
          )
          DefaultPersonAvatarContent(size = size, tint = Color.White)
        }
      }
    }

    is ResolvedAvatar.BuiltIn -> {
      val modernStyle = ModernAvatarStyle.fromBuiltInId(resolved.spec.id)
      Box(
        modifier =
          interactiveModifier.semantics {
            contentDescription = "$displayName avatar (${resolved.spec.label})"
          },
        contentAlignment = Alignment.Center,
      ) {
        if (modernStyle != null) {
          ModernAvatarOrb(
            style = modernStyle,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Image(
            painter = painterResource(id = resolved.spec.drawableRes),
            contentDescription = "$displayName avatar (${resolved.spec.label})",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }

    is ResolvedAvatar.ContactPhotoUri -> {
      var loadFailed by remember(resolved.uri) { mutableStateOf(false) }
      val imgReq =
        remember(resolved.uri) {
          ImageRequest.Builder(context)
            .data(resolved.uri)
            .size(256, 256)
            .crossfade(false)
            .build()
        }
      Box(
        modifier = interactiveModifier,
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
        } else {
          ModernAvatarOrb(
            style = defaultAvatarStyle,
            colorIndex = resolved.colorIndex,
            showContrastScrim = true,
            modifier = Modifier.fillMaxSize(),
          )
          if (!resolved.fallbackInitial.isNullOrBlank()) {
            Text(
              text = resolved.fallbackInitial,
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = (size.value * 0.43f).sp,
              maxLines = 1,
            )
          } else {
            DefaultPersonAvatarContent(size = size, tint = Color.White)
          }
        }
      }
    }

    is ResolvedAvatar.InitialLetter -> {
      Box(
        modifier =
          interactiveModifier.semantics {
            contentDescription = "$displayName avatar (${defaultAvatarStyle.label})"
          },
        contentAlignment = Alignment.Center,
      ) {
        ModernAvatarOrb(
          style = defaultAvatarStyle,
          colorIndex = resolved.colorIndex,
          showContrastScrim = true,
          modifier = Modifier.fillMaxSize(),
        )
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
      Box(
        modifier =
          interactiveModifier.semantics {
            contentDescription = "Default contact avatar (${defaultAvatarStyle.label})"
          },
        contentAlignment = Alignment.Center,
      ) {
        ModernAvatarOrb(
          style = defaultAvatarStyle,
          showContrastScrim = true,
          modifier = Modifier.fillMaxSize(),
        )
        DefaultPersonAvatarContent(size = size, tint = Color.White)
      }
    }
  }
}

@Composable
private fun DefaultPersonAvatarContent(
  size: Dp,
  tint: Color = Color.White,
) {
  Icon(
    imageVector = Icons.Rounded.Person,
    contentDescription = "Default contact avatar",
    tint = tint,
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
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .aspectRatio(0.92f)
        .clip(RoundedCornerShape(16.dp))
        .border(
          width = if (selected) 2.5.dp else 1.dp,
          color = if (selected) activeTheme.primary else activeTheme.cardBorder,
          shape = RoundedCornerShape(16.dp),
        )
        .clickable(onClick = onClick)
        .testTag("theme_card_${themeSpec.id}"),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawThemeArtwork(themeSpec = themeSpec, ambientAlpha = 1f)
    }

    // Bottom dark/frosted pill label inside card matching mockup
    val useDarkPill =
      themeSpec.artworkStyle !in setOf(ThemeArtworkStyle.FLORAL_ELEGANCE, ThemeArtworkStyle.DIAMOND)
    Box(
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .fillMaxWidth()
          .background(
            Brush.verticalGradient(
              listOf(
                Color.Transparent,
                if (useDarkPill) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.85f),
              )
            )
          )
          .padding(horizontal = 6.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = themeSpec.name,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 11.5.sp),
        color = if (useDarkPill) Color.White else Color(0xFF0F172A),
        maxLines = 1,
        textAlign = TextAlign.Center,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (themeSpec.id == PdThemeCatalog.Galaxy.id || themeSpec.subtitle.equals("Default", ignoreCase = true)) {
      Box(
        modifier =
          Modifier.align(Alignment.TopStart)
            .padding(6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("theme_default_badge_${themeSpec.id}"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Default",
          color = Color.White,
          fontSize = 9.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
      }
    }

    if (selected) {
      Box(
        modifier =
          Modifier.align(Alignment.TopEnd)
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
}

private fun DrawScope.drawThemeArtwork(themeSpec: PdThemeSpec, ambientAlpha: Float) {
  val w = size.width
  val h = size.height

  drawRect(
    brush =
      Brush.linearGradient(
        colors = listOf(themeSpec.swatchStart, themeSpec.swatchMid, themeSpec.swatchEnd),
        start = Offset(0f, 0f),
        end = Offset(w, h),
      ),
    alpha = ambientAlpha,
  )

  when (themeSpec.artworkStyle) {
    ThemeArtworkStyle.BLUE_WAVES,
    ThemeArtworkStyle.DARK_BLUE_WAVES,
    ThemeArtworkStyle.BLACK_WAVES -> {
      val wave1 =
        Path().apply {
          moveTo(0f, h * 0.42f)
          cubicTo(w * 0.30f, h * 0.22f, w * 0.65f, h * 0.64f, w, h * 0.36f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(wave1, color = Color.White.copy(alpha = 0.16f * ambientAlpha))
      val wave2 =
        Path().apply {
          moveTo(0f, h * 0.68f)
          cubicTo(w * 0.38f, h * 0.50f, w * 0.72f, h * 0.85f, w, h * 0.64f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(wave2, color = themeSpec.accent.copy(alpha = 0.22f * ambientAlpha))
    }

    ThemeArtworkStyle.PINK_HEART -> {
      drawCircle(Color.White.copy(alpha = 0.22f * ambientAlpha), radius = w * 0.18f, center = Offset(w * 0.22f, h * 0.24f))
      drawCircle(Color.White.copy(alpha = 0.16f * ambientAlpha), radius = w * 0.12f, center = Offset(w * 0.78f, h * 0.30f))
      drawCircle(Color.White.copy(alpha = 0.14f * ambientAlpha), radius = w * 0.15f, center = Offset(w * 0.68f, h * 0.74f))
      val heart =
        Path().apply {
          val cx = w * 0.50f
          val cy = h * 0.44f
          val r = minOf(w, h) * 0.24f
          moveTo(cx, cy + r * 0.95f)
          cubicTo(cx - r * 1.45f, cy + r * 0.10f, cx - r * 0.95f, cy - r * 0.95f, cx, cy - r * 0.25f)
          cubicTo(cx + r * 0.95f, cy - r * 0.95f, cx + r * 1.45f, cy + r * 0.10f, cx, cy + r * 0.95f)
          close()
        }
      drawPath(
        heart,
        brush = Brush.verticalGradient(listOf(Color(0xFFFFE4F2), Color(0xFFF472B6))),
        alpha = 0.92f * ambientAlpha,
      )
    }

    ThemeArtworkStyle.ROSE_GARDEN -> {
      // Foliage & layered crimson rose blossoms
      drawCircle(Color(0xFF14532D).copy(alpha = 0.65f * ambientAlpha), radius = w * 0.32f, center = Offset(w * 0.18f, h * 0.72f))
      drawCircle(Color(0xFF166534).copy(alpha = 0.55f * ambientAlpha), radius = w * 0.28f, center = Offset(w * 0.84f, h * 0.68f))
      val centers = listOf(Offset(w * 0.34f, h * 0.34f), Offset(w * 0.68f, h * 0.38f), Offset(w * 0.48f, h * 0.58f))
      centers.forEachIndexed { idx, c ->
        val rad = minOf(w, h) * (if (idx == 2) 0.20f else 0.17f)
        drawCircle(Color(0xFF881337), radius = rad, center = c, alpha = 0.92f * ambientAlpha)
        drawCircle(Color(0xFFE11D48), radius = rad * 0.72f, center = Offset(c.x - rad * 0.08f, c.y - rad * 0.08f), alpha = 0.92f * ambientAlpha)
        drawCircle(Color(0xFFFB7185), radius = rad * 0.38f, center = c, alpha = 0.90f * ambientAlpha)
      }
    }

    ThemeArtworkStyle.PURPLE_ROYAL -> {
      drawCircle(Color(0xFFA855F7).copy(alpha = 0.26f * ambientAlpha), radius = w * 0.42f, center = Offset(w * 0.5f, h * 0.42f))
      // Golden Crown
      val cx = w * 0.50f
      val cy = h * 0.48f
      val cw = w * 0.48f
      val ch = h * 0.24f
      val crown =
        Path().apply {
          moveTo(cx - cw * 0.45f, cy + ch * 0.45f)
          lineTo(cx - cw * 0.52f, cy - ch * 0.30f)
          lineTo(cx - cw * 0.22f, cy + ch * 0.05f)
          lineTo(cx, cy - ch * 0.52f)
          lineTo(cx + cw * 0.22f, cy + ch * 0.05f)
          lineTo(cx + cw * 0.52f, cy - ch * 0.30f)
          lineTo(cx + cw * 0.45f, cy + ch * 0.45f)
          close()
        }
      drawPath(
        crown,
        brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), Color(0xFFD97706))),
        alpha = ambientAlpha,
      )
      drawCircle(Color(0xFFFDE047), radius = w * 0.032f, center = Offset(cx, cy - ch * 0.56f), alpha = ambientAlpha)
    }

    ThemeArtworkStyle.GREEN_EMERALD -> {
      val leaf1 =
        Path().apply {
          moveTo(w * 0.12f, h * 0.72f)
          quadraticTo(w * 0.24f, h * 0.18f, w * 0.74f, h * 0.26f)
          quadraticTo(w * 0.58f, h * 0.78f, w * 0.12f, h * 0.72f)
          close()
        }
      drawPath(leaf1, Color(0xFF6EE7B7).copy(alpha = 0.34f * ambientAlpha))
      val leaf2 =
        Path().apply {
          moveTo(w * 0.30f, h * 0.85f)
          quadraticTo(w * 0.44f, h * 0.34f, w * 0.90f, h * 0.42f)
          quadraticTo(w * 0.74f, h * 0.92f, w * 0.30f, h * 0.85f)
          close()
        }
      drawPath(leaf2, Color(0xFF10B981).copy(alpha = 0.52f * ambientAlpha))
      drawLine(
        color = Color(0xFFA7F3D0).copy(alpha = 0.65f * ambientAlpha),
        start = Offset(w * 0.18f, h * 0.68f),
        end = Offset(w * 0.68f, h * 0.30f),
        strokeWidth = 2.dp.toPx(),
      )
    }

    ThemeArtworkStyle.SUNSET_GLOW -> {
      // Glowing Sun + horizon reflection + palm silhouette
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFEF08A), Color(0xFFF97316).copy(alpha = 0f))),
        radius = w * 0.34f,
        center = Offset(w * 0.45f, h * 0.48f),
        alpha = ambientAlpha,
      )
      drawCircle(Color(0xFFFEF08A), radius = w * 0.16f, center = Offset(w * 0.45f, h * 0.48f), alpha = 0.9f * ambientAlpha)
      // Palm silhouette
      drawLine(Color(0xFF2D1609).copy(alpha = 0.75f * ambientAlpha), Offset(w * 0.76f, h * 0.86f), Offset(w * 0.66f, h * 0.32f), strokeWidth = 3.dp.toPx())
      for (ang in listOf(-150, -110, -40, 10, 45)) {
        val rad = ang * PI / 180.0
        drawLine(
          color = Color(0xFF2D1609).copy(alpha = 0.75f * ambientAlpha),
          start = Offset(w * 0.66f, h * 0.32f),
          end = Offset(w * 0.66f + (cos(rad) * w * 0.24f).toFloat(), h * 0.32f + (sin(rad) * w * 0.20f).toFloat()),
          strokeWidth = 2.2.dp.toPx(),
        )
      }
    }

    ThemeArtworkStyle.OCEAN_BREEZE -> {
      val crest =
        Path().apply {
          moveTo(0f, h * 0.65f)
          cubicTo(w * 0.25f, h * 0.25f, w * 0.68f, h * 0.18f, w * 0.76f, h * 0.46f)
          cubicTo(w * 0.82f, h * 0.64f, w * 0.55f, h * 0.72f, w * 0.46f, h * 0.56f)
          cubicTo(w * 0.40f, h * 0.44f, w * 0.56f, h * 0.38f, w * 0.62f, h * 0.46f)
          lineTo(w, h * 0.76f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(crest, Color(0xFFE0F2FE).copy(alpha = 0.42f * ambientAlpha))
      drawCircle(Color.White.copy(alpha = 0.65f * ambientAlpha), radius = 3.dp.toPx(), center = Offset(w * 0.68f, h * 0.30f))
      drawCircle(Color.White.copy(alpha = 0.55f * ambientAlpha), radius = 2.dp.toPx(), center = Offset(w * 0.78f, h * 0.36f))
    }

    ThemeArtworkStyle.AURORA -> {
      val ribbon1 =
        Path().apply {
          moveTo(w * 0.12f, 0f)
          cubicTo(w * 0.28f, h * 0.30f, w * 0.08f, h * 0.55f, w * 0.34f, h * 0.78f)
          lineTo(w * 0.56f, h * 0.78f)
          cubicTo(w * 0.34f, h * 0.50f, w * 0.54f, h * 0.25f, w * 0.42f, 0f)
          close()
        }
      drawPath(
        ribbon1,
        brush = Brush.verticalGradient(listOf(Color(0xFFA7F3D0), Color(0xFF34D399), Color(0xFF8B5CF6))),
        alpha = 0.68f * ambientAlpha,
      )
      val hill =
        Path().apply {
          moveTo(0f, h * 0.84f)
          lineTo(w * 0.38f, h * 0.74f)
          lineTo(w, h * 0.86f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(hill, Color(0xFF040B1A).copy(alpha = 0.88f * ambientAlpha))
    }

    ThemeArtworkStyle.GOLD_LUXURY -> {
      val ribbon =
        Path().apply {
          moveTo(0f, h * 0.70f)
          cubicTo(w * 0.30f, h * 0.30f, w * 0.70f, h * 0.65f, w, h * 0.24f)
        }
      drawPath(ribbon, color = Color(0xFFFDE047).copy(alpha = 0.65f * ambientAlpha), style = Stroke(width = 3.dp.toPx()))
      listOf(Offset(w * 0.28f, h * 0.34f), Offset(w * 0.66f, h * 0.28f), Offset(w * 0.52f, h * 0.58f)).forEach { pt ->
        drawCircle(Color(0xFFFEF08A), radius = 3.5.dp.toPx(), center = pt, alpha = 0.90f * ambientAlpha)
      }
    }

    ThemeArtworkStyle.FLORAL_ELEGANCE -> {
      drawLine(
        color = Color(0xFF6B9071).copy(alpha = 0.65f * ambientAlpha),
        start = Offset(w * 0.20f, h * 0.78f),
        end = Offset(w * 0.78f, h * 0.24f),
        strokeWidth = 2.5.dp.toPx(),
      )
      val c = Offset(w * 0.52f, h * 0.44f)
      val petalR = minOf(w, h) * 0.14f
      for (i in 0 until 6) {
        val a = i * (PI / 3.0)
        val px = c.x + (cos(a) * petalR * 0.85f).toFloat()
        val py = c.y + (sin(a) * petalR * 0.85f).toFloat()
        drawCircle(Color(0xFFF9A8D4), radius = petalR * 0.72f, center = Offset(px, py), alpha = 0.92f * ambientAlpha)
      }
      drawCircle(Color(0xFFFDE047), radius = petalR * 0.42f, center = c, alpha = 0.95f * ambientAlpha)
    }

    ThemeArtworkStyle.MIDNIGHT -> {
      // Stars + glowing crescent moon + soft night cloud
      listOf(Offset(w * 0.20f, h * 0.22f), Offset(w * 0.78f, h * 0.26f), Offset(w * 0.66f, h * 0.44f), Offset(w * 0.30f, h * 0.42f)).forEach { pt ->
        drawCircle(Color(0xFFE0E7FF), radius = 1.6.dp.toPx(), center = pt, alpha = 0.85f * ambientAlpha)
      }
      val moonCenter = Offset(w * 0.48f, h * 0.34f)
      drawCircle(Color(0xFFE0E7FF), radius = w * 0.14f, center = moonCenter, alpha = 0.95f * ambientAlpha)
      drawCircle(themeSpec.swatchMid, radius = w * 0.12f, center = Offset(moonCenter.x + w * 0.055f, moonCenter.y - w * 0.03f), alpha = ambientAlpha)
      drawOval(Color(0xFF1E293B).copy(alpha = 0.75f * ambientAlpha), topLeft = Offset(w * 0.12f, h * 0.62f), size = Size(w * 0.76f, h * 0.16f))
    }

    ThemeArtworkStyle.GALAXY -> {
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFF472B6), Color(0xFF7E22CE).copy(alpha = 0.4f), Color.Transparent)),
        radius = w * 0.46f,
        center = Offset(w * 0.50f, h * 0.45f),
        alpha = ambientAlpha,
      )
      listOf(
        Offset(w * 0.22f, h * 0.22f),
        Offset(w * 0.75f, h * 0.20f),
        Offset(w * 0.36f, h * 0.58f),
        Offset(w * 0.70f, h * 0.62f),
        Offset(w * 0.50f, h * 0.30f),
      ).forEach { pt ->
        drawCircle(Color.White, radius = 1.5.dp.toPx(), center = pt, alpha = 0.9f * ambientAlpha)
      }
    }

    ThemeArtworkStyle.DIAMOND -> {
      val cx = w * 0.50f
      val cy = h * 0.46f
      val dw = w * 0.46f
      val dh = h * 0.34f
      val crystal =
        Path().apply {
          moveTo(cx - dw * 0.32f, cy - dh * 0.36f)
          lineTo(cx + dw * 0.32f, cy - dh * 0.36f)
          lineTo(cx + dw * 0.52f, cy - dh * 0.04f)
          lineTo(cx, cy + dh * 0.54f)
          lineTo(cx - dw * 0.52f, cy - dh * 0.04f)
          close()
        }
      drawPath(
        crystal,
        brush = Brush.verticalGradient(listOf(Color.White, Color(0xFF7DD3FC), Color(0xFF0284C7))),
        alpha = 0.92f * ambientAlpha,
      )
      drawLine(Color.White, Offset(cx - dw * 0.50f, cy - dh * 0.04f), Offset(cx + dw * 0.50f, cy - dh * 0.04f), strokeWidth = 1.4.dp.toPx(), alpha = ambientAlpha)
      drawLine(Color.White, Offset(cx, cy - dh * 0.36f), Offset(cx, cy + dh * 0.52f), strokeWidth = 1.2.dp.toPx(), alpha = 0.8f * ambientAlpha)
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
    } else {
      // Subtle ambient theme-matched backdrop on Theme Default wallpaper
      Canvas(modifier = Modifier.fillMaxSize()) {
        drawThemeArtwork(themeSpec = theme, ambientAlpha = if (theme.isDark) 0.16f else 0.08f)
      }
    }
    content()
  }
}

@Composable
fun rememberIs24HourFormat(): Boolean {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var is24Hour by remember(context) {
    mutableStateOf(runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false))
  }

  DisposableEffect(context, lifecycleOwner) {
    val refresh = {
      is24Hour = runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false)
    }
    refresh()

    val lifecycleObserver = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        refresh()
      }
    }
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

    val timeReceiver = object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        refresh()
      }
    }
    val filter = IntentFilter().apply {
      addAction(Intent.ACTION_TIME_CHANGED)
      addAction(Intent.ACTION_TIMEZONE_CHANGED)
    }
    runCatching {
      ContextCompat.registerReceiver(
        context,
        timeReceiver,
        filter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
    }

    val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
      override fun onChange(selfChange: Boolean) {
        refresh()
      }
    }
    runCatching {
      Settings.System.getUriFor(Settings.System.TIME_12_24)?.let { uri ->
        context.contentResolver.registerContentObserver(uri, false, contentObserver)
      }
    }

    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      runCatching { context.unregisterReceiver(timeReceiver) }
      runCatching { context.contentResolver.unregisterContentObserver(contentObserver) }
    }
  }
  return is24Hour
}

object PdDateFormatter {
  private const val TIME_PATTERN_12H = "h:mm a"
  private const val TIME_PATTERN_24H = "HH:mm"
  private const val DATE_SHORT_PATTERN = "EEE, d MMM"

  private fun timePattern(is24Hour: Boolean, locale: Locale = Locale.getDefault()): String {
    val skeleton = if (is24Hour) "HH:mm" else "h:mm a"
    val fallback = if (is24Hour) TIME_PATTERN_24H else TIME_PATTERN_12H
    val resolved = runCatching { DateFormat.getBestDateTimePattern(locale, skeleton) }.getOrNull()
    return if (resolved.isNullOrBlank() || !resolved.contains(':')) fallback else resolved
  }

  private fun formatTime(timestampMs: Long, is24Hour: Boolean): String {
    val locale = Locale.getDefault()
    return SimpleDateFormat(timePattern(is24Hour, locale), locale).format(Date(timestampMs))
  }

  @JvmOverloads
  fun formatConversationTime(timestampMs: Long, is24Hour: Boolean = false): String {
    if (timestampMs <= 0L) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val sameDay =
      now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (sameDay) return formatTime(timestampMs, is24Hour)

    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val isYesterday =
      yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return "Yesterday"

    val locale = Locale.getDefault()
    return SimpleDateFormat(DATE_SHORT_PATTERN, locale).format(Date(timestampMs))
  }

  fun formatConversationTime(timestampMs: Long, context: Context): String {
    val is24Hour = runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false)
    return formatConversationTime(timestampMs, is24Hour)
  }

  @JvmOverloads
  fun formatBubbleTime(timestampMs: Long, is24Hour: Boolean = false): String {
    if (timestampMs <= 0L) return ""
    return formatTime(timestampMs, is24Hour)
  }

  fun formatBubbleTime(timestampMs: Long, context: Context): String {
    val is24Hour = runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false)
    return formatBubbleTime(timestampMs, is24Hour)
  }

  @JvmOverloads
  fun formatFull(timestampMs: Long, is24Hour: Boolean = false): String {
    if (timestampMs <= 0L) return ""
    val locale = Locale.getDefault()
    val datePart = SimpleDateFormat("$DATE_SHORT_PATTERN yyyy", locale).format(Date(timestampMs))
    return "$datePart • ${formatTime(timestampMs, is24Hour)}"
  }

  fun formatFull(timestampMs: Long, context: Context): String {
    val is24Hour = runCatching { DateFormat.is24HourFormat(context) }.getOrDefault(false)
    return formatFull(timestampMs, is24Hour)
  }
}
