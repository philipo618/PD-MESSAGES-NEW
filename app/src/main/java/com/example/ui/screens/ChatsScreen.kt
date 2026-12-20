package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.domain.AvatarTarget
import com.example.domain.ContactAvatarResolver
import com.example.domain.ConversationCategory
import com.example.domain.ConversationSummary
import com.example.domain.CustomAvatarRecord
import com.example.domain.MessageStatus
import com.example.ui.components.ChristmasHeaderDecoration
import com.example.ui.components.ChristmasInboxFooterAccent
import com.example.ui.components.ContactAvatar
import com.example.ui.components.GroupAvatar
import com.example.ui.components.PdDateFormatter
import com.example.ui.components.rememberIs24HourFormat
import androidx.compose.material.icons.filled.Verified
import androidx.compose.ui.res.painterResource
import com.example.ui.theme.LocalPdFontWeight
import com.example.ui.theme.LocalPdTheme

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
  conversations: List<ConversationSummary>,
  selectedCategory: ConversationCategory,
  searchQuery: String,
  hasSmsPermissions: Boolean,
  isDefaultSmsApp: Boolean,
  customAvatarsByIdentity: Map<String, CustomAvatarRecord> = emptyMap(),
  customAvatarsByPhone: Map<String, CustomAvatarRecord> = emptyMap(),
  onSelectCategory: (ConversationCategory) -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onRequestSmsPermissions: () -> Unit,
  onRequestDefaultSms: () -> Unit,
  onOpenConversation: (ConversationSummary) -> Unit,
  onCustomizeAvatar: (AvatarTarget) -> Unit = {},
  onNewMessage: () -> Unit,
  onTogglePin: (ConversationSummary) -> Unit,
  onToggleMute: (ConversationSummary) -> Unit,
  onMarkReadUnread: (ConversationSummary, Boolean) -> Unit,
  onBlockNumber: (ConversationSummary) -> Unit,
  onDeleteConversation: (ConversationSummary) -> Unit,
  onDeleteConversations: (List<ConversationSummary>) -> Unit = { selected -> selected.forEach(onDeleteConversation) },
  onPinConversations: (List<ConversationSummary>, Boolean) -> Unit = { selected, _ -> selected.forEach(onTogglePin) },
  onMuteConversations: (List<ConversationSummary>, Boolean) -> Unit = { selected, _ -> selected.forEach(onToggleMute) },
  onMarkConversationsReadUnread: (List<ConversationSummary>, Boolean) -> Unit = { selected, read ->
    selected.forEach { onMarkReadUnread(it, read) }
  },
  onOpenScheduledSms: () -> Unit,
  onOpenBlockedNumbers: () -> Unit,
  onOpenSettings: () -> Unit,
  onCreateGroup: () -> Unit = {},
  onOpenMultipleText: () -> Unit = {},
  onOpenGroupInfo: (String) -> Unit = {},
  showUpdateBadge: Boolean = false,
  onOpenUpdate: () -> Unit = {},
  onOpenContacts: () -> Unit = {},
  onOpenThemes: () -> Unit = {},
  onOpenCallSettings: () -> Unit = {},
  onOpenSmsSettings: () -> Unit = {},
  onOpenDialpad: () -> Unit = {},
  officialUnreadCount: Int = 0,
  officialLatestTitle: String = "",
  officialHasMessages: Boolean = false,
  officialLatestTimestamp: Long = 0L,
  officialChannelDisplayName: String = "PD MESSAGES OFFICIAL",
  officialChannelAvatarUrl: String = "",
  onOpenOfficialAnnouncements: () -> Unit = {},
  onDeleteOfficialConversation: () -> Unit = {},
) {
  val theme = LocalPdTheme.current
  val activeFontWeight = LocalPdFontWeight.current.fontWeight
  var isSearchActive by remember { mutableStateOf(false) }
  var showQuickMenu by remember { mutableStateOf(false) }
  var showNavMenu by remember { mutableStateOf(false) }
  var pendingDeleteTarget by remember { mutableStateOf<ConversationSummary?>(null) }
  var confirmDeleteOfficial by remember { mutableStateOf(false) }
  val selectedConversations = remember { mutableStateListOf<ConversationSummary>() }
  var confirmBulkDelete by remember { mutableStateOf(false) }

  BackHandler(enabled = showNavMenu || selectedConversations.isNotEmpty() || isSearchActive) {
    when {
      showNavMenu -> showNavMenu = false
      selectedConversations.isNotEmpty() -> selectedConversations.clear()
      isSearchActive -> {
        isSearchActive = false
        onSearchQueryChange("")
      }
    }
  }

  val totalUnreadThreads = remember(conversations) { conversations.count { it.unreadCount > 0 } }
  val brandTitleText =
    remember(theme.onHeader) {
      buildAnnotatedString {
        withStyle(
          SpanStyle(
            color = Color(0xFFFF385C),
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            fontFamily = FontFamily.SansSerif,
            shadow = Shadow(
              color = Color.Black.copy(alpha = 0.45f),
              offset = Offset(0f, 1.5f),
              blurRadius = 3f,
            ),
          )
        ) {
          append("PD")
        }
        withStyle(
          SpanStyle(
            color = theme.onHeader,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.SansSerif,
          )
        ) {
          append(" MESSAGES")
        }
      }
    }

  val filteredConversations =
    remember(conversations, selectedCategory, searchQuery) {
      val byCategory =
        when (selectedCategory) {
          ConversationCategory.ALL -> conversations
          ConversationCategory.UNREAD -> conversations.filter { it.unreadCount > 0 }
          ConversationCategory.CONTACTS ->
            conversations.filter { it.category == ConversationCategory.CONTACTS }
          ConversationCategory.GROUPS ->
            conversations.filter { it.category == ConversationCategory.GROUPS || it.isGroup }
          ConversationCategory.TRANSACTIONS ->
            conversations.filter { it.category == ConversationCategory.TRANSACTIONS }
        }
      if (searchQuery.isBlank()) byCategory
      else {
        val q = searchQuery.trim().lowercase()
        byCategory.filter {
          it.displayName.lowercase().contains(q) ||
            it.address.lowercase().contains(q) ||
            it.lastMessageBody.lowercase().contains(q) ||
            it.memberSearchIndex.lowercase().contains(q)
        }
      }
    }

  Box(modifier = Modifier.fillMaxSize().background(theme.background)) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Header + Pill Tabs matching Reference Screen A
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .background(Brush.horizontalGradient(listOf(theme.headerStart, theme.headerEnd)))
      ) {
        if (theme.isFestiveChristmas) {
          ChristmasHeaderDecoration(modifier = Modifier.matchParentSize())
        }
        Column(
          modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
          if (isSearchActive) {
            OutlinedTextField(
              value = searchQuery,
              onValueChange = onSearchQueryChange,
              placeholder = {
                Text(
                  text = stringResource(R.string.search_conversations_hint),
                  color = theme.onHeader.copy(alpha = 0.7f),
                  fontSize = 14.sp,
                )
              },
              singleLine = true,
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedTextColor = theme.onHeader,
                  unfocusedTextColor = theme.onHeader,
                  focusedBorderColor = theme.onHeader.copy(alpha = 0.6f),
                  unfocusedBorderColor = theme.onHeader.copy(alpha = 0.35f),
                  cursorColor = theme.onHeader,
                ),
              modifier = Modifier.weight(1f).padding(vertical = 2.dp).testTag("inbox_search_input"),
            )
            IconButton(
              onClick = {
                isSearchActive = false
                onSearchQueryChange("")
              },
              modifier = Modifier.testTag("inbox_search_close"),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close search",
                tint = theme.onHeader,
              )
            }
          } else {
            IconButton(
              onClick = { showNavMenu = true },
              modifier = Modifier.testTag("inbox_drawer_menu_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Menu,
                contentDescription = "Open navigation menu",
                tint = theme.onHeader,
                modifier = Modifier.size(26.dp),
              )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = brandTitleText,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  style =
                    MaterialTheme.typography.titleLarge.copy(
                      fontFamily = FontFamily.SansSerif,
                      fontWeight = FontWeight.ExtraBold,
                      fontSize = 19.sp,
                      letterSpacing = 0.4.sp,
                    ),
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (showUpdateBadge) {
                  Spacer(modifier = Modifier.width(6.dp))
                  HeaderUpdatePulseBadge(
                    onClick = onOpenUpdate,
                    modifier = Modifier.zIndex(1f),
                  )
                }
              }
              Text(
                text = stringResource(R.string.app_tagline_smart),
                color = theme.onHeader.copy(alpha = 0.78f),
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(
              onClick = { isSearchActive = true },
              modifier = Modifier.testTag("inbox_search_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search conversations",
                tint = theme.onHeader,
              )
            }
            Box {
              IconButton(
                onClick = { showQuickMenu = true },
                modifier = Modifier.testTag("inbox_menu_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.MoreVert,
                  contentDescription = "More options",
                  tint = theme.onHeader,
                )
              }
              DropdownMenu(
                expanded = showQuickMenu,
                onDismissRequest = { showQuickMenu = false },
              ) {
                DropdownMenuItem(
                  text = { Text("Create Group") },
                  leadingIcon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
                  onClick = {
                    showQuickMenu = false
                    onCreateGroup()
                  },
                  modifier = Modifier.testTag("menu_create_group"),
                )
                DropdownMenuItem(
                  text = { Text("Multiple Text") },
                  leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null) },
                  onClick = {
                    showQuickMenu = false
                    onOpenMultipleText()
                  },
                  modifier = Modifier.testTag("menu_multiple_text"),
                )
                DropdownMenuItem(
                  text = { Text("Scheduled SMS") },
                  leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null) },
                  onClick = {
                    showQuickMenu = false
                    onOpenScheduledSms()
                  },
                )
                DropdownMenuItem(
                  text = { Text("Blocked Numbers") },
                  leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                  onClick = {
                    showQuickMenu = false
                    onOpenBlockedNumbers()
                  },
                )
                DropdownMenuItem(
                  text = { Text("App Updates") },
                  leadingIcon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                  onClick = {
                    showQuickMenu = false
                    onOpenUpdate()
                  },
                  modifier = Modifier.testTag("menu_app_updates"),
                )
                DropdownMenuItem(
                  text = { Text("Settings") },
                  leadingIcon = { Icon(Icons.Default.Security, contentDescription = null) },
                  onClick = {
                    showQuickMenu = false
                    onOpenSettings()
                  },
                )
              }
            }
          }
        }

        // Sleek rounded pill track housing all 5 conversation categories
        Surface(
          shape = RoundedCornerShape(50),
          color = theme.onHeader.copy(alpha = if (theme.isDark) 0.10f else 0.18f),
          modifier =
            Modifier.fillMaxWidth()
              .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp)
              .border(1.dp, theme.onHeader.copy(alpha = 0.14f), RoundedCornerShape(50)),
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ConversationCategory.entries.forEach { cat ->
              val selected = selectedCategory == cat
              val label =
                if (cat == ConversationCategory.UNREAD && totalUnreadThreads > 0) {
                  "Unread ($totalUnreadThreads)"
                } else {
                  cat.label
                }
              val chipBackground =
                when {
                  selected && theme.isDark ->
                    Brush.horizontalGradient(listOf(theme.primary, theme.secondary))
                  selected -> Brush.horizontalGradient(listOf(theme.onHeader, theme.onHeader))
                  else -> Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
              Box(
                modifier =
                  Modifier.clip(RoundedCornerShape(50))
                    .background(chipBackground)
                    .clickable { onSelectCategory(cat) }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("category_tab_${cat.id}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = label,
                  color =
                    when {
                      selected && theme.isDark -> Color.White
                      selected && theme.onHeader.luminance() < 0.5f -> Color.White
                      selected -> theme.primary
                      else -> theme.onHeader.copy(alpha = 0.88f)
                    },
                  fontFamily = FontFamily.SansSerif,
                  fontSize = 12.5.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                )
              }
            }
          }
        }
        }
      }

      // Contextual Permission / Default SMS Banners
      AnimatedVisibility(visible = !hasSmsPermissions) {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.primary.copy(alpha = 0.1f)),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text(
              text = "Grant SMS Permission to Load Your Messages",
              fontWeight = FontWeight.Bold,
              color = theme.textPrimary,
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                "PD MESSAGES needs SMS access to read your device's real SMS inbox and send messages through your SIM card.",
              color = theme.textSecondary,
              style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
              onClick = onRequestSmsPermissions,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.testTag("grant_sms_permission_button"),
            ) {
              Text("Allow SMS Access", color = Color.White)
            }
          }
        }
      }

      AnimatedVisibility(visible = hasSmsPermissions && !isDefaultSmsApp) {
        Card(
          colors = CardDefaults.cardColors(containerColor = theme.surface),
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 8.dp)
              .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Sms,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.default_sms_banner_title),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = theme.textPrimary,
              )
              Text(
                text = stringResource(R.string.default_sms_banner_desc),
                fontSize = 11.sp,
                color = theme.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
              onClick = onRequestDefaultSms,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.testTag("set_default_sms_button"),
            ) {
              Text("Set Default", fontSize = 12.sp, color = theme.primary)
            }
          }
        }
      }

      // Official chat appears ONLY when an announcement has arrived (never fixed on fresh install).
      if (officialHasMessages && searchQuery.isBlank() && selectedCategory == ConversationCategory.ALL) {
        val officialDisplayTitle = officialChannelDisplayName.ifBlank { "PD MESSAGES OFFICIAL" }
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(14.dp),
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 6.dp)
              .border(1.dp, theme.primary.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
              .combinedClickable(
                onClick = onOpenOfficialAnnouncements,
                onLongClick = { confirmDeleteOfficial = true },
              )
              .testTag("inbox_official_channel_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (officialChannelAvatarUrl.isNotBlank()) {
              coil.compose.AsyncImage(
                model = officialChannelAvatarUrl,
                contentDescription = officialDisplayTitle,
                placeholder = painterResource(id = R.drawable.pd_messages_logo),
                error = painterResource(id = R.drawable.pd_messages_logo),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(CircleShape),
              )
            } else {
              androidx.compose.foundation.Image(
                painter = painterResource(id = R.drawable.pd_messages_logo),
                contentDescription = officialDisplayTitle,
                modifier = Modifier.size(44.dp).clip(CircleShape),
              )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = officialDisplayTitle,
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.5.sp,
                  color = theme.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Icon(
                  imageVector = Icons.Default.Verified,
                  contentDescription = "Verified official channel",
                  tint = theme.primary,
                  modifier = Modifier.size(15.dp),
                )
              }
              Text(
                text = officialLatestTitle,
                fontSize = 12.5.sp,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
              if (officialLatestTimestamp > 0L) {
                Text(
                  text = PdDateFormatter.formatConversationTime(officialLatestTimestamp, rememberIs24HourFormat()),
                  fontSize = 11.sp,
                  color = if (officialUnreadCount > 0) theme.primary else theme.textSecondary,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (officialUnreadCount > 0) {
                  Box(
                    modifier =
                      Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                        .clip(CircleShape)
                        .background(theme.primary)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = officialUnreadCount.toString(),
                      color = Color.White,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
                IconButton(
                  onClick = { confirmDeleteOfficial = true },
                  modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("inbox_official_delete_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete official conversation from this device",
                    tint = theme.textSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }

      if (confirmDeleteOfficial) {
        AlertDialog(
          onDismissRequest = { confirmDeleteOfficial = false },
          title = { Text("Delete official chat?") },
          text = {
            Text(
              "Removes these official messages from your inbox on this device. They will not reappear unless a new announcement is sent later."
            )
          },
          confirmButton = {
            TextButton(
              onClick = {
                confirmDeleteOfficial = false
                onDeleteOfficialConversation()
              },
              colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626)),
            ) {
              Text("Delete")
            }
          },
          dismissButton = {
            TextButton(onClick = { confirmDeleteOfficial = false }) { Text("Cancel") }
          },
        )
      }

      // Conversation List or Empty State
      if (filteredConversations.isEmpty()) {
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
              modifier =
                Modifier.size(72.dp)
                  .clip(CircleShape)
                  .background(theme.primary.copy(alpha = 0.1f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.Sms,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(34.dp),
              )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
              text =
                if (searchQuery.isNotBlank()) "No matching messages"
                else stringResource(R.string.empty_inbox_title),
              style = MaterialTheme.typography.titleMedium,
              color = theme.textPrimary,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text =
                if (searchQuery.isNotBlank()) "Try searching a different contact name, phone number, or keyword."
                else stringResource(R.string.empty_inbox_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = theme.textSecondary,
              textAlign = TextAlign.Center,
            )
            if (searchQuery.isBlank()) {
              Spacer(modifier = Modifier.height(16.dp))
              Button(
                onClick = onNewMessage,
                colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
                modifier = Modifier.testTag("empty_start_sms_button"),
              ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Start New SMS", color = Color.White)
              }
            }
          }
        }
      } else {
        if (selectedConversations.isNotEmpty()) {
          val allSelected =
            filteredConversations.isNotEmpty() &&
              selectedConversations.size >= filteredConversations.size
          val shouldPinAll = selectedConversations.any { !it.isPinned }
          val shouldMuteAll = selectedConversations.any { !it.isMuted }
          val hasSmsSelected = selectedConversations.any { it.groupId.isNullOrBlank() }
          val shouldMarkRead = selectedConversations.any { it.unreadCount > 0 }

          Surface(
            color = theme.surface,
            tonalElevation = 3.dp,
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp))
                .testTag("chat_selection_toolbar"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  "${selectedConversations.size} selected",
                  color = theme.textPrimary,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                IconButton(
                  onClick = {
                    selectedConversations.clear()
                    if (!allSelected) selectedConversations.addAll(filteredConversations)
                  },
                  modifier = Modifier.testTag("chat_select_all_btn"),
                ) {
                  Icon(
                    imageVector = Icons.Default.SelectAll,
                    contentDescription = if (allSelected) "Deselect all chats" else "Select all chats",
                    tint = theme.primary,
                  )
                }
                TextButton(
                  onClick = { selectedConversations.clear() },
                  modifier = Modifier.testTag("chat_selection_cancel_btn"),
                ) { Text("Cancel") }
              }
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TextButton(
                  onClick = {
                    val snapshot = selectedConversations.toList()
                    onPinConversations(snapshot, shouldPinAll)
                    selectedConversations.clear()
                  },
                  modifier = Modifier.testTag("chat_bulk_pin_btn"),
                ) {
                  Icon(Icons.Default.PushPin, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(if (shouldPinAll) "Pin" else "Unpin", color = theme.primary, fontSize = 12.5.sp)
                }
                TextButton(
                  onClick = {
                    val snapshot = selectedConversations.toList()
                    onMuteConversations(snapshot, shouldMuteAll)
                    selectedConversations.clear()
                  },
                  modifier = Modifier.testTag("chat_bulk_mute_btn"),
                ) {
                  Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, tint = theme.primary, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(if (shouldMuteAll) "Mute" else "Unmute", color = theme.primary, fontSize = 12.5.sp)
                }
                if (isDefaultSmsApp && hasSmsSelected) {
                  TextButton(
                    onClick = {
                      val snapshot = selectedConversations.toList()
                      onMarkConversationsReadUnread(snapshot, shouldMarkRead)
                      selectedConversations.clear()
                    },
                    modifier = Modifier.testTag("chat_bulk_read_btn"),
                  ) {
                    Icon(
                      if (shouldMarkRead) Icons.Default.MarkChatRead else Icons.Default.MarkChatUnread,
                      contentDescription = null,
                      tint = theme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                      if (shouldMarkRead) "Mark Read" else "Mark Unread",
                      color = theme.primary,
                      fontSize = 12.5.sp,
                    )
                  }
                }
                TextButton(
                  onClick = { confirmBulkDelete = true },
                  modifier = Modifier.testTag("chat_bulk_delete_btn"),
                ) {
                  Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Delete", color = Color(0xFFDC2626), fontSize = 12.5.sp)
                }
              }
            }
          }
        }
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(bottom = 88.dp),
        ) {
          items(
            items = filteredConversations,
            key = { it.groupId ?: "${it.threadId}_${it.address}" },
          ) { convo ->
            var showItemMenu by remember { mutableStateOf(false) }
            val isNamedGroup = !convo.groupId.isNullOrBlank()
            val identityKey =
              remember(convo.contactId, convo.contactLookupKey, convo.address) {
                ContactAvatarResolver.buildIdentityKey(
                  contactId = convo.contactId,
                  lookupKey = convo.contactLookupKey,
                  address = convo.address,
                )
              }
            val customRecord =
              remember(customAvatarsByIdentity, customAvatarsByPhone, identityKey, convo.address) {
                ContactAvatarResolver.findMatchingRecord(
                  records = customAvatarsByIdentity,
                  recordsByPhone = customAvatarsByPhone,
                  identityKey = identityKey,
                  address = convo.address,
                )
              }
            val avatarTarget =
              remember(convo, identityKey) {
                AvatarTarget(
                  address = convo.address,
                  displayName = convo.displayName,
                  isSavedContact = convo.isSavedContact,
                  contactId = convo.contactId,
                  contactLookupKey = convo.contactLookupKey,
                  devicePhotoUri = convo.contactPhotoUri,
                )
              }
            Box {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .combinedClickable(
                      onClick = {
                        if (selectedConversations.isNotEmpty()) {
                          if (selectedConversations.contains(convo)) selectedConversations.remove(convo)
                          else selectedConversations.add(convo)
                        } else onOpenConversation(convo)
                      },
                      onLongClick = {
                        if (selectedConversations.contains(convo)) selectedConversations.remove(convo)
                        else selectedConversations.add(convo)
                      },
                    )
                    .background(
                      if (selectedConversations.contains(convo)) theme.primary.copy(alpha = 0.10f)
                      else Color.Transparent
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag(
                      if (isNamedGroup) "conversation_group_${convo.groupId}"
                      else "conversation_item_${convo.threadId}"
                    ),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (selectedConversations.isNotEmpty()) {
                  val isRowSelected = selectedConversations.contains(convo)
                  if (isRowSelected) {
                    Icon(
                      imageVector = Icons.Default.CheckCircle,
                      contentDescription = "Selected conversation",
                      tint = theme.primary,
                      modifier = Modifier.padding(end = 10.dp).size(22.dp),
                    )
                  } else {
                    Box(
                      modifier =
                        Modifier.padding(end = 10.dp)
                          .size(22.dp)
                          .clip(CircleShape)
                          .border(1.5.dp, theme.textSecondary.copy(alpha = 0.5f), CircleShape)
                    )
                  }
                }
                if (isNamedGroup) {
                  GroupAvatar(
                    groupName = convo.displayName,
                    avatarPath = convo.groupAvatarPath,
                    size = 52.dp,
                    onClick = { onOpenGroupInfo(convo.groupId) },
                    modifier = Modifier.testTag("conversation_group_avatar_${convo.groupId}"),
                  )
                } else {
                  ContactAvatar(
                    displayName = convo.displayName,
                    photoUri = convo.contactPhotoUri,
                    size = 52.dp,
                    address = convo.address,
                    isSavedContact = convo.isSavedContact,
                    contactId = convo.contactId,
                    contactLookupKey = convo.contactLookupKey,
                    customAvatarRecord = customRecord,
                    onAvatarClick = { onCustomizeAvatar(avatarTarget) },
                    onAvatarLongClick = { onCustomizeAvatar(avatarTarget) },
                    modifier = Modifier.testTag("conversation_avatar_${convo.threadId}"),
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = convo.displayName,
                      color = theme.textPrimary,
                      fontWeight = if (convo.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                      fontSize = 15.5.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isNamedGroup && convo.groupMemberCount > 0) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Box(
                        modifier =
                          Modifier.clip(RoundedCornerShape(8.dp))
                            .background(theme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                      ) {
                        Text(
                          text =
                            "${convo.groupMemberCount} • ${if (convo.groupDeliveryMode?.id == "GROUP_MMS") "MMS" else "SMS"}",
                          color = theme.primary,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.SemiBold,
                          maxLines = 1,
                        )
                      }
                    }
                    if (convo.isPinned) {
                      Spacer(modifier = Modifier.width(4.dp))
                      Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Pinned",
                        tint = theme.primary,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                    if (convo.isMuted) {
                      Spacer(modifier = Modifier.width(4.dp))
                      Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Muted",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(3.dp))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (convo.lastMessageIsOutgoing) {
                      when (convo.lastMessageStatus) {
                        MessageStatus.DELIVERED -> {
                          Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = "Delivered",
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(14.dp),
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                        }
                        MessageStatus.SENT,
                        MessageStatus.UNCONFIRMED -> {
                          Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Sent",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(13.dp),
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                        }
                        MessageStatus.FAILED -> {
                          Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Failed",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(14.dp),
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                        }
                        MessageStatus.QUEUED,
                        MessageStatus.SENDING,
                        MessageStatus.PENDING -> {
                          Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Pending",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(13.dp),
                          )
                          Spacer(modifier = Modifier.width(4.dp))
                        }
                        MessageStatus.RECEIVED -> {}
                      }
                    }
                    Text(
                      text = convo.lastMessageBody,
                      color =
                        if (convo.unreadCount > 0) theme.textPrimary
                        else theme.textSecondary,
                      fontWeight = if (convo.unreadCount > 0) FontWeight.SemiBold else activeFontWeight,
                      fontSize = 13.5.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                  val is24Hour = rememberIs24HourFormat()
                  Text(
                    text = PdDateFormatter.formatConversationTime(convo.lastMessageTimestamp, is24Hour),
                    color = if (convo.unreadCount > 0) theme.primary else theme.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (convo.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (convo.unreadCount > 0) {
                      Box(
                        modifier =
                          Modifier.size(22.dp).clip(CircleShape).background(theme.primary),
                        contentAlignment = Alignment.Center,
                      ) {
                        Text(
                          text = if (convo.unreadCount > 99) "99+" else convo.unreadCount.toString(),
                          color = Color.White,
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold,
                        )
                      }
                    }
                    if (selectedConversations.isEmpty()) {
                      IconButton(
                        onClick = { showItemMenu = true },
                        modifier = Modifier.testTag("chat_item_menu_${convo.groupId ?: convo.threadId}"),
                      ) {
                        Icon(
                          imageVector = Icons.Default.MoreVert,
                          contentDescription = "Conversation actions",
                          tint = theme.textSecondary,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    } else if (convo.unreadCount <= 0) {
                      Spacer(modifier = Modifier.height(22.dp))
                    }
                  }
                }
              }

              DropdownMenu(
                expanded = showItemMenu,
                onDismissRequest = { showItemMenu = false },
              ) {
                DropdownMenuItem(
                  text = { Text(if (convo.isPinned) "Unpin conversation" else "Pin conversation") },
                  leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                  onClick = {
                    showItemMenu = false
                    onTogglePin(convo)
                  },
                )
                DropdownMenuItem(
                  text = { Text(if (convo.isMuted) "Unmute notifications" else "Mute notifications") },
                  leadingIcon = { Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null) },
                  onClick = {
                    showItemMenu = false
                    onToggleMute(convo)
                  },
                )
                if (isNamedGroup) {
                  DropdownMenuItem(
                    text = { Text("Group info & members") },
                    leadingIcon = { Icon(Icons.Default.Group, contentDescription = null) },
                    onClick = {
                      showItemMenu = false
                      onOpenGroupInfo(convo.groupId)
                    },
                  )
                } else {
                  if (isDefaultSmsApp) {
                    val markRead = convo.unreadCount > 0
                    DropdownMenuItem(
                      text = { Text(if (markRead) "Mark as read" else "Mark as unread") },
                      leadingIcon = {
                        Icon(
                          if (markRead) Icons.Default.MarkChatRead else Icons.Default.MarkChatUnread,
                          contentDescription = null,
                        )
                      },
                      onClick = {
                        showItemMenu = false
                        onMarkReadUnread(convo, markRead)
                      },
                    )
                  }
                  DropdownMenuItem(
                    text = { Text("Change contact avatar") },
                    leadingIcon = { Icon(Icons.Default.AccountCircle, contentDescription = null) },
                    onClick = {
                      showItemMenu = false
                      onCustomizeAvatar(avatarTarget)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Block ${convo.displayName}") },
                    leadingIcon = { Icon(Icons.Default.Block, contentDescription = null) },
                    onClick = {
                      showItemMenu = false
                      onBlockNumber(convo)
                    },
                  )
                }
                DropdownMenuItem(
                  text = {
                    Text(
                      if (isNamedGroup) "Delete group" else "Delete conversation",
                      color = Color(0xFFDC2626),
                    )
                  },
                  leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFDC2626))
                  },
                  onClick = {
                    showItemMenu = false
                    pendingDeleteTarget = convo
                  },
                )
              }
            }
            HorizontalDivider(
              modifier = Modifier.padding(start = 80.dp, end = 16.dp),
              color = theme.cardBorder.copy(alpha = 0.55f),
            )
          }
        }
      }
    }

    if (theme.isFestiveChristmas) {
      ChristmasInboxFooterAccent(
        modifier = Modifier.align(Alignment.BottomCenter)
      )
    }

    // Floating Action Button matching Reference Screen 1
    FloatingActionButton(
      onClick = onNewMessage,
      containerColor = theme.primary,
      contentColor = Color.White,
      shape = CircleShape,
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(end = 18.dp, bottom = 18.dp)
          .testTag("compose_fab"),
    ) {
      Icon(
        imageVector = Icons.Default.Edit,
        contentDescription = "New message",
      )
    }
  }

  if (confirmBulkDelete) {
    AlertDialog(
      onDismissRequest = { confirmBulkDelete = false },
      title = { Text("Delete selected conversations?") },
      text = { Text("This will delete ${selectedConversations.size} selected conversations and their messages from the SMS database when PD MESSAGES is the default SMS app.") },
      confirmButton = {
        TextButton(
          onClick = {
            val snapshot = selectedConversations.toList()
            selectedConversations.clear()
            confirmBulkDelete = false
            onDeleteConversations(snapshot)
          },
          modifier = Modifier.testTag("confirm_bulk_delete_chats_btn"),
        ) { Text("Delete", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold) }
      },
      dismissButton = {
        TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") }
      },
    )
  }

  pendingDeleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeleteTarget = null },
      title = { Text("Delete conversation?") },
      text = {
        Text(
          "Delete messages with ${target.displayName} (${target.address})? " +
            if (!isDefaultSmsApp) {
              "Note: Android only allows deleting system SMS records when PD MESSAGES is your Default SMS App."
            } else {
              "This permanently removes the SMS thread from your device."
            }
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteConversation(target)
            pendingDeleteTarget = null
          },
          modifier = Modifier.testTag("confirm_delete_conversation_button"),
        ) {
          Text("Delete", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteTarget = null }) { Text("Cancel") }
      },
    )
  }

  if (showNavMenu) {
    val navSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showNavMenu = false },
      sheetState = navSheetState,
      containerColor = theme.surface,
      contentColor = theme.textPrimary,
      modifier = Modifier.testTag("inbox_navigation_menu"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = brandTitleText,
          fontFamily = FontFamily.SansSerif,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          text = "Quick Navigation",
          fontFamily = FontFamily.SansSerif,
          fontSize = 12.sp,
          color = theme.textSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.65f))
        InboxNavMenuRow(
          icon = Icons.Default.Dialpad,
          label = "Phone Dialpad",
          tag = "nav_menu_dialpad",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenDialpad()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Group,
          label = "Contacts",
          tag = "nav_menu_contacts",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenContacts()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Palette,
          label = "Themes",
          tag = "nav_menu_themes",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenThemes()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Call,
          label = "Call Interface Settings",
          tag = "nav_menu_call_settings",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenCallSettings()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Sms,
          label = "SMS & SIM Settings",
          tag = "nav_menu_sms_settings",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenSmsSettings()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.GroupAdd,
          label = "Create Group",
          tag = "nav_menu_create_group",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onCreateGroup()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Campaign,
          label = "Multiple Text",
          tag = "nav_menu_multiple_text",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenMultipleText()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Schedule,
          label = "Scheduled SMS",
          tag = "nav_menu_scheduled_sms",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenScheduledSms()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Block,
          label = "Blocked Numbers",
          tag = "nav_menu_blocked",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenBlockedNumbers()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.SystemUpdate,
          label = "App Updates",
          tag = "nav_menu_updates",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenUpdate()
          },
        )
        InboxNavMenuRow(
          icon = Icons.Default.Settings,
          label = "Settings",
          tag = "nav_menu_settings",
          textColor = theme.textPrimary,
          iconTint = theme.primary,
          onClick = {
            showNavMenu = false
            onOpenSettings()
          },
        )
        Spacer(modifier = Modifier.height(14.dp))
      }
    }
  }
}

@Composable
private fun InboxNavMenuRow(
  icon: ImageVector,
  label: String,
  tag: String,
  textColor: Color,
  iconTint: Color,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .defaultMinSize(minHeight = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 10.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Text(
      text = label,
      color = textColor,
      fontFamily = FontFamily.SansSerif,
      fontSize = 15.sp,
      fontWeight = FontWeight.Medium,
    )
  }
}

@Composable
private fun HeaderUpdatePulseBadge(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "update_pulse")
  val pulseScale by infiniteTransition.animateFloat(
    initialValue = 0.85f,
    targetValue = 1.25f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "pulse_scale",
  )

  Box(
    modifier =
      modifier
        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick)
        .semantics(mergeDescendants = true) {
          contentDescription = "Update available. Tap to open Application Update."
        }
        .padding(horizontal = 2.dp, vertical = 6.dp)
        .testTag("header_update_pill"),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier
          .clip(RoundedCornerShape(50))
          .background(Color(0xFF15803D))
          .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(50))
          .padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(
        modifier = Modifier.size(14.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier.size(12.dp)
              .scale(pulseScale)
              .clip(CircleShape)
              .background(Color(0xFF86EFAC).copy(alpha = 0.55f))
        )
        Box(
          modifier =
            Modifier.size(7.dp)
              .clip(CircleShape)
              .background(Color(0xFFDCFCE7))
        )
      }
      Text(
        text = "UPDATE",
        color = Color.White,
        fontSize = 10.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.4.sp,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}
