package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdSuccessGreen

data class ContactShareSelection(
  val contactName: String,
  val phoneNumber: String,
  val label: String = "",
) {
  fun toFormattedSmsText(): String {
    val cleanPhone = phoneNumber.trim()
    val cleanName = contactName.trim()
    return if (cleanName.isNotBlank() && cleanName != cleanPhone) {
      val labelSuffix = if (label.isNotBlank()) " ($label)" else ""
      "Shared Contact\nName: $cleanName$labelSuffix\nPhone: $cleanPhone"
    } else {
      "Shared Phone Number: $cleanPhone"
    }
  }
}

private data class GroupedContactNumbers(
  val groupKey: String,
  val name: String,
  val numbers: List<ContactInfo>,
)

@Composable
fun ContactAttachmentDialog(
  contacts: List<ContactInfo>,
  hasContactsPermission: Boolean,
  onRequestContactsPermission: () -> Unit,
  onDismiss: () -> Unit,
  onInsertIntoDraft: (ContactShareSelection) -> Unit,
  onSendImmediately: (ContactShareSelection) -> Unit,
) {
  val theme = LocalPdTheme.current
  var activeTab by remember(hasContactsPermission) { mutableIntStateOf(if (hasContactsPermission) 0 else 1) }
  var searchQuery by remember { mutableStateOf("") }
  var manualName by remember { mutableStateOf("") }
  var manualPhone by remember { mutableStateOf("") }
  var expandedContactKey by remember { mutableStateOf<String?>(null) }
  var pendingSelection by remember { mutableStateOf<ContactShareSelection?>(null) }

  val groupedContacts =
    remember(contacts, searchQuery) {
      val q = searchQuery.trim().lowercase()
      val filtered =
        if (q.isBlank()) contacts
        else contacts.filter {
          it.name.lowercase().contains(q) ||
            it.phoneNumber.lowercase().contains(q) ||
            it.normalizedNumber.contains(q)
        }
      filtered
        .groupBy { entry ->
          if (entry.contactId > 0) "id:${entry.contactId}"
          else "name:${entry.name.trim().lowercase()}"
        }
        .map { (key, list) ->
          GroupedContactNumbers(
            groupKey = key,
            name = list.firstOrNull()?.name.orEmpty().ifBlank { list.firstOrNull()?.phoneNumber.orEmpty() },
            numbers = list.distinctBy { it.normalizedNumber.ifBlank { it.phoneNumber } },
          )
        }
        .sortedBy { it.name.lowercase() }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(22.dp),
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 24.dp)
          .border(1.dp, theme.cardBorder, RoundedCornerShape(22.dp))
          .testTag("contact_attachment_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Send Contact / Phone No.",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = theme.textPrimary,
            )
            Text(
              text = "Preview & confirm before adding or sending",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("contact_attach_close_btn")) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = theme.textSecondary)
          }
        }

        val currentSelection = pendingSelection
        if (currentSelection != null) {
          // Confirmation Preview Step
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              color = theme.primary.copy(alpha = 0.08f),
              shape = RoundedCornerShape(16.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .border(1.dp, theme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                  .testTag("contact_share_confirmation_card"),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.size(46.dp)
                      .clip(CircleShape)
                      .background(theme.primary),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(Icons.Default.Person, contentDescription = null, tint = Color.White)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = currentSelection.contactName.ifBlank { "Manual Phone Number" },
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = theme.textPrimary,
                  )
                  Text(
                    text = currentSelection.phoneNumber,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = theme.primary,
                  )
                  if (currentSelection.label.isNotBlank()) {
                    Text(
                      text = currentSelection.label,
                      fontSize = 12.sp,
                      color = theme.textSecondary,
                    )
                  }
                }
                Icon(
                  imageVector = Icons.Default.CheckCircle,
                  contentDescription = "Ready to share",
                  tint = PdSuccessGreen,
                )
              }
            }

            Surface(
              color = theme.background,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(12.dp)),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text("SMS Preview", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.textSecondary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = currentSelection.toFormattedSmsText(),
                  fontSize = 13.5.sp,
                  color = theme.textPrimary,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { onInsertIntoDraft(currentSelection) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).testTag("contact_insert_draft_btn"),
              ) {
                Text("Insert in Draft", color = theme.primary, fontWeight = FontWeight.SemiBold, maxLines = 1)
              }
              Button(
                onClick = { onSendImmediately(currentSelection) },
                colors = ButtonDefaults.buttonColors(containerColor = PdSuccessGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).testTag("contact_confirm_send_btn"),
              ) {
                Text("Send Contact SMS", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
              }
            }
            TextButton(
              onClick = { pendingSelection = null },
              modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
              Text("Choose a different number")
            }
          }
        } else {
          TabRow(selectedTabIndex = activeTab, containerColor = theme.surface) {
            Tab(
              selected = activeTab == 0,
              onClick = { activeTab = 0 },
              icon = { Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp)) },
              text = { Text("Saved Contacts") },
              modifier = Modifier.testTag("contact_tab_saved"),
            )
            Tab(
              selected = activeTab == 1,
              onClick = { activeTab = 1 },
              icon = { Icon(Icons.Default.Dialpad, contentDescription = null, modifier = Modifier.size(18.dp)) },
              text = { Text("Enter Number") },
              modifier = Modifier.testTag("contact_tab_manual"),
            )
          }

          if (activeTab == 0) {
            if (!hasContactsPermission && contacts.isEmpty()) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Contacts,
                  contentDescription = null,
                  tint = theme.primary,
                  modifier = Modifier.size(36.dp),
                )
                Text(
                  text = "Contacts Access Needed",
                  fontWeight = FontWeight.Bold,
                  color = theme.textPrimary,
                )
                Text(
                  text = "Allow Contacts permission to pick from your saved phonebook, or switch to 'Enter Number' to type a number manually.",
                  fontSize = 12.5.sp,
                  color = theme.textSecondary,
                )
                Button(
                  onClick = onRequestContactsPermission,
                  colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                  modifier = Modifier.testTag("contact_attach_request_permission_btn"),
                ) {
                  Text("Grant Contacts Permission", color = Color.White)
                }
              }
            } else {
              OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search contacts or phone numbers…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("contact_attach_search_input"),
              )

              if (groupedContacts.isEmpty()) {
                Box(
                  modifier = Modifier.fillMaxWidth().height(180.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = if (searchQuery.isBlank()) "No saved contacts found" else "No contacts match '$searchQuery'",
                    color = theme.textSecondary,
                  )
                }
              } else {
                LazyColumn(
                  modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 340.dp),
                  contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                  items(groupedContacts, key = { it.groupKey }) { group ->
                    val isMultiNumber = group.numbers.size > 1
                    val isExpanded = expandedContactKey == group.groupKey
                    Column {
                      Row(
                        modifier =
                          Modifier.fillMaxWidth()
                            .clickable {
                              if (isMultiNumber) {
                                expandedContactKey = if (isExpanded) null else group.groupKey
                              } else {
                                val single = group.numbers.first()
                                pendingSelection =
                                  ContactShareSelection(
                                    contactName = group.name,
                                    phoneNumber = single.phoneNumber,
                                    label = single.label.orEmpty(),
                                  )
                              }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("contact_attach_group_${group.groupKey}"),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Box(
                          modifier =
                            Modifier.size(40.dp)
                              .clip(CircleShape)
                              .background(theme.primary.copy(alpha = 0.12f)),
                          contentAlignment = Alignment.Center,
                        ) {
                          Text(
                            text = group.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#",
                            fontWeight = FontWeight.Bold,
                            color = theme.primary,
                          )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = group.name,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text =
                              if (isMultiNumber) "${group.numbers.size} phone numbers • Tap to select"
                              else group.numbers.first().phoneNumber,
                            fontSize = 12.5.sp,
                            color = if (isMultiNumber) theme.primary else theme.textSecondary,
                          )
                        }
                      }

                      if (isMultiNumber && isExpanded) {
                        group.numbers.forEachIndexed { idx, num ->
                          Row(
                            modifier =
                              Modifier.fillMaxWidth()
                                .background(theme.background)
                                .clickable {
                                  pendingSelection =
                                    ContactShareSelection(
                                      contactName = group.name,
                                      phoneNumber = num.phoneNumber,
                                      label = num.label.orEmpty(),
                                    )
                                }
                                .padding(start = 68.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                                .testTag("contact_attach_subnumber_${group.groupKey}_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            Icon(
                              imageVector = Icons.Default.Phone,
                              contentDescription = null,
                              tint = theme.primary,
                              modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                              Text(
                                text = num.phoneNumber,
                                color = theme.textPrimary,
                                fontWeight = FontWeight.Medium,
                              )
                              val subLabel = num.label.orEmpty()
                              if (subLabel.isNotBlank()) {
                                Text(text = subLabel, fontSize = 11.sp, color = theme.textSecondary)
                              }
                            }
                            Text("Select", color = theme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                          }
                        }
                      }
                      HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.5f))
                    }
                  }
                }
              }
            }
          } else {
            val isManualValid = remember(manualPhone) { Categorizer.isValidRecipient(manualPhone) }
            Column(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              OutlinedTextField(
                value = manualName,
                onValueChange = { manualName = it },
                label = { Text("Contact Name (optional)") },
                placeholder = { Text("e.g., David Office") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("manual_contact_name_input"),
              )
              OutlinedTextField(
                value = manualPhone,
                onValueChange = { manualPhone = it },
                label = { Text("Phone Number *") },
                placeholder = { Text("+255 712 345 678") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("manual_contact_phone_input"),
              )
              Button(
                onClick = {
                  pendingSelection =
                    ContactShareSelection(
                      contactName = manualName.trim(),
                      phoneNumber = manualPhone.trim(),
                    )
                },
                enabled = isManualValid,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("manual_contact_review_btn"),
              ) {
                Text("Review Before Sending", color = Color.White, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }
    }
  }
}
