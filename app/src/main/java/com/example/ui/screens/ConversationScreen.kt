package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.ContactsContract
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.Build
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.local.UserPreferences
import com.example.domain.AvatarTarget
import com.example.domain.BubbleStyleOption
import com.example.domain.CharacterCounterMode
import com.example.domain.ChatMessage
import com.example.domain.CustomAvatarRecord
import com.example.domain.DeliveryDisplayStyle
import com.example.domain.MessageStatus
import com.example.domain.ReplyProtocol
import com.example.domain.ReplyTarget
import com.example.domain.ResolvedWallpaper
import com.example.domain.SimCardInfo
import com.example.telephony.SimEnvironmentState
import com.example.ui.components.ChatWallpaperContainer
import com.example.ui.components.ContactAvatar
import com.example.ui.components.ConversationWallpaperDialog
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdFontWeight
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed
import com.example.ui.theme.TileCameraBg
import com.example.ui.theme.TileCameraIcon
import com.example.ui.theme.TileFileBg
import com.example.ui.theme.TileFileIcon
import com.example.ui.theme.TileGalleryBg
import com.example.ui.theme.TileGalleryIcon
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun ConversationScreen(
  address: String,
  contactName: String?,
  contactPhotoUri: String?,
  isSavedContact: Boolean = contactName != null,
  contactId: Long = -1L,
  contactLookupKey: String = "",
  customAvatarRecord: CustomAvatarRecord? = null,
  messages: List<ChatMessage>,
  preferences: UserPreferences,
  resolvedWallpaper: ResolvedWallpaper =
    ResolvedWallpaper(
      wallpaperId = preferences.wallpaperId,
      customWallpaperPath = preferences.customWallpaperPath,
      dimAlpha = preferences.wallpaperDimAlpha,
      fitMode = preferences.wallpaperFitMode,
      isIndividualOverride = false,
    ),
  activeSims: List<SimCardInfo>,
  simEnvironmentState: SimEnvironmentState = SimEnvironmentState(),
  selectedSubId: Int,
  isDefaultSmsApp: Boolean,
  onBack: () -> Unit,
  onSendMessage: (body: String, replyTarget: ReplyTarget?, onSent: () -> Unit) -> Unit,
  onSelectSim: (Int) -> Unit,
  onDeleteMessage: (ChatMessage) -> Unit,
  onDeleteMessages: (List<ChatMessage>) -> Unit = { selected -> selected.forEach(onDeleteMessage) },
  onBlockContact: () -> Unit,
  onOpenScheduleForContact: () -> Unit,
  onCustomizeAvatar: (AvatarTarget) -> Unit = {},
  onSetChatBuiltInWallpaper: (wallpaperId: String, dimAlpha: Float, fitMode: String) -> Unit = { _, _, _ -> },
  onSaveChatCroppedWallpaper: (uri: Uri, scale: Float, oxFrac: Float, oyFrac: Float, dimAlpha: Float, fitMode: String) -> Unit = { _, _, _, _, _, _ -> },
  onUpdateChatWallpaperDimAndFit: (dimAlpha: Float, fitMode: String) -> Unit = { _, _ -> },
  onResetChatWallpaper: () -> Unit = {},
  onShowNotice: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  val context = LocalContext.current
  val listState = rememberLazyListState()
  val haptics = LocalHapticFeedback.current
  var lastObservedMessageId by remember { mutableStateOf<Long?>(null) }

  var draftText by remember { mutableStateOf("") }
  var activeReplyTarget by remember { mutableStateOf<ReplyTarget?>(null) }
  var showConfirmReplyDialog by remember { mutableStateOf(false) }
  var showAttachmentTray by remember { mutableStateOf(false) }
  var showEmojiQuickBar by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
  var messageForDetails by remember { mutableStateOf<ChatMessage?>(null) }
  var messageForTextSelection by remember { mutableStateOf<ChatMessage?>(null) }
  val selectedMessages = remember { mutableStateListOf<ChatMessage>() }
  var confirmBulkMessageDelete by remember { mutableStateOf(false) }
  var pendingMmsHandoffUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

  val displayTitle = contactName?.takeIf { it.isNotBlank() } ?: address
  val avatarTarget =
    remember(address, displayTitle, isSavedContact, contactId, contactLookupKey, contactPhotoUri) {
      AvatarTarget(
        address = address,
        displayName = displayTitle,
        isSavedContact = isSavedContact,
        contactId = contactId,
        contactLookupKey = contactLookupKey,
        devicePhotoUri = contactPhotoUri,
      )
    }
  val activeSim =
    remember(activeSims, selectedSubId) {
      if (selectedSubId > 0) {
        activeSims.firstOrNull { it.subscriptionId == selectedSubId }
      } else {
        activeSims.firstOrNull { it.isDefaultSms }
          ?: if (activeSims.size == 1) activeSims.firstOrNull() else null
      }
    }
  val subtitleText =
    when {
      simEnvironmentState.isAirplaneModeOn -> "$address • Airplane Mode"
      !simEnvironmentState.hasTelephonyHardware -> "$address • No cellular hardware"
      activeSims.isEmpty() -> "$address • No active SIM"
      activeSim != null && simEnvironmentState.isEmulator ->
        "$address • ${activeSim.shortLabel} [Emulator]"
      activeSim != null -> "$address • ${activeSim.shortLabel}"
      activeSims.size > 1 -> "$address • Select SIM below"
      else -> address
    }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  LaunchedEffect(messages.lastOrNull()?.id) {
    val newest = messages.lastOrNull()
    val previousId = lastObservedMessageId
    if (
      preferences.inChatIncomingSoundEnabled &&
      newest != null && previousId != null && newest.id != previousId && !newest.isOutgoing
    ) {
      runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
        val toneType =
          when (preferences.messageToneStyle) {
            "soft" -> ToneGenerator.TONE_PROP_BEEP
            "digital" -> ToneGenerator.TONE_DTMF_1
            else -> ToneGenerator.TONE_PROP_BEEP
          }
        tone.startTone(toneType, 130)
        Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 250L)
      }
    }
    lastObservedMessageId = newest?.id
  }

  // Pickers for Attachment Tray
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        showAttachmentTray = false
        pendingMmsHandoffUri = uri to "image/*"
      }
    }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        showAttachmentTray = false
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        pendingMmsHandoffUri = uri to mime
      }
    }

  val contactPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val contactUri = result.data?.data
      if (result.resultCode == android.app.Activity.RESULT_OK && contactUri != null) {
        runCatching {
          context.contentResolver.query(
            contactUri,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null,
          )?.use { cursor ->
            if (cursor.moveToFirst()) {
              val ni = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
              val pi = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
              val name = if (ni >= 0) cursor.getString(ni).orEmpty() else ""
              val number = if (pi >= 0) cursor.getString(pi).orEmpty() else ""
              if (number.isNotBlank()) {
                val text = if (name.isNotBlank()) "$name: $number" else number
                draftText = if (draftText.isBlank()) text else "$draftText\\n$text"
                showAttachmentTray = false
              } else onShowNotice("The selected contact has no phone number.")
            }
          }
        }.onFailure { onShowNotice("Could not read the selected contact's phone number.") }
      }
    }

  val cameraCaptureLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
      val captured = pendingCameraUri
      if (success && captured != null) {
        showAttachmentTray = false
        pendingMmsHandoffUri = captured to "image/jpeg"
      }
    }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        val dir = File(context.cacheDir, "camera_images").apply { mkdirs() }
        val file = File(dir, "pd_cam_${System.currentTimeMillis()}.jpg")
        val uri =
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraCaptureLauncher.launch(uri)
      } else {
        onShowNotice("Camera permission is needed to capture an attachment.")
      }
    }

  fun toggleSelectedMessage(message: ChatMessage) {
    if (selectedMessages.any { it.id == message.id && it.trackingKey == message.trackingKey }) {
      selectedMessages.removeAll { it.id == message.id && it.trackingKey == message.trackingKey }
    } else {
      selectedMessages.add(message)
    }
  }

  fun performSend() {
    val textToSend = draftText.trim()
    if (textToSend.isEmpty()) return
    val reply = activeReplyTarget
    if (reply != null && preferences.confirmReplyBeforeSending && !showConfirmReplyDialog) {
      showConfirmReplyDialog = true
      return
    }
    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    runCatching {
      val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
      if (vibrator.hasVibrator()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          vibrator.vibrate(VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(35L)
        }
      }
    }
    if (preferences.sentMessageSoundEnabled) {
      runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
        val toneType =
          when (preferences.messageToneStyle) {
            "soft" -> ToneGenerator.TONE_PROP_BEEP
            "digital" -> ToneGenerator.TONE_DTMF_1
            else -> ToneGenerator.TONE_PROP_ACK
          }
        tone.startTone(toneType, 110)
        Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 220L)
      }
    }
    onSendMessage(textToSend, reply) {
      draftText = ""
      activeReplyTarget = null
      showConfirmReplyDialog = false
    }
  }

  // Segment info preview (accurate for universal plain-text SMS reply encoding)
  val simulatedWire =
    remember(draftText, activeReplyTarget) {
      ReplyProtocol.encodeOutgoingReply(
        userText = draftText,
        replyTarget = activeReplyTarget,
        usePdMetadata = false,
        includePlainTextFallback = true,
      ).wireBody
    }
  val segmentInfo = remember(simulatedWire) { ReplyProtocol.calculateSegments(simulatedWire) }

  Column(modifier = Modifier.fillMaxSize().background(theme.chatBackground).imePadding()) {
    PdGradientHeader(
      title = displayTitle,
      subtitle = subtitleText,
      onBack = onBack,
      leadingContent = {
        ContactAvatar(
          displayName = displayTitle,
          photoUri = contactPhotoUri,
          size = 40.dp,
          address = address,
          isSavedContact = isSavedContact,
          contactId = contactId,
          contactLookupKey = contactLookupKey,
          customAvatarRecord = customAvatarRecord,
          onAvatarClick = { onCustomizeAvatar(avatarTarget) },
          onAvatarLongClick = { onCustomizeAvatar(avatarTarget) },
          modifier = Modifier.padding(end = 8.dp).testTag("conversation_header_avatar"),
        )
      },
      actions = {
        val callLauncher =
          rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val callIntent =
              if (granted) Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(address)}"))
              else Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(address)}"))
            runCatching { context.startActivity(callIntent) }
            if (!granted) onShowNotice("Call permission was not granted. Opened the dialer instead.")
          }
        IconButton(
          onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
              PackageManager.PERMISSION_GRANTED
            ) {
              runCatching {
                context.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(address)}")))
              }.onFailure { onShowNotice("Unable to start the call. Check your SIM and phone permissions.") }
            } else callLauncher.launch(Manifest.permission.CALL_PHONE)
          },
          modifier = Modifier.testTag("conversation_call_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Call,
            contentDescription = "Call $displayTitle",
            tint = theme.onHeader,
          )
        }
        Box {
          IconButton(
            onClick = { showOverflowMenu = true },
            modifier = Modifier.testTag("conversation_more_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "Conversation actions",
              tint = theme.onHeader,
            )
          }
          DropdownMenu(
            expanded = showOverflowMenu,
            onDismissRequest = { showOverflowMenu = false },
          ) {
            DropdownMenuItem(
              text = {
                Text(
                  if (resolvedWallpaper.isIndividualOverride) "Chat Wallpaper (Custom)"
                  else "Chat Wallpaper (Global)"
                )
              },
              leadingIcon = { Icon(Icons.Default.Wallpaper, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                showWallpaperDialog = true
              },
              modifier = Modifier.testTag("menu_chat_wallpaper"),
            )
            DropdownMenuItem(
              text = { Text("Change contact avatar") },
              leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                onCustomizeAvatar(avatarTarget)
              },
            )
            DropdownMenuItem(
              text = { Text("Schedule SMS to $displayTitle") },
              leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                onOpenScheduleForContact()
              },
            )
            DropdownMenuItem(
              text = { Text("Block $displayTitle") },
              leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                onBlockContact()
              },
            )
          }
        }
      },
    )

    val envBannerText =
      when {
        simEnvironmentState.isAirplaneModeOn ->
          "Airplane Mode is active. Disable it to send or receive SMS."
        simEnvironmentState.hasTelephonyHardware && activeSims.isEmpty() ->
          "No active SIM detected. Insert or enable a SIM card to send SMS."
        simEnvironmentState.isEmulator ->
          "Android Emulator virtual modem active: SMS and delivery reports are simulated locally and not sent over a real cellular network."
        else -> null
      }

    if (envBannerText != null) {
      Surface(
        color = theme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().testTag("conversation_env_notice"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = theme.primary,
            modifier = Modifier.size(15.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = envBannerText,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = theme.textSecondary,
          )
        }
      }
    }

    ChatWallpaperContainer(
      wallpaperId = resolvedWallpaper.wallpaperId,
      customWallpaperPath = resolvedWallpaper.customWallpaperPath,
      dimAlpha = resolvedWallpaper.dimAlpha,
      fitMode = resolvedWallpaper.fitMode,
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) {
      if (messages.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
          Surface(
            color = theme.surface.copy(alpha = 0.92f),
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 2.dp,
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "SMS conversation with $displayTitle",
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text =
                  "Messages are sent as standard SMS over your SIM card. Swipe right on any message to reply.",
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary,
              )
            }
          }
        }
      } else {
        Column(modifier = Modifier.fillMaxSize()) {
          if (selectedMessages.isNotEmpty()) {
            Surface(
              color = theme.surface,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              shape = RoundedCornerShape(14.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("${selectedMessages.size} selected", color = theme.textPrimary, modifier = Modifier.weight(1f))
                TextButton(onClick = { confirmBulkMessageDelete = true }) {
                  Icon(Icons.Default.Delete, contentDescription = null, tint = PdDangerRed)
                  Text("Delete", color = PdDangerRed)
                }
                TextButton(onClick = { selectedMessages.clear() }) { Text("Cancel") }
              }
            }
          }
          LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.bubbleSpacingDp.dp),
          ) {
            items(messages, key = { "${it.trackingKey}_${it.id}" }) { msg ->
              val isSelected = selectedMessages.any { it.id == msg.id && it.trackingKey == msg.trackingKey }
              SwipeableMessageBubble(
                message = msg,
                contactDisplayName = displayTitle,
                preferences = preferences,
                isSelected = isSelected,
                onSwipeReply = {
                  if (preferences.swipeToReplyEnabled && selectedMessages.isEmpty()) {
                    activeReplyTarget =
                      ReplyTarget(
                        messageId = msg.id,
                        senderLabel = if (msg.isOutgoing) "You" else displayTitle,
                        originalBody = msg.body,
                      )
                  }
                },
                onLongPress = {
                  if (selectedMessages.isNotEmpty()) toggleSelectedMessage(msg)
                  else selectedMessageForActions = msg
                },
                onTapMessage = {
                  if (selectedMessages.isNotEmpty()) toggleSelectedMessage(msg)
                  else if (msg.status == MessageStatus.FAILED || msg.status == MessageStatus.UNCONFIRMED) {
                    messageForDetails = msg
                  }
                },
                onTapDetails = { messageForDetails = msg },
              )
            }
          }
        }
      }
    }

    // Attachment Tray matching Reference Screen 2
    AnimatedVisibility(visible = showAttachmentTray) {
      Surface(
        color = theme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          AttachmentTile(
            label = "Gallery",
            icon = Icons.Default.Image,
            bg = TileGalleryBg,
            tint = TileGalleryIcon,
            tag = "attach_gallery",
          ) {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          }
          AttachmentTile(
            label = "Camera",
            icon = Icons.Default.CameraAlt,
            bg = TileCameraBg,
            tint = TileCameraIcon,
            tag = "attach_camera",
          ) {
            val granted =
              ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) {
              val dir = File(context.cacheDir, "camera_images").apply { mkdirs() }
              val file = File(dir, "pd_cam_${System.currentTimeMillis()}.jpg")
              val uri =
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
              pendingCameraUri = uri
              cameraCaptureLauncher.launch(uri)
            } else {
              cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
          }
          AttachmentTile(
            label = "File",
            icon = Icons.Default.Description,
            bg = TileFileBg,
            tint = TileFileIcon,
            tag = "attach_file",
          ) {
            filePickerLauncher.launch(arrayOf("*/*"))
          }
          AttachmentTile(
            label = "Contact",
            icon = Icons.Default.AccountCircle,
            bg = TileFileBg,
            tint = TileFileIcon,
            tag = "attach_contact",
          ) {
            val pickPhone = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            runCatching { contactPickerLauncher.launch(pickPhone) }
              .onFailure { onShowNotice("No contacts app is available to select a phone number.") }
          }
        }
      }
    }

    // Quick Emoji Strip
    AnimatedVisibility(visible = showEmojiQuickBar) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(theme.surface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        listOf("😊", "👍", "❤️", "😂", "🙏", "🔥", "🎉", "👌").forEach { emoji ->
          Text(
            text = emoji,
            fontSize = 22.sp,
            modifier =
              Modifier.clip(CircleShape)
                .clickable { draftText += emoji }
                .padding(6.dp),
          )
        }
      }
    }

    // Reply Preview Sheet matching Reference Screens 3 & 4
    AnimatedVisibility(visible = activeReplyTarget != null) {
      activeReplyTarget?.let { target ->
        Surface(
          color = theme.surface,
          tonalElevation = 4.dp,
          shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, theme.cardBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
              .testTag("reply_preview_card"),
        ) {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Reply to ${target.senderLabel}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
                modifier = Modifier.weight(1f),
              )
              IconButton(
                onClick = { activeReplyTarget = null },
                modifier = Modifier.size(32.dp).testTag("cancel_reply_btn"),
              ) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = "Cancel reply",
                  tint = theme.textSecondary,
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (theme.isDark) Color(0xFF251B42) else Color(0xFFF3EEFF)
                  )
                  .border(
                    1.dp,
                    if (theme.isDark) Color(0xFF4C3575) else Color(0xFFDCD0FA),
                    RoundedCornerShape(12.dp),
                  )
                  .padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.width(3.5.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (theme.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED))
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Default.SubdirectoryArrowRight,
                    contentDescription = null,
                    tint = if (theme.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "In reply to • ${target.senderLabel}",
                    color = if (theme.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
                Text(
                  text = target.originalBody,
                  color = if (theme.isDark) Color(0xFFF3EEFF) else Color(0xFF2B2438),
                  fontSize = 13.sp,
                  fontStyle = FontStyle.Italic,
                  fontWeight = activeFontWeight,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
              text = "Sent as clean universal SMS text (readable on all phones without app codes).",
              color = theme.textSecondary,
              fontSize = 11.sp,
            )
          }
        }
      }
    }

    // Composer Bar matching Reference Screen 2
    Surface(
      color = theme.surface,
      tonalElevation = 4.dp,
      modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
        // Dual SIM pill & character/segment counter row
        val showCounter =
          preferences.characterCounterMode == CharacterCounterMode.ALWAYS ||
            segmentInfo.segmentCount > 1 ||
            draftText.length > 100
        if (activeSims.size > 1 || showCounter) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            if (activeSims.size > 1) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSims.forEach { sim ->
                  val isSelected =
                    selectedSubId == sim.subscriptionId ||
                      (selectedSubId <= 0 && sim.isDefaultSms)
                  Row(
                    modifier =
                      Modifier.clip(RoundedCornerShape(50))
                        .background(
                          if (isSelected) theme.primary.copy(alpha = 0.14f)
                          else theme.background
                        )
                        .border(
                          1.dp,
                          if (isSelected) theme.primary else theme.cardBorder,
                          RoundedCornerShape(50),
                        )
                        .clickable { onSelectSim(sim.subscriptionId) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("sim_pill_${sim.slotIndex}"),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Icon(
                      imageVector = Icons.Default.SimCard,
                      contentDescription = null,
                      tint = if (isSelected) theme.primary else theme.textSecondary,
                      modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = sim.shortLabel,
                      fontSize = 11.sp,
                      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                      color = if (isSelected) theme.primary else theme.textSecondary,
                    )
                  }
                }
              }
            } else {
              Spacer(modifier = Modifier.width(1.dp))
            }

            if (showCounter) {
              Text(
                text =
                  "${segmentInfo.remainingInSegment}/${segmentInfo.segmentCount} SMS" +
                    if (segmentInfo.isUnicode) " (Unicode)" else "",
                fontSize = 11.sp,
                color = if (segmentInfo.segmentCount > 1) theme.primary else theme.textSecondary,
                fontWeight = FontWeight.Medium,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.Bottom,
        ) {
          Row(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(if (theme.isDark) theme.background else Color(0xFFF1F4F9))
                .border(1.dp, theme.cardBorder, RoundedCornerShape(26.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { showEmojiQuickBar = !showEmojiQuickBar },
              modifier = Modifier.size(38.dp).testTag("composer_emoji_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.EmojiEmotions,
                contentDescription = "Emoji",
                tint = if (showEmojiQuickBar) theme.primary else theme.textSecondary,
              )
            }

            Box(
              modifier = Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 4.dp),
              contentAlignment = Alignment.CenterStart,
            ) {
              if (draftText.isEmpty()) {
                Text(
                  text =
                    if (activeReplyTarget != null) "Type your reply..."
                    else "Type a message...",
                  color = theme.textSecondary,
                  fontSize = 15.sp,
                )
              }
              BasicTextField(
                value = draftText,
                onValueChange = { draftText = it },
                textStyle =
                  MaterialTheme.typography.bodyLarge.merge(
                    TextStyle(
                      color = theme.textPrimary,
                      fontSize = 15.sp,
                      fontWeight = activeFontWeight,
                    )
                  ),
                cursorBrush = SolidColor(theme.primary),
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("message_composer_input"),
              )
            }

            IconButton(
              onClick = { showAttachmentTray = !showAttachmentTray },
              modifier = Modifier.size(38.dp).testTag("composer_attach_btn"),
            ) {
              Icon(
                imageVector = Icons.Default.AttachFile,
                contentDescription = "Attachments",
                tint = if (showAttachmentTray) theme.primary else theme.textSecondary,
              )
            }
          }

          Spacer(modifier = Modifier.width(8.dp))

          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(
                  if (draftText.isNotBlank()) theme.primary else theme.primary.copy(alpha = 0.45f)
                )
                .clickable(enabled = draftText.isNotBlank()) { performSend() }
                .testTag("send_sms_button"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Send,
              contentDescription = "Send SMS",
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }

  // Optional "Confirm Reply Before Sending" dialog when enabled in settings
  if (showConfirmReplyDialog && activeReplyTarget != null) {
    val target = activeReplyTarget!!
    AlertDialog(
      onDismissRequest = { showConfirmReplyDialog = false },
      title = { Text("Confirm Reply") },
      text = {
        Column {
          Text("Replying to ${target.senderLabel}: \"${ReplyProtocol.sanitizeSnippet(target.originalBody)}\"")
          Spacer(modifier = Modifier.height(8.dp))
          Text("Your reply: \"${draftText.trim()}\"", fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            "SMS Segments: ${segmentInfo.segmentCount} (${segmentInfo.charCount} chars)",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onSendMessage(draftText.trim(), target) {
              draftText = ""
              activeReplyTarget = null
              showConfirmReplyDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Send Reply", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmReplyDialog = false }) { Text("Edit") }
      },
    )
  }

  // Long-press Message Action Sheet
  selectedMessageForActions?.let { msg ->
    AlertDialog(
      onDismissRequest = { selectedMessageForActions = null },
      title = { Text("Message Actions") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          MessageActionRow("Select multiple messages", Icons.Default.Check) {
            selectedMessageForActions = null
            selectedMessages.clear()
            selectedMessages.add(msg)
          }
          MessageActionRow("Reply", Icons.AutoMirrored.Filled.Reply) {
            selectedMessageForActions = null
            activeReplyTarget =
              ReplyTarget(
                messageId = msg.id,
                senderLabel = if (msg.isOutgoing) "You" else displayTitle,
                originalBody = msg.body,
              )
          }
          MessageActionRow("Copy Text", Icons.Default.ContentCopy) {
            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cb.setPrimaryClip(ClipData.newPlainText("SMS", msg.body))
            selectedMessageForActions = null
            onShowNotice("Copied message text.")
          }
          MessageActionRow("Select words to copy", Icons.Default.ContentCopy) {
            selectedMessageForActions = null
            messageForTextSelection = msg
          }
          MessageActionRow("Forward", Icons.AutoMirrored.Filled.Forward) {
            selectedMessageForActions = null
            val fwd =
              Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, msg.body)
              }
            runCatching { context.startActivity(Intent.createChooser(fwd, "Forward message")) }
          }
          MessageActionRow("View Details", Icons.Default.Info) {
            selectedMessageForActions = null
            messageForDetails = msg
          }
          MessageActionRow("Delete Message", Icons.Default.Delete, isDestructive = true) {
            selectedMessageForActions = null
            onDeleteMessage(msg)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { selectedMessageForActions = null }) { Text("Close") }
      },
    )
  }

  if (confirmBulkMessageDelete) {
    AlertDialog(
      onDismissRequest = { confirmBulkMessageDelete = false },
      title = { Text("Delete selected messages?") },
      text = { Text("Delete ${selectedMessages.size} selected messages from this conversation?") },
      confirmButton = {
        TextButton(
          onClick = {
            val snapshot = selectedMessages.toList()
            selectedMessages.clear()
            confirmBulkMessageDelete = false
            onDeleteMessages(snapshot)
          }
        ) { Text("Delete", color = PdDangerRed) }
      },
      dismissButton = { TextButton(onClick = { confirmBulkMessageDelete = false }) { Text("Cancel") } },
    )
  }

  messageForTextSelection?.let { msg ->
    AlertDialog(
      onDismissRequest = { messageForTextSelection = null },
      title = { Text("Select text to copy") },
      text = {
        SelectionContainer {
          Text(
            text = msg.body,
            color = theme.textPrimary,
            style = MaterialTheme.typography.bodyLarge,
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("SMS", msg.body))
            messageForTextSelection = null
            onShowNotice("Copied the complete message. To copy only selected words, select them above and use Copy.")
          }
        ) { Text("Copy full message") }
      },
      dismissButton = {
        TextButton(onClick = { messageForTextSelection = null }) { Text("Close") }
      },
    )
  }

  // Message Details Dialog (honest delivery, SIM, PDU & carrier explanation)
  messageForDetails?.let { msg ->
    val statusLabel =
      when (msg.status) {
        MessageStatus.DELIVERED ->
          if (msg.isEmulatorSimulated) "Delivered (Simulated by Emulator virtual modem)"
          else "Delivered (Carrier status-report PDU confirmed)"
        MessageStatus.SENT -> "Sent (Submitted to mobile network; awaiting delivery confirmation)"
        MessageStatus.PENDING -> "Pending (Carrier SMSC is still retrying delivery)"
        MessageStatus.QUEUED -> "Queued for mobile network dispatch"
        MessageStatus.SENDING -> "Sending to mobile network…"
        MessageStatus.UNCONFIRMED ->
          "Sent • Delivery confirmation unconfirmed by carrier"
        MessageStatus.FAILED -> "Failed to send"
        MessageStatus.RECEIVED -> "Received"
      }
    AlertDialog(
      onDismissRequest = { messageForDetails = null },
      title = { Text("Message Details") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Type: ${if (msg.isOutgoing) "Outgoing SMS" else "Incoming SMS"}")
          Text("Number: ${msg.address}")
          if (msg.simDisplayLabel.isNotBlank()) {
            Text("SIM: ${msg.simDisplayLabel} (subId=${msg.subscriptionId})")
          } else if (msg.subscriptionId > 0) {
            Text("Subscription ID: ${msg.subscriptionId}")
          }
          Text("Sent/Received: ${PdDateFormatter.formatFull(msg.timestamp)}")
          Text("Status: $statusLabel")
          if (msg.deliveryTimestamp != null) {
            Text("Delivered at: ${PdDateFormatter.formatFull(msg.deliveryTimestamp)}")
          }
          if (!msg.errorDetail.isNullOrBlank()) {
            Text(
              text = "Network / Status Note: ${msg.errorDetail}",
              color = if (msg.status == MessageStatus.FAILED) PdDangerRed else theme.textSecondary,
              style = MaterialTheme.typography.bodySmall,
            )
          }
          if (msg.isOutgoing &&
            msg.status in setOf(MessageStatus.SENT, MessageStatus.PENDING, MessageStatus.UNCONFIRMED)
          ) {
            Text(
              text =
                "Why status may stay Sent/Unconfirmed: Some mobile carriers or cross-network routes do not return SMS-STATUS-REPORT PDUs, or only confirm when the recipient's handset reconnects.",
              style = MaterialTheme.typography.bodySmall,
              color = theme.textSecondary,
            )
          }
          if (msg.isEmulatorSimulated) {
            Text(
              text =
                "Emulator Warning: Dispatched on a virtual emulator radio, not a physical SIM or carrier network.",
              style = MaterialTheme.typography.bodySmall,
              color = PdDangerRed,
            )
          }
          if (!isDefaultSmsApp && msg.isOutgoing) {
            Text(
              "Note: Set PD MESSAGES as Default SMS App for full system SMS synchronization.",
              style = MaterialTheme.typography.bodySmall,
              color = theme.textSecondary,
            )
          }
        }
      },
      confirmButton = {
        if (msg.status == MessageStatus.FAILED) {
          TextButton(
            onClick = {
              messageForDetails = null
              onSendMessage(msg.body, null) {}
            }
          ) {
            Text("Retry Send")
          }
        }
        TextButton(onClick = { messageForDetails = null }) { Text("OK") }
      },
    )
  }

  if (showWallpaperDialog) {
    ConversationWallpaperDialog(
      contactDisplayName = displayTitle,
      resolvedWallpaper = resolvedWallpaper,
      onDismiss = { showWallpaperDialog = false },
      onSelectBuiltIn = onSetChatBuiltInWallpaper,
      onSaveCroppedImage = onSaveChatCroppedWallpaper,
      onUpdateDimAndFit = onUpdateChatWallpaperDimAndFit,
      onResetToGlobal = onResetChatWallpaper,
    )
  }

  // Honest MMS / System Share Handoff Dialog
  pendingMmsHandoffUri?.let { (uri, mime) ->
    AlertDialog(
      onDismissRequest = { pendingMmsHandoffUri = null },
      title = { Text("Send Media via MMS") },
      text = {
        Text(
          "Ordinary SMS supports text only. Sending images or files requires carrier MMS (MMSC/APN). " +
            "You can hand off this attachment to your device's MMS composer for $displayTitle, or cancel."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingMmsHandoffUri = null
            val mmsIntent =
              Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra("address", address)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
              }
            runCatching { context.startActivity(Intent.createChooser(mmsIntent, "Send MMS")) }
              .onFailure { onShowNotice("No MMS handler available on this device.") }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Open MMS Sender", color = Color.White)
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { pendingMmsHandoffUri = null }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun AttachmentTile(
  label: String,
  icon: ImageVector,
  bg: Color,
  tint: Color,
  tag: String,
  onClick: () -> Unit,
) {
  val theme = LocalPdTheme.current
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(6.dp).testTag(tag),
  ) {
    Box(
      modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(bg),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(26.dp),
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
      color = theme.textPrimary,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableMessageBubble(
  message: ChatMessage,
  contactDisplayName: String,
  preferences: UserPreferences,
  isSelected: Boolean = false,
  onSwipeReply: () -> Unit,
  onLongPress: () -> Unit,
  onTapMessage: () -> Unit,
  onTapDetails: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()

  val maxDragPx = with(density) { 80.dp.toPx() }
  val triggerPx = with(density) { 54.dp.toPx() }
  val dragOffset = remember { Animatable(0f) }
  var triggeredThisGesture by remember { mutableStateOf(false) }

  val isRepliedMessage = !message.replyToSnippet.isNullOrBlank()
  val radius =
    when (preferences.bubbleStyle) {
      BubbleStyleOption.ROUNDED -> preferences.bubbleCornerRadiusDp.dp
      BubbleStyleOption.CLASSIC -> 12.dp
      BubbleStyleOption.PILL -> 24.dp
      BubbleStyleOption.MINIMAL -> 6.dp
    }
  val bubbleShape =
    if (message.isOutgoing) {
      RoundedCornerShape(topStart = radius, topEnd = radius, bottomStart = radius, bottomEnd = 4.dp)
    } else {
      RoundedCornerShape(topStart = 4.dp, topEnd = radius, bottomStart = radius, bottomEnd = radius)
    }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .pointerInput(preferences.swipeToReplyEnabled, message.id) {
          if (!preferences.swipeToReplyEnabled) return@pointerInput
          detectHorizontalDragGestures(
            onDragStart = { triggeredThisGesture = false },
            onHorizontalDrag = { _, dragAmount ->
              val next = (dragOffset.value + dragAmount).coerceIn(0f, maxDragPx)
              scope.launch { dragOffset.snapTo(next) }
              if (next >= triggerPx && !triggeredThisGesture) {
                triggeredThisGesture = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              }
            },
            onDragEnd = {
              val shouldReply = triggeredThisGesture || dragOffset.value >= triggerPx
              scope.launch {
                dragOffset.animateTo(0f, spring(stiffness = 500f))
              }
              if (shouldReply) onSwipeReply()
            },
            onDragCancel = {
              scope.launch { dragOffset.animateTo(0f, spring(stiffness = 500f)) }
            },
          )
        }
  ) {
    // Swipe-to-reply reveal icon on the left
    val progress = (dragOffset.value / triggerPx).coerceIn(0f, 1f)
    if (progress > 0.05f) {
      Box(
        modifier =
          Modifier.align(Alignment.CenterStart)
            .padding(start = 8.dp)
            .size(34.dp)
            .alpha(progress)
            .clip(CircleShape)
            .background(theme.primary.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Reply,
          contentDescription = "Reply",
          tint = theme.primary,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .offset { IntOffset(dragOffset.value.roundToInt(), 0) },
      horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start,
    ) {
      val bubbleModifier =
        if (message.isOutgoing) {
          val brush =
            if (isRepliedMessage) {
              Brush.linearGradient(
                listOf(theme.repliedOutgoingBubbleStart, theme.repliedOutgoingBubbleEnd)
              )
            } else {
              Brush.linearGradient(listOf(theme.outgoingBubbleStart, theme.outgoingBubbleEnd))
            }
          Modifier.widthIn(max = 296.dp).clip(bubbleShape).background(brush)
            .then(if (isSelected) Modifier.border(2.dp, theme.primary, bubbleShape) else Modifier)
        } else {
          val bg =
            if (isRepliedMessage) theme.repliedIncomingBubble else theme.incomingBubble
          Modifier.widthIn(max = 296.dp).clip(bubbleShape).background(bg)
            .then(if (isSelected) Modifier.border(2.dp, theme.primary, bubbleShape) else Modifier)
        }

      val bodyTextColor =
        when {
          message.isOutgoing && isRepliedMessage -> theme.repliedOutgoingText
          message.isOutgoing -> theme.outgoingText
          isRepliedMessage -> theme.repliedIncomingText
          else -> theme.incomingText
        }

      Column(
        modifier =
          bubbleModifier
            .combinedClickable(
              onClick = { onTapMessage() },
              onLongClick = onLongPress,
            )
            .padding(horizontal = 13.dp, vertical = 10.dp)
            .testTag("message_bubble_${message.id}")
      ) {
        // STYLE 5 — IN REPLY TO quote card matching approved design
        if (isRepliedMessage) {
          val quoteBoxBg =
            if (theme.isDark) Color(0xFF251B42) else Color(0xFFF3EEFF)
          val quoteBorder =
            if (theme.isDark) Color(0xFF4C3575) else Color(0xFFDCD0FA)
          val quotePurpleAccent =
            if (theme.isDark) Color(0xFFC4B5FD) else Color(0xFF7C3AED)
          val quoteTextColor =
            if (theme.isDark) Color(0xFFF3EEFF) else Color(0xFF2B2438)

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(quoteBoxBg)
                .border(1.dp, quoteBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("style5_reply_quote_${message.id}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.width(3.5.dp)
                  .height(38.dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(quotePurpleAccent)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Default.SubdirectoryArrowRight,
                  contentDescription = null,
                  tint = quotePurpleAccent,
                  modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "In reply to",
                  color = quotePurpleAccent,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = message.replyToSnippet.orEmpty(),
                color = quoteTextColor,
                style =
                  MaterialTheme.typography.bodyMedium.copy(
                    fontStyle = FontStyle.Italic,
                    fontWeight = activeFontWeight,
                    fontSize = (preferences.fontSizeSp * 0.9f).coerceAtLeast(12f).sp,
                  ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
        }

        SelectionContainer {
          Text(
            text = message.body,
            color = bodyTextColor,
          style =
            MaterialTheme.typography.bodyLarge.copy(
              fontSize = preferences.fontSizeSp.sp,
              lineHeight = (preferences.fontSizeSp * 1.35f).sp,
              fontWeight = activeFontWeight,
            ),
          )
        }

        Spacer(modifier = Modifier.height(5.dp))

        Row(
          modifier =
            Modifier.align(Alignment.End)
              .clip(RoundedCornerShape(6.dp))
              .clickable(enabled = message.isOutgoing) { onTapDetails() },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          val timeToShow =
            if (
              preferences.showDeliveryTimestamp &&
                message.status == MessageStatus.DELIVERED &&
                message.deliveryTimestamp != null
            ) {
              "Del. ${PdDateFormatter.formatBubbleTime(message.deliveryTimestamp)}"
            } else {
              PdDateFormatter.formatBubbleTime(message.timestamp)
            }

          Text(
            text = timeToShow,
            color = bodyTextColor.copy(alpha = 0.72f),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.5.sp,
          )

          if (message.isOutgoing && preferences.deliveryReportsEnabled) {
            DeliveryStatusIndicator(
              status = message.status,
              isEmulatorSimulated = message.isEmulatorSimulated,
              style = preferences.deliveryDisplayStyle,
              tint = bodyTextColor,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DeliveryStatusIndicator(
  status: MessageStatus,
  isEmulatorSimulated: Boolean,
  style: DeliveryDisplayStyle,
  tint: Color,
) {
  val label =
    when (status) {
      MessageStatus.QUEUED -> "Queued"
      MessageStatus.SENDING -> "Sending"
      MessageStatus.PENDING -> "Pending"
      MessageStatus.SENT -> "Sent"
      MessageStatus.DELIVERED -> if (isEmulatorSimulated) "Delivered (Emulator)" else "Delivered"
      MessageStatus.FAILED -> "Failed"
      MessageStatus.UNCONFIRMED -> "Unconfirmed"
      MessageStatus.RECEIVED -> ""
    }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    if (style != DeliveryDisplayStyle.TEXT) {
      when (status) {
        MessageStatus.DELIVERED ->
          Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = "Delivered",
            tint = Color(0xFF60A5FA),
            modifier = Modifier.size(14.dp),
          )
        MessageStatus.SENT ->
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Sent",
            tint = tint.copy(alpha = 0.68f),
            modifier = Modifier.size(13.dp),
          )
        MessageStatus.UNCONFIRMED ->
          Icon(
            imageVector = Icons.Default.WarningAmber,
            contentDescription = "Delivery confirmation unconfirmed",
            tint = Color(0xFFFDE68A),
            modifier = Modifier.size(13.dp),
          )
        MessageStatus.FAILED ->
          Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = "Failed",
            tint = Color(0xFFFFB4AB),
            modifier = Modifier.size(14.dp),
          )
        else ->
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = label,
            tint = tint.copy(alpha = 0.72f),
            modifier = Modifier.size(12.dp),
          )
      }
    }
    if (style != DeliveryDisplayStyle.TICKS && label.isNotEmpty()) {
      Text(
        text = label,
        color =
          when (status) {
            MessageStatus.FAILED -> Color(0xFFFFDAD6)
            MessageStatus.UNCONFIRMED -> Color(0xFFFDE68A)
            else -> tint.copy(alpha = 0.80f)
          },
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun MessageActionRow(
  label: String,
  icon: ImageVector,
  isDestructive: Boolean = false,
  onClick: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val color = if (isDestructive) PdDangerRed else theme.textPrimary
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
    Spacer(modifier = Modifier.width(12.dp))
    Text(text = label, color = color, fontWeight = FontWeight.Medium)
  }
}
