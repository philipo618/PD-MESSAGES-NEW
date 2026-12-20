package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalTextInputService
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.phone.PhoneRepository
import com.example.domain.ContactInfo
import com.example.domain.SimCardInfo
import com.example.telecom.CallDialerHelper
import com.example.ui.components.ContactAvatar
import com.example.ui.theme.LocalPdPhoneTypography
import com.example.ui.theme.LocalPdTheme

/**
 * 3-zone fixed-geometry Phone Dialpad Panel:
 *  1. Top zone: editable dial input (cursor, selection, copy/paste/select-all/clear/backspace) + fixed action strip
 *  2. Middle zone: ALWAYS-reserved fixed-height matching-contacts strip (never shifts keypad)
 *  3. Bottom zone: fixed-height numeric keypad card + prominent circular green Call button
 */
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
  val phoneType = LocalPdPhoneTypography.current
  val haptic = LocalHapticFeedback.current
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current

  val dialFontFamily = if (phoneType.customEnabled) phoneType.fontFamily else FontFamily.SansSerif
  val dialFontWeight = if (phoneType.customEnabled) phoneType.fontWeight else FontWeight.Bold
  val textPrimaryColor =
    if (phoneType.customEnabled) phoneType.textColorOverride ?: theme.textPrimary
    else theme.textPrimary
  val secondaryTextColor =
    if (phoneType.customEnabled) phoneType.secondaryTextColorOverride ?: theme.textSecondary
    else theme.textSecondary
  val keypadDigitColor =
    if (phoneType.customEnabled) phoneType.keypadDigitColorOverride ?: theme.textPrimary
    else theme.textPrimary
  val dialInputColor =
    if (phoneType.customEnabled) phoneType.dialInputColorOverride ?: textPrimaryColor
    else textPrimaryColor
  val keypadFontScaleOffset =
    if (phoneType.customEnabled) (phoneType.fontSizeSp - 15f).coerceIn(-2.5f, 3f) else 0f

  var inputState by remember {
    mutableStateOf(TextFieldValue(text = dialNumber, selection = TextRange(dialNumber.length)))
  }

  // Keep external updates (deep links, tapping a contact, clearing) synchronized with cursor.
  LaunchedEffect(dialNumber) {
    if (inputState.text != dialNumber) {
      inputState = TextFieldValue(text = dialNumber, selection = TextRange(dialNumber.length))
    }
  }

  val clipboardNumber =
    remember(dialNumber) {
      if (dialNumber.isNotEmpty()) ""
      else {
        val rawClip = runCatching { clipboard.getText()?.text.orEmpty() }.getOrDefault("")
        val clean = CallDialerHelper.sanitizeDialNumber(rawClip)
        if (clean.count { it.isDigit() } >= 3) clean.take(24) else ""
      }
    }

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

  fun insertTokenAtCursor(token: Char) {
    val current = inputState
    val start = current.selection.min.coerceIn(0, current.text.length)
    val end = current.selection.max.coerceIn(start, current.text.length)
    val replaced = current.text.replaceRange(start, end, token.toString())
    val sanitized = CallDialerHelper.sanitizeDialNumber(replaced).take(24)
    if (sanitized == current.text && replaced.length > 24) return
    playKeyFeedback(token)
    val nextCursor = (start + 1).coerceIn(0, sanitized.length)
    inputState = TextFieldValue(text = sanitized, selection = TextRange(nextCursor))
    onDialNumberChange(sanitized)
  }

  fun deleteAtCursor() {
    val current = inputState
    if (current.text.isEmpty()) return
    val start = current.selection.min.coerceIn(0, current.text.length)
    val end = current.selection.max.coerceIn(start, current.text.length)
    val (nextText, nextCursor) =
      if (start != end) {
        current.text.removeRange(start, end) to start
      } else if (start > 0) {
        current.text.removeRange(start - 1, start) to (start - 1)
      } else {
        return
      }
    inputState = TextFieldValue(text = nextText, selection = TextRange(nextCursor))
    onDialNumberChange(nextText)
  }

  fun clearAll() {
    inputState = TextFieldValue("", TextRange.Zero)
    onDialNumberChange("")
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

  val callGreen = Color(0xFF16A34A)
  val emergencyRed = Color(0xFFDC2626)

  BoxWithConstraints(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val compactHeight = maxHeight < 500.dp
    // Reserved matching contacts height never collapses/expands — eliminates keypad shifting completely.
    val matchingSlotHeight = if (compactHeight) 74.dp else 90.dp
    val keySize =
      when {
        maxHeight < 420.dp -> 46.dp
        maxHeight < 520.dp -> 54.dp
        else -> 62.dp
      }
    val rowGap = if (compactHeight) 6.dp else 10.dp

    Column(
      modifier =
        Modifier.widthIn(max = 520.dp)
          .fillMaxSize()
          .padding(horizontal = 14.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // ================================================================
      // ZONE 1: FIXED TOP DIAL INPUT & ACTIONS (always constant height)
      // ================================================================
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = theme.surface,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(18.dp)),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().height(50.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier.weight(1f),
              contentAlignment = Alignment.CenterStart,
            ) {
              val displayFontSize =
                (when {
                  dialNumber.length > 16 -> 20f
                  dialNumber.length > 12 -> 24f
                  else -> 27f
                } + keypadFontScaleOffset.coerceIn(-2f, 2f)).sp

              // Suppress soft keyboard while retaining full cursor, long-press selection, copy & paste
              @Suppress("DEPRECATION")
              CompositionLocalProvider(LocalTextInputService provides null) {
                BasicTextField(
                  value = inputState,
                  onValueChange = { updated ->
                    val sanitized = CallDialerHelper.sanitizeDialNumber(updated.text).take(24)
                    val safeCursor = updated.selection.end.coerceIn(0, sanitized.length)
                    inputState = TextFieldValue(
                      text = sanitized,
                      selection =
                        if (sanitized == updated.text) updated.selection
                        else TextRange(safeCursor),
                    )
                    if (sanitized != dialNumber) onDialNumberChange(sanitized)
                  },
                  singleLine = true,
                  textStyle =
                    TextStyle(
                      color = dialInputColor,
                      fontFamily = dialFontFamily,
                      fontSize = displayFontSize,
                      fontWeight = dialFontWeight,
                    ),
                  cursorBrush = SolidColor(theme.primary),
                  decorationBox = { innerField ->
                    Box(
                      modifier = Modifier.fillMaxWidth(),
                      contentAlignment = Alignment.CenterStart,
                    ) {
                      if (inputState.text.isEmpty()) {
                        Text(
                          text = "Enter phone number",
                          color = secondaryTextColor.copy(alpha = 0.7f),
                          fontFamily = dialFontFamily,
                          fontSize = 20.sp,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      innerField()
                    }
                  },
                  modifier = Modifier.fillMaxWidth().testTag("phone_dialpad_display"),
                )
              }
            }
            Spacer(modifier = Modifier.width(6.dp))
            // Fixed backspace slot so input width never jumps when first digit is entered
            Box(
              modifier =
                Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                  .clip(CircleShape)
                  .combinedClickable(
                    enabled = dialNumber.isNotEmpty(),
                    onClick = { deleteAtCursor() },
                    onLongClick = { clearAll() },
                  )
                  .testTag("phone_dialpad_backspace_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.Backspace,
                contentDescription = "Delete digit, hold to clear",
                tint = if (dialNumber.isNotEmpty()) emergencyRed else secondaryTextColor.copy(alpha = 0.3f),
                modifier = Modifier.size(22.dp),
              )
            }
          }

          // Fixed-height action/status row (never shifts the keypad below)
          Row(
            modifier = Modifier.fillMaxWidth().height(38.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (isEmergencyNumber) {
              Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = emergencyRed,
                modifier = Modifier.size(15.dp),
              )
              Text(
                text = "Emergency Number",
                color = emergencyRed,
                fontFamily = dialFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
              Spacer(modifier = Modifier.weight(1f))
            } else if (dialNumber.isNotEmpty()) {
              TextButton(
                onClick = { onSaveNewNumber(dialNumber) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("phone_dialpad_save_contact_btn"),
              ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.primary)
                Spacer(modifier = Modifier.width(3.dp))
                Text("Save", fontSize = 11.5.sp, fontFamily = dialFontFamily, color = theme.primary)
              }
              TextButton(
                onClick = {
                  clipboard.setText(AnnotatedString(dialNumber))
                  onShowNotice("Copied $dialNumber.")
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("phone_dialpad_copy_btn"),
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = secondaryTextColor)
                Spacer(modifier = Modifier.width(3.dp))
                Text("Copy", fontSize = 11.5.sp, fontFamily = dialFontFamily, color = secondaryTextColor)
              }
              TextButton(
                onClick = { clearAll() },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("phone_dialpad_clear_btn"),
              ) {
                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp), tint = secondaryTextColor)
                Spacer(modifier = Modifier.width(3.dp))
                Text("Clear", fontSize = 11.5.sp, fontFamily = dialFontFamily, color = secondaryTextColor)
              }
              Spacer(modifier = Modifier.weight(1f))
              if (formattedNumber != dialNumber && formattedNumber.isNotBlank()) {
                Text(
                  text = formattedNumber,
                  color = secondaryTextColor,
                  fontFamily = dialFontFamily,
                  fontSize = 11.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            } else {
              TextButton(
                onClick = {
                  val pasted = clipboard.getText()?.text.orEmpty()
                  val sanitized = CallDialerHelper.sanitizeDialNumber(pasted).take(24)
                  if (sanitized.isNotBlank()) {
                    inputState = TextFieldValue(sanitized, TextRange(sanitized.length))
                    onDialNumberChange(sanitized)
                  } else {
                    onShowNotice("No phone number found in clipboard.")
                  }
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp).testTag("phone_dialpad_paste_btn"),
              ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp), tint = theme.primary)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = if (clipboardNumber.isNotBlank()) "Paste $clipboardNumber" else "Paste Number",
                  fontSize = 11.5.sp,
                  fontFamily = dialFontFamily,
                  color = theme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // ================================================================
      // ZONE 2: FIXED RESERVED MATCHING CONTACTS AREA (ZERO SHIFTING)
      // ================================================================
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(matchingSlotHeight)
            .testTag("phone_dialpad_matches_slot"),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (matches.isNotEmpty()) {
          Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              text = "Matching Contacts (${matches.size})",
              color = secondaryTextColor,
              fontFamily = dialFontFamily,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
            )
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(horizontal = 2.dp),
              modifier = Modifier.fillMaxWidth().testTag("phone_dialpad_matches"),
            ) {
              items(matches, key = { "${it.contact.id}_${it.contact.phoneNumber}" }) { match ->
                Surface(
                  color = theme.surface,
                  shape = RoundedCornerShape(14.dp),
                  modifier =
                    Modifier.widthIn(min = 180.dp, max = 232.dp)
                      .border(1.dp, theme.cardBorder, RoundedCornerShape(14.dp))
                      .clip(RoundedCornerShape(14.dp))
                      .clickable {
                        val cleaned = CallDialerHelper.sanitizeDialNumber(match.contact.phoneNumber).take(24)
                        inputState = TextFieldValue(cleaned, TextRange(cleaned.length))
                        onDialNumberChange(cleaned)
                      }
                      .testTag("phone_match_${match.contact.id}"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    ContactAvatar(
                      displayName = match.contact.name,
                      photoUri = match.contact.photoUri,
                      size = 32.dp,
                      address = match.contact.phoneNumber,
                      isSavedContact = true,
                      contactId = match.contact.contactId,
                      contactLookupKey = match.contact.lookupKey,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = match.contact.name,
                        color = textPrimaryColor,
                        fontFamily = dialFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = match.formattedNumber,
                        color = secondaryTextColor,
                        fontFamily = dialFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                      modifier =
                        Modifier.size(34.dp)
                          .clip(CircleShape)
                          .background(callGreen.copy(alpha = 0.16f))
                          .clickable { onCallNumber(match.contact.phoneNumber, selectedSubId) },
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.Default.Call,
                        contentDescription = "Call ${match.contact.name}",
                        tint = callGreen,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        } else {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(matchingSlotHeight - 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(theme.surface.copy(alpha = if (theme.isDark) 0.38f else 0.55f))
                .border(1.dp, theme.cardBorder.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text =
                if (dialNumber.isBlank()) "Matching contacts appear here as you dial"
                else "No matching saved contact",
              color = secondaryTextColor.copy(alpha = 0.72f),
              fontFamily = dialFontFamily,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Spacer(modifier = Modifier.weight(1f))

      // ================================================================
      // ZONE 3: FIXED NUMERIC KEYPAD CARD (Reference 2 aesthetic)
      // ================================================================
      Surface(
        shape = RoundedCornerShape(26.dp),
        color = theme.surface,
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, theme.cardBorder, RoundedCornerShape(26.dp))
            .testTag("phone_dialpad_keypad_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (compactHeight) 8.dp else 14.dp),
          verticalArrangement = Arrangement.spacedBy(rowGap),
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
                      .background(theme.background.copy(alpha = if (theme.isDark) 0.45f else 0.7f))
                      .border(1.dp, theme.cardBorder.copy(alpha = 0.65f), CircleShape)
                      .combinedClickable(
                        onClick = { insertTokenAtCursor(digit[0]) },
                        onLongClick =
                          if (isZero) {
                            { insertTokenAtCursor('+') }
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
                      color = keypadDigitColor,
                      fontFamily = dialFontFamily,
                      fontSize = ((if (compactHeight) 20f else 24f) + keypadFontScaleOffset.coerceIn(-2f, 2f)).sp,
                      fontWeight = if (phoneType.customEnabled) phoneType.fontWeight else FontWeight.SemiBold,
                      textAlign = TextAlign.Center,
                    )
                    if (letters.isNotEmpty()) {
                      Text(
                        text = letters,
                        color = secondaryTextColor,
                        fontFamily = dialFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.6.sp,
                      )
                    }
                  }
                }
              }
            }
          }

          // Bottom action row centered on large circular green Call button (Reference 2)
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            // Left: + key (long-press or tap) + optional SIM pill
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              modifier = Modifier.widthIn(min = 96.dp),
            ) {
              Box(
                modifier =
                  Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(theme.background.copy(alpha = if (theme.isDark) 0.55f else 0.75f))
                    .border(1.dp, theme.cardBorder, CircleShape)
                    .clickable { insertTokenAtCursor('+') }
                    .testTag("phone_dialpad_plus_btn"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "+",
                  color = keypadDigitColor,
                  fontFamily = dialFontFamily,
                  fontSize = 20.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
              if (activeSims.isNotEmpty()) {
                Box(
                  modifier =
                    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                      .clip(RoundedCornerShape(24.dp))
                      .background(theme.primary.copy(alpha = 0.12f))
                      .clickable(enabled = activeSims.size > 1, onClick = onOpenSimChooser)
                      .padding(horizontal = 8.dp)
                      .testTag("phone_dialpad_sim_btn"),
                  contentAlignment = Alignment.Center,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                      imageVector = Icons.Default.SimCard,
                      contentDescription = "Select SIM card",
                      tint = theme.primary,
                      modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                      text = if (selectedSim != null) "${selectedSim.slotIndex + 1}" else "SIM",
                      color = theme.primary,
                      fontFamily = dialFontFamily,
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
            }

            // Center: prominent circular green Call button (turns red for emergency)
            Box(
              modifier =
                Modifier.size(if (compactHeight) 58.dp else 64.dp)
                  .clip(CircleShape)
                  .background(
                    when {
                      isEmergencyNumber -> emergencyRed
                      isDialable -> callGreen
                      else -> callGreen.copy(alpha = 0.40f)
                    }
                  )
                  .clickable(enabled = isDialable) { onCallNumber(dialNumber, selectedSubId) }
                  .testTag("phone_dialpad_call_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Call,
                contentDescription = if (isEmergencyNumber) "Place emergency call" else "Place call",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
              )
            }

            // Right: quick SMS button
            Box(
              modifier = Modifier.widthIn(min = 96.dp),
              contentAlignment = Alignment.CenterEnd,
            ) {
              Box(
                modifier =
                  Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(theme.background.copy(alpha = if (theme.isDark) 0.55f else 0.75f))
                    .border(1.dp, theme.cardBorder, CircleShape)
                    .clickable(enabled = isDialable) { if (isDialable) onSendSms(dialNumber) }
                    .testTag("phone_dialpad_sms_btn"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Default.Sms,
                  contentDescription = "Send SMS to dialed number",
                  tint = if (isDialable) theme.primary else secondaryTextColor.copy(alpha = 0.45f),
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}
