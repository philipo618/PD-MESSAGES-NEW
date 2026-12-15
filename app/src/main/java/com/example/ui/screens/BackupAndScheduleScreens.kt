package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ScheduledSmsEntity
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.domain.SimCardInfo
import com.example.security.BackupPayload
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed
import com.example.ui.theme.PdSuccessGreen
import com.example.ui.theme.PdWarningAmber
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledSmsScreen(
  scheduledList: List<ScheduledSmsEntity>,
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  initialRecipient: String = "",
  onBack: () -> Unit,
  onScheduleSms: (recipient: String, name: String, body: String, atMillis: Long, subId: Int) -> Unit,
  onCancelScheduled: (Long) -> Unit,
  onDeleteScheduled: (Long) -> Unit,
) {
  val theme = LocalPdTheme.current
  val is24Hour = rememberIs24HourFormat()
  var showCreateDialog by remember { mutableStateOf(initialRecipient.isNotBlank()) }
  var recipient by remember { mutableStateOf(initialRecipient) }
  var body by remember { mutableStateOf("") }
  var selectedSubId by remember { mutableIntStateOf(activeSims.firstOrNull()?.subscriptionId ?: -1) }
  var scheduledMillis by remember {
    mutableLongStateOf(System.currentTimeMillis() + 15 * 60_000L)
  }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }

  BackHandler {
    when {
      showTimePicker -> showTimePicker = false
      showDatePicker -> showDatePicker = false
      showCreateDialog -> showCreateDialog = false
      else -> onBack()
    }
  }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Scheduled Messages",
      onBack = onBack,
      actions = {
        IconButton(
          onClick = { showCreateDialog = true },
          modifier = Modifier.testTag("add_scheduled_sms_btn"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Schedule new SMS", tint = theme.onHeader)
        }
      },
    )

    Surface(
      color = theme.primary.copy(alpha = 0.08f),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
      Text(
        text =
          "Scheduled SMS are executed via WorkManager (and exact alarms when permitted). Battery optimizations, missing permissions, or an inactive SIM card at send time can affect timing or prevent sending.",
        fontSize = 11.5.sp,
        color = theme.textSecondary,
        modifier = Modifier.padding(12.dp),
      )
    }

    if (scheduledList.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            Icons.Default.Schedule,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(42.dp),
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text("No scheduled messages", fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = { showCreateDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          ) {
            Text("Schedule an SMS", color = Color.White)
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        items(scheduledList, key = { it.id }) { item ->
          val statusColor =
            when (item.status) {
              "SENT" -> PdSuccessGreen
              "FAILED" -> PdDangerRed
              "CANCELLED" -> theme.textSecondary
              else -> PdWarningAmber
            }
          Surface(
            color = theme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.recipientName,
                    fontWeight = FontWeight.Bold,
                    color = theme.textPrimary,
                  )
                  Text(
                    text = "Due: ${PdDateFormatter.formatFull(item.scheduledAtMillis, is24Hour)}",
                    fontSize = 12.sp,
                    color = theme.textSecondary,
                  )
                }
                Text(
                  text = item.status,
                  color = statusColor,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(item.body, color = theme.textPrimary, fontSize = 14.sp)
              if (!item.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(item.errorMessage, color = PdDangerRed, fontSize = 12.sp)
              }
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (item.status == "SCHEDULED") {
                  TextButton(onClick = { onCancelScheduled(item.id) }) {
                    Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cancel")
                  }
                } else {
                  TextButton(onClick = { onDeleteScheduled(item.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Remove")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    AlertDialog(
      onDismissRequest = { showCreateDialog = false },
      title = { Text("Schedule SMS") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = recipient,
            onValueChange = { recipient = it },
            label = { Text("Recipient phone number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("schedule_recipient_input"),
          )
          if (contacts.isNotEmpty() && recipient.isBlank()) {
            Text(
              text = "Quick pick: ${contacts.take(3).joinToString(", ") { it.name }}",
              fontSize = 11.5.sp,
              color = theme.primary,
              modifier =
                Modifier.clickable {
                  recipient = contacts.first().phoneNumber
                },
            )
          }
          OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            label = { Text("Message text") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("schedule_body_input"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { showDatePicker = true },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Pick Date", fontSize = 12.sp)
            }
            OutlinedButton(
              onClick = { showTimePicker = true },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Pick Time", fontSize = 12.sp)
            }
          }
          Text(
            text = "Scheduled for: ${PdDateFormatter.formatFull(scheduledMillis, is24Hour)}",
            fontSize = 12.sp,
            color = theme.primary,
            fontWeight = FontWeight.Medium,
          )
          if (activeSims.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              activeSims.forEach { sim ->
                FilterChip(
                  selected = selectedSubId == sim.subscriptionId,
                  onClick = { selectedSubId = sim.subscriptionId },
                  label = { Text(sim.shortLabel, fontSize = 11.sp) },
                )
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val matchedName =
              contacts.firstOrNull {
                Categorizer.matchKey(it.phoneNumber) == Categorizer.matchKey(recipient)
              }?.name ?: recipient.trim()
            onScheduleSms(recipient.trim(), matchedName, body.trim(), scheduledMillis, selectedSubId)
            body = ""
            showCreateDialog = false
          },
          enabled = Categorizer.isValidRecipient(recipient) && body.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          modifier = Modifier.testTag("confirm_schedule_sms_btn"),
        ) {
          Text("Schedule", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showDatePicker) {
    val dateState = rememberDatePickerState(initialSelectedDateMillis = scheduledMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            val pickedUtc = dateState.selectedDateMillis
            if (pickedUtc != null) {
              val oldCal = Calendar.getInstance().apply { timeInMillis = scheduledMillis }
              val utcCal =
                Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                  timeInMillis = pickedUtc
                }
              oldCal.set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
              )
              scheduledMillis = oldCal.timeInMillis
            }
            showDatePicker = false
          }
        ) {
          Text("OK")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = dateState)
    }
  }

  if (showTimePicker) {
    val cal = Calendar.getInstance().apply { timeInMillis = scheduledMillis }
    val timeState =
      rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = is24Hour,
      )
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      title = { Text("Select Time") },
      text = { TimePicker(state = timeState) },
      confirmButton = {
        TextButton(
          onClick = {
            cal.set(Calendar.HOUR_OF_DAY, timeState.hour)
            cal.set(Calendar.MINUTE, timeState.minute)
            cal.set(Calendar.SECOND, 0)
            scheduledMillis = cal.timeInMillis
            showTimePicker = false
          }
        ) {
          Text("OK")
        }
      },
      dismissButton = {
        TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun BackupRestoreScreen(
  isDefaultSmsApp: Boolean,
  onBack: () -> Unit,
  onExportBackup: (destUri: Uri, passphrase: String, includeSmsArchive: Boolean) -> Unit,
  onPreviewBackup: (srcUri: Uri, passphrase: String, onLoaded: (BackupPayload) -> Unit) -> Unit,
  onApplyRestore: (payload: BackupPayload, restoreSms: Boolean) -> Unit,
) {
  val theme = LocalPdTheme.current
  val is24Hour = rememberIs24HourFormat()
  var exportPassphrase by remember { mutableStateOf("") }
  var includeSmsInExport by remember { mutableStateOf(true) }

  var importPassphrase by remember { mutableStateOf("") }
  var selectedRestoreUri by remember { mutableStateOf<Uri?>(null) }
  var pendingPayload by remember { mutableStateOf<BackupPayload?>(null) }
  var restoreSystemSms by remember { mutableStateOf(false) }

  BackHandler {
    if (pendingPayload != null) {
      pendingPayload = null
    } else {
      onBack()
    }
  }

  val createDocLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
      if (uri != null && exportPassphrase.length >= 4) {
        onExportBackup(uri, exportPassphrase, includeSmsInExport)
      }
    }

  val openDocLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        selectedRestoreUri = uri
      }
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "Backup & Restore", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(
        color = theme.primary.copy(alpha = 0.08f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Lock, contentDescription = null, tint = theme.primary)
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text =
              "End-to-End Local Encryption: Files use AES-256-GCM encrypted with your passphrase (PBKDF2-SHA256). App settings backup is distinct from Android's system SMS database; restoring SMS messages requires PD MESSAGES to be your Default SMS App.",
            fontSize = 12.sp,
            color = theme.textSecondary,
          )
        }
      }

      // Export Section
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Backup, contentDescription = null, tint = theme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              "Create Encrypted Backup",
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )
          }
          OutlinedTextField(
            value = exportPassphrase,
            onValueChange = { exportPassphrase = it },
            label = { Text("Encryption passphrase (min 4 chars)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("backup_export_passphrase"),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { includeSmsInExport = !includeSmsInExport },
          ) {
            Checkbox(
              checked = includeSmsInExport,
              onCheckedChange = { includeSmsInExport = it },
            )
            Text(
              "Include local SMS snapshot alongside themes, preferences, blocked numbers & reply metadata",
              fontSize = 12.5.sp,
              color = theme.textSecondary,
            )
          }
          Button(
            onClick = {
              val fileName = "pd_messages_backup_${System.currentTimeMillis()}.pdbak"
              createDocLauncher.launch(fileName)
            },
            enabled = exportPassphrase.length >= 4,
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.fillMaxWidth().testTag("export_encrypted_backup_btn"),
          ) {
            Text("Export Encrypted .pdbak File", color = Color.White)
          }
        }
      }

      // Restore Section
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Restore, contentDescription = null, tint = theme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              "Restore Encrypted Backup",
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )
          }
          OutlinedButton(
            onClick = { openDocLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth().testTag("select_backup_file_btn"),
          ) {
            Text(
              if (selectedRestoreUri != null) "Backup File Selected ✓" else "Choose .pdbak File",
              color = theme.primary,
            )
          }
          OutlinedTextField(
            value = importPassphrase,
            onValueChange = { importPassphrase = it },
            label = { Text("Backup passphrase") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("backup_import_passphrase"),
          )
          Button(
            onClick = {
              val uri = selectedRestoreUri ?: return@Button
              onPreviewBackup(uri, importPassphrase) { payload ->
                pendingPayload = payload
              }
            },
            enabled = selectedRestoreUri != null && importPassphrase.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.fillMaxWidth().testTag("decrypt_restore_btn"),
          ) {
            Text("Decrypt & Review Restore", color = Color.White)
          }
        }
      }
    }
  }

  // Confirm Potentially Destructive Restore Dialog
  pendingPayload?.let { payload ->
    AlertDialog(
      onDismissRequest = { pendingPayload = null },
      title = { Text("Confirm Restore") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Backup created: ${PdDateFormatter.formatFull(payload.exportedAt, is24Hour)}",
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            "Contains: Theme (${payload.preferences.themeId}), ${payload.blockedNumbers.size} blocked numbers, ${payload.replyMetadata.size} reply records, ${payload.groupConversations.size} groups, ${payload.multipleTextOperations.size} bulk sends, and ${payload.smsSnapshot.size} SMS records."
          )
          Text(
            "Restoring will overwrite your current theme, customization, and notification preferences.",
            color = PdDangerRed,
            fontSize = 12.sp,
          )
          if (payload.smsSnapshot.isNotEmpty()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.clickable { restoreSystemSms = !restoreSystemSms },
            ) {
              Checkbox(
                checked = restoreSystemSms,
                onCheckedChange = { restoreSystemSms = it },
                enabled = isDefaultSmsApp,
              )
              Text(
                text =
                  if (isDefaultSmsApp)
                    "Also append ${payload.smsSnapshot.size} SMS records into Android SMS database"
                  else
                    "Set PD MESSAGES as Default SMS App to restore SMS records into Android database",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onApplyRestore(payload, restoreSystemSms)
            pendingPayload = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Restore Now", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingPayload = null }) { Text("Cancel") }
      },
    )
  }
}
