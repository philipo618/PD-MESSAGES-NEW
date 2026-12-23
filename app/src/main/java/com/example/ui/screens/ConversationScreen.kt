package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.MessageTonePlayer
import com.example.audio.ReceivedToneOption
import com.example.data.local.UserPreferences
import com.example.domain.AvatarTarget
import com.example.domain.BubbleStyleOption
import com.example.domain.Categorizer
import com.example.domain.CharacterCounterMode
import com.example.domain.ChatMessage
import com.example.domain.ContactInfo
import com.example.domain.CustomAvatarRecord
import com.example.domain.DeliveryDisplayStyle
import com.example.domain.MessageReactionItem
import com.example.domain.MessageStatus
import com.example.domain.ReactionProtocol
import com.example.domain.ReplyProtocol
import com.example.domain.ReplyTarget
import com.example.domain.ResolvedWallpaper
import com.example.domain.SimCardInfo
import com.example.telephony.ActiveChatTracker
import com.example.telephony.SimEnvironmentState
import com.example.ui.components.AnimatedEmojiBubble
import com.example.ui.components.ChatWallpaperContainer
import com.example.ui.components.ContactAttachmentDialog
import com.example.ui.components.ContactAvatar
import com.example.ui.components.ConversationWallpaperDialog
import com.example.ui.components.DoubleBorderReactionBar
import com.example.ui.components.EmojiMessageDetector
import com.example.ui.components.ExtendedReactionEmojiPickerDialog
import com.example.ui.components.InlineReactionBadge
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.ReactionDetailsDialog
import com.example.ui.components.SmartLinkText
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdFontWeight
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed
import com.example.ui.theme.TileAudioBg
import com.example.ui.theme.TileAudioIcon
import com.example.ui.theme.TileCameraBg
import com.example.ui.theme.TileCameraIcon
import com.example.ui.theme.TileContactBg
import com.example.ui.theme.TileContactIcon
import com.example.ui.theme.TileFileBg
import com.example.ui.theme.TileFileIcon
import com.example.ui.theme.TileGalleryBg
import com.example.ui.theme.TileGalleryIcon
import com.example.ui.theme.TileVideoBg
import com.example.ui.theme.TileVideoIcon
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConversationScreen(
  address: String,
  initialDraft: String = "",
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
  customNotificationSoundUri: String? = null,
  customNotificationSoundLabel: String? = null,
  customInChatSoundUri: String? = null,
  customInChatSoundLabel: String? = null,
  activeSims: List<SimCardInfo>,
  simEnvironmentState: SimEnvironmentState = SimEnvironmentState(),
  selectedSubId: Int,
  isDefaultSmsApp: Boolean,
  hasSmsPermissions: Boolean = true,
  contacts: List<ContactInfo> = emptyList(),
  hasContactsPermission: Boolean = false,
  onRequestContactsPermission: () -> Unit = {},
  onBack: () -> Unit,
  onSendMessage: (body: String, replyTarget: ReplyTarget?, onSent: (accepted: Boolean) -> Unit) -> Unit,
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
  onUpdateNotificationSound: (soundUri: String?, soundLabel: String?) -> Unit = { _, _ -> },
  onUpdateInChatSound: (soundUri: String?, soundLabel: String?) -> Unit = { _, _ -> },
  onRefreshContacts: () -> Unit = {},
  onReactToMessage: (message: ChatMessage, emoji: String) -> Unit = { _, _ -> },
  onRecordRecentPickerEmoji: (String) -> Unit = {},
  onShowNotice: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  val is24Hour = rememberIs24HourFormat()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val listState = rememberLazyListState()
  val haptics = LocalHapticFeedback.current

  var draftText by remember(address, initialDraft) { mutableStateOf(initialDraft) }
  var isSendingDispatch by remember { mutableStateOf(false) }
  var activeReplyTarget by remember { mutableStateOf<ReplyTarget?>(null) }
  var showConfirmReplyDialog by remember { mutableStateOf(false) }
  var showAttachmentTray by remember { mutableStateOf(false) }
  var showEmojiQuickBar by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var showSoundPickerDialog by remember { mutableStateOf(false) }
  var showContactAttachmentDialog by remember { mutableStateOf(false) }
  var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
  var messageForEmojiPicker by remember { mutableStateOf<ChatMessage?>(null) }
  var messageForReactionDetails by remember { mutableStateOf<ChatMessage?>(null) }
  var messageForDetails by remember { mutableStateOf<ChatMessage?>(null) }
  var messageForTextSelection by remember { mutableStateOf<ChatMessage?>(null) }
  val selectedMessages = remember { mutableStateListOf<ChatMessage>() }
  var confirmBulkMessageDelete by remember { mutableStateOf(false) }
  var pendingMmsHandoffUri by remember { mutableStateOf<Pair<Uri, String>?>(null) }
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

  BackHandler {
    when {
      messageForEmojiPicker != null -> messageForEmojiPicker = null
      messageForReactionDetails != null -> messageForReactionDetails = null
      selectedMessageForActions != null -> selectedMessageForActions = null
      messageForTextSelection != null -> messageForTextSelection = null
      messageForDetails != null -> messageForDetails = null
      showSoundPickerDialog -> showSoundPickerDialog = false
      showWallpaperDialog -> showWallpaperDialog = false
      showContactAttachmentDialog -> showContactAttachmentDialog = false
      pendingMmsHandoffUri != null -> pendingMmsHandoffUri = null
      confirmBulkMessageDelete -> confirmBulkMessageDelete = false
      showConfirmReplyDialog -> showConfirmReplyDialog = false
      selectedMessages.isNotEmpty() -> selectedMessages.clear()
      showAttachmentTray -> showAttachmentTray = false
      showEmojiQuickBar -> showEmojiQuickBar = false
      activeReplyTarget != null -> activeReplyTarget = null
      else -> onBack()
    }
  }

  val showSaveContactAction =
    remember(isSavedContact, address) {
      !isSavedContact && Categorizer.isValidRecipient(address)
    }

  val saveContactLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      onRefreshContacts()
    }

  DisposableEffect(address, lifecycleOwner) {
    var sessionToken =
      if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        ActiveChatTracker.setActiveChatAddress(address)
      } else {
        0L
      }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          sessionToken = ActiveChatTracker.setActiveChatAddress(address)
        }
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP -> {
          ActiveChatTracker.clearActiveChatIfMatches(address, sessionToken)
          if (sessionToken != 0L) {
            MessageTonePlayer.stopInChatIncomingPlayback()
          }
          sessionToken = 0L
        }
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      ActiveChatTracker.clearActiveChatIfMatches(address, sessionToken)
      if (sessionToken != 0L) {
        MessageTonePlayer.stopInChatIncomingPlayback()
      }
    }
  }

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
  val baseSubtitle =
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
  val subtitleText =
    if (showSaveContactAction) "Unknown contact • $baseSubtitle" else baseSubtitle

  var hasInitiallyPositioned by remember(address) { mutableStateOf(false) }
  var previousMessageCount by remember(address) { mutableIntStateOf(0) }
  LaunchedEffect(address, messages.size) {
    if (messages.isEmpty()) {
      previousMessageCount = 0
      return@LaunchedEffect
    }
    val lastIndex = messages.lastIndex
    if (!hasInitiallyPositioned) {
      listState.scrollToItem(lastIndex)
      hasInitiallyPositioned = true
    } else if (messages.size > previousMessageCount) {
      val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
      val isNearBottom = lastVisible >= (previousMessageCount - 2).coerceAtLeast(0)
      val newestIsOutgoing = messages.lastOrNull()?.isOutgoing == true
      if (isNearBottom || newestIsOutgoing) {
        listState.animateScrollToItem(lastIndex)
      }
    }
    previousMessageCount = messages.size
  }

  // Pickers for 6-item Attachment Tray
  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        showAttachmentTray = false
        pendingMmsHandoffUri = uri to "image/*"
      }
    }

  val videoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        showAttachmentTray = false
        pendingMmsHandoffUri = uri to "video/*"
      }
    }

  val audioPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        showAttachmentTray = false
        val mime = context.contentResolver.getType(uri) ?: "audio/*"
        pendingMmsHandoffUri = uri to mime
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

  val callPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      val result =
        if (granted) {
          com.example.telecom.CallDialerHelper.placeCall(
            context = context,
            rawNumber = address,
            preferredSubId = selectedSubId,
            allowPermissionPrompt = false,
          )
        } else {
          com.example.telecom.CallDialerHelper.openSystemDialFallback(
            context = context,
            cleanNumber = com.example.telecom.CallDialerHelper.sanitizeDialNumber(address),
            reason = "Call permission was not granted. Opened the dialer instead.",
          )
        }
      when (result) {
        is com.example.telecom.CallDispatchResult.OpenedDialerFallback -> onShowNotice(result.reason)
        is com.example.telecom.CallDispatchResult.Failed -> onShowNotice(result.reason)
        else -> {}
      }
    }

  fun toggleSelectedMessage(message: ChatMessage) {
    if (selectedMessages.any { it.id == message.id && it.trackingKey == message.trackingKey }) {
      selectedMessages.removeAll { it.id == message.id && it.trackingKey == message.trackingKey }
    } else {
      selectedMessages.add(message)
    }
  }

  fun fireInstantSendHaptic() {
    if (!hasSmsPermissions || simEnvironmentState.isAirplaneModeOn) return
    MessageTonePlayer.triggerSendHaptic(
      context = context,
      enabled = preferences.outgoingHapticEnabled,
    ) {
      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
  }

  fun executeDispatch(textToSend: String, reply: ReplyTarget?, clearDraft: Boolean = true) {
    if (isSendingDispatch || textToSend.isBlank()) return
    isSendingDispatch = true
    onSendMessage(textToSend, reply) { accepted ->
      isSendingDispatch = false
      if (accepted) {
        val isVisibleActiveChat =
          lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            ActiveChatTracker.isConversationVisibleToUser(context, address)
        if (isVisibleActiveChat) {
          MessageTonePlayer.playSentIfEnabled(
            context = context,
            enabled = preferences.sentMessageSoundEnabled,
            toneId = preferences.sentToneId,
          )
        }
        if (clearDraft) {
          draftText = ""
          activeReplyTarget = null
          showConfirmReplyDialog = false
        }
      }
    }
  }

  fun performSend() {
    val textToSend = draftText.trim()
    if (textToSend.isEmpty() || isSendingDispatch) return
    val reply = activeReplyTarget
    if (reply != null && preferences.confirmReplyBeforeSending && !showConfirmReplyDialog) {
      showConfirmReplyDialog = true
      return
    }
    fireInstantSendHaptic()
    executeDispatch(textToSend, reply, clearDraft = true)
  }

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
        if (showSaveContactAction) {
          Box(
            modifier =
              Modifier.heightIn(min = 48.dp)
                .padding(end = 2.dp)
                .clip(RoundedCornerShape(20.dp))
                .clickable {
                  val insertIntent =
                    Intent(ContactsContract.Intents.Insert.ACTION).apply {
                      type = ContactsContract.RawContacts.CONTENT_TYPE
                      putExtra(ContactsContract.Intents.Insert.PHONE, address)
                    }
                  runCatching { saveContactLauncher.launch(insertIntent) }
                    .onFailure { onShowNotice("Could not open Contacts app on this device.") }
                }
                .testTag("save_unknown_contact_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Row(
              modifier =
                Modifier.clip(RoundedCornerShape(20.dp))
                  .background(Color.White.copy(alpha = 0.2f))
                  .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                  .padding(horizontal = 10.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Default.PersonAdd,
                contentDescription = "Save Contact",
                tint = theme.onHeader,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(5.dp))
              Text(
                text = "Save Contact",
                color = theme.onHeader,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
          }
        }
        IconButton(
          onClick = {
            when (
              val result =
                com.example.telecom.CallDialerHelper.placeCall(
                  context = context,
                  rawNumber = address,
                  preferredSubId = selectedSubId,
                  allowPermissionPrompt = true,
                )
            ) {
              is com.example.telecom.CallDispatchResult.NeedsCallPermission -> {
                callPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
              }
              is com.example.telecom.CallDispatchResult.OpenedDialerFallback -> {
                onShowNotice(result.reason)
              }
              is com.example.telecom.CallDispatchResult.Failed -> {
                onShowNotice(result.reason)
              }
              is com.example.telecom.CallDispatchResult.PlacedViaTelecom -> {}
            }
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
              text = {
                Text(
                  if (!customNotificationSoundUri.isNullOrBlank() || !customInChatSoundUri.isNullOrBlank()) {
                    "Notification & Chat Sounds (Custom)"
                  } else {
                    "Notification & Chat Sounds"
                  }
                )
              },
              leadingIcon = { Icon(Icons.Default.Notifications, contentDescription = null) },
              onClick = {
                showOverflowMenu = false
                showSoundPickerDialog = true
              },
              modifier = Modifier.testTag("menu_conversation_sound"),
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
            val allSelected = selectedMessages.size == messages.size
            Surface(
              color = theme.surface,
              tonalElevation = 3.dp,
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 6.dp)
                  .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp))
                  .testTag("message_selection_toolbar"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${selectedMessages.size} selected",
                  color = theme.textPrimary,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                IconButton(
                  onClick = {
                    selectedMessages.clear()
                    if (!allSelected) selectedMessages.addAll(messages)
                  },
                  modifier = Modifier.testTag("message_select_all_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.SelectAll,
                    contentDescription = if (allSelected) "Deselect all" else "Select all",
                    tint = theme.primary,
                  )
                }
                IconButton(
                  onClick = {
                    val orderedCopy =
                      messages
                        .filter { m -> selectedMessages.any { it.id == m.id && it.trackingKey == m.trackingKey } }
                        .joinToString("\n") { it.body }
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("SMS Messages", orderedCopy))
                    onShowNotice("Copied ${selectedMessages.size} message(s).")
                    selectedMessages.clear()
                  },
                  modifier = Modifier.testTag("message_bulk_copy_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy selected",
                    tint = theme.primary,
                  )
                }
                IconButton(
                  onClick = { confirmBulkMessageDelete = true },
                  modifier = Modifier.testTag("message_bulk_delete_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete selected",
                    tint = PdDangerRed,
                  )
                }
                TextButton(
                  onClick = { selectedMessages.clear() },
                  modifier = Modifier.testTag("message_selection_cancel_btn"),
                ) {
                  Text("Cancel")
                }
              }
            }
          }
          val isListScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
          LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(preferences.bubbleSpacingDp.dp),
          ) {
            items(messages, key = { "${it.trackingKey}_${it.id}" }) { msg ->
              val isSelected = selectedMessages.any { it.id == msg.id && it.trackingKey == msg.trackingKey }
              val isReactionTarget =
                selectedMessageForActions?.let {
                  it.id == msg.id && it.trackingKey == msg.trackingKey
                } == true
              SwipeableMessageBubble(
                message = msg,
                contactDisplayName = displayTitle,
                preferences = preferences,
                inSelectionMode = selectedMessages.isNotEmpty(),
                isSelected = isSelected,
                isReactionHighlighted = isReactionTarget,
                isScrolling = isListScrolling,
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
                  if (selectedMessages.isNotEmpty()) {
                    toggleSelectedMessage(msg)
                  } else {
                    MessageTonePlayer.triggerReactionHaptic(context) {
                      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    selectedMessageForActions = msg
                  }
                },
                onTapMessage = {
                  if (selectedMessages.isNotEmpty()) toggleSelectedMessage(msg)
                  else if (msg.status == MessageStatus.FAILED || msg.status == MessageStatus.UNCONFIRMED) {
                    messageForDetails = msg
                  }
                },
                onTapDetails = { messageForDetails = msg },
                onOpenReactionDetails = { messageForReactionDetails = msg },
                onShowNotice = onShowNotice,
              )
            }
          }
        }
      }
    }

    // 2x3 Attachment Tray matching mockup: Gallery, Camera, Video | Audio, Contact / Phone No., Files (NO Location)
    AnimatedVisibility(visible = showAttachmentTray) {
      Surface(
        color = theme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp))
            .testTag("attachment_tray"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            AttachmentTile(
              label = "Gallery",
              icon = Icons.Default.Image,
              bg = TileGalleryBg,
              tint = TileGalleryIcon,
              tag = "attach_gallery",
              modifier = Modifier.weight(1f),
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
              modifier = Modifier.weight(1f),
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
              label = "Video",
              icon = Icons.Default.Videocam,
              bg = TileVideoBg,
              tint = TileVideoIcon,
              tag = "attach_video",
              modifier = Modifier.weight(1f),
            ) {
              videoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            AttachmentTile(
              label = "Audio",
              icon = Icons.Default.MusicNote,
              bg = TileAudioBg,
              tint = TileAudioIcon,
              tag = "attach_audio",
              modifier = Modifier.weight(1f),
            ) {
              audioPickerLauncher.launch(arrayOf("audio/*"))
            }
            AttachmentTile(
              label = "Contact /\nPhone No.",
              icon = Icons.Default.AccountCircle,
              bg = TileContactBg,
              tint = TileContactIcon,
              tag = "attach_contact",
              modifier = Modifier.weight(1f),
            ) {
              showAttachmentTray = false
              showContactAttachmentDialog = true
            }
            AttachmentTile(
              label = "Files",
              icon = Icons.Default.Folder,
              bg = TileFileBg,
              tint = TileFileIcon,
              tag = "attach_file",
              modifier = Modifier.weight(1f),
            ) {
              filePickerLauncher.launch(arrayOf("*/*"))
            }
          }
        }
      }
    }

    // Offline Animated & Regular Emoji Picker Panel (inserts plain Unicode text into SMS draft)
    AnimatedVisibility(visible = showEmojiQuickBar) {
      com.example.ui.components.EmojiPickerPanel(
        recentEmojisCsv = preferences.recentPickerEmojis,
        onSelectEmoji = { emoji ->
          draftText += emoji
          onRecordRecentPickerEmoji(emoji)
        },
        onBackspace = {
          if (draftText.isNotEmpty()) {
            val lastCpStart = draftText.offsetByCodePoints(draftText.length, -1)
            draftText = draftText.substring(0, lastCpStart)
          }
        },
        onClose = { showEmojiQuickBar = false },
      )
    }

    // Reply Preview Sheet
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

    // Composer Bar
    Surface(
      color = theme.surface,
      tonalElevation = 4.dp,
      modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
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
                  if (draftText.isNotBlank() && !isSendingDispatch) theme.primary
                  else theme.primary.copy(alpha = 0.45f)
                )
                .clickable(enabled = draftText.isNotBlank() && !isSendingDispatch) { performSend() }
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

  // Contact / Phone Number Attachment Dialog with Pre-Send Preview & Confirmation
  if (showContactAttachmentDialog) {
    ContactAttachmentDialog(
      contacts = contacts,
      hasContactsPermission = hasContactsPermission,
      onRequestContactsPermission = onRequestContactsPermission,
      onDismiss = { showContactAttachmentDialog = false },
      onInsertIntoDraft = { selection ->
        val formatted = selection.toFormattedSmsText()
        draftText = if (draftText.isBlank()) formatted else "$draftText\n\n$formatted"
        showContactAttachmentDialog = false
      },
      onSendImmediately = { selection ->
        val formatted = selection.toFormattedSmsText()
        showContactAttachmentDialog = false
        fireInstantSendHaptic()
        executeDispatch(formatted, activeReplyTarget, clearDraft = false)
      },
    )
  }

  // Optional "Confirm Reply Before Sending" dialog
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
            fireInstantSendHaptic()
            executeDispatch(draftText.trim(), target, clearDraft = true)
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

  // Long-press Double-Border Floating Reaction Bar + Message Actions Overlay
  selectedMessageForActions?.let { msg ->
    val liveMsg =
      messages.firstOrNull { it.id == msg.id && it.trackingKey == msg.trackingKey } ?: msg
    val quickEmojis =
      remember(preferences.recentReactionEmojis) {
        ReactionProtocol.parseRecentEmojisCsv(preferences.recentReactionEmojis).take(5)
      }
    Dialog(
      onDismissRequest = { selectedMessageForActions = null },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .widthIn(max = 400.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        DoubleBorderReactionBar(
          quickEmojis = quickEmojis,
          currentReactions = liveMsg.reactions,
          onSelectEmoji = { emoji ->
            onReactToMessage(liveMsg, emoji)
            selectedMessageForActions = null
          },
          onMoreClick = {
            selectedMessageForActions = null
            messageForEmojiPicker = liveMsg
          },
        )

        // Message Actions Menu
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(22.dp),
          shadowElevation = 8.dp,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp)),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Text(
              text = "Message Actions",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = theme.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(onClick = { selectedMessageForActions = null }) { Text("Close") }
            }
          }
        }
      }
    }
  }

  // Functional Extended Emoji Picker triggered by '+' button
  messageForEmojiPicker?.let { msg ->
    val liveMsg =
      messages.firstOrNull { it.id == msg.id && it.trackingKey == msg.trackingKey } ?: msg
    ExtendedReactionEmojiPickerDialog(
      recentReactionEmojisCsv = preferences.recentReactionEmojis,
      currentReactions = liveMsg.reactions,
      onSelectEmoji = { emoji ->
        onReactToMessage(liveMsg, emoji)
        messageForEmojiPicker = null
      },
      onDismiss = { messageForEmojiPicker = null },
    )
  }

  // Reaction Details dialog opened by tapping a bubble's inline reaction badge
  messageForReactionDetails?.let { msg ->
    val liveMsg =
      messages.firstOrNull { it.id == msg.id && it.trackingKey == msg.trackingKey } ?: msg
    if (liveMsg.reactions.isEmpty()) {
      messageForReactionDetails = null
    } else {
      ReactionDetailsDialog(
        reactions = liveMsg.reactions,
        onRemoveReaction = { emoji ->
          MessageTonePlayer.triggerReactionHaptic(context) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          }
          onReactToMessage(liveMsg, emoji)
          messageForReactionDetails = null
        },
        onDismiss = { messageForReactionDetails = null },
      )
    }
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
          },
          modifier = Modifier.testTag("confirm_bulk_delete_messages_btn"),
        ) { Text("Delete", color = PdDangerRed, fontWeight = FontWeight.Bold) }
      },
      dismissButton = { TextButton(onClick = { confirmBulkMessageDelete = false }) { Text("Cancel") } },
    )
  }

  // Enhanced Partial Text / Word Selection Dialog
  messageForTextSelection?.let { msg ->
    val words = remember(msg.body) { msg.body.split(Regex("\\s+")).filter { it.isNotBlank() } }
    val selectedIndices = remember(msg.id) { mutableStateListOf<Int>() }
    AlertDialog(
      onDismissRequest = { messageForTextSelection = null },
      title = { Text("Select text to copy") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Tap words below or drag-select inside the text box:",
            fontSize = 12.sp,
            color = theme.textSecondary,
          )
          Surface(
            color = theme.background,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp)),
          ) {
            SelectionContainer {
              Text(
                text = msg.body,
                color = theme.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
          if (words.isNotEmpty()) {
            HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              words.forEachIndexed { idx, word ->
                val isPicked = idx in selectedIndices
                Box(
                  modifier =
                    Modifier.clip(RoundedCornerShape(8.dp))
                      .background(if (isPicked) theme.primary else theme.incomingBubble)
                      .clickable {
                        if (isPicked) selectedIndices.remove(idx) else selectedIndices.add(idx)
                      }
                      .padding(horizontal = 8.dp, vertical = 5.dp)
                      .testTag("word_chip_$idx"),
                ) {
                  Text(
                    text = word,
                    fontSize = 13.sp,
                    color = if (isPicked) Color.White else theme.textPrimary,
                    fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal,
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (selectedIndices.isNotEmpty()) {
            Button(
              onClick = {
                val chosen = selectedIndices.sorted().joinToString(" ") { words[it] }
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Selected words", chosen))
                messageForTextSelection = null
                onShowNotice("Copied selected text: $chosen")
              },
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.testTag("copy_selected_words_btn"),
            ) {
              Text("Copy Selected (${selectedIndices.size})", color = Color.White)
            }
          }
          TextButton(
            onClick = {
              val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText("SMS", msg.body))
              messageForTextSelection = null
              onShowNotice("Copied full message.")
            },
            modifier = Modifier.testTag("copy_full_message_btn"),
          ) { Text("Copy Full") }
        }
      },
      dismissButton = {
        TextButton(onClick = { messageForTextSelection = null }) { Text("Close") }
      },
    )
  }

  // Message Details Dialog (honest delivery, never shows raw "Unconfirmed")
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
          "Sent (Carrier delivery confirmation unavailable)"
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
          Text("Sent/Received: ${PdDateFormatter.formatFull(msg.timestamp, is24Hour)}")
          Text("Status: $statusLabel")
          if (msg.deliveryTimestamp != null) {
            Text("Delivered at: ${PdDateFormatter.formatFull(msg.deliveryTimestamp, is24Hour)}")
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
                "Carrier note: Some mobile networks do not return SMS-STATUS-REPORT delivery PDUs even after the message has been transmitted.",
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
              onSendMessage(msg.body, null) { _ -> }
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

  if (showSoundPickerDialog) {
    ConversationSoundPickerDialog(
      contactDisplayName = displayTitle,
      preferences = preferences,
      customOutsideSoundUri = customNotificationSoundUri,
      customOutsideSoundLabel = customNotificationSoundLabel,
      customInChatSoundUri = customInChatSoundUri,
      customInChatSoundLabel = customInChatSoundLabel,
      onUpdateOutsideSound = onUpdateNotificationSound,
      onUpdateInChatSound = onUpdateInChatSound,
      onShowNotice = onShowNotice,
      onDismiss = { showSoundPickerDialog = false },
    )
  }

  pendingMmsHandoffUri?.let { (uri, mime) ->
    AlertDialog(
      onDismissRequest = { pendingMmsHandoffUri = null },
      title = { Text("Send Media via MMS") },
      text = {
        Text(
          "Ordinary SMS supports text only. Sending images, video, audio, or files requires carrier MMS (MMSC/APN). " +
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
private fun ConversationSoundPickerDialog(
  contactDisplayName: String,
  preferences: UserPreferences,
  customOutsideSoundUri: String?,
  customOutsideSoundLabel: String?,
  customInChatSoundUri: String?,
  customInChatSoundLabel: String?,
  onUpdateOutsideSound: (soundUri: String?, soundLabel: String?) -> Unit,
  onUpdateInChatSound: (soundUri: String?, soundLabel: String?) -> Unit,
  onShowNotice: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val activePreviewKey by MessageTonePlayer.activePreviewKey.collectAsStateWithLifecycle()
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = Outside App, 1 = Inside Chat

  DisposableEffect(Unit) {
    MessageTonePlayer.warmUp(context)
    onDispose { MessageTonePlayer.stopPlayback() }
  }

  val isInChatTab = selectedTab == 1
  val activeUri = if (isInChatTab) customInChatSoundUri else customOutsideSoundUri
  val activeLabel = if (isInChatTab) customInChatSoundLabel else customOutsideSoundLabel
  val onSelectSound = if (isInChatTab) onUpdateInChatSound else onUpdateOutsideSound
  val previewPrefix = if (isInChatTab) "conv_in_chat" else "conv_outside"

  val pickAudioLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val label = resolveAudioDisplayName(context, uri)
        onSelectSound(uri.toString(), label)
      }
    }

  val globalLabel =
    if (isInChatTab) {
      if (ReceivedToneOption.isCustomStorage(preferences.inChatReceivedToneId)) {
        preferences.inChatReceivedToneCustomLabel.ifBlank { ReceivedToneOption.CUSTOM_STORAGE_LABEL }
      } else {
        ReceivedToneOption.fromId(preferences.inChatReceivedToneId).label
      }
    } else {
      if (ReceivedToneOption.isCustomStorage(preferences.receivedToneId)) {
        preferences.receivedToneCustomLabel.ifBlank { ReceivedToneOption.CUSTOM_STORAGE_LABEL }
      } else {
        ReceivedToneOption.fromId(preferences.receivedToneId).label
      }
    }
  val isUsingGlobal = activeUri.isNullOrBlank()
  val isStorageOverride = !isUsingGlobal && !activeUri.startsWith("builtin:")

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text("Notification & Chat Sounds", fontWeight = FontWeight.Bold)
        Text(
          text = "Separate sounds for $contactDisplayName",
          fontSize = 12.sp,
          color = theme.textSecondary,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(theme.background)
              .border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp))
              .padding(3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          val tabs = listOf("Outside App" to "conv_sound_tab_outside", "Inside Chat" to "conv_sound_tab_in_chat")
          tabs.forEachIndexed { idx, (label, tag) ->
            val selected = selectedTab == idx
            Box(
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(10.dp))
                  .background(if (selected) theme.primary else Color.Transparent)
                  .clickable {
                    MessageTonePlayer.stopPlayback()
                    selectedTab = idx
                  }
                  .padding(vertical = 8.dp)
                  .testTag(tag),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else theme.textSecondary,
              )
            }
          }
        }

        Text(
          text =
            if (isInChatTab) {
              "Soft sound played only while this chat screen is open."
            } else {
              "Notification sound played when outside this chat, in another app, or screen off."
            },
          fontSize = 11.5.sp,
          color = theme.textSecondary,
        )

        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 330.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isUsingGlobal) theme.primary.copy(alpha = 0.12f) else theme.background)
                .border(
                  width = 1.dp,
                  color = if (isUsingGlobal) theme.primary else theme.cardBorder,
                  shape = RoundedCornerShape(12.dp),
                )
                .clickable { onSelectSound(null, null) }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag(if (isInChatTab) "conv_in_chat_sound_global_default" else "conv_sound_global_default"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(selected = isUsingGlobal, onClick = { onSelectSound(null, null) })
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isInChatTab) "Use Global In-Chat Default" else "Use Global Default",
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                color = theme.textPrimary,
              )
              Text("Currently: $globalLabel", fontSize = 11.5.sp, color = theme.textSecondary)
            }
          }

          ReceivedToneOption.entries.forEach { option ->
            val isSelected = activeUri == "builtin:${option.id}"
            val isPlaying = activePreviewKey == "$previewPrefix:${option.id}"
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (isSelected) theme.primary.copy(alpha = 0.12f) else theme.background)
                  .border(
                    width = 1.dp,
                    color = if (isSelected) theme.primary else theme.cardBorder,
                    shape = RoundedCornerShape(12.dp),
                  )
                  .clickable { onSelectSound("builtin:${option.id}", option.label) }
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag(
                    if (isInChatTab) "conv_in_chat_sound_option_${option.id}"
                    else "conv_sound_option_${option.id}"
                  ),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = isSelected,
                onClick = { onSelectSound("builtin:${option.id}", option.label) },
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(option.label, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = theme.textPrimary)
              }
              IconButton(
                onClick = {
                  MessageTonePlayer.previewReceivedTone(
                    context = context,
                    toneId = option.id,
                    previewKeyPrefix = previewPrefix,
                    onErrorFallback = onShowNotice,
                  )
                },
              ) {
                Icon(
                  imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                  contentDescription = if (isPlaying) "Stop" else "Preview ${option.label}",
                  tint = theme.primary,
                )
              }
            }
          }

          if (isStorageOverride) {
            Surface(
              color = theme.primary.copy(alpha = 0.12f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().border(1.dp, theme.primary, RoundedCornerShape(12.dp)),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = theme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text("Custom Audio File", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = theme.textPrimary)
                  Text(
                    text = activeLabel?.takeIf { it.isNotBlank() } ?: "Selected audio",
                    fontSize = 11.5.sp,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = {
                    MessageTonePlayer.previewReceivedTone(
                      context = context,
                      toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
                      customUri = activeUri.orEmpty(),
                      previewKeyPrefix = previewPrefix,
                      onErrorFallback = onShowNotice,
                    )
                  },
                ) {
                  val isPlayingCustom =
                    activePreviewKey == "$previewPrefix:${ReceivedToneOption.CUSTOM_STORAGE_ID}"
                  Icon(
                    imageVector = if (isPlayingCustom) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = "Preview custom audio",
                    tint = theme.primary,
                  )
                }
              }
            }
          }

          OutlinedButton(
            onClick = { pickAudioLauncher.launch(arrayOf("audio/*")) },
            shape = RoundedCornerShape(12.dp),
            modifier =
              Modifier.fillMaxWidth()
                .testTag(if (isInChatTab) "conv_in_chat_sound_storage_btn" else "conv_sound_storage_btn"),
          ) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = theme.primary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (isInChatTab) "Choose In-Chat Audio File" else "Choose Audio File From Storage",
              color = theme.primary,
              fontSize = 12.5.sp,
            )
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )
}

@Composable
private fun AttachmentTile(
  label: String,
  icon: ImageVector,
  bg: Color,
  tint: Color,
  tag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val theme = LocalPdTheme.current
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(6.dp).testTag(tag),
  ) {
    Box(
      modifier = Modifier.size(52.dp).clip(CircleShape).background(bg),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label.replace("\n", " "),
        tint = tint,
        modifier = Modifier.size(25.dp),
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      fontSize = 11.5.sp,
      lineHeight = 14.sp,
      fontWeight = FontWeight.Medium,
      color = theme.textPrimary,
      textAlign = TextAlign.Center,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeableMessageBubble(
  message: ChatMessage,
  contactDisplayName: String,
  preferences: UserPreferences,
  inSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  isReactionHighlighted: Boolean = false,
  isScrolling: Boolean = false,
  onSwipeReply: () -> Unit,
  onLongPress: () -> Unit,
  onTapMessage: () -> Unit,
  onTapDetails: () -> Unit,
  onOpenReactionDetails: () -> Unit = {},
  onShowNotice: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  val is24Hour = rememberIs24HourFormat()
  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val highlightScale by
    animateFloatAsState(
      targetValue = if (isReactionHighlighted) 1.025f else 1f,
      label = "bubbleReactionScale",
    )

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
        .pointerInput(preferences.swipeToReplyEnabled, inSelectionMode, message.id) {
          if (!preferences.swipeToReplyEnabled || inSelectionMode) return@pointerInput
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
          .background(if (isSelected) theme.primary.copy(alpha = 0.12f) else Color.Transparent)
          .padding(horizontal = if (isSelected) 4.dp else 0.dp)
          .offset { IntOffset(dragOffset.value.roundToInt(), 0) },
      horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (inSelectionMode && !message.isOutgoing) {
        SelectionIndicatorIcon(isSelected = isSelected, tint = theme.primary)
        Spacer(modifier = Modifier.width(6.dp))
      }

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

      val linkAccentColor =
        if (message.isOutgoing) Color(0xFFE0F2FE) else theme.primary

      val badgeMessageKey =
        remember(message.id, message.trackingKey) {
          if (message.id > 0) message.id.toString() else message.trackingKey
        }
      val standaloneEmojis =
        remember(message.body) { EmojiMessageDetector.parseStandaloneEmojis(message.body) }

      Column(
        horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start,
      ) {
        Box {
          if (standaloneEmojis != null) {
            AnimatedEmojiBubble(
              emojis = standaloneEmojis,
              isOutgoing = message.isOutgoing,
              replyToSnippet = message.replyToSnippet,
              testTagPrefix = "message_bubble",
              messageTagId = message.id.toString(),
              isSelected = isSelected,
              isReactionHighlighted = isReactionHighlighted,
              isPlaying = !isScrolling,
              onClick = { onTapMessage() },
              onLongClick = onLongPress,
              modifier =
                Modifier.scale(highlightScale)
                  .padding(bottom = if (message.reactions.isNotEmpty()) 12.dp else 0.dp),
              footerContent = {
                Row(
                  modifier =
                    Modifier.clip(RoundedCornerShape(6.dp))
                      .combinedClickable(
                        enabled = message.isOutgoing,
                        onClick = { onTapDetails() },
                        onLongClick = onLongPress,
                      ),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  val timeToShow =
                    if (
                      preferences.showDeliveryTimestamp &&
                        message.status == MessageStatus.DELIVERED &&
                        message.deliveryTimestamp != null
                    ) {
                      "Del. ${PdDateFormatter.formatBubbleTime(message.deliveryTimestamp, is24Hour)}"
                    } else {
                      PdDateFormatter.formatBubbleTime(message.timestamp, is24Hour)
                    }

                  Text(
                    text = timeToShow,
                    color = theme.textSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                  )

                  if (message.isOutgoing && preferences.deliveryReportsEnabled) {
                    DeliveryStatusIndicator(
                      status = message.status,
                      isEmulatorSimulated = message.isEmulatorSimulated,
                      style = preferences.deliveryDisplayStyle,
                      tint = theme.textPrimary,
                    )
                  }
                }
              },
            )
          } else {
            Column(
              modifier =
                bubbleModifier
                  .scale(highlightScale)
                  .then(
                    if (isReactionHighlighted) {
                      Modifier.border(2.dp, theme.primary.copy(alpha = 0.85f), bubbleShape)
                    } else {
                      Modifier
                    }
                  )
                  .combinedClickable(
                    onClick = { onTapMessage() },
                    onLongClick = onLongPress,
                  )
                  .padding(
                    start = 13.dp,
                    end = 13.dp,
                    top = 10.dp,
                    bottom = if (message.reactions.isNotEmpty()) 13.dp else 10.dp,
                  )
                  .testTag("message_bubble_${message.id}")
            ) {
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

            SmartLinkText(
              text = message.body,
              textColor = bodyTextColor,
              linkColor = linkAccentColor,
              style =
                MaterialTheme.typography.bodyLarge.copy(
                  fontSize = preferences.fontSizeSp.sp,
                  lineHeight = (preferences.fontSizeSp * 1.35f).sp,
                  fontWeight = activeFontWeight,
                ),
              onNonLinkTap = onTapMessage,
              onLongPress = onLongPress,
              onShowNotice = onShowNotice,
            )

            Spacer(modifier = Modifier.height(5.dp))

            Row(
              modifier =
                Modifier.align(Alignment.End)
                  .clip(RoundedCornerShape(6.dp))
                  .combinedClickable(
                    enabled = message.isOutgoing,
                    onClick = { onTapDetails() },
                    onLongClick = onLongPress,
                  ),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              val timeToShow =
                if (
                  preferences.showDeliveryTimestamp &&
                    message.status == MessageStatus.DELIVERED &&
                    message.deliveryTimestamp != null
                ) {
                  "Del. ${PdDateFormatter.formatBubbleTime(message.deliveryTimestamp, is24Hour)}"
                } else {
                  PdDateFormatter.formatBubbleTime(message.timestamp, is24Hour)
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

          if (message.reactions.isNotEmpty()) {
            InlineReactionBadge(
              reactions = message.reactions,
              isOutgoing = message.isOutgoing,
              messageKey = badgeMessageKey,
              onClick = onOpenReactionDetails,
              modifier =
                Modifier.align(if (message.isOutgoing) Alignment.BottomEnd else Alignment.BottomStart)
                  .offset(x = if (message.isOutgoing) (-8).dp else 8.dp, y = 12.dp),
            )
          }
        }

        if (message.reactions.isNotEmpty()) {
          Spacer(modifier = Modifier.height(12.dp))
        }
      }

      if (inSelectionMode && message.isOutgoing) {
        Spacer(modifier = Modifier.width(6.dp))
        SelectionIndicatorIcon(isSelected = isSelected, tint = theme.primary)
      }
    }
  }
}

@Composable
private fun SelectionIndicatorIcon(isSelected: Boolean, tint: Color) {
  if (isSelected) {
    Icon(
      imageVector = Icons.Default.CheckCircle,
      contentDescription = "Selected message",
      tint = tint,
      modifier = Modifier.size(20.dp),
    )
  } else {
    Box(
      modifier =
        Modifier.size(20.dp)
          .clip(CircleShape)
          .border(1.5.dp, tint.copy(alpha = 0.45f), CircleShape)
    )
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
      MessageStatus.UNCONFIRMED -> "Sent"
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
        MessageStatus.SENT,
        MessageStatus.UNCONFIRMED ->
          Icon(
            imageVector = Icons.Default.Check,
            contentDescription = "Sent",
            tint = tint.copy(alpha = 0.68f),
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
