package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalPdTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
  onSplashFinished: () -> Unit,
) {
  val theme = LocalPdTheme.current
  val scale = remember { Animatable(0.76f) }
  val alpha = remember { Animatable(0f) }

  LaunchedEffect(Unit) {
    launch {
      scale.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
      )
    }
    launch {
      alpha.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 480),
      )
    }
    delay(1050)
    onSplashFinished()
  }

  val bgColors =
    if (theme.id == "light_white" || theme.id == "iphone") {
      listOf(Color(0xFF0D47C5), Color(0xFF1976E8), Color(0xFF0099FF))
    } else {
      listOf(theme.headerStart, theme.headerEnd, theme.primary)
    }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(bgColors))
        .testTag("splash_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(32.dp).alpha(alpha.value).scale(scale.value),
    ) {
      Image(
        painter = painterResource(id = R.drawable.pd_messages_logo),
        contentDescription = stringResource(id = R.string.app_name),
        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
        modifier = Modifier.size(156.dp).testTag("splash_logo"),
      )
      Spacer(modifier = Modifier.height(20.dp))
      Text(
        text = stringResource(id = R.string.app_name),
        color = Color.White,
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            letterSpacing = 1.2.sp,
          ),
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(id = R.string.app_tagline),
        color = Color.White.copy(alpha = 0.86f),
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
      )
    }
  }
}
