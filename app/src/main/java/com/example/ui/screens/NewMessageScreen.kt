package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Categorizer
import com.example.domain.ContactAvatarResolver
import com.example.domain.ContactInfo
import com.example.domain.CustomAvatarRecord
import com.example.domain.SimCardInfo
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdTheme

@Composable
fun NewMessageScreen(
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  defaultSubId: Int,
  hasContactsPermission: Boolean,
  initialDraft: String = "",
  customAvatarsByIdentity: Map<String, CustomAvatarRecord> = emptyMap(),
  customAvatarsByPhone: Map<String, CustomAvatarRecord> = emptyMap(),
  onBack: () -> Unit,
  onRequestContactsPermission: () -> Unit,
  onStartConversation: (address: String, chosenSubId: Int) -> Unit,
  onCreateGroup: () -> Unit = {},
  onOpenMultipleText: () -> Unit = {},
  onOpenScheduledSms: () -> Unit = {},
) {
  val theme = LocalPdTheme.current
  val context = androidx.compose.ui.platform.LocalContext.current
  var input by remember { mutableStateOf("") }
  var selectedSubId by remember(defaultSubId) { mutableIntStateOf(defaultSubId) }
  var showMoreMenu by remember { mutableStateOf(false) }
  var showCallConfirm by remember { mutableStateOf(false) }

  BackHandler {
    when {
      showCallConfirm -> showCallConfirm = false
      showMoreMenu -> showMoreMenu = false
      else -> onBack()
    }
  }

  val isValidPhone = remember(input) { Categorizer.isValidRecipient(input) }

  val filteredContacts =
    remember(contacts, input) {
      if (input.isBlank()) contacts
      else {
        val q = input.trim().lowercase()
        contacts.filter {
          it.name.lowercase().contains(q) || it.phoneNumber.lowercase().contains(q)
        }
      }
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "New Message",
      subtitle = "Enter a number or select a contact",
      onBack = onBack,
      actions = {
        IconButton(
          onClick = { if (isValidPhone) showCallConfirm = true },
          enabled = isValidPhone,
          modifier = Modifier.testTag("new_msg_call_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Call,
            contentDescription = "Call recipient",
            tint = if (isValidPhone) theme.onHeader else theme.onHeader.copy(alpha = 0.45f),
          )
        }
        Box {
          IconButton(
            onClick = { showMoreMenu = true },
            modifier = Modifier.testTag("new_msg_more_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.MoreVert,
              contentDescription = "More options",
              tint = theme.onHeader,
            )
          }
          DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
            DropdownMenuItem(
              text = { Text("Create Group") },
              leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
              onClick = {
                showMoreMenu = false
                onCreateGroup()
              },
            )
            DropdownMenuItem(
              text = { Text("Multiple Text") },
              leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null) },
              onClick = {
                showMoreMenu = false
                onOpenMultipleText()
              },
            )
            DropdownMenuItem(
              text = { Text("Scheduled SMS") },
              leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
              onClick = {
                showMoreMenu = false
                onOpenScheduledSms()
              },
            )
          }
        }
      },
    )

    Column(modifier = Modifier.padding(16.dp)) {
      if (initialDraft.isNotBlank()) {
        Text(
          text = "Shared draft will pre-fill when you pick a recipient: \"${initialDraft.take(60)}\"",
          fontSize = 12.sp,
          color = theme.primary,
          modifier =
            Modifier.fillMaxWidth()
              .padding(bottom = 8.dp)
              .border(1.dp, theme.primary.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
              .background(theme.primary.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
              .padding(horizontal = 10.dp, vertical = 8.dp)
              .testTag("new_message_shared_draft_banner"),
        )
      }
      OutlinedTextField(
        value = input,
        onValueChange = { input = it },
        label = { Text("To: Phone number or contact name") },
        placeholder = { Text("+255 712 345 678 or search contacts") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = theme.primary,
            unfocusedBorderColor = theme.cardBorder,
            focusedContainerColor = theme.surface,
            unfocusedContainerColor = theme.surface,
          ),
        modifier = Modifier.fillMaxWidth().testTag("new_message_recipient_input"),
      )

      if (activeSims.size > 1) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Default.SimCard,
            contentDescription = null,
            tint = theme.primary,
            modifier = Modifier.size(18.dp),
          )
          activeSims.forEach { sim ->
            FilterChip(
              selected = selectedSubId == sim.subscriptionId || (selectedSubId <= 0 && sim.isDefaultSms),
              onClick = { selectedSubId = sim.subscriptionId },
              label = { Text(sim.shortLabel, fontSize = 12.sp) },
            )
          }
        }
      }

      if (input.isNotBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = { onStartConversation(Categorizer.normalizePhone(input), selectedSubId) },
          enabled = isValidPhone,
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("start_chat_with_number_btn"),
        ) {
          Text(
            text =
              if (isValidPhone) "Message ${input.trim()}"
              else "Enter a valid phone number (3–15 digits, optional +)",
            color = Color.White,
          )
          if (isValidPhone) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowForward,
              contentDescription = null,
              tint = Color.White,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onCreateGroup,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("new_msg_create_group_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.GroupAdd,
            contentDescription = null,
            tint = theme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Create Group", color = theme.primary, fontSize = 13.sp, maxLines = 1)
        }
        OutlinedButton(
          onClick = onOpenMultipleText,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("new_msg_multiple_text_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Campaign,
            contentDescription = null,
            tint = theme.primary,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Multiple Text", color = theme.primary, fontSize = 13.sp, maxLines = 1)
        }
      }
    }

    if (!hasContactsPermission) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp))
            .background(theme.surface, RoundedCornerShape(14.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(
          imageVector = Icons.Default.PersonAdd,
          contentDescription = null,
          tint = theme.primary,
          modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Contacts permission is optional",
          fontWeight = FontWeight.SemiBold,
          color = theme.textPrimary,
        )
        Text(
          text = "Grant Contacts permission to pick saved contacts, or type any phone number above.",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onRequestContactsPermission) {
          Text("Grant Contacts Access", color = theme.primary)
        }
      }
    } else {
      Text(
        text = "Contacts",
        style = MaterialTheme.typography.labelLarge,
        color = theme.textSecondary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
      )
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(filteredContacts, key = { "${it.id}_${it.normalizedNumber}" }) { contact ->
          val identityKey =
            remember(contact.contactId, contact.lookupKey, contact.phoneNumber) {
              ContactAvatarResolver.buildIdentityKey(
                contactId = contact.contactId,
                lookupKey = contact.lookupKey,
                address = contact.phoneNumber,
              )
            }
          val customRecord =
            remember(customAvatarsByIdentity, customAvatarsByPhone, identityKey, contact.phoneNumber) {
              ContactAvatarResolver.findMatchingRecord(
                records = customAvatarsByIdentity,
                recordsByPhone = customAvatarsByPhone,
                identityKey = identityKey,
                address = contact.phoneNumber,
              )
            }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onStartConversation(contact.phoneNumber, selectedSubId) }
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("pick_contact_${contact.id}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ContactAvatar(
              displayName = contact.name,
              photoUri = contact.photoUri,
              size = 44.dp,
              address = contact.phoneNumber,
              isSavedContact = true,
              contactId = contact.contactId,
              contactLookupKey = contact.lookupKey,
              customAvatarRecord = customRecord,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = contact.name,
                color = theme.textPrimary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = contact.phoneNumber,
                color = theme.textSecondary,
                fontSize = 13.sp,
              )
            }
          }
          HorizontalDivider(
            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
            color = theme.cardBorder.copy(alpha = 0.6f),
          )
        }
      }
    }
  }

  if (showCallConfirm && isValidPhone) {
    val cleanNumber = Categorizer.normalizePhone(input)
    AlertDialog(
      onDismissRequest = { showCallConfirm = false },
      title = { Text("Start Phone Call?") },
      text = { Text("Open phone dialer for $cleanNumber?") },
      confirmButton = {
        Button(
          onClick = {
            showCallConfirm = false
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(cleanNumber)}"))
            runCatching { context.startActivity(dialIntent) }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Dial", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCallConfirm = false }) { Text("Cancel") }
      },
    )
  }
}
