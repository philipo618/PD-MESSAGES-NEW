package com.example.ui.screens

import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.phone.PhoneRepository
import com.example.domain.CallLogEntry
import com.example.domain.ContactInfo
import com.example.domain.ContactWriteResult
import com.example.domain.GroupedContact
import com.example.domain.PhoneSectionTab
import com.example.domain.SimCardInfo
import com.example.telecom.CallActivity
import com.example.telecom.CallController
import com.example.telecom.CallDialerHelper
import com.example.telephony.SimEnvironmentState
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdTheme

data class ContactEditorRequest(
  val isEdit: Boolean,
  val contactId: Long = -1L,
  val lookupKey: String = "",
  val initialName: String = "",
  val originalPhoneNumber: String = "",
  val initialPhoneNumber: String = "",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneScreen(
  dialNumber: String,
  onDialNumberChange: (String) -> Unit,
  requestedSection: PhoneSectionTab?,
  onConsumeRequestedSection: () -> Unit,
  contacts: List<ContactInfo>,
  groupedContacts: List<GroupedContact>,
  callLogEntries: List<CallLogEntry>,
  isLoadingCallLog: Boolean,
  callLogError: String?,
  hasContactsPermission: Boolean,
  hasWriteContactsPermission: Boolean,
  hasReadCallLogPermission: Boolean,
  hasWriteCallLogPermission: Boolean,
  isDefaultDialer: Boolean,
  activeSims: List<SimCardInfo>,
  simEnvironmentState: SimEnvironmentState,
  selectedSubId: Int,
  customAvatarsByIdentity: Map<String, com.example.domain.CustomAvatarRecord>,
  customAvatarsByPhone: Map<String, com.example.domain.CustomAvatarRecord>,
  onSelectSim: (Int) -> Unit,
  onCallNumber: (number: String, preferredSubId: Int) -> Unit,
  onSendSms: (number: String) -> Unit,
  onRequestContactsPermission: () -> Unit,
  onRequestWriteContactsPermission: () -> Unit,
  onRequestReadCallLogPermission: () -> Unit,
  onRequestWriteCallLogPermission: () -> Unit,
  onRequestDefaultDialer: () -> Unit,
  onRefreshCallLog: () -> Unit,
  onDeleteCallLogEntry: (Long) -> Unit,
  onClearCallLog: () -> Unit,
  onCheckDuplicateContact: (String) -> ContactInfo?,
  onSaveNewContact: (
    name: String,
    phoneNumber: String,
    phoneType: Int,
    allowDuplicate: Boolean,
    onResult: (ContactWriteResult) -> Unit,
  ) -> Unit,
  onUpdateExistingContact: (
    contactId: Long,
    newName: String,
    originalPhoneNumber: String,
    newPhoneNumber: String,
    phoneType: Int,
    onResult: (ContactWriteResult) -> Unit,
  ) -> Unit,
  onBlockNumber: (number: String, label: String) -> Unit,
  onOpenCallSettings: () -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val context = LocalContext.current
  val theme = LocalPdTheme.current
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current
  val callState by CallController.uiState.collectAsStateWithLifecycle()

  var activeSection by rememberSaveable { mutableStateOf(PhoneSectionTab.KEYPAD) }
  var dismissDefaultDialerBanner by rememberSaveable { mutableStateOf(false) }
  var selectedCallEntry by remember { mutableStateOf<CallLogEntry?>(null) }
  var selectedGroupedContact by remember { mutableStateOf<GroupedContact?>(null) }
  var editorRequest by remember { mutableStateOf<ContactEditorRequest?>(null) }
  var pendingSimChooserNumber by remember { mutableStateOf<String?>(null) }
  var showDialpadSimPicker by remember { mutableStateOf(false) }
  var confirmClearHistory by remember { mutableStateOf(false) }

  LaunchedEffect(requestedSection) {
    if (requestedSection != null) {
      activeSection = requestedSection
      onConsumeRequestedSection()
    }
  }

  val isEmergencyNumber =
    remember(dialNumber) {
      CallDialerHelper.isEmergencyNumber(context, dialNumber)
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    // Branded gradient header + segmented Phone sub-tabs
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(Brush.horizontalGradient(listOf(theme.headerStart, theme.headerEnd)))
          .windowInsetsPadding(WindowInsets.statusBars)
          .padding(bottom = 10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Phone",
            color = theme.onHeader,
            fontFamily = FontFamily.SansSerif,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          val statusSubtitle =
            when {
              !simEnvironmentState.hasTelephonyHardware -> "No cellular calling hardware detected"
              simEnvironmentState.isAirplaneModeOn -> "Airplane Mode active • Emergency calls only"
              activeSims.size > 1 -> "${activeSims.size} SIMs ready • ${if (isDefaultDialer) "Default Phone App" else "SIM Dialer"}"
              activeSims.size == 1 -> "${activeSims.first().displayName} • ${if (isDefaultDialer) "Default Phone App" else "SIM Ready"}"
              else -> if (isDefaultDialer) "Default Phone App" else "Native SIM Dialer"
            }
          Text(
            text = statusSubtitle,
            color = theme.onHeader.copy(alpha = 0.80f),
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(
          onClick = {
            editorRequest =
              ContactEditorRequest(
                isEdit = false,
                initialPhoneNumber = dialNumber,
              )
          },
          modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_header_add_contact_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.PersonAdd,
            contentDescription = "Create new contact",
            tint = theme.onHeader,
          )
        }
        IconButton(
          onClick = onOpenCallSettings,
          modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_header_call_settings_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Settings,
            contentDescription = "Call Interface Settings",
            tint = theme.onHeader,
          )
        }
      }

      // Segmented pill switcher: Keypad | Recents | Contacts
      Surface(
        shape = RoundedCornerShape(50),
        color = theme.onHeader.copy(alpha = if (theme.isDark) 0.10f else 0.18f),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .border(1.dp, theme.onHeader.copy(alpha = 0.15f), RoundedCornerShape(50)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          PhoneSectionTab.entries.forEach { tab ->
            val selected = activeSection == tab
            val bg =
              when {
                selected && theme.isDark -> theme.primary
                selected -> theme.onHeader
                else -> Color.Transparent
              }
            Box(
              modifier =
                Modifier.weight(1f)
                  .defaultMinSize(minHeight = 40.dp)
                  .clip(RoundedCornerShape(50))
                  .background(bg)
                  .clickable { activeSection = tab }
                  .testTag("phone_subtab_${tab.id}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = tab.label,
                color =
                  when {
                    selected && theme.isDark -> Color.White
                    selected -> theme.primary
                    else -> theme.onHeader.copy(alpha = 0.88f)
                  },
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
              )
            }
          }
        }
      }
    }

    // Active Call return banner (connects cleanly to existing PdInCallService / CallActivity)
    AnimatedVisibility(visible = callState.primaryCall?.state?.isTerminal == false) {
      val liveCall = callState.primaryCall
      if (liveCall != null) {
        Card(
          colors = CardDefaults.cardColors(containerColor = Color(0xFF059669)),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 6.dp)
              .clickable {
                runCatching {
                  context.startActivity(
                    Intent(context, CallActivity::class.java).apply {
                      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                  )
                }
              }
              .testTag("phone_active_call_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.PhoneInTalk, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${liveCall.contactDisplayName} • ${liveCall.state.statusChipText}",
                color = Color.White,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Tap to return to in-call controls",
                color = Color.White.copy(alpha = 0.88f),
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.5.sp,
              )
            }
          }
        }
      }
    }

    // Airplane mode warning strip (non-blocking for emergency calls)
    AnimatedVisibility(visible = simEnvironmentState.isAirplaneModeOn) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.AirplanemodeActive,
          contentDescription = null,
          tint = Color(0xFFD97706),
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Airplane Mode is on. Regular carrier calls are paused; emergency calls remain enabled.",
          color = theme.textPrimary,
          fontFamily = FontFamily.SansSerif,
          fontSize = 12.sp,
        )
      }
    }

    // Default Phone App benefits banner (only when not Default Dialer and not dismissed)
    AnimatedVisibility(visible = !isDefaultDialer && !dismissDefaultDialerBanner && activeSection == PhoneSectionTab.KEYPAD) {
      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp))
            .testTag("phone_default_dialer_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Enable PD MESSAGES Call Screen",
              color = theme.textPrimary,
              fontFamily = FontFamily.SansSerif,
              fontWeight = FontWeight.SemiBold,
              fontSize = 13.sp,
            )
            Text(
              text = "Set as Default Phone App for full in-call controls without affecting Default SMS.",
              color = theme.textSecondary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 11.sp,
              maxLines = 2,
            )
          }
          OutlinedButton(
            onClick = onRequestDefaultDialer,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("phone_set_default_dialer_btn"),
          ) {
            Text("Set Default", fontSize = 12.sp, fontFamily = FontFamily.SansSerif, color = theme.primary)
          }
          IconButton(
            onClick = { dismissDefaultDialerBanner = true },
            modifier = Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 40.dp),
          ) {
            Icon(Icons.Default.Close, contentDescription = "Dismiss default dialer card", tint = theme.textSecondary, modifier = Modifier.size(16.dp))
          }
        }
      }
    }

    // Sub-tab Body
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (activeSection) {
        PhoneSectionTab.KEYPAD ->
          PhoneDialpadPanel(
            dialNumber = dialNumber,
            onDialNumberChange = onDialNumberChange,
            contacts = contacts,
            activeSims = activeSims,
            selectedSubId = selectedSubId,
            isEmergencyNumber = isEmergencyNumber,
            onCallNumber = onCallNumber,
            onSendSms = onSendSms,
            onSaveNewNumber = { num ->
              editorRequest = ContactEditorRequest(isEdit = false, initialPhoneNumber = num)
            },
            onOpenSimChooser = { showDialpadSimPicker = true },
            onShowNotice = onShowNotice,
          )

        PhoneSectionTab.RECENTS ->
          PhoneRecentsTab(
            callLogEntries = callLogEntries,
            isLoading = isLoadingCallLog,
            callLogError = callLogError,
            hasReadCallLogPermission = hasReadCallLogPermission,
            customAvatarsByIdentity = customAvatarsByIdentity,
            customAvatarsByPhone = customAvatarsByPhone,
            onRequestCallLogPermission = onRequestReadCallLogPermission,
            onRefreshCallLog = onRefreshCallLog,
            onCallNumber = { num -> onCallNumber(num, selectedSubId) },
            onSelectEntry = { selectedCallEntry = it },
            onRequestClearHistory = {
              if (!hasWriteCallLogPermission) {
                onRequestWriteCallLogPermission()
              } else {
                confirmClearHistory = true
              }
            },
            onOpenDialpad = { activeSection = PhoneSectionTab.KEYPAD },
          )

        PhoneSectionTab.CONTACTS ->
          PhoneContactsTab(
            groupedContacts = groupedContacts,
            hasContactsPermission = hasContactsPermission,
            customAvatarsByIdentity = customAvatarsByIdentity,
            customAvatarsByPhone = customAvatarsByPhone,
            onRequestContactsPermission = onRequestContactsPermission,
            onNewContact = {
              editorRequest = ContactEditorRequest(isEdit = false, initialPhoneNumber = dialNumber)
            },
            onSelectContact = { selectedGroupedContact = it },
            onQuickCall = { num -> onCallNumber(num, selectedSubId) },
            onQuickSms = onSendSms,
          )
      }
    }
  }

  // Recent Call Detail Sheet
  selectedCallEntry?.let { entry ->
    val is24Hour = rememberIs24HourFormat()
    ModalBottomSheet(
      onDismissRequest = { selectedCallEntry = null },
      containerColor = theme.surface,
      contentColor = theme.textPrimary,
      modifier = Modifier.testTag("phone_call_detail_sheet"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ContactAvatar(
            displayName = entry.resolvedName,
            photoUri = entry.photoUri,
            size = 48.dp,
            address = entry.number.ifBlank { entry.resolvedName },
            isSavedContact = entry.isSavedContact,
            contactId = entry.contactId,
            contactLookupKey = entry.lookupKey,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = entry.resolvedName,
              color = theme.textPrimary,
              fontFamily = FontFamily.SansSerif,
              fontWeight = FontWeight.Bold,
              fontSize = 17.sp,
            )
            Text(
              text = entry.formattedNumber,
              color = theme.textSecondary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 13.sp,
            )
            val meta =
              buildList {
                add(entry.direction.label)
                add(PdDateFormatter.formatConversationTime(entry.timestampMillis, is24Hour))
                if (entry.durationSeconds > 0) add(formatCallDuration(entry.durationSeconds))
                if (!entry.simLabel.isNullOrBlank()) add(entry.simLabel)
              }.joinToString(" • ")
            Text(
              text = meta,
              color = theme.textSecondary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 12.sp,
            )
          }
        }
        HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
        if (entry.isCallable) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                selectedCallEntry = null
                onCallNumber(entry.number, selectedSubId)
              },
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
              modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
            ) {
              Icon(Icons.Default.Call, contentDescription = null, tint = Color.White)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Call", color = Color.White, fontFamily = FontFamily.SansSerif)
            }
            OutlinedButton(
              onClick = {
                selectedCallEntry = null
                onSendSms(entry.number)
              },
              modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
            ) {
              Icon(Icons.Default.Sms, contentDescription = null, tint = theme.primary)
              Spacer(modifier = Modifier.width(6.dp))
              Text("SMS", color = theme.primary, fontFamily = FontFamily.SansSerif)
            }
          }
          if (activeSims.size > 1) {
            TextButton(
              onClick = {
                selectedCallEntry = null
                pendingSimChooserNumber = entry.number
              },
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
              Icon(Icons.Default.SimCard, contentDescription = null, tint = theme.primary)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Call with Specific SIM…", color = theme.primary, fontFamily = FontFamily.SansSerif)
            }
          }
          TextButton(
            onClick = {
              clipboard.setText(AnnotatedString(entry.number))
              onShowNotice("Copied ${entry.number}.")
              selectedCallEntry = null
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
          ) {
            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = theme.textPrimary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Copy Number", color = theme.textPrimary, fontFamily = FontFamily.SansSerif)
          }
          if (!entry.isSavedContact) {
            TextButton(
              onClick = {
                selectedCallEntry = null
                editorRequest =
                  ContactEditorRequest(
                    isEdit = false,
                    initialPhoneNumber = entry.number,
                  )
              },
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
              Icon(Icons.Default.PersonAdd, contentDescription = null, tint = theme.primary)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Save to Contacts", color = theme.primary, fontFamily = FontFamily.SansSerif)
            }
          } else if (entry.contactId > 0L) {
            TextButton(
              onClick = {
                selectedCallEntry = null
                val intent = PhoneRepository.buildSystemViewContactIntent(entry.contactId, entry.lookupKey)
                if (intent != null) {
                  runCatching { context.startActivity(intent) }
                    .onFailure { onShowNotice("No system Contacts viewer available.") }
                }
              },
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
              Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = theme.primary)
              Spacer(modifier = Modifier.width(8.dp))
              Text("View Contact", color = theme.primary, fontFamily = FontFamily.SansSerif)
            }
          }
          TextButton(
            onClick = {
              selectedCallEntry = null
              onBlockNumber(entry.number, entry.resolvedName)
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
          ) {
            Icon(Icons.Default.Block, contentDescription = null, tint = Color(0xFFDC2626))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Block Number", color = Color(0xFFDC2626), fontFamily = FontFamily.SansSerif)
          }
        }
        TextButton(
          onClick = {
            selectedCallEntry = null
            if (!hasWriteCallLogPermission) {
              onRequestWriteCallLogPermission()
            } else {
              onDeleteCallLogEntry(entry.id)
            }
          },
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("phone_delete_call_entry_btn"),
        ) {
          Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Delete Call Entry", color = Color(0xFFDC2626), fontFamily = FontFamily.SansSerif)
        }
        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }

  // Multi-Number Grouped Contact Sheet
  selectedGroupedContact?.let { contact ->
    ModalBottomSheet(
      onDismissRequest = { selectedGroupedContact = null },
      containerColor = theme.surface,
      contentColor = theme.textPrimary,
      modifier = Modifier.testTag("phone_contact_detail_sheet"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ContactAvatar(
            displayName = contact.name,
            photoUri = contact.photoUri,
            size = 48.dp,
            address = contact.primaryNumber.phoneNumber,
            isSavedContact = true,
            contactId = contact.contactId,
            contactLookupKey = contact.lookupKey,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = contact.name,
              color = theme.textPrimary,
              fontFamily = FontFamily.SansSerif,
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp,
            )
            Text(
              text = "${contact.numbers.size} saved number(s)",
              color = theme.textSecondary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 12.5.sp,
            )
          }
          IconButton(
            onClick = {
              val first = contact.primaryNumber
              selectedGroupedContact = null
              editorRequest =
                ContactEditorRequest(
                  isEdit = true,
                  contactId = contact.contactId,
                  lookupKey = contact.lookupKey,
                  initialName = contact.name,
                  originalPhoneNumber = first.phoneNumber,
                  initialPhoneNumber = first.phoneNumber,
                )
            },
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_edit_contact_btn"),
          ) {
            Icon(Icons.Default.Edit, contentDescription = "Edit contact", tint = theme.primary)
          }
        }
        HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
        contact.numbers.forEach { numItem ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = numItem.formattedNumber,
                color = theme.textPrimary,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
              )
              if (!numItem.label.isNullOrBlank()) {
                Text(
                  text = numItem.label,
                  color = theme.textSecondary,
                  fontFamily = FontFamily.SansSerif,
                  fontSize = 12.sp,
                )
              }
            }
            IconButton(
              onClick = {
                clipboard.setText(AnnotatedString(numItem.phoneNumber))
                onShowNotice("Copied ${numItem.phoneNumber}.")
              },
              modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = "Copy number", tint = theme.textSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(
              onClick = {
                selectedGroupedContact = null
                onSendSms(numItem.phoneNumber)
              },
              modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
              Icon(Icons.Default.Sms, contentDescription = "Send SMS", tint = theme.primary, modifier = Modifier.size(20.dp))
            }
            IconButton(
              onClick = {
                selectedGroupedContact = null
                onCallNumber(numItem.phoneNumber, selectedSubId)
              },
              modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
              Icon(Icons.Default.Call, contentDescription = "Call number", tint = Color(0xFF10B981), modifier = Modifier.size(21.dp))
            }
          }
        }
        if (contact.contactId > 0L) {
          OutlinedButton(
            onClick = {
              selectedGroupedContact = null
              val intent = PhoneRepository.buildSystemViewContactIntent(contact.contactId, contact.lookupKey)
              if (intent != null) {
                runCatching { context.startActivity(intent) }
                  .onFailure { onShowNotice("No system Contacts viewer available.") }
              }
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = theme.primary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open in System Contacts", color = theme.primary, fontFamily = FontFamily.SansSerif)
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }

  // Create / Edit Contact Dialog with duplicate warning + ContactsContract fallback
  editorRequest?.let { req ->
    ContactEditorDialog(
      request = req,
      hasWriteContactsPermission = hasWriteContactsPermission,
      onDismiss = { editorRequest = null },
      onRequestWriteContactsPermission = onRequestWriteContactsPermission,
      onCheckDuplicate = onCheckDuplicateContact,
      onSaveNew = onSaveNewContact,
      onUpdateExisting = onUpdateExistingContact,
      onOpenSystemEditor = { name, number ->
        editorRequest = null
        val intent =
          if (req.isEdit && req.contactId > 0L) {
            PhoneRepository.buildSystemEditContactIntent(req.contactId, req.lookupKey)
          } else {
            PhoneRepository.buildSystemInsertContactIntent(number, name)
          }
        if (intent != null) {
          runCatching { context.startActivity(intent) }
            .onFailure { onShowNotice("No system Contacts app available to handle this action.") }
        }
      },
      onShowNotice = onShowNotice,
    )
  }

  // Dual SIM Picker Dialog (for keypad or Call Log "Call with Specific SIM")
  if (showDialpadSimPicker || pendingSimChooserNumber != null) {
    val targetNum = pendingSimChooserNumber
    AlertDialog(
      onDismissRequest = {
        showDialpadSimPicker = false
        pendingSimChooserNumber = null
      },
      title = { Text("Select Calling SIM", fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          activeSims.forEach { sim ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    if (sim.subscriptionId == selectedSubId) theme.primary.copy(alpha = 0.12f)
                    else theme.background
                  )
                  .clickable {
                    onSelectSim(sim.subscriptionId)
                    showDialpadSimPicker = false
                    if (!targetNum.isNullOrBlank()) {
                      pendingSimChooserNumber = null
                      onCallNumber(targetNum, sim.subscriptionId)
                    }
                  }
                  .padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Default.SimCard, contentDescription = null, tint = theme.primary)
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = "SIM ${sim.slotIndex + 1} • ${sim.displayName}",
                  fontFamily = FontFamily.SansSerif,
                  fontWeight = FontWeight.SemiBold,
                )
                if (sim.carrierName.isNotBlank()) {
                  Text(
                    text = sim.carrierName,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    color = theme.textSecondary,
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            showDialpadSimPicker = false
            pendingSimChooserNumber = null
          },
        ) {
          Text("Close")
        }
      },
    )
  }

  if (confirmClearHistory) {
    AlertDialog(
      onDismissRequest = { confirmClearHistory = false },
      title = { Text("Clear call history?", fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold) },
      text = {
        Text(
          "This permanently deletes device call history entries stored in Android's Call Log.",
          fontFamily = FontFamily.SansSerif,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            confirmClearHistory = false
            onClearCallLog()
          },
          modifier = Modifier.testTag("phone_confirm_clear_call_log_btn"),
        ) {
          Text("Clear History", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun ContactEditorDialog(
  request: ContactEditorRequest,
  hasWriteContactsPermission: Boolean,
  onDismiss: () -> Unit,
  onRequestWriteContactsPermission: () -> Unit,
  onCheckDuplicate: (String) -> ContactInfo?,
  onSaveNew: (
    name: String,
    phoneNumber: String,
    phoneType: Int,
    allowDuplicate: Boolean,
    onResult: (ContactWriteResult) -> Unit,
  ) -> Unit,
  onUpdateExisting: (
    contactId: Long,
    newName: String,
    originalPhoneNumber: String,
    newPhoneNumber: String,
    phoneType: Int,
    onResult: (ContactWriteResult) -> Unit,
  ) -> Unit,
  onOpenSystemEditor: (name: String, number: String) -> Unit,
  onShowNotice: (String) -> Unit,
) {
  var name by remember(request) { mutableStateOf(request.initialName) }
  var number by remember(request) { mutableStateOf(request.initialPhoneNumber) }
  var phoneType by remember { mutableIntStateOf(ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) }
  var duplicateWarning by remember { mutableStateOf<ContactInfo?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (request.isEdit) "Edit Contact" else "New Contact",
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            errorText = null
          },
          label = { Text("Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("contact_editor_name_input"),
        )
        OutlinedTextField(
          value = number,
          onValueChange = {
            number = it
            duplicateWarning = null
            errorText = null
          },
          label = { Text("Phone Number") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("contact_editor_phone_input"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          val types =
            listOf(
              ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE to "Mobile",
              ContactsContract.CommonDataKinds.Phone.TYPE_HOME to "Home",
              ContactsContract.CommonDataKinds.Phone.TYPE_WORK to "Work",
            )
          types.forEach { (typeVal, label) ->
            FilterChip(
              selected = phoneType == typeVal,
              onClick = { phoneType = typeVal },
              label = { Text(label, fontSize = 12.sp) },
            )
          }
        }
        duplicateWarning?.let { dup ->
          Text(
            text = "Number already saved under ${dup.name} (${dup.phoneNumber}). Tap Save Again to create anyway.",
            color = Color(0xFFD97706),
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
          )
        }
        errorText?.let { err ->
          Text(
            text = err,
            color = Color(0xFFDC2626),
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
          )
        }
        if (!hasWriteContactsPermission) {
          TextButton(
            onClick = { onOpenSystemEditor(name, number) },
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open System Contacts Editor Instead", fontSize = 12.sp)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (!hasWriteContactsPermission) {
            onRequestWriteContactsPermission()
            return@Button
          }
          if (!request.isEdit && duplicateWarning == null) {
            val dup = onCheckDuplicate(number)
            if (dup != null) {
              duplicateWarning = dup
              return@Button
            }
          }
          val handleResult: (ContactWriteResult) -> Unit = { res ->
            when (res) {
              is ContactWriteResult.Saved -> onDismiss()
              is ContactWriteResult.DuplicateFound -> duplicateWarning = res.existingContact
              ContactWriteResult.NeedsWritePermission -> onRequestWriteContactsPermission()
              is ContactWriteResult.Error -> {
                errorText = res.reason
                onShowNotice(res.reason)
              }
            }
          }
          if (request.isEdit) {
            onUpdateExisting(
              request.contactId,
              name,
              request.originalPhoneNumber,
              number,
              phoneType,
              handleResult,
            )
          } else {
            onSaveNew(name, number, phoneType, duplicateWarning != null, handleResult)
          }
        },
        modifier = Modifier.testTag("contact_editor_save_btn"),
      ) {
        Text(
          text =
            when {
              !hasWriteContactsPermission -> "Allow & Save"
              duplicateWarning != null -> "Save Anyway"
              else -> "Save"
            }
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
