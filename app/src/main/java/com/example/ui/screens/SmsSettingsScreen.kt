package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.UserPreferences
import com.example.domain.CharacterCounterMode
import com.example.domain.DeliveryDisplayStyle
import com.example.domain.SimCardInfo
import com.example.telephony.SimEnvironmentState
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdSuccessGreen

@Composable
fun SmsSettingsScreen(
  preferences: UserPreferences,
  isDefaultSmsApp: Boolean,
  activeSims: List<SimCardInfo>,
  simEnvironmentState: SimEnvironmentState = SimEnvironmentState(),
  onBack: () -> Unit,
  onRequestDefaultSms: () -> Unit,
  onSelectDefaultSim: (Int) -> Unit,
  onToggleDeliveryReports: (Boolean) -> Unit,
  onSelectDeliveryDisplayStyle: (DeliveryDisplayStyle) -> Unit,
  onToggleDeliverySoundAlert: (Boolean) -> Unit,
  onToggleDeliveryTimestamp: (Boolean) -> Unit,
  onToggleSwipeToReply: (Boolean) -> Unit,
  onToggleConfirmReply: (Boolean) -> Unit,
  onTogglePdReplyMetadata: (Boolean) -> Unit,
  onTogglePlainTextQuote: (Boolean) -> Unit,
  onToggleAutoRetrieveMms: (Boolean) -> Unit,
  onSelectCharCounterMode: (CharacterCounterMode) -> Unit,
  onOpenScheduledSms: () -> Unit,
) {
  val theme = LocalPdTheme.current
  var showSimPicker by remember { mutableStateOf(false) }
  var showAdvancedDialog by remember { mutableStateOf(false) }
  var showDeliveryStyleDialog by remember { mutableStateOf(false) }

  BackHandler {
    when {
      showSimPicker -> showSimPicker = false
      showDeliveryStyleDialog -> showDeliveryStyleDialog = false
      showAdvancedDialog -> showAdvancedDialog = false
      else -> onBack()
    }
  }

  val systemDefaultSim =
    activeSims.firstOrNull { it.subscriptionId == simEnvironmentState.systemDefaultSmsSubId }
      ?: if (activeSims.size == 1) activeSims.firstOrNull() else null

  val currentSimLabel =
    when {
      simEnvironmentState.isAirplaneModeOn -> "Airplane Mode active"
      !simEnvironmentState.hasTelephonyHardware -> "No cellular SMS hardware"
      activeSims.isEmpty() -> "No active SIM card detected"
      preferences.defaultSubscriptionId <= 0 ->
        if (systemDefaultSim != null) "System Default (${systemDefaultSim.shortLabel})"
        else "System Default (Ask every time)"
      else ->
        activeSims.firstOrNull { it.subscriptionId == preferences.defaultSubscriptionId }?.shortLabel
          ?: "Selected SIM unavailable (tap to update)"
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(title = "SMS Settings", onBack = onBack)

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Default SMS Role Card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.CheckCircle,
              contentDescription = null,
              tint = if (isDefaultSmsApp) PdSuccessGreen else theme.textSecondary,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (isDefaultSmsApp) "PD MESSAGES is your Default SMS App"
                  else "PD MESSAGES is not Default SMS App",
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
              )
              Text(
                text =
                  if (isDefaultSmsApp)
                    "Full Android SMS storage, deletion, and mark-as-read permissions are active."
                  else
                    "Set as Default SMS App so Android routes incoming SMS storage & deletion to PD MESSAGES.",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
          if (!isDefaultSmsApp) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
              onClick = onRequestDefaultSms,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.fillMaxWidth().testTag("sms_settings_set_default_btn"),
            ) {
              Text("Set as Default SMS App", color = Color.White)
            }
          }
        }
      }

      // Default SIM matching Reference Screen 8
      Text(
        text = "Default SIM",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = theme.textSecondary,
      )
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp))
            .clickable { showSimPicker = true }
            .testTag("default_sim_row"),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Default.SignalCellularAlt,
            contentDescription = null,
            tint = PdSuccessGreen,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(text = currentSimLabel, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
            if (simEnvironmentState.isEmulator) {
              Text(
                text = "Emulator virtual radio detected (no real carrier network)",
                fontSize = 11.5.sp,
                color = theme.textSecondary,
              )
            } else if (activeSims.size > 1) {
              Text(
                text = "${activeSims.size} active SIM cards detected • Tap to switch",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = theme.textSecondary,
          )
        }
      }

      // Delivery Reports & Customizations
      Text(
        text = "Delivery Reports",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = theme.textSecondary,
      )
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          SettingsSwitchRow(
            title = "Request Delivery Reports",
            subtitle = "Ask mobile carrier for real delivery confirmation (never fabricated)",
            checked = preferences.deliveryReportsEnabled,
            onCheckedChange = onToggleDeliveryReports,
            tag = "delivery_reports_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(enabled = preferences.deliveryReportsEnabled) {
                  showDeliveryStyleDialog = true
                }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Report Display Style", fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
              Text(preferences.deliveryDisplayStyle.label, fontSize = 12.sp, color = theme.textSecondary)
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = theme.textSecondary,
            )
          }
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Delivery Confirmation Alert",
            subtitle = "Notify when carrier confirms an SMS was delivered",
            checked = preferences.deliverySoundAlert,
            enabled = preferences.deliveryReportsEnabled,
            onCheckedChange = onToggleDeliverySoundAlert,
            tag = "delivery_alert_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Show Delivery Timestamp",
            subtitle = "Display exact confirmed delivery time on delivered messages",
            checked = preferences.showDeliveryTimestamp,
            enabled = preferences.deliveryReportsEnabled,
            onCheckedChange = onToggleDeliveryTimestamp,
            tag = "delivery_timestamp_switch",
          )
        }
      }

      // Swipe-to-Reply & SMS Protocol Settings
      Text(
        text = "Swipe-to-Reply & Reply Formatting",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = theme.textSecondary,
      )
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          SettingsSwitchRow(
            title = "Swipe-to-Reply Gesture",
            subtitle = "Swipe a message bubble right to quote & reply",
            checked = preferences.swipeToReplyEnabled,
            onCheckedChange = onToggleSwipeToReply,
            tag = "swipe_to_reply_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          SettingsSwitchRow(
            title = "Confirm Reply Before Sending",
            subtitle = "Show a review confirmation prompt before dispatching a reply",
            checked = preferences.confirmReplyBeforeSending,
            onCheckedChange = onToggleConfirmReply,
            tag = "confirm_reply_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            Text(
              text = "Universal Plain-Text SMS Replies (Active)",
              fontWeight = FontWeight.SemiBold,
              color = theme.textPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text =
                "Outgoing replies use clean human-readable SMS text (↩ Replying to: …) so every phone and SMS app sees a natural reply without hidden protocol tags.",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }
          Text(
            text = stringResource(R.string.reply_protocol_disclaimer),
            fontSize = 11.5.sp,
            color = theme.textSecondary,
            modifier = Modifier.padding(bottom = 10.dp),
          )
        }
      }

      // Scheduled Messages, Auto-MMS & Advanced Settings matching Reference Screen 8
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
          SettingsSwitchRow(
            title = "Auto-retrieve MMS",
            subtitle = "Allow automatic MMS download when carrier supports it",
            checked = preferences.autoRetrieveMms,
            onCheckedChange = onToggleAutoRetrieveMms,
            tag = "auto_mms_switch",
          )
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(onClick = onOpenScheduledSms)
                .padding(vertical = 12.dp)
                .testTag("sms_settings_scheduled_row"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.Schedule, contentDescription = null, tint = theme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Scheduled Messages", fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
              Text("Manage scheduled messages", fontSize = 12.sp, color = theme.textSecondary)
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = theme.textSecondary,
            )
          }
          HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { showAdvancedDialog = true }
                .padding(vertical = 12.dp)
                .testTag("sms_settings_advanced_row"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.Settings, contentDescription = null, tint = theme.textSecondary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text("Advanced Settings", fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
              Text("Character counter & multipart SMS info", fontSize = 12.sp, color = theme.textSecondary)
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = theme.textSecondary,
            )
          }
        }
      }
    }
  }

  // SIM Picker Dialog
  if (showSimPicker) {
    AlertDialog(
      onDismissRequest = { showSimPicker = false },
      title = { Text("Select Default SIM") },
      text = {
        Column {
          if (activeSims.isEmpty()) {
            Text(
              "No active SIM card was detected on this device. Insert a SIM card or grant Phone State permission to view SIM slots."
            )
          } else {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable {
                    onSelectDefaultSim(-1)
                    showSimPicker = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = preferences.defaultSubscriptionId <= 0,
                onClick = {
                  onSelectDefaultSim(-1)
                  showSimPicker = false
                },
              )
              Text("System Default SIM")
            }
            activeSims.forEach { sim ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                      onSelectDefaultSim(sim.subscriptionId)
                      showSimPicker = false
                    }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                RadioButton(
                  selected = preferences.defaultSubscriptionId == sim.subscriptionId,
                  onClick = {
                    onSelectDefaultSim(sim.subscriptionId)
                    showSimPicker = false
                  },
                )
                Icon(Icons.Default.SimCard, contentDescription = null, tint = theme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(sim.shortLabel, fontWeight = FontWeight.SemiBold)
                  if (sim.phoneNumber.isNotBlank()) {
                    Text(sim.phoneNumber, fontSize = 12.sp, color = theme.textSecondary)
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showSimPicker = false }) { Text("Close") }
      },
    )
  }

  // Delivery Display Style Dialog
  if (showDeliveryStyleDialog) {
    AlertDialog(
      onDismissRequest = { showDeliveryStyleDialog = false },
      title = { Text("Delivery Status Display") },
      text = {
        Column {
          DeliveryDisplayStyle.entries.forEach { style ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    onSelectDeliveryDisplayStyle(style)
                    showDeliveryStyleDialog = false
                  }
                  .padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = preferences.deliveryDisplayStyle == style,
                onClick = {
                  onSelectDeliveryDisplayStyle(style)
                  showDeliveryStyleDialog = false
                },
              )
              Text(style.label)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showDeliveryStyleDialog = false }) { Text("Close") }
      },
    )
  }

  // Advanced Settings Dialog
  if (showAdvancedDialog) {
    AlertDialog(
      onDismissRequest = { showAdvancedDialog = false },
      title = { Text("Advanced SMS Settings") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Character Counter Mode", fontWeight = FontWeight.Bold)
          CharacterCounterMode.entries.forEach { mode ->
            Row(
              modifier = Modifier.fillMaxWidth().clickable { onSelectCharCounterMode(mode) },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(
                selected = preferences.characterCounterMode == mode,
                onClick = { onSelectCharCounterMode(mode) },
              )
              Text(mode.label)
            }
          }
          HorizontalDivider()
          Text(
            "Note: Standard GSM-7 SMS allows 160 characters per segment (153 per segment when multipart). Emojis or non-GSM characters switch encoding to Unicode (70 chars per segment).",
            fontSize = 12.sp,
            color = theme.textSecondary,
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { showAdvancedDialog = false }) { Text("Done") }
      },
    )
  }
}

@Composable
fun SettingsSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean = true,
  tag: String = "",
  onCheckedChange: (Boolean) -> Unit,
) {
  val theme = LocalPdTheme.current
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
      Text(
        text = title,
        fontWeight = FontWeight.SemiBold,
        color = if (enabled) theme.textPrimary else theme.textSecondary,
      )
      Text(
        text = subtitle,
        fontSize = 12.sp,
        color = theme.textSecondary,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      modifier = if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier,
    )
  }
}
