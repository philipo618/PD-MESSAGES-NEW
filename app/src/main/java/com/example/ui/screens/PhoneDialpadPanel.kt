package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.phone.PhoneRepository
import com.example.domain.ContactInfo
import com.example.domain.SimCardInfo
import com.example.telecom.CallDialerHelper
import com.example.ui.components.ContactAvatar
import com.example.ui.theme.LocalPdTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneDialpadPanel(
  dialNumber: String,
  onDialNumberChange: (String) -> Unit,
  contacts: List<ContactInfo>,
  activeSims: List<SimCardInfo>,
  selectedSubId: Int,
  isEmergencyNumber: Boolean,
  onCallNumber: (number: String, preferredSubId: Int) -> Unit,
  onSendSms: (number: String) -> Unit,
  onSaveNewNumber: (number: String) -> Unit,
  onOpenSimChooser: () -> Unit,
  onShowNotice: (String) -> Unit,
) {
  val context = LocalContext.current
  val theme = LocalPdTheme.current
  val haptic = LocalHapticFeedback.current
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current

  val toneGenerator = remember {
    runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 55) }.getOrNull()
  }
  DisposableEffect(toneGenerator) {
    onDispose {
      runCatching { toneGenerator?.release() }
    }
  }

  val formattedNumber =
    remember(dialNumber, activeSims) {
      if (dialNumber.isBlank()) ""
      else {
        val iso = activeSims.firstOrNull { it.countryIso.isNotBlank() }?.countryIso
        CallDialerHelper.formatDisplayNumber(context, dialNumber, iso)
      }
    }

  val matches =
    remember(dialNumber, contacts) {
      if (dialNumber.isBlank()) emptyList()
      else PhoneRepository.matchDialerContacts(context, dialNumber, contacts, limit = 8)
    }

  val selectedSim =
    remember(activeSims, selectedSubId) {
      activeSims.firstOrNull { it.subscriptionId == selectedSubId }
        ?: activeSims.firstOrNull { it.isDefaultSms }
        ?: activeSims.firstOrNull()
    }

  val isDialable =
    remember(dialNumber) {
      CallDialerHelper.isDialableNumber(context, dialNumber)
    }

  fun playKeyFeedback(ch: Char) {
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    val tone =
      when (ch) {
        '0' -> ToneGenerator.TONE_DTMF_0
        '1' -> ToneGenerator.TONE_DTMF_1
        '2' -> ToneGenerator.TONE_DTMF_2
        '3' -> ToneGenerator.TONE_DTMF_3
        '4' -> ToneGenerator.TONE_DTMF_4
        '5' -> ToneGenerator.TONE_DTMF_5
        '6' -> ToneGenerator.TONE_DTMF_6
        '7' -> ToneGenerator.TONE_DTMF_7
        '8' -> ToneGenerator.TONE_DTMF_8
        '9' -> ToneGenerator.TONE_DTMF_9
        '*' -> ToneGenerator.TONE_DTMF_S
        '#' -> ToneGenerator.TONE_DTMF_P
        else -> -1
      }
    if (tone >= 0) {
      runCatching { toneGenerator?.startTone(tone, 90) }
    }
  }

  fun appendToken(token: Char) {
    if (dialNumber.length >= 24) return
    playKeyFeedback(token)
    onDialNumberChange(dialNumber + token)
  }

  val padRows =
    remember {
      listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to ""),
      )
    }

  BoxWithConstraints(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val compactHeight = maxHeight < 500.dp
    val keySize =
      when {
        maxHeight < 380.dp -> 46.dp
        maxHeight < 480.dp -> 54.dp
        else -> 64.dp
      }

    Column(
      modifier =
        Modifier.widthIn(max = 520.dp)
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 10.dp),
      ) {
        // Live matching contacts (T9 name + phone digits)
        AnimatedVisibility(visible = matches.isNotEmpty()) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Matching Contacts",
              color = theme.textSecondary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(horizontal = 2.dp),
              modifier = Modifier.fillMaxWidth().testTag("phone_dialpad_matches"),
            ) {
              items(matches, key = { "${it.contact.id}_${it.contact.phoneNumber}" }) { match ->
                Card(
                  colors = CardDefaults.cardColors(containerColor = theme.surface),
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.widthIn(min = 176.dp, max = 232.dp)
                      .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp))
                      .clip(RoundedCornerShape(14.dp))
                      .clickable {
                        onDialNumberChange(CallDialerHelper.sanitizeDialNumber(match.contact.phoneNumber))
                      }
                      .testTag("phone_match_${match.contact.id}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    ContactAvatar(
                      displayName = match.contact.name,
                      photoUri = match.contact.photoUri,
                      size = 34.dp,
                      address = match.contact.phoneNumber,
                      isSavedContact = true,
                      contactId = match.contact.contactId,
                      contactLookupKey = match.contact.lookupKey,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = match.contact.name,
                        color = theme.textPrimary,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = match.formattedNumber,
                        color = theme.textSecondary,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                      modifier =
                        Modifier.size(36.dp)
                          .clip(CircleShape)
                          .background(Color(0xFF10B981).copy(alpha = 0.14f))
                          .clickable { onCallNumber(match.contact.phoneNumber, selectedSubId) },
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Call ${match.contact.name}",
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Large responsive number display card
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = theme.surface,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.weight(1f)
                    .horizontalScroll(rememberScrollState()),
                contentAlignment = Alignment.CenterStart,
              ) {
                val displayFontSize =
                  when {
                    dialNumber.length > 16 -> 21.sp
                    dialNumber.length > 12 -> 25.sp
                    else -> 29.sp
                  }
                Text(
                  text = formattedNumber.ifBlank { "Enter phone number" },
                  color = if (dialNumber.isBlank()) theme.textSecondary.copy(alpha = 0.7f) else theme.textPrimary,
                  fontFamily = FontFamily.SansSerif,
                  fontSize = displayFontSize,
                  fontWeight = if (dialNumber.isBlank()) FontWeight.Medium else FontWeight.Bold,
                  maxLines = 1,
                  softWrap = false,
                  modifier = Modifier.testTag("phone_dialpad_display"),
                )
              }
              if (dialNumber.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                  modifier =
                    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                      .clip(CircleShape)
                      .combinedClickable(
                        onClick = { onDialNumberChange(dialNumber.dropLast(1)) },
                        onLongClick = { onDialNumberChange("") },
                      )
                      .testTag("phone_dialpad_backspace_btn"),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Delete digit, hold to clear",
                    tint = theme.textPrimary,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }
            }

            if (isEmergencyNumber) {
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                modifier =
                  Modifier.clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFDC2626).copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Default.WarningAmber,
                  contentDescription = null,
                  tint = Color(0xFFDC2626),
                  modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = "Emergency Number • Routes outside Airplane & SIM checks",
                  color = Color(0xFFDC2626),
                  fontFamily = FontFamily.SansSerif,
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (dialNumber.isNotEmpty()) {
                TextButton(
                  onClick = { onSaveNewNumber(dialNumber) },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("phone_dialpad_save_contact_btn"),
                ) {
                  Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primary)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Save", fontSize = 12.sp, fontFamily = FontFamily.SansSerif, color = theme.primary)
                }
                TextButton(
                  onClick = {
                    clipboard.setText(AnnotatedString(dialNumber))
                    onShowNotice("Copied $dialNumber.")
                  },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("phone_dialpad_copy_btn"),
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.textSecondary)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Copy", fontSize = 12.sp, fontFamily = FontFamily.SansSerif, color = theme.textSecondary)
                }
                TextButton(
                  onClick = { onDialNumberChange("") },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("phone_dialpad_clear_btn"),
                ) {
                  Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.textSecondary)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Clear", fontSize = 12.sp, fontFamily = FontFamily.SansSerif, color = theme.textSecondary)
                }
              } else {
                TextButton(
                  onClick = {
                    val pasted = clipboard.getText()?.text.orEmpty()
                    val sanitized = CallDialerHelper.sanitizeDialNumber(pasted)
                    if (sanitized.isNotBlank()) {
                      onDialNumberChange(sanitized.take(24))
                    } else {
                      onShowNotice("No phone number found in clipboard.")
                    }
                  },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("phone_dialpad_paste_btn"),
                ) {
                  Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.primary)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Paste Number", fontSize = 12.sp, fontFamily = FontFamily.SansSerif, color = theme.primary)
                }
              }
            }
          }
        }

        // Numeric DTMF Keypad Grid
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          padRows.forEach { row ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              row.forEach { (digit, letters) ->
                val isZero = digit == "0"
                Box(
                  modifier =
                    Modifier.size(keySize)
                      .clip(CircleShape)
                      .background(theme.surface)
                      .border(1.dp, theme.cardBorder, CircleShape)
                      .combinedClickable(
                        onClick = { appendToken(digit[0]) },
                        onLongClick =
                          if (isZero) {
                            { appendToken('+') }
                          } else {
                            null
                          },
                      )
                      .testTag("phone_key_$digit"),
                  contentAlignment = Alignment.Center,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                      text = digit,
                      color = theme.textPrimary,
                      fontFamily = FontFamily.SansSerif,
                      fontSize = if (compactHeight) 19.sp else 23.sp,
                      fontWeight = FontWeight.SemiBold,
                      textAlign = TextAlign.Center,
                    )
                    if (letters.isNotEmpty()) {
                      Text(
                        text = letters,
                        color = theme.textSecondary,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Sticky Call, SIM, + and SMS bar pinned cleanly at bottom
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = { appendToken('+') },
          contentPadding = PaddingValues(horizontal = 10.dp),
          shape = RoundedCornerShape(24.dp),
          modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_dialpad_plus_btn"),
        ) {
          Text(
            text = "+",
            color = theme.textPrimary,
            fontFamily = FontFamily.SansSerif,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
          )
        }

        if (activeSims.isNotEmpty()) {
          OutlinedButton(
            onClick = onOpenSimChooser,
            enabled = activeSims.size > 1,
            contentPadding = PaddingValues(horizontal = 10.dp),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_dialpad_sim_btn"),
          ) {
            Icon(
              imageVector = Icons.Default.SimCard,
              contentDescription = "Select SIM card",
              tint = theme.primary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text =
                if (selectedSim != null) "SIM ${selectedSim.slotIndex + 1}"
                else "SIM",
              color = theme.textPrimary,
              fontFamily = FontFamily.SansSerif,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
            )
          }
        }

        OutlinedButton(
          onClick = { if (isDialable) onSendSms(dialNumber) },
          enabled = isDialable,
          contentPadding = PaddingValues(horizontal = 12.dp),
          shape = RoundedCornerShape(24.dp),
          modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).testTag("phone_dialpad_sms_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Sms,
            contentDescription = "Send SMS to dialed number",
            tint = if (isDialable) theme.primary else theme.textSecondary,
            modifier = Modifier.size(18.dp),
          )
        }

        Button(
          onClick = { onCallNumber(dialNumber, selectedSubId) },
          enabled = isDialable,
          shape = RoundedCornerShape(24.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (isEmergencyNumber) Color(0xFFDC2626) else Color(0xFF10B981),
              disabledContainerColor = Color(0xFF10B981).copy(alpha = 0.35f),
            ),
          modifier =
            Modifier.weight(1f)
              .defaultMinSize(minHeight = 50.dp)
              .testTag("phone_dialpad_call_btn"),
        ) {
          Icon(
            imageVector = Icons.Default.Call,
            contentDescription = if (isEmergencyNumber) "Place emergency call" else "Place call",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (isEmergencyNumber) "Emergency" else "Call",
            color = Color.White,
            fontFamily = FontFamily.SansSerif,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }
    }
  }
}
