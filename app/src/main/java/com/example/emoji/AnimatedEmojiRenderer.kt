package com.example.emoji

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.ui.components.rememberReducedMotion

/**
 * Renders a genuine offline Google Noto Emoji Animation Lottie asset when bundled locally,
 * respecting Android lifecycle visibility and reduced-motion accessibility settings.
 * Falls back seamlessly to the native Unicode emoji when no bundled asset exists or fails to parse.
 */
@Composable
fun NotoAnimatedEmoji(
  emoji: String,
  size: Dp = 44.dp,
  isPlaying: Boolean = true,
  iterations: Int = LottieConstants.IterateForever,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val reducedMotion = rememberReducedMotion()

  var isLifecycleResumed by remember(lifecycleOwner) {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
  }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, _ ->
      isLifecycleResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val entry = remember(emoji, context) {
    AnimatedEmojiCatalog.findAssetForEmoji(emoji, context)
  }

  val fallbackFontSp = remember(size) { (size.value * 0.72f).coerceIn(18f, 64f).sp }

  if (entry == null) {
    Box(
      modifier = modifier.size(size).semantics { contentDescription = "Emoji $emoji" },
      contentAlignment = Alignment.Center,
    ) {
      Text(text = emoji, fontSize = fallbackFontSp)
    }
    return
  }

  val compositionResult = rememberLottieComposition(
    spec = LottieCompositionSpec.Asset(entry.assetPath),
  )
  val composition = compositionResult.value
  val shouldAnimate = isPlaying && isLifecycleResumed && !reducedMotion && composition != null

  val progress by animateLottieCompositionAsState(
    composition = composition,
    isPlaying = shouldAnimate,
    iterations = iterations,
    restartOnPlay = false,
  )

  Box(
    modifier =
      modifier
        .size(size)
        .semantics { contentDescription = "${entry.name.replace('_', ' ')} animated emoji" }
        .testTag("noto_emoji_${entry.codepoints}"),
    contentAlignment = Alignment.Center,
  ) {
    if (composition != null && !compositionResult.isFailure) {
      LottieAnimation(
        composition = composition,
        progress = { if (reducedMotion) 0.5f else progress },
        modifier = Modifier.size(size),
      )
    } else {
      Text(text = emoji, fontSize = fallbackFontSp)
    }
  }
}
