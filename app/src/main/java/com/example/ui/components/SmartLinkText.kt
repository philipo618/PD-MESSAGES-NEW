package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.SmartLinkMatch
import com.example.domain.SmartLinkType
import com.example.domain.SmartLinks
import com.example.ui.theme.LocalPdTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartLinkText(
  text: String,
  style: TextStyle,
  textColor: Color,
  linkColor: Color,
  modifier: Modifier = Modifier,
  onNonLinkTap: () -> Unit = {},
  onLongPress: () -> Unit = {},
  onShowNotice: (String) -> Unit = {},
) {
  val context = LocalContext.current
  val theme = LocalPdTheme.current
  val matches = remember(text) { SmartLinks.detectAll(text) }
  val otpCodes = remember(text) { SmartLinks.extractOtpCodes(text) }

  var pendingUrlConfirm by remember { mutableStateOf<SmartLinkMatch?>(null) }
  var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

  val annotated: AnnotatedString =
    remember(text, matches, linkColor) {
      buildAnnotatedString {
        append(text)
        matches.forEachIndexed { idx, match ->
          addStyle(
            style =
              SpanStyle(
                color = linkColor,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium,
              ),
            start = match.start,
            end = match.end,
          )
          addStringAnnotation(
            tag = "SMART_LINK",
            annotation = idx.toString(),
            start = match.start,
            end = match.end,
          )
        }
      }
    }

  Column {
    androidx.compose.material3.Text(
      text = annotated,
      color = textColor,
      style = style,
      onTextLayout = { layoutResult = it },
      modifier =
        modifier.pointerInput(annotated, matches) {
          detectTapGestures(
            onLongPress = { onLongPress() },
            onTap = { tapOffset ->
              val layout = layoutResult
              if (layout == null || matches.isEmpty()) {
                onNonLinkTap()
                return@detectTapGestures
              }
              val offset = layout.getOffsetForPosition(tapOffset)
              val hit =
                annotated
                  .getStringAnnotations("SMART_LINK", offset, offset)
                  .firstOrNull()
                  ?.item
                  ?.toIntOrNull()
                  ?.let { matches.getOrNull(it) }

              if (hit == null) {
                onNonLinkTap()
              } else {
                when (hit.type) {
                  SmartLinkType.WEB_URL -> {
                    pendingUrlConfirm = hit
                  }
                  SmartLinkType.EMAIL -> {
                    val mailIntent =
                      Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(hit.resolvedTarget)}"))
                    runCatching { context.startActivity(mailIntent) }
                      .onFailure { onShowNotice("No email app available for ${hit.resolvedTarget}.") }
                  }
                  SmartLinkType.PHYSICAL_ADDRESS -> {
                    val mapIntent =
                      Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(hit.resolvedTarget)}"))
                    runCatching { context.startActivity(mapIntent) }
                      .onFailure { onShowNotice("No maps app available to open location.") }
                  }
                  SmartLinkType.PHONE_NUMBER -> {
                    val dialIntent =
                      Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(hit.resolvedTarget)}"))
                    runCatching { context.startActivity(dialIntent) }
                      .onFailure { onShowNotice("No phone dialer available to dial ${hit.resolvedTarget}.") }
                  }
                  SmartLinkType.CALENDAR_DATE -> {
                    val startMs = hit.suggestedEventMillis ?: System.currentTimeMillis()
                    val endMs = startMs + 60L * 60L * 1000L
                    val calIntent =
                      Intent(Intent.ACTION_INSERT)
                        .setData(CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
                        .putExtra(CalendarContract.Events.TITLE, "SMS Event (${hit.rawText})")
                        .putExtra(CalendarContract.Events.DESCRIPTION, text.take(240))
                    runCatching { context.startActivity(calIntent) }
                      .onFailure { onShowNotice("No calendar app found to add event.") }
                  }
                }
              }
            },
          )
        },
    )

    if (otpCodes.isNotEmpty()) {
      FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        otpCodes.forEach { code ->
          Surface(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
              cm?.setPrimaryClip(ClipData.newPlainText("OTP Code", code))
              onShowNotice("Copied code $code")
            },
            color = textColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, linkColor.copy(alpha = 0.35f)),
            modifier = Modifier.testTag("copy_otp_chip_$code"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy verification code",
                tint = linkColor,
                modifier = Modifier.size(13.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Copy code: $code",
                color = linkColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }
  }

  pendingUrlConfirm?.let { urlMatch ->
    AlertDialog(
      onDismissRequest = { pendingUrlConfirm = null },
      title = { Text("Open External Link?") },
      text = {
        Text(
          "You are about to open this web address in your browser:\n\n${urlMatch.resolvedTarget}\n\nOnly open links from senders you trust."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            pendingUrlConfirm = null
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(urlMatch.resolvedTarget))
            runCatching { context.startActivity(browserIntent) }
              .onFailure { onShowNotice("No browser found to open this link.") }
          },
          colors = ButtonDefaults.buttonColors(containerColor = theme.primary),
        ) {
          Text("Open Link", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingUrlConfirm = null }) { Text("Cancel") }
      },
    )
  }
}
