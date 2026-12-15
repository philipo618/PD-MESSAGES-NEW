package com.example.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Categorizer
import com.example.domain.ContactInfo
import com.example.domain.ConversationSummary
import com.example.domain.CustomAvatarRecord
import com.example.domain.ModernAvatarStyle
import com.example.domain.SimCardInfo
import com.example.ui.components.ContactAvatar
import com.example.ui.components.GroupAvatar
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdTheme

data class ShareRecipientSelection(
  val address: String,
  val displayName: String,
  val threadId: Long = -1L,
  val groupId: String? = null,
)

@Composable
fun ShareRecipientScreen(
  initialDraft: String,
  previewTitle: String,
  previewSubtitle: String,
  notice: String,
  conversations: List<ConversationSummary>,
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  selectedSubId: Int,
  customAvatarsByIdentity: Map<String, CustomAvatarRecord> = emptyMap(),
  customAvatarsByPhone: Map<String, CustomAvatarRecord> = emptyMap(),
  onBack: () -> Unit,
  onSelectSim: (Int) -> Unit,
  onOpenChatWithDraft: (ShareRecipientSelection, draftText: String) -> Unit,
  onConfirmAndSend: (ShareRecipientSelection, draftText: String) -> Unit,
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  var draftText by remember(initialDraft) { mutableStateOf(initialDraft) }
  var query by remember { mutableStateOf("") }
  var selectedRecipient by remember { mutableStateOf<ShareRecipientSelection?>(null) }

  val normalizedQuery = query.trim().lowercase()
  val recentChats =
    remember(conversations, normalizedQuery) {
      conversations.filter { convo ->
        normalizedQuery.isBlank() ||
          convo.displayName.lowercase().contains(normalizedQuery) ||
          convo.address.lowercase().contains(normalizedQuery)
      }
    }

  val filteredContacts =
    remember(contacts, normalizedQuery, conversations) {
      val recentKeys = conversations.filter { it.groupId == null }.map { Categorizer.matchKey(it.address) }.toHashSet()
      contacts
        .filter { c ->
          val matches =
            normalizedQuery.isBlank() ||
              c.name.lowercase().contains(normalizedQuery) ||
              c.phoneNumber.lowercase().contains(normalizedQuery)
          matches && (!recentKeys.contains(Categorizer.matchKey(c.phoneNumber)) || normalizedQuery.isNotBlank())
        }
        .take(40)
    }

  val manualNumberCandidate =
    remember(query) {
      val trimmed = query.trim()
      if (Categorizer.isValidRecipient(trimmed)) trimmed else null
    }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(theme.background)
        .imePadding()
        .testTag("share_recipient_screen"),
  ) {
    PdGradientHeader(
      title = "Share to PD MESSAGES",
      subtitle = "Choose recipient and confirm message before sending",
      onBack = onBack,
    )

    Column(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (notice.isNotBlank()) {
        Surface(
          color = theme.primary.copy(alpha = 0.12f),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = notice,
            color = theme.textPrimary,
            fontSize = 12.sp,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      // Shared Content Preview + Editable Draft Card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
              modifier =
                Modifier.size(34.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(theme.primary.copy(alpha = 0.15f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = previewTitle.ifBlank { "Shared Content" },
                color = theme.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (previewSubtitle.isNotBlank()) {
                Text(
                  text = previewSubtitle,
                  color = theme.textSecondary,
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          OutlinedTextField(
            value = draftText,
            onValueChange = { draftText = it },
            label = { Text("Message to share (editable)") },
            minLines = 2,
            maxLines = 4,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedTextColor = theme.textPrimary,
                unfocusedTextColor = theme.textPrimary,
                focusedBorderColor = theme.primary,
                unfocusedBorderColor = theme.cardBorder,
              ),
            modifier = Modifier.fillMaxWidth().testTag("share_draft_preview_input"),
          )
        }
      }

      // Recipient search / manual phone input
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search contact, chat, or enter phone number") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = theme.textSecondary) },
        trailingIcon =
          if (query.isNotEmpty()) {
            {
              IconButton(onClick = { query = "" }) {
                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = theme.textSecondary)
              }
            }
          } else null,
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedTextColor = theme.textPrimary,
            unfocusedTextColor = theme.textPrimary,
            focusedBorderColor = theme.primary,
            unfocusedBorderColor = theme.cardBorder,
          ),
        modifier = Modifier.fillMaxWidth().testTag("share_recipient_search_input"),
      )
    }

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (manualNumberCandidate != null) {
        item(key = "manual_number") {
          val manualSelection =
            ShareRecipientSelection(
              address = manualNumberCandidate,
              displayName = manualNumberCandidate,
            )
          val isSelected = selectedRecipient?.address == manualSelection.address && selectedRecipient?.groupId == null
          Surface(
            color = if (isSelected) theme.primary.copy(alpha = 0.14f) else theme.surface,
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(
                  if (isSelected) 1.5.dp else 1.dp,
                  if (isSelected) theme.primary else theme.cardBorder,
                  RoundedCornerShape(14.dp),
                )
                .clickable { selectedRecipient = manualSelection }
                .testTag("share_manual_number_option"),
          ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Dialpad, contentDescription = null, tint = theme.primary)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text("Send to $manualNumberCandidate", fontWeight = FontWeight.Bold, color = theme.textPrimary)
                Text("Manual phone number", fontSize = 12.sp, color = theme.textSecondary)
              }
              if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = theme.primary)
              }
            }
          }
        }
      }

      if (recentChats.isNotEmpty()) {
        item(key = "hdr_recent") {
          Text(
            text = "Recent Conversations",
            color = theme.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
          )
        }
        items(recentChats, key = { "chat_${it.groupId ?: it.address}_${it.threadId}" }) { convo ->
          val selection =
            ShareRecipientSelection(
              address = convo.address,
              displayName = convo.displayName,
              threadId = convo.threadId,
              groupId = convo.groupId,
            )
          val isSelected =
            if (selection.groupId != null) selectedRecipient?.groupId == selection.groupId
            else selectedRecipient?.groupId == null && selectedRecipient?.address == selection.address

          Surface(
            color = if (isSelected) theme.primary.copy(alpha = 0.14f) else theme.surface,
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(
                  if (isSelected) 1.5.dp else 1.dp,
                  if (isSelected) theme.primary else theme.cardBorder,
                  RoundedCornerShape(14.dp),
                )
                .clickable { selectedRecipient = selection }
                .testTag("share_chat_${convo.groupId ?: convo.address}"),
          ) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
              if (!convo.groupId.isNullOrBlank()) {
                GroupAvatar(groupName = convo.displayName, avatarPath = convo.groupAvatarPath, size = 40.dp)
              } else {
                ContactAvatar(
                  displayName = convo.displayName,
                  photoUri = convo.contactPhotoUri,
                  address = convo.address,
                  isSavedContact = convo.isSavedContact,
                  size = 40.dp,
                  defaultAvatarStyle = ModernAvatarStyle.DEFAULT,
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = convo.displayName,
                  fontWeight = FontWeight.SemiBold,
                  color = theme.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (!convo.groupId.isNullOrBlank()) "${convo.groupMemberCount} group members" else convo.address,
                  fontSize = 12.sp,
                  color = theme.textSecondary,
                  maxLines = 1,
                )
              }
              if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = theme.primary)
              }
            }
          }
        }
      }

      if (filteredContacts.isNotEmpty()) {
        item(key = "hdr_contacts") {
          Text(
            text = "Contacts",
            color = theme.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
          )
        }
        items(filteredContacts, key = { "contact_${it.id}_${it.phoneNumber}" }) { contact ->
          val selection =
            ShareRecipientSelection(
              address = contact.phoneNumber,
              displayName = contact.name,
            )
          val isSelected =
            selectedRecipient?.groupId == null && selectedRecipient?.address == selection.address

          Surface(
            color = if (isSelected) theme.primary.copy(alpha = 0.14f) else theme.surface,
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .border(
                  if (isSelected) 1.5.dp else 1.dp,
                  if (isSelected) theme.primary else theme.cardBorder,
                  RoundedCornerShape(14.dp),
                )
                .clickable { selectedRecipient = selection }
                .testTag("share_contact_${contact.id}"),
          ) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
              ContactAvatar(
                displayName = contact.name,
                photoUri = contact.photoUri,
                address = contact.phoneNumber,
                isSavedContact = true,
                size = 40.dp,
              )
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = contact.name,
                  fontWeight = FontWeight.SemiBold,
                  color = theme.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = contact.phoneNumber,
                  fontSize = 12.sp,
                  color = theme.textSecondary,
                )
              }
              if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = theme.primary)
              }
            }
          }
        }
      }
    }

    // Bottom Explicit Confirmation Bar
    Surface(
      color = theme.surface,
      shadowElevation = 8.dp,
      modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (activeSims.size > 1) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.SimCard, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
            activeSims.forEach { sim ->
              FilterChip(
                selected = selectedSubId == sim.subscriptionId || (selectedSubId <= 0 && sim.isDefaultSms),
                onClick = { onSelectSim(sim.subscriptionId) },
                label = { Text(sim.shortLabel, fontSize = 11.5.sp) },
              )
            }
          }
        }

        val target = selectedRecipient
        val canSend = target != null && draftText.isNotBlank()
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { target?.let { onOpenChatWithDraft(it, draftText) } },
            enabled = target != null && target.groupId == null,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f).testTag("share_open_chat_btn"),
          ) {
            Text("Edit in Chat", maxLines = 1)
          }
          Button(
            onClick = { target?.let { onConfirmAndSend(it, draftText) } },
            enabled = canSend,
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.2f).testTag("share_send_now_btn"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (target != null) "Send to ${target.displayName.take(12)}" else "Select Recipient",
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
