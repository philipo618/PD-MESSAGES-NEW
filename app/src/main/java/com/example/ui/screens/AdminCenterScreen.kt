package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.official.AdminAnnouncementDraft
import com.example.official.AdminAnnouncementRecord
import com.example.official.AdminSessionState
import com.example.official.OfficialSanitizer
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.PdGradientHeader
import com.example.ui.components.rememberIs24HourFormat
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdSuccessGreen

/**
 * Owner-only Admin Center for managing PD MESSAGES OFFICIAL announcements.
 * Uses password-only server authentication (no username/email).
 * Zero credentials are embedded in this app; session token stays in memory only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCenterScreen(
  backendUrl: String,
  syncEnabled: Boolean,
  session: AdminSessionState,
  onBack: () -> Unit,
  onSaveBackendUrl: (String) -> Unit,
  onToggleSyncEnabled: (Boolean) -> Unit,
  onLogin: (String) -> Unit,
  onLogout: () -> Unit,
  onRefresh: () -> Unit,
  onSaveAnnouncement: (AdminAnnouncementDraft, publishNow: Boolean, onSaved: () -> Unit) -> Unit,
  onStatusAction: (id: String, action: String) -> Unit,
  onChangePassword: (currentPassword: String, newPassword: String, onDone: () -> Unit) -> Unit,
  onSaveProfile: (displayName: String, avatarUrl: String) -> Unit = { _, _ -> },
  onUploadAvatar: (Uri) -> Unit = {},
  onResetAvatar: () -> Unit = {},
  adminFeedbackState: com.example.official.AdminFeedbackState = com.example.official.AdminFeedbackState(),
  onRefreshAdminFeedback: (statusFilter: String, reactionFilter: String, searchQuery: String) -> Unit = { _, _, _ -> },
  onToggleFeedbackReviewed: (id: String, reviewed: Boolean) -> Unit = { _, _ -> },
  onDeleteAdminFeedback: (id: String) -> Unit = {},
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val is24Hour = rememberIs24HourFormat()

  var urlInput by remember(backendUrl) { mutableStateOf(backendUrl) }
  var profileNameInput by remember(session.channelProfile.displayName) {
    mutableStateOf(session.channelProfile.displayName)
  }
  var profileAvatarUrlInput by remember(session.channelProfile.avatarUrl) {
    mutableStateOf(
      if (session.channelProfile.avatarUrl.startsWith("https://")) session.channelProfile.avatarUrl
      else ""
    )
  }
  val avatarPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onUploadAvatar(uri)
    }
  var passwordInput by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  // Composer state
  var editingId by remember { mutableStateOf<String?>(null) }
  var titleInput by remember { mutableStateOf("") }
  var bodyInput by remember { mutableStateOf("") }
  var category by remember { mutableStateOf("ANNOUNCEMENT") }
  var priority by remember { mutableStateOf("NORMAL") }
  var audience by remember { mutableStateOf("ALL") }
  var attachmentUrl by remember { mutableStateOf("") }
  var actionUrl by remember { mutableStateOf("") }
  var actionLabel by remember { mutableStateOf("") }
  var scheduleMinutesInput by remember { mutableStateOf("") }
  var isPinned by remember { mutableStateOf(false) }
  var showPreview by remember { mutableStateOf(false) }

  // History filter & change password dialog
  var historyFilter by remember { mutableStateOf("ALL") }
  var selectedAdminTab by remember { mutableStateOf("announcements") }
  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var currentPwdInput by remember { mutableStateOf("") }
  var newPwdInput by remember { mutableStateOf("") }
  var confirmPwdInput by remember { mutableStateOf("") }

  fun clearComposer() {
    editingId = null
    titleInput = ""
    bodyInput = ""
    category = "ANNOUNCEMENT"
    priority = "NORMAL"
    audience = "ALL"
    attachmentUrl = ""
    actionUrl = ""
    actionLabel = ""
    scheduleMinutesInput = ""
    isPinned = false
  }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Admin Center",
      subtitle = "PD Official Communication Center",
      onBack = onBack,
      actions = {
        if (session.isAuthenticated) {
          IconButton(
            onClick = onRefresh,
            enabled = !session.isBusy,
            modifier = Modifier.testTag("admin_refresh_btn"),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh dashboard", tint = theme.onHeader)
          }
          IconButton(
            onClick = { showChangePasswordDialog = true },
            modifier = Modifier.testTag("admin_change_password_open_btn"),
          ) {
            Icon(Icons.Default.Key, contentDescription = "Change admin password", tint = theme.onHeader)
          }
          IconButton(
            onClick = onLogout,
            modifier = Modifier.testTag("admin_logout_btn"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out", tint = theme.onHeader)
          }
        }
      },
    )

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Server URL & Sync Settings card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Official Server Connection",
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            color = theme.textPrimary,
          )
          OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            label = { Text("HTTPS Backend URL") },
            placeholder = { Text("https://official.example.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_backend_url_input"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Background Sync (WorkManager)",
              fontSize = 13.sp,
              color = theme.textPrimary,
            )
            Switch(
              checked = syncEnabled,
              onCheckedChange = onToggleSyncEnabled,
              modifier = Modifier.testTag("admin_sync_toggle"),
            )
          }
          OutlinedButton(
            onClick = { onSaveBackendUrl(urlInput) },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_save_url_btn"),
          ) {
            Text("Save Server URL")
          }
        }
      }

      if (!session.isAuthenticated) {
        // Password-only Admin Auth (no username/email)
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = theme.primary)
              Text(
                text = "Owner Sign In",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = theme.textPrimary,
              )
            }
            Text(
              text =
                "Password-only access verified server-side. No username or email is required, and no password is stored inside this app.",
              fontSize = 12.sp,
              color = theme.textSecondary,
            )
            OutlinedTextField(
              value = passwordInput,
              onValueChange = { passwordInput = it },
              label = { Text("Admin Password") },
              leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                  Icon(
                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (showPassword) "Hide password" else "Show password",
                  )
                }
              },
              visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_password_input"),
            )
            if (!session.error.isNullOrBlank()) {
              Text(
                text = session.error,
                fontSize = 12.sp,
                color = Color(0xFFDC2626),
              )
            }
            Button(
              onClick = {
                val attempt = passwordInput
                passwordInput = ""
                onLogin(attempt)
              },
              enabled = !session.isBusy && passwordInput.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_login_btn"),
            ) {
              if (session.isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
              } else {
                Text("Unlock Admin Center", color = Color.White)
              }
            }
          }
        }
      } else {
        // Admin Section Switcher: Announcements | Feedback Management
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AdminSectionTabButton(
            label = "Announcements",
            selected = selectedAdminTab == "announcements",
            onClick = { selectedAdminTab = "announcements" },
            modifier = Modifier.weight(1f).testTag("admin_tab_announcements"),
          )
          val fbBadge =
            if (adminFeedbackState.stats.pendingReview > 0) " (${adminFeedbackState.stats.pendingReview})"
            else ""
          AdminSectionTabButton(
            label = "Feedback$fbBadge",
            selected = selectedAdminTab == "feedback",
            onClick = {
              selectedAdminTab = "feedback"
              onRefreshAdminFeedback("all", "all", "")
            },
            modifier = Modifier.weight(1f).testTag("admin_tab_feedback"),
          )
        }

        if (selectedAdminTab == "feedback") {
          AdminFeedbackManagementSection(
            state = adminFeedbackState,
            is24Hour = is24Hour,
            onFilterAndRefresh = onRefreshAdminFeedback,
            onToggleReviewed = onToggleFeedbackReviewed,
            onDelete = onDeleteAdminFeedback,
          )
        } else {
        // Stats row
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Communication Stats",
              fontWeight = FontWeight.Bold,
              fontSize = 14.5.sp,
              color = theme.textPrimary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              AdminStatPill("Published", session.stats.published.toString(), PdSuccessGreen)
              AdminStatPill("Scheduled", session.stats.scheduled.toString(), Color(0xFFF59E0B))
              AdminStatPill("Draft", session.stats.draft.toString(), theme.primary)
              AdminStatPill("Reads", session.stats.totalReads.toString(), theme.textPrimary)
            }
          }
        }

        // Channel Profile & Picture card
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "Channel Profile & Picture",
              fontWeight = FontWeight.Bold,
              fontSize = 14.5.sp,
              color = theme.textPrimary,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              if (session.channelProfile.avatarUrl.isNotBlank()) {
                AsyncImage(
                  model = session.channelProfile.avatarUrl,
                  contentDescription = session.channelProfile.displayName,
                  placeholder = painterResource(R.drawable.pd_messages_logo),
                  error = painterResource(R.drawable.pd_messages_logo),
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(56.dp).clip(CircleShape).border(1.5.dp, theme.primary, CircleShape),
                )
              } else {
                Image(
                  painter = painterResource(R.drawable.pd_messages_logo),
                  contentDescription = session.channelProfile.displayName,
                  modifier = Modifier.size(56.dp).clip(CircleShape).border(1.5.dp, theme.primary, CircleShape),
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                  onClick = {
                    avatarPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                  },
                  enabled = !session.isBusy,
                  modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_pick_avatar_btn"),
                ) {
                  Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Choose Profile Picture")
                }
              }
            }
            OutlinedTextField(
              value = profileNameInput,
              onValueChange = { profileNameInput = it },
              label = { Text("Channel Display Name") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_profile_name_input"),
            )
            OutlinedTextField(
              value = profileAvatarUrlInput,
              onValueChange = { profileAvatarUrlInput = it },
              label = { Text("Avatar Image URL (optional, https://)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_profile_avatar_url_input"),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = { onSaveProfile(profileNameInput, profileAvatarUrlInput) },
                enabled = !session.isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("admin_save_profile_btn"),
              ) {
                Text("Save Profile", color = Color.White)
              }
              OutlinedButton(
                onClick = onResetAvatar,
                enabled = !session.isBusy,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("admin_reset_avatar_btn"),
              ) {
                Text("Reset Pic")
              }
            }
          }
        }

        // Composer card
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = if (editingId == null) "Compose Announcement" else "Edit Announcement",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = theme.textPrimary,
              )
              if (editingId != null) {
                TextButton(onClick = { clearComposer() }) { Text("Cancel Edit") }
              }
            }

            OutlinedTextField(
              value = titleInput,
              onValueChange = { titleInput = it },
              label = { Text("Title") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("admin_compose_title"),
            )
            OutlinedTextField(
              value = bodyInput,
              onValueChange = { bodyInput = it },
              label = { Text("Message Body (plain text, sanitized)") },
              minLines = 3,
              maxLines = 6,
              modifier = Modifier.fillMaxWidth().testTag("admin_compose_body"),
            )

            Text("Category", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OfficialSanitizer.validCategories.forEach { cat ->
                FilterChip(
                  selected = category == cat,
                  onClick = { category = cat },
                  label = { Text(OfficialSanitizer.categoryLabel(cat), fontSize = 11.5.sp) },
                )
              }
            }

            Text("Priority", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OfficialSanitizer.validPriorities.forEach { prio ->
                FilterChip(
                  selected = priority == prio,
                  onClick = { priority = prio },
                  label = { Text(OfficialSanitizer.priorityLabel(prio), fontSize = 11.5.sp) },
                )
              }
            }

            Text("Audience", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OfficialSanitizer.validAudiences.forEach { aud ->
                FilterChip(
                  selected = audience == aud,
                  onClick = { audience = aud },
                  label = { Text(aud.replace('_', ' '), fontSize = 11.5.sp) },
                )
              }
            }

            OutlinedTextField(
              value = attachmentUrl,
              onValueChange = { attachmentUrl = it },
              label = { Text("Image URL (optional, https://)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = actionUrl,
              onValueChange = { actionUrl = it },
              label = { Text("Action Link URL (optional, https://)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = actionLabel,
              onValueChange = { actionLabel = it },
              label = { Text("Action Button Label (optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = scheduleMinutesInput,
              onValueChange = { scheduleMinutesInput = it.filter { ch -> ch.isDigit() } },
              label = { Text("Schedule delay in minutes (optional)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = isPinned, onCheckedChange = { isPinned = it })
              Text("Pin to top of PD MESSAGES OFFICIAL", fontSize = 13.sp, color = theme.textPrimary)
            }

            if (!session.error.isNullOrBlank()) {
              Text(session.error, fontSize = 12.sp, color = Color(0xFFDC2626))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { showPreview = true },
                enabled = titleInput.isNotBlank() || bodyInput.isNotBlank(),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
              ) {
                Icon(Icons.Default.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Preview", fontSize = 12.5.sp)
              }
              OutlinedButton(
                onClick = {
                  val delayMin = scheduleMinutesInput.toLongOrNull()?.takeIf { it > 0L }
                  val scheduledAt = delayMin?.let { System.currentTimeMillis() + it * 60_000L }
                  onSaveAnnouncement(
                    AdminAnnouncementDraft(
                      id = editingId,
                      title = titleInput,
                      body = bodyInput,
                      category = category,
                      priority = priority,
                      audience = audience,
                      attachmentUrl = attachmentUrl,
                      actionUrl = actionUrl,
                      actionLabel = actionLabel,
                      scheduledAt = scheduledAt,
                      isPinned = isPinned,
                    ),
                    false,
                  ) { clearComposer() }
                },
                enabled = !session.isBusy && titleInput.isNotBlank() && bodyInput.isNotBlank(),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
              ) {
                Icon(
                  if (scheduleMinutesInput.isNotBlank()) Icons.Default.Schedule else Icons.Default.Save,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (scheduleMinutesInput.isNotBlank()) "Schedule" else "Save Draft", fontSize = 12.5.sp)
              }
            }
            Button(
              onClick = {
                onSaveAnnouncement(
                  AdminAnnouncementDraft(
                    id = editingId,
                    title = titleInput,
                    body = bodyInput,
                    category = category,
                    priority = priority,
                    audience = audience,
                    attachmentUrl = attachmentUrl,
                    actionUrl = actionUrl,
                    actionLabel = actionLabel,
                    scheduledAt = null,
                    isPinned = isPinned,
                  ),
                  true,
                ) { clearComposer() }
              },
              enabled = !session.isBusy && titleInput.isNotBlank() && bodyInput.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = PdSuccessGreen),
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_publish_btn"),
            ) {
              Icon(Icons.Default.Publish, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Publish Now", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
        }

        // History list
        val filteredRecords =
          remember(session.records, historyFilter) {
            if (historyFilter == "ALL") session.records
            else session.records.filter { it.status.equals(historyFilter, ignoreCase = true) }
          }

        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "Announcement History (${filteredRecords.size})",
              fontWeight = FontWeight.Bold,
              fontSize = 14.5.sp,
              color = theme.textPrimary,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              (listOf("ALL") + OfficialSanitizer.validStatuses).forEach { status ->
                FilterChip(
                  selected = historyFilter == status,
                  onClick = { historyFilter = status },
                  label = { Text(status, fontSize = 11.sp) },
                )
              }
            }
            if (filteredRecords.isEmpty()) {
              Text(
                text = "No announcements match this filter.",
                fontSize = 12.5.sp,
                color = theme.textSecondary,
              )
            } else {
              filteredRecords.forEachIndexed { idx, rec ->
                AdminRecordRow(
                  record = rec,
                  is24Hour = is24Hour,
                  onEdit = {
                    editingId = rec.id
                    titleInput = rec.title
                    bodyInput = rec.body
                    category = rec.category
                    priority = rec.priority
                    audience = rec.audience
                    attachmentUrl = rec.attachmentUrl
                    actionUrl = rec.actionUrl
                    actionLabel = rec.actionLabel
                    isPinned = rec.isPinned
                  },
                  onPublish = { onStatusAction(rec.id, "publish") },
                  onArchive = { onStatusAction(rec.id, "archive") },
                )
                if (idx < filteredRecords.lastIndex) {
                  HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.6f))
                }
              }
            }
          }
        }
        }
      }
    }
  }

  if (showPreview) {
    AlertDialog(
      onDismissRequest = { showPreview = false },
      title = { Text(OfficialSanitizer.sanitizeText(titleInput, 160).ifBlank { "Untitled" }) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "${OfficialSanitizer.categoryLabel(category)} • ${OfficialSanitizer.priorityLabel(priority)} • $audience",
            fontSize = 11.5.sp,
            color = theme.primary,
          )
          Text(OfficialSanitizer.sanitizeText(bodyInput, 4000))
        }
      },
      confirmButton = {
        TextButton(onClick = { showPreview = false }) { Text("Close") }
      },
    )
  }

  if (showChangePasswordDialog) {
    AlertDialog(
      onDismissRequest = { showChangePasswordDialog = false },
      title = { Text("Change Admin Password") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = currentPwdInput,
            onValueChange = { currentPwdInput = it },
            label = { Text("Current Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
          )
          OutlinedTextField(
            value = newPwdInput,
            onValueChange = { newPwdInput = it },
            label = { Text("New Password (min 8 chars)") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
          )
          OutlinedTextField(
            value = confirmPwdInput,
            onValueChange = { confirmPwdInput = it },
            label = { Text("Confirm New Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
          )
          if (confirmPwdInput.isNotEmpty() && newPwdInput != confirmPwdInput) {
            Text("Passwords do not match.", fontSize = 12.sp, color = Color(0xFFDC2626))
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            onChangePassword(currentPwdInput, newPwdInput) {
              currentPwdInput = ""
              newPwdInput = ""
              confirmPwdInput = ""
              showChangePasswordDialog = false
            }
          },
          enabled =
            currentPwdInput.isNotBlank() &&
              newPwdInput.length >= 8 &&
              newPwdInput == confirmPwdInput,
        ) {
          Text("Update")
        }
      },
      dismissButton = {
        TextButton(onClick = { showChangePasswordDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun AdminStatPill(label: String, value: String, color: Color) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(text = value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = color)
    Text(text = label, fontSize = 11.sp, color = LocalPdTheme.current.textSecondary)
  }
}

@Composable
private fun AdminRecordRow(
  record: AdminAnnouncementRecord,
  is24Hour: Boolean,
  onEdit: () -> Unit,
  onPublish: () -> Unit,
  onArchive: () -> Unit,
) {
  val theme = LocalPdTheme.current
  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = record.title,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        color = theme.textPrimary,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = record.status,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color =
          when (record.status) {
            "PUBLISHED" -> PdSuccessGreen
            "SCHEDULED" -> Color(0xFFF59E0B)
            "FAILED" -> Color(0xFFDC2626)
            else -> theme.textSecondary
          },
      )
    }
    Text(
      text =
        buildString {
          append("Delivered: ${record.deliveredCount} • Read: ${record.readCount}")
          if (record.editHistoryCount > 0) append(" • Edits: ${record.editHistoryCount}")
          val ts = record.publishedAt ?: record.scheduledAt ?: record.updatedAt
          if (ts > 0L) append(" • ${PdDateFormatter.formatConversationTime(ts, is24Hour)}")
        },
      fontSize = 11.5.sp,
      color = theme.textSecondary,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      TextButton(onClick = onEdit, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Edit", fontSize = 12.sp)
      }
      if (record.status != "PUBLISHED") {
        TextButton(onClick = onPublish, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Icon(Icons.Default.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Publish", fontSize = 12.sp)
        }
      }
      if (record.status != "ARCHIVED") {
        TextButton(onClick = onArchive, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Archive", fontSize = 12.sp)
        }
      }
    }
  }
}
