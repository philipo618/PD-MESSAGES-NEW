package com.example.ui.screens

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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CallLogDirection
import com.example.domain.CallLogEntry
import com.example.domain.CallLogFilter
import com.example.domain.ContactAvatarResolver
import com.example.domain.CustomAvatarRecord
import com.example.domain.GroupedContact
import com.example.ui.components.ContactAvatar
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdPhoneTypography
import com.example.ui.theme.LocalPdTheme
import java.util.Calendar

private fun callLogDateBucket(timestampMillis: Long, nowMillis: Long): String {
  if (timestampMillis <= 0L) return "Earlier"
  val calNow = Calendar.getInstance().apply { timeInMillis = nowMillis }
  val calItem = Calendar.getInstance().apply { timeInMillis = timestampMillis }
  val sameYear = calNow.get(Calendar.YEAR) == calItem.get(Calendar.YEAR)
  val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calItem.get(Calendar.DAY_OF_YEAR)
  return when {
    sameYear && dayDiff == 0 -> "Today"
    sameYear && dayDiff == 1 -> "Yesterday"
    else -> "Earlier"
  }
}

@Composable
fun PhoneRecentsTab(
  callLogEntries: List<CallLogEntry>,
  isLoading: Boolean,
  callLogError: String?,
  hasReadCallLogPermission: Boolean,
  customAvatarsByIdentity: Map<String, CustomAvatarRecord>,
  customAvatarsByPhone: Map<String, CustomAvatarRecord>,
  onRequestCallLogPermission: () -> Unit,
  onRefreshCallLog: () -> Unit,
  onCallNumber: (String) -> Unit,
  onSelectEntry: (CallLogEntry) -> Unit,
  onRequestClearHistory: () -> Unit,
  onOpenDialpad: () -> Unit = {},
) {
  val theme = LocalPdTheme.current
  val phoneType = LocalPdPhoneTypography.current
  val phoneFont = if (phoneType.customEnabled) phoneType.fontFamily else FontFamily.SansSerif
  val phoneTextColor =
    if (phoneType.customEnabled) phoneType.textColorOverride ?: theme.textPrimary
    else theme.textPrimary
  val phoneSubColor =
    if (phoneType.customEnabled) phoneType.secondaryTextColorOverride ?: theme.textSecondary
    else theme.textSecondary
  val is24Hour = rememberIs24HourFormat()
  var query by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf(CallLogFilter.ALL) }

  if (!hasReadCallLogPermission) {
    Box(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp)),
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            modifier = Modifier.size(60.dp).clip(CircleShape).background(theme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.History,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(30.dp),
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Call Log Access",
            style = MaterialTheme.typography.titleMedium,
            color = theme.textPrimary,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text =
              "Allow Call Log permission to view recent incoming, outgoing, and missed calls directly from Android's call history.",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(16.dp))
          Button(
            onClick = onRequestCallLogPermission,
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("phone_grant_call_log_btn"),
          ) {
            Text("Allow Call Log", color = Color.White, fontFamily = FontFamily.SansSerif)
          }
        }
      }
    }
    return
  }

  val filteredEntries =
    remember(callLogEntries, filter, query) {
      val byDirection =
        when (filter) {
          CallLogFilter.ALL -> callLogEntries
          CallLogFilter.MISSED ->
            callLogEntries.filter {
              it.direction == CallLogDirection.MISSED || it.direction == CallLogDirection.REJECTED
            }
          CallLogFilter.INCOMING ->
            callLogEntries.filter { it.direction == CallLogDirection.INCOMING }
          CallLogFilter.OUTGOING ->
            callLogEntries.filter { it.direction == CallLogDirection.OUTGOING }
        }
      val q = query.trim().lowercase()
      if (q.isBlank()) byDirection
      else {
        byDirection.filter { entry ->
          entry.resolvedName.lowercase().contains(q) ||
            entry.number.lowercase().contains(q) ||
            entry.formattedNumber.lowercase().contains(q)
        }
      }
    }

  val nowMillis = remember(filteredEntries) { System.currentTimeMillis() }
  val groupedEntries =
    remember(filteredEntries, nowMillis) {
      filteredEntries.groupBy { callLogDateBucket(it.timestampMillis, nowMillis) }
    }

  Box(modifier = Modifier.fillMaxSize()) {
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search call history", fontFamily = FontFamily.SansSerif, fontSize = 13.5.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary) },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(Icons.Default.Close, contentDescription = "Clear call log search", tint = theme.textSecondary)
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = theme.textPrimary,
            unfocusedTextColor = theme.textPrimary,
            focusedBorderColor = theme.primary,
            unfocusedBorderColor = theme.cardBorder,
          ),
        modifier = Modifier.weight(1f).testTag("phone_recents_search_input"),
      )
      IconButton(
        onClick = onRefreshCallLog,
        modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_refresh_call_log_btn"),
      ) {
        Icon(Icons.Default.Refresh, contentDescription = "Refresh call history", tint = theme.primary)
      }
      if (callLogEntries.isNotEmpty()) {
        IconButton(
          onClick = onRequestClearHistory,
          modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_clear_call_log_btn"),
        ) {
          Icon(
            Icons.Default.DeleteSweep,
            contentDescription = "Clear call history",
            tint = Color(0xFFDC2626),
          )
        }
      }
    }

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 14.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      CallLogFilter.entries.forEach { option ->
        val selected = filter == option
        FilterChip(
          selected = selected,
          onClick = { filter = option },
          label = {
            Text(
              text = option.label,
              fontFamily = FontFamily.SansSerif,
              fontSize = 12.5.sp,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
          },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = theme.primary.copy(alpha = 0.16f),
              selectedLabelColor = theme.primary,
            ),
          modifier = Modifier.testTag("phone_recents_filter_${option.id}"),
        )
      }
    }

    if (!callLogError.isNullOrBlank()) {
      Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFDC2626).copy(alpha = 0.10f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
      ) {
        Text(
          text = callLogError,
          color = Color(0xFFDC2626),
          fontFamily = FontFamily.SansSerif,
          fontSize = 12.5.sp,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    when {
      isLoading && callLogEntries.isEmpty() -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = theme.primary)
        }
      }
      filteredEntries.isEmpty() -> {
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = Icons.Default.History,
              contentDescription = null,
              tint = theme.primary.copy(alpha = 0.7f),
              modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text =
                if (query.isNotBlank() || filter != CallLogFilter.ALL) "No matching calls"
                else "No recent calls on this device",
              color = theme.textPrimary,
              fontFamily = FontFamily.SansSerif,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = "Calls placed or received on your SIM will appear here automatically.",
              color = theme.textSecondary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 12.5.sp,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(bottom = 88.dp),
        ) {
          val bucketOrder = listOf("Today", "Yesterday", "Earlier")
          bucketOrder.forEach { bucketLabel ->
            val bucketItems = groupedEntries[bucketLabel].orEmpty()
            if (bucketItems.isNotEmpty()) {
              item(key = "header_$bucketLabel") {
                Text(
                  text = bucketLabel,
                  color = phoneSubColor,
                  fontFamily = phoneFont,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  modifier =
                    Modifier.fillMaxWidth()
                      .padding(start = 18.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                      .testTag("phone_recents_bucket_$bucketLabel"),
                )
              }
              items(bucketItems, key = { it.id }) { entry ->
                val identityKey =
                  remember(entry.contactId, entry.lookupKey, entry.number) {
                    ContactAvatarResolver.buildIdentityKey(entry.contactId, entry.lookupKey, entry.number)
                  }
                val customRecord =
                  remember(customAvatarsByIdentity, customAvatarsByPhone, identityKey, entry.number) {
                    ContactAvatarResolver.findMatchingRecord(
                      records = customAvatarsByIdentity,
                      recordsByPhone = customAvatarsByPhone,
                      identityKey = identityKey,
                      address = entry.number,
                    )
                  }
                val isMissedStyle =
                  entry.direction == CallLogDirection.MISSED ||
                    entry.direction == CallLogDirection.REJECTED ||
                    entry.direction == CallLogDirection.BLOCKED

                Row(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable { onSelectEntry(entry) }
                      .padding(horizontal = 16.dp, vertical = 10.dp)
                      .testTag("phone_recent_item_${entry.id}"),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  ContactAvatar(
                    displayName = entry.resolvedName,
                    photoUri = entry.photoUri,
                    size = 46.dp,
                    address = entry.number.ifBlank { entry.resolvedName },
                    isSavedContact = entry.isSavedContact,
                    contactId = entry.contactId,
                    contactLookupKey = entry.lookupKey,
                    customAvatarRecord = customRecord,
                  )
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = entry.resolvedName,
                      color = if (isMissedStyle) Color(0xFFDC2626) else phoneTextColor,
                      fontFamily = phoneFont,
                      fontWeight = if (phoneType.customEnabled) phoneType.fontWeight else FontWeight.SemiBold,
                      fontSize = 15.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      val (dirIcon, dirTint) =
                        when (entry.direction) {
                          CallLogDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived to Color(0xFF10B981)
                          CallLogDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade to theme.primary
                          CallLogDirection.MISSED,
                          CallLogDirection.REJECTED -> Icons.AutoMirrored.Filled.CallMissed to Color(0xFFDC2626)
                          CallLogDirection.BLOCKED -> Icons.Default.Block to Color(0xFFDC2626)
                          CallLogDirection.VOICEMAIL -> Icons.Default.Voicemail to theme.primary
                          CallLogDirection.UNKNOWN -> Icons.Default.Call to phoneSubColor
                        }
                      Icon(
                        imageVector = dirIcon,
                        contentDescription = entry.direction.label,
                        tint = dirTint,
                        modifier = Modifier.size(14.dp),
                      )
                      val subtitleParts =
                        buildList {
                          add(entry.direction.label)
                          if (entry.durationSeconds > 0) add(formatCallDuration(entry.durationSeconds))
                          if (!entry.simLabel.isNullOrBlank()) add(entry.simLabel)
                          if (entry.isSavedContact && entry.formattedNumber.isNotBlank()) {
                            add(entry.formattedNumber)
                          }
                        }
                      Text(
                        text = subtitleParts.joinToString(" • "),
                        color = phoneSubColor,
                        fontFamily = phoneFont,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = PdDateFormatter.formatConversationTime(entry.timestampMillis, is24Hour),
                      color = phoneSubColor,
                      fontFamily = phoneFont,
                      fontSize = 11.5.sp,
                      maxLines = 1,
                    )
                    if (entry.isCallable) {
                      IconButton(
                        onClick = { onCallNumber(entry.number) },
                        modifier =
                          Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("phone_recent_call_btn_${entry.id}"),
                      ) {
                        Icon(
                          imageVector = Icons.Default.Call,
                          contentDescription = "Call ${entry.resolvedName}",
                          tint = Color(0xFF16A34A),
                          modifier = Modifier.size(20.dp),
                        )
                      }
                    }
                  }
                }
                HorizontalDivider(
                  modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                  color = theme.cardBorder.copy(alpha = 0.55f),
                )
              }
            }
          }
        }
      }
    }
  }
  FloatingActionButton(
    onClick = onOpenDialpad,
    shape = CircleShape,
    containerColor = Color(0xFF16A34A),
    contentColor = Color.White,
    modifier =
      Modifier.align(Alignment.BottomEnd)
        .padding(end = 18.dp, bottom = 18.dp)
        .testTag("phone_recents_dialpad_fab"),
  ) {
    Icon(
      imageVector = Icons.Default.Dialpad,
      contentDescription = "Open dialpad",
      modifier = Modifier.size(24.dp),
    )
  }
  }
}

@Composable
fun PhoneContactsTab(
  groupedContacts: List<GroupedContact>,
  hasContactsPermission: Boolean,
  customAvatarsByIdentity: Map<String, CustomAvatarRecord>,
  customAvatarsByPhone: Map<String, CustomAvatarRecord>,
  onRequestContactsPermission: () -> Unit,
  onNewContact: () -> Unit,
  onSelectContact: (GroupedContact) -> Unit,
  onQuickCall: (String) -> Unit,
  onQuickSms: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  var query by remember { mutableStateOf("") }

  if (!hasContactsPermission) {
    Box(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Card(
        colors = CardDefaults.cardColors(containerColor = theme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(20.dp)),
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(
            modifier = Modifier.size(60.dp).clip(CircleShape).background(theme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Default.Contacts,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(30.dp),
            )
          }
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Contacts Access",
            style = MaterialTheme.typography.titleMedium,
            color = theme.textPrimary,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Allow Contacts permission to search, call, message, and manage people saved on your device.",
            style = MaterialTheme.typography.bodySmall,
            color = theme.textSecondary,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(16.dp))
          Button(
            onClick = onRequestContactsPermission,
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("phone_grant_contacts_btn"),
          ) {
            Text("Allow Contacts", color = Color.White, fontFamily = FontFamily.SansSerif)
          }
        }
      }
    }
    return
  }

  val filteredContacts =
    remember(groupedContacts, query) {
      val q = query.trim().lowercase()
      if (q.isBlank()) groupedContacts
      else {
        groupedContacts.filter { contact ->
          contact.name.lowercase().contains(q) ||
            contact.numbers.any {
              it.phoneNumber.lowercase().contains(q) || it.formattedNumber.lowercase().contains(q)
            }
        }
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search contacts or numbers", fontFamily = FontFamily.SansSerif, fontSize = 13.5.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary) },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(Icons.Default.Close, contentDescription = "Clear contact search", tint = theme.textSecondary)
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = theme.textPrimary,
            unfocusedTextColor = theme.textPrimary,
            focusedBorderColor = theme.primary,
            unfocusedBorderColor = theme.cardBorder,
          ),
        modifier = Modifier.weight(1f).testTag("phone_contacts_search_input"),
      )
      OutlinedButton(
        onClick = onNewContact,
        contentPadding = PaddingValues(horizontal = 12.dp),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("phone_new_contact_btn"),
      ) {
        Icon(Icons.Default.PersonAdd, contentDescription = "Create new contact", tint = theme.primary, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("New", color = theme.primary, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold)
      }
    }

    if (filteredContacts.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = Icons.Default.Contacts,
            contentDescription = null,
            tint = theme.primary.copy(alpha = 0.7f),
            modifier = Modifier.size(44.dp),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = if (query.isNotBlank()) "No matching contacts" else "No contacts saved yet",
            color = theme.textPrimary,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
          )
          Spacer(modifier = Modifier.height(6.dp))
          TextButton(onClick = onNewContact) {
            Text("Create New Contact", color = theme.primary, fontFamily = FontFamily.SansSerif)
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        items(filteredContacts, key = { it.contactKey }) { contact ->
          val primary = contact.primaryNumber
          val identityKey =
            remember(contact.contactId, contact.lookupKey, primary.phoneNumber) {
              ContactAvatarResolver.buildIdentityKey(
                contactId = contact.contactId,
                lookupKey = contact.lookupKey,
                address = primary.phoneNumber,
              )
            }
          val customRecord =
            remember(customAvatarsByIdentity, customAvatarsByPhone, identityKey, primary.phoneNumber) {
              ContactAvatarResolver.findMatchingRecord(
                records = customAvatarsByIdentity,
                recordsByPhone = customAvatarsByPhone,
                identityKey = identityKey,
                address = primary.phoneNumber,
              )
            }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onSelectContact(contact) }
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("phone_contact_item_${contact.contactKey}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ContactAvatar(
              displayName = contact.name,
              photoUri = contact.photoUri,
              size = 46.dp,
              address = primary.phoneNumber,
              isSavedContact = true,
              contactId = contact.contactId,
              contactLookupKey = contact.lookupKey,
              customAvatarRecord = customRecord,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = contact.name,
                  color = theme.textPrimary,
                  fontFamily = FontFamily.SansSerif,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (contact.numbers.size > 1) {
                  Spacer(modifier = Modifier.width(6.dp))
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = theme.primary.copy(alpha = 0.12f),
                  ) {
                    Text(
                      text = "${contact.numbers.size} numbers",
                      color = theme.primary,
                      fontFamily = FontFamily.SansSerif,
                      fontSize = 10.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text =
                  if (!primary.label.isNullOrBlank()) "${primary.label} • ${primary.formattedNumber}"
                  else primary.formattedNumber,
                color = theme.textSecondary,
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(
              onClick = { onQuickSms(primary.phoneNumber) },
              modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Sms,
                contentDescription = "Send SMS to ${contact.name}",
                tint = theme.primary,
                modifier = Modifier.size(19.dp),
              )
            }
            IconButton(
              onClick = {
                if (contact.numbers.size == 1) onQuickCall(primary.phoneNumber)
                else onSelectContact(contact)
              },
              modifier =
                Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                  .testTag("phone_contact_call_btn_${contact.contactKey}"),
            ) {
              Icon(
                imageVector = Icons.Default.Call,
                contentDescription = "Call ${contact.name}",
                tint = Color(0xFF10B981),
                modifier = Modifier.size(20.dp),
              )
            }
          }
          HorizontalDivider(
            modifier = Modifier.padding(start = 74.dp, end = 16.dp),
            color = theme.cardBorder.copy(alpha = 0.55f),
          )
        }
      }
    }
  }
}

fun formatCallDuration(durationSeconds: Long): String {
  if (durationSeconds <= 0L) return "0s"
  val hrs = durationSeconds / 3600L
  val mins = (durationSeconds % 3600L) / 60L
  val secs = durationSeconds % 60L
  return when {
    hrs > 0L -> "${hrs}h ${mins}m"
    mins > 0L -> "${mins}m ${secs}s"
    else -> "${secs}s"
  }
}
