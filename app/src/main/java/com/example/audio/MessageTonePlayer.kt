package com.example.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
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
  @RawRes val rawResId: Int,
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
  ;

  companion object {
    val DEFAULT: SentToneOption = SOFT_DIGITAL_TAP

    fun fromId(id: String?): SentToneOption {
      val clean = id?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "", "chime", "system_default", "custom" -> DEFAULT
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
  @RawRes val rawResId: Int,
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
  ;

  companion object {
    const val CUSTOM_STORAGE_ID: String = "custom_storage"
    const val CUSTOM_STORAGE_LABEL: String = "From storage"
    val DEFAULT: ReceivedToneOption = SOFT_INCOMING_CHIME

    fun isCustomStorage(id: String?): Boolean {
      val clean = id?.trim()?.lowercase().orEmpty()
      return clean == CUSTOM_STORAGE_ID || clean == "from_storage"
    }

    fun fromId(id: String?): ReceivedToneOption {
      val clean = id?.trim()?.lowercase().orEmpty()
      return when (clean) {
        "", "bell_drop", "system_notification", "custom", CUSTOM_STORAGE_ID, "from_storage" -> DEFAULT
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
  private const val EVENT_DEDUP_WINDOW_MS = 10_000L
  private const val HAPTIC_DEBOUNCE_MS = 80L
  private val lastSentToneMs = AtomicLong(0L)
  private val lastReceivedToneMs = AtomicLong(0L)
  private val lastHapticMs = AtomicLong(0L)
  private val recentPlayedEventKeys = ConcurrentHashMap<String, Long>()
  private val mainHandler = Handler(Looper.getMainLooper())
  private val playbackLock = Any()
  private val soundPoolLock = Any()
  private val handlerToken = Any()

  private var soundPool: SoundPool? = null
  private val resToSoundId = ConcurrentHashMap<Int, Int>()
  private val loadedSoundIds = ConcurrentHashMap.newKeySet<Int>()

  private var activeIncomingStreamId: Int = 0
  private var activeSentStreamId: Int = 0
  private var activePreviewStreamId: Int = 0
  private var activeIncomingMediaPlayer: MediaPlayer? = null
  private var activeSentMediaPlayer: MediaPlayer? = null
  private var activePreviewMediaPlayer: MediaPlayer? = null

  private val _activePreviewKey = MutableStateFlow<String?>(null)
  val activePreviewKey: StateFlow<String?> = _activePreviewKey.asStateFlow()

  private val inAppChatAudioAttrs: AudioAttributes by lazy {
    AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
            .setAudioAttributes(inAppChatAudioAttrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
          if (status == 0 && sampleId > 0) {
            loadedSoundIds.add(sampleId)
          }
        }
        soundPool = pool
        val allResIds =
          (SentToneOption.entries.map { it.rawResId } +
            ReceivedToneOption.entries.map { it.rawResId })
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
    recentPlayedEventKeys.clear()
    synchronized(soundPoolLock) {
      runCatching { soundPool?.release() }
      soundPool = null
      resToSoundId.clear()
      loadedSoundIds.clear()
    }
  }

  fun stopInChatIncomingPlayback() {
    synchronized(playbackLock) {
      if (activeIncomingStreamId != 0) {
        runCatching { soundPool?.stop(activeIncomingStreamId) }
        activeIncomingStreamId = 0
      }
      activeIncomingMediaPlayer?.let { mp ->
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
      }
      activeIncomingMediaPlayer = null
    }
  }

  private fun stopSentPlaybackOnly() {
    synchronized(playbackLock) {
      if (activeSentStreamId != 0) {
        runCatching { soundPool?.stop(activeSentStreamId) }
        activeSentStreamId = 0
      }
      activeSentMediaPlayer?.let { mp ->
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
      }
      activeSentMediaPlayer = null
    }
  }

  private fun stopPreviewPlaybackOnly() {
    synchronized(playbackLock) {
      if (activePreviewStreamId != 0) {
        runCatching { soundPool?.stop(activePreviewStreamId) }
        activePreviewStreamId = 0
      }
      activePreviewMediaPlayer?.let { mp ->
        runCatching { if (mp.isPlaying) mp.stop() }
        runCatching { mp.reset() }
        runCatching { mp.release() }
      }
      activePreviewMediaPlayer = null
      _activePreviewKey.value = null
    }
  }

  fun stopPlayback() {
    synchronized(playbackLock) {
      mainHandler.removeCallbacksAndMessages(handlerToken)
      stopInChatIncomingPlayback()
      stopSentPlaybackOnly()
      stopPreviewPlaybackOnly()
    }
  }

  fun playSentIfEnabled(
    context: Context,
    enabled: Boolean,
    toneId: String,
    customUri: String = "",
    eventKey: String? = null,
  ) {
    if (!enabled) return
    val now = System.currentTimeMillis()
    if (!claimDedupKey("sent:$eventKey", now)) return
    val prev = lastSentToneMs.get()
    if (now - prev < BURST_COOLDOWN_MS) return
    if (!lastSentToneMs.compareAndSet(prev, now)) return
    playSentToneInternal(context, SentToneOption.fromId(toneId), previewKey = null)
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
    playSentToneInternal(context, option, previewKey = key)
  }

  fun playReceivedIfEnabled(
    context: Context,
    enabled: Boolean,
    toneId: String,
    customUri: String = "",
    eventKey: String? = null,
    onErrorFallback: ((String) -> Unit)? = null,
  ) {
    if (!enabled) return
    val now = System.currentTimeMillis()
    if (!claimDedupKey("rx:$eventKey", now)) return
    val prev = lastReceivedToneMs.get()
    if (now - prev < BURST_COOLDOWN_MS) return
    if (!lastReceivedToneMs.compareAndSet(prev, now)) return
    playReceivedToneInternal(
      context = context,
      toneId = toneId,
      customUri = customUri,
      previewKey = null,
      onErrorFallback = onErrorFallback,
    )
  }

  fun previewReceivedTone(
    context: Context,
    toneId: String,
    customUri: String = "",
    previewKeyPrefix: String = "received",
    onErrorFallback: ((String) -> Unit)? = null,
  ) {
    val canonicalId =
      if (ReceivedToneOption.isCustomStorage(toneId)) ReceivedToneOption.CUSTOM_STORAGE_ID
      else ReceivedToneOption.fromId(toneId).id
    val key = "$previewKeyPrefix:$canonicalId"
    if (_activePreviewKey.value == key) {
      stopPlayback()
      return
    }
    playReceivedToneInternal(
      context = context,
      toneId = canonicalId,
      customUri = customUri,
      previewKey = key,
      onErrorFallback = onErrorFallback,
    )
  }

  fun playCustomIncomingNotificationTone(
    context: Context,
    customUri: String,
    eventKey: String? = null,
    onErrorFallback: ((String) -> Unit)? = null,
  ) {
    if (isAudioMutedBySystem(context)) return
    val now = System.currentTimeMillis()
    if (!claimDedupKey("rx_bg:$eventKey", now)) return
    playReceivedToneInternal(
      context = context,
      toneId = ReceivedToneOption.CUSTOM_STORAGE_ID,
      customUri = customUri,
      previewKey = null,
      maxCustomDurationMs = 3_500L,
      onErrorFallback = onErrorFallback,
    )
  }

  fun triggerReactionHaptic(
    context: Context,
    fallbackComposeHaptic: (() -> Unit)? = null,
  ) {
    triggerSendHaptic(
      context = context,
      enabled = true,
      fallbackComposeHaptic = fallbackComposeHaptic,
    )
  }

  private fun claimDedupKey(key: String, nowMs: Long): Boolean {
    if (key.endsWith(":null")) return true
    recentPlayedEventKeys.entries.removeIf { nowMs - it.value > EVENT_DEDUP_WINDOW_MS }
    return recentPlayedEventKeys.putIfAbsent(key, nowMs) == null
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

  private fun isAudioMutedBySystem(context: Context): Boolean {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (am != null) {
      if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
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

  private enum class PlaybackChannel { INCOMING, SENT, PREVIEW }

  private fun getMediaPlayer(channel: PlaybackChannel): MediaPlayer? =
    when (channel) {
      PlaybackChannel.INCOMING -> activeIncomingMediaPlayer
      PlaybackChannel.SENT -> activeSentMediaPlayer
      PlaybackChannel.PREVIEW -> activePreviewMediaPlayer
    }

  private fun setMediaPlayer(channel: PlaybackChannel, mp: MediaPlayer?) {
    when (channel) {
      PlaybackChannel.INCOMING -> activeIncomingMediaPlayer = mp
      PlaybackChannel.SENT -> activeSentMediaPlayer = mp
      PlaybackChannel.PREVIEW -> activePreviewMediaPlayer = mp
    }
  }

  private fun getStreamId(channel: PlaybackChannel): Int =
    when (channel) {
      PlaybackChannel.INCOMING -> activeIncomingStreamId
      PlaybackChannel.SENT -> activeSentStreamId
      PlaybackChannel.PREVIEW -> activePreviewStreamId
    }

  private fun setStreamId(channel: PlaybackChannel, streamId: Int) {
    when (channel) {
      PlaybackChannel.INCOMING -> activeIncomingStreamId = streamId
      PlaybackChannel.SENT -> activeSentStreamId = streamId
      PlaybackChannel.PREVIEW -> activePreviewStreamId = streamId
    }
  }

  private fun playSentToneInternal(
    context: Context,
    option: SentToneOption,
    previewKey: String?,
  ) {
    if (previewKey == null && isAudioMutedBySystem(context)) return
    val appContext = context.applicationContext
    warmUp(appContext)
    val channel =
      if (previewKey != null) {
        stopPlayback()
        _activePreviewKey.value = previewKey
        PlaybackChannel.PREVIEW
      } else {
        // Outgoing sound MUST NOT overwrite or cancel an active incoming sound
        stopSentPlaybackOnly()
        PlaybackChannel.SENT
      }

    playRawAsset(
      context = appContext,
      resId = option.rawResId,
      gain = 0.72f,
      maxDurationMs = 450L,
      previewKey = previewKey,
      channel = channel,
    )
  }

  private fun playReceivedToneInternal(
    context: Context,
    toneId: String,
    customUri: String = "",
    previewKey: String?,
    maxCustomDurationMs: Long = 3_500L,
    onErrorFallback: ((String) -> Unit)? = null,
  ) {
    if (previewKey == null && isAudioMutedBySystem(context)) return
    val appContext = context.applicationContext
    warmUp(appContext)
    val channel =
      if (previewKey != null) {
        stopPlayback()
        _activePreviewKey.value = previewKey
        PlaybackChannel.PREVIEW
      } else {
        stopInChatIncomingPlayback()
        PlaybackChannel.INCOMING
      }

    val isCustomStorage = ReceivedToneOption.isCustomStorage(toneId)
    val fallbackOption = ReceivedToneOption.fromId(toneId)

    if (isCustomStorage && customUri.isNotBlank()) {
      playCustomUriWithFallback(
        context = appContext,
        uriString = customUri,
        fallbackResId = ReceivedToneOption.DEFAULT.rawResId,
        gain = 0.90f,
        maxDurationMs = maxCustomDurationMs,
        previewKey = previewKey,
        channel = channel,
        onErrorFallback = onErrorFallback,
      )
      return
    }

    if (isCustomStorage && customUri.isBlank() && previewKey != null) {
      onErrorFallback?.invoke("No custom audio selected. Playing default sound.")
    }

    playRawAsset(
      context = appContext,
      resId = fallbackOption.rawResId,
      gain = 0.88f,
      maxDurationMs = 900L,
      previewKey = previewKey,
      channel = channel,
    )
  }

  private fun playCustomUriWithFallback(
    context: Context,
    uriString: String,
    @RawRes fallbackResId: Int,
    gain: Float,
    maxDurationMs: Long,
    previewKey: String?,
    channel: PlaybackChannel,
    onErrorFallback: ((String) -> Unit)? = null,
  ) {
    runOnMainThread {
      val parsedUri = runCatching { android.net.Uri.parse(uriString) }.getOrNull()
      if (parsedUri == null) {
        onErrorFallback?.invoke("Custom audio unavailable. Using default incoming sound.")
        playRawAsset(context, fallbackResId, gain, 900L, previewKey, channel)
        return@runOnMainThread
      }
      val started =
        runCatching {
          val mp = MediaPlayer()
          mp.setAudioAttributes(inAppChatAudioAttrs)
          mp.setVolume(gain, gain)
          mp.setDataSource(context, parsedUri)
          mp.setOnCompletionListener { completed ->
            synchronized(playbackLock) {
              if (getMediaPlayer(channel) === completed) {
                setMediaPlayer(channel, null)
                if (previewKey != null && _activePreviewKey.value == previewKey) {
                  _activePreviewKey.value = null
                }
              }
            }
            runCatching { completed.release() }
          }
          mp.setOnErrorListener { errored, _, _ ->
            synchronized(playbackLock) {
              if (getMediaPlayer(channel) === errored) {
                setMediaPlayer(channel, null)
              }
            }
            runCatching { errored.release() }
            onErrorFallback?.invoke("Custom audio unavailable. Using default incoming sound.")
            playRawAsset(context, fallbackResId, gain, 900L, previewKey, channel)
            true
          }
          mp.prepare()
          synchronized(playbackLock) {
            getMediaPlayer(channel)?.let { old ->
              runCatching { old.stop() }
              runCatching { old.release() }
            }
            setMediaPlayer(channel, mp)
          }
          mp.start()
          postDelayedToken(maxDurationMs) {
            synchronized(playbackLock) {
              if (getMediaPlayer(channel) === mp) {
                runCatching { if (mp.isPlaying) mp.stop() }
                runCatching { mp.release() }
                setMediaPlayer(channel, null)
                if (previewKey != null && _activePreviewKey.value == previewKey) {
                  _activePreviewKey.value = null
                }
              }
            }
          }
          true
        }.getOrElse { false }

      if (!started) {
        onErrorFallback?.invoke("Custom audio unavailable. Using default incoming sound.")
        playRawAsset(context, fallbackResId, gain, 900L, previewKey, channel)
      }
    }
  }

  private fun playRawAsset(
    context: Context,
    @RawRes resId: Int,
    gain: Float,
    maxDurationMs: Long,
    previewKey: String?,
    channel: PlaybackChannel,
  ) {
    val soundId = resToSoundId[resId]
    val pool = soundPool
    if (pool != null && soundId != null && loadedSoundIds.contains(soundId)) {
      val streamId = runCatching { pool.play(soundId, gain, gain, 1, 0, 1.0f) }.getOrDefault(0)
      if (streamId != 0) {
        synchronized(playbackLock) {
          setStreamId(channel, streamId)
        }
        postDelayedToken(maxDurationMs) {
          synchronized(playbackLock) {
            if (getStreamId(channel) == streamId) {
              setStreamId(channel, 0)
              if (previewKey != null && _activePreviewKey.value == previewKey) {
                _activePreviewKey.value = null
              }
            }
          }
        }
        return
      }
    }

    // Fallback when SoundPool has not completed async decode yet or in non-native environments.
    runOnMainThread {
      runCatching {
        val afd = context.resources.openRawResourceFd(resId) ?: return@runCatching
        val mp = MediaPlayer()
        try {
          mp.setAudioAttributes(inAppChatAudioAttrs)
          mp.setVolume(gain, gain)
          mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        } finally {
          runCatching { afd.close() }
        }
        mp.setOnCompletionListener { completed ->
          synchronized(playbackLock) {
            if (getMediaPlayer(channel) === completed) {
              setMediaPlayer(channel, null)
              if (previewKey != null && _activePreviewKey.value == previewKey) {
                _activePreviewKey.value = null
              }
            }
          }
          runCatching { completed.release() }
        }
        mp.setOnErrorListener { errored, _, _ ->
          synchronized(playbackLock) {
            if (getMediaPlayer(channel) === errored) {
              setMediaPlayer(channel, null)
              if (previewKey != null && _activePreviewKey.value == previewKey) {
                _activePreviewKey.value = null
              }
            }
          }
          runCatching { errored.release() }
          true
        }
        mp.prepare()
        synchronized(playbackLock) {
          getMediaPlayer(channel)?.let { old ->
            runCatching { old.stop() }
            runCatching { old.release() }
          }
          setMediaPlayer(channel, mp)
        }
        mp.start()
        postDelayedToken(maxDurationMs + 150L) {
          synchronized(playbackLock) {
            if (getMediaPlayer(channel) === mp) {
              runCatching { if (mp.isPlaying) mp.stop() }
              runCatching { mp.release() }
              setMediaPlayer(channel, null)
              if (previewKey != null && _activePreviewKey.value == previewKey) {
                _activePreviewKey.value = null
              }
            }
          }
        }
      }.onFailure {
        synchronized(playbackLock) {
          if (previewKey != null && _activePreviewKey.value == previewKey) {
            _activePreviewKey.value = null
          }
        }
      }
    }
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
