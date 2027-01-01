package com.example.game

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import com.example.game.audio.RallyAudioEngine
import com.example.game.model.CameraMode
import com.example.game.model.GamePhase
import com.example.game.model.HudSnapshot
import com.example.game.model.InputState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

class RallyViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {
  private val prefs = application.getSharedPreferences("rohi_rally_prefs", Context.MODE_PRIVATE)
  private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
  private val displayManager = application.getSystemService(DisplayManager::class.java)

  val input = InputState()
  val audio = RallyAudioEngine()

  private val _hudState = MutableStateFlow(HudSnapshot())
  val hudState: StateFlow<HudSnapshot> = _hudState.asStateFlow()

  private val _crashEventCounter = AtomicInteger(0)
  private val _crashPulse = MutableStateFlow(0)
  val crashPulse: StateFlow<Int> = _crashPulse.asStateFlow()

  val simulation = RallySimulation(
    input = input,
    audio = audio,
    onBestTimeUpdated = { best ->
      prefs.edit().putFloat(KEY_BEST_TIME, best).apply()
    },
    onCrashHaptic = {
      _crashPulse.value = _crashEventCounter.incrementAndGet()
    },
  )

  init {
    val savedBest = if (prefs.contains(KEY_BEST_TIME)) prefs.getFloat(KEY_BEST_TIME, 0f) else null
    val savedMuted = prefs.getBoolean(KEY_MUTED, false)
    val savedTilt = prefs.getBoolean(KEY_TILT, false)
    val savedCamName = prefs.getString(KEY_CAMERA, CameraMode.CHASE.name)
    val savedCam = CameraMode.entries.firstOrNull { it.name == savedCamName } ?: CameraMode.CHASE

    simulation.setInitialBestTime(savedBest)
    simulation.muted = savedMuted
    simulation.tiltEnabled = savedTilt
    simulation.cameraMode = savedCam
    audio.setMuted(savedMuted)
    _hudState.value = simulation.snapshot()
  }

  fun onSnapshot(snap: HudSnapshot) {
    _hudState.value = snap
  }

  fun startRace() {
    simulation.startRace()
    _hudState.value = simulation.snapshot()
    updateSensorRegistration()
  }

  fun togglePause() {
    simulation.togglePause()
    _hudState.value = simulation.snapshot()
    updateSensorRegistration()
  }

  fun returnToTitle() {
    input.clearAll()
    simulation.resetToTitle()
    _hudState.value = simulation.snapshot()
    updateSensorRegistration()
  }

  fun cycleCamera() {
    val next = when (simulation.cameraMode) {
      CameraMode.CHASE -> CameraMode.HIGH
      CameraMode.HIGH -> CameraMode.HOOD
      CameraMode.HOOD -> CameraMode.CHASE
    }
    simulation.cameraMode = next
    prefs.edit().putString(KEY_CAMERA, next.name).apply()
    _hudState.update { it.copy(cameraMode = next) }
  }

  fun toggleMute() {
    val next = !simulation.muted
    simulation.muted = next
    audio.setMuted(next)
    prefs.edit().putBoolean(KEY_MUTED, next).apply()
    _hudState.update { it.copy(muted = next) }
  }

  fun toggleTilt() {
    if (accelerometer == null) return
    val next = !simulation.tiltEnabled
    simulation.tiltEnabled = next
    if (!next) input.setTilt(0f)
    prefs.edit().putBoolean(KEY_TILT, next).apply()
    _hudState.update { it.copy(tiltEnabled = next) }
    updateSensorRegistration()
  }

  fun onResume() {
    audio.start()
    updateSensorRegistration()
  }

  fun onPause() {
    input.clearAll()
    simulation.setPausedIfPlaying()
    _hudState.value = simulation.snapshot()
    sensorManager?.unregisterListener(this)
    audio.stop()
  }

  private fun updateSensorRegistration() {
    val active = simulation.tiltEnabled && simulation.phase == GamePhase.PLAYING
    sensorManager?.unregisterListener(this)
    if (active && accelerometer != null) {
      sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME)
    } else {
      input.setTilt(0f)
    }
  }

  override fun onSensorChanged(event: SensorEvent?) {
    if (event == null || !simulation.tiltEnabled) return
    val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
    // Remap lateral gravity axis cleanly across all orientations using DisplayManager
    val rawLateral = when (rotation) {
      Surface.ROTATION_90 -> -event.values[1]
      Surface.ROTATION_270 -> event.values[1]
      Surface.ROTATION_180 -> -event.values[0]
      else -> event.values[0]
    }
    // Positive rawLateral when tilted left -> steer left (+1)
    val deadzone = 0.45f
    val normalized = if (kotlin.math.abs(rawLateral) < deadzone) {
      0f
    } else {
      ((rawLateral - kotlin.math.sign(rawLateral) * deadzone) / 4.2f).coerceIn(-1f, 1f)
    }
    input.setTilt(normalized)
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  override fun onCleared() {
    super.onCleared()
    sensorManager?.unregisterListener(this)
    audio.stop()
  }

  companion object {
    private const val KEY_BEST_TIME = "best_time_sec"
    private const val KEY_MUTED = "muted"
    private const val KEY_TILT = "tilt_enabled"
    private const val KEY_CAMERA = "camera_mode"
  }
}
