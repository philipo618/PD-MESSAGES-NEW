package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.GroupConversationEntity
import com.example.domain.AvatarTarget
import com.example.domain.Categorizer
import com.example.domain.ContactAvatarResolver
import com.example.domain.ContactInfo
import com.example.domain.CustomAvatarRecord
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdFontWeight
import com.example.ui.theme.LocalPdTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactsScreen(
  contacts: List<ContactInfo>,
  hasContactsPermission: Boolean,
  customAvatarsByIdentity: Map<String, CustomAvatarRecord> = emptyMap(),
  customAvatarsByPhone: Map<String, CustomAvatarRecord> = emptyMap(),
  existingGroups: List<GroupConversationEntity> = emptyList(),
  onRequestContactsPermission: () -> Unit,
  onSelectContact: (ContactInfo) -> Unit,
  onCustomizeAvatar: (AvatarTarget) -> Unit = {},
  onManualNumber: () -> Unit,
  onCreateGroupFromContacts: (List<Categorizer.RecipientCandidate>) -> Unit = {},
  onAddToExistingGroup: (groupId: String, List<Categorizer.RecipientCandidate>) -> Unit = { _, _ -> },
  onMultipleTextFromContacts: (List<Categorizer.RecipientCandidate>) -> Unit = {},
  onShowNotice: (String) -> Unit = {},
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  var query by remember { mutableStateOf("") }
  var multiSelectMode by remember { mutableStateOf(false) }
  var selectedByKey by remember { mutableStateOf<Map<String, Categorizer.RecipientCandidate>>(emptyMap()) }
  var showAddToGroupDialog by remember { mutableStateOf(false) }

  val filtered =
    remember(contacts, query) {
      if (query.isBlank()) contacts
      else {
        val q = query.trim().lowercase()
        contacts.filter {
          it.name.lowercase().contains(q) || it.phoneNumber.lowercase().contains(q)
        }
      }
    }

  fun toggleContactSelection(contact: ContactInfo) {
    val key = Categorizer.matchKey(contact.phoneNumber)
    if (key.isBlank()) return
    selectedByKey =
      if (selectedByKey.containsKey(key)) {
        val next = selectedByKey - key
        if (next.isEmpty()) multiSelectMode = false
        next
      } else {
        if (selectedByKey.size >= Categorizer.MAX_BULK_RECIPIENTS) {
          onShowNotice("Selection limit is ${Categorizer.MAX_BULK_RECIPIENTS} recipients.")
          selectedByKey
        } else {
          selectedByKey + (
            key to
              Categorizer.RecipientCandidate(
                phoneNumber = contact.phoneNumber,
                displayName = contact.name,
                contactId = contact.contactId,
                contactLookupKey = contact.lookupKey,
              )
            )
        }
      }
  }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title =
        if (multiSelectMode) "${selectedByKey.size} / ${Categorizer.MAX_BULK_RECIPIENTS} Selected"
        else "Contacts",
      subtitle =
        when {
          multiSelectMode -> "Choose an action below"
          hasContactsPermission -> "${contacts.size} device contacts • Long-press to multi-select"
          else -> "Permission needed to list contacts"
        },
      actions = {
        if (multiSelectMode) {
          IconButton(
            onClick = {
              val next = LinkedHashMap(selectedByKey)
              for (c in filtered) {
                if (next.size >= Categorizer.MAX_BULK_RECIPIENTS) break
                val key = Categorizer.matchKey(c.phoneNumber)
                if (key.isNotBlank() && !next.containsKey(key)) {
                  next[key] =
                    Categorizer.RecipientCandidate(
                      phoneNumber = c.phoneNumber,
                      displayName = c.name,
                      contactId = c.contactId,
                      contactLookupKey = c.lookupKey,
                    )
                }
              }
              selectedByKey = next
            },
            modifier = Modifier.testTag("contacts_select_all_visible_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.CheckBox,
              contentDescription = "Select all visible contacts",
              tint = theme.onHeader,
            )
          }
          IconButton(
            onClick = {
              multiSelectMode = false
              selectedByKey = emptyMap()
            },
            modifier = Modifier.testTag("contacts_cancel_multiselect_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "Cancel multi-select",
              tint = theme.onHeader,
            )
          }
        } else {
          if (hasContactsPermission && contacts.isNotEmpty()) {
            IconButton(
              onClick = { multiSelectMode = true },
              modifier = Modifier.testTag("contacts_multiselect_toggle_btn"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                contentDescription = "Select multiple contacts",
                tint = theme.onHeader,
              )
            }
          }
          IconButton(
            onClick = onManualNumber,
            modifier = Modifier.testTag("contacts_manual_number_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.Dialpad,
              contentDescription = "Enter phone number manually",
              tint = theme.onHeader,
            )
          }
        }
      },
    )

    if (!hasContactsPermission) {
      Box(
        modifier = Modifier.weight(1f).fillMaxWidth().padding(28.dp),
        contentAlignment = Alignment.Center,
      ) {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp)),
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Box(
              modifier =
                Modifier.size(64.dp)
                  .clip(CircleShape)
                  .background(theme.primary.copy(alpha = 0.12f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Contacts,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(32.dp),
              )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
              text = "Contacts Permission",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text =
                "Allow PD MESSAGES to read your Android contacts so you can see names, photos, and start SMS chats quickly. Or enter a phone number manually anytime.",
              style = MaterialTheme.typography.bodySmall,
              color = theme.textSecondary,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
              onClick = onRequestContactsPermission,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.fillMaxWidth().testTag("grant_contacts_permission_btn"),
            ) {
              Text("Allow Contacts Access", color = Color.White)
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = onManualNumber,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Enter Phone Number Manually", color = theme.primary)
            }
          }
        }
      }
    } else {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        placeholder = { Text("Search name or phone number…") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = theme.primary,
            unfocusedBorderColor = theme.cardBorder,
            focusedContainerColor = theme.surface,
            unfocusedContainerColor = theme.surface,
          ),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("contacts_search_input"),
      )

      if (filtered.isEmpty()) {
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = if (query.isBlank()) "No contacts found on device" else "No matching contacts",
              color = theme.textPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onManualNumber) {
              Text("Message a Phone Number", color = theme.primary)
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(bottom = if (multiSelectMode) 12.dp else 24.dp),
        ) {
          items(filtered, key = { "${it.id}_${it.normalizedNumber}" }) { contact ->
            val key = Categorizer.matchKey(contact.phoneNumber)
            val isChecked = selectedByKey.containsKey(key)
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
            val avatarTarget =
              remember(contact) {
                AvatarTarget(
                  address = contact.phoneNumber,
                  displayName = contact.name,
                  isSavedContact = true,
                  contactId = contact.contactId,
                  contactLookupKey = contact.lookupKey,
                  devicePhotoUri = contact.photoUri,
                )
              }
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .combinedClickable(
                    onClick = {
                      if (multiSelectMode) toggleContactSelection(contact)
                      else onSelectContact(contact)
                    },
                    onLongClick = {
                      multiSelectMode = true
                      toggleContactSelection(contact)
                    },
                  )
                  .background(
                    if (isChecked) theme.primary.copy(alpha = 0.08f) else Color.Transparent
                  )
                  .padding(horizontal = 16.dp, vertical = 10.dp)
                  .testTag("contact_row_${contact.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (multiSelectMode) {
                Checkbox(
                  checked = isChecked,
                  onCheckedChange = { toggleContactSelection(contact) },
                  modifier = Modifier.testTag("contact_checkbox_${contact.id}"),
                )
                Spacer(modifier = Modifier.width(6.dp))
              }
              ContactAvatar(
                displayName = contact.name,
                photoUri = contact.photoUri,
                size = 46.dp,
                address = contact.phoneNumber,
                isSavedContact = true,
                contactId = contact.contactId,
                contactLookupKey = contact.lookupKey,
                customAvatarRecord = customRecord,
                onAvatarClick = {
                  if (multiSelectMode) toggleContactSelection(contact) else onCustomizeAvatar(avatarTarget)
                },
                onAvatarLongClick = {
                  multiSelectMode = true
                  toggleContactSelection(contact)
                },
                modifier = Modifier.testTag("contact_avatar_${contact.id}"),
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = contact.name,
                  color = theme.textPrimary,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text =
                    listOfNotNull(contact.phoneNumber, contact.label?.takeIf { it.isNotBlank() })
                      .joinToString(" • "),
                  color = theme.textSecondary,
                  fontSize = 13.sp,
                  fontWeight = activeFontWeight,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (!multiSelectMode) {
                Icon(
                  imageVector = Icons.Default.Sms,
                  contentDescription = "Send SMS",
                  tint = theme.primary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            HorizontalDivider(
              modifier = Modifier.padding(start = 74.dp, end = 16.dp),
              color = theme.cardBorder.copy(alpha = 0.6f),
            )
          }
        }
      }
    }

    AnimatedVisibility(visible = multiSelectMode && selectedByKey.isNotEmpty()) {
      Surface(
        color = theme.surface,
        tonalElevation = 4.dp,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, theme.cardBorder),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (selectedByKey.size == 1) {
            val single = selectedByKey.values.first()
            OutlinedButton(
              onClick = {
                val match = contacts.firstOrNull { Categorizer.matchKey(it.phoneNumber) == single.normalizedKey }
                if (match != null) onSelectContact(match)
                multiSelectMode = false
                selectedByKey = emptyMap()
              },
              modifier = Modifier.testTag("contacts_action_private_btn"),
            ) {
              Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Private Chat")
            }
          }
          OutlinedButton(
            onClick = {
              if (existingGroups.isEmpty()) {
                onShowNotice("No existing groups yet. Tap Create Group to make one.")
              } else {
                showAddToGroupDialog = true
              }
            },
            modifier = Modifier.testTag("contacts_action_add_to_group_btn"),
          ) {
            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add to Group")
          }
          Button(
            onClick = {
              val chosen = selectedByKey.values.toList()
              multiSelectMode = false
              selectedByKey = emptyMap()
              onCreateGroupFromContacts(chosen)
            },
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.testTag("contacts_action_create_group_btn"),
          ) {
            Icon(Icons.Default.GroupAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Create Group", color = Color.White)
          }
          Button(
            onClick = {
              val chosen = selectedByKey.values.toList()
              multiSelectMode = false
              selectedByKey = emptyMap()
              onMultipleTextFromContacts(chosen)
            },
            colors = ButtonDefaults.buttonColors(containerColor = theme.headerEnd),
            modifier = Modifier.testTag("contacts_action_multiple_text_btn"),
          ) {
            Icon(Icons.Default.Campaign, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Multiple Text", color = Color.White)
          }
        }
      }
    }
  }

  if (showAddToGroupDialog) {
    AlertDialog(
      onDismissRequest = { showAddToGroupDialog = false },
      title = { Text("Add ${selectedByKey.size} contact(s) to Group") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          existingGroups.forEach { grp ->
            Surface(
              color = theme.background,
              shape = RoundedCornerShape(12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    val chosen = selectedByKey.values.toList()
                    showAddToGroupDialog = false
                    multiSelectMode = false
                    selectedByKey = emptyMap()
                    onAddToExistingGroup(grp.groupId, chosen)
                  },
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = grp.name,
                  fontWeight = FontWeight.SemiBold,
                  color = theme.textPrimary,
                  modifier = Modifier.weight(1f),
                )
                Text(
                  text = if (grp.deliveryMode == "GROUP_MMS") "Group MMS" else "Group SMS",
                  fontSize = 11.sp,
                  color = theme.textSecondary,
                )
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showAddToGroupDialog = false }) { Text("Close") }
      },
    )
  }
}
