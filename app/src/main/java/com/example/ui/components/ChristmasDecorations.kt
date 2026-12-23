package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val XmasGold = Color(0xFFF5C451)
private val XmasGoldSoft = Color(0xFFFDE68A)
private val XmasRed = Color(0xFFDC2626)
private val XmasRedDeep = Color(0xFF7F1D1D)
private val XmasPineLight = Color(0xFF1F6E3D)
private val XmasPineDark = Color(0xFF0A331C)

@Composable
fun rememberReducedMotion(): Boolean {
  val context = LocalContext.current
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  fun readScale(): Boolean =
    runCatching {
      Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
      ) == 0f
    }.getOrDefault(false)

  var reduced by remember(context) { mutableStateOf(readScale()) }
  androidx.compose.runtime.DisposableEffect(context, lifecycleOwner) {
    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
      if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        reduced = readScale()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  return reduced
}

/**
 * Header decorative layer for Christmas Midnight:
 * - Glowing Christmas tree on the far left corner
 * - Subtle sweeping pine branches and tiny warm golden fairy lights
 * - Never blocks header text, search icon, menu, or the Green Pulse update badge
 */
@Composable
fun ChristmasHeaderDecoration(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height

    // Soft warm golden glow behind the left Christmas tree
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(XmasGold.copy(alpha = 0.24f), Color.Transparent),
          center = Offset(34.dp.toPx(), h * 0.42f),
          radius = 68.dp.toPx(),
        ),
      radius = 68.dp.toPx(),
      center = Offset(34.dp.toPx(), h * 0.42f),
    )

    // Left pine tree silhouette with tiered boughs and tiny bulbs
    drawChristmasTree(
      centerX = 28.dp.toPx(),
      baseY = h * 0.94f,
      treeHeight = minOf(h * 0.68f, 64.dp.toPx()),
      treeWidth = 42.dp.toPx(),
      alpha = 0.88f,
    )

    // Sweeping pine branch accents at bottom-right & top-right
    drawPineBranch(
      start = Offset(w + 8.dp.toPx(), h * 0.22f),
      end = Offset(w - 86.dp.toPx(), h * 0.08f),
      alpha = 0.55f,
    )
    drawPineBranch(
      start = Offset(w + 6.dp.toPx(), h * 0.92f),
      end = Offset(w - 64.dp.toPx(), h * 0.72f),
      alpha = 0.50f,
    )

    // Tiny subtle snowflakes & bokeh lights along upper edge
    drawSnowflake(Offset(w * 0.26f, h * 0.18f), 5.dp.toPx(), XmasGoldSoft.copy(alpha = 0.42f))
    drawSnowflake(Offset(w * 0.68f, h * 0.16f), 4.dp.toPx(), Color.White.copy(alpha = 0.30f))
    drawSnowflake(Offset(w * 0.86f, h * 0.48f), 4.5.dp.toPx(), XmasGold.copy(alpha = 0.35f))

    listOf(
      Offset(w * 0.16f, h * 0.22f) to 2.2f,
      Offset(w * 0.42f, h * 0.12f) to 1.8f,
      Offset(w * 0.78f, h * 0.26f) to 2.0f,
      Offset(w * 0.93f, h * 0.66f) to 2.4f,
    ).forEach { (pt, r) ->
      drawCircle(XmasGoldSoft.copy(alpha = 0.40f), radius = r.dp.toPx(), center = pt)
    }
  }
}

/**
 * Full-bleed dark Christmas Midnight conversation backdrop matching the reference mood:
 * - Deep emerald radial glow
 * - Hanging glossy red & gold ornaments (gentle sway if motion enabled)
 * - Subtle snowflakes & elegant "Merry Christmas" watermark
 * - Gift box + warm lantern + pine sprig anchored at bottom (behind composer)
 */
@Composable
fun ChristmasConversationBackdrop(
  modifier: Modifier = Modifier,
  showGreetingWatermark: Boolean = true,
) {
  val reducedMotion = rememberReducedMotion()
  val infinite = rememberInfiniteTransition(label = "xmas_backdrop")
  val sway by
    infinite.animateFloat(
      initialValue = -2.2f,
      targetValue = 2.2f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 4800, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "ornament_sway",
    )
  val effectiveSway = if (reducedMotion) 0f else sway

  Box(modifier = modifier.fillMaxSize()) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // Deep midnight forest base with subtle emerald radial warmth
      drawRect(
        brush =
          Brush.verticalGradient(
            listOf(Color(0xFF021109), Color(0xFF052414), Color(0xFF03140B))
          )
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0xFF14532D).copy(alpha = 0.34f), Color.Transparent),
            center = Offset(w * 0.50f, h * 0.24f),
            radius = w * 0.72f,
          ),
        radius = w * 0.72f,
        center = Offset(w * 0.50f, h * 0.24f),
      )

      // Subtle snowflakes scattered across dark background
      val flakes =
        listOf(
          Triple(0.14f, 0.28f, 7f),
          Triple(0.86f, 0.32f, 6f),
          Triple(0.24f, 0.52f, 5f),
          Triple(0.76f, 0.56f, 7f),
          Triple(0.12f, 0.70f, 6f),
          Triple(0.88f, 0.68f, 5f),
          Triple(0.50f, 0.44f, 4.5f),
        )
      flakes.forEachIndexed { idx, (xf, yf, r) ->
        val c = if (idx % 2 == 0) XmasGoldSoft.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.16f)
        drawSnowflake(Offset(w * xf, h * yf), r.dp.toPx(), c)
      }

      // Soft hanging red glossy ornaments on left and right upper edges
      drawHangingOrnament(
        anchorX = w * 0.12f,
        cordLength = 74.dp.toPx(),
        radius = 16.dp.toPx(),
        swayDeg = effectiveSway,
        primary = XmasRed,
        deep = XmasRedDeep,
      )
      drawHangingOrnament(
        anchorX = w * 0.88f,
        cordLength = 60.dp.toPx(),
        radius = 14.dp.toPx(),
        swayDeg = -effectiveSway * 0.85f,
        primary = Color(0xFFD97706),
        deep = Color(0xFF78350F),
      )
      drawHangingOrnament(
        anchorX = w * 0.28f,
        cordLength = 42.dp.toPx(),
        radius = 9.dp.toPx(),
        swayDeg = effectiveSway * 0.6f,
        primary = XmasGold,
        deep = Color(0xFF92400E),
      )

      // Bottom decorative vignette: pine garland, gift box, and warm lantern glow
      drawPineBranch(
        start = Offset(-10.dp.toPx(), h - 22.dp.toPx()),
        end = Offset(w * 0.55f, h - 6.dp.toPx()),
        alpha = 0.45f,
      )
      drawPineBranch(
        start = Offset(w + 10.dp.toPx(), h - 24.dp.toPx()),
        end = Offset(w * 0.48f, h - 6.dp.toPx()),
        alpha = 0.42f,
      )

      // Gift box on bottom-left (subtle opacity so messages remain crisp)
      drawGiftBox(
        topLeft = Offset(22.dp.toPx(), h - 54.dp.toPx()),
        boxSize = 36.dp.toPx(),
        alpha = 0.52f,
      )

      // Warm lantern glow on bottom-right
      val lanternCenter = Offset(w - 42.dp.toPx(), h - 38.dp.toPx())
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(XmasGold.copy(alpha = 0.22f), Color.Transparent),
            center = lanternCenter,
            radius = 52.dp.toPx(),
          ),
        radius = 52.dp.toPx(),
        center = lanternCenter,
      )
      drawLantern(center = lanternCenter, height = 38.dp.toPx(), alpha = 0.46f)
    }

    if (showGreetingWatermark) {
      Column(
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = "Merry Christmas",
          color = XmasGold.copy(alpha = 0.34f),
          fontFamily = FontFamily.Serif,
          fontStyle = FontStyle.Italic,
          fontWeight = FontWeight.Bold,
          fontSize = 26.sp,
          letterSpacing = 0.8.sp,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Stay Connected Always",
          color = XmasGoldSoft.copy(alpha = 0.28f),
          fontFamily = FontFamily.Serif,
          fontSize = 11.5.sp,
          letterSpacing = 1.2.sp,
        )
      }
    }
  }
}

/**
 * Ultra-subtle falling snow particle overlay for Christmas Midnight.
 * Automatically stops when reduced motion is active and never blocks touch events.
 */
@Composable
fun ChristmasSnowOverlay(
  modifier: Modifier = Modifier,
  density: Float = 0.35f,
) {
  val reducedMotion = rememberReducedMotion()
  if (reducedMotion) return

  val infinite = rememberInfiniteTransition(label = "xmas_snow")
  val phase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 14000, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "snow_phase",
    )

  val seeds = remember {
    List(18) { i ->
      val x = ((i * 53 + 17) % 100) / 100f
      val y = ((i * 37 + 9) % 100) / 100f
      val r = 1.2f + (i % 3) * 0.7f
      val speed = 0.7f + (i % 4) * 0.22f
      Triple(x, y, Pair(r, speed))
    }
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val w = size.width
    val h = size.height
    seeds.forEach { (sx, sy, rs) ->
      val (rDp, speed) = rs
      val py = ((sy + phase * speed) % 1f) * h
      val drift = sin((phase * 2f * PI + sx * 10f)).toFloat() * 8.dp.toPx()
      val px = (sx * w + drift).coerceIn(0f, w)
      drawCircle(
        color = Color.White.copy(alpha = density.coerceIn(0.1f, 0.5f)),
        radius = rDp.dp.toPx(),
        center = Offset(px, py),
      )
    }
  }
}

/**
 * Festive corner garnish for the Inbox bottom area (behind list padding & FAB).
 */
@Composable
fun ChristmasInboxFooterAccent(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier.fillMaxWidth().height(56.dp)) {
    val w = size.width
    val h = size.height
    drawPineBranch(Offset(-8.dp.toPx(), h - 6.dp.toPx()), Offset(w * 0.36f, h - 22.dp.toPx()), alpha = 0.42f)
    drawPineBranch(Offset(w + 8.dp.toPx(), h - 6.dp.toPx()), Offset(w * 0.64f, h - 22.dp.toPx()), alpha = 0.42f)
    drawSnowflake(Offset(w * 0.16f, h * 0.62f), 5.dp.toPx(), XmasGoldSoft.copy(alpha = 0.36f))
    drawSnowflake(Offset(w * 0.84f, h * 0.58f), 4.5.dp.toPx(), XmasGold.copy(alpha = 0.30f))
  }
}

/**
 * Draws the Christmas Midnight preview artwork inside ThemeSwatchCard.
 */
fun DrawScope.drawChristmasSwatchArtwork(ambientAlpha: Float = 1f) {
  val w = size.width
  val h = size.height

  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(Color(0xFF15803D).copy(alpha = 0.55f * ambientAlpha), Color.Transparent),
        center = Offset(w * 0.50f, h * 0.40f),
        radius = w * 0.65f,
      ),
    radius = w * 0.65f,
    center = Offset(w * 0.50f, h * 0.40f),
  )

  drawChristmasTree(
    centerX = w * 0.50f,
    baseY = h * 0.78f,
    treeHeight = h * 0.54f,
    treeWidth = w * 0.56f,
    alpha = ambientAlpha,
  )

  drawSnowflake(Offset(w * 0.18f, h * 0.24f), 4.5.dp.toPx(), XmasGoldSoft.copy(alpha = 0.75f * ambientAlpha))
  drawSnowflake(Offset(w * 0.82f, h * 0.28f), 4.dp.toPx(), Color.White.copy(alpha = 0.65f * ambientAlpha))
  drawCircle(XmasRed.copy(alpha = 0.90f * ambientAlpha), radius = w * 0.06f, center = Offset(w * 0.20f, h * 0.68f))
  drawCircle(XmasGold.copy(alpha = 0.92f * ambientAlpha), radius = w * 0.045f, center = Offset(w * 0.80f, h * 0.66f))
}

private fun DrawScope.drawChristmasTree(
  centerX: Float,
  baseY: Float,
  treeHeight: Float,
  treeWidth: Float,
  alpha: Float,
) {
  val trunkW = treeWidth * 0.18f
  val trunkH = treeHeight * 0.14f
  drawRoundRect(
    color = Color(0xFF5C3A21).copy(alpha = alpha),
    topLeft = Offset(centerX - trunkW / 2f, baseY - trunkH),
    size = Size(trunkW, trunkH),
    cornerRadius = CornerRadius(2.dp.toPx()),
  )

  val tiers =
    listOf(
      Triple(0.00f, 0.50f, 0.50f),
      Triple(0.24f, 0.42f, 0.42f),
      Triple(0.46f, 0.34f, 0.32f),
    )
  val foliageBase = baseY - trunkH * 0.7f
  tiers.forEach { (yOffFrac, heightFrac, halfWFrac) ->
    val bottom = foliageBase - treeHeight * yOffFrac
    val top = bottom - treeHeight * heightFrac
    val hw = treeWidth * halfWFrac
    val path =
      Path().apply {
        moveTo(centerX, top)
        lineTo(centerX + hw, bottom)
        lineTo(centerX - hw, bottom)
        close()
      }
    drawPath(
      path = path,
      brush = Brush.verticalGradient(listOf(XmasPineLight, XmasPineDark), startY = top, endY = bottom),
      alpha = alpha,
    )
  }

  // Golden star topper
  val starCenter = Offset(centerX, foliageBase - treeHeight * 0.82f)
  drawCircle(XmasGold.copy(alpha = 0.32f * alpha), radius = treeWidth * 0.16f, center = starCenter)
  drawStar(starCenter, outerR = treeWidth * 0.095f, innerR = treeWidth * 0.042f, color = XmasGoldSoft.copy(alpha = alpha))

  // Glowing red & gold bulbs
  val bulbs =
    listOf(
      Triple(-0.18f, 0.14f, XmasRed),
      Triple(0.16f, 0.20f, XmasGold),
      Triple(-0.10f, 0.36f, XmasGoldSoft),
      Triple(0.12f, 0.40f, XmasRed),
      Triple(-0.04f, 0.56f, XmasRed),
      Triple(0.07f, 0.60f, XmasGold),
    )
  bulbs.forEach { (dx, dy, c) ->
    drawCircle(
      color = c.copy(alpha = alpha),
      radius = maxOf(1.8.dp.toPx(), treeWidth * 0.042f),
      center = Offset(centerX + treeWidth * dx, foliageBase - treeHeight * dy),
    )
  }
}

private fun DrawScope.drawHangingOrnament(
  anchorX: Float,
  cordLength: Float,
  radius: Float,
  swayDeg: Float,
  primary: Color,
  deep: Color,
) {
  rotate(degrees = swayDeg, pivot = Offset(anchorX, 0f)) {
    drawLine(
      color = XmasGoldSoft.copy(alpha = 0.45f),
      start = Offset(anchorX, 0f),
      end = Offset(anchorX, cordLength),
      strokeWidth = 1.dp.toPx(),
    )
    // Gold cap
    drawRect(
      color = XmasGold.copy(alpha = 0.72f),
      topLeft = Offset(anchorX - radius * 0.28f, cordLength - radius * 0.18f),
      size = Size(radius * 0.56f, radius * 0.34f),
    )
    val ballCenter = Offset(anchorX, cordLength + radius * 0.96f)
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(primary.copy(alpha = 0.75f), deep.copy(alpha = 0.72f)),
          center = Offset(ballCenter.x - radius * 0.3f, ballCenter.y - radius * 0.3f),
          radius = radius * 1.3f,
        ),
      radius = radius,
      center = ballCenter,
    )
    // Specular highlight
    drawCircle(
      color = Color.White.copy(alpha = 0.28f),
      radius = radius * 0.24f,
      center = Offset(ballCenter.x - radius * 0.34f, ballCenter.y - radius * 0.32f),
    )
  }
}

private fun DrawScope.drawPineBranch(start: Offset, end: Offset, alpha: Float) {
  val branchColor = Color(0xFF14532D).copy(alpha = alpha)
  val needleColor = Color(0xFF228B4E).copy(alpha = alpha * 0.85f)
  drawLine(branchColor, start, end, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
  val steps = 8
  val dx = (end.x - start.x) / steps
  val dy = (end.y - start.y) / steps
  for (i in 1..steps) {
    val px = start.x + dx * i
    val py = start.y + dy * i
    val len = (10f - i * 0.5f).dp.toPx()
    drawLine(needleColor, Offset(px, py), Offset(px - len * 0.5f, py - len * 0.8f), strokeWidth = 1.1.dp.toPx())
    drawLine(needleColor, Offset(px, py), Offset(px - len * 0.5f, py + len * 0.7f), strokeWidth = 1.1.dp.toPx())
  }
}

private fun DrawScope.drawSnowflake(center: Offset, radius: Float, color: Color) {
  for (i in 0 until 3) {
    val a = i * (PI / 3.0)
    val dx = (cos(a) * radius).toFloat()
    val dy = (sin(a) * radius).toFloat()
    drawLine(color, Offset(center.x - dx, center.y - dy), Offset(center.x + dx, center.y + dy), strokeWidth = 1.1.dp.toPx(), cap = StrokeCap.Round)
  }
  drawCircle(color, radius = radius * 0.22f, center = center)
}

private fun DrawScope.drawStar(center: Offset, outerR: Float, innerR: Float, color: Color) {
  val path = Path()
  for (i in 0 until 10) {
    val r = if (i % 2 == 0) outerR else innerR
    val a = -PI / 2.0 + i * (PI / 5.0)
    val x = center.x + (cos(a) * r).toFloat()
    val y = center.y + (sin(a) * r).toFloat()
    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  path.close()
  drawPath(path, color = color)
}

private fun DrawScope.drawGiftBox(topLeft: Offset, boxSize: Float, alpha: Float) {
  drawRoundRect(
    color = XmasRed.copy(alpha = alpha),
    topLeft = topLeft,
    size = Size(boxSize, boxSize),
    cornerRadius = CornerRadius(4.dp.toPx()),
  )
  // Gold cross ribbon
  val ribW = boxSize * 0.18f
  drawRect(
    color = XmasGold.copy(alpha = alpha),
    topLeft = Offset(topLeft.x + (boxSize - ribW) / 2f, topLeft.y),
    size = Size(ribW, boxSize),
  )
  drawRect(
    color = XmasGold.copy(alpha = alpha),
    topLeft = Offset(topLeft.x, topLeft.y + (boxSize - ribW) / 2f),
    size = Size(boxSize, ribW),
  )
  // Simple bow loops
  drawCircle(
    color = XmasGoldSoft.copy(alpha = alpha),
    radius = boxSize * 0.16f,
    center = Offset(topLeft.x + boxSize * 0.36f, topLeft.y - boxSize * 0.08f),
    style = Stroke(width = 2.dp.toPx()),
  )
  drawCircle(
    color = XmasGoldSoft.copy(alpha = alpha),
    radius = boxSize * 0.16f,
    center = Offset(topLeft.x + boxSize * 0.64f, topLeft.y - boxSize * 0.08f),
    style = Stroke(width = 2.dp.toPx()),
  )
}

private fun DrawScope.drawLantern(center: Offset, height: Float, alpha: Float) {
  val w = height * 0.56f
  val top = center.y - height / 2f
  drawRoundRect(
    color = XmasGold.copy(alpha = alpha),
    topLeft = Offset(center.x - w / 2f, top),
    size = Size(w, height),
    cornerRadius = CornerRadius(4.dp.toPx()),
    style = Stroke(width = 2.dp.toPx()),
  )
  drawRoundRect(
    color = XmasGoldSoft.copy(alpha = alpha * 0.85f),
    topLeft = Offset(center.x - w * 0.28f, top + height * 0.24f),
    size = Size(w * 0.56f, height * 0.52f),
    cornerRadius = CornerRadius(3.dp.toPx()),
  )
}
