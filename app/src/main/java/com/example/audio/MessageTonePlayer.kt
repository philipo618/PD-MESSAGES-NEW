package com.example.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.annotation.RawRes
import com.example.R
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SentToneOption(
  val id: String,
  val label: String,
  val description: String,
  @RawRes val rawResId: Int? = null,
) {
  SOFT_DIGITAL_TAP(
    id = "soft_digital_tap",
    label = "Soft Digital Tap",
    description = "Gentle, clean modern tap confirmation (Default)",
    rawResId = R.raw.pd_out_soft_digital_tap,
  ),
  GENTLE_MESSAGE_POP(
    id = "gentle_message_pop",
    label = "Gentle Message Pop",
    description = "Warm, rounded soft acoustic pop",
    rawResId = R.raw.pd_out_gentle_message_pop,
  ),
  PREMIUM_GLASS_CLICK(
    id = "premium_glass_click",
    label = "Premium Glass Click",
    description = "Crisp, delicate glassy tactile click",
    rawResId = R.raw.pd_out_premium_glass_click,
  ),
  SMOOTH_CONFIRMATION(
    id = "smooth_confirmation",
    label = "Smooth Confirmation",
    description = "Soft two-note upward confirmation chime",
    rawResId = R.raw.pd_out_smooth_confirmation,
  ),
  SUBTLE_MESSENGER_TONE(
    id = "subtle_messenger_tone",
    label = "Subtle Messenger Tone",
    description = "Light, low-volume modern send whisper",
    rawResId = R.raw.pd_out_subtle_messenger_tone,
  ),
  MODERN_BUBBLE_POP(
    id = "modern_bubble_pop",
    label = "Modern Bubble Pop",
    description = "Smooth, polished bubble pop release",
    rawResId = R.raw.pd_out_modern_bubble_pop,
  ),
  SYSTEM_DEFAULT(
    id = "system_default",
    label = "System Default",
    description = "Device default notification sound",
    rawResId = null,
  ),
  CUSTOM(
    id = "custom",
    label = "Custom Audio",
    description = "Selected device ringtone or audio file",
    rawResId = null,
  ),
  ;

  companion object {
    val DEFAULT: SentToneOption = SOFT_DIGITAL_TAP

    fun fromId(id: String?): SentToneOption {
      val clean = id?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "", "chime" -> DEFAULT
        "soft", "soft_pop" -> GENTLE_MESSAGE_POP
        "classic", "classic_tick" -> SMOOTH_CONFIRMATION
        "digital", "digital_blip" -> SUBTLE_MESSENGER_TONE
        else -> entries.firstOrNull { it.id == clean } ?: DEFAULT
      }
    }
  }
}

enum class ReceivedToneOption(
  val id: String,
  val label: String,
  val description: String,
  @RawRes val rawResId: Int? = null,
) {
  SOFT_INCOMING_CHIME(
    id = "soft_incoming_chime",
    label = "Soft Incoming Chime",
    description = "Warm, gentle two-note incoming chime (Default)",
    rawResId = R.raw.pd_in_soft_incoming_chime,
  ),
  GENTLE_GLASS_NOTIFICATION(
    id = "gentle_glass_notification",
    label = "Gentle Glass Alert",
    description = "Airy, sparkling crystal message alert",
    rawResId = R.raw.pd_in_gentle_glass_notification,
  ),
  WARM_MESSAGE_ARRIVAL(
    id = "warm_message_arrival",
    label = "Warm Message Arrival",
    description = "Cozy ascending triad for calm arrivals",
    rawResId = R.raw.pd_in_warm_message_arrival,
  ),
  MINIMAL_DIGITAL_BELL(
    id = "minimal_digital_bell",
    label = "Minimal Digital Bell",
    description = "Refined soft bell shimmer with low fatigue",
    rawResId = R.raw.pd_in_minimal_digital_bell,
  ),
  MODERN_MESSENGER_ALERT(
    id = "modern_messenger_alert",
    label = "Modern Messenger Alert",
    description = "Polished two-tone modern messenger chime",
    rawResId = R.raw.pd_in_modern_messenger_alert,
  ),
  ELEGANT_SHORT_NOTIFICATION(
    id = "elegant_short_notification",
    label = "Elegant Short Alert",
    description = "Short, polite harmonic message chime",
    rawResId = R.raw.pd_in_elegant_short_notification,
  ),
  SYSTEM_NOTIFICATION(
    id = "system_notification",
    label = "System Notification",
    description = "Device default SMS/notification tone",
    rawResId = null,
  ),
  CUSTOM(
    id = "custom",
    label = "Custom Audio",
    description = "Selected device ringtone or audio file",
    rawResId = null,
  ),
  ;

  companion object {
    val DEFAULT: ReceivedToneOption = SOFT_INCOMING_CHIME

    fun fromId(id: String?): ReceivedToneOption {
      val clean = id?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "", "bell_drop" -> DEFAULT
        "soft", "soft_chime" -> GENTLE_GLASS_NOTIFICATION
        "classic", "classic_note" -> WARM_MESSAGE_ARRIVAL
        "digital", "digital_ping" -> MODERN_MESSENGER_ALERT
        else -> entries.firstOrNull { it.id == clean } ?: DEFAULT
      }
    }
  }
}

object MessageTonePlayer {

  private const val BURST_COOLDOWN_MS = 450L
  private const val HAPTIC_DEBOUNCE_MS = 80L
  private val lastSentToneMs = AtomicLong(0L)
  private val lastReceivedToneMs = AtomicLong(0L)
  private val lastHapticMs = AtomicLong(0L)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val playbackLock = Any()
  private val soundPoolLock = Any()
  private val handlerToken = Any()

  private var soundPool: SoundPool? = null
  private val resToSoundId = ConcurrentHashMap<Int, Int>()
  private val loadedSoundIds = ConcurrentHashMap.newKeySet<Int>()

  private var activeStreamId: Int = 0
  private var activeMediaPlayer: MediaPlayer? = null
  private var activeRingtone: Ringtone? = null

  private val _activePreviewKey = MutableStateFlow<String?>(null)
  val activePreviewKey: StateFlow<String?> = _activePreviewKey.asStateFlow()

  private val notificationAudioAttrs: AudioAttributes by lazy {
    AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_NOTIFICATION)
      .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
      .build()
  }

  fun warmUp(context: Context) {
    val appContext = context.applicationContext
    synchronized(soundPoolLock) {
      if (soundPool != null) return
      runCatching {
        val pool =
          SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(notificationAudioAttrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
          if (status == 0 && sampleId > 0) {
            loadedSoundIds.add(sampleId)
          }
        }
        soundPool = pool
        val allResIds =
          (SentToneOption.entries.mapNotNull { it.rawResId } +
            ReceivedToneOption.entries.mapNotNull { it.rawResId })
            .distinct()
        allResIds.forEach { resId ->
          runCatching {
            val sid = pool.load(appContext, resId, 1)
            if (sid > 0) resToSoundId[resId] = sid
          }
        }
      }
    }
  }

  fun releaseAll() {
    stopPlayback()
    synchronized(soundPoolLock) {
      runCatching { soundPool?.release() }
      soundPool = null
      resToSoundId.clear()
      loadedSoundIds.clear()
    }
  }

  fun stopPlayback() {
    synchronized(playbackLock) {
      mainHandler.removeCallbacksAndMessages(handlerToken)
      if (activeStreamId != 0) {
        runCatching { soundPool?.stop(activeStreamId) }
        activeStreamId = 0
      }
      activeMediaPlayer?.let { mp ->
        runCatching {
          if (mp.isPlaying) mp.stop()
        }
        runCatching { mp.reset() }
        runCatching { mp.release() }
      }
      activeMediaPlayer = null
      runCatching { activeRingtone?.stop() }
      activeRingtone = null
      _activePreviewKey.value = null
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
    playSentToneInternal(context, SentToneOption.fromId(toneId), customUri, previewKey = null)
  }

  fun previewSentTone(
    context: Context,
    toneId: String,
    customUri: String = "",
  ) {
    val option = SentToneOption.fromId(toneId)
    val key = "sent:${option.id}"
    if (_activePreviewKey.value == key) {
      stopPlayback()
      return
    }
    playSentToneInternal(context, option, customUri, previewKey = key)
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
    playReceivedToneInternal(context, ReceivedToneOption.fromId(toneId), customUri, previewKey = null)
  }

  fun previewReceivedTone(
    context: Context,
    toneId: String,
    customUri: String = "",
  ) {
    val option = ReceivedToneOption.fromId(toneId)
    val key = "received:${option.id}"
    if (_activePreviewKey.value == key) {
      stopPlayback()
      return
    }
    playReceivedToneInternal(context, option, customUri, previewKey = key)
  }

  fun triggerSendHaptic(
    context: Context,
    enabled: Boolean = true,
    fallbackComposeHaptic: (() -> Unit)? = null,
  ) {
    if (!enabled) return
    val now = System.currentTimeMillis()
    val prev = lastHapticMs.get()
    if (now - prev < HAPTIC_DEBOUNCE_MS) return
    if (!lastHapticMs.compareAndSet(prev, now)) return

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
          vibrator.vibrate(VibrationEffect.createOneShot(16L, 95))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(16L)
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
    if (am != null) {
      if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
      if (am.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0) return true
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
    previewKey: String?,
  ) {
    if (previewKey == null && isAudioMutedBySystem(context)) return
    val appContext = context.applicationContext
    warmUp(appContext)
    stopPlayback()
    _activePreviewKey.value = previewKey

    when (option) {
      SentToneOption.CUSTOM -> {
        if (!playUriRingtone(appContext, customUri, maxDurationMs = 1500L, previewKey = previewKey)) {
          playFallbackSent(appContext, previewKey)
        }
      }
      SentToneOption.SYSTEM_DEFAULT -> {
        playFallbackSent(appContext, previewKey)
      }
      else -> {
        val resId = option.rawResId ?: SentToneOption.DEFAULT.rawResId
        if (resId != null) {
          playRawAsset(
            context = appContext,
            resId = resId,
            gain = 0.72f,
            maxDurationMs = 450L,
            previewKey = previewKey,
          )
        } else {
          playFallbackSent(appContext, previewKey)
        }
      }
    }
  }

  private fun playFallbackSent(context: Context, previewKey: String?) {
    val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString().orEmpty()
    if (!playUriRingtone(context, defaultUri, maxDurationMs = 1500L, previewKey = previewKey)) {
      val resId = SentToneOption.DEFAULT.rawResId
      if (resId != null) {
        playRawAsset(
          context = context,
          resId = resId,
          gain = 0.72f,
          maxDurationMs = 450L,
          previewKey = previewKey,
        )
      } else {
        if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
      }
    }
  }

  private fun playReceivedToneInternal(
    context: Context,
    option: ReceivedToneOption,
    customUri: String,
    previewKey: String?,
  ) {
    if (previewKey == null && isAudioMutedBySystem(context)) return
    val appContext = context.applicationContext
    warmUp(appContext)
    stopPlayback()
    _activePreviewKey.value = previewKey

    when (option) {
      ReceivedToneOption.CUSTOM -> {
        if (!playUriRingtone(appContext, customUri, maxDurationMs = 2600L, previewKey = previewKey)) {
          playFallbackReceivedDefault(appContext, previewKey)
        }
      }
      ReceivedToneOption.SYSTEM_NOTIFICATION -> {
        playFallbackReceivedDefault(appContext, previewKey)
      }
      else -> {
        val resId = option.rawResId ?: ReceivedToneOption.DEFAULT.rawResId
        if (resId != null) {
          playRawAsset(
            context = appContext,
            resId = resId,
            gain = 0.88f,
            maxDurationMs = 900L,
            previewKey = previewKey,
          )
        } else {
          playFallbackReceivedDefault(appContext, previewKey)
        }
      }
    }
  }

  private fun playFallbackReceivedDefault(context: Context, previewKey: String?) {
    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString().orEmpty()
    if (!playUriRingtone(context, uri, maxDurationMs = 2600L, previewKey = previewKey)) {
      val resId = ReceivedToneOption.DEFAULT.rawResId
      if (resId != null) {
        playRawAsset(
          context = context,
          resId = resId,
          gain = 0.88f,
          maxDurationMs = 900L,
          previewKey = previewKey,
        )
      } else {
        if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
      }
    }
  }

  private fun playRawAsset(
    context: Context,
    @RawRes resId: Int,
    gain: Float,
    maxDurationMs: Long,
    previewKey: String?,
  ) {
    val soundId = resToSoundId[resId]
    val pool = soundPool
    if (pool != null && soundId != null && loadedSoundIds.contains(soundId)) {
      val streamId = runCatching { pool.play(soundId, gain, gain, 1, 0, 1.0f) }.getOrDefault(0)
      if (streamId != 0) {
        synchronized(playbackLock) {
          activeStreamId = streamId
        }
        postDelayedToken(maxDurationMs) {
          synchronized(playbackLock) {
            if (activeStreamId == streamId) {
              activeStreamId = 0
              if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
            }
          }
        }
        return
      }
    }

    // Fallback when SoundPool has not completed async decode yet or in non-native environments:
    // Create & play MediaPlayer safely on Main Looper so background BroadcastReceivers never throw Looper errors.
    runOnMainThread {
      runCatching {
        val afd = context.resources.openRawResourceFd(resId) ?: return@runCatching
        val mp = MediaPlayer()
        try {
          mp.setAudioAttributes(notificationAudioAttrs)
          mp.setVolume(gain, gain)
          mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        } finally {
          runCatching { afd.close() }
        }
        mp.setOnCompletionListener { completed ->
          synchronized(playbackLock) {
            if (activeMediaPlayer === completed) {
              activeMediaPlayer = null
              if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
            }
          }
          runCatching { completed.release() }
        }
        mp.setOnErrorListener { errored, _, _ ->
          synchronized(playbackLock) {
            if (activeMediaPlayer === errored) {
              activeMediaPlayer = null
              if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
            }
          }
          runCatching { errored.release() }
          true
        }
        mp.prepare()
        synchronized(playbackLock) {
          activeMediaPlayer?.let { old ->
            runCatching { old.stop() }
            runCatching { old.release() }
          }
          activeMediaPlayer = mp
        }
        mp.start()
        postDelayedToken(maxDurationMs + 150L) {
          synchronized(playbackLock) {
            if (activeMediaPlayer === mp) {
              runCatching { if (mp.isPlaying) mp.stop() }
              runCatching { mp.release() }
              activeMediaPlayer = null
              if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
            }
          }
        }
      }.onFailure {
        synchronized(playbackLock) {
          if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
        }
      }
    }
  }

  private fun playUriRingtone(
    context: Context,
    uriString: String,
    maxDurationMs: Long,
    previewKey: String?,
  ): Boolean {
    if (uriString.isBlank()) return false
    val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
    val canAccess = isCustomUriAccessible(context, uriString)
    if (!canAccess) return false

    runOnMainThread {
      runCatching {
        val ringtone: Ringtone = RingtoneManager.getRingtone(context, uri) ?: return@runCatching
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          ringtone.isLooping = false
        }
        ringtone.audioAttributes = notificationAudioAttrs
        synchronized(playbackLock) {
          runCatching { activeRingtone?.stop() }
          activeRingtone = ringtone
        }
        ringtone.play()
        postDelayedToken(maxDurationMs) {
          synchronized(playbackLock) {
            if (activeRingtone === ringtone) {
              runCatching { ringtone.stop() }
              activeRingtone = null
              if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
            }
          }
        }
      }.onFailure {
        synchronized(playbackLock) {
          if (_activePreviewKey.value == previewKey) _activePreviewKey.value = null
        }
      }
    }
    return true
  }

  private fun runOnMainThread(action: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) {
      action()
    } else {
      mainHandler.post(action)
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
