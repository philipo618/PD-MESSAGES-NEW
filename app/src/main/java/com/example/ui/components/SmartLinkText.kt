package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.domain.SmartLinkMatch
import com.example.domain.SmartLinkType
import com.example.domain.SmartLinks
import com.example.ui.theme.LocalPdTheme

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
