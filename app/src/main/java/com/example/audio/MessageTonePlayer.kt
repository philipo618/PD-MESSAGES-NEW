package com.example.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.provider.Settings
import java.util.concurrent.atomic.AtomicLong

enum class SentToneOption(val id: String, val label: String, val description: String) {
  CHIME("chime", "Crisp Chime", "Bright, short upward confirmation tone"),
  SOFT_POP("soft_pop", "Soft Pop", "Subtle, gentle acoustic click-pop"),
  CLASSIC_TICK("classic_tick", "Classic Confirm", "Clean double-note acknowledgement"),
  DIGITAL_BLIP("digital_blip", "Digital Blip", "Modern minimal synthetic ping"),
  SYSTEM_DEFAULT("system_default", "System Default", "Device default notification sound"),
  CUSTOM("custom", "Custom Audio", "Selected device ringtone or audio file"),
  ;

  companion object {
    fun fromId(id: String?): SentToneOption {
      val clean = id?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "soft" -> SOFT_POP
        "classic" -> CLASSIC_TICK
        "digital" -> DIGITAL_BLIP
        else -> entries.firstOrNull { it.id == clean } ?: CHIME
      }
    }
  }
}

enum class ReceivedToneOption(val id: String, val label: String, val description: String) {
  BELL_DROP("bell_drop", "Gentle Bell", "Warm two-tone incoming alert"),
  SOFT_CHIME("soft_chime", "Soft Chime", "Calm chime distinct from sent tone"),
  CLASSIC_NOTE("classic_note", "Classic Alert", "Traditional crisp SMS chime"),
  DIGITAL_PING("digital_ping", "Digital Ping", "Clear futuristic two-step ping"),
  SYSTEM_NOTIFICATION("system_notification", "System Notification", "Device default SMS/notification tone"),
  CUSTOM("custom", "Custom Audio", "Selected device ringtone or audio file"),
  ;

  companion object {
    fun fromId(id: String?): ReceivedToneOption {
      val clean = id?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "soft" -> SOFT_CHIME
        "classic" -> CLASSIC_NOTE
        "digital" -> DIGITAL_PING
        else -> entries.firstOrNull { it.id == clean } ?: BELL_DROP
      }
    }
  }
}

object MessageTonePlayer {

  private const val BURST_COOLDOWN_MS = 650L
  private val lastSentToneMs = AtomicLong(0L)
  private val lastReceivedToneMs = AtomicLong(0L)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val playbackLock = Any()
  private var activeRingtone: Ringtone? = null
  private var activeToneGenerator: ToneGenerator? = null
  private val handlerToken = Any()

  fun stopPlayback() {
    synchronized(playbackLock) {
      mainHandler.removeCallbacksAndMessages(handlerToken)
      runCatching { activeRingtone?.stop() }
      activeRingtone = null
      runCatching { activeToneGenerator?.release() }
      activeToneGenerator = null
    }
  }

  fun playSentIfEnabled(
    context: Context,
    enabled: Boolean,
    toneId: String,
    customUri: String = "",
  ) {
    if (!enabled) return
    val now = System.currentTimeMillis()
    val prev = lastSentToneMs.get()
    if (now - prev < BURST_COOLDOWN_MS) return
    if (!lastSentToneMs.compareAndSet(prev, now)) return
    playSentToneInternal(context, SentToneOption.fromId(toneId), customUri)
  }

  fun previewSentTone(
    context: Context,
    toneId: String,
    customUri: String = "",
  ) {
    playSentToneInternal(context, SentToneOption.fromId(toneId), customUri)
  }

  fun playReceivedIfEnabled(
    context: Context,
    enabled: Boolean,
    toneId: String,
    customUri: String = "",
  ) {
    if (!enabled) return
    val now = System.currentTimeMillis()
    val prev = lastReceivedToneMs.get()
    if (now - prev < BURST_COOLDOWN_MS) return
    if (!lastReceivedToneMs.compareAndSet(prev, now)) return
    playReceivedToneInternal(context, ReceivedToneOption.fromId(toneId), customUri)
  }

  fun previewReceivedTone(
    context: Context,
    toneId: String,
    customUri: String = "",
  ) {
    playReceivedToneInternal(context, ReceivedToneOption.fromId(toneId), customUri)
  }

  fun triggerSendHaptic(
    context: Context,
    enabled: Boolean = true,
    fallbackComposeHaptic: (() -> Unit)? = null,
  ) {
    if (!enabled) return
    runCatching {
      val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
      val hapticEnabled =
        runCatching {
          Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        }.getOrDefault(1) == 1
      if (!hapticEnabled) return

      val vibrator = resolveVibrator(context)
      if (vibrator != null && vibrator.hasVibrator()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          vibrator.vibrate(VibrationEffect.createOneShot(22L, 85))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(22L)
        }
      } else {
        fallbackComposeHaptic?.invoke()
      }
    }.onFailure {
      fallbackComposeHaptic?.invoke()
    }
  }

  fun triggerIncomingVibration(context: Context, enabled: Boolean) {
    if (!enabled) return
    runCatching {
      val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      if (nm != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
        nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE
      ) {
        return
      }
      val vibrator = resolveVibrator(context) ?: return
      if (!vibrator.hasVibrator()) return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 180L, 90L, 180L), -1))
      } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(longArrayOf(0L, 180L, 90L, 180L), -1)
      }
    }
  }

  private fun resolveVibrator(context: Context): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

  fun resolveAudioDisplayName(context: Context, uriString: String): String? {
    if (uriString.isBlank()) return null
    return runCatching {
      val uri = Uri.parse(uriString)
      val ringtone = RingtoneManager.getRingtone(context, uri)
      val title = ringtone?.getTitle(context)?.takeIf { it.isNotBlank() }
      if (title != null) return@runCatching title
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
      }
    }.getOrNull()
  }

  fun isCustomUriAccessible(context: Context, uriString: String): Boolean {
    if (uriString.isBlank()) return false
    return runCatching {
      val uri = Uri.parse(uriString)
      if (uri.scheme == "content" && uri.authority?.contains("settings") == true) {
        RingtoneManager.getRingtone(context, uri) != null
      } else {
        context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true }
          ?: (RingtoneManager.getRingtone(context, uri) != null)
      }
    }.getOrDefault(false)
  }

  private fun isAudioMutedBySystem(context: Context): Boolean {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
      return true
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      val filter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
      if (filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
        filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
      ) {
        return true
      }
    }
    return false
  }

  private fun playSentToneInternal(
    context: Context,
    option: SentToneOption,
    customUri: String,
  ) {
    if (isAudioMutedBySystem(context)) return
    stopPlayback()
    when (option) {
      SentToneOption.CUSTOM -> {
        if (!playUriRingtone(context, customUri, maxDurationMs = 1500L)) {
          playToneSequence(listOf(ToneGenerator.TONE_PROP_ACK to 90), volume = 58)
        }
      }
      SentToneOption.SYSTEM_DEFAULT -> {
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString().orEmpty()
        if (!playUriRingtone(context, defaultUri, maxDurationMs = 1500L)) {
          playToneSequence(listOf(ToneGenerator.TONE_PROP_ACK to 90), volume = 58)
        }
      }
      SentToneOption.CHIME -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_DTMF_9 to 55, ToneGenerator.TONE_PROP_ACK to 85),
          volume = 56,
        )
      }
      SentToneOption.SOFT_POP -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_PROP_BEEP to 65),
          volume = 46,
        )
      }
      SentToneOption.CLASSIC_TICK -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_PROP_ACK to 95),
          volume = 58,
        )
      }
      SentToneOption.DIGITAL_BLIP -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_DTMF_5 to 55, ToneGenerator.TONE_DTMF_D to 75),
          volume = 55,
        )
      }
    }
  }

  private fun playReceivedToneInternal(
    context: Context,
    option: ReceivedToneOption,
    customUri: String,
  ) {
    if (isAudioMutedBySystem(context)) return
    stopPlayback()
    when (option) {
      ReceivedToneOption.CUSTOM -> {
        if (!playUriRingtone(context, customUri, maxDurationMs = 2500L)) {
          playFallbackReceivedDefault(context)
        }
      }
      ReceivedToneOption.SYSTEM_NOTIFICATION -> {
        playFallbackReceivedDefault(context)
      }
      ReceivedToneOption.BELL_DROP -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_PROP_BEEP2 to 120, ToneGenerator.TONE_SUP_PIP to 110),
          volume = 68,
        )
      }
      ReceivedToneOption.SOFT_CHIME -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_PROP_PROMPT to 135),
          volume = 60,
        )
      }
      ReceivedToneOption.CLASSIC_NOTE -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_PROP_BEEP2 to 150),
          volume = 68,
        )
      }
      ReceivedToneOption.DIGITAL_PING -> {
        playToneSequence(
          steps = listOf(ToneGenerator.TONE_DTMF_8 to 80, ToneGenerator.TONE_DTMF_0 to 120),
          volume = 66,
        )
      }
    }
  }

  private fun playFallbackReceivedDefault(context: Context) {
    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString().orEmpty()
    if (!playUriRingtone(context, uri, maxDurationMs = 2500L)) {
      playToneSequence(listOf(ToneGenerator.TONE_PROP_BEEP2 to 140), volume = 68)
    }
  }

  private fun playUriRingtone(context: Context, uriString: String, maxDurationMs: Long): Boolean {
    if (uriString.isBlank()) return false
    return runCatching {
      val uri = Uri.parse(uriString)
      val ringtone: Ringtone = RingtoneManager.getRingtone(context, uri) ?: return@runCatching false
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ringtone.isLooping = false
      }
      ringtone.audioAttributes =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_NOTIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()
      synchronized(playbackLock) {
        activeRingtone = ringtone
      }
      ringtone.play()
      postDelayedToken(maxDurationMs) {
        synchronized(playbackLock) {
          if (activeRingtone === ringtone) {
            runCatching { ringtone.stop() }
            activeRingtone = null
          }
        }
      }
      true
    }.getOrDefault(false)
  }

  private fun playToneSequence(steps: List<Pair<Int, Int>>, volume: Int) {
    if (steps.isEmpty()) return
    runCatching {
      val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume.coerceIn(10, 100))
      synchronized(playbackLock) {
        activeToneGenerator = generator
      }
      var elapsed = 0L
      steps.forEach { (toneType, durationMs) ->
        val startAt = elapsed
        if (startAt == 0L) {
          generator.startTone(toneType, durationMs)
        } else {
          postDelayedToken(startAt) {
            synchronized(playbackLock) {
              if (activeToneGenerator === generator) {
                runCatching { generator.startTone(toneType, durationMs) }
              }
            }
          }
        }
        elapsed += durationMs + 35L
      }
      postDelayedToken(elapsed + 90L) {
        synchronized(playbackLock) {
          if (activeToneGenerator === generator) {
            runCatching { generator.release() }
            activeToneGenerator = null
          }
        }
      }
    }
  }

  private fun postDelayedToken(delayMs: Long, action: () -> Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      mainHandler.postDelayed(action, handlerToken, delayMs)
    } else {
      mainHandler.postDelayed(action, delayMs)
    }
  }
}
