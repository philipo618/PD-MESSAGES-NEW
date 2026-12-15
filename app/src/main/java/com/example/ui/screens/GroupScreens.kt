package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.audio.MessageTonePlayer
import com.example.data.local.GroupConversationEntity
import com.example.data.local.GroupMemberEntity
import com.example.data.local.GroupMessageEntity
import com.example.data.local.GroupMessageRecipientEntity
import com.example.data.local.UserPreferences
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.domain.GroupDeliveryMode
import com.example.domain.MessageReactionItem
import com.example.domain.MessageStatus
import com.example.domain.ReactionProtocol
import com.example.domain.ReplyProtocol
import com.example.domain.ResolvedWallpaper
import com.example.domain.SimCardInfo
import com.example.telephony.ActiveChatTracker
import com.example.telephony.CarrierMmsCapability
import com.example.ui.components.AnimatedEmojiBubble
import com.example.ui.components.ChatWallpaperContainer
import com.example.ui.components.ContactAvatar
import com.example.ui.components.ConversationWallpaperDialog
import com.example.ui.components.DoubleBorderReactionBar
import com.example.ui.components.EmojiMessageDetector
import com.example.ui.components.ExtendedReactionEmojiPickerDialog
import com.example.ui.components.GroupAvatar
import com.example.ui.components.InlineReactionBadge
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.ReactionDetailsDialog
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdFontWeight
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed

@Composable
fun CreateGroupScreen(
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  defaultSubId: Int,
  preselectedCandidates: List<Categorizer.RecipientCandidate> = emptyList(),
  ownPhoneNumbers: Set<String> = emptySet(),
  onInspectMmsCapability: (subId: Int) -> CarrierMmsCapability,
  onBack: () -> Unit,
  onCreateGroup: (
    name: String,
    members: List<Categorizer.RecipientCandidate>,
    mode: GroupDeliveryMode,
    avatarUri: Uri?,
  ) -> Unit,
  onShowNotice: (String) -> Unit,
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  var groupName by remember { mutableStateOf("") }
  var deliveryMode by remember { mutableStateOf(GroupDeliveryMode.GROUP_SMS) }
  var searchQuery by remember { mutableStateOf("") }
  var manualNumber by remember { mutableStateOf("") }
  var avatarUri by remember { mutableStateOf<Uri?>(null) }

  var selectedByKey by remember(preselectedCandidates) {
    val map = LinkedHashMap<String, Categorizer.RecipientCandidate>()
    val validated =
      Categorizer.validateAndDeduplicateRecipients(
        candidates = preselectedCandidates,
        ownPhoneNumbers = ownPhoneNumbers,
        maxRecipients = Categorizer.MAX_BULK_RECIPIENTS,
      )
    validated.accepted.take(Categorizer.MAX_BULK_RECIPIENTS).forEach { c ->
      map[c.normalizedKey] = c
    }
    mutableStateOf<Map<String, Categorizer.RecipientCandidate>>(map)
  }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) avatarUri = uri
    }

  val mmsCap = remember(defaultSubId, selectedByKey.size) { onInspectMmsCapability(defaultSubId) }
  val mmsExceedsCap =
    deliveryMode == GroupDeliveryMode.GROUP_MMS && !mmsCap.canSendGroupMmsTo(selectedByKey.size.coerceAtLeast(1))

  val filteredContacts =
    remember(contacts, searchQuery) {
      if (searchQuery.isBlank()) contacts
      else {
        val q = searchQuery.trim().lowercase()
        contacts.filter {
          it.name.lowercase().contains(q) || it.phoneNumber.lowercase().contains(q)
        }
      }
    }

  val ownKeys =
    remember(ownPhoneNumbers) {
      ownPhoneNumbers.mapNotNull { Categorizer.matchKey(it).takeIf { k -> k.isNotBlank() } }.toSet()
    }

  fun addCandidate(candidate: Categorizer.RecipientCandidate) {
    val key = candidate.normalizedKey
    if (!Categorizer.isValidRecipient(candidate.phoneNumber) || key.isBlank()) {
      onShowNotice("Enter a valid phone number.")
      return
    }
    if (ownKeys.contains(key)) {
      onShowNotice("Your own phone number is automatically excluded.")
      return
    }
    if (selectedByKey.containsKey(key)) {
      onShowNotice("${candidate.displayName} is already added.")
      return
    }
    if (selectedByKey.size >= Categorizer.MAX_BULK_RECIPIENTS) {
      onShowNotice("Group limit is ${Categorizer.MAX_BULK_RECIPIENTS} members. Cannot add 101st member.")
      return
    }
    selectedByKey = selectedByKey + (key to candidate.copy(phoneNumber = Categorizer.normalizePhone(candidate.phoneNumber)))
  }

  Column(modifier = Modifier.fillMaxSize().background(theme.background).imePadding()) {
    PdGradientHeader(
      title = "Create Named Group",
      subtitle = "${selectedByKey.size} / ${Categorizer.MAX_BULK_RECIPIENTS} members selected",
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Group Avatar & Name Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Box(
                modifier =
                  Modifier.size(60.dp)
                    .clip(CircleShape)
                    .background(theme.primary.copy(alpha = 0.14f))
                    .border(1.5.dp, theme.primary.copy(alpha = 0.4f), CircleShape)
                    .clickable {
                      photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .testTag("create_group_avatar_picker"),
                contentAlignment = Alignment.Center,
              ) {
                if (avatarUri != null) {
                  AsyncImage(
                    model = avatarUri,
                    contentDescription = "Group avatar preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                } else {
                  Icon(
                    imageVector = Icons.Default.PhotoCamera,
                    contentDescription = "Choose group photo",
                    tint = theme.primary,
                    modifier = Modifier.size(26.dp),
                  )
                }
              }

              Column(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                  value = groupName,
                  onValueChange = { groupName = it.take(64) },
                  label = { Text("Group Name (Required)") },
                  placeholder = { Text("e.g., Family Group, Marketing Team") },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = theme.primary,
                      unfocusedBorderColor = theme.cardBorder,
                    ),
                  modifier = Modifier.fillMaxWidth().testTag("create_group_name_input"),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Chats list always displays your Group Name cleanly.",
                style = MaterialTheme.typography.bodySmall,
                color = theme.textSecondary,
              )
              if (avatarUri != null) {
                TextButton(onClick = { avatarUri = null }) {
                  Text("Remove Photo", fontSize = 12.sp)
                }
              }
            }
          }
        }
      }

      // Delivery Mode Selection
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Group Delivery Mode",
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )

            GroupModeRadioRow(
              selected = deliveryMode == GroupDeliveryMode.GROUP_SMS,
              title = "Group SMS (Individual Delivery)",
              description =
                "Sends ordinary individual SMS to up to 100 members over your SIM card without MMS conversion. Recipients reply to 1-on-1 chats.",
              tag = "mode_group_sms",
              onClick = { deliveryMode = GroupDeliveryMode.GROUP_SMS },
            )

            GroupModeRadioRow(
              selected = deliveryMode == GroupDeliveryMode.GROUP_MMS,
              title = "Group MMS (Shared Carrier Thread)",
              description =
                "Uses carrier MMS if supported by your SIM/APN. Limits may apply depending on your mobile carrier.",
              tag = "mode_group_mms",
              onClick = { deliveryMode = GroupDeliveryMode.GROUP_MMS },
            )

            if (mmsExceedsCap) {
              Surface(
                color = Color(0xFFFEF3C7),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(10.dp)),
              ) {
                Text(
                  text = mmsCap.limitationReason(selectedByKey.size.coerceAtLeast(1))
                    ?: "Carrier Group MMS limit exceeded. Switch to Group SMS (Individual).",
                  color = Color(0xFF92400E),
                  fontSize = 12.sp,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }
          }
        }
      }

      // Selected Members Chips
      if (selectedByKey.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Selected Members (${selectedByKey.size} / ${Categorizer.MAX_BULK_RECIPIENTS})",
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary,
              )
              TextButton(onClick = { selectedByKey = emptyMap() }) {
                Text("Clear All", fontSize = 12.sp)
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              selectedByKey.entries.forEach { (key, candidate) ->
                Surface(
                  color = theme.primary.copy(alpha = 0.12f),
                  shape = RoundedCornerShape(50),
                  modifier =
                    Modifier.border(1.dp, theme.primary.copy(alpha = 0.35f), RoundedCornerShape(50))
                      .testTag("group_selected_chip_$key"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = candidate.displayName,
                      color = theme.primary,
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      imageVector = Icons.Default.Close,
                      contentDescription = "Remove ${candidate.displayName}",
                      tint = theme.primary,
                      modifier =
                        Modifier.size(16.dp).clickable {
                          selectedByKey = selectedByKey - key
                        },
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Manual Number Entry
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = manualNumber,
            onValueChange = { manualNumber = it },
            label = { Text("Add phone number manually") },
            placeholder = { Text("+255 712 345 678") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("create_group_manual_input"),
          )
          Button(
            onClick = {
              val trimmed = manualNumber.trim()
              if (trimmed.isNotBlank()) {
                addCandidate(Categorizer.RecipientCandidate(phoneNumber = trimmed, displayName = trimmed))
                manualNumber = ""
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(52.dp).testTag("create_group_manual_add_btn"),
          ) {
            Icon(Icons.Default.Add, contentDescription = "Add number", tint = Color.White)
          }
        }
      }

      // Search + Select All Visible Contacts
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary) },
            placeholder = { Text("Search contacts to add…") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("create_group_contact_search"),
          )
          if (filteredContacts.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Contacts (${filteredContacts.size})",
                style = MaterialTheme.typography.labelLarge,
                color = theme.textSecondary,
              )
              TextButton(
                onClick = {
                  val next = LinkedHashMap(selectedByKey)
                  var rejectedExtra = false
                  for (c in filteredContacts) {
                    val key = Categorizer.matchKey(c.phoneNumber)
                    if (key.isBlank() || ownKeys.contains(key) || next.containsKey(key)) continue
                    if (next.size >= Categorizer.MAX_BULK_RECIPIENTS) {
                      rejectedExtra = true
                      break
                    }
                    next[key] =
                      Categorizer.RecipientCandidate(
                        phoneNumber = Categorizer.normalizePhone(c.phoneNumber),
                        displayName = c.name,
                        contactId = c.contactId,
                        contactLookupKey = c.lookupKey,
                      )
                  }
                  selectedByKey = next
                  if (rejectedExtra) {
                    onShowNotice("Limit of ${Categorizer.MAX_BULK_RECIPIENTS} members reached. Remaining contacts were not added.")
                  }
                },
                modifier = Modifier.testTag("create_group_select_all_btn"),
              ) {
                Text("Select All Visible")
              }
            }
          }
        }
      }

      items(filteredContacts, key = { "${it.id}_${it.normalizedNumber}" }) { contact ->
        val key = remember(contact.phoneNumber) { Categorizer.matchKey(contact.phoneNumber) }
        val checked = selectedByKey.containsKey(key)
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(if (checked) theme.primary.copy(alpha = 0.08f) else theme.surface)
              .border(1.dp, if (checked) theme.primary.copy(alpha = 0.35f) else theme.cardBorder, RoundedCornerShape(12.dp))
              .clickable {
                if (checked) {
                  selectedByKey = selectedByKey - key
                } else {
                  addCandidate(
                    Categorizer.RecipientCandidate(
                      phoneNumber = contact.phoneNumber,
                      displayName = contact.name,
                      contactId = contact.contactId,
                      contactLookupKey = contact.lookupKey,
                    )
                  )
                }
              }
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("create_group_contact_${contact.id}"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = checked,
            onCheckedChange = null,
          )
          Spacer(modifier = Modifier.width(8.dp))
          ContactAvatar(
            displayName = contact.name,
            photoUri = contact.photoUri,
            size = 40.dp,
            address = contact.phoneNumber,
            isSavedContact = true,
            contactId = contact.contactId,
            contactLookupKey = contact.lookupKey,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(text = contact.name, color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
            Text(text = contact.phoneNumber, color = theme.textSecondary, fontSize = 12.5.sp)
          }
        }
      }
    }

    // Bottom Create CTA
    Surface(
      color = theme.surface,
      tonalElevation = 4.dp,
      modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
      Button(
        onClick = {
          onCreateGroup(
            groupName.trim(),
            selectedByKey.values.toList(),
            deliveryMode,
            avatarUri,
          )
        },
        enabled = groupName.isNotBlank() && selectedByKey.isNotEmpty() && !mmsExceedsCap,
        colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        shape = RoundedCornerShape(14.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .height(50.dp)
            .testTag("create_group_submit_btn"),
      ) {
        Text(
          text = "Create Group (${selectedByKey.size})",
          color = Color.White,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun GroupModeRadioRow(
  selected: Boolean,
  title: String,
  description: String,
  tag: String,
  onClick: () -> Unit,
) {
  val theme = LocalPdTheme.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected) theme.primary.copy(alpha = 0.08f) else theme.background)
        .border(1.dp, if (selected) theme.primary else theme.cardBorder, RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(10.dp)
        .testTag(tag),
    verticalAlignment = Alignment.Top,
  ) {
    RadioButton(selected = selected, onClick = onClick)
    Spacer(modifier = Modifier.width(6.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, color = theme.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
      Spacer(modifier = Modifier.height(2.dp))
      Text(text = description, color = theme.textSecondary, fontSize = 12.sp)
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GroupConversationScreen(
  group: GroupConversationEntity?,
  members: List<GroupMemberEntity>,
  messages: List<GroupMessageEntity>,
  recipientStatuses: List<GroupMessageRecipientEntity>,
  groupReactions: Map<String, List<MessageReactionItem>> = emptyMap(),
  preferences: UserPreferences,
  resolvedWallpaper: ResolvedWallpaper,
  activeSims: List<SimCardInfo>,
  selectedSubId: Int,
  onInspectMmsCapability: (Int) -> CarrierMmsCapability,
  onBack: () -> Unit,
  onOpenGroupInfo: () -> Unit,
  onSelectSim: (Int) -> Unit,
  onSwitchDeliveryMode: (GroupDeliveryMode) -> Unit,
  onSendGroupSms: (body: String, onDone: (accepted: Boolean) -> Unit) -> Unit,
  onLaunchGroupMms: (body: String, attachmentUri: Uri?, mimeType: String?, recipientNumbers: List<String>) -> Unit,
  onRetryFailed: (messageId: String) -> Unit,
  onCancelQueued: (messageId: String) -> Unit,
  onReactToGroupMessage: (GroupMessageEntity, String) -> Unit = { _, _ -> },
  onSetGroupBuiltInWallpaper: (wallpaperId: String, dimAlpha: Float, fitMode: String) -> Unit,
  onSaveGroupCroppedWallpaper: (uri: Uri, scale: Float, oxFrac: Float, oyFrac: Float, dimAlpha: Float, fitMode: String) -> Unit,
  onUpdateGroupWallpaperDimAndFit: (dimAlpha: Float, fitMode: String) -> Unit,
  onResetGroupWallpaper: () -> Unit,
  onDeleteGroup: () -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val haptics = LocalHapticFeedback.current
  val trackedGroupId = group?.groupId.orEmpty()

  DisposableEffect(trackedGroupId, lifecycleOwner) {
    var sessionToken =
      if (trackedGroupId.isNotBlank() && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        ActiveChatTracker.setActiveGroupId(trackedGroupId)
      } else {
        0L
      }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          if (trackedGroupId.isNotBlank()) {
            sessionToken = ActiveChatTracker.setActiveGroupId(trackedGroupId)
          }
        }
        Lifecycle.Event.ON_PAUSE,
        Lifecycle.Event.ON_STOP -> {
          ActiveChatTracker.clearActiveGroupIfMatches(trackedGroupId, sessionToken)
          sessionToken = 0L
        }
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      ActiveChatTracker.clearActiveGroupIfMatches(trackedGroupId, sessionToken)
    }
  }
  var draftText by remember { mutableStateOf("") }
  var pendingAttachmentUri by remember { mutableStateOf<Uri?>(null) }
  var pendingAttachmentMime by remember { mutableStateOf<String?>(null) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }
  var showConfirmSendDialog by remember { mutableStateOf(false) }
  var showMmsBlockedDialog by remember { mutableStateOf<String?>(null) }
  var selectedMessageForBreakdown by remember { mutableStateOf<GroupMessageEntity?>(null) }
  var selectedMessageForActions by remember { mutableStateOf<GroupMessageEntity?>(null) }
  var messageForEmojiPicker by remember { mutableStateOf<GroupMessageEntity?>(null) }
  var messageForReactionDetails by remember { mutableStateOf<GroupMessageEntity?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }
  val listState = rememberLazyListState()

  BackHandler {
    when {
      messageForEmojiPicker != null -> messageForEmojiPicker = null
      messageForReactionDetails != null -> messageForReactionDetails = null
      selectedMessageForActions != null -> selectedMessageForActions = null
      selectedMessageForBreakdown != null -> selectedMessageForBreakdown = null
      showWallpaperDialog -> showWallpaperDialog = false
      showConfirmSendDialog -> showConfirmSendDialog = false
      showMmsBlockedDialog != null -> showMmsBlockedDialog = null
      showDeleteDialog -> showDeleteDialog = false
      else -> onBack()
    }
  }

  var hasInitiallyPositioned by remember(trackedGroupId) { mutableStateOf(false) }
  var previousMessageCount by remember(trackedGroupId) { mutableIntStateOf(0) }
  LaunchedEffect(trackedGroupId, messages.size) {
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

  val mediaPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pendingAttachmentUri = uri
        pendingAttachmentMime = "image/*"
      }
    }

  val groupName = group?.name?.takeIf { it.isNotBlank() } ?: "Group"
  val mode = GroupDeliveryMode.fromStorage(group?.deliveryMode)
  val effectiveSubId =
    when {
      selectedSubId > 0 -> selectedSubId
      (group?.preferredSubId ?: -1) > 0 -> group!!.preferredSubId
      else -> activeSims.firstOrNull { it.isDefaultSms }?.subscriptionId ?: -1
    }
  val activeSimLabel =
    activeSims.firstOrNull { it.subscriptionId == effectiveSubId }?.shortLabel ?: "Default SMS SIM"
  val segmentInfo = remember(draftText) { ReplyProtocol.calculateSegments(draftText) }

  val recipientsByMessageId =
    remember(recipientStatuses) { recipientStatuses.groupBy { it.messageId } }

  fun triggerSendFlow() {
    if (isSubmitting) return
    if (draftText.isBlank() && pendingAttachmentUri == null) return
    if (members.isEmpty()) {
      onShowNotice("Add at least 1 member in Group Info before sending.")
      return
    }
    if (mode == GroupDeliveryMode.GROUP_MMS) {
      val mmsCap = onInspectMmsCapability(effectiveSubId)
      if (!mmsCap.canSendGroupMmsTo(members.size)) {
        showMmsBlockedDialog =
          mmsCap.limitationReason(members.size)
            ?: "Carrier Group MMS limit exceeded for ${members.size} members."
        return
      }
    } else if (pendingAttachmentUri != null) {
      onShowNotice("Group SMS mode supports text only. Switch to Group MMS for media attachments.")
      return
    }
    showConfirmSendDialog = true
  }

  Column(modifier = Modifier.fillMaxSize().background(theme.background).imePadding()) {
    PdGradientHeader(
      title = groupName,
      subtitle = "${members.size} members • ${mode.label}",
      onBack = onBack,
      leadingContent = {
        GroupAvatar(
          groupName = groupName,
          avatarPath = group?.avatarPath,
          size = 40.dp,
          onClick = onOpenGroupInfo,
        )
        Spacer(modifier = Modifier.width(8.dp))
      },
      actions = {
        IconButton(onClick = onOpenGroupInfo, modifier = Modifier.testTag("group_info_btn")) {
          Icon(Icons.Default.Info, contentDescription = "Group Info", tint = theme.onHeader)
        }
        IconButton(onClick = { showWallpaperDialog = true }, modifier = Modifier.testTag("group_wallpaper_btn")) {
          Icon(Icons.Default.Wallpaper, contentDescription = "Group Wallpaper", tint = theme.onHeader)
        }
        Box {
          IconButton(onClick = { showOverflowMenu = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Group options", tint = theme.onHeader)
          }
          DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
            DropdownMenuItem(
              text = { Text("Group Info & Members") },
              onClick = {
                showOverflowMenu = false
                onOpenGroupInfo()
              },
            )
            DropdownMenuItem(
              text = {
                Text(
                  if (mode == GroupDeliveryMode.GROUP_SMS) "Switch to Group MMS"
                  else "Switch to Group SMS (Individual)"
                )
              },
              onClick = {
                showOverflowMenu = false
                onSwitchDeliveryMode(
                  if (mode == GroupDeliveryMode.GROUP_SMS) GroupDeliveryMode.GROUP_MMS
                  else GroupDeliveryMode.GROUP_SMS
                )
              },
            )
            DropdownMenuItem(
              text = { Text("Group Wallpaper") },
              onClick = {
                showOverflowMenu = false
                showWallpaperDialog = true
              },
            )
            DropdownMenuItem(
              text = { Text("Delete Group", color = PdDangerRed) },
              onClick = {
                showOverflowMenu = false
                showDeleteDialog = true
              },
            )
          }
        }
      },
    )

    // Mode Disclosure Banner
    Surface(
      color = theme.surface,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.Group,
          contentDescription = null,
          tint = theme.primary,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (mode == GroupDeliveryMode.GROUP_SMS) {
              "Group SMS (Individual): Sent separately via $activeSimLabel. Replies return to 1-on-1 chats."
            } else {
              "Group MMS: Handled via carrier MMS composer preserving all ${members.size} members."
            },
          fontSize = 11.5.sp,
          color = theme.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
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
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Surface(
            color = theme.surface.copy(alpha = 0.9f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              GroupAvatar(groupName = groupName, avatarPath = group?.avatarPath, size = 56.dp)
              Spacer(modifier = Modifier.height(10.dp))
              Text(groupName, fontWeight = FontWeight.Bold, color = theme.textPrimary)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  "${members.size} members ready. Mode: ${mode.label}.\n" +
                    "Send your first group message below.",
                color = theme.textSecondary,
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(messages, key = { it.messageId }) { msg ->
            val recips = recipientsByMessageId[msg.messageId].orEmpty()
            val status = MessageStatus.fromStorage(msg.overallStatus)
            val deliveredCount = recips.count { it.status == MessageStatus.DELIVERED.name }
            val failedCount = recips.count { it.status == MessageStatus.FAILED.name }
            val queuedCount =
              recips.count {
                it.status == MessageStatus.QUEUED.name || it.status == MessageStatus.SENDING.name
              }
            val msgReactions = groupReactions["group_msg:${msg.messageId}"].orEmpty()
            val isReactionTarget = selectedMessageForActions?.messageId == msg.messageId
            val highlightScale by
              animateFloatAsState(
                targetValue = if (isReactionTarget) 1.025f else 1f,
                label = "groupBubbleReactionScale",
              )
            val standaloneEmojis =
              remember(msg.body, msg.note) {
                if (!msg.note.isNullOrBlank()) null
                else EmojiMessageDetector.parseStandaloneEmojis(msg.body)
              }
            val is24Hour = rememberIs24HourFormat()
            val footerSummary =
              "${PdDateFormatter.formatBubbleTime(msg.timestamp, is24Hour)} • ${
                when {
                  recips.isEmpty() -> GroupDeliveryMode.fromStorage(msg.deliveryMode).label
                  failedCount > 0 -> "$deliveredCount/${recips.size} del • $failedCount failed"
                  queuedCount > 0 -> "Sending (${recips.size - queuedCount}/${recips.size})"
                  else -> "$deliveredCount/${recips.size} delivered"
                }
              }"

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start,
            ) {
              val bubbleBrush =
                Brush.linearGradient(listOf(theme.outgoingBubbleStart, theme.outgoingBubbleEnd))
              Column(
                horizontalAlignment = if (msg.isOutgoing) Alignment.End else Alignment.Start,
              ) {
                Box {
                  if (standaloneEmojis != null) {
                    AnimatedEmojiBubble(
                      emojis = standaloneEmojis,
                      isOutgoing = msg.isOutgoing,
                      senderName = if (!msg.isOutgoing) msg.senderName else null,
                      testTagPrefix = "group_msg",
                      messageTagId = msg.messageId,
                      isReactionHighlighted = isReactionTarget,
                      onClick = { selectedMessageForBreakdown = msg },
                      onLongClick = {
                        MessageTonePlayer.triggerReactionHaptic(context) {
                          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        selectedMessageForActions = msg
                      },
                      modifier = Modifier.scale(highlightScale),
                      footerContent = {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                          Text(
                            text = footerSummary,
                            color = theme.textSecondary,
                            fontSize = 10.5.sp,
                          )
                          GroupStatusIcon(
                            status = status,
                            tint = theme.textSecondary,
                          )
                        }
                      },
                    )
                  } else {
                    Column(
                      modifier =
                        Modifier.widthIn(max = 304.dp)
                          .scale(highlightScale)
                          .clip(RoundedCornerShape(18.dp))
                          .then(
                            if (msg.isOutgoing) Modifier.background(bubbleBrush)
                            else Modifier.background(theme.incomingBubble)
                          )
                          .then(
                            if (isReactionTarget) {
                              Modifier.border(2.dp, theme.primary.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                            } else {
                              Modifier
                            }
                          )
                          .combinedClickable(
                            onClick = { selectedMessageForBreakdown = msg },
                            onLongClick = {
                              MessageTonePlayer.triggerReactionHaptic(context) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                              }
                              selectedMessageForActions = msg
                            },
                          )
                          .padding(
                            start = 14.dp,
                            end = 14.dp,
                            top = 10.dp,
                            bottom = if (msgReactions.isNotEmpty()) 13.dp else 10.dp,
                          )
                          .testTag("group_msg_${msg.messageId}")
                    ) {
                      if (!msg.isOutgoing && msg.senderName.isNotBlank()) {
                        Text(
                          text = msg.senderName,
                          color = theme.primary,
                          fontSize = 11.5.sp,
                          fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                      }
                      Text(
                        text = msg.body,
                        color = if (msg.isOutgoing) theme.outgoingText else theme.incomingText,
                        fontSize = preferences.fontSizeSp.sp,
                        fontWeight = activeFontWeight,
                      )
                      if (!msg.note.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                          text = msg.note,
                          color = (if (msg.isOutgoing) theme.outgoingText else theme.incomingText).copy(alpha = 0.8f),
                          fontSize = 11.sp,
                        )
                      }
                      Spacer(modifier = Modifier.height(6.dp))
                      Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                      ) {
                        Text(
                          text = footerSummary,
                          color = (if (msg.isOutgoing) theme.outgoingText else theme.incomingText).copy(alpha = 0.78f),
                          fontSize = 10.5.sp,
                        )
                        GroupStatusIcon(
                          status = status,
                          tint = if (msg.isOutgoing) theme.outgoingText else theme.incomingText,
                        )
                      }
                    }
                  }

                  if (msgReactions.isNotEmpty()) {
                    InlineReactionBadge(
                      reactions = msgReactions,
                      isOutgoing = msg.isOutgoing,
                      messageKey = "group_${msg.messageId}",
                      onClick = { messageForReactionDetails = msg },
                      modifier =
                        Modifier.align(if (msg.isOutgoing) Alignment.BottomEnd else Alignment.BottomStart)
                          .offset(x = if (msg.isOutgoing) (-8).dp else 8.dp, y = 12.dp),
                    )
                  }
                }
                if (msgReactions.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(12.dp))
                }
              }
            }
          }
        }
      }
    }

    // Pending Attachment preview in GROUP_MMS mode
    if (pendingAttachmentUri != null) {
      Surface(color = theme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Default.AttachFile, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "MMS media attached",
            color = theme.textPrimary,
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = { pendingAttachmentUri = null; pendingAttachmentMime = null }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = theme.textSecondary, modifier = Modifier.size(16.dp))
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
        if (activeSims.size > 1 || draftText.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (activeSims.size > 1) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activeSims.forEach { sim ->
                  val isSelected = effectiveSubId == sim.subscriptionId
                  FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSim(sim.subscriptionId) },
                    label = { Text(sim.shortLabel, fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.SimCard, contentDescription = null, modifier = Modifier.size(13.dp)) },
                  )
                }
              }
            } else {
              Spacer(modifier = Modifier.width(1.dp))
            }
            Text(
              text = "${segmentInfo.remainingInSegment}/${segmentInfo.segmentCount} SMS",
              fontSize = 11.sp,
              color = theme.textSecondary,
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
          Row(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(if (theme.isDark) theme.background else Color(0xFFF1F4F9))
                .border(1.dp, theme.cardBorder, RoundedCornerShape(26.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(modifier = Modifier.weight(1f)) {
              if (draftText.isEmpty()) {
                Text(
                  text = "Message $groupName (${members.size})…",
                  color = theme.textSecondary,
                  fontSize = 15.sp,
                )
              }
              BasicTextField(
                value = draftText,
                onValueChange = { draftText = it },
                textStyle = TextStyle(color = theme.textPrimary, fontSize = 15.sp, fontWeight = activeFontWeight),
                cursorBrush = SolidColor(theme.primary),
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("group_composer_input"),
              )
            }
            if (mode == GroupDeliveryMode.GROUP_MMS) {
              IconButton(
                onClick = {
                  mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.size(32.dp),
              ) {
                Icon(Icons.Default.AttachFile, contentDescription = "Attach MMS photo", tint = theme.primary)
              }
            }
          }

          Spacer(modifier = Modifier.width(8.dp))
          Box(
            modifier =
              Modifier.size(48.dp)
                .clip(CircleShape)
                .background(
                  if ((draftText.isNotBlank() || pendingAttachmentUri != null) && !isSubmitting) theme.primary
                  else theme.primary.copy(alpha = 0.45f)
                )
                .clickable(enabled = (draftText.isNotBlank() || pendingAttachmentUri != null) && !isSubmitting) {
                  triggerSendFlow()
                }
                .testTag("group_send_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send group message", tint = Color.White, modifier = Modifier.size(21.dp))
          }
        }
      }
    }
  }

  // Bulk / Group Confirmation Dialog
  if (showConfirmSendDialog) {
    val estimatedTotalSms = members.size * segmentInfo.segmentCount
    AlertDialog(
      onDismissRequest = { showConfirmSendDialog = false },
      title = {
        Text(
          if (mode == GroupDeliveryMode.GROUP_SMS) "Confirm Group SMS"
          else "Confirm Group MMS Handoff"
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Group: $groupName (${members.size} members)", fontWeight = FontWeight.SemiBold)
          Text("Delivery Mode: ${mode.label}")
          Text("SIM: $activeSimLabel")
          if (mode == GroupDeliveryMode.GROUP_SMS) {
            Text(
              "Segments: ${segmentInfo.segmentCount} per recipient ($estimatedTotalSms total SMS over carrier network).",
              color = theme.textSecondary,
              style = MaterialTheme.typography.bodySmall,
            )
            Text(
              "Carrier SMS charges may apply for each member. Replies will arrive in private 1-on-1 chats.",
              color = theme.textSecondary,
              style = MaterialTheme.typography.bodySmall,
            )
          } else {
            Text(
              "Your device's MMS composer will open with all ${members.size} members included (no recipients dropped).",
              color = theme.textSecondary,
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (isSubmitting) return@Button
            isSubmitting = true
            showConfirmSendDialog = false
            MessageTonePlayer.triggerSendHaptic(
              context = context,
              enabled = preferences.outgoingHapticEnabled,
            ) {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            val bodyToSend = draftText.trim()
            if (mode == GroupDeliveryMode.GROUP_SMS) {
              onSendGroupSms(bodyToSend) { accepted ->
                isSubmitting = false
                if (accepted) {
                  val visibleInGroup =
                    lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                      trackedGroupId.isNotBlank() &&
                      ActiveChatTracker.isGroupVisibleToUser(context, trackedGroupId)
                  if (visibleInGroup) {
                    MessageTonePlayer.playSentIfEnabled(
                      context = context,
                      enabled = preferences.sentMessageSoundEnabled,
                      toneId = preferences.sentToneId,
                    )
                  }
                  draftText = ""
                }
              }
            } else {
              val uri = pendingAttachmentUri
              val mime = pendingAttachmentMime
              val numbers = members.map { it.phoneNumber }
              onLaunchGroupMms(bodyToSend, uri, mime, numbers)
              draftText = ""
              pendingAttachmentUri = null
              pendingAttachmentMime = null
              isSubmitting = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          modifier = Modifier.testTag("confirm_group_send_btn"),
        ) {
          Text(
            if (mode == GroupDeliveryMode.GROUP_SMS) "Send to ${members.size}" else "Open MMS Composer",
            color = Color.White,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmSendDialog = false }) { Text("Cancel") }
      },
    )
  }

  // Carrier MMS limit exceeded prompt
  showMmsBlockedDialog?.let { reason ->
    AlertDialog(
      onDismissRequest = { showMmsBlockedDialog = null },
      title = { Text("Carrier Group MMS Limit") },
      text = { Text(reason) },
      confirmButton = {
        Button(
          onClick = {
            showMmsBlockedDialog = null
            onSwitchDeliveryMode(GroupDeliveryMode.GROUP_SMS)
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Switch to Group SMS", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showMmsBlockedDialog = null }) { Text("Cancel") }
      },
    )
  }

  // Per-Recipient Delivery Breakdown Dialog
  selectedMessageForBreakdown?.let { msg ->
    val liveMsg = messages.firstOrNull { it.messageId == msg.messageId } ?: msg
    val recips = recipientsByMessageId[liveMsg.messageId].orEmpty()
    val hasFailed = recips.any { it.status == MessageStatus.FAILED.name }
    val hasQueued = recips.any { it.status == MessageStatus.QUEUED.name || it.status == MessageStatus.SENDING.name }

    AlertDialog(
      onDismissRequest = { selectedMessageForBreakdown = null },
      title = { Text("Group Delivery Breakdown") },
      text = {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
          Text(
            text = "${recips.size} recipient(s) • Overall: ${MessageStatus.fromStorage(liveMsg.overallStatus).userFriendlyLabel()}",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
          )
          Spacer(modifier = Modifier.height(8.dp))
          if (recips.isEmpty()) {
            Text(
              text = liveMsg.note ?: "Dispatched via Group MMS composer.",
              color = theme.textPrimary,
              style = MaterialTheme.typography.bodySmall,
            )
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              items(recips, key = { it.normalizedPhoneKey }) { r ->
                val rStatus = MessageStatus.fromStorage(r.status)
                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(10.dp))
                      .background(theme.background)
                      .padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(r.recipientName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = theme.textPrimary)
                    Text(r.recipientNumber, fontSize = 11.5.sp, color = theme.textSecondary)
                    if (!r.errorDetail.isNullOrBlank()) {
                      Text(r.errorDetail, fontSize = 11.sp, color = if (rStatus == MessageStatus.FAILED) PdDangerRed else theme.textSecondary)
                    }
                  }
                  GroupStatusIcon(status = rStatus, tint = theme.textSecondary)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(rStatus.userFriendlyLabel(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (hasQueued) {
            TextButton(
              onClick = { onCancelQueued(liveMsg.messageId) },
              modifier = Modifier.testTag("group_cancel_queue_btn"),
            ) {
              Text("Cancel Queued", color = PdDangerRed)
            }
          }
          if (hasFailed) {
            Button(
              onClick = { onRetryFailed(liveMsg.messageId) },
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.testTag("group_retry_failed_btn"),
            ) {
              Text("Retry Failed", color = Color.White)
            }
          }
          TextButton(onClick = { selectedMessageForBreakdown = null }) { Text("Close") }
        }
      },
    )
  }

  if (showWallpaperDialog) {
    ConversationWallpaperDialog(
      contactDisplayName = groupName,
      resolvedWallpaper = resolvedWallpaper,
      onDismiss = { showWallpaperDialog = false },
      onSelectBuiltIn = onSetGroupBuiltInWallpaper,
      onSaveCroppedImage = onSaveGroupCroppedWallpaper,
      onUpdateDimAndFit = onUpdateGroupWallpaperDimAndFit,
      onResetToGlobal = onResetGroupWallpaper,
    )
  }

  // Group Message Long-Press Reaction Bar & Actions
  selectedMessageForActions?.let { msg ->
    val liveMsg = messages.firstOrNull { it.messageId == msg.messageId } ?: msg
    val msgReactions = groupReactions["group_msg:${liveMsg.messageId}"].orEmpty()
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
          currentReactions = msgReactions,
          onSelectEmoji = { emoji ->
            onReactToGroupMessage(liveMsg, emoji)
            selectedMessageForActions = null
          },
          onMoreClick = {
            selectedMessageForActions = null
            messageForEmojiPicker = liveMsg
          },
        )

        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(22.dp),
          shadowElevation = 8.dp,
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp)),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Group Message Actions",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = theme.textPrimary,
            )
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    selectedMessageForActions = null
                    selectedMessageForBreakdown = liveMsg
                  }
                  .padding(horizontal = 10.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Default.Info, contentDescription = null, tint = theme.textPrimary, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(12.dp))
              Text("Delivery Breakdown", color = theme.textPrimary, fontWeight = FontWeight.Medium)
            }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("Group SMS", liveMsg.body))
                    selectedMessageForActions = null
                    onShowNotice("Copied message text.")
                  }
                  .padding(horizontal = 10.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = null, tint = theme.textPrimary, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(12.dp))
              Text("Copy Text", color = theme.textPrimary, fontWeight = FontWeight.Medium)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(onClick = { selectedMessageForActions = null }) { Text("Close") }
            }
          }
        }
      }
    }
  }

  messageForEmojiPicker?.let { msg ->
    val liveMsg = messages.firstOrNull { it.messageId == msg.messageId } ?: msg
    val msgReactions = groupReactions["group_msg:${liveMsg.messageId}"].orEmpty()
    ExtendedReactionEmojiPickerDialog(
      recentReactionEmojisCsv = preferences.recentReactionEmojis,
      currentReactions = msgReactions,
      onSelectEmoji = { emoji ->
        onReactToGroupMessage(liveMsg, emoji)
        messageForEmojiPicker = null
      },
      onDismiss = { messageForEmojiPicker = null },
    )
  }

  messageForReactionDetails?.let { msg ->
    val liveMsg = messages.firstOrNull { it.messageId == msg.messageId } ?: msg
    val msgReactions = groupReactions["group_msg:${liveMsg.messageId}"].orEmpty()
    if (msgReactions.isEmpty()) {
      messageForReactionDetails = null
    } else {
      ReactionDetailsDialog(
        reactions = msgReactions,
        onRemoveReaction = { emoji ->
          MessageTonePlayer.triggerReactionHaptic(context) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          }
          onReactToGroupMessage(liveMsg, emoji)
          messageForReactionDetails = null
        },
        onDismiss = { messageForReactionDetails = null },
      )
    }
  }

  if (showDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteDialog = false },
      title = { Text("Delete Group?") },
      text = { Text("Delete \"$groupName\" and its local group history? Your private 1-on-1 SMS history stays intact.") },
      confirmButton = {
        Button(
          onClick = {
            showDeleteDialog = false
            onDeleteGroup()
            onBack()
          },
          colors = ButtonDefaults.buttonColors(containerColor = PdDangerRed),
        ) {
          Text("Delete", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun GroupInfoScreen(
  group: GroupConversationEntity?,
  members: List<GroupMemberEntity>,
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  selectedSubId: Int,
  onInspectMmsCapability: (Int) -> CarrierMmsCapability,
  onBack: () -> Unit,
  onRenameGroup: (String) -> Unit,
  onUpdateAvatar: (Uri) -> Unit,
  onClearAvatar: () -> Unit,
  onSwitchDeliveryMode: (GroupDeliveryMode) -> Unit,
  onAddMembers: (List<Categorizer.RecipientCandidate>) -> Unit,
  onRemoveMember: (normalizedPhoneKey: String) -> Unit,
  onDeleteGroup: () -> Unit,
) {
  val theme = LocalPdTheme.current
  var memberSearch by remember { mutableStateOf("") }
  var showRenameDialog by remember { mutableStateOf(false) }
  var showAddMemberDialog by remember { mutableStateOf(false) }
  var showDeleteDialog by remember { mutableStateOf(false) }

  BackHandler {
    when {
      showAddMemberDialog -> showAddMemberDialog = false
      showRenameDialog -> showRenameDialog = false
      showDeleteDialog -> showDeleteDialog = false
      else -> onBack()
    }
  }

  val photoPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onUpdateAvatar(uri)
    }

  val contactsByKey =
    remember(contacts) { contacts.associateBy { Categorizer.matchKey(it.phoneNumber) } }
  val existingKeys = remember(members) { members.map { it.normalizedPhoneKey }.toSet() }
  val groupName = group?.name ?: "Group"
  val mode = GroupDeliveryMode.fromStorage(group?.deliveryMode)
  val mmsCap = remember(selectedSubId, members.size) { onInspectMmsCapability(selectedSubId) }

  val filteredMembers =
    remember(members, memberSearch, contactsByKey) {
      if (memberSearch.isBlank()) members
      else {
        val q = memberSearch.trim().lowercase()
        members.filter { m ->
          val liveName = contactsByKey[m.normalizedPhoneKey]?.name ?: m.displayNameSnapshot
          liveName.lowercase().contains(q) || m.phoneNumber.lowercase().contains(q)
        }
      }
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Group Info",
      subtitle = "${members.size} / ${Categorizer.MAX_BULK_RECIPIENTS} members",
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Group Identity Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            GroupAvatar(groupName = groupName, avatarPath = group?.avatarPath, size = 76.dp)
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = groupName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = theme.textPrimary,
              )
              IconButton(
                onClick = { showRenameDialog = true },
                modifier = Modifier.testTag("group_info_rename_btn"),
              ) {
                Icon(Icons.Default.Edit, contentDescription = "Rename group", tint = theme.primary)
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = {
                  photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
              ) {
                Text("Change Photo", fontSize = 12.sp)
              }
              if (!group?.avatarPath.isNullOrBlank()) {
                TextButton(onClick = onClearAvatar) {
                  Text("Remove Photo", fontSize = 12.sp)
                }
              }
            }
          }
        }
      }

      // Delivery Mode Card
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Delivery Mode", fontWeight = FontWeight.Bold, color = theme.textPrimary)
            GroupModeRadioRow(
              selected = mode == GroupDeliveryMode.GROUP_SMS,
              title = "Group SMS (Individual Delivery)",
              description = "Up to 100 members via SIM card without MMS conversion.",
              tag = "info_mode_sms",
              onClick = { onSwitchDeliveryMode(GroupDeliveryMode.GROUP_SMS) },
            )
            GroupModeRadioRow(
              selected = mode == GroupDeliveryMode.GROUP_MMS,
              title = "Group MMS (Shared Carrier Thread)",
              description =
                if (mmsCap.recipientLimit > 0) "Carrier limit: ${mmsCap.recipientLimit} recipients."
                else "Uses carrier MMS composer.",
              tag = "info_mode_mms",
              onClick = { onSwitchDeliveryMode(GroupDeliveryMode.GROUP_MMS) },
            )
          }
        }
      }

      // Members Header + Search + Add button
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Members (${members.size} / ${Categorizer.MAX_BULK_RECIPIENTS})",
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )
            Button(
              onClick = { showAddMemberDialog = true },
              enabled = members.size < Categorizer.MAX_BULK_RECIPIENTS,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.testTag("group_info_add_members_btn"),
            ) {
              Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Add", color = Color.White, fontSize = 13.sp)
            }
          }
          OutlinedTextField(
            value = memberSearch,
            onValueChange = { memberSearch = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary) },
            placeholder = { Text("Search group members…") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("group_info_member_search"),
          )
        }
      }

      items(filteredMembers, key = { it.normalizedPhoneKey }) { member ->
        val matchedContact = contactsByKey[member.normalizedPhoneKey]
        val resolvedName = matchedContact?.name ?: member.displayNameSnapshot.ifBlank { member.phoneNumber }
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(theme.surface)
              .border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ContactAvatar(
            displayName = resolvedName,
            photoUri = matchedContact?.photoUri,
            size = 42.dp,
            address = member.phoneNumber,
            isSavedContact = matchedContact != null,
            contactId = matchedContact?.contactId ?: member.contactId,
            contactLookupKey = matchedContact?.lookupKey ?: member.contactLookupKey,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(resolvedName, color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
            Text(member.phoneNumber, color = theme.textSecondary, fontSize = 12.5.sp)
          }
          if (members.size > 1) {
            IconButton(
              onClick = { onRemoveMember(member.normalizedPhoneKey) },
              modifier = Modifier.testTag("remove_member_${member.normalizedPhoneKey}"),
            ) {
              Icon(Icons.Default.Close, contentDescription = "Remove member", tint = PdDangerRed)
            }
          }
        }
      }

      item {
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
          onClick = { showDeleteDialog = true },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("group_info_delete_btn"),
        ) {
          Icon(Icons.Default.Delete, contentDescription = null, tint = PdDangerRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Delete Group", color = PdDangerRed, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }

  if (showRenameDialog) {
    var draftName by remember(groupName) { mutableStateOf(groupName) }
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text("Rename Group") },
      text = {
        OutlinedTextField(
          value = draftName,
          onValueChange = { draftName = it.take(64) },
          label = { Text("Group Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_group_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (draftName.isNotBlank()) {
              onRenameGroup(draftName.trim())
              showRenameDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Save", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showAddMemberDialog) {
    var manual by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Map<String, Categorizer.RecipientCandidate>>(emptyMap()) }
    val availableContacts =
      remember(contacts, existingKeys, search) {
        contacts.filter { c ->
          val k = Categorizer.matchKey(c.phoneNumber)
          k.isNotBlank() && !existingKeys.contains(k) &&
            (search.isBlank() || c.name.lowercase().contains(search.trim().lowercase()) || c.phoneNumber.contains(search.trim()))
        }
      }

    AlertDialog(
      onDismissRequest = { showAddMemberDialog = false },
      title = { Text("Add Members") },
      text = {
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = manual,
              onValueChange = { manual = it },
              placeholder = { Text("Phone number") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            Button(
              onClick = {
                val t = manual.trim()
                if (Categorizer.isValidRecipient(t)) {
                  val k = Categorizer.matchKey(t)
                  picked = picked + (k to Categorizer.RecipientCandidate(Categorizer.normalizePhone(t), t))
                  manual = ""
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            ) {
              Text("Add", color = Color.White)
            }
          }
          OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search contacts…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(availableContacts, key = { "${it.id}_${it.normalizedNumber}" }) { c ->
              val k = Categorizer.matchKey(c.phoneNumber)
              val isPicked = picked.containsKey(k)
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      picked =
                        if (isPicked) picked - k
                        else picked + (k to Categorizer.RecipientCandidate(c.phoneNumber, c.name, c.contactId, c.lookupKey))
                    }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(checked = isPicked, onCheckedChange = null)
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                  Text(c.name, fontWeight = FontWeight.Medium, fontSize = 13.5.sp)
                  Text(c.phoneNumber, fontSize = 12.sp, color = theme.textSecondary)
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (picked.isNotEmpty()) onAddMembers(picked.values.toList())
            showAddMemberDialog = false
          },
          enabled = picked.isNotEmpty(),
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Add (${picked.size})", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddMemberDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showDeleteDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteDialog = false },
      title = { Text("Delete Group?") },
      text = { Text("Delete \"$groupName\" and its group message log?") },
      confirmButton = {
        Button(
          onClick = {
            showDeleteDialog = false
            onDeleteGroup()
            onBack()
          },
          colors = ButtonDefaults.buttonColors(containerColor = PdDangerRed),
        ) {
          Text("Delete", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
internal fun GroupStatusIcon(
  status: MessageStatus,
  tint: Color,
) {
  when (status) {
    MessageStatus.DELIVERED ->
      Icon(Icons.Default.DoneAll, contentDescription = "Delivered", tint = Color(0xFF60A5FA), modifier = Modifier.size(14.dp))
    MessageStatus.SENT,
    MessageStatus.UNCONFIRMED ->
      Icon(Icons.Default.Check, contentDescription = "Sent", tint = tint.copy(alpha = 0.72f), modifier = Modifier.size(13.dp))
    MessageStatus.FAILED ->
      Icon(Icons.Default.ErrorOutline, contentDescription = "Failed", tint = Color(0xFFFFB4AB), modifier = Modifier.size(14.dp))
    else ->
      Icon(Icons.Default.Schedule, contentDescription = status.userFriendlyLabel(), tint = tint.copy(alpha = 0.75f), modifier = Modifier.size(12.dp))
  }
}
