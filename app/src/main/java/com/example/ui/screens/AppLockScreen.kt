package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.security.AppLockManager
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun AppLockScreen(
  useBiometrics: Boolean,
  onVerifyPin: (String) -> Boolean,
  onBiometricUnlocked: () -> Unit,
) {
  val context = LocalContext.current
  val activity = context as? FragmentActivity
  val scope = rememberCoroutineScope()

  var pin by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }
  val shakeOffset = remember { Animatable(0f) }

  val canBiometric =
    remember(context, useBiometrics) {
      useBiometrics && activity != null && AppLockManager.canAuthenticateWithBiometricOrCredential(context)
    }

  fun launchBiometric() {
    if (activity != null && canBiometric) {
      AppLockManager.showBiometricPrompt(
        activity = activity,
        onSuccess = onBiometricUnlocked,
        onError = { msg -> errorText = msg },
      )
    }
  }

  LaunchedEffect(canBiometric) {
    if (canBiometric) {
      launchBiometric()
    }
  }

  fun appendDigit(digit: String) {
    if (pin.length >= 4) return
    errorText = null
    val updated = pin + digit
    pin = updated
    if (updated.length == 4) {
      if (onVerifyPin(updated)) {
        onBiometricUnlocked()
      } else {
        pin = ""
        errorText = "Incorrect PIN. Try again."
        scope.launch {
          for (dx in listOf(-18f, 18f, -12f, 12f, -6f, 0f)) {
            shakeOffset.animateTo(dx, tween(45))
          }
        }
      }
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(Color(0xFF0A173B), Color(0xFF071029), Color(0xFF040816))
          )
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .testTag("app_lock_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 24.dp),
    ) {
      // Glowing shield-lock icon matching reference screen
      Box(
        modifier =
          Modifier.size(84.dp)
            .clip(CircleShape)
            .background(
              Brush.radialGradient(
                listOf(Color(0xFF2E7BFF).copy(alpha = 0.35f), Color.Transparent)
              )
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Shield,
          contentDescription = null,
          tint = Color(0xFF1D6BFF),
          modifier = Modifier.size(64.dp),
        )
        Icon(
          imageVector = Icons.Default.Lock,
          contentDescription = "App Lock",
          tint = Color.White,
          modifier = Modifier.size(26.dp),
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = "App Lock",
        color = Color.White,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Enter your PIN to unlock\nPD MESSAGES",
        color = Color(0xFFB4C5E8),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
      )

      Spacer(modifier = Modifier.height(26.dp))

      // 4 PIN dots
      Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
      ) {
        repeat(4) { index ->
          val filled = index < pin.length
          Box(
            modifier =
              Modifier.size(14.dp)
                .clip(CircleShape)
                .background(if (filled) Color(0xFF4DA3FF) else Color.White.copy(alpha = 0.25f))
                .border(
                  width = 1.dp,
                  color = if (filled) Color(0xFF8CC5FF) else Color.White.copy(alpha = 0.35f),
                  shape = CircleShape,
                )
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = errorText ?: "",
        color = Color(0xFFFF6B6B),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.height(20.dp),
      )

      Spacer(modifier = Modifier.height(20.dp))

      // 3x4 numeric keypad matching reference
      val rows =
        listOf(
          listOf("1", "2", "3"),
          listOf("4", "5", "6"),
          listOf("7", "8", "9"),
        )
      Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        rows.forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            row.forEach { digit ->
              KeypadCircleButton(
                label = digit,
                onClick = { appendDigit(digit) },
                testTag = "pin_key_$digit",
              )
            }
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(24.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (canBiometric) {
            Box(
              modifier =
                Modifier.size(72.dp)
                  .clip(CircleShape)
                  .background(Color.White.copy(alpha = 0.08f))
                  .clickable { launchBiometric() }
                  .testTag("pin_key_biometric"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = "Unlock with biometrics",
                tint = Color(0xFF60A5FA),
                modifier = Modifier.size(30.dp),
              )
            }
          } else {
            Spacer(modifier = Modifier.size(72.dp))
          }

          KeypadCircleButton(
            label = "0",
            onClick = { appendDigit("0") },
            testTag = "pin_key_0",
          )

          Box(
            modifier =
              Modifier.size(72.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable {
                  if (pin.isNotEmpty()) {
                    pin = pin.dropLast(1)
                    errorText = null
                  }
                }
                .testTag("pin_key_backspace"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Backspace,
              contentDescription = "Backspace",
              tint = Color.White,
              modifier = Modifier.size(24.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun KeypadCircleButton(
  label: String,
  onClick: () -> Unit,
  testTag: String,
) {
  Box(
    modifier =
      Modifier.size(72.dp)
        .clip(CircleShape)
        .background(Color.White.copy(alpha = 0.12f))
        .clickable(onClick = onClick)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = Color.White,
      fontSize = 26.sp,
      fontWeight = FontWeight.SemiBold,
    )
  }
}
