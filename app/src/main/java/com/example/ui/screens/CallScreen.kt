package com.example.ui.screens

import android.net.Uri
import android.telecom.CallAudioState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.UserPreferences
import com.example.domain.ContactInfo
import com.example.telecom.CallBackgroundOption
import com.example.telecom.CallCardStyle
import com.example.telecom.CallDialerHelper
import com.example.telecom.CallRecordingCapability
import com.example.telecom.CallSessionSnapshot
import com.example.telecom.CallUiState
import com.example.telecom.ManagedCallState
import com.example.ui.components.EdgeLightingOverlay
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay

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
  val cardStyle = remember(preferences.callCardStyleId) { CallCardStyle.fromId(preferences.callCardStyleId) }
  val backgroundOption =
    remember(preferences.callBackgroundId) { CallBackgroundOption.fromId(preferences.callBackgroundId) }

  var showKeypadSheet by remember { mutableStateOf(false) }
  var showContactsSheet by remember { mutableStateOf(false) }
  var showAddCallSheet by remember { mutableStateOf(false) }
  var showAudioRouteSheet by remember { mutableStateOf(false) }
  var showRecordExplanationDialog by remember { mutableStateOf(false) }

  val primary = callState.primaryCall
  val secondary = callState.secondaryCall

  var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(primary?.state, primary?.connectTimeMillis) {
    if (primary?.state == ManagedCallState.ACTIVE && (primary.connectTimeMillis) > 0L) {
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
        else String.format(Locale.US, "%02d:%02d", mins, secs)
      } else {
        null
      }
    }

  Box(modifier = Modifier.fillMaxSize().background(Color(0xFF050814))) {
    CallBackgroundLayer(
      option = backgroundOption,
      customBackgroundPath = preferences.callCustomBackgroundPath,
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
          .padding(horizontal = 20.dp, vertical = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      if (primary == null) {
        Spacer(modifier = Modifier.weight(1f))
        Surface(
          color = cardStyle.cardTopColor,
          shape = RoundedCornerShape(cardStyle.cornerRadius),
          modifier =
            Modifier.widthIn(max = 460.dp)
              .fillMaxWidth()
              .border(cardStyle.borderWidth, cardStyle.borderColor, RoundedCornerShape(cardStyle.cornerRadius)),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "Call Ended",
              color = Color.White,
              fontSize = 20.sp,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "No active SIM call.",
              color = Color.White.copy(alpha = 0.72f),
              fontSize = 14.sp,
            )
            Spacer(modifier = Modifier.height(14.dp))
            TextButton(onClick = onDismissCallScreen) {
              Text("Close", color = cardStyle.accentColor, fontWeight = FontWeight.SemiBold)
            }
          }
        }
        Spacer(modifier = Modifier.weight(1f))
      } else {
        Column(
          modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Spacer(modifier = Modifier.height(8.dp))
          CallerGlassCard(
            call = primary,
            style = cardStyle,
            elapsedFormatted = elapsedFormatted,
          )
          if (secondary != null) {
            SecondaryCallBar(
              secondary = secondary,
              style = cardStyle,
              onSwap = onSwapCalls,
              onMerge = onMergeCalls,
            )
          }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (primary.state == ManagedCallState.RINGING) {
          IncomingCallControls(
            onAnswer = onAnswerCall,
            onDecline = onRejectOrEndCall,
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(bottom = 26.dp),
          )
        } else {
          val isHolding = primary.state == ManagedCallState.HOLDING
          ActiveCallActionGrid(
            isMuted = callState.isMuted,
            isHolding = isHolding,
            isSpeaker = callState.isSpeakerOn,
            isBluetooth = callState.isBluetoothOn,
            hasSecondaryCall = secondary != null,
            canHold = primary.canHold || isHolding,
            recordSupported = callState.recordingCapability is CallRecordingCapability.Ready,
            onRecord = { showRecordExplanationDialog = true },
            onHold = onToggleHold,
            onAddCall = { showAddCallSheet = true },
            onMute = onToggleMute,
            onKeypad = { showKeypadSheet = true },
            onContacts = { showContactsSheet = true },
            onSpeaker = onToggleSpeaker,
            onEndCall = onRejectOrEndCall,
            onSecondaryBottomAction = {
              if (secondary != null) onSwapCalls() else showAudioRouteSheet = true
            },
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(bottom = 16.dp),
          )
        }
      }
    }
  }

  if (showRecordExplanationDialog) {
    val reason =
      (callState.recordingCapability as? CallRecordingCapability.Unsupported)?.reason
        ?: "Call recording requires system or carrier privileges unavailable to third-party Android dialers."
    AlertDialog(
      onDismissRequest = { showRecordExplanationDialog = false },
      title = { Text("Call Recording Unavailable") },
      text = { Text(reason) },
      confirmButton = {
        TextButton(onClick = { showRecordExplanationDialog = false }) { Text("Understood") }
      },
    )
  }

  if (showKeypadSheet) {
    CallDtmfKeypadSheet(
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
                listOf(Color(0x8A050814), Color(0x4D050814), Color(0xBD050814))
              )
            )
      )
    }
    return
  }

  val effectiveFallback =
    if (option == CallBackgroundOption.CUSTOM) CallBackgroundOption.DEEP_OCEAN else option

  Canvas(modifier = Modifier.fillMaxSize().testTag("call_bg_canvas_${effectiveFallback.id}")) {
    when (effectiveFallback) {
      CallBackgroundOption.SPACE_EARTH -> {
        drawRect(
          brush =
            Brush.verticalGradient(
              listOf(Color(0xFF040814), Color(0xFF0A1428), Color(0xFF060B18))
            )
        )
        // Subtle crisp starfield
        val starCoords =
          listOf(
            0.12f to 0.08f, 0.28f to 0.05f, 0.48f to 0.11f, 0.72f to 0.06f, 0.89f to 0.14f,
            0.18f to 0.22f, 0.64f to 0.19f, 0.84f to 0.27f, 0.07f to 0.36f, 0.42f to 0.33f,
            0.55f to 0.44f, 0.77f to 0.41f, 0.24f to 0.48f, 0.91f to 0.50f,
          )
        starCoords.forEachIndexed { idx, (xf, yf) ->
          drawCircle(
            color = Color.White.copy(alpha = if (idx % 3 == 0) 0.55f else 0.28f),
            radius = if (idx % 4 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
            center = Offset(size.width * xf, size.height * yf),
          )
        }
        // Earth atmospheric horizon glow matching Reference B/C
        val earthCenter = Offset(size.width * 0.5f, size.height * 1.48f)
        val earthRadius = size.width * 1.38f
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color(0x66FBBF24), Color(0x44FB923C), Color(0x2238BDF8), Color.Transparent),
              center = Offset(size.width * 0.5f, size.height * 0.54f),
              radius = size.width * 0.85f,
            ),
          radius = size.width * 0.95f,
          center = Offset(size.width * 0.5f, size.height * 0.54f),
        )
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(Color(0xFF282018), Color(0xFF141824), Color(0xFF070A12)),
              center = Offset(size.width * 0.5f, size.height * 0.62f),
              radius = earthRadius * 0.72f,
            ),
          radius = earthRadius,
          center = earthCenter,
        )
        drawCircle(
          brush =
            Brush.verticalGradient(
              listOf(Color(0xCCFDE68A), Color(0x66EA580C), Color.Transparent)
            ),
          radius = earthRadius + 4.dp.toPx(),
          center = earthCenter,
          alpha = 0.35f,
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
          center = Offset(size.width * 0.25f, size.height * 0.30f),
        )
        drawCircle(
          brush = Brush.radialGradient(listOf(Color(0x4438BDF8), Color.Transparent)),
          radius = size.width * 0.85f,
          center = Offset(size.width * 0.82f, size.height * 0.72f),
        )
      }

      CallBackgroundOption.DEEP_OCEAN, CallBackgroundOption.CUSTOM -> {
        drawRect(
          brush =
            Brush.verticalGradient(
              listOf(Color(0xFF041222), Color(0xFF0B2A42), Color(0xFF030B17))
            )
        )
        drawCircle(
          brush = Brush.radialGradient(listOf(Color(0x442DD4BF), Color.Transparent)),
          radius = size.width * 0.85f,
          center = Offset(size.width * 0.5f, size.height * 0.56f),
        )
      }

      CallBackgroundOption.OBSIDIAN_GLOW -> {
        drawRect(Color(0xFF030407))
        drawCircle(
          brush = Brush.radialGradient(listOf(Color(0x2E6366F1), Color.Transparent)),
          radius = size.width * 0.7f,
          center = Offset(size.width * 0.5f, size.height * 0.22f),
        )
      }
    }
  }
}

@Composable
private fun CallerGlassCard(
  call: CallSessionSnapshot,
  style: CallCardStyle,
  elapsedFormatted: String?,
) {
  val statusColor =
    when (call.state) {
      ManagedCallState.ACTIVE -> style.statusConnectedColor
      ManagedCallState.HOLDING -> style.statusHoldColor
      ManagedCallState.DISCONNECTED, ManagedCallState.DISCONNECTING -> Color(0xFFFCA5A5)
      else -> style.statusCallingColor
    }

  val shape = RoundedCornerShape(style.cornerRadius)
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(shape)
        .background(Brush.verticalGradient(listOf(style.cardTopColor, style.cardBottomColor)))
        .border(style.borderWidth, style.borderColor, shape)
        .padding(horizontal = 20.dp, vertical = 18.dp)
        .testTag("call_caller_card"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          SignalBarsIndicator(
            signalLevel = call.signalLevel,
            activeColor = style.statusConnectedColor,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = call.contactDisplayName,
            color = Color.White,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("call_caller_name"),
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "${call.carrierName} • ${call.state.statusChipText}",
            color = statusColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("call_carrier_status"),
          )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Box(
          modifier =
            Modifier.size(72.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(listOf(style.accentColor.copy(alpha = 0.55f), Color(0xFF3B82F6))))
              .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          if (!call.contactPhotoUri.isNullOrBlank()) {
            AsyncImage(
              model = call.contactPhotoUri,
              contentDescription = call.contactDisplayName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
          } else {
            val initial = call.contactDisplayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            Text(
              text = initial,
              color = Color.White,
              fontSize = 26.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.14f))
      )
      Spacer(modifier = Modifier.height(12.dp))

      val footerText =
        buildString {
          append(call.phoneNumber)
          append(" • ")
          append(call.state.footerLabel)
          if (elapsedFormatted != null) {
            append(" • ")
            append(elapsedFormatted)
          }
        }
      Text(
        text = footerText,
        color = Color.White.copy(alpha = 0.84f),
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("call_footer_status"),
      )
    }
  }
}

@Composable
private fun SignalBarsIndicator(
  signalLevel: Int,
  activeColor: Color,
) {
  Row(
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(3.5.dp),
    modifier = Modifier.testTag("call_signal_bars"),
  ) {
    if (signalLevel in 0..4) {
      val heights = listOf(7.dp, 10.dp, 13.dp, 16.dp)
      heights.forEachIndexed { idx, barHeight ->
        val lit = idx < signalLevel
        Box(
          modifier =
            Modifier.width(4.dp)
              .height(barHeight)
              .clip(RoundedCornerShape(2.dp))
              .background(if (lit) activeColor else Color.White.copy(alpha = 0.25f))
        )
      }
    } else {
      Box(
        modifier =
          Modifier.clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
      ) {
        Text(
          text = "SIM",
          color = Color.White.copy(alpha = 0.72f),
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun SecondaryCallBar(
  secondary: CallSessionSnapshot,
  style: CallCardStyle,
  onSwap: () -> Unit,
  onMerge: () -> Unit,
) {
  Surface(
    color = style.cardBottomColor,
    shape = RoundedCornerShape(16.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, style.borderColor.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = secondary.contactDisplayName,
          color = Color.White,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${secondary.phoneNumber} • ${secondary.state.footerLabel}",
          color = Color.White.copy(alpha = 0.72f),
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
          Icon(Icons.Default.Merge, contentDescription = "Merge calls", tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Merge", color = Color(0xFF34D399), fontSize = 12.sp)
        }
      }
    }
  }
}

@Composable
private fun IncomingCallControls(
  onAnswer: () -> Unit,
  onDecline: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.SpaceEvenly,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Box(
        modifier =
          Modifier.size(70.dp)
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
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = "Decline", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Box(
        modifier =
          Modifier.size(70.dp)
            .clip(CircleShape)
            .background(Color(0xFF10B981))
            .clickable(onClick = onAnswer)
            .testTag("call_answer_btn"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Call,
          contentDescription = "Answer call",
          tint = Color.White,
          modifier = Modifier.size(30.dp),
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
      Text(text = "Answer", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
  }
}

@Composable
private fun ActiveCallActionGrid(
  isMuted: Boolean,
  isHolding: Boolean,
  isSpeaker: Boolean,
  isBluetooth: Boolean,
  hasSecondaryCall: Boolean,
  canHold: Boolean,
  recordSupported: Boolean,
  onRecord: () -> Unit,
  onHold: () -> Unit,
  onAddCall: () -> Unit,
  onMute: () -> Unit,
  onKeypad: () -> Unit,
  onContacts: () -> Unit,
  onSpeaker: () -> Unit,
  onEndCall: () -> Unit,
  onSecondaryBottomAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      CallGridButton(
        icon = Icons.Default.GraphicEq,
        label = if (recordSupported) "Record" else "Record",
        active = false,
        dimmed = !recordSupported,
        testTag = "call_btn_record",
        onClick = onRecord,
      )
      CallGridButton(
        icon = if (isHolding) Icons.Default.PlayArrow else Icons.Default.Pause,
        label = if (isHolding) "Resume" else "Hold",
        active = isHolding,
        dimmed = !canHold,
        testTag = "call_btn_hold",
        onClick = onHold,
      )
      CallGridButton(
        icon = Icons.Default.Add,
        label = "Add Call",
        active = false,
        testTag = "call_btn_add",
        onClick = onAddCall,
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      CallGridButton(
        icon = Icons.Default.MicOff,
        label = if (isMuted) "Unmute" else "Mute",
        active = isMuted,
        testTag = "call_btn_mute",
        onClick = onMute,
      )
      CallGridButton(
        icon = Icons.Default.Dialpad,
        label = "Keypad",
        active = false,
        testTag = "call_btn_keypad",
        onClick = onKeypad,
      )
      CallGridButton(
        icon = Icons.Default.Person,
        label = "Contacts",
        active = false,
        testTag = "call_btn_contacts",
        onClick = onContacts,
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      CallGridButton(
        icon = Icons.AutoMirrored.Filled.VolumeUp,
        label = "Speaker",
        active = isSpeaker,
        testTag = "call_btn_speaker",
        onClick = onSpeaker,
      )

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier =
            Modifier.size(68.dp)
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
            modifier = Modifier.size(28.dp),
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "End Call",
          color = Color.White.copy(alpha = 0.92f),
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
        )
      }

      CallGridButton(
        icon = if (hasSecondaryCall) Icons.Default.SwapCalls else Icons.Default.GraphicEq,
        label = if (hasSecondaryCall) "Swap" else if (isBluetooth) "Bluetooth" else "Audio",
        active = isBluetooth || hasSecondaryCall,
        testTag = "call_btn_audio",
        onClick = onSecondaryBottomAction,
      )
    }
  }
}

@Composable
private fun CallGridButton(
  icon: ImageVector,
  label: String,
  active: Boolean,
  dimmed: Boolean = false,
  testTag: String,
  onClick: () -> Unit,
) {
  val bg =
    when {
      active -> Color.White
      dimmed -> Color(0x4D1E2433)
      else -> Color(0x99202636)
    }
  val iconTint =
    when {
      active -> Color(0xFF0F172A)
      dimmed -> Color.White.copy(alpha = 0.55f)
      else -> Color.White
    }
  val borderColor = if (active) Color.White else Color.White.copy(alpha = 0.16f)

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.width(84.dp),
  ) {
    Box(
      modifier =
        Modifier.size(64.dp)
          .clip(CircleShape)
          .background(bg)
          .border(1.dp, borderColor, CircleShape)
          .clickable(onClick = onClick)
          .testTag(testTag),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = iconTint,
        modifier = Modifier.size(26.dp),
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      color = Color.White.copy(alpha = if (dimmed) 0.6f else 0.92f),
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CallDtmfKeypadSheet(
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
    containerColor = Color(0xFF0F1629),
    contentColor = Color.White,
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
          color = Color.White,
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        if (enteredDigits.isNotEmpty()) {
          IconButton(onClick = { enteredDigits = enteredDigits.dropLast(1) }) {
            Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = Color.White)
          }
        }
      }

      keys.forEach { row ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
          row.forEach { (digit, letters) ->
            Box(
              modifier =
                Modifier.size(68.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF1C2540))
                  .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                  .clickable {
                    enteredDigits += digit
                    onPressDigit(digit)
                    onReleaseDigit()
                  }
                  .testTag("dtmf_key_$digit"),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = digit.toString(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                if (letters.isNotEmpty()) {
                  Text(text = letters, color = Color.White.copy(alpha = 0.6f), fontSize = 9.5.sp)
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

  val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = Color(0xFF0F1629),
    contentColor = Color.White,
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
        Text(text = title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (allowManualDial) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
              onClick = { showInlineDialpad = !showInlineDialpad },
              modifier = Modifier.testTag("toggle_add_call_dialpad_btn"),
            ) {
              Text(
                if (showInlineDialpad) "Contacts" else "Dialpad",
                color = Color(0xFF38BDF8),
              )
            }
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
              color = if (dialNumber.isBlank()) Color.White.copy(alpha = 0.5f) else Color.White,
              fontSize = 22.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            if (dialNumber.isNotEmpty()) {
              IconButton(onClick = { dialNumber = dialNumber.dropLast(1) }) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = Color.White)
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
                      .background(Color(0xFF1C2540))
                      .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                      .clickable { dialNumber += d }
                      .testTag("add_call_dialpad_key_$d"),
                  contentAlignment = Alignment.Center,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    if (sub.isNotEmpty()) {
                      Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 8.5.sp)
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
              Text("Add +", color = Color(0xFF38BDF8))
            }
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(28.dp))
                  .background(if (dialNumber.isNotBlank()) Color(0xFF10B981) else Color(0xFF28375E))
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
              Text("System Dialer", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
            }
          }
        }
      } else {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f)) },
          placeholder = { Text("Search name or number…", color = Color.White.copy(alpha = 0.55f)) },
          singleLine = true,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = Color.White,
              unfocusedTextColor = Color.White,
              focusedBorderColor = Color(0xFF38BDF8),
              unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
            ),
          modifier = Modifier.fillMaxWidth(),
        )

        if (allowManualDial && query.count { it.isDigit() } >= 3) {
          Surface(
            color = Color(0xFF1E2B4A),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().clickable { onSelectNumber(query.trim()) },
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Call, contentDescription = null, tint = Color(0xFF34D399))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Call \"${query.trim()}\"", color = Color.White, fontWeight = FontWeight.SemiBold)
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
                  .background(Color(0xFF28375E)),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = c.name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                color = Color.White,
                fontWeight = FontWeight.Bold,
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(text = c.name, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1)
              Text(text = c.phoneNumber, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
            }
            Icon(Icons.Default.Call, contentDescription = "Call ${c.name}", tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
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
    containerColor = Color(0xFF0F1629),
    contentColor = Color.White,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("Call Audio Output", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
      routes.forEach { (route, label, icon) ->
        val selected = (currentRoute and route) != 0
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(if (selected) Color(0xFF1F2F56) else Color(0xFF141D33))
              .clickable { onSelectRoute(route) }
              .padding(horizontal = 14.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(icon, contentDescription = null, tint = if (selected) Color(0xFF38BDF8) else Color.White)
          Spacer(modifier = Modifier.width(12.dp))
          Text(label, color = Color.White, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
      }
      Spacer(modifier = Modifier.height(14.dp))
    }
  }
}
