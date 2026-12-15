package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPdTheme
import kotlin.math.cos
import kotlin.math.sin

enum class EdgeLightingStyle(val id: String, val label: String, val previewColor: Color) {
  THEME("theme", "Match Theme", Color(0xFFC026D3)),
  NEON_BLUE("neon_blue", "Electric Cyan", Color(0xFF00E5FF)),
  EMERALD("emerald", "Emerald Pulse", Color(0xFF10B981)),
  ROSE("rose", "Neon Pink", Color(0xFFFF2A85)),
  SUNSET("sunset", "Amber Gold", Color(0xFFF59E0B)),
  CRIMSON("crimson", "Crimson Alert", Color(0xFFEF4444)),
  RAINBOW("rainbow", "Prism Spectrum", Color(0xFF38BDF8)),
  ;

  companion object {
    fun fromId(id: String?): EdgeLightingStyle =
      entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: THEME
  }
}

enum class EdgeLightingPattern(val id: String, val label: String) {
  SWEEP("sweep", "Orbit Sweep"),
  PULSE("pulse", "Breathing Pulse"),
  DOUBLE_ORBIT("double_orbit", "Dual Comet"),
  NEON_WAVE("neon_wave", "Neon Wave"),
  ;

  companion object {
    fun fromId(id: String?): EdgeLightingPattern =
      entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: SWEEP
  }
}

@Composable
fun EdgeLightingOverlay(
  triggerKey: Long,
  enabled: Boolean,
  styleId: String,
  modifier: Modifier = Modifier,
  patternId: String = EdgeLightingPattern.SWEEP.id,
  durationSec: Int = 5,
  speed: Float = 1.0f,
  intensity: Float = 0.85f,
  continuous: Boolean = false,
) {
  if (!enabled || (!continuous && triggerKey <= 0L)) return

  val context = LocalContext.current
  val reduceMotion =
    remember(context) {
      runCatching {
        Settings.Global.getFloat(
          context.contentResolver,
          Settings.Global.ANIMATOR_DURATION_SCALE,
          1f,
        ) == 0f
      }.getOrDefault(false)
    }

  val theme = LocalPdTheme.current
  val alphaAnim = remember { Animatable(if (continuous) 1f else 0f) }
  val safeDurationMs = (durationSec.coerceIn(2, 15) * 1000L)
  val safeSpeed = speed.coerceIn(0.5f, 2.0f)
  val safeIntensity = intensity.coerceIn(0.25f, 1.0f)
  val pattern = remember(patternId) { EdgeLightingPattern.fromId(patternId) }

  LaunchedEffect(triggerKey, continuous, safeDurationMs) {
    if (continuous) {
      alphaAnim.snapTo(1f)
    } else {
      alphaAnim.snapTo(0f)
      alphaAnim.animateTo(1f, animationSpec = tween(220))
      val holdMs = (safeDurationMs - 850L).coerceAtLeast(1000L).toInt()
      alphaAnim.animateTo(0.88f, animationSpec = tween(holdMs))
      alphaAnim.animateTo(0f, animationSpec = tween(630))
    }
  }

  val currentAlpha = alphaAnim.value * safeIntensity
  if (currentAlpha <= 0.01f) return

  val cycleMillis = (1600f / safeSpeed).toInt().coerceIn(500, 3500)
  val angle: Float
  val pulseFactor: Float
  if (reduceMotion) {
    angle = 45f
    pulseFactor = 0.85f
  } else {
    val infiniteTransition = rememberInfiniteTransition(label = "edge_lighting_anim")
    val animAngle by infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = cycleMillis, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "edge_angle",
    )
    val animPulse by infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1.0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = (cycleMillis * 0.7f).toInt().coerceAtLeast(350), easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "edge_pulse",
    )
    angle = animAngle
    pulseFactor = animPulse
  }

  val baseColors =
    when (EdgeLightingStyle.fromId(styleId)) {
      EdgeLightingStyle.THEME -> listOf(theme.primary, theme.accent, theme.secondary, theme.primary)
      EdgeLightingStyle.NEON_BLUE -> listOf(Color(0xFF00E5FF), Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF00E5FF))
      EdgeLightingStyle.EMERALD -> listOf(Color(0xFF34D399), Color(0xFF10B981), Color(0xFFA7F3D0), Color(0xFF34D399))
      EdgeLightingStyle.ROSE -> listOf(Color(0xFFFF2A85), Color(0xFFFB7185), Color(0xFFF472B6), Color(0xFFFF2A85))
      EdgeLightingStyle.SUNSET -> listOf(Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFFFDE047), Color(0xFFF59E0B))
      EdgeLightingStyle.CRIMSON -> listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFCA5A5), Color(0xFFEF4444))
      EdgeLightingStyle.RAINBOW -> listOf(Color(0xFFFF3B30), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF3B30))
    }

  Canvas(modifier = modifier.fillMaxSize()) {
    val rad = Math.toRadians(angle.toDouble())
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = maxOf(size.width, size.height) * 0.72f
    val start = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat())
    val end = Offset(cx - (cos(rad) * r).toFloat(), cy - (sin(rad) * r).toFloat())

    val brush =
      when (pattern) {
        EdgeLightingPattern.SWEEP -> Brush.linearGradient(colors = baseColors, start = start, end = end)
        EdgeLightingPattern.PULSE -> Brush.linearGradient(colors = baseColors, start = Offset.Zero, end = Offset(size.width, size.height))
        EdgeLightingPattern.DOUBLE_ORBIT -> {
          val dualColors = listOf(baseColors.first(), Color.Transparent, baseColors[1], baseColors.last(), Color.Transparent, baseColors.first())
          Brush.linearGradient(colors = dualColors, start = start, end = end)
        }
        EdgeLightingPattern.NEON_WAVE -> {
          val waveColors = baseColors + baseColors.reversed()
          Brush.linearGradient(colors = waveColors, start = Offset(start.x, 0f), end = Offset(end.x, size.height))
        }
      }

    val effectiveAlpha =
      when (pattern) {
        EdgeLightingPattern.PULSE -> currentAlpha * pulseFactor
        EdgeLightingPattern.NEON_WAVE -> currentAlpha * (0.65f + 0.35f * pulseFactor)
        else -> currentAlpha
      }

    val outerWidth = (10f + 8f * safeIntensity).dp.toPx()
    val innerWidth = (3f + 2f * safeIntensity).dp.toPx()
    val corner = 26.dp.toPx()

    drawRoundRect(
      brush = brush,
      topLeft = Offset(outerWidth / 2f, outerWidth / 2f),
      size = Size(size.width - outerWidth, size.height - outerWidth),
      cornerRadius = CornerRadius(corner, corner),
      alpha = (effectiveAlpha * 0.36f).coerceIn(0f, 1f),
      style = Stroke(width = outerWidth),
    )
    drawRoundRect(
      brush = brush,
      topLeft = Offset(innerWidth / 2f, innerWidth / 2f),
      size = Size(size.width - innerWidth, size.height - innerWidth),
      cornerRadius = CornerRadius(corner, corner),
      alpha = (effectiveAlpha * 0.96f).coerceIn(0f, 1f),
      style = Stroke(width = innerWidth),
    )
  }
}
