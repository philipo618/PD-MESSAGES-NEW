package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.MultipleTextOperationEntity
import com.example.data.local.MultipleTextRecipientEntity
import com.example.data.local.MultipleTextStartResult
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.domain.MessageStatus
import com.example.domain.ReplyProtocol
import com.example.domain.SimCardInfo
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed
import kotlinx.coroutines.flow.Flow

@Composable
fun MultipleTextScreen(
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  selectedSubId: Int,
  preselectedCandidates: List<Categorizer.RecipientCandidate> = emptyList(),
  ownPhoneNumbers: Set<String> = emptySet(),
  operations: List<MultipleTextOperationEntity>,
  observeOperationRecipients: (operationId: String) -> Flow<List<MultipleTextRecipientEntity>>,
  onBack: () -> Unit,
  onSelectSim: (Int) -> Unit,
  onStartSend: (
    candidates: List<Categorizer.RecipientCandidate>,
    body: String,
    onResult: (MultipleTextStartResult) -> Unit,
  ) -> Unit,
  onCancelOperation: (operationId: String) -> Unit,
  onRetryFailed: (operationId: String) -> Unit,
  onDeleteOperation: (operationId: String) -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  var searchQuery by remember { mutableStateOf("") }
  var manualNumber by remember { mutableStateOf("") }
  var messageBody by remember { mutableStateOf("") }
  var showConfirmDialog by remember { mutableStateOf(false) }
  var isSubmitting by remember { mutableStateOf(false) }
  var focusedOperationId by remember { mutableStateOf<String?>(null) }

  BackHandler {
    if (showConfirmDialog) {
      showConfirmDialog = false
    } else {
      onBack()
    }
  }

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

  val activeOperationId = focusedOperationId ?: operations.firstOrNull()?.operationId
  val activeOperation = operations.firstOrNull { it.operationId == activeOperationId }

  val ownKeys =
    remember(ownPhoneNumbers) {
      ownPhoneNumbers.mapNotNull { Categorizer.matchKey(it).takeIf { k -> k.isNotBlank() } }.toSet()
    }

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

  val effectiveSubId =
    if (selectedSubId > 0) selectedSubId
    else activeSims.firstOrNull { it.isDefaultSms }?.subscriptionId ?: -1
  val activeSimLabel =
    activeSims.firstOrNull { it.subscriptionId == effectiveSubId }?.shortLabel ?: "Default SMS SIM"
  val segmentInfo = remember(messageBody) { ReplyProtocol.calculateSegments(messageBody) }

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
      onShowNotice("${candidate.displayName} is already in your broadcast list.")
      return
    }
    if (selectedByKey.size >= Categorizer.MAX_BULK_RECIPIENTS) {
      onShowNotice(
        "Multiple Text limit is ${Categorizer.MAX_BULK_RECIPIENTS} recipients. Cannot add 101st recipient."
      )
      return
    }
    selectedByKey =
      selectedByKey + (key to candidate.copy(phoneNumber = Categorizer.normalizePhone(candidate.phoneNumber)))
  }

  Column(modifier = Modifier.fillMaxSize().background(theme.background).imePadding()) {
    PdGradientHeader(
      title = "Multiple Text (Broadcast)",
      subtitle = "${selectedByKey.size} / ${Categorizer.MAX_BULK_RECIPIENTS} recipients selected",
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Clear Privacy & Behavior Banner
      item {
        Surface(
          color = theme.primary.copy(alpha = 0.08f),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, theme.primary.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
              .testTag("multiple_text_disclosure_banner"),
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Campaign, contentDescription = null, tint = theme.primary, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text =
                "Sends separate private SMS messages to each selected recipient via your SIM card. No group thread is created; replies arrive in individual 1-on-1 chats.",
              color = theme.textPrimary,
              fontSize = 12.5.sp,
            )
          }
        }
      }

      // Live / Recent Broadcast Status Card
      if (activeOperation != null) {
        item {
          MultipleTextProgressCard(
            operation = activeOperation,
            observeRecipients = observeOperationRecipients,
            onCancel = { onCancelOperation(activeOperation.operationId) },
            onRetryFailed = { onRetryFailed(activeOperation.operationId) },
            onDelete = {
              onDeleteOperation(activeOperation.operationId)
              if (focusedOperationId == activeOperation.operationId) {
                focusedOperationId = null
              }
            },
          )
        }
      }

      // Selected Recipient Chips
      if (selectedByKey.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Recipients (${selectedByKey.size} / ${Categorizer.MAX_BULK_RECIPIENTS})",
                fontWeight = FontWeight.Bold,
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
                  modifier = Modifier.border(1.dp, theme.primary.copy(alpha = 0.35f), RoundedCornerShape(50)),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(candidate.displayName, color = theme.primary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      imageVector = Icons.Default.Close,
                      contentDescription = "Remove ${candidate.displayName}",
                      tint = theme.primary,
                      modifier = Modifier.size(16.dp).clickable { selectedByKey = selectedByKey - key },
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Message Composer Card + SIM Selector
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (activeSims.size > 1) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Default.SimCard, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
                activeSims.forEach { sim ->
                  FilterChip(
                    selected = effectiveSubId == sim.subscriptionId,
                    onClick = { onSelectSim(sim.subscriptionId) },
                    label = { Text(sim.shortLabel, fontSize = 11.5.sp) },
                  )
                }
              }
            }
            OutlinedTextField(
              value = messageBody,
              onValueChange = { messageBody = it },
              label = { Text("Broadcast SMS message") },
              placeholder = { Text("Type your SMS to send individually to selected recipients…") },
              minLines = 3,
              maxLines = 6,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("multiple_text_message_input"),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Via $activeSimLabel",
                fontSize = 11.5.sp,
                color = theme.textSecondary,
              )
              Text(
                text = "${segmentInfo.charCount} chars • ${segmentInfo.segmentCount} SMS segment(s)",
                fontSize = 11.5.sp,
                color = if (segmentInfo.segmentCount > 1) theme.primary else theme.textSecondary,
                fontWeight = FontWeight.Medium,
              )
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
            modifier = Modifier.weight(1f).testTag("multiple_text_manual_input"),
          )
          Button(
            onClick = {
              val t = manualNumber.trim()
              if (t.isNotBlank()) {
                addCandidate(Categorizer.RecipientCandidate(phoneNumber = t, displayName = t))
                manualNumber = ""
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(52.dp).testTag("multiple_text_manual_add_btn"),
          ) {
            Icon(Icons.Default.Add, contentDescription = "Add number", tint = Color.White)
          }
        }
      }

      // Search & Select All Visible Contacts
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary) },
            placeholder = { Text("Search contacts…") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("multiple_text_contact_search"),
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
                    onShowNotice("Limit of ${Categorizer.MAX_BULK_RECIPIENTS} recipients reached.")
                  }
                },
                modifier = Modifier.testTag("multiple_text_select_all_btn"),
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
              .testTag("multiple_text_contact_${contact.id}"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(checked = checked, onCheckedChange = null)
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
            Text(contact.name, color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
            Text(contact.phoneNumber, color = theme.textSecondary, fontSize = 12.5.sp)
          }
        }
      }
    }

    // Bottom Send Bar
    Surface(
      color = theme.surface,
      tonalElevation = 4.dp,
      modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
      Button(
        onClick = { if (!isSubmitting) showConfirmDialog = true },
        enabled = selectedByKey.isNotEmpty() && messageBody.isNotBlank() && !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        shape = RoundedCornerShape(14.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .height(50.dp)
            .testTag("multiple_text_send_btn"),
      ) {
        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Send to ${selectedByKey.size} Recipient(s)",
          color = Color.White,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }

  // Confirmation Dialog
  if (showConfirmDialog) {
    val count = selectedByKey.size
    val estSegments = count * segmentInfo.segmentCount
    AlertDialog(
      onDismissRequest = { showConfirmDialog = false },
      title = { Text("Confirm Multiple Text Send") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Recipients: $count individual SMS message(s)", fontWeight = FontWeight.SemiBold)
          Text("SIM: $activeSimLabel")
          Text("Total Carrier SMS Segments: $estSegments (${segmentInfo.segmentCount} per recipient)")
          Text(
            text = "Carrier SMS fees may apply for each recipient. Recipients will reply privately to 1-on-1 chats.",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (isSubmitting) return@Button
            isSubmitting = true
            showConfirmDialog = false
            val body = messageBody.trim()
            val list = selectedByKey.values.toList()
            onStartSend(list, body) { result ->
              isSubmitting = false
              when (result) {
                is MultipleTextStartResult.Started -> {
                  focusedOperationId = result.operationId
                  messageBody = ""
                }
                is MultipleTextStartResult.Rejected -> Unit
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          modifier = Modifier.testTag("confirm_multiple_text_send_btn"),
        ) {
          Text("Start Sending", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun MultipleTextProgressCard(
  operation: MultipleTextOperationEntity,
  observeRecipients: (operationId: String) -> Flow<List<MultipleTextRecipientEntity>>,
  onCancel: () -> Unit,
  onRetryFailed: () -> Unit,
  onDelete: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val recipients by
    remember(operation.operationId) { observeRecipients(operation.operationId) }
      .collectAsStateWithLifecycle(initialValue = emptyList())
  var showDetails by remember { mutableStateOf(false) }

  val total = recipients.size.coerceAtLeast(operation.totalRecipients).coerceAtLeast(1)
  val processed =
    recipients.count {
      it.status != MessageStatus.QUEUED.name && it.status != MessageStatus.SENDING.name
    }
  val delivered = recipients.count { it.status == MessageStatus.DELIVERED.name }
  val sent =
    recipients.count {
      it.status == MessageStatus.SENT.name || it.status == MessageStatus.UNCONFIRMED.name
    }
  val pending = recipients.count { it.status == MessageStatus.PENDING.name }
  val failed = recipients.count { it.status == MessageStatus.FAILED.name }
  val hasQueued =
    !operation.isCompleted &&
      recipients.any { it.status == MessageStatus.QUEUED.name || it.status == MessageStatus.SENDING.name }

  Card(
    colors = CardDefaults.cardColors(containerColor = theme.surface),
    shape = RoundedCornerShape(16.dp),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
        .testTag("multiple_text_progress_card"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text =
              when {
                operation.isCancelled -> "Broadcast Cancelled ($processed / $total sent)"
                !operation.isCompleted -> "Sending Broadcast ($processed of $total)"
                else -> "Broadcast Summary ($total recipients)"
              },
            fontWeight = FontWeight.Bold,
            color = theme.textPrimary,
          )
          val is24Hour = rememberIs24HourFormat()
          Text(
            text = PdDateFormatter.formatFull(operation.createdAt, is24Hour),
            fontSize = 11.5.sp,
            color = theme.textSecondary,
          )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
          Icon(Icons.Default.Delete, contentDescription = "Delete broadcast record", tint = theme.textSecondary, modifier = Modifier.size(18.dp))
        }
      }

      LinearProgressIndicator(
        progress = { (processed.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
        color = theme.primary,
        trackColor = theme.cardBorder,
        modifier = Modifier.fillMaxWidth(),
      )

      Text(
        text = "Delivered: $delivered • Sent: $sent • Pending: $pending • Failed: $failed",
        fontSize = 12.sp,
        color = theme.textSecondary,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasQueued) {
          OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.testTag("multiple_text_cancel_btn"),
          ) {
            Text("Cancel Remaining", color = PdDangerRed, fontSize = 12.sp)
          }
        }
        if (failed > 0 && operation.isCompleted) {
          Button(
            onClick = onRetryFailed,
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.testTag("multiple_text_retry_failed_btn"),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Retry Failed ($failed)", color = Color.White, fontSize = 12.sp)
          }
        }
        TextButton(onClick = { showDetails = !showDetails }) {
          Text(if (showDetails) "Hide Recipients" else "View Recipients", fontSize = 12.sp)
        }
      }

      if (showDetails && recipients.isNotEmpty()) {
        LazyColumn(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 320.dp)
              .testTag("multiple_text_recipients_list"),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          items(recipients, key = { it.trackingKey }) { r ->
            val st = MessageStatus.fromStorage(r.status)
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .background(theme.background)
                  .padding(horizontal = 8.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(r.recipientName, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = theme.textPrimary)
                if (!r.errorDetail.isNullOrBlank()) {
                  Text(r.errorDetail, fontSize = 11.sp, color = PdDangerRed)
                }
              }
              GroupStatusIcon(status = st, tint = theme.textSecondary)
              Spacer(modifier = Modifier.width(4.dp))
              Text(st.userFriendlyLabel(), fontSize = 11.sp, color = theme.textSecondary)
            }
          }
        }
      }
    }
  }
}
