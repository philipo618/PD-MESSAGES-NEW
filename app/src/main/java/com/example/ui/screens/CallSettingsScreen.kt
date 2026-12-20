package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.data.local.UserPreferences
import com.example.telecom.CallBackgroundOption
import com.example.telecom.CallCardStyle
import com.example.telecom.CallDialerHelper
import com.example.telecom.CallNotificationHelper
import com.example.ui.components.EdgeLightingPattern
import com.example.ui.components.EdgeLightingStyle
import com.example.ui.components.PdGradientHeader
import com.example.ui.theme.FontStyleOption
import com.example.ui.theme.FontWeightOption
import com.example.ui.theme.LocalPdTheme
import com.example.ui.theme.PdSuccessGreen
import com.example.ui.theme.ThemeAppearanceMode
import kotlin.math.roundToInt

private val PhoneColorSwatches =
  listOf(
    "" to "Theme Default",
    "#FFFFFF" to "White",
    "#111827" to "Ink",
    "#22C55E" to "Green",
    "#38BDF8" to "Sky",
    "#F59E0B" to "Amber",
    "#F472B6" to "Rose",
    "#A78BFA" to "Violet",
  )

private fun parseSwatchColor(hex: String, fallback: Color): Color {
  if (hex.isBlank()) return fallback
  return runCatching {
    val clean = hex.removePrefix("#")
    Color((0xFF000000L or clean.toLong(16)).toInt())
  }.getOrDefault(fallback)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallSettingsScreen(
  preferences: UserPreferences,
  isDefaultDialer: Boolean,
  onBack: () -> Unit,
  onRequestDefaultDialer: () -> Unit,
  onToggleCallInterface: (Boolean) -> Unit,
  onSelectCallCardStyle: (String) -> Unit,
  onSelectCallBackground: (String) -> Unit,
  onSaveCustomCallBackground: (Uri) -> Unit,
  onToggleCallEdgeLighting: (Boolean) -> Unit,
  onSelectEdgeLightingStyle: (String) -> Unit,
  onSelectEdgeLightingPattern: (String) -> Unit,
  onUpdateEdgeLightingDuration: (Int) -> Unit,
  onUpdateEdgeLightingSpeed: (Float) -> Unit,
  onUpdateEdgeLightingIntensity: (Float) -> Unit,
  onPreviewEdgeLighting: () -> Unit,
  onSelectAppearanceMode: (ThemeAppearanceMode) -> Unit = {},
  onTogglePhoneCustomFont: (Boolean) -> Unit = {},
  onSelectPhoneFontStyle: (FontStyleOption) -> Unit = {},
  onUpdatePhoneFontSize: (Float) -> Unit = {},
  onSelectPhoneFontWeight: (FontWeightOption) -> Unit = {},
  onUpdatePhoneColors: (textHex: String?, keypadDigitHex: String?, secondaryHex: String?, dialInputHex: String?) -> Unit = { _, _, _, _ -> },
  onResetPhoneTypography: () -> Unit = {},
) {
  BackHandler(onBack = onBack)

  val theme = LocalPdTheme.current
  val context = LocalContext.current
  val safPhotoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onSaveCustomCallBackground(uri)
    }

  var canUseFullScreenIntent by remember {
    mutableStateOf(CallNotificationHelper.canUseFullScreenIntentCompat(context))
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    canUseFullScreenIntent = CallNotificationHelper.canUseFullScreenIntentCompat(context)
  }

  val activeCardStyle = CallCardStyle.fromId(preferences.callCardStyleId)
  val activeBackground = CallBackgroundOption.fromId(preferences.callBackgroundId)
  val isCustomBgReadable =
    activeBackground == CallBackgroundOption.CUSTOM &&
      CallDialerHelper.isCallBackgroundReadable(context, preferences.callCustomBackgroundPath)

  Column(modifier = Modifier.fillMaxSize().background(theme.background)) {
    PdGradientHeader(
      title = "PD MESSAGES Call Interface",
      subtitle = "SIM Calling UI, Proximity & Edge Lighting",
      onBack = onBack,
    )

    Column(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Role status card
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Call,
              contentDescription = null,
              tint = if (isDefaultDialer) PdSuccessGreen else theme.primary,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isDefaultDialer) "Default Phone App Active" else "System Phone Role Required for Full Call UI",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
              Text(
                text =
                  if (isDefaultDialer)
                    "PD MESSAGES handles incoming and outgoing SIM calls with its custom call interface."
                  else
                    "Android only lets an app display its custom SIM call screen when set as the Default Phone App. With your permission, PD MESSAGES places SIM calls and displays the custom screen cleanly.",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
          if (!isDefaultDialer) {
            Button(
              onClick = onRequestDefaultDialer,
              colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
              modifier = Modifier.fillMaxWidth().testTag("request_default_dialer_btn"),
            ) {
              Text("Set as Default Phone App", color = Color.White)
            }
          }
        }
      }

      // Enable Call Interface + Proximity note
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "PD MESSAGES Call Interface",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
              Text(
                text = "Show custom glassmorphism SIM call screen for calls",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
            Switch(
              checked = preferences.pdCallInterfaceEnabled,
              onCheckedChange = onToggleCallInterface,
              modifier = Modifier.testTag("toggle_pd_call_interface"),
            )
          }
          if (isDefaultDialer && !preferences.pdCallInterfaceEnabled) {
            OutlinedButton(
              onClick = {
                runCatching {
                  context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("open_default_apps_dialer_btn"),
            ) {
              Text("Open Android Default Apps to Restore Stock Dialer", fontSize = 12.5.sp)
            }
          }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(theme.primary.copy(alpha = 0.08f))
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.Sensors, contentDescription = null, tint = theme.primary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Proximity sensor automatically turns the screen off near your ear on Earpiece calls and wakes immediately on Speaker or Bluetooth.",
              fontSize = 11.5.sp,
              color = theme.textSecondary,
            )
          }
        }
      }

      // Android 14+ Full-Screen Incoming Call Intent Permission Status
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.NotificationsActive,
              contentDescription = null,
              tint = if (canUseFullScreenIntent) PdSuccessGreen else Color(0xFFF59E0B),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (canUseFullScreenIntent) "Full-Screen Incoming Call Ready"
                  else "Full-Screen Call Permission Needed",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = theme.textPrimary,
              )
              Text(
                text =
                  if (canUseFullScreenIntent)
                    "Incoming calls can wake the lock screen with the full incoming call display when the custom call interface is enabled."
                  else
                    "Android 14+ requires Full-Screen Intent access to show the incoming call screen above the lock screen. Without it, calls show as a heads-up notification.",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
          }
          if (!canUseFullScreenIntent) {
            OutlinedButton(
              onClick = {
                val pkgUri = Uri.parse("package:${context.packageName}")
                val opened =
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching {
                      context.startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkgUri)
                      )
                    }.isSuccess
                  } else {
                    false
                  }
                if (!opened) {
                  runCatching {
                    context.startActivity(
                      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                    )
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("open_full_screen_intent_settings_btn"),
            ) {
              Text("Open Full-Screen Intent Settings", fontSize = 13.sp)
            }
          }
        }
      }

      // Adaptive Theme Mode (System / Light / Dark / Custom)
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Palette, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Appearance Mode",
              fontWeight = FontWeight.Bold,
              fontSize = 14.5.sp,
              color = theme.textPrimary,
            )
          }
          Text(
            text = "Applies seamlessly across Phone, Dialpad, Recents, Contacts, Call Screen, and Messaging.",
            fontSize = 12.sp,
            color = theme.textSecondary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ThemeAppearanceMode.entries.forEach { mode ->
              FilterChip(
                selected = preferences.themeAppearanceMode == mode,
                onClick = { onSelectAppearanceMode(mode) },
                label = { Text(mode.label, fontSize = 12.5.sp) },
                modifier = Modifier.testTag("appearance_mode_${mode.id}"),
              )
            }
          }
        }
      }

      // Phone Typography & Colors (Custom Font OFF by default)
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.TextFields, contentDescription = null, tint = theme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Custom Phone Font & Colors",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
              Text(
                text =
                  if (preferences.phoneCustomFontEnabled)
                    "${preferences.phoneFontStyle.label} • ${preferences.phoneFontSizeSp.roundToInt()}sp • ${preferences.phoneFontWeight.label}"
                  else "Off — using clean System Default font",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
            Switch(
              checked = preferences.phoneCustomFontEnabled,
              onCheckedChange = onTogglePhoneCustomFont,
              modifier = Modifier.testTag("toggle_phone_custom_font"),
            )
          }

          if (preferences.phoneCustomFontEnabled) {
            Text("Font Family", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = theme.textPrimary)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FontStyleOption.entries.forEach { option ->
                FilterChip(
                  selected = preferences.phoneFontStyle == option,
                  onClick = { onSelectPhoneFontStyle(option) },
                  label = {
                    Text(
                      text = option.label,
                      fontFamily = option.fontFamily,
                      fontSize = 12.sp,
                    )
                  },
                  modifier = Modifier.testTag("phone_font_${option.id}"),
                )
              }
            }

            Text(
              text = "Font Size: ${preferences.phoneFontSizeSp.roundToInt()}sp (keypad geometry stays fixed)",
              fontSize = 12.5.sp,
              color = theme.textPrimary,
            )
            Slider(
              value = preferences.phoneFontSizeSp,
              onValueChange = onUpdatePhoneFontSize,
              valueRange = 12f..20f,
              steps = 7,
              modifier = Modifier.testTag("phone_font_size_slider"),
            )

            Text("Font Weight", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = theme.textPrimary)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FontWeightOption.entries.forEach { weight ->
                FilterChip(
                  selected = preferences.phoneFontWeight == weight,
                  onClick = { onSelectPhoneFontWeight(weight) },
                  label = { Text(weight.label, fontWeight = weight.fontWeight, fontSize = 12.sp) },
                  modifier = Modifier.testTag("phone_weight_${weight.id}"),
                )
              }
            }

            PhoneColorSwatchRow(
              title = "Primary Text Color",
              selectedHex = preferences.phoneTextColorHex,
              defaultColor = theme.textPrimary,
              tagPrefix = "phone_color_text",
              onSelect = { hex -> onUpdatePhoneColors(hex, null, null, null) },
            )
            PhoneColorSwatchRow(
              title = "Keypad Digit Color",
              selectedHex = preferences.phoneKeypadDigitColorHex,
              defaultColor = theme.textPrimary,
              tagPrefix = "phone_color_digit",
              onSelect = { hex -> onUpdatePhoneColors(null, hex, null, null) },
            )
            PhoneColorSwatchRow(
              title = "Secondary Text Color",
              selectedHex = preferences.phoneSecondaryTextColorHex,
              defaultColor = theme.textSecondary,
              tagPrefix = "phone_color_secondary",
              onSelect = { hex -> onUpdatePhoneColors(null, null, hex, null) },
            )
            PhoneColorSwatchRow(
              title = "Dial Input Color",
              selectedHex = preferences.phoneDialInputColorHex,
              defaultColor = theme.textPrimary,
              tagPrefix = "phone_color_dial",
              onSelect = { hex -> onUpdatePhoneColors(null, null, null, hex) },
            )

            TextButton(
              onClick = onResetPhoneTypography,
              modifier = Modifier.align(Alignment.End).defaultMinSize(minHeight = 48.dp).testTag("reset_phone_typography_btn"),
            ) {
              Text("Reset to System Default")
            }
          }
        }
      }

      // 5 Caller Card Styles
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Call Card Style (${activeCardStyle.label})",
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            color = theme.textPrimary,
          )
          CallCardStyle.entries.forEach { style ->
            val selected = activeCardStyle == style
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    if (selected) theme.primary.copy(alpha = 0.12f)
                    else theme.background.copy(alpha = 0.45f)
                  )
                  .border(
                    width = 1.dp,
                    color = if (selected) theme.primary else theme.cardBorder,
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable { onSelectCallCardStyle(style.id) }
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("call_card_style_${style.id}"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(style.cardTopColor, style.cardBottomColor)))
                    .border(1.dp, style.borderColor, RoundedCornerShape(10.dp))
              )
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(text = style.label, fontWeight = FontWeight.SemiBold, color = theme.textPrimary, fontSize = 14.sp)
                Text(text = style.description, color = theme.textSecondary, fontSize = 11.5.sp)
              }
              Icon(
                imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) theme.primary else theme.textSecondary,
              )
            }
          }
        }
      }

      // Call Background Selector + Photo Picker
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "Call Screen Background",
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            color = theme.textPrimary,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CallBackgroundOption.entries.filterNot { it == CallBackgroundOption.CUSTOM }.forEach { bg ->
              FilterChip(
                selected = activeBackground == bg,
                onClick = { onSelectCallBackground(bg.id) },
                label = { Text(bg.label) },
                modifier = Modifier.testTag("call_bg_${bg.id}"),
              )
            }
          }
          OutlinedButton(
            onClick = {
              safPhotoPickerLauncher.launch(arrayOf("image/*"))
            },
            modifier = Modifier.fillMaxWidth().testTag("call_bg_pick_photo_btn"),
          ) {
            Icon(Icons.Default.Image, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              when {
                isCustomBgReadable -> "Change Custom Call Photo (Active)"
                activeBackground == CallBackgroundOption.CUSTOM && preferences.callCustomBackgroundPath.isNotBlank() ->
                  "Custom Photo Unavailable — Tap to Choose New Photo"
                else -> "Choose Custom Call Background Photo (SAF)"
              }
            )
          }
        }
      }

      // Customizable Edge Lighting for SMS & Calls
      Surface(
        color = theme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Edge Lighting During Calls",
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = theme.textPrimary,
              )
              Text(
                text = "Show animated luminous edge glow around the active call screen",
                fontSize = 12.sp,
                color = theme.textSecondary,
              )
            }
            Switch(
              checked = preferences.callEdgeLightingEnabled,
              onCheckedChange = onToggleCallEdgeLighting,
              modifier = Modifier.testTag("toggle_call_edge_lighting"),
            )
          }

          Text(text = "Color Preset", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = theme.textPrimary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EdgeLightingStyle.entries.forEach { preset ->
              val selected = preferences.edgeLightingStyle == preset.id
              FilterChip(
                selected = selected,
                onClick = { onSelectEdgeLightingStyle(preset.id) },
                leadingIcon = {
                  Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(preset.previewColor))
                },
                label = { Text(preset.label) },
              )
            }
          }

          Text(text = "Animation Pattern", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = theme.textPrimary)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EdgeLightingPattern.entries.forEach { pat ->
              FilterChip(
                selected = preferences.edgeLightingPatternId == pat.id,
                onClick = { onSelectEdgeLightingPattern(pat.id) },
                label = { Text(pat.label) },
              )
            }
          }

          Text(
            text = "SMS Burst Duration: ${preferences.edgeLightingDurationSec}s",
            fontSize = 12.5.sp,
            color = theme.textPrimary,
          )
          Slider(
            value = preferences.edgeLightingDurationSec.toFloat(),
            onValueChange = { onUpdateEdgeLightingDuration(it.roundToInt()) },
            valueRange = 2f..15f,
            steps = 12,
          )

          Text(
            text = "Animation Speed: ${String.format(java.util.Locale.US, "%.1fx", preferences.edgeLightingSpeed)}",
            fontSize = 12.5.sp,
            color = theme.textPrimary,
          )
          Slider(
            value = preferences.edgeLightingSpeed,
            onValueChange = onUpdateEdgeLightingSpeed,
            valueRange = 0.6f..1.8f,
          )

          Text(
            text = "Glow Intensity: ${(preferences.edgeLightingIntensity * 100).roundToInt()}%",
            fontSize = 12.5.sp,
            color = theme.textPrimary,
          )
          Slider(
            value = preferences.edgeLightingIntensity,
            onValueChange = onUpdateEdgeLightingIntensity,
            valueRange = 0.35f..1.0f,
          )

          OutlinedButton(
            onClick = onPreviewEdgeLighting,
            modifier = Modifier.fillMaxWidth().testTag("call_edge_preview_btn"),
          ) {
            Text("Preview Edge Lighting Effect")
          }

          Text(
            text = "Note: On Android lock screens or when display is powered off, edge lighting renders inside PD MESSAGES and wake-enabled incoming call overlays only (Android OS prohibits drawing arbitrary overlays above third-party apps without special overlay privileges).",
            fontSize = 11.sp,
            color = theme.textSecondary,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneColorSwatchRow(
  title: String,
  selectedHex: String,
  defaultColor: Color,
  tagPrefix: String,
  onSelect: (String) -> Unit,
) {
  val theme = LocalPdTheme.current
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = theme.textPrimary)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      PhoneColorSwatches.forEach { (hex, label) ->
        val isSelected = selectedHex.equals(hex, ignoreCase = true)
        val swatchColor = parseSwatchColor(hex, defaultColor)
        Box(
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .size(34.dp)
              .clip(CircleShape)
              .background(swatchColor)
              .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) theme.primary else theme.cardBorder,
                shape = CircleShape,
              )
              .clickable { onSelect(hex) }
              .testTag("${tagPrefix}_${label.lowercase().replace(' ', '_')}"),
          contentAlignment = Alignment.Center,
        ) {
          if (hex.isBlank()) {
            Text(
              text = "A",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = if (theme.isDark) Color.Black else Color.White,
            )
          }
        }
      }
    }
  }
}
