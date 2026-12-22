package com.example.ui.screens

import android.net.Uri
import android.telecom.CallAudioState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.UserPreferences
import com.example.domain.ContactInfo
import com.example.telecom.CallBackgroundOption
import com.example.telecom.CallCardStyle
import com.example.telecom.CallAvatarModel
import com.example.telecom.CallAvatarResolver
import com.example.telecom.CallDialerHelper
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.CallUiState
import com.example.telecom.ManagedCallState
import com.example.ui.components.EdgeLightingOverlay
import com.example.ui.theme.LocalPdPhoneTypography
import com.example.ui.theme.LocalPdTheme
import java.io.File
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pure helper exposed for unit testing the 360-degree swipe-to-answer threshold.
 */
fun isSwipeAnswerTriggered(offsetX: Float, offsetY: Float, thresholdPx: Float): Boolean {
  if (thresholdPx <= 0f) return false
  return hypot(offsetX.toDouble(), offsetY.toDouble()) >= thresholdPx.toDouble()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScreen(
  callState: CallUiState,
  preferences: UserPreferences,
  contacts: List<ContactInfo>,
  onAnswerCall: () -> Unit,
  onRejectOrEndCall: () -> Unit,
  onToggleHold: () -> Unit,
  onToggleMute: () -> Unit,
  onToggleSpeaker: () -> Unit,
  onSelectAudioRoute: (Int) -> Unit,
  onSwapCalls: () -> Unit,
  onMergeCalls: () -> Unit,
  onPlayDtmf: (Char) -> Unit,
  onStopDtmf: () -> Unit,
  onDialAdditionalNumber: (String) -> Unit,
  onOpenSystemDialer: () -> Unit,
  onClearStatusMessage: () -> Unit,
  onDismissCallScreen: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val phoneType = LocalPdPhoneTypography.current
  val callFont = if (phoneType.customEnabled) phoneType.fontFamily else FontFamily.SansSerif
  val callPrimaryText =
    if (phoneType.customEnabled) phoneType.textColorOverride ?: if (theme.isDark) Color.White else theme.textPrimary
    else if (theme.isDark) Color.White else theme.textPrimary
  val callSecondaryText =
    if (phoneType.customEnabled) phoneType.secondaryTextColorOverride ?: if (theme.isDark) Color.White.copy(alpha = 0.72f) else theme.textSecondary
    else if (theme.isDark) Color.White.copy(alpha = 0.72f) else theme.textSecondary

  val cardStyle = remember(preferences.callCardStyleId) { CallCardStyle.fromId(preferences.callCardStyleId) }
  val backgroundOption =
    remember(preferences.callBackgroundId) { CallBackgroundOption.fromId(preferences.callBackgroundId) }

  var showKeypadSheet by remember { mutableStateOf(false) }
  var showContactsSheet by remember { mutableStateOf(false) }
  var showAddCallSheet by remember { mutableStateOf(false) }
  var showAudioRouteSheet by remember { mutableStateOf(false) }

  val primary = callState.primaryCall
  val secondary = callState.secondaryCall

  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(primary?.state, primary?.connectTimeMillis) {
    if (primary?.state == ManagedCallState.ACTIVE && primary.connectTimeMillis > 0L) {
      while (true) {
        nowMillis = System.currentTimeMillis()
        delay(500L)
      }
    }
  }

  val elapsedFormatted =
    remember(primary?.state, primary?.connectTimeMillis, nowMillis) {
      if (primary != null && primary.state == ManagedCallState.ACTIVE && primary.connectTimeMillis > 0L) {
        val totalSec = ((nowMillis - primary.connectTimeMillis) / 1000L).coerceAtLeast(0L)
        val hrs = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        if (hrs > 0L) String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        else String.format(Locale.US, "%d:%02d", mins, secs)
      } else {
        null
      }
    }

  val isIncoming = primary?.state == ManagedCallState.RINGING

  Box(modifier = Modifier.fillMaxSize().background(theme.background)) {
    CallBackgroundLayer(
      option = backgroundOption,
      customBackgroundPath = preferences.callCustomBackgroundPath,
      isDarkTheme = theme.isDark,
      themeBackground = theme.background,
      themePrimary = theme.primary,
      isIncoming = isIncoming,
    )

    if (preferences.callEdgeLightingEnabled && primary != null && !primary.state.isTerminal) {
      EdgeLightingOverlay(
        triggerKey = primary.callId.hashCode().toLong().coerceAtLeast(1L),
        enabled = true,
        styleId = preferences.edgeLightingStyle,
        patternId = preferences.edgeLightingPatternId,
        durationSec = preferences.edgeLightingDurationSec,
        speed = preferences.edgeLightingSpeed,
        intensity = preferences.edgeLightingIntensity,
        continuous = true,
      )
    }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .windowInsetsPadding(WindowInsets.statusBars)
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(horizontal = 22.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      if (primary == null) {
        Spacer(modifier = Modifier.weight(1f))
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(24.dp),
          modifier =
            Modifier.widthIn(max = 420.dp)
              .fillMaxWidth()
              .border(1.dp, theme.cardBorder, RoundedCornerShape(24.dp)),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "Call Ended",
              color = callPrimaryText,
              fontFamily = callFont,
              fontSize = 21.sp,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "No active SIM call.",
              color = callSecondaryText,
              fontFamily = callFont,
              fontSize = 14.sp,
            )
            Spacer(modifier = Modifier.height(14.dp))
            TextButton(onClick = onDismissCallScreen) {
              Text("Close", color = theme.primary, fontWeight = FontWeight.SemiBold)
            }
          }
        }
        Spacer(modifier = Modifier.weight(1f))
      } else if (isIncoming) {
        // ============================================================
        // INCOMING CALL SCREEN (Reference 1: Glowing Blue Pulsing Ring)
        // ============================================================
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "${primary.carrierName} • INCOMING CALL",
          color = if (theme.isDark) Color(0xFF7DD3FC) else theme.primary,
          fontFamily = callFont,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.2.sp,
          modifier = Modifier.testTag("call_carrier_status"),
        )

        Spacer(modifier = Modifier.weight(0.55f))

        PulsingIncomingAvatar(
          call = primary,
          ringAccent = if (theme.isDark) Color(0xFF38BDF8) else theme.primary,
        )

        Spacer(modifier = Modifier.height(26.dp))

        Text(
          text = primary.contactDisplayName,
          color = callPrimaryText,
          fontFamily = callFont,
          fontSize = 30.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(horizontal = 12.dp).testTag("call_caller_name"),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = primary.phoneNumber,
          color = callSecondaryText,
          fontFamily = callFont,
          fontSize = 15.sp,
          modifier = Modifier.testTag("call_footer_status"),
        )

        Spacer(modifier = Modifier.weight(1f))

        IncomingCallSwipeControls(
          callId = primary.callId,
          textColor = callPrimaryText,
          secondaryTextColor = callSecondaryText,
          fontFamily = callFont,
          onAnswer = onAnswerCall,
          onDecline = onRejectOrEndCall,
          modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(bottom = 18.dp),
        )
      } else {
        // ============================================================
        // ACTIVE / DIALING CALL SCREEN (Reference 2: Clean 2x3 Card)
        // ============================================================
        Column(
          modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Spacer(modifier = Modifier.height(14.dp))
          if (secondary != null) {
            SecondaryCallBar(
              secondary = secondary,
              style = cardStyle,
              isDark = theme.isDark,
              textColor = callPrimaryText,
              secondaryColor = callSecondaryText,
              onSwap = onSwapCalls,
              onMerge = onMergeCalls,
            )
            Spacer(modifier = Modifier.height(14.dp))
          }

          ActiveCallerHero(
            call = primary,
            elapsedFormatted = elapsedFormatted,
            textColor = callPrimaryText,
            secondaryColor = callSecondaryText,
            accentColor = theme.primary,
            fontFamily = callFont,
          )
        }

        Spacer(modifier = Modifier.weight(1f))

        val isHolding = primary.state == ManagedCallState.HOLDING
        ActiveCallCardControls(
          isMuted = callState.isMuted,
          isHolding = isHolding,
          isSpeaker = callState.isSpeakerOn,
          isBluetooth = callState.isBluetoothOn,
          hasSecondaryCall = secondary != null,
          canHold = primary.canHold || isHolding,
          isDark = theme.isDark,
          surfaceColor = if (theme.isDark) Color(0xFF14171D) else theme.surface,
          borderColor = if (theme.isDark) Color.White.copy(alpha = 0.08f) else theme.cardBorder,
          iconColor = if (theme.isDark) Color.White else theme.textPrimary,
          secondaryTextColor = callSecondaryText,
          fontFamily = callFont,
          onSpeaker = onToggleSpeaker,
          onAudioOrSwap = {
            if (secondary != null) onSwapCalls() else showAudioRouteSheet = true
          },
          onAddCall = { showAddCallSheet = true },
          onKeypad = { showKeypadSheet = true },
          onHold = onToggleHold,
          onMute = onToggleMute,
          onEndCall = onRejectOrEndCall,
          modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(bottom = 14.dp),
        )
      }
    }
  }

  if (showKeypadSheet) {
    CallDtmfKeypadSheet(
      isDark = theme.isDark,
      containerColor = if (theme.isDark) Color(0xFF0F1629) else theme.surface,
      contentColor = callPrimaryText,
      borderColor = if (theme.isDark) Color.White.copy(alpha = 0.14f) else theme.cardBorder,
      onDismiss = { showKeypadSheet = false },
      onPressDigit = onPlayDtmf,
      onReleaseDigit = onStopDtmf,
    )
  }

  if (showContactsSheet || showAddCallSheet) {
    val isAddingCall = showAddCallSheet
    CallContactsSheet(
      title = if (isAddingCall) "Add Call" else "Contacts",
      contacts = contacts,
      allowManualDial = isAddingCall,
      isDark = theme.isDark,
      containerColor = if (theme.isDark) Color(0xFF0F1629) else theme.surface,
      contentColor = callPrimaryText,
      secondaryColor = callSecondaryText,
      accentColor = theme.primary,
      onDismiss = {
        showContactsSheet = false
        showAddCallSheet = false
      },
      onSelectNumber = { num ->
        showContactsSheet = false
        showAddCallSheet = false
        onDialAdditionalNumber(num)
      },
      onOpenSystemDialer = {
        showContactsSheet = false
        showAddCallSheet = false
        onOpenSystemDialer()
      },
    )
  }

  if (showAudioRouteSheet) {
    CallAudioRouteSheet(
      currentRoute = callState.audioRoute,
      supportedMask = callState.supportedAudioRoutes,
      isDark = theme.isDark,
      containerColor = if (theme.isDark) Color(0xFF0F1629) else theme.surface,
      contentColor = callPrimaryText,
      accentColor = theme.primary,
      onDismiss = { showAudioRouteSheet = false },
      onSelectRoute = { route ->
        onSelectAudioRoute(route)
        showAudioRouteSheet = false
      },
    )
  }

  if (!callState.statusMessage.isNullOrBlank()) {
    AlertDialog(
      onDismissRequest = onClearStatusMessage,
      title = { Text("Call Notice") },
      text = { Text(callState.statusMessage) },
      confirmButton = {
        TextButton(onClick = onClearStatusMessage) { Text("OK") }
      },
    )
  }
}

@Composable
private fun CallBackgroundLayer(
  option: CallBackgroundOption,
  customBackgroundPath: String,
  isDarkTheme: Boolean,
  themeBackground: Color,
  themePrimary: Color,
  isIncoming: Boolean,
) {
  val context = LocalContext.current
  val isReadableCustom =
    remember(option, customBackgroundPath) {
      option == CallBackgroundOption.CUSTOM &&
        CallDialerHelper.isCallBackgroundReadable(context, customBackgroundPath)
    }
  var imageLoadFailed by remember(customBackgroundPath) { mutableStateOf(false) }

  if (isReadableCustom && !imageLoadFailed) {
    val imageModel =
      remember(customBackgroundPath) {
        if (customBackgroundPath.startsWith("content://", ignoreCase = true) ||
          customBackgroundPath.startsWith("file://", ignoreCase = true)
        ) {
          Uri.parse(customBackgroundPath)
        } else {
          Uri.fromFile(File(customBackgroundPath))
        }
      }
    Box(modifier = Modifier.fillMaxSize()) {
      AsyncImage(
        model = imageModel,
        contentDescription = "Custom call wallpaper",
        contentScale = ContentScale.Crop,
        onError = { imageLoadFailed = true },
        modifier = Modifier.fillMaxSize(),
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(Color(0x88050814), Color(0x44050814), Color(0xBB050814))
              )
            )
      )
    }
    return
  }

  if (!isDarkTheme) {
    Canvas(modifier = Modifier.fillMaxSize().testTag("call_bg_canvas_light")) {
      drawRect(themeBackground)
      if (isIncoming) {
        drawCircle(
          brush = Brush.radialGradient(listOf(themePrimary.copy(alpha = 0.14f), Color.Transparent)),
          radius = size.width * 0.8f,
          center = Offset(size.width * 0.5f, size.height * 0.36f),
        )
      }
    }
    return
  }

  val effectiveFallback =
    if (option == CallBackgroundOption.CUSTOM) CallBackgroundOption.DEEP_OCEAN else option

  Canvas(modifier = Modifier.fillMaxSize().testTag("call_bg_canvas_${effectiveFallback.id}")) {
    if (isIncoming) {
      // Deep blue-black atmospheric backdrop matching Reference 1
      drawRect(
        brush =
          Brush.verticalGradient(
            listOf(Color(0xFF040914), Color(0xFF071429), Color(0xFF020409))
          )
      )
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0x521D74F5), Color(0x220EA5E9), Color.Transparent)),
        radius = size.width * 0.72f,
        center = Offset(size.width * 0.5f, size.height * 0.38f),
      )
      return@Canvas
    }

    when (effectiveFallback) {
      CallBackgroundOption.SPACE_EARTH -> {
        drawRect(
          brush =
            Brush.verticalGradient(
              listOf(Color(0xFF040814), Color(0xFF0A1428), Color(0xFF060B18))
            )
        )
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color(0x4438BDF8), Color(0x221D4ED8), Color.Transparent),
              center = Offset(size.width * 0.5f, size.height * 0.48f),
              radius = size.width * 0.82f,
            ),
          radius = size.width * 0.9f,
          center = Offset(size.width * 0.5f, size.height * 0.48f),
        )
      }
      CallBackgroundOption.NEBULA_PURPLE -> {
        drawRect(
          brush =
            Brush.verticalGradient(
              listOf(Color(0xFF0E0521), Color(0xFF250B47), Color(0xFF090414))
            )
        )
        drawCircle(
          brush = Brush.radialGradient(listOf(Color(0x55E879F9), Color.Transparent)),
          radius = size.width * 0.75f,
          center = Offset(size.width * 0.28f, size.height * 0.30f),
        )
      }
      CallBackgroundOption.OBSIDIAN_GLOW -> {
        drawRect(Color(0xFF000000))
      }
      CallBackgroundOption.DEEP_OCEAN, CallBackgroundOption.CUSTOM -> {
        drawRect(
          brush =
            Brush.verticalGradient(
              listOf(Color(0xFF02070F), Color(0xFF071B2C), Color(0xFF02050B))
            )
        )
      }
    }
  }
}

@Composable
private fun PulsingIncomingAvatar(
  call: CallSessionSnapshot,
  ringAccent: Color,
) {
  val infinite = rememberInfiniteTransition(label = "incoming_pulse")
  val pulseScale by infinite.animateFloat(
    initialValue = 1.0f,
    targetValue = 1.28f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "pulse_scale",
  )
  val pulseAlpha by infinite.animateFloat(
    initialValue = 0.70f,
    targetValue = 0.0f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "pulse_alpha",
  )

  Box(
    modifier = Modifier.size(210.dp).testTag("incoming_pulsing_ring"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(size.width / 2f, size.height / 2f)
      val baseRadius = size.minDimension * 0.36f
      // Outer expanding wave
      drawCircle(
        color = ringAccent.copy(alpha = pulseAlpha),
        radius = baseRadius * pulseScale,
        center = center,
        style = Stroke(width = 3.dp.toPx()),
      )
      // Ambient radial halo
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(ringAccent.copy(alpha = 0.42f), Color.Transparent),
          center = center,
          radius = baseRadius * 1.48f,
        ),
        radius = baseRadius * 1.48f,
        center = center,
      )
      // Crisp luminous primary ring (Reference 1)
      drawCircle(
        color = ringAccent,
        radius = baseRadius,
        center = center,
        style = Stroke(width = 4.dp.toPx()),
      )
    }

    CallContactAvatar(
      call = call,
      size = 136.dp,
      backgroundColor = Color(0xFF0E1B33),
      initialsColor = Color(0xFFE0F2FE),
      initialsFontSize = 46.sp,
      iconTint = Color(0xFFE0F2FE),
      iconSize = 82.dp,
      fontFamily = FontFamily.SansSerif,
    )
  }
}

@Composable
private fun CallContactAvatar(
  call: CallSessionSnapshot,
  size: androidx.compose.ui.unit.Dp,
  backgroundColor: Color,
  initialsColor: Color,
  initialsFontSize: androidx.compose.ui.unit.TextUnit,
  iconTint: Color,
  iconSize: androidx.compose.ui.unit.Dp,
  fontFamily: FontFamily,
  modifier: Modifier = Modifier,
) {
  var photoLoadFailed by remember(call.contactPhotoUri) { mutableStateOf(false) }
  val resolvedModel =
    remember(call.contactDisplayName, call.phoneNumber, call.contactPhotoUri, call.isSavedContact, photoLoadFailed) {
      if (photoLoadFailed) {
        CallAvatarResolver.resolveFallbackAvatar(
          displayName = call.contactDisplayName,
          phoneNumber = call.phoneNumber,
          isSavedContact = call.isSavedContact,
        )
      } else {
        CallAvatarResolver.resolve(
          displayName = call.contactDisplayName,
          phoneNumber = call.phoneNumber,
          photoUri = call.contactPhotoUri,
          isSavedContact = call.isSavedContact,
        )
      }
    }

  Box(
    modifier = modifier.size(size).clip(CircleShape).background(backgroundColor),
    contentAlignment = Alignment.Center,
  ) {
    when (resolvedModel) {
      is CallAvatarModel.Photo -> {
        AsyncImage(
          model = resolvedModel.uri,
          contentDescription = call.contactDisplayName,
          contentScale = ContentScale.Crop,
          onError = { photoLoadFailed = true },
          modifier = Modifier.fillMaxSize().clip(CircleShape),
        )
      }
      is CallAvatarModel.Initials -> {
        Text(
          text = resolvedModel.text,
          color = initialsColor,
          fontFamily = fontFamily,
          fontSize = initialsFontSize,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.testTag("call_avatar_initials"),
        )
      }
      CallAvatarModel.DefaultPerson -> {
        Icon(
          imageVector = Icons.Default.Person,
          contentDescription = call.contactDisplayName,
          tint = iconTint,
          modifier = Modifier.size(iconSize).testTag("call_avatar_default_icon"),
        )
      }
    }
  }
}

/**
 * Reference 1 incoming controls with a 360-degree pulsing-circle swipe-to-answer gesture.
 * Users can grab the circular green Answer control and swipe in ANY direction past the radial
 * threshold to accept the call, while Decline stays a distinct red action on the left.
 */
@Composable
private fun IncomingCallSwipeControls(
  callId: String,
  textColor: Color,
  secondaryTextColor: Color,
  fontFamily: FontFamily,
  onAnswer: () -> Unit,
  onDecline: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val thresholdPx = with(density) { 46.dp.toPx() }
  val maxDragPx = with(density) { 58.dp.toPx() }

  val dragOffset = remember(callId) { Animatable(Offset.Zero, Offset.VectorConverter) }
  var answerTriggered by remember(callId) { mutableStateOf(false) }

  val infinite = rememberInfiniteTransition(label = "answer_ring_pulse")
  val answerRingScale by infinite.animateFloat(
    initialValue = 1.0f,
    targetValue = 1.32f,
    animationSpec = infiniteRepeatable(
      animation = tween(1350, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "answer_ring_scale",
  )
  val answerRingAlpha by infinite.animateFloat(
    initialValue = 0.65f,
    targetValue = 0.0f,
    animationSpec = infiniteRepeatable(
      animation = tween(1350, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "answer_ring_alpha",
  )

  fun triggerAnswerOnce() {
    if (answerTriggered) return
    answerTriggered = true
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    onAnswer()
  }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = "Swipe Answer in any direction to accept",
      color = secondaryTextColor,
      fontFamily = fontFamily,
      fontSize = 12.sp,
      modifier = Modifier.padding(bottom = 14.dp),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Distinct Red Decline button (bottom-left)
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier = Modifier.size(124.dp),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier.size(72.dp)
                .clip(CircleShape)
                .background(Color(0xFFEF4444))
                .clickable(onClick = onDecline)
                .testTag("call_decline_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.CallEnd,
              contentDescription = "Decline call",
              tint = Color.White,
              modifier = Modifier.size(30.dp),
            )
          }
        }
        Text(
          text = "Decline",
          color = textColor,
          fontFamily = fontFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.Medium,
        )
      }

      // 360-degree pulsing-circle Swipe-to-Answer control (bottom-right)
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier = Modifier.size(124.dp).testTag("call_answer_swipe_zone"),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val thresholdRadius = thresholdPx
            val pulseRadius = 36.dp.toPx() * answerRingScale
            // Outer pulsing green ring
            drawCircle(
              color = Color(0xFF22C55E).copy(alpha = answerRingAlpha),
              radius = pulseRadius,
              center = center,
              style = Stroke(width = 3.dp.toPx()),
            )
            // Subtle 360-degree swipe boundary guide
            drawCircle(
              color = Color(0xFF22C55E).copy(alpha = 0.24f),
              radius = thresholdRadius + 6.dp.toPx(),
              center = center,
              style = Stroke(width = 1.5.dp.toPx()),
            )
          }

          Box(
            modifier =
              Modifier.offset {
                IntOffset(dragOffset.value.x.roundToInt(), dragOffset.value.y.roundToInt())
              }
                .size(72.dp)
                .clip(CircleShape)
                .background(Color(0xFF16A34A))
                .pointerInput(callId, thresholdPx) {
                  detectDragGestures(
                    onDragStart = {
                      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDragCancel = {
                      scope.launch { dragOffset.animateTo(Offset.Zero, spring()) }
                    },
                    onDragEnd = {
                      val current = dragOffset.value
                      if (isSwipeAnswerTriggered(current.x, current.y, thresholdPx)) {
                        triggerAnswerOnce()
                      } else {
                        scope.launch { dragOffset.animateTo(Offset.Zero, spring()) }
                      }
                    },
                    onDrag = { change, amount ->
                      change.consume()
                      if (answerTriggered) return@detectDragGestures
                      val next = dragOffset.value + amount
                      val dist = hypot(next.x.toDouble(), next.y.toDouble()).toFloat()
                      val clamped =
                        if (dist > maxDragPx && dist > 0f) {
                          val ratio = maxDragPx / dist
                          Offset(next.x * ratio, next.y * ratio)
                        } else {
                          next
                        }
                      scope.launch { dragOffset.snapTo(clamped) }
                      if (isSwipeAnswerTriggered(clamped.x, clamped.y, thresholdPx)) {
                        triggerAnswerOnce()
                      }
                    },
                  )
                }
                // Keep direct click support for TalkBack / switch access / automated accessibility actions
                .clickable(onClick = ::triggerAnswerOnce)
                .testTag("call_answer_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Call,
              contentDescription = "Answer call — swipe any direction or tap",
              tint = Color.White,
              modifier = Modifier.size(30.dp),
            )
          }
        }
        Text(
          text = "Answer",
          color = textColor,
          fontFamily = fontFamily,
          fontSize = 13.sp,
          fontWeight = FontWeight.Medium,
        )
      }
    }
  }
}

@Composable
private fun ActiveCallerHero(
  call: CallSessionSnapshot,
  elapsedFormatted: String?,
  textColor: Color,
  secondaryColor: Color,
  accentColor: Color,
  fontFamily: FontFamily,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.fillMaxWidth().testTag("call_caller_card"),
  ) {
    CallContactAvatar(
      call = call,
      size = 116.dp,
      backgroundColor = accentColor.copy(alpha = 0.2f),
      initialsColor = textColor,
      initialsFontSize = 38.sp,
      iconTint = textColor.copy(alpha = 0.92f),
      iconSize = 64.dp,
      fontFamily = fontFamily,
      modifier = Modifier.border(2.dp, accentColor.copy(alpha = 0.45f), CircleShape),
    )

    Spacer(modifier = Modifier.height(18.dp))

    Text(
      text = call.contactDisplayName,
      color = textColor,
      fontFamily = fontFamily,
      fontSize = 29.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("call_caller_name"),
    )

    Spacer(modifier = Modifier.height(6.dp))

    Text(
      text = elapsedFormatted ?: call.state.footerLabel,
      color = textColor.copy(alpha = 0.9f),
      fontFamily = fontFamily,
      fontSize = 15.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.testTag("call_footer_status"),
    )

    Spacer(modifier = Modifier.height(4.dp))

    Text(
      text = "${call.carrierName} • ${call.phoneNumber}",
      color = secondaryColor,
      fontFamily = fontFamily,
      fontSize = 12.5.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("call_carrier_status"),
    )
  }
}

@Composable
private fun SecondaryCallBar(
  secondary: CallSessionSnapshot,
  style: CallCardStyle,
  isDark: Boolean,
  textColor: Color,
  secondaryColor: Color,
  onSwap: () -> Unit,
  onMerge: () -> Unit,
) {
  Surface(
    color = if (isDark) Color(0xFF1A1F2B) else Color(0xFFEFF4FB),
    shape = RoundedCornerShape(16.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, style.borderColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = secondary.contactDisplayName,
          color = textColor,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${secondary.phoneNumber} • ${secondary.state.footerLabel}",
          color = secondaryColor,
          fontSize = 11.5.sp,
          maxLines = 1,
        )
      }
      TextButton(onClick = onSwap) {
        Icon(Icons.Default.SwapCalls, contentDescription = "Swap calls", tint = style.accentColor, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Swap", color = style.accentColor, fontSize = 12.sp)
      }
      if (secondary.canMerge) {
        TextButton(onClick = onMerge) {
          Icon(Icons.Default.Merge, contentDescription = "Merge calls", tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Merge", color = Color(0xFF16A34A), fontSize = 12.sp)
        }
      }
    }
  }
}

/**
 * Reference 2 active call layout: rounded adaptive card housing strictly real 2x3 controls
 * (no fake/unsupported Record button!) + centered red circular End Call button below.
 */
@Composable
private fun ActiveCallCardControls(
  isMuted: Boolean,
  isHolding: Boolean,
  isSpeaker: Boolean,
  isBluetooth: Boolean,
  hasSecondaryCall: Boolean,
  canHold: Boolean,
  isDark: Boolean,
  surfaceColor: Color,
  borderColor: Color,
  iconColor: Color,
  secondaryTextColor: Color,
  fontFamily: FontFamily,
  onSpeaker: () -> Unit,
  onAudioOrSwap: () -> Unit,
  onAddCall: () -> Unit,
  onKeypad: () -> Unit,
  onHold: () -> Unit,
  onMute: () -> Unit,
  onEndCall: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(26.dp),
  ) {
    Surface(
      color = surfaceColor,
      shape = RoundedCornerShape(28.dp),
      modifier =
        Modifier.fillMaxWidth()
          .border(1.dp, borderColor, RoundedCornerShape(28.dp))
          .testTag("active_call_controls_card"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        // Row 1: Speaker | Audio/Bluetooth (or Swap) | Add Call
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
          CallCardGridButton(
            icon = Icons.AutoMirrored.Filled.VolumeUp,
            label = "Speaker",
            active = isSpeaker,
            isDark = isDark,
            iconColor = iconColor,
            labelColor = secondaryTextColor,
            fontFamily = fontFamily,
            testTag = "call_btn_speaker",
            onClick = onSpeaker,
          )
          CallCardGridButton(
            icon = if (hasSecondaryCall) Icons.Default.SwapCalls else Icons.Default.GraphicEq,
            label = if (hasSecondaryCall) "Swap" else if (isBluetooth) "Bluetooth" else "Audio",
            active = isBluetooth || hasSecondaryCall,
            isDark = isDark,
            iconColor = iconColor,
            labelColor = secondaryTextColor,
            fontFamily = fontFamily,
            testTag = "call_btn_audio",
            onClick = onAudioOrSwap,
          )
          CallCardGridButton(
            icon = Icons.Default.Add,
            label = "Add Call",
            active = false,
            isDark = isDark,
            iconColor = iconColor,
            labelColor = secondaryTextColor,
            fontFamily = fontFamily,
            testTag = "call_btn_add",
            onClick = onAddCall,
          )
        }

        // Row 2: Keypad | Hold/Resume | Mute
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
          CallCardGridButton(
            icon = Icons.Default.Dialpad,
            label = "Keypad",
            active = false,
            isDark = isDark,
            iconColor = iconColor,
            labelColor = secondaryTextColor,
            fontFamily = fontFamily,
            testTag = "call_btn_keypad",
            onClick = onKeypad,
          )
          CallCardGridButton(
            icon = if (isHolding) Icons.Default.PlayArrow else Icons.Default.Pause,
            label = if (isHolding) "Resume" else "Hold",
            active = isHolding,
            enabled = canHold,
            isDark = isDark,
            iconColor = iconColor,
            labelColor = secondaryTextColor,
            fontFamily = fontFamily,
            testTag = "call_btn_hold",
            onClick = onHold,
          )
          CallCardGridButton(
            icon = Icons.Default.MicOff,
            label = if (isMuted) "Unmute" else "Mute",
            active = isMuted,
            isDark = isDark,
            iconColor = iconColor,
            labelColor = secondaryTextColor,
            fontFamily = fontFamily,
            testTag = "call_btn_mute",
            onClick = onMute,
          )
        }
      }
    }

    // Prominent Red Circular End Call Button (Reference 2)
    Box(
      modifier =
        Modifier.size(70.dp)
          .clip(CircleShape)
          .background(Color(0xFFEF4444))
          .clickable(onClick = onEndCall)
          .testTag("call_btn_end"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Default.CallEnd,
        contentDescription = "End Call",
        tint = Color.White,
        modifier = Modifier.size(30.dp),
      )
    }
  }
}

@Composable
private fun CallCardGridButton(
  icon: ImageVector,
  label: String,
  active: Boolean,
  enabled: Boolean = true,
  isDark: Boolean,
  iconColor: Color,
  labelColor: Color,
  fontFamily: FontFamily,
  testTag: String,
  onClick: () -> Unit,
) {
  val bg =
    when {
      active && isDark -> Color.White
      active && !isDark -> Color(0xFF1352D8)
      isDark -> Color.White.copy(alpha = 0.08f)
      else -> Color(0xFFEAF0FA)
    }
  val tint =
    when {
      active && isDark -> Color(0xFF0F172A)
      active && !isDark -> Color.White
      !enabled -> iconColor.copy(alpha = 0.35f)
      else -> iconColor
    }

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.width(86.dp),
  ) {
    Box(
      modifier =
        Modifier.size(58.dp)
          .clip(CircleShape)
          .background(bg)
          .clickable(enabled = enabled, onClick = onClick)
          .testTag(testTag),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(24.dp),
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      color = if (enabled) labelColor else labelColor.copy(alpha = 0.45f),
      fontFamily = fontFamily,
      fontSize = 11.5.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallDtmfKeypadSheet(
  isDark: Boolean,
  containerColor: Color,
  contentColor: Color,
  borderColor: Color,
  onDismiss: () -> Unit,
  onPressDigit: (Char) -> Unit,
  onReleaseDigit: () -> Unit,
) {
  var enteredDigits by remember { mutableStateOf("") }
  val keys =
    listOf(
      listOf('1' to "", '2' to "ABC", '3' to "DEF"),
      listOf('4' to "GHI", '5' to "JKL", '6' to "MNO"),
      listOf('7' to "PQRS", '8' to "TUV", '9' to "WXYZ"),
      listOf('*' to "", '0' to "+", '#' to ""),
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = containerColor,
    contentColor = contentColor,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = enteredDigits.ifBlank { "Keypad" },
          color = contentColor,
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        if (enteredDigits.isNotEmpty()) {
          IconButton(onClick = { enteredDigits = enteredDigits.dropLast(1) }) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = contentColor)
          }
        }
      }

      keys.forEach { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
          row.forEach { (digit, letters) ->
            Box(
              modifier =
                Modifier.size(66.dp)
                  .clip(CircleShape)
                  .background(if (isDark) Color(0xFF1C2540) else Color(0xFFEAF0FA))
                  .border(1.dp, borderColor, CircleShape)
                  .clickable {
                    enteredDigits += digit
                    onPressDigit(digit)
                    onReleaseDigit()
                  }
                  .testTag("dtmf_key_$digit"),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = digit.toString(), color = contentColor, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                if (letters.isNotEmpty()) {
                  Text(text = letters, color = contentColor.copy(alpha = 0.6f), fontSize = 9.5.sp)
                }
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallContactsSheet(
  title: String,
  contacts: List<ContactInfo>,
  allowManualDial: Boolean,
  isDark: Boolean,
  containerColor: Color,
  contentColor: Color,
  secondaryColor: Color,
  accentColor: Color,
  onDismiss: () -> Unit,
  onSelectNumber: (String) -> Unit,
  onOpenSystemDialer: () -> Unit,
) {
  var query by remember { mutableStateOf("") }
  var showInlineDialpad by remember { mutableStateOf(false) }
  var dialNumber by remember { mutableStateOf("") }
  val filtered =
    remember(contacts, query) {
      if (query.isBlank()) contacts.take(50)
      else {
        val q = query.trim().lowercase()
        contacts.filter {
          it.name.lowercase().contains(q) || it.phoneNumber.contains(q)
        }.take(50)
      }
    }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = containerColor,
    contentColor = contentColor,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = title, color = contentColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (allowManualDial) {
          TextButton(
            onClick = { showInlineDialpad = !showInlineDialpad },
            modifier = Modifier.testTag("toggle_add_call_dialpad_btn"),
          ) {
            Text(if (showInlineDialpad) "Contacts" else "Dialpad", color = accentColor)
          }
        }
      }

      if (allowManualDial && showInlineDialpad) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .testTag("add_call_dialpad"),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = dialNumber.ifBlank { "Enter phone number" },
              color = if (dialNumber.isBlank()) secondaryColor else contentColor,
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            if (dialNumber.isNotEmpty()) {
              IconButton(onClick = { dialNumber = dialNumber.dropLast(1) }) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = contentColor)
              }
            }
          }
          val padRows =
            listOf(
              listOf("1" to "", "2" to "ABC", "3" to "DEF"),
              listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
              listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
              listOf("*" to "", "0" to "+", "#" to ""),
            )
          padRows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
              row.forEach { (d, sub) ->
                Box(
                  modifier =
                    Modifier.size(58.dp)
                      .clip(CircleShape)
                      .background(if (isDark) Color(0xFF1C2540) else Color(0xFFEAF0FA))
                      .clickable { dialNumber += d }
                      .testTag("add_call_dialpad_key_$d"),
                  contentAlignment = Alignment.Center,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d, color = contentColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    if (sub.isNotEmpty()) {
                      Text(sub, color = secondaryColor, fontSize = 8.5.sp)
                    }
                  }
                }
              }
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TextButton(
              onClick = { dialNumber += "+" },
              modifier = Modifier.testTag("add_call_dialpad_plus_btn"),
            ) {
              Text("Add +", color = accentColor)
            }
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(28.dp))
                  .background(if (dialNumber.isNotBlank()) Color(0xFF16A34A) else secondaryColor.copy(alpha = 0.35f))
                  .clickable(enabled = dialNumber.isNotBlank()) { onSelectNumber(dialNumber) }
                  .padding(horizontal = 24.dp, vertical = 12.dp)
                  .testTag("add_call_dialpad_call_btn"),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Call, contentDescription = "Dial number", tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Call", color = Color.White, fontWeight = FontWeight.Bold)
              }
            }
            TextButton(onClick = onOpenSystemDialer) {
              Text("System Dialer", color = secondaryColor, fontSize = 12.sp)
            }
          }
        }
      } else {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = secondaryColor) },
          placeholder = { Text("Search name or number…", color = secondaryColor) },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = contentColor,
              unfocusedTextColor = contentColor,
              focusedBorderColor = accentColor,
              unfocusedBorderColor = secondaryColor.copy(alpha = 0.35f),
            ),
          modifier = Modifier.fillMaxWidth(),
        )

        if (allowManualDial && query.count { it.isDigit() } >= 3) {
          Surface(
            color = accentColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().clickable { onSelectNumber(query.trim()) },
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Call, contentDescription = null, tint = Color(0xFF16A34A))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Call \"${query.trim()}\"", color = contentColor, fontWeight = FontWeight.SemiBold)
            }
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(300.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(filtered, key = { "${it.id}_${it.phoneNumber}" }) { c ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSelectNumber(c.phoneNumber) }
                  .padding(horizontal = 10.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(38.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = c.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                  color = contentColor,
                  fontWeight = FontWeight.Bold,
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(text = c.name, color = contentColor, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(text = c.phoneNumber, color = secondaryColor, fontSize = 12.sp)
              }
              Icon(Icons.Default.Call, contentDescription = "Call ${c.name}", tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallAudioRouteSheet(
  currentRoute: Int,
  supportedMask: Int,
  isDark: Boolean,
  containerColor: Color,
  contentColor: Color,
  accentColor: Color,
  onDismiss: () -> Unit,
  onSelectRoute: (Int) -> Unit,
) {
  val routes =
    buildList {
      add(Triple(CallAudioState.ROUTE_EARPIECE, "Phone Earpiece", Icons.Default.PhoneInTalk))
      add(Triple(CallAudioState.ROUTE_SPEAKER, "Speakerphone", Icons.AutoMirrored.Filled.VolumeUp))
      if ((supportedMask and CallAudioState.ROUTE_BLUETOOTH) != 0) {
        add(Triple(CallAudioState.ROUTE_BLUETOOTH, "Bluetooth Audio", Icons.Default.BluetoothAudio))
      }
      if ((supportedMask and CallAudioState.ROUTE_WIRED_HEADSET) != 0) {
        add(Triple(CallAudioState.ROUTE_WIRED_HEADSET, "Wired Headset", Icons.Default.Headset))
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = containerColor,
    contentColor = contentColor,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Call Audio Output", color = contentColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
      routes.forEach { (route, label, icon) ->
        val selected = (currentRoute and route) != 0
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(
                if (selected) accentColor.copy(alpha = if (isDark) 0.24f else 0.14f)
                else contentColor.copy(alpha = 0.05f)
              )
              .clickable { onSelectRoute(route) }
              .padding(horizontal = 14.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(icon, contentDescription = null, tint = if (selected) accentColor else contentColor)
          Spacer(modifier = Modifier.width(12.dp))
          Text(label, color = contentColor, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}
