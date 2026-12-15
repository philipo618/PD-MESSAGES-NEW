package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ModernAvatarStyle
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.AvatarPaletteDark
import com.example.ui.theme.LocalPdTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hardware-friendly, allocation-free modern circular avatar artwork rendered natively via
 * [drawWithCache] so scrolling long conversation/contact lists stays smooth on Android 10+.
 */
@Composable
fun ModernAvatarOrb(
  style: ModernAvatarStyle,
  modifier: Modifier = Modifier,
  colorIndex: Int = 0,
  showContrastScrim: Boolean = false,
) {
  Box(
    modifier =
      modifier.drawWithCache {
        val w = size.width
        val h = size.height
        val minDim = minOf(w, h)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val radius = minDim * 0.5f
        val variantShift = ((colorIndex % 5) - 2) * 0.04f

        val classicBase = AvatarPaletteDark[kotlin.math.abs(colorIndex) % AvatarPaletteDark.size]
        val classicDeep = lerp(AvatarPalette[kotlin.math.abs(colorIndex) % AvatarPalette.size], Color.Black, 0.24f)
        val classicHighlight = lerp(classicBase, Color.White, 0.26f)
        val classicBg =
          Brush.linearGradient(
            colors = listOf(classicHighlight, classicBase, classicDeep),
            start = Offset(w * 0.14f, h * 0.10f),
            end = Offset(w * 0.88f, h * 0.92f),
          )
        val classicSheen =
          Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * 0.34f, h * 0.26f),
            radius = minDim * 0.50f,
          )

        val galaxyBg =
          Brush.linearGradient(
            colors =
              listOf(
                Color(0xFF3E1699),
                Color(0xFF1E0852),
                Color(0xFF5B149C),
              ),
            start = Offset(w * (0.1f + variantShift), 0f),
            end = Offset(w * (0.9f - variantShift), h),
          )
        val galaxyNebula =
          Brush.radialGradient(
            colors =
              listOf(
                Color(0xFFD946EF).copy(alpha = 0.65f),
                Color(0xFF7C3AED).copy(alpha = 0.30f),
                Color.Transparent,
              ),
            center = Offset(w * 0.66f, h * 0.34f),
            radius = minDim * 0.62f,
          )
        val galaxyWave =
          Brush.linearGradient(
            colors =
              listOf(
                Color(0xFFF472B6).copy(alpha = 0.90f),
                Color(0xFFFBBF24),
                Color(0xFFFF8C24),
                Color(0xFFC026D3).copy(alpha = 0.85f),
              ),
            start = Offset(0f, h * 0.55f),
            end = Offset(w, h * 0.45f),
          )
        val galaxyWavePath =
          Path().apply {
            moveTo(-w * 0.05f, h * (0.58f + variantShift * 0.4f))
            cubicTo(
              w * 0.28f,
              h * 0.34f,
              w * 0.68f,
              h * 0.80f,
              w * 1.05f,
              h * (0.46f - variantShift * 0.4f),
            )
            lineTo(w * 1.05f, h * 0.68f)
            cubicTo(
              w * 0.72f,
              h * 0.96f,
              w * 0.28f,
              h * 0.56f,
              -w * 0.05f,
              h * 0.74f,
            )
            close()
          }
        val galaxyRim =
          Brush.sweepGradient(
            colors =
              listOf(
                Color(0xFFE879F9),
                Color(0xFF38BDF8),
                Color(0xFFA855F7),
                Color(0xFFF472B6),
                Color(0xFFE879F9),
              ),
            center = Offset(cx, cy),
          )

        val techBg =
          Brush.radialGradient(
            colors =
              listOf(
                Color(0xFF0F3D91),
                Color(0xFF071B4B),
                Color(0xFF030B24),
              ),
            center = Offset(w * 0.46f, h * 0.42f),
            radius = minDim * 0.65f,
          )
        val techRim =
          Brush.linearGradient(
            colors = listOf(Color(0xFF22D3EE), Color(0xFF2563EB), Color(0xFF38BDF8)),
            start = Offset(0f, 0f),
            end = Offset(w, h),
          )

        val flowerBg =
          Brush.linearGradient(
            colors = listOf(Color(0xFF31105E), Color(0xFF5B1B82), Color(0xFF1D3B96)),
            start = Offset(0f, 0f),
            end = Offset(w, h),
          )
        val petalTop =
          Brush.linearGradient(
            colors = listOf(Color(0xFFFF4D97), Color(0xFF9333EA)),
            start = Offset(w * 0.15f, 0f),
            end = Offset(w * 0.85f, h * 0.75f),
          )
        val petalRight =
          Brush.linearGradient(
            colors = listOf(Color(0xFFF43F5E), Color(0xFF7E22CE), Color(0xFF2563EB)),
            start = Offset(w * 0.9f, h * 0.15f),
            end = Offset(w * 0.2f, h * 0.9f),
          )
        val petalBottom =
          Brush.linearGradient(
            colors = listOf(Color(0xFFC084FC), Color(0xFF3B82F6), Color(0xFF1E3A8A)),
            start = Offset(w * 0.1f, h * 0.4f),
            end = Offset(w * 0.9f, h),
          )
        val petalSwirl =
          Path().apply {
            moveTo(0f, h * 0.38f)
            cubicTo(w * 0.35f, h * 0.08f, w * 0.78f, h * 0.25f, w, h * 0.62f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
          }
        val petalHighlightPath =
          Path().apply {
            moveTo(w * 0.12f, 0f)
            cubicTo(w * 0.56f, h * 0.14f, w * 0.86f, h * 0.48f, w * 0.68f, h)
            lineTo(w * 0.24f, h)
            cubicTo(w * 0.42f, h * 0.58f, w * 0.22f, h * 0.26f, 0f, h * 0.18f)
            close()
          }

        val neonCenterBg =
          Brush.radialGradient(
            colors = listOf(Color(0xFF0A1430), Color(0xFF050816), Color(0xFF02040D)),
            center = Offset(cx, cy),
            radius = radius,
          )
        val neonRingBrush =
          Brush.sweepGradient(
            colors =
              listOf(
                Color(0xFF00F5FF),
                Color(0xFF3B82F6),
                Color(0xFF8B5CF6),
                Color(0xFFEC4899),
                Color(0xFF22D3EE),
                Color(0xFF00F5FF),
              ),
            center = Offset(cx, cy),
          )

        val crystalBg =
          Brush.linearGradient(
            colors =
              listOf(
                Color(0xFF22D3EE),
                Color(0xFF4F46E5),
                Color(0xFFA855F7),
                Color(0xFFEC4899),
              ),
            start = Offset(w * (0.12f + variantShift), h * 0.08f),
            end = Offset(w * (0.90f - variantShift), h * 0.94f),
          )
        val crystalGlowSpot =
          Brush.radialGradient(
            colors =
              listOf(
                Color.White.copy(alpha = 0.72f),
                Color(0xFFE0F2FE).copy(alpha = 0.28f),
                Color.Transparent,
              ),
            center = Offset(w * 0.34f, h * 0.28f),
            radius = minDim * 0.44f,
          )
        val crystalReflectionArc =
          Path().apply {
            moveTo(w * 0.18f, h * 0.36f)
            cubicTo(w * 0.24f, h * 0.12f, w * 0.58f, h * 0.08f, w * 0.76f, h * 0.24f)
            cubicTo(w * 0.56f, h * 0.16f, w * 0.32f, h * 0.20f, w * 0.18f, h * 0.36f)
            close()
          }

        val contrastScrimBrush =
          Brush.radialGradient(
            colors =
              listOf(
                Color.Black.copy(alpha = 0.36f),
                Color.Black.copy(alpha = 0.16f),
                Color.Transparent,
              ),
            center = Offset(cx, cy),
            radius = radius * 0.92f,
          )

        onDrawBehind {
          when (style) {
            ModernAvatarStyle.CLASSIC -> {
              drawCircle(brush = classicBg, radius = radius)
              drawCircle(brush = classicSheen, radius = radius)
            }

            ModernAvatarStyle.GALAXY -> {
              drawCircle(brush = galaxyBg, radius = radius)
              drawCircle(brush = galaxyNebula, radius = radius)
              drawPath(path = galaxyWavePath, brush = galaxyWave)
              // Cosmic star sparkles
              drawSparkleStar(Offset(w * 0.26f, h * 0.28f), minDim * 0.055f, Color.White.copy(alpha = 0.92f))
              drawSparkleStar(Offset(w * 0.74f, h * 0.24f), minDim * 0.042f, Color(0xFFBAE6FD))
              drawSparkleStar(Offset(w * 0.70f, h * 0.74f), minDim * 0.045f, Color(0xFFFDE68A))
              drawCircle(Color.White.copy(alpha = 0.85f), radius = minDim * 0.02f, center = Offset(w * 0.45f, h * 0.20f))
              drawCircle(Color(0xFFF5D0FE).copy(alpha = 0.80f), radius = minDim * 0.018f, center = Offset(w * 0.22f, h * 0.70f))
              drawCircle(Color.White.copy(alpha = 0.75f), radius = minDim * 0.016f, center = Offset(w * 0.56f, h * 0.82f))
              // Luminous outer halo border
              drawCircle(
                brush = galaxyRim,
                radius = radius - minDim * 0.025f,
                style = Stroke(width = minDim * 0.05f),
              )
            }

            ModernAvatarStyle.TECH -> {
              drawCircle(brush = techBg, radius = radius)
              // Concentric radar/circuit rings
              drawCircle(
                color = Color(0xFF00D4FF).copy(alpha = 0.45f),
                radius = radius * 0.76f,
                style = Stroke(width = minDim * 0.022f),
              )
              drawCircle(
                color = Color(0xFF38BDF8).copy(alpha = 0.28f),
                radius = radius * 0.54f,
                style = Stroke(width = minDim * 0.016f),
              )
              // Circuit traces & node terminals
              val strokeW = minDim * 0.024f
              val traceColor = Color(0xFF22D3EE).copy(alpha = 0.85f)
              val nodeRadius = minDim * 0.032f
              val traceAngles = listOf(-145f, -95f, -35f, 25f, 140f, 195f)
              traceAngles.forEachIndexed { idx, deg ->
                val rad = deg * PI / 180.0
                val rStart = radius * if (idx % 2 == 0) 0.48f else 0.56f
                val rEnd = radius * if (idx % 2 == 0) 0.86f else 0.80f
                val p1 = Offset(cx + (cos(rad) * rStart).toFloat(), cy + (sin(rad) * rStart).toFloat())
                val p2 = Offset(cx + (cos(rad) * rEnd).toFloat(), cy + (sin(rad) * rEnd).toFloat())
                drawLine(color = traceColor, start = p1, end = p2, strokeWidth = strokeW, cap = StrokeCap.Round)
                drawCircle(color = Color(0xFF67E8F9), radius = nodeRadius, center = p2)
              }
              // Top-left & bottom-right arc accents
              drawArc(
                color = Color(0xFF00F5FF),
                startAngle = 205f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = Offset(w * 0.09f, h * 0.09f),
                size = Size(w * 0.82f, h * 0.82f),
                style = Stroke(width = minDim * 0.036f, cap = StrokeCap.Round),
              )
              drawCircle(
                brush = techRim,
                radius = radius - minDim * 0.02f,
                style = Stroke(width = minDim * 0.04f),
              )
            }

            ModernAvatarStyle.FLOWER -> {
              drawCircle(brush = flowerBg, radius = radius)
              // Layered abstract glossy floral petals
              drawCircle(
                brush = petalTop,
                radius = radius * 0.64f,
                center = Offset(w * 0.28f, h * 0.28f),
                alpha = 0.88f,
              )
              drawCircle(
                brush = petalRight,
                radius = radius * 0.66f,
                center = Offset(w * 0.74f, h * 0.34f),
                alpha = 0.84f,
              )
              drawPath(path = petalSwirl, brush = petalBottom, alpha = 0.82f)
              drawPath(path = petalHighlightPath, brush = petalTop, alpha = 0.55f)
              // Center bloom sheen
              drawCircle(
                brush =
                  Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(w * 0.42f, h * 0.30f),
                    radius = radius * 0.6f,
                  ),
                radius = radius,
              )
              drawCircle(
                color = Color(0xFFF9A8D4).copy(alpha = 0.55f),
                radius = radius - minDim * 0.015f,
                style = Stroke(width = minDim * 0.03f),
              )
            }

            ModernAvatarStyle.NEON -> {
              drawCircle(brush = neonCenterBg, radius = radius)
              // Subtle inner dark-blue ambient sheen
              drawCircle(
                brush =
                  Brush.radialGradient(
                    colors = listOf(Color(0xFF1D4ED8).copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = radius * 0.78f,
                  ),
                radius = radius * 0.82f,
              )
              // Outer diffused neon halo
              drawCircle(
                brush = neonRingBrush,
                radius = radius - minDim * 0.05f,
                alpha = 0.42f,
                style = Stroke(width = minDim * 0.11f),
              )
              // Crisp bright neon tube ring
              drawCircle(
                brush = neonRingBrush,
                radius = radius - minDim * 0.055f,
                style = Stroke(width = minDim * 0.055f),
              )
              // Inner white-hot core line
              drawCircle(
                color = Color.White.copy(alpha = 0.65f),
                radius = radius - minDim * 0.055f,
                style = Stroke(width = minDim * 0.016f),
              )
            }

            ModernAvatarStyle.CRYSTAL -> {
              drawCircle(brush = crystalBg, radius = radius)
              drawCircle(brush = crystalGlowSpot, radius = radius)
              drawPath(path = crystalReflectionArc, color = Color.White.copy(alpha = 0.58f))
              // Bottom crystal bounce highlight
              drawArc(
                color = Color(0xFFF5D0FE).copy(alpha = 0.75f),
                startAngle = 25f,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(w * 0.07f, h * 0.07f),
                size = Size(w * 0.86f, h * 0.86f),
                style = Stroke(width = minDim * 0.028f, cap = StrokeCap.Round),
              )
              drawCircle(
                color = Color.White.copy(alpha = 0.48f),
                radius = radius - minDim * 0.016f,
                style = Stroke(width = minDim * 0.032f),
              )
            }
          }

          if (showContrastScrim) {
            drawCircle(brush = contrastScrimBrush, radius = radius)
          }
        }
      }
  )
}

private fun DrawScope.drawSparkleStar(center: Offset, arm: Float, color: Color) {
  drawLine(
    color = color,
    start = Offset(center.x - arm, center.y),
    end = Offset(center.x + arm, center.y),
    strokeWidth = arm * 0.34f,
    cap = StrokeCap.Round,
  )
  drawLine(
    color = color,
    start = Offset(center.x, center.y - arm),
    end = Offset(center.x, center.y + arm),
    strokeWidth = arm * 0.34f,
    cap = StrokeCap.Round,
  )
  drawCircle(color = Color.White, radius = arm * 0.28f, center = center)
}

/**
 * Reusable global Default Avatar Style selector allowing users to pick among the modern
 * contact avatar styles (Classic default, Crystal, Tech, Flower, Neon, Galaxy) with persistent
 * DataStore synchronization and immediate visual preview.
 */
@Composable
fun DefaultAvatarStyleSelectorSection(
  selectedStyle: ModernAvatarStyle,
  onSelectStyle: (ModernAvatarStyle) -> Unit,
  modifier: Modifier = Modifier,
) {
  val theme = LocalPdTheme.current

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Default Contact Avatars",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = theme.textPrimary,
        )
        Text(
          text = "Style for contacts without a photo • Active: ${selectedStyle.label}",
          style = MaterialTheme.typography.bodySmall,
          color = theme.textSecondary,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Surface(
      color = theme.surface,
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, theme.cardBorder),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(14.dp)) {
        // Live mini preview bar showing Initial + Unsaved Person side-by-side
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(theme.chatBackground)
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier = Modifier.size(44.dp).clip(CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            ModernAvatarOrb(
              style = selectedStyle,
              showContrastScrim = true,
              modifier = Modifier.fillMaxSize(),
            )
            Text(
              text = "F",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 19.sp,
            )
          }
          Box(
            modifier = Modifier.size(44.dp).clip(CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            ModernAvatarOrb(
              style = selectedStyle,
              showContrastScrim = true,
              modifier = Modifier.fillMaxSize(),
            )
            Icon(
              imageVector = Icons.Rounded.Person,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(25.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${selectedStyle.label}${if (selectedStyle == ModernAvatarStyle.DEFAULT) " (Default)" else ""}",
              fontWeight = FontWeight.Bold,
              fontSize = 13.5.sp,
              color = theme.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = selectedStyle.subtitle,
              fontSize = 11.5.sp,
              color = theme.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ModernAvatarStyle.entries.forEach { style ->
            val selected = selectedStyle == style
            Column(
              modifier =
                Modifier.width(74.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    if (selected) theme.primary.copy(alpha = 0.12f) else Color.Transparent
                  )
                  .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) theme.primary else theme.cardBorder.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                  )
                  .clickable { onSelectStyle(style) }
                  .padding(vertical = 8.dp, horizontal = 4.dp)
                  .testTag("default_avatar_style_${style.id}"),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                  modifier =
                    Modifier.size(50.dp)
                      .clip(CircleShape)
                      .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) theme.primary else theme.cardBorder,
                        shape = CircleShape,
                      ),
                  contentAlignment = Alignment.Center,
                ) {
                  ModernAvatarOrb(
                    style = style,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
                if (selected) {
                  Box(
                    modifier =
                      Modifier.size(18.dp)
                        .clip(CircleShape)
                        .background(theme.primary)
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Default.Check,
                      contentDescription = "Selected avatar style",
                      tint = Color.White,
                      modifier = Modifier.size(11.dp),
                    )
                  }
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = style.label,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) theme.primary else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
              )
              if (style == ModernAvatarStyle.DEFAULT) {
                Text(
                  text = "Default",
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Medium,
                  color = theme.accent,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }
}
