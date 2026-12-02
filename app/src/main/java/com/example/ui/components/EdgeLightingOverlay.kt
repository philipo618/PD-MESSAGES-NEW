package com.example.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPdTheme
import kotlin.math.cos
import kotlin.math.sin

enum class EdgeLightingStyle(val id: String, val label: String) {
  THEME("theme", "Match Theme"),
  NEON_BLUE("neon_blue", "Electric Blue"),
  EMERALD("emerald", "Emerald Pulse"),
  ROSE("rose", "Rose Glow"),
  SUNSET("sunset", "Amber Gold"),
  RAINBOW("rainbow", "Prism Spectrum"),
  ;

  companion object {
    fun fromId(id: String?): EdgeLightingStyle =
      entries.firstOrNull { it.id == id?.trim()?.lowercase() } ?: THEME
  }
}

@Composable
fun EdgeLightingOverlay(
  triggerKey: Long,
  enabled: Boolean,
  styleId: String,
  modifier: Modifier = Modifier,
) {
  if (!enabled || triggerKey <= 0L) return

  val theme = LocalPdTheme.current
  val alphaAnim = remember { Animatable(0f) }

  LaunchedEffect(triggerKey) {
    alphaAnim.snapTo(0f)
    alphaAnim.animateTo(1f, animationSpec = tween(220))
    alphaAnim.animateTo(0.85f, animationSpec = tween(1700))
    alphaAnim.animateTo(0f, animationSpec = tween(680))
  }

  val currentAlpha = alphaAnim.value
  if (currentAlpha <= 0.01f) return

  val infiniteTransition = rememberInfiniteTransition(label = "edge_lighting_sweep")
  val angle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 1500, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
    label = "edge_angle",
  )

  val colors =
    when (EdgeLightingStyle.fromId(styleId)) {
      EdgeLightingStyle.THEME -> listOf(theme.primary, theme.accent, theme.secondary, theme.primary)
      EdgeLightingStyle.NEON_BLUE -> listOf(Color(0xFF00E5FF), Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF00E5FF))
      EdgeLightingStyle.EMERALD -> listOf(Color(0xFF34D399), Color(0xFF10B981), Color(0xFFA7F3D0), Color(0xFF34D399))
      EdgeLightingStyle.ROSE -> listOf(Color(0xFFFF2A85), Color(0xFFFB7185), Color(0xFFF472B6), Color(0xFFFF2A85))
      EdgeLightingStyle.SUNSET -> listOf(Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFFFDE047), Color(0xFFF59E0B))
      EdgeLightingStyle.RAINBOW -> listOf(Color(0xFFFF3B30), Color(0xFFFFCC00), Color(0xFF34C759), Color(0xFF00C7BE), Color(0xFF007AFF), Color(0xFFAF52DE), Color(0xFFFF3B30))
    }

  Canvas(modifier = modifier.fillMaxSize()) {
    val rad = Math.toRadians(angle.toDouble())
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val r = maxOf(size.width, size.height) * 0.7f
    val start = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat())
    val end = Offset(cx - (cos(rad) * r).toFloat(), cy - (sin(rad) * r).toFloat())

    val brush = Brush.linearGradient(colors = colors, start = start, end = end)
    val outerWidth = 14.dp.toPx()
    val innerWidth = 4.dp.toPx()
    val corner = 26.dp.toPx()

    drawRoundRect(
      brush = brush,
      topLeft = Offset(outerWidth / 2f, outerWidth / 2f),
      size = Size(size.width - outerWidth, size.height - outerWidth),
      cornerRadius = CornerRadius(corner, corner),
      alpha = currentAlpha * 0.35f,
      style = Stroke(width = outerWidth),
    )
    drawRoundRect(
      brush = brush,
      topLeft = Offset(innerWidth / 2f, innerWidth / 2f),
      size = Size(size.width - innerWidth, size.height - innerWidth),
      cornerRadius = CornerRadius(corner, corner),
      alpha = currentAlpha * 0.95f,
      style = Stroke(width = innerWidth),
    )
  }
}
