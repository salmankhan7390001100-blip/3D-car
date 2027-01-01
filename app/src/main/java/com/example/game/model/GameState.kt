package com.example.game.model

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class GamePhase {
  TITLE,
  PLAYING,
  PAUSED,
  FINISHED,
  WRECKED,
}

enum class CameraMode(val label: String) {
  CHASE("Chase"),
  HIGH("High"),
  HOOD("Hood"),
}

data class HudSnapshot(
  val phase: GamePhase = GamePhase.TITLE,
  val speedKmh: Int = 0,
  val speedRatio: Float = 0f,
  val gearLabel: String = "1",
  val isReverse: Boolean = false,
  val isJungle: Boolean = false,
  val hp: Int = 100,
  val braking: Boolean = false,
  val inWater: Boolean = false,
  val airborne: Boolean = false,
  val offRoad: Boolean = false,
  val distanceDone: Int = 0,
  val distanceLeft: Int = 6000,
  val progress: Float = 0f,
  val rivalProgress: Float = 0f,
  val playerAhead: Boolean = true,
  val gapMeters: Int = 0,
  val timeSec: Float = 0f,
  val bestTimeSec: Float? = null,
  val isNewBest: Boolean = false,
  val winnerMessage: String = "",
  val playerWon: Boolean? = null,
  val cameraMode: CameraMode = CameraMode.CHASE,
  val muted: Boolean = false,
  val tiltEnabled: Boolean = false,
)

/**
 * Thread-safe input state shared between Jetpack Compose multi-touch UI,
 * accelerometer tilt sensor, and the GL rendering/physics thread.
 */
class InputState {
  val left = AtomicBoolean(false)
  val right = AtomicBoolean(false)
  val gas = AtomicBoolean(false)
  val brake = AtomicBoolean(false)
  val reverse = AtomicBoolean(false)

  // Normalized tilt steer in [-1f, 1f], stored as fixed-point integer * 1000
  private val tiltFixed = AtomicInteger(0)

  fun setTilt(value: Float) {
    val clamped = value.coerceIn(-1f, 1f)
    tiltFixed.set((clamped * 1000f).toInt())
  }

  fun getTilt(): Float = tiltFixed.get() / 1000f

  fun clearAll() {
    left.set(false)
    right.set(false)
    gas.set(false)
    brake.set(false)
    reverse.set(false)
    tiltFixed.set(0)
  }
}
