package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.SimCardInfo
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdTheme

private data class SettingsEntry(
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val iconBg: Color,
  val tag: String,
  val onClick: () -> Unit,
)

@Composable
fun SettingsScreen(
  isDefaultSmsApp: Boolean,
  activeSims: List<SimCardInfo>,
  appLockEnabled: Boolean,
  activeThemeName: String,
  appVersionName: String? = null,
  hasUpdateAvailable: Boolean = false,
  latestUpdateVersion: String? = null,
  onOpenAppLockSetup: () -> Unit,
  onOpenThemes: () -> Unit,
  onOpenCustomization: () -> Unit,
  onOpenNotifications: () -> Unit,
  onOpenCallSettings: () -> Unit = {},
  onOpenSmsSettings: () -> Unit,
  onOpenBackupRestore: () -> Unit,
  onOpenBlockedNumbers: () -> Unit,
  onOpenScheduledSms: () -> Unit,
  onOpenUpdates: () -> Unit = {},
  onOpenAbout: () -> Unit,
  onOpenHelp: () -> Unit,
  onOpenOfficialFeedback: () -> Unit = {},
  onOpenAdminCenter: () -> Unit = {},
) {
  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val resolvedVersion =
    remember(appVersionName, context) {
      appVersionName?.takeIf { it.isNotBlank() }
        ?: runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
              context.packageName,
              PackageManager.PackageInfoFlags.of(0L),
            )
          } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
          }.versionName
        }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: com.example.BuildConfig.VERSION_NAME
    }
  var isSearching by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }

  val entries =
    listOf(
      SettingsEntry(
        title = "Account & Privacy",
        subtitle = if (appLockEnabled) "App Lock PIN & Biometrics Active" else "Set App Lock PIN & Security",
        icon = Icons.Default.Lock,
        iconBg = Color(0xFF2563EB),
        tag = "settings_privacy",
        onClick = onOpenAppLockSetup,
      ),
      SettingsEntry(
        title = "Themes & Appearance",
        subtitle = "Active theme: $activeThemeName",
        icon = Icons.Default.Palette,
        iconBg = Color(0xFF7C3AED),
        tag = "settings_themes",
        onClick = onOpenThemes,
      ),
      SettingsEntry(
        title = "Chat Customization",
        subtitle = "Avatars, bubbles, font style & wallpaper",
        icon = Icons.Default.Tune,
        iconBg = Color(0xFF0891B2),
        tag = "settings_customization",
        onClick = onOpenCustomization,
      ),
      SettingsEntry(
        title = "Notifications & Edge Lighting",
        subtitle = "Channels, previews, vibration, tones & edge glow",
        icon = Icons.Default.Notifications,
        iconBg = Color(0xFFF59E0B),
        tag = "settings_notifications",
        onClick = onOpenNotifications,
      ),
      SettingsEntry(
        title = "PD MESSAGES Call Interface",
        subtitle = "SIM calling screen, card style, proximity & call edge glow",
        icon = Icons.Default.Call,
        iconBg = Color(0xFF0EA5E9),
        tag = "settings_call_interface",
        onClick = onOpenCallSettings,
      ),
      SettingsEntry(
        title = "SMS Settings",
        subtitle =
          if (isDefaultSmsApp) "Default SMS App • SIM & Delivery Reports"
          else "Tap to set Default SMS App & SIM options",
        icon = Icons.Default.Sms,
        iconBg = Color(0xFF16A34A),
        tag = "settings_sms",
        onClick = onOpenSmsSettings,
      ),
      SettingsEntry(
        title = "Scheduled Messages",
        subtitle = "Schedule & manage upcoming SMS",
        icon = Icons.Default.Schedule,
        iconBg = Color(0xFF0284C7),
        tag = "settings_scheduled",
        onClick = onOpenScheduledSms,
      ),
      SettingsEntry(
        title = "Backup & Restore",
        subtitle = "Passphrase-encrypted local backup",
        icon = Icons.Default.Backup,
        iconBg = Color(0xFF0D9488),
        tag = "settings_backup",
        onClick = onOpenBackupRestore,
      ),
      SettingsEntry(
        title = "Blocked Numbers",
        subtitle = "Local spam filtering & blocked list",
        icon = Icons.Default.Block,
        iconBg = Color(0xFFDC2626),
        tag = "settings_blocked",
        onClick = onOpenBlockedNumbers,
      ),
      SettingsEntry(
        title = "App Updates",
        subtitle =
          if (hasUpdateAvailable && !latestUpdateVersion.isNullOrBlank())
            "Update available: v$latestUpdateVersion (Tap to download)"
          else "Check GitHub Releases for new PD MESSAGES versions",
        icon = Icons.Default.SystemUpdate,
        iconBg = Color(0xFF16A34A),
        tag = "settings_updates",
        onClick = onOpenUpdates,
      ),
      SettingsEntry(
        title = "About PD MESSAGES",
        subtitle = "Version $resolvedVersion • Developer: Philipo Dickson",
        icon = Icons.Default.Info,
        iconBg = Color(0xFF4F46E5),
        tag = "settings_about",
        onClick = onOpenAbout,
      ),
      SettingsEntry(
        title = "Help & Support",
        subtitle = "SMS reply protocol, SIM & MMS info",
        icon = Icons.AutoMirrored.Filled.HelpOutline,
        iconBg = Color(0xFF475569),
        tag = "settings_help",
        onClick = onOpenHelp,
      ),
      SettingsEntry(
        title = "PD Official & Feedback",
        subtitle = "Official announcements, reactions & send feedback",
        icon = Icons.Default.Feedback,
        iconBg = Color(0xFF0284C7),
        tag = "settings_official_feedback",
        onClick = onOpenOfficialFeedback,
      ),
      SettingsEntry(
        title = "Admin Center",
        subtitle = "Owner-only PD Official Communication Center",
        icon = Icons.Default.AdminPanelSettings,
        iconBg = Color(0xFF334155),
        tag = "settings_admin_center",
        onClick = onOpenAdminCenter,
      ),
    )

  val visibleEntries =
    remember(entries, query) {
      if (query.isBlank()) entries
      else {
        val q = query.trim().lowercase()
        entries.filter {
          it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
      }
    }

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Settings",
      actions = {
        IconButton(
          onClick = {
            isSearching = !isSearching
            if (!isSearching) query = ""
          },
          modifier = Modifier.testTag("settings_search_toggle"),
        ) {
          Icon(
            imageVector = if (isSearching) Icons.Default.Close else Icons.Default.Search,
            contentDescription = "Search settings",
            tint = theme.onHeader,
          )
        }
      },
      bottomContent =
        if (isSearching) {
          {
            OutlinedTextField(
              value = query,
              onValueChange = { query = it },
              placeholder = { Text("Search settings…", color = theme.onHeader.copy(alpha = 0.7f)) },
              singleLine = true,
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedTextColor = theme.onHeader,
                  unfocusedTextColor = theme.onHeader,
                  focusedBorderColor = theme.onHeader.copy(alpha = 0.6f),
                  unfocusedBorderColor = theme.onHeader.copy(alpha = 0.35f),
                ),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            )
          }
        } else null,
    )

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Top Identity Card matching Reference Screen 7
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Image(
            painter = painterResource(id = R.drawable.pd_messages_logo),
            contentDescription = "PD MESSAGES Logo",
            modifier = Modifier.size(52.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "PD MESSAGES",
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = theme.textPrimary,
            )
            Text(
              text =
                when {
                  activeSims.isEmpty() -> "No active SIM detected"
                  activeSims.size == 1 -> activeSims.first().shortLabel
                  else -> "${activeSims.size} SIM cards active"
                } + if (isDefaultSmsApp) " • Default SMS" else " • Not Default SMS",
              fontSize = 12.5.sp,
              color = theme.textSecondary,
            )
          }
        }
      }

      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column {
          visibleEntries.forEachIndexed { idx, item ->
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable(onClick = item.onClick)
                  .padding(horizontal = 14.dp, vertical = 13.dp)
                  .testTag(item.tag),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(item.iconBg),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = item.icon,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(20.dp),
                )
              }
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = item.title,
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 15.sp,
                  color = theme.textPrimary,
                )
                Text(
                  text = item.subtitle,
                  fontSize = 12.sp,
                  color = theme.textSecondary,
                )
              }
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = theme.textSecondary,
              )
            }
            if (idx < visibleEntries.lastIndex) {
              HorizontalDivider(
                modifier = Modifier.padding(start = 66.dp, end = 14.dp),
                color = theme.cardBorder.copy(alpha = 0.6f),
              )
            }
          }
        }
      }
    }
  }
}
