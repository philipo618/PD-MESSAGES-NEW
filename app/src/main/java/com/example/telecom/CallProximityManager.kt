package com.example.telecom

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager

/**
 * Manages earpiece proximity screen-off behavior safely during active calls.
 * Automatically acquires PROXIMITY_SCREEN_OFF_WAKE_LOCK only when a call is active
 * and audio is routed through the earpiece, and releases immediately on Speaker /
 * Bluetooth / Headset or call disconnect.
 */
class CallProximityManager(context: Context) : SensorEventListener {

  private val appContext = context.applicationContext
  private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
  private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)

  private var wakeLock: PowerManager.WakeLock? = null
  private var sensorRegistered = false

  var isNearEar: Boolean = false
    private set

  var isWakeLockHeld: Boolean = false
    private set

  val isSupported: Boolean
    get() =
      (powerManager?.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) == true) ||
        proximitySensor != null

  fun updateForCallState(shouldEnableProximity: Boolean) {
    if (shouldEnableProximity) {
      acquireProximity()
    } else {
      releaseProximity()
    }
  }

  private fun acquireProximity() {
    if (!sensorRegistered && proximitySensor != null) {
      runCatching {
        sensorManager?.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        sensorRegistered = true
      }
    }
    val pm = powerManager ?: return
    if (!pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
    if (wakeLock == null) {
      wakeLock =
        runCatching {
          pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "PdMessages:CallProximity")
        }.getOrNull()
    }
    val lock = wakeLock ?: return
    if (!lock.isHeld) {
      runCatching {
        lock.acquire(60 * 60 * 1000L) // Safe 1-hour upper bound; explicitly released on disconnect/speaker
        isWakeLockHeld = true
      }
    }
  }

  fun releaseProximity() {
    if (sensorRegistered) {
      runCatching { sensorManager?.unregisterListener(this) }
      sensorRegistered = false
    }
    isNearEar = false
    val lock = wakeLock
    if (lock != null && lock.isHeld) {
      runCatching {
        lock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
      }.onFailure {
        runCatching { lock.release() }
      }
    }
    isWakeLockHeld = false
  }

  override fun onSensorChanged(event: SensorEvent?) {
    val sensor = event?.sensor ?: return
    if (sensor.type != Sensor.TYPE_PROXIMITY) return
    val distance = event.values.firstOrNull() ?: return
    val maxRange = sensor.maximumRange.coerceAtLeast(1f)
    isNearEar = distance < minOf(maxRange, 5f)
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
