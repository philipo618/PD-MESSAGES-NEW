package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdDangerRed
import com.example.ui.theme.PdSuccessGreen
import com.example.update.ReleaseAssetMapper
import com.example.update.UpdateStatus
import com.example.update.UpdateUiState
import java.io.File

@Composable
fun UpdateScreen(
  updateState: UpdateUiState,
  onBack: () -> Unit,
  onCheckNow: () -> Unit,
  onStartDownload: () -> Unit,
  onCancelDownload: () -> Unit,
  onInstallApk: (File) -> Unit,
  onLater: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val theme = LocalPdTheme.current
  val release = updateState.availableRelease
  val status = updateState.status

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "Application Update",
      onBack = onBack,
      actions = {
        IconButton(
          onClick = onCheckNow,
          enabled =
            status !is UpdateStatus.Checking &&
              status !is UpdateStatus.Downloading &&
              status !is UpdateStatus.Verifying,
          modifier = Modifier.testTag("update_refresh_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "Check for updates",
            tint = theme.onHeader,
          )
        }
      },
    )

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Hero App Card matching mockup
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Image(
          painter = painterResource(id = R.drawable.pd_messages_logo),
          contentDescription = "PD MESSAGES",
          modifier = Modifier.size(66.dp).clip(RoundedCornerShape(16.dp)),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = "PD MESSAGES",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
              color = theme.textPrimary,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
              modifier = Modifier.size(20.dp).clip(CircleShape).background(PdSuccessGreen),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Verified release channel",
                tint = Color.White,
                modifier = Modifier.size(13.dp),
              )
            }
          }
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "Better. Faster. Smarter.",
            color = theme.primary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.5.sp,
          )
        }
      }

      // Version Comparison Cards (Installed Version vs Latest Version)
      val latestLabel =
        when {
          release != null -> release.versionDisplay
          status is UpdateStatus.UpToDate -> updateState.installedVersion
          else -> "—"
        }
      val hasNewer = release != null

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        VersionCard(
          label = "Installed Version",
          versionText = updateState.installedVersion,
          versionColor = theme.textPrimary,
          modifier = Modifier.weight(1f).testTag("installed_version_card"),
        )
        VersionCard(
          label = "Latest Version",
          versionText = latestLabel,
          versionColor = if (hasNewer) PdSuccessGreen else theme.primary,
          modifier = Modifier.weight(1f).testTag("latest_version_card"),
        )
      }

      if (release != null) {
        // Release Date Card
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier.size(38.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(theme.primary.copy(alpha = 0.10f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                tint = theme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text("Release Date", fontSize = 12.sp, color = theme.textSecondary)
              Text(
                text = release.formattedReleaseDate,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
              )
            }
          }
        }

        // What's New Card
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "What's New?",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = theme.textPrimary,
            )
            release.changelogBullets.forEach { bullet ->
              Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(
                  imageVector = Icons.Default.Star,
                  contentDescription = null,
                  tint = PdSuccessGreen,
                  modifier = Modifier.padding(top = 2.dp).size(17.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                  text = bullet,
                  color = theme.textPrimary,
                  fontSize = 14.sp,
                  lineHeight = 20.sp,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }

        // APK Size Row
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Download,
              contentDescription = null,
              tint = theme.primary,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "APK Size: ${ReleaseAssetMapper.formatFileSize(release.apkSizeBytes)}",
              fontWeight = FontWeight.SemiBold,
              color = theme.textPrimary,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = release.apkAssetName,
              fontSize = 11.sp,
              color = theme.textSecondary,
              maxLines = 1,
            )
          }
        }
      } else {
        // Idle / Checking / Up-to-date / No published GitHub Release yet card
        Surface(
          color = theme.surface,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            when (status) {
              is UpdateStatus.Checking -> {
                CircularProgressIndicator(color = theme.primary, modifier = Modifier.size(30.dp))
                Text(
                  "Checking GitHub Releases for updates…",
                  fontWeight = FontWeight.SemiBold,
                  color = theme.textPrimary,
                )
              }
              is UpdateStatus.UpToDate -> {
                Icon(
                  imageVector = Icons.Default.Verified,
                  contentDescription = null,
                  tint = PdSuccessGreen,
                  modifier = Modifier.size(34.dp),
                )
                Text(
                  "You are up to date",
                  fontWeight = FontWeight.Bold,
                  fontSize = 16.sp,
                  color = theme.textPrimary,
                )
                Text(
                  "PD MESSAGES ${updateState.installedVersion} is currently the latest available GitHub release.",
                  fontSize = 13.sp,
                  color = theme.textSecondary,
                  textAlign = TextAlign.Center,
                )
              }
              else -> {
                Icon(
                  imageVector = Icons.Default.Refresh,
                  contentDescription = null,
                  tint = theme.primary,
                  modifier = Modifier.size(30.dp),
                )
                Text(
                  "Check GitHub Releases",
                  fontWeight = FontWeight.Bold,
                  color = theme.textPrimary,
                )
                Text(
                  "Updates are fetched directly over HTTPS from the official PD-MESSAGES-NEW GitHub repository and verified before installation.",
                  fontSize = 12.5.sp,
                  color = theme.textSecondary,
                  textAlign = TextAlign.Center,
                )
              }
            }
          }
        }
      }

      // Live Download Progress / Ready to Install / Error Feedback
      when (status) {
        is UpdateStatus.Downloading -> {
          Surface(
            color = theme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, PdSuccessGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .testTag("update_downloading_card"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val pct =
                if (status.progressFraction >= 0f) "${(status.progressFraction * 100).toInt()}%"
                else "Downloading…"
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Downloading APK…",
                  fontWeight = FontWeight.Bold,
                  color = theme.textPrimary,
                )
                Text(
                  text = pct,
                  fontWeight = FontWeight.Bold,
                  color = PdSuccessGreen,
                )
              }
              if (status.progressFraction >= 0f) {
                LinearProgressIndicator(
                  progress = { status.progressFraction },
                  color = PdSuccessGreen,
                  trackColor = theme.cardBorder,
                  modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                )
              } else {
                LinearProgressIndicator(
                  color = PdSuccessGreen,
                  trackColor = theme.cardBorder,
                  modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                )
              }
              val sizeProgress =
                buildString {
                  append(ReleaseAssetMapper.formatFileSize(status.bytesRead))
                  if (status.totalBytes > 0L) {
                    append(" / ")
                    append(ReleaseAssetMapper.formatFileSize(status.totalBytes))
                  }
                }
              Text(sizeProgress, fontSize = 12.sp, color = theme.textSecondary)
            }
          }
        }

        is UpdateStatus.Verifying -> {
          Surface(
            color = theme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, PdSuccessGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .testTag("update_verifying_card"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Verifying APK signature & SHA-256…",
                fontWeight = FontWeight.Bold,
                color = theme.textPrimary,
              )
              LinearProgressIndicator(
                color = PdSuccessGreen,
                trackColor = theme.cardBorder,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              )
              Text(
                text = "Checking release checksum, package ID, and authorized signing certificate.",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
        }

        is UpdateStatus.ReadyToInstall -> {
          Surface(
            color = PdSuccessGreen.copy(alpha = 0.10f),
            shape = RoundedCornerShape(16.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, PdSuccessGreen.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .testTag("update_ready_card"),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Verified APK Ready to Install",
                fontWeight = FontWeight.Bold,
                color = PdSuccessGreen,
              )
              Text(
                text = "Package signature & SHA-256 verified (${status.verifiedSha256.take(12)}…).",
                fontSize = 12.sp,
                color = theme.textPrimary,
              )
            }
          }
        }

        is UpdateStatus.Failed -> {
          Surface(
            color = PdDangerRed.copy(alpha = 0.08f),
            shape = RoundedCornerShape(16.dp),
            modifier =
              Modifier.fillMaxWidth()
                .border(1.dp, PdDangerRed.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                .testTag("update_error_card"),
          ) {
            Text(
              text = status.message,
              color = PdDangerRed,
              fontSize = 13.sp,
              modifier = Modifier.padding(14.dp),
            )
          }
        }

        else -> {}
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Primary Action Buttons matching mockup
      when (status) {
        is UpdateStatus.Downloading -> {
          OutlinedButton(
            onClick = onCancelDownload,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("cancel_update_download_btn"),
          ) {
            Text("Cancel Download", color = PdDangerRed, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
        }

        is UpdateStatus.Verifying -> {
          Button(
            onClick = {},
            enabled = false,
            colors = ButtonDefaults.buttonColors(containerColor = PdSuccessGreen.copy(alpha = 0.6f)),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("verifying_update_button"),
          ) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("Verifying Signature…", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
        }

        is UpdateStatus.ReadyToInstall -> {
          Button(
            onClick = { onInstallApk(status.apkFile) },
            colors = ButtonDefaults.buttonColors(containerColor = PdSuccessGreen),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("install_update_button"),
          ) {
            Icon(Icons.Default.InstallMobile, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Install Now", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
          }
        }

        else -> {
          if (release != null) {
            Button(
              onClick = onStartDownload,
              colors = ButtonDefaults.buttonColors(containerColor = PdSuccessGreen),
              shape = RoundedCornerShape(26.dp),
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("download_update_button"),
            ) {
              Icon(Icons.Default.Download, contentDescription = null, tint = Color.White)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Download Update", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
          } else {
            Button(
              onClick = onCheckNow,
              enabled = status !is UpdateStatus.Checking,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              shape = RoundedCornerShape(26.dp),
              modifier = Modifier.fillMaxWidth().height(52.dp).testTag("check_updates_now_button"),
            ) {
              Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Check Now", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
          }
        }
      }

      if (release != null) {
        Surface(
          onClick = {
            onLater()
            onBack()
          },
          color = theme.surface,
          shape = RoundedCornerShape(26.dp),
          modifier =
            Modifier.fillMaxWidth()
              .height(50.dp)
              .border(1.dp, theme.cardBorder, RoundedCornerShape(26.dp))
              .testTag("update_later_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "Later",
              color = theme.primary,
              fontWeight = FontWeight.Bold,
              fontSize = 15.5.sp,
            )
          }
        }
      }

      HorizontalDivider(color = theme.cardBorder.copy(alpha = 0.5f))
      Text(
        text =
          "Source: https://github.com/philipo618/PD-MESSAGES-NEW/releases • Only .apk builds signed with PD MESSAGES release certificate are installed.",
        fontSize = 11.sp,
        color = theme.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun VersionCard(
  label: String,
  versionText: String,
  versionColor: Color,
  modifier: Modifier = Modifier,
) {
  val theme = LocalPdTheme.current
  Surface(
    color = theme.surface,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.border(1.dp, theme.cardBorder, RoundedCornerShape(16.dp)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(text = label, fontSize = 12.sp, color = theme.textSecondary)
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = versionText,
        fontSize = 21.sp,
        fontWeight = FontWeight.ExtraBold,
        color = versionColor,
      )
    }
  }
}
