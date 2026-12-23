package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.LocalPdThemeAnimationsEnabled
import com.example.ui.theme.PdThemeSpec
import com.example.ui.theme.ThemeAnimationKind
import com.example.ui.theme.ThemeArtworkStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Returns true only when ambient theme animations should actively run:
 * - In-app "Theme Animations" toggle is enabled
 * - System animator duration scale is not zero (reduced motion)
 * - Current lifecycle owner is at least STARTED (pauses automatically in background)
 */
@Composable
fun rememberThemeMotionActive(): Boolean {
  val appToggleEnabled = LocalPdThemeAnimationsEnabled.current
  val systemReducedMotion = rememberReducedMotion()
  val lifecycleOwner = LocalLifecycleOwner.current
  var isStarted by remember(lifecycleOwner) {
    mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, _ ->
      isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  return appToggleEnabled && !systemReducedMotion && isStarted
}

private data class AmbientParticle(
  val x: Float,
  val y: Float,
  val radiusDp: Float,
  val speed: Float,
  val phase: Float,
  val drift: Float,
  val alpha: Float,
)

private fun buildParticles(seed: Int, count: Int, minR: Float = 1.0f, maxR: Float = 2.8f): List<AmbientParticle> {
  val rng = Random(seed)
  return List(count) {
    AmbientParticle(
      x = rng.nextFloat(),
      y = rng.nextFloat(),
      radiusDp = minR + rng.nextFloat() * (maxR - minR),
      speed = 0.55f + rng.nextFloat() * 0.9f,
      phase = rng.nextFloat() * (2f * PI.toFloat()),
      drift = 0.015f + rng.nextFloat() * 0.045f,
      alpha = 0.25f + rng.nextFloat() * 0.55f,
    )
  }
}

/**
 * Reusable, lifecycle-aware, offline Jetpack Compose ambient backdrop for all 16 themes.
 * Christmas Midnight delegates verbatim to the preserved ChristmasConversationBackdrop + ChristmasSnowOverlay.
 */
@Composable
fun ThemeAmbientBackdrop(
  themeSpec: PdThemeSpec,
  modifier: Modifier = Modifier,
  intensity: Float = 1f,
  showGreetingWatermark: Boolean = false,
) {
  if (themeSpec.isFestiveChristmas) {
    ChristmasConversationBackdrop(
      modifier = modifier,
      showGreetingWatermark = showGreetingWatermark,
    )
    if (rememberThemeMotionActive()) {
      ChristmasSnowOverlay(modifier = modifier, density = 0.24f * intensity.coerceIn(0.4f, 1.2f))
    }
    return
  }

  val motionActive = rememberThemeMotionActive()
  val particles = remember(themeSpec.id) {
    when (themeSpec.animationKind) {
      ThemeAnimationKind.SAKURA_PETALS -> buildParticles(1201, 14, minR = 2.6f, maxR = 4.6f)
      ThemeAnimationKind.LAVA_EMBERS -> buildParticles(1401, 16, minR = 1.2f, maxR = 2.6f)
      ThemeAnimationKind.DESERT_SAND -> buildParticles(1501, 18, minR = 0.9f, maxR = 2.0f)
      ThemeAnimationKind.GOLD_STARDUST -> buildParticles(701, 16, minR = 1.0f, maxR = 2.3f)
      ThemeAnimationKind.BOTANICAL_LIGHT -> buildParticles(801, 12, minR = 1.2f, maxR = 2.6f)
      ThemeAnimationKind.OCEAN_CAUSTICS -> buildParticles(1001, 14, minR = 1.5f, maxR = 3.8f)
      ThemeAnimationKind.ROSE_GOLD_SHIMMER -> buildParticles(1101, 12, minR = 1.4f, maxR = 3.2f)
      ThemeAnimationKind.ARCTIC_SHIMMER -> buildParticles(1301, 14, minR = 1.1f, maxR = 2.4f)
      ThemeAnimationKind.TWILIGHT_CONSTELLATION -> buildParticles(401, 16, minR = 0.9f, maxR = 2.0f)
      else -> buildParticles(themeSpec.id.hashCode(), 10, minR = 1.0f, maxR = 2.2f)
    }
  }

  val phase =
    if (motionActive) {
      val transition = rememberInfiniteTransition(label = "theme_backdrop_${themeSpec.id}")
      val animatedPhase by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = backdropCycleMs(themeSpec.animationKind), easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "theme_phase_${themeSpec.id}",
        )
      animatedPhase
    } else {
      0.22f
    }

  Canvas(modifier = modifier.fillMaxSize()) {
    val alphaScale = (if (themeSpec.isDark) 0.24f else 0.16f) * intensity.coerceIn(0.3f, 1.8f)
    drawThemeAnimatedLayer(
      themeSpec = themeSpec,
      phase = phase,
      particles = particles,
      baseAlpha = alphaScale,
      isHeader = false,
    )
  }
}

/**
 * Subtle, restrained animated sheen/accent overlay for PdGradientHeader across all themes.
 * Christmas Midnight delegates verbatim to the preserved ChristmasHeaderDecoration.
 */
@Composable
fun ThemeHeaderAmbientOverlay(
  themeSpec: PdThemeSpec,
  modifier: Modifier = Modifier,
) {
  if (themeSpec.isFestiveChristmas) {
    ChristmasHeaderDecoration(modifier = modifier)
    return
  }

  val motionActive = rememberThemeMotionActive()
  val particles = remember(themeSpec.id) { buildParticles(themeSpec.id.hashCode() xor 0x55AA, 6, 0.9f, 1.8f) }

  val phase =
    if (motionActive) {
      val transition = rememberInfiniteTransition(label = "theme_header_${themeSpec.id}")
      val animated by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 12000, easing = LinearEasing),
              repeatMode = RepeatMode.Restart,
            ),
          label = "theme_header_phase_${themeSpec.id}",
        )
      animated
    } else {
      0.18f
    }

  Canvas(modifier = modifier.fillMaxSize()) {
    drawThemeAnimatedLayer(
      themeSpec = themeSpec,
      phase = phase,
      particles = particles,
      baseAlpha = if (themeSpec.isDark) 0.26f else 0.16f,
      isHeader = true,
    )
  }
}

private fun backdropCycleMs(kind: ThemeAnimationKind): Int =
  when (kind) {
    ThemeAnimationKind.AMOLED_BREATH -> 14000
    ThemeAnimationKind.SOFT_WAVES -> 12000
    ThemeAnimationKind.TWILIGHT_CONSTELLATION -> 16000
    ThemeAnimationKind.AURORA_RIBBONS -> 13000
    ThemeAnimationKind.NEON_GRID_PULSE -> 9000
    ThemeAnimationKind.GOLD_STARDUST -> 15000
    ThemeAnimationKind.BOTANICAL_LIGHT -> 13500
    ThemeAnimationKind.SUNSET_GLOW -> 14000
    ThemeAnimationKind.OCEAN_CAUSTICS -> 12500
    ThemeAnimationKind.ROSE_GOLD_SHIMMER -> 11000
    ThemeAnimationKind.SAKURA_PETALS -> 16000
    ThemeAnimationKind.ARCTIC_SHIMMER -> 12000
    ThemeAnimationKind.LAVA_EMBERS -> 11500
    ThemeAnimationKind.DESERT_SAND -> 14500
    ThemeAnimationKind.PEARL_IRIDESCENCE -> 13500
    ThemeAnimationKind.CHRISTMAS_SNOW -> 16000
  }

private fun DrawScope.drawThemeAnimatedLayer(
  themeSpec: PdThemeSpec,
  phase: Float,
  particles: List<AmbientParticle>,
  baseAlpha: Float,
  isHeader: Boolean,
) {
  val w = size.width
  val h = size.height
  if (w <= 0f || h <= 0f) return
  val tau = 2f * PI.toFloat()
  val angle = phase * tau

  when (themeSpec.animationKind) {
    ThemeAnimationKind.CHRISTMAS_SNOW -> {
      // Handled by ChristmasDecorations.kt
    }

    ThemeAnimationKind.SOFT_WAVES -> {
      val drift = sin(angle) * w * 0.06f
      val wavePath =
        Path().apply {
          moveTo(0f, h * 0.62f)
          cubicTo(
            w * 0.28f + drift,
            h * 0.44f,
            w * 0.68f - drift,
            h * 0.80f,
            w,
            h * 0.56f,
          )
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(
        path = wavePath,
        brush =
          Brush.verticalGradient(
            listOf(
              if (isHeader) Color.White.copy(alpha = baseAlpha * 0.65f)
              else themeSpec.accent.copy(alpha = baseAlpha * 0.55f),
              Color.Transparent,
            )
          ),
      )
      val sweepX = ((phase * 1.4f) % 1.4f - 0.2f) * w
      drawCircle(
        brush = Brush.radialGradient(listOf(Color.White.copy(alpha = baseAlpha * 0.45f), Color.Transparent)),
        radius = maxOf(w, h) * 0.36f,
        center = Offset(sweepX, h * 0.25f),
      )
    }

    ThemeAnimationKind.AMOLED_BREATH -> {
      // Ultra-minimal OLED-safe glow: keeps almost all pixels pure #000000
      val pulse = 0.6f + 0.4f * sin(angle)
      val glowAlpha = baseAlpha * 0.35f * pulse
      val cx = w * (0.5f + 0.08f * cos(angle))
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(themeSpec.primary.copy(alpha = glowAlpha), Color.Transparent),
            center = Offset(cx, if (isHeader) h else h * 0.05f),
            radius = maxOf(w, h) * 0.55f,
          ),
        radius = maxOf(w, h) * 0.55f,
        center = Offset(cx, if (isHeader) h else h * 0.05f),
      )
    }

    ThemeAnimationKind.TWILIGHT_CONSTELLATION -> {
      val mistX = w * (0.5f + 0.14f * sin(angle))
      drawCircle(
        brush = Brush.radialGradient(listOf(themeSpec.accent.copy(alpha = baseAlpha * 0.45f), Color.Transparent)),
        radius = maxOf(w, h) * 0.52f,
        center = Offset(mistX, h * (if (isHeader) 0.5f else 0.28f)),
      )
      particles.forEachIndexed { idx, p ->
        val twinkle = 0.45f + 0.55f * (0.5f + 0.5f * sin(angle * (1f + idx % 2) + p.phase))
        drawCircle(
          color = Color(0xFFDBEAFE),
          radius = p.radiusDp.dp.toPx(),
          center = Offset(p.x * w, p.y * h),
          alpha = (p.alpha * twinkle * baseAlpha * 2.2f).coerceIn(0f, 0.72f),
        )
      }
    }

    ThemeAnimationKind.AURORA_RIBBONS -> {
      val bands =
        listOf(
          Triple(0.18f, Color(0xFF34D399), 0f),
          Triple(0.36f, Color(0xFF2DD4BF), 1.9f),
          Triple(0.54f, Color(0xFF818CF8), 3.7f),
        )
      bands.forEach { (yFrac, color, offsetPhase) ->
        val shift = sin(angle + offsetPhase) * h * (if (isHeader) 0.16f else 0.08f)
        val bandPath =
          Path().apply {
            val baseY = h * yFrac + shift
            moveTo(0f, baseY)
            cubicTo(
              w * 0.3f,
              baseY - h * 0.14f + cos(angle + offsetPhase) * h * 0.05f,
              w * 0.7f,
              baseY + h * 0.14f,
              w,
              baseY - h * 0.06f,
            )
            lineTo(w, baseY + h * (if (isHeader) 0.42f else 0.18f))
            cubicTo(w * 0.68f, baseY + h * 0.28f, w * 0.3f, baseY + h * 0.04f, 0f, baseY + h * 0.22f)
            close()
          }
        drawPath(
          path = bandPath,
          brush =
            Brush.verticalGradient(
              listOf(color.copy(alpha = 0f), color.copy(alpha = baseAlpha * 0.95f), color.copy(alpha = 0f))
            ),
        )
      }
    }

    ThemeAnimationKind.NEON_GRID_PULSE -> {
      val horizonY = if (isHeader) h * 0.85f else h * 0.56f
      val pulse = 0.65f + 0.35f * sin(angle * 2f)
      val cyan = Color(0xFF22D3EE).copy(alpha = baseAlpha * 0.85f * pulse)
      val magenta = Color(0xFFEC4899).copy(alpha = baseAlpha * 0.55f)
      drawCircle(
        brush = Brush.radialGradient(listOf(magenta, Color.Transparent)),
        radius = maxOf(w, h) * 0.42f,
        center = Offset(w * 0.5f, horizonY),
      )
      if (!isHeader) {
        val cols = 7
        for (i in 0..cols) {
          val xBottom = (i / cols.toFloat()) * w
          val xTop = w * 0.5f + (xBottom - w * 0.5f) * 0.22f
          drawLine(cyan.copy(alpha = baseAlpha * 0.4f), Offset(xTop, horizonY), Offset(xBottom, h), strokeWidth = 1.dp.toPx())
        }
        val rows = 5
        for (r in 0 until rows) {
          val t = ((r / rows.toFloat()) + phase) % 1f
          val y = horizonY + t * t * (h - horizonY)
          drawLine(cyan.copy(alpha = baseAlpha * 0.5f * t), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
      }
      val scanY = ((phase * 1.2f) % 1f) * h
      drawLine(cyan.copy(alpha = baseAlpha * 0.95f), Offset(0f, scanY), Offset(w, scanY), strokeWidth = 1.4.dp.toPx())
    }

    ThemeAnimationKind.GOLD_STARDUST -> {
      val cx = w * (0.68f + 0.08f * cos(angle))
      val cy = h * (if (isHeader) 0.35f else 0.24f)
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFC084FC).copy(alpha = baseAlpha * 0.72f), Color.Transparent)),
        radius = maxOf(w, h) * 0.46f,
        center = Offset(cx, cy),
      )
      particles.forEachIndexed { idx, p ->
        val yProgress = (p.y - phase * p.speed + 2f) % 1f
        val xPos = ((p.x + sin(angle + p.phase) * p.drift * 0.5f) + 1f) % 1f
        val twinkle = 0.4f + 0.6f * (0.5f + 0.5f * sin(angle * 2f + p.phase))
        val color = if (idx % 3 == 0) Color(0xFFFDE68A) else Color(0xFFF5C451)
        drawCircle(
          color = color,
          radius = p.radiusDp.dp.toPx(),
          center = Offset(xPos * w, yProgress * h),
          alpha = (p.alpha * twinkle * baseAlpha * 2.5f).coerceIn(0f, 0.78f),
        )
      }
    }

    ThemeAnimationKind.BOTANICAL_LIGHT -> {
      val sway = sin(angle) * w * 0.06f
      val ray1 =
        Path().apply {
          moveTo(w * 0.14f + sway, 0f)
          lineTo(w * 0.38f + sway, 0f)
          lineTo(w * 0.62f - sway * 0.5f, h)
          lineTo(w * 0.26f - sway * 0.5f, h)
          close()
        }
      drawPath(
        ray1,
        brush = Brush.verticalGradient(listOf(Color(0xFF34D399).copy(alpha = baseAlpha * 0.72f), Color.Transparent)),
      )
      particles.forEachIndexed { idx, p ->
        val px = ((p.x + sin(angle + p.phase) * p.drift) + 1f) % 1f
        val py = ((p.y + cos(angle + p.phase * 0.7f) * 0.03f) + 1f) % 1f
        val glow = 0.45f + 0.55f * sin(angle * 2f + p.phase)
        drawCircle(
          color = if (idx % 2 == 0) Color(0xFFF3C969) else Color(0xFF6EE7B7),
          radius = p.radiusDp.dp.toPx(),
          center = Offset(px * w, py * h),
          alpha = (p.alpha * glow.coerceAtLeast(0.15f) * baseAlpha * 2.4f).coerceIn(0f, 0.72f),
        )
      }
    }

    ThemeAnimationKind.SUNSET_GLOW -> {
      val breathe = 0.88f + 0.12f * sin(angle)
      val sunCenter = Offset(w * (0.50f + 0.06f * cos(angle)), if (isHeader) h * 0.95f else h * 0.52f)
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(
              Color(0xFFFBBF24).copy(alpha = baseAlpha * 0.95f),
              Color(0xFFEA580C).copy(alpha = baseAlpha * 0.45f),
              Color.Transparent,
            )
          ),
        radius = maxOf(w, h) * 0.52f * breathe,
        center = sunCenter,
      )
      drawRect(
        brush =
          Brush.verticalGradient(
            listOf(
              Color.Transparent,
              Color(0xFFEA580C).copy(alpha = baseAlpha * 0.25f * breathe),
              Color(0xFF881337).copy(alpha = baseAlpha * 0.35f),
            )
          )
      )
    }

    ThemeAnimationKind.OCEAN_CAUSTICS -> {
      for (i in 0..2) {
        val offset = i * 2.1f
        val topX = w * (0.18f + i * 0.30f) + sin(angle + offset) * w * 0.05f
        val ray =
          Path().apply {
            moveTo(topX, 0f)
            lineTo(topX + w * 0.14f, 0f)
            lineTo(topX + w * 0.28f, h)
            lineTo(topX + w * 0.06f, h)
            close()
          }
        drawPath(
          ray,
          brush = Brush.verticalGradient(listOf(Color(0xFF22D3EE).copy(alpha = baseAlpha * 0.62f), Color.Transparent)),
        )
      }
      if (!isHeader) {
        particles.forEach { p ->
          val py = (p.y - phase * p.speed + 2f) % 1f
          val px = ((p.x + sin(angle * 2f + p.phase) * 0.02f) + 1f) % 1f
          drawCircle(
            color = Color(0xFFCCFBF1),
            radius = p.radiusDp.dp.toPx(),
            center = Offset(px * w, py * h),
            alpha = (p.alpha * baseAlpha * 1.6f).coerceIn(0f, 0.45f),
          )
        }
      }
    }

    ThemeAnimationKind.ROSE_GOLD_SHIMMER -> {
      val sweep = ((phase * 1.5f) % 1.5f - 0.25f) * w
      drawRect(
        brush =
          Brush.linearGradient(
            colors = listOf(Color.Transparent, Color(0xFFF3C6B8).copy(alpha = baseAlpha * 0.78f), Color.Transparent),
            start = Offset(sweep - w * 0.25f, 0f),
            end = Offset(sweep + w * 0.25f, h),
          )
      )
      particles.forEach { p ->
        val twinkle = (0.5f + 0.5f * sin(angle * 2f + p.phase))
        val cx = p.x * w
        val cy = p.y * h
        val r = p.radiusDp.dp.toPx() * (0.7f + 0.5f * twinkle)
        val a = (p.alpha * twinkle * baseAlpha * 2.4f).coerceIn(0f, 0.70f)
        drawLine(Color(0xFFFCE4DB), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1.dp.toPx(), alpha = a)
        drawLine(Color(0xFFFCE4DB), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1.dp.toPx(), alpha = a)
      }
    }

    ThemeAnimationKind.SAKURA_PETALS -> {
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFF9A8C9).copy(alpha = baseAlpha * 0.7f), Color.Transparent)),
        radius = maxOf(w, h) * 0.48f,
        center = Offset(w * 0.85f, h * 0.14f),
      )
      particles.forEachIndexed { idx, p ->
        val py = (p.y + phase * p.speed) % 1f
        val px = ((p.x + sin(angle + p.phase) * p.drift * 1.4f) + 1f) % 1f
        val cx = px * w
        val cy = py * h
        val rot = (phase * 360f * (if (idx % 2 == 0) 1f else -1f)) + idx * 35f
        val pw = p.radiusDp.dp.toPx() * 2.0f
        val ph = p.radiusDp.dp.toPx() * 1.25f
        rotate(degrees = rot, pivot = Offset(cx, cy)) {
          drawOval(
            color = if (isHeader) Color(0xFFFFE4EC) else Color(0xFFF472B6),
            topLeft = Offset(cx - pw / 2f, cy - ph / 2f),
            size = Size(pw, ph),
            alpha = (p.alpha * baseAlpha * (if (isHeader) 2.2f else 3.0f)).coerceIn(0f, 0.65f),
          )
        }
      }
    }

    ThemeAnimationKind.ARCTIC_SHIMMER -> {
      val sweep = ((phase * 1.3f) % 1.3f - 0.15f) * w
      drawRect(
        brush =
          Brush.linearGradient(
            colors = listOf(Color.Transparent, Color.White.copy(alpha = baseAlpha * 1.15f), Color(0xFF7DD3FC).copy(alpha = baseAlpha * 0.45f), Color.Transparent),
            start = Offset(sweep - w * 0.30f, 0f),
            end = Offset(sweep + w * 0.25f, h),
          )
      )
      particles.forEach { p ->
        val py = (p.y + phase * p.speed * 0.55f) % 1f
        val px = ((p.x + cos(angle + p.phase) * 0.015f) + 1f) % 1f
        val glint = 0.4f + 0.6f * (0.5f + 0.5f * sin(angle * 2f + p.phase))
        drawCircle(
          color = if (isHeader) Color.White else Color(0xFF38BDF8),
          radius = p.radiusDp.dp.toPx(),
          center = Offset(px * w, py * h),
          alpha = (p.alpha * glint * baseAlpha * 2.4f).coerceIn(0f, 0.62f),
        )
      }
    }

    ThemeAnimationKind.LAVA_EMBERS -> {
      val pulse = 0.72f + 0.28f * sin(angle * 1.5f)
      drawCircle(
        brush =
          Brush.radialGradient(
            listOf(
              Color(0xFFF97316).copy(alpha = baseAlpha * 0.95f * pulse),
              Color(0xFFDC2626).copy(alpha = baseAlpha * 0.50f * pulse),
              Color.Transparent,
            )
          ),
        radius = maxOf(w, h) * 0.55f,
        center = Offset(w * 0.5f, h * (if (isHeader) 1.05f else 0.96f)),
      )
      particles.forEachIndexed { idx, p ->
        val py = (p.y - phase * p.speed + 2f) % 1f
        val px = ((p.x + sin(angle * 1.5f + p.phase) * p.drift) + 1f) % 1f
        val fade = (py * 1.4f).coerceIn(0.15f, 1f)
        drawCircle(
          color = if (idx % 3 == 0) Color(0xFFFDE047) else Color(0xFFFB923C),
          radius = p.radiusDp.dp.toPx(),
          center = Offset(px * w, py * h),
          alpha = (p.alpha * fade * baseAlpha * 2.8f).coerceIn(0f, 0.75f),
        )
      }
    }

    ThemeAnimationKind.DESERT_SAND -> {
      if (!isHeader) {
        val drift = sin(angle) * w * 0.04f
        val dune =
          Path().apply {
            moveTo(0f, h * 0.72f)
            cubicTo(w * 0.3f + drift, h * 0.60f, w * 0.68f - drift, h * 0.84f, w, h * 0.68f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
          }
        drawPath(
          dune,
          brush = Brush.verticalGradient(listOf(Color(0xFFF59E0B).copy(alpha = baseAlpha * 0.45f), Color.Transparent)),
        )
      }
      particles.forEach { p ->
        val px = (p.x + phase * p.speed) % 1f
        val py = ((p.y + sin(angle + p.phase) * 0.025f) + 1f) % 1f
        drawCircle(
          color = Color(0xFFFCD34D),
          radius = p.radiusDp.dp.toPx(),
          center = Offset(px * w, py * h),
          alpha = (p.alpha * baseAlpha * 2.3f).coerceIn(0f, 0.60f),
        )
      }
    }

    ThemeAnimationKind.PEARL_IRIDESCENCE -> {
      val cx1 = w * (0.28f + 0.16f * sin(angle))
      val cx2 = w * (0.76f - 0.16f * cos(angle))
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFC4B5FD).copy(alpha = baseAlpha * 0.90f), Color.Transparent)),
        radius = maxOf(w, h) * 0.46f,
        center = Offset(cx1, h * 0.30f),
      )
      drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFE6D5B8).copy(alpha = baseAlpha * 0.95f), Color.Transparent)),
        radius = maxOf(w, h) * 0.44f,
        center = Offset(cx2, h * 0.68f),
      )
    }
  }
}

/**
 * Rich, distinct swatch artwork drawn inside each Theme Gallery card (all 16 themes).
 */
fun DrawScope.drawEnhancedThemeSwatchArtwork(themeSpec: PdThemeSpec, ambientAlpha: Float = 1f) {
  val w = size.width
  val h = size.height

  drawRect(
    brush =
      Brush.linearGradient(
        colors = listOf(themeSpec.swatchStart, themeSpec.swatchMid, themeSpec.swatchEnd),
        start = Offset(0f, 0f),
        end = Offset(w, h),
      ),
    alpha = ambientAlpha,
  )

  when (themeSpec.artworkStyle) {
    ThemeArtworkStyle.CHRISTMAS_MIDNIGHT -> drawChristmasSwatchArtwork(ambientAlpha = ambientAlpha)

    ThemeArtworkStyle.BLUE_WAVES,
    ThemeArtworkStyle.BLACK_WAVES,
    ThemeArtworkStyle.DARK_BLUE_WAVES -> {
      val wave1 =
        Path().apply {
          moveTo(0f, h * 0.44f)
          cubicTo(w * 0.30f, h * 0.22f, w * 0.65f, h * 0.64f, w, h * 0.36f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(wave1, color = Color.White.copy(alpha = 0.14f * ambientAlpha))
      val wave2 =
        Path().apply {
          moveTo(0f, h * 0.68f)
          cubicTo(w * 0.38f, h * 0.50f, w * 0.72f, h * 0.85f, w, h * 0.64f)
          lineTo(w, h)
          lineTo(0f, h)
          close()
        }
      drawPath(wave2, color = themeSpec.accent.copy(alpha = 0.26f * ambientAlpha))
      if (themeSpec.artworkStyle == ThemeArtworkStyle.DARK_BLUE_WAVES) {
        listOf(Offset(w * 0.24f, h * 0.20f), Offset(w * 0.72f, h * 0.24f), Offset(w * 0.50f, h * 0.14f)).forEach {
          drawCircle(Color(0xFFDBEAFE), radius = 1.4.dp.toPx(), center = it, alpha = 0.85f * ambientAlpha)
        }
      }
    }

    ThemeArtworkStyle.AURORA_RIBBONS -> {
      val ribbon1 =
        Path().apply {
          moveTo(0f, h * 0.54f)
          cubicTo(w * 0.28f, h * 0.14f, w * 0.68f, h * 0.64f, w, h * 0.22f)
          lineTo(w, h * 0.48f)
          cubicTo(w * 0.68f, h * 0.84f, w * 0.28f, h * 0.38f, 0f, h * 0.72f)
          close()
        }
      drawPath(ribbon1, Brush.horizontalGradient(listOf(Color(0xFF34D399), Color(0xFF2DD4BF), Color(0xFF818CF8))), alpha = 0.65f * ambientAlpha)
      listOf(Offset(w * 0.20f, h * 0.18f), Offset(w * 0.78f, h * 0.16f)).forEach {
        drawCircle(Color.White, radius = 1.3.dp.toPx(), center = it, alpha = 0.85f * ambientAlpha)
      }
    }

    ThemeArtworkStyle.CYBER_NEON_GRID -> {
      val hy = h * 0.52f
      drawCircle(Brush.radialGradient(listOf(Color(0xFFEC4899).copy(alpha = 0.7f), Color.Transparent)), radius = w * 0.34f, center = Offset(w * 0.5f, hy), alpha = ambientAlpha)
      for (i in 0..4) {
        val bx = w * (i / 4f)
        val tx = w * 0.5f + (bx - w * 0.5f) * 0.24f
        drawLine(Color(0xFF22D3EE).copy(alpha = 0.68f * ambientAlpha), Offset(tx, hy), Offset(bx, h), strokeWidth = 1.1.dp.toPx())
      }
      listOf(0.58f, 0.68f, 0.80f).forEach { yf ->
        drawLine(Color(0xFF22D3EE).copy(alpha = 0.58f * ambientAlpha), Offset(0f, h * yf), Offset(w, h * yf), strokeWidth = 1.dp.toPx())
      }
    }

    ThemeArtworkStyle.ROYAL_PURPLE_STARS -> {
      drawCircle(Brush.radialGradient(listOf(Color(0xFFC084FC).copy(alpha = 0.55f), Color.Transparent)), radius = w * 0.45f, center = Offset(w * 0.5f, h * 0.42f), alpha = ambientAlpha)
      listOf(Offset(w * 0.22f, h * 0.24f), Offset(w * 0.72f, h * 0.20f), Offset(w * 0.48f, h * 0.52f), Offset(w * 0.76f, h * 0.60f)).forEachIndexed { i, pt ->
        drawCircle(if (i % 2 == 0) Color(0xFFFDE68A) else Color.White, radius = (if (i == 0) 2.2f else 1.5f).dp.toPx(), center = pt, alpha = 0.9f * ambientAlpha)
      }
    }

    ThemeArtworkStyle.EMERALD_BOTANICAL -> {
      val leaf1 = Path().apply {
        moveTo(w * 0.14f, h * 0.74f)
        quadraticTo(w * 0.22f, h * 0.18f, w * 0.74f, h * 0.26f)
        quadraticTo(w * 0.58f, h * 0.78f, w * 0.14f, h * 0.74f)
        close()
      }
      drawPath(leaf1, Color(0xFF6EE7B7).copy(alpha = 0.36f * ambientAlpha))
      val leaf2 = Path().apply {
        moveTo(w * 0.30f, h * 0.84f)
        quadraticTo(w * 0.46f, h * 0.36f, w * 0.90f, h * 0.42f)
        quadraticTo(w * 0.72f, h * 0.90f, w * 0.30f, h * 0.84f)
        close()
      }
      drawPath(leaf2, Color(0xFF10B981).copy(alpha = 0.54f * ambientAlpha))
      drawLine(Color(0xFFF3C969).copy(alpha = 0.82f * ambientAlpha), Offset(w * 0.20f, h * 0.68f), Offset(w * 0.68f, h * 0.30f), strokeWidth = 1.8.dp.toPx())
    }

    ThemeArtworkStyle.SUNSET_HORIZON -> {
      drawCircle(Brush.radialGradient(listOf(Color(0xFFFEF08A), Color(0xFFEA580C).copy(alpha = 0f))), radius = w * 0.36f, center = Offset(w * 0.50f, h * 0.48f), alpha = ambientAlpha)
      drawCircle(Color(0xFFFEF08A), radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.48f), alpha = 0.92f * ambientAlpha)
      val ridge = Path().apply {
        moveTo(0f, h * 0.70f)
        lineTo(w * 0.35f, h * 0.56f)
        lineTo(w * 0.70f, h * 0.68f)
        lineTo(w, h * 0.58f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
      drawPath(ridge, Color(0xFF310B18).copy(alpha = 0.88f * ambientAlpha))
    }

    ThemeArtworkStyle.OCEAN_CAUSTICS -> {
      val crest = Path().apply {
        moveTo(0f, h * 0.62f)
        cubicTo(w * 0.28f, h * 0.26f, w * 0.68f, h * 0.20f, w * 0.78f, h * 0.48f)
        cubicTo(w * 0.82f, h * 0.66f, w * 0.55f, h * 0.72f, w * 0.45f, h * 0.56f)
        lineTo(w, h * 0.76f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
      drawPath(crest, Color(0xFFCCFBF1).copy(alpha = 0.38f * ambientAlpha))
      drawCircle(Color.White.copy(alpha = 0.70f * ambientAlpha), radius = 2.8.dp.toPx(), center = Offset(w * 0.70f, h * 0.28f))
      drawCircle(Color.White.copy(alpha = 0.55f * ambientAlpha), radius = 1.8.dp.toPx(), center = Offset(w * 0.56f, h * 0.20f))
    }

    ThemeArtworkStyle.ROSE_GOLD_SHIMMER -> {
      drawRect(
        brush = Brush.linearGradient(listOf(Color.Transparent, Color(0xFFFCE4DB).copy(alpha = 0.45f * ambientAlpha), Color.Transparent), Offset(0f, h * 0.1f), Offset(w, h * 0.7f))
      )
      listOf(Offset(w * 0.30f, h * 0.30f), Offset(w * 0.70f, h * 0.42f), Offset(w * 0.48f, h * 0.58f)).forEachIndexed { idx, pt ->
        val r = (if (idx == 0) 6f else 4.2f).dp.toPx()
        drawLine(Color(0xFFFCE4DB), Offset(pt.x - r, pt.y), Offset(pt.x + r, pt.y), strokeWidth = 1.4.dp.toPx(), alpha = 0.9f * ambientAlpha)
        drawLine(Color(0xFFFCE4DB), Offset(pt.x, pt.y - r), Offset(pt.x, pt.y + r), strokeWidth = 1.4.dp.toPx(), alpha = 0.9f * ambientAlpha)
      }
    }

    ThemeArtworkStyle.SAKURA_PETALS -> {
      listOf(
        Triple(Offset(w * 0.28f, h * 0.28f), -28f, 1.0f),
        Triple(Offset(w * 0.68f, h * 0.36f), 22f, 0.9f),
        Triple(Offset(w * 0.46f, h * 0.58f), -12f, 1.15f),
        Triple(Offset(w * 0.76f, h * 0.64f), 40f, 0.85f),
      ).forEach { (pt, deg, scale) ->
        rotate(deg, pt) {
          drawOval(
            color = Color(0xFFBE3460).copy(alpha = 0.48f * ambientAlpha),
            topLeft = Offset(pt.x - 7.dp.toPx() * scale, pt.y - 4.dp.toPx() * scale),
            size = Size(14.dp.toPx() * scale, 8.dp.toPx() * scale),
          )
        }
      }
    }

    ThemeArtworkStyle.ARCTIC_FROST -> {
      val cx = w * 0.5f
      val cy = h * 0.44f
      val crystal = Path().apply {
        moveTo(cx, cy - h * 0.22f)
        lineTo(cx + w * 0.22f, cy)
        lineTo(cx, cy + h * 0.22f)
        lineTo(cx - w * 0.22f, cy)
        close()
      }
      drawPath(crystal, Brush.verticalGradient(listOf(Color.White, Color(0xFF7DD3FC).copy(alpha = 0.65f))), alpha = 0.88f * ambientAlpha)
      drawLine(Color.White, Offset(cx, cy - h * 0.22f), Offset(cx, cy + h * 0.22f), strokeWidth = 1.2.dp.toPx(), alpha = ambientAlpha)
      drawLine(Color.White, Offset(cx - w * 0.22f, cy), Offset(cx + w * 0.22f, cy), strokeWidth = 1.2.dp.toPx(), alpha = ambientAlpha)
    }

    ThemeArtworkStyle.LAVA_MOLTEN -> {
      drawCircle(Brush.radialGradient(listOf(Color(0xFFFDE047).copy(alpha = 0.65f), Color(0xFFEA580C).copy(alpha = 0.55f), Color.Transparent)), radius = w * 0.48f, center = Offset(w * 0.5f, h * 0.78f), alpha = ambientAlpha)
      val fissure = Path().apply {
        moveTo(w * 0.22f, h * 0.76f)
        lineTo(w * 0.44f, h * 0.50f)
        lineTo(w * 0.60f, h * 0.58f)
        lineTo(w * 0.80f, h * 0.30f)
      }
      drawLine(Color(0xFFFDE047).copy(alpha = 0.85f * ambientAlpha), Offset(w * 0.22f, h * 0.76f), Offset(w * 0.46f, h * 0.48f), strokeWidth = 2.dp.toPx())
      drawLine(Color(0xFFFB923C).copy(alpha = 0.85f * ambientAlpha), Offset(w * 0.46f, h * 0.48f), Offset(w * 0.78f, h * 0.30f), strokeWidth = 1.6.dp.toPx())
      drawCircle(Color(0xFFFDE047), radius = 2.dp.toPx(), center = Offset(w * 0.36f, h * 0.26f), alpha = 0.9f * ambientAlpha)
      // ensure fissure path doesn't trigger unused warning
      drawPath(fissure, Color.Transparent)
    }

    ThemeArtworkStyle.DESERT_DUNES -> {
      drawCircle(Color(0xFFFEF08A), radius = w * 0.14f, center = Offset(w * 0.68f, h * 0.28f), alpha = 0.85f * ambientAlpha)
      val d1 = Path().apply {
        moveTo(0f, h * 0.62f)
        cubicTo(w * 0.32f, h * 0.42f, w * 0.68f, h * 0.70f, w, h * 0.50f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
      drawPath(d1, Color(0xFFB45309).copy(alpha = 0.78f * ambientAlpha))
      val d2 = Path().apply {
        moveTo(0f, h * 0.78f)
        cubicTo(w * 0.38f, h * 0.60f, w * 0.74f, h * 0.86f, w, h * 0.68f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
      drawPath(d2, Color(0xFF451A03).copy(alpha = 0.85f * ambientAlpha))
    }

    ThemeArtworkStyle.PEARL_LIGHT -> {
      drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFDDD6FE).copy(alpha = 0.48f), Color.Transparent)), radius = w * 0.40f, center = Offset(w * 0.36f, h * 0.38f), alpha = ambientAlpha)
      drawCircle(Brush.radialGradient(listOf(Color(0xFFF3E8D2).copy(alpha = 0.85f), Color.Transparent)), radius = w * 0.36f, center = Offset(w * 0.68f, h * 0.58f), alpha = ambientAlpha)
      drawCircle(Color.White.copy(alpha = 0.9f * ambientAlpha), radius = w * 0.16f, center = Offset(w * 0.50f, h * 0.44f))
    }
  }
}
